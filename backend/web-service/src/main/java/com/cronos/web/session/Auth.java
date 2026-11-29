package com.cronos.web.session;

import jakarta.servlet.http.HttpSession;

import java.io.Serial;
import java.io.Serializable;
import java.util.Map;

/**
 * The signed-in customer, kept in the server session. The tokens never reach the browser, and the role comes from
 * auth-service, so it cannot be edited client-side; every admin call is authorised again by the gateway anyway.
 */
public final class Auth implements Serializable {
    @Serial
    private static final long serialVersionUID = 1L;
    private static final String KEY = "cronos.auth";

    private volatile String token;
    private volatile String refreshToken;
    private String email;
    private String firstName;
    private String lastName;
    private String role;

    public static Auth of(HttpSession session) {
        return session == null ? null : (Auth) session.getAttribute(KEY);
    }

    /** Starts a session from an auth-service answer: {token, refreshToken, email, firstName, lastName, role}. */
    public static Auth start(HttpSession session, Map<String, Object> answer) {
        Auth auth = new Auth();
        auth.token = str(answer.get("token"));
        auth.refreshToken = str(answer.get("refreshToken"));
        auth.email = str(answer.get("email"));
        auth.firstName = str(answer.get("firstName"));
        auth.lastName = str(answer.get("lastName"));
        auth.role = str(answer.get("role"));
        session.setAttribute(KEY, auth);
        return auth;
    }

    public static void end(HttpSession session) {
        if (session != null) session.removeAttribute(KEY);
    }

    public synchronized void refreshed(Map<String, Object> answer) {
        token = str(answer.get("token"));
        String next = str(answer.get("refreshToken"));
        if (next != null) refreshToken = next;
    }

    public void rename(String first, String last) {
        firstName = first;
        lastName = last;
    }

    private static String str(Object o) {
        return o == null ? null : String.valueOf(o);
    }

    public String getToken() { return token; }
    public String getRefreshToken() { return refreshToken; }
    public String getEmail() { return email; }
    public String getFirstName() { return firstName; }
    public String getLastName() { return lastName; }
    public String getRole() { return role; }
    public boolean isAdmin() { return "ADMIN".equals(role); }
}
