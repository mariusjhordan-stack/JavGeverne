package com.cronos.web.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** The headers nginx added to every answer. Pages are never cached: they carry the visitor's bag and session. */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SecurityHeaders extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        response.setHeader("Referrer-Policy", "strict-origin-when-cross-origin");
        String path = request.getRequestURI();
        boolean file = path.startsWith("/assets/") || path.startsWith("/images/") || path.startsWith("/mediapipe/")
                || path.startsWith("/models/") || path.startsWith("/api/") || path.endsWith(".svg");
        if (!file) response.setHeader("Cache-Control", "no-store");
        chain.doFilter(request, response);
    }
}
