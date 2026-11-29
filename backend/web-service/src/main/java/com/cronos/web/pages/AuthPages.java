package com.cronos.web.pages;

import com.cronos.web.gateway.ApiException;
import com.cronos.web.gateway.Gateway;
import com.cronos.web.i18n.Translations;
import com.cronos.web.session.Auth;
import com.cronos.web.session.Visitor;
import com.cronos.web.view.Toasts;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Map;

/** Sign-in (e-mail or Google), registration and sign-out. The session is created here, never in the browser. */
@Controller
public class AuthPages {
    private final Gateway gateway;
    private final Translations translations;

    public AuthPages(Gateway gateway, Translations translations) {
        this.gateway = gateway;
        this.translations = translations;
    }

    @GetMapping("/login")
    public String login(@RequestParam(defaultValue = "/") String from, HttpServletRequest request, Model model) {
        if (Auth.of(request.getSession(false)) != null) return "redirect:" + StorePages.safeBack(from);
        model.addAttribute("from", StorePages.safeBack(from));
        model.addAttribute("email", "");
        return "pages/login";
    }

    @PostMapping("/login")
    public String signIn(@RequestParam String email, @RequestParam String password, @RequestParam(defaultValue = "/") String from,
                         HttpServletRequest request, Model model, RedirectAttributes flash) {
        try {
            Map<String, Object> answer = gateway.pub().post("/api/auth/login", Gateway.body("email", email, "password", password));
            start(request, answer);
        } catch (ApiException e) {
            model.addAttribute("from", StorePages.safeBack(from));
            model.addAttribute("email", email);
            model.addAttribute("error", e.messageOr(translations.of(Visitor.language(request)).get("Invalid email or password")));
            return "pages/login";
        }
        Toasts.success(flash, "Welcome back");
        return "redirect:" + StorePages.safeBack(from);
    }

    @GetMapping("/register")
    public String register(HttpServletRequest request, Model model) {
        if (Auth.of(request.getSession(false)) != null) return "redirect:/";
        model.addAttribute("form", Map.of());
        return "pages/register";
    }

    @PostMapping("/register")
    public String create(@RequestParam String firstName, @RequestParam String lastName, @RequestParam String email,
                         @RequestParam String password, @RequestParam String confirmPassword,
                         HttpServletRequest request, Model model, RedirectAttributes flash) {
        var t = translations.of(Visitor.language(request));
        String error = null;
        if (!password.equals(confirmPassword)) error = t.get("Passwords do not match");
        else if (password.length() < 8) error = t.get("Password must be at least 8 characters");
        if (error == null) {
            try {
                start(request, gateway.pub().post("/api/auth/register",
                        Gateway.body("firstName", firstName, "lastName", lastName, "email", email, "password", password)));
            } catch (ApiException e) {
                error = e.messageOr(t.get("Registration failed"));
            }
        }
        if (error != null) {
            model.addAttribute("form", Map.of("firstName", firstName, "lastName", lastName, "email", email));
            model.addAttribute("error", error);
            return "pages/register";
        }
        Toasts.success(flash, "Account created successfully");
        return "redirect:/";
    }

    /** The Google pop-up runs in the page (Firebase); its ID token is checked by auth-service, which answers with a session. */
    @PostMapping("/login/google")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> google(@RequestBody Map<String, String> body, HttpServletRequest request) {
        try {
            start(request, gateway.pub().post("/api/auth/google", Gateway.body("idToken", body.get("idToken"))));
            return ResponseEntity.ok(Map.of("ok", true));
        } catch (ApiException e) {
            return ResponseEntity.status(e.unreachable() ? 502 : e.status())
                    .body(Map.of("error", e.messageOr("Google sign-in failed. Please try again."), "code", e.code() == null ? "" : e.code()));
        }
    }

    @PostMapping("/logout")
    public String logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        Auth auth = Auth.of(session);
        if (auth != null && auth.getRefreshToken() != null) {
            try {
                gateway.pub().post("/api/auth/logout", Gateway.body("refreshToken", auth.getRefreshToken()));
            } catch (ApiException ignored) {
                // the local session ends either way
            }
        }
        if (session != null) session.invalidate();
        return "redirect:/";
    }

    /** A new session id on every sign-in, so an id seen before signing in is worth nothing afterwards. */
    private static void start(HttpServletRequest request, Map<String, Object> answer) {
        request.getSession(true);
        request.changeSessionId();
        Auth.start(request.getSession(), answer);
    }
}
