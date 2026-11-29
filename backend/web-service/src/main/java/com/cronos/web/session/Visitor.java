package com.cronos.web.session;

import com.cronos.web.i18n.Formats;
import com.cronos.web.i18n.Translations;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * What the visitor chose, kept in cookies so it lasts between visits like localStorage did: language, currency,
 * time zone (written by the page's script), the bag and the watches to compare. The bag holds only product ids and
 * quantities: names and prices are always read again from the catalogue.
 */
public final class Visitor {
    public static final String LANGUAGE = "cronos-language";
    public static final String CURRENCY = "cronos-currency";
    public static final String ZONE = "cronos-tz";
    public static final String CART = "cronos-cart";
    public static final String COMPARE = "cronos-compare";
    public static final int MAX_COMPARE = 3;
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9-]{1,64}");
    private static final Duration YEAR = Duration.ofDays(365);

    private Visitor() { }

    public static String language(HttpServletRequest request) {
        String value = cookie(request, LANGUAGE);
        return Translations.supported(value) ? value : Translations.DEFAULT;
    }

    public static String currency(HttpServletRequest request) {
        String value = cookie(request, CURRENCY);
        return Formats.CURRENCIES.stream().anyMatch(c -> c.code().equals(value)) ? value : Formats.DEFAULT_CURRENCY;
    }

    public static ZoneId zone(HttpServletRequest request) {
        String value = cookie(request, ZONE);
        try {
            return value == null ? ZoneId.of("America/Lima") : ZoneId.of(value);
        } catch (DateTimeException e) {
            return ZoneId.of("America/Lima");
        }
    }

    /** productId → quantity, in the order the pieces were added. */
    public static Map<String, Integer> cart(HttpServletRequest request) {
        Map<String, Integer> items = new LinkedHashMap<>();
        String value = cookie(request, CART);
        if (value == null) return items;
        for (String part : value.split("[,|]")) {
            String[] pair = part.split(":");
            if (pair.length != 2 || !ID.matcher(pair[0]).matches()) continue;
            try {
                int quantity = Integer.parseInt(pair[1]);
                if (quantity > 0 && quantity < 1000) items.merge(pair[0], quantity, Integer::sum);
            } catch (NumberFormatException ignored) {
                // a hand-edited cookie loses only the broken entry
            }
        }
        return items;
    }

    public static int cartCount(HttpServletRequest request) {
        return cart(request).values().stream().mapToInt(Integer::intValue).sum();
    }

    public static void saveCart(HttpServletResponse response, Map<String, Integer> items) {
        List<String> parts = new ArrayList<>();
        items.forEach((id, quantity) -> { if (quantity > 0) parts.add(id + ":" + quantity); });
        write(response, CART, String.join("|", parts));
    }

    public static List<String> compare(HttpServletRequest request) {
        List<String> ids = new ArrayList<>();
        String value = cookie(request, COMPARE);
        if (value == null) return ids;
        for (String id : value.split("[,|]")) {
            if (ID.matcher(id).matches() && !ids.contains(id) && ids.size() < MAX_COMPARE) ids.add(id);
        }
        return ids;
    }

    public static void saveCompare(HttpServletResponse response, List<String> ids) {
        write(response, COMPARE, String.join("|", ids));
    }

    public static void write(HttpServletResponse response, String name, String value) {
        Cookie cookie = new Cookie(name, URLEncoder.encode(value, StandardCharsets.UTF_8));
        cookie.setPath("/");
        cookie.setMaxAge(value.isEmpty() ? 0 : (int) YEAR.toSeconds());
        cookie.setAttribute("SameSite", "Lax");
        response.addCookie(cookie);
    }

    public static String cookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) return null;
        for (Cookie cookie : cookies) {
            if (cookie.getName().equals(name)) return URLDecoder.decode(cookie.getValue(), StandardCharsets.UTF_8);
        }
        return null;
    }
}
