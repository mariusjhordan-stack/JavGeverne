package com.cronos.web.pages;

import com.cronos.web.gateway.ApiException;
import com.cronos.web.gateway.Gateway;
import com.cronos.web.session.Auth;
import com.cronos.web.view.Toasts;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** The customer's profile: details, password, addresses, saved watches, try-on photos and messages. */
@Controller
public class AccountPages {
    private static final List<String> ADDRESS_FIELDS = List.of("label", "recipient", "line1", "line2", "city", "region", "postalCode", "country", "phone");

    private final Gateway gateway;

    public AccountPages(Gateway gateway) {
        this.gateway = gateway;
    }

    @GetMapping("/profile")
    public String profile(@RequestParam(required = false) String address, Model model) {
        Map<String, Object> profile = gateway.user().map("/api/auth/profile");
        List<Map<String, Object>> addresses = quietly(() -> gateway.user().list("/api/auth/addresses"));
        model.addAttribute("profile", profile);
        model.addAttribute("addresses", addresses);
        model.addAttribute("favorites", quietly(() -> gateway.user().list("/api/favorites")));
        List<Map<String, Object>> notices = quietly(() -> gateway.user().list("/api/notifications"));
        model.addAttribute("notices", notices.subList(0, Math.min(8, notices.size())));
        model.addAttribute("photos", quietly(() -> gateway.user().list("/api/tryon/photos")));
        Map<String, Object> editing = null;
        if ("new".equals(address)) {
            editing = new com.cronos.web.view.Record();
            editing.put("id", "new");
        }
        else if (address != null) editing = addresses.stream().filter(a -> address.equals(String.valueOf(a.get("id")))).findFirst().orElse(null);
        model.addAttribute("editing", editing);
        return "pages/profile";
    }

    @PostMapping("/profile")
    public String saveProfile(@RequestParam String firstName, @RequestParam String lastName, @RequestParam(defaultValue = "") String phone,
                              HttpServletRequest request, RedirectAttributes flash) {
        try {
            Map<String, Object> saved = gateway.user().put("/api/auth/profile", Gateway.body("firstName", firstName, "lastName", lastName, "phone", phone));
            Auth auth = Auth.of(request.getSession(false));
            if (auth != null && saved != null) auth.rename(String.valueOf(saved.get("firstName")), String.valueOf(saved.get("lastName")));
            Toasts.success(flash, "Profile updated");
        } catch (ApiException e) {
            Toasts.error(flash, e.messageOr("Something went wrong. Please try again."));
        }
        return "redirect:/profile";
    }

    @PostMapping("/profile/password")
    public String password(@RequestParam String currentPassword, @RequestParam String newPassword, RedirectAttributes flash) {
        try {
            gateway.user().put("/api/auth/password", Gateway.body("currentPassword", currentPassword, "newPassword", newPassword));
            Toasts.success(flash, "Password changed. Other devices were signed out.");
        } catch (ApiException e) {
            if (e instanceof com.cronos.web.gateway.SessionExpiredException) throw e;
            Toasts.error(flash, e.messageOr("Something went wrong. Please try again."));
        }
        return "redirect:/profile";
    }

    @PostMapping("/profile/addresses")
    public String saveAddress(@RequestParam(defaultValue = "new") String id, @RequestParam Map<String, String> form, RedirectAttributes flash) {
        Map<String, Object> body = new HashMap<>();
        for (String field : ADDRESS_FIELDS) body.put(field, form.getOrDefault(field, ""));
        body.put("defaultAddress", form.containsKey("defaultAddress"));
        try {
            if ("new".equals(id)) gateway.user().post("/api/auth/addresses", body);
            else gateway.user().put("/api/auth/addresses/" + id, body);
            Toasts.success(flash, "Address saved");
            return "redirect:/profile";
        } catch (ApiException e) {
            if (e instanceof com.cronos.web.gateway.SessionExpiredException) throw e;
            Toasts.error(flash, e.messageOr("Something went wrong. Please try again."));
            return "redirect:/profile?address=" + id;
        }
    }

    @PostMapping("/profile/addresses/{id}/delete")
    public String deleteAddress(@PathVariable String id, RedirectAttributes flash) {
        try {
            gateway.user().delete("/api/auth/addresses/" + id);
        } catch (ApiException e) {
            if (e instanceof com.cronos.web.gateway.SessionExpiredException) throw e;
            Toasts.error(flash, e.messageOr("Something went wrong. Please try again."));
        }
        return "redirect:/profile";
    }

    @PostMapping("/profile/favorites/{id}/delete")
    public String removeFavorite(@PathVariable String id) {
        gateway.user().delete("/api/favorites/" + id);
        return "redirect:/profile";
    }

    @PostMapping("/profile/photos/{id}/delete")
    public String deletePhoto(@PathVariable String id, RedirectAttributes flash) {
        try {
            gateway.user().delete("/api/tryon/photos/" + id);
        } catch (ApiException e) {
            if (e instanceof com.cronos.web.gateway.SessionExpiredException) throw e;
            Toasts.error(flash, e.messageOr("Something went wrong. Please try again."));
        }
        return "redirect:/profile#pruebas";
    }

    static <T> List<T> quietly(Supplier<List<T>> call) {
        return Catalog.quietly(call);
    }
}
