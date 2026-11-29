package com.cronos.web.gateway;

import com.cronos.web.session.Auth;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpResponse;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Same-origin door to the API for the scripts in the page (3D designs, try-on photos, advisor, favourites) and for
 * the payment provider's webhooks, as nginx used to be. When the visitor is signed in, the session's access token is
 * added here, so the browser never holds it; a refused token is renewed once, like every other call.
 */
@RestController
public class ApiProxyController {
    /** Try-on photos are up to 3 MB. */
    private static final int MAX_BODY = 4 * 1024 * 1024;
    private static final Set<String> HOP = Set.of("connection", "keep-alive", "proxy-authenticate", "proxy-authorization", "te",
            "trailer", "transfer-encoding", "upgrade", "host", "content-length", "cookie", "expect", "x-csrf-token", "origin", "referer",
            // the JDK client refuses to set these itself
            "date", "from", "via", "warning", "x-forwarded-for", "x-forwarded-proto");
    private static final Set<String> RESPONSE_DROP = Set.of("connection", "keep-alive", "transfer-encoding", "content-length", "set-cookie", "upgrade");

    private final Gateway gateway;

    public ApiProxyController(Gateway gateway) {
        this.gateway = gateway;
    }

    @RequestMapping("/api/**")
    public ResponseEntity<byte[]> forward(HttpServletRequest request) throws IOException {
        byte[] body;
        try (InputStream in = request.getInputStream()) {
            body = in.readNBytes(MAX_BODY + 1);
        }
        if (body.length > MAX_BODY) return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();

        String target = request.getRequestURI() + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
        Map<String, List<String>> headers = new LinkedHashMap<>();
        for (String name : Collections.list(request.getHeaderNames())) {
            if (!HOP.contains(name.toLowerCase(Locale.ROOT))) headers.put(name, Collections.list(request.getHeaders(name)));
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        headers.put("X-Forwarded-For", List.of(forwarded == null ? request.getRemoteAddr() : forwarded + ", " + request.getRemoteAddr()));
        headers.put("X-Forwarded-Proto", List.of(request.getScheme()));

        Auth auth = Auth.of(request.getSession(false));
        boolean withSession = auth != null && request.getHeader(HttpHeaders.AUTHORIZATION) == null;
        if (withSession) headers.put(HttpHeaders.AUTHORIZATION, List.of("Bearer " + auth.getToken()));

        HttpResponse<byte[]> response;
        try {
            response = gateway.forward(request.getMethod(), target, headers, body);
            if (response.statusCode() == 401 && withSession) {
                gateway.renew(auth);
                headers.put(HttpHeaders.AUTHORIZATION, List.of("Bearer " + auth.getToken()));
                response = gateway.forward(request.getMethod(), target, headers, body);
            }
        } catch (SessionExpiredException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body("{\"error\":\"Your session expired. Please sign in again.\",\"code\":\"SESSION_EXPIRED\"}".getBytes());
        } catch (ApiException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY)
                    .body("{\"error\":\"We could not reach the server. Check your connection and try again.\",\"code\":\"UNREACHABLE\"}".getBytes());
        }

        HttpHeaders out = new HttpHeaders();
        response.headers().map().forEach((name, values) -> {
            if (!RESPONSE_DROP.contains(name.toLowerCase(Locale.ROOT)) && !name.startsWith(":")) out.put(name, new ArrayList<>(values));
        });
        return ResponseEntity.status(response.statusCode()).headers(out).body(response.body());
    }
}
