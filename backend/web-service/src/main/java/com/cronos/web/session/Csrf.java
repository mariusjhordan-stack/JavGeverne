package com.cronos.web.session;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Set;

/**
 * The session cookie now carries the customer's authority, so every request that changes something must prove it
 * comes from one of our own pages: forms send a hidden {@code _csrf} field, scripts the {@code X-CSRF-Token} header.
 * A request without a session (a payment webhook, a public call) has no authority to borrow and is let through.
 */
@Component
public class Csrf implements HandlerInterceptor {
    public static final String PARAM = "_csrf";
    public static final String HEADER = "X-CSRF-Token";
    private static final String KEY = "cronos.csrf";
    private static final Set<String> SAFE = Set.of("GET", "HEAD", "OPTIONS", "TRACE");
    private static final SecureRandom RANDOM = new SecureRandom();

    public static String token(HttpServletRequest request) {
        HttpSession session = request.getSession(true);
        String token = (String) session.getAttribute(KEY);
        if (token == null) {
            byte[] bytes = new byte[24];
            RANDOM.nextBytes(bytes);
            token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            session.setAttribute(KEY, token);
        }
        return token;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (SAFE.contains(request.getMethod())) return true;
        HttpSession session = request.getSession(false);
        boolean api = request.getRequestURI().startsWith("/api/");
        // Sign-in, registration and preferences are forms too: they get the same check whenever a session exists.
        if (session == null || (api && Auth.of(session) == null)) return true;
        String expected = (String) session.getAttribute(KEY);
        String sent = request.getHeader(HEADER);
        if (sent == null && !api) sent = request.getParameter(PARAM);
        if (expected != null && sent != null
                && MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), sent.getBytes(StandardCharsets.UTF_8))) {
            return true;
        }
        response.sendError(HttpServletResponse.SC_FORBIDDEN, "This form has expired. Reload the page and try again.");
        return false;
    }
}
