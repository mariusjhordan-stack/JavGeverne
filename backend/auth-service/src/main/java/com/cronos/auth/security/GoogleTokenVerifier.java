package com.cronos.auth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.ProtectedHeader;
import io.jsonwebtoken.security.Jwk;
import io.jsonwebtoken.security.Jwks;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.security.Key;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.stream.Collectors;

/** Checks the identity token that Firebase issues after a Google sign-in: signature, project, expiry and provider. */
@Component
public class GoogleTokenVerifier {

    public record Identity(String subject, String email, String name) {}

    private static final String KEYS = "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

    private final String projectId;
    private final RestClient http;
    private volatile Map<String, Key> keys = Map.of();
    private volatile Instant loadedAt = Instant.EPOCH;

    public GoogleTokenVerifier(@Value("${app.google.firebase-project-id:}") String projectId) {
        this.projectId = projectId;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.http = RestClient.builder().requestFactory(factory).build();
    }

    public Identity verify(String token) {
        if (projectId.isBlank()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not configured");
        }
        try {
            Claims claims = Jwts.parser()
                    .keyLocator(header -> header instanceof ProtectedHeader p && "RS256".equals(p.getAlgorithm()) ? key(p.getKeyId()) : null)
                    .requireIssuer("https://securetoken.google.com/" + projectId)
                    .requireAudience(projectId)
                    .clockSkewSeconds(30)
                    .build().parseSignedClaims(token).getPayload();
            boolean google = claims.get("firebase") instanceof Map<?, ?> f && "google.com".equals(f.get("sign_in_provider"));
            String email = claims.get("email", String.class);
            if (!google || email == null || claims.getSubject() == null || claims.getSubject().isBlank()
                    || claims.getExpiration() == null || !Boolean.TRUE.equals(claims.get("email_verified", Boolean.class))) {
                throw invalid();
            }
            return new Identity(claims.getSubject(), email.trim().toLowerCase(), claims.get("name", String.class));
        } catch (JwtException | IllegalArgumentException e) {
            throw invalid();
        }
    }

    protected Map<String, Key> fetchKeys() {
        String json = http.get().uri(KEYS).retrieve().body(String.class);
        return Jwks.setParser().build().parse(json).getKeys().stream().collect(Collectors.toMap(Jwk::getId, Jwk::toKey));
    }

    private Key key(String id) {
        if (id == null) {
            return null;
        }
        Duration age = Duration.between(loadedAt, Instant.now());
        // Refreshed hourly, or sooner for a key we have not seen, but never more than once a minute.
        if (age.toHours() >= 1 || (!keys.containsKey(id) && age.toSeconds() >= 60)) {
            synchronized (this) {
                try {
                    keys = fetchKeys();
                    loadedAt = Instant.now();
                } catch (RestClientException e) {
                    if (!keys.containsKey(id)) {
                        throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Google sign-in is not available right now");
                    }
                }
            }
        }
        return keys.get(id);
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid Google sign-in");
    }
}
