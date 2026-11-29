package com.cronos.web.session;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * Private pages (checkout, account, orders, administration) send a visitor without a session to sign in, and bring
 * them back afterwards. The administration is only offered to administrators; the gateway checks the role again
 * on every admin call, so this only decides what is shown.
 */
@Component
public class SignInRequired implements HandlerInterceptor {
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        Auth auth = Auth.of(request.getSession(false));
        if (auth == null) {
            String back = request.getRequestURI() + (request.getQueryString() == null ? "" : "?" + request.getQueryString());
            response.sendRedirect("/login?from=" + URLEncoder.encode(back, StandardCharsets.UTF_8));
            return false;
        }
        if (request.getRequestURI().startsWith("/admin") && !auth.isAdmin()) {
            response.sendRedirect("/");
            return false;
        }
        return true;
    }
}
