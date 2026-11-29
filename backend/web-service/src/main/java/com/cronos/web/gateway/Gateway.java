package com.cronos.web.gateway;

import com.cronos.web.session.Auth;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Talks to the API gateway on behalf of the visitor. Public calls carry no credentials; {@link #user()} calls carry the
 * session's access token, renew it once with the refresh token when it is refused, and end the session when that fails
 * (the same rules the React client used to follow in the browser).
 */
@Component
public class Gateway {
    private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() { };
    private static final TypeReference<List<Map<String, Object>>> LIST = new TypeReference<>() { };

    private final HttpClient http = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private final String base;
    private final ObjectMapper json;

    public Gateway(@Value("${cronos.gateway-url}") String base, ObjectMapper json) {
        this.base = base.replaceAll("/+$", "");
        this.json = json;
    }

    /** Calls without the session (catalogue, sign-in). */
    public Calls pub() {
        return new Calls(null);
    }

    /** Calls as the signed-in customer. Throws {@link SessionExpiredException} when there is no usable session. */
    public Calls user() {
        Auth auth = Auth.of(session(false));
        if (auth == null) throw new SessionExpiredException();
        return new Calls(auth);
    }

    public final class Calls {
        private final Auth auth;

        private Calls(Auth auth) {
            this.auth = auth;
        }

        public Map<String, Object> map(String path, Object... query) {
            return read(send("GET", url(path, query), null), MAP);
        }

        public List<Map<String, Object>> list(String path, Object... query) {
            return read(send("GET", url(path, query), null), LIST);
        }

        public Map<String, Object> post(String path, Object body) {
            return read(send("POST", url(path), body), MAP);
        }

        public Map<String, Object> put(String path, Object body) {
            return read(send("PUT", url(path), body), MAP);
        }

        public void delete(String path) {
            send("DELETE", url(path), null);
        }

        private byte[] send(String method, String url, Object body) {
            byte[] payload = body == null ? null : write(body);
            HttpResponse<byte[]> response = exchange(method, url, payload, auth == null ? null : auth.getToken());
            if (response.statusCode() == 401 && auth != null) {
                renew(auth);
                response = exchange(method, url, payload, auth.getToken());
                if (response.statusCode() == 401) {
                    Auth.end(session(false));
                    throw new SessionExpiredException();
                }
            }
            if (response.statusCode() >= 400) throw error(response);
            return response.body();
        }
    }

    /** Raw request used by the /api proxy. Hop-by-hop headers are the caller's to remove. */
    public HttpResponse<byte[]> forward(String method, String pathAndQuery, Map<String, List<String>> headers, byte[] body) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(base + pathAndQuery))
                .timeout(Duration.ofSeconds(30))
                .method(method, body == null || body.length == 0 ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
        headers.forEach((name, values) -> values.forEach(v -> request.header(name, v)));
        try {
            return http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new ApiException(0, "UNREACHABLE", null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(0, "UNREACHABLE", null);
        }
    }

    /** Swaps the refresh token for a new pair; refresh tokens are single use, so two renewals must not race. */
    public void renew(Auth auth) {
        synchronized (auth) {
            String before = auth.getToken();
            if (auth.getRefreshToken() == null) {
                Auth.end(session(false));
                throw new SessionExpiredException();
            }
            HttpResponse<byte[]> response = exchange("POST", url("/api/auth/refresh"), write(Map.of("refreshToken", auth.getRefreshToken())), null);
            if (!before.equals(auth.getToken())) return; // renewed meanwhile by another request of the same session
            if (response.statusCode() != 200) {
                Auth.end(session(false));
                throw new SessionExpiredException();
            }
            auth.refreshed(read(response.body(), MAP));
        }
    }

    private HttpResponse<byte[]> exchange(String method, String url, byte[] body, String token) {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(25))
                .header("Accept", "application/json")
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofByteArray(body));
        if (body != null) request.header("Content-Type", "application/json");
        if (token != null) request.header("Authorization", "Bearer " + token);
        String client = clientAddress();
        if (client != null) request.header("X-Forwarded-For", client);
        try {
            return http.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException e) {
            throw new ApiException(0, "UNREACHABLE", null);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ApiException(0, "UNREACHABLE", null);
        }
    }

    private ApiException error(HttpResponse<byte[]> response) {
        String message = null;
        String code = null;
        try {
            Map<String, Object> body = json.readValue(response.body(), MAP);
            message = body.get("error") == null ? null : String.valueOf(body.get("error"));
            code = body.get("code") == null ? null : String.valueOf(body.get("code"));
        } catch (IOException | RuntimeException ignored) {
            // not JSON: the status alone says what happened
        }
        return new ApiException(response.statusCode(), code, message);
    }

    private String url(String path, Object... query) {
        UriComponentsBuilder uri = UriComponentsBuilder.fromHttpUrl(base + path);
        for (int i = 0; i + 1 < query.length; i += 2) {
            Object value = query[i + 1];
            if (value != null && !String.valueOf(value).isBlank()) uri.queryParam(String.valueOf(query[i]), value);
        }
        return uri.encode().build().toUriString();
    }

    private byte[] write(Object body) {
        try {
            return json.writeValueAsBytes(body);
        } catch (IOException e) {
            throw new IllegalArgumentException(e);
        }
    }

    private <T> T read(byte[] body, TypeReference<T> type) {
        if (body == null || body.length == 0) return null;
        try {
            @SuppressWarnings("unchecked")
            T value = (T) com.cronos.web.view.Record.wrap(json.readValue(body, type));
            return value;
        } catch (IOException e) {
            throw new ApiException(502, "BAD_RESPONSE", null);
        }
    }

    public static Map<String, Object> body(Object... pairs) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i + 1 < pairs.length; i += 2) map.put(String.valueOf(pairs[i]), pairs[i + 1]);
        return map;
    }

    private static HttpServletRequest request() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attrs ? attrs.getRequest() : null;
    }

    private static HttpSession session(boolean create) {
        HttpServletRequest request = request();
        return request == null ? null : request.getSession(create);
    }

    private static String clientAddress() {
        HttpServletRequest request = request();
        if (request == null) return null;
        String forwarded = request.getHeader("X-Forwarded-For");
        return forwarded == null || forwarded.isBlank() ? request.getRemoteAddr() : forwarded + ", " + request.getRemoteAddr();
    }
}
