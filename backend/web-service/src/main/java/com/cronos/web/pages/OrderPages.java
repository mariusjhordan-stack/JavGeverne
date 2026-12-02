package com.cronos.web.pages;

import com.cronos.web.gateway.ApiException;
import com.cronos.web.gateway.Gateway;
import com.cronos.web.gateway.SessionExpiredException;
import com.cronos.web.session.Visitor;
import com.cronos.web.view.Toasts;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.math.BigDecimal;
import java.util.Locale;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** Checkout, the return from the payment provider, and the customer's orders. Prices are always decided by the server. */
@Controller
public class OrderPages {
    private static final Set<String> SETTLED = Set.of("PAID", "PROCESSING", "SHIPPED", "DELIVERED", "PAYMENT_FAILED", "CANCELLED", "REFUNDED");
    private static final Set<String> PAID = Set.of("PAID", "PROCESSING", "SHIPPED", "DELIVERED");
    private static final List<String> ADDRESS = List.of("recipient", "line1", "city", "region", "postalCode", "country");
    private static final int ATTEMPTS = 8;

    private final Gateway gateway;
    private final Catalog catalog;

    public OrderPages(Gateway gateway, Catalog catalog) {
        this.gateway = gateway;
        this.catalog = catalog;
    }

    static String formatAddress(Map<String, ?> a) {
        String place = Stream.of(a.get("city"), a.get("region"), a.get("postalCode")).filter(OrderPages::filled).map(String::valueOf)
                .collect(Collectors.joining(" "));
        return Stream.of(a.get("recipient"), a.get("line1"), a.get("line2"), place, a.get("country"), a.get("phone"))
                .filter(OrderPages::filled).map(String::valueOf).collect(Collectors.joining(", "));
    }

    private static boolean filled(Object o) {
        return o != null && !String.valueOf(o).isBlank();
    }

    @GetMapping("/checkout")
    public String checkout(HttpServletRequest request, HttpServletResponse response, Model model) {
        List<Map<String, Object>> addresses = AccountPages.quietly(() -> gateway.user().list("/api/auth/addresses"));
        Map<String, Object> preferred = addresses.stream().filter(a -> Boolean.TRUE.equals(a.get("defaultAddress"))).findFirst()
                .orElse(addresses.isEmpty() ? null : addresses.get(0));
        return checkoutPage(request, response, model, addresses, preferred == null ? "new" : String.valueOf(preferred.get("id")), Map.of(), null);
    }

    private String checkoutPage(HttpServletRequest request, HttpServletResponse response, Model model, List<Map<String, Object>> addresses,
                                String selected, Map<String, String> address, String error) {
        List<Map<String, Object>> items = BagPages.items(catalog, request, response);
        model.addAttribute("items", items);
        model.addAttribute("total", BagPages.total(items));
        model.addAttribute("saved", addresses.stream().map(a -> {
            Map<String, Object> copy = new com.cronos.web.view.Record(a);
            copy.put("text", formatAddress(a));
            return copy;
        }).toList());
        model.addAttribute("selected", selected);
        model.addAttribute("address", address);
        model.addAttribute("error", error);
        return "pages/checkout";
    }

    @PostMapping("/checkout")
    public String placeOrder(@RequestParam(defaultValue = "new") String address, @RequestParam Map<String, String> form,
                             HttpServletRequest request, HttpServletResponse response, Model model, RedirectAttributes flash) {
        List<Map<String, Object>> addresses = AccountPages.quietly(() -> gateway.user().list("/api/auth/addresses"));
        Map<String, ?> chosen;
        Map<String, String> typed = new LinkedHashMap<>();
        for (String field : ADDRESS) typed.put(field, form.getOrDefault(field, "").trim());
        if ("new".equals(address)) chosen = typed;
        else chosen = addresses.stream().filter(a -> address.equals(String.valueOf(a.get("id")))).findFirst().orElse(null);
        if (chosen == null || !filled(chosen.get("recipient")) || !filled(chosen.get("line1")) || !filled(chosen.get("city")) || !filled(chosen.get("country"))) {
            return checkoutPage(request, response, model, addresses, address, typed, "Please complete the shipping address.");
        }
        Map<String, Integer> cart = Visitor.cart(request);
        if (cart.isEmpty()) return "redirect:/checkout";
        List<Map<String, Object>> items = new ArrayList<>();
        cart.forEach((id, quantity) -> items.add(StorePages.mapOf("productId", id, "quantity", quantity)));

        Map<String, Object> order;
        try {
            // Only ids and quantities are sent: the server prices the order from the catalogue.
            order = gateway.user().post("/api/orders", Gateway.body("items", items, "shippingAddress", formatAddress(chosen), "language", Visitor.language(request)));
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException e) {
            return checkoutPage(request, response, model, addresses, address, typed, e.messageOr("We could not place your order."));
        }
        Visitor.saveCart(response, Map.of());
        String id = String.valueOf(order.get("id"));
        try {
            Map<String, Object> checkout = gateway.user().post("/api/payments/preference", Gateway.body("orderId", id,
                    "returnOrigin", origin(request)));
            return "redirect:" + checkout.get("checkoutUrl");
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException e) {
            Toasts.info(flash, "PAYMENT_PROVIDER_NOT_CONFIGURED".equals(e.code())
                    ? "Your order is reserved. Online payment is not available right now."
                    : "Your order is reserved, but payment could not be started. You can pay from the order page.");
            return "redirect:/orders/" + id;
        }
    }

    private static String origin(HttpServletRequest request) {
        int port = request.getServerPort();
        return request.getScheme() + "://" + request.getServerName()
                + (("http".equals(request.getScheme()) && port == 80) || ("https".equals(request.getScheme()) && port == 443)
                ? "" : ":" + port);
    }

    private static String validId(String value) {
        try { return UUID.fromString(value).toString(); }
        catch (RuntimeException e) { return null; }
    }

    private boolean syncQuietly(String id) {
        try {
            gateway.user().post("/api/payments/order/" + id + "/sync", null);
            return true;
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException e) {
            return e.notFound(); // an order may exist before any payment session was started
        }
    }

    /**
     * Where the payment provider sends the customer back. Nothing in the address is believed: the server is asked to
     * verify the payment with the provider, and the order's real status is shown. Until it settles the page looks again.
     */
    @GetMapping("/checkout/{outcome}")
    public String result(@PathVariable String outcome, @RequestParam(required = false) String order,
                         @RequestParam(name = "external_reference", required = false) String reference,
                         @RequestParam(defaultValue = "1") int attempt, Model model) {
        String id = validId(filled(order) ? order : reference);
        model.addAttribute("outcome", outcome);
        if (id == null) {
            model.addAttribute("state", "missing");
            return "pages/checkout-result";
        }
        // Read the owned order first, so a foreign or nonexistent id cannot trigger a payment sync.
        Map<String, Object> current;
        try {
            current = gateway.user().map("/api/orders/" + id);
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException e) {
            model.addAttribute("state", e.notFound() ? "missing" : "unavailable");
            return "pages/checkout-result";
        }
        boolean verified = syncQuietly(id);
        if (verified) {
            try { current = gateway.user().map("/api/orders/" + id); }
            catch (SessionExpiredException e) { throw e; }
            catch (ApiException e) { verified = false; }
        }
        String status = String.valueOf(current.get("status"));
        boolean done = SETTLED.contains(status) || attempt >= ATTEMPTS || !verified;
        model.addAttribute("state", done ? "done" : "checking");
        model.addAttribute("order", current);
        model.addAttribute("verified", verified);
        model.addAttribute("paid", PAID.contains(status));
        model.addAttribute("failed", Set.of("PAYMENT_FAILED", "CANCELLED", "REFUNDED").contains(status));
        model.addAttribute("receiptAvailable", PAID.contains(status));
        model.addAttribute("nextUrl", done ? null : "/checkout/" + ("success".equals(outcome) ? "success" : "cancel") + "?order=" + id + "&attempt=" + (attempt + 1));
        return "pages/checkout-result";
    }

    @GetMapping("/orders")
    public String orders(Model model) {
        List<Map<String, Object>> orders = null;
        try {
            orders = gateway.user().list("/api/orders");
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException ignored) {
            // shown as an error message
        }
        model.addAttribute("orders", orders == null ? List.of() : orders);
        model.addAttribute("failed", orders == null);
        return "pages/orders";
    }

    @GetMapping("/orders/{id}")
    public String order(@PathVariable String id, HttpServletResponse response, Model model) {
        Map<String, Object> order = ownedOrder(id, response);
        boolean verified = true;
        if (order != null && awaiting(order)) {
            verified = syncQuietly(id);
            if (verified) {
                try { order = gateway.user().map("/api/orders/" + id); }
                catch (SessionExpiredException e) { throw e; }
                catch (ApiException e) { verified = false; }
            }
        }
        Map<String, Object> payment = null;
        boolean paymentUnavailable = false;
        if (order != null) {
            try {
                payment = gateway.user().map("/api/payments/order/" + id);
            } catch (SessionExpiredException e) {
                throw e;
            } catch (ApiException e) {
                paymentUnavailable = !e.notFound();
            }
        }
        model.addAttribute("order", order);
        model.addAttribute("payment", payment);
        model.addAttribute("loadFailed", order == null && response.getStatus() == 502);
        model.addAttribute("paymentUnavailable", paymentUnavailable);
        model.addAttribute("verificationUnavailable", !verified);
        if (order != null) {
            String status = String.valueOf(order.get("status"));
            model.addAttribute("payable", verified && ("PENDING".equals(status) || "PAYMENT_PENDING".equals(status) || "PAYMENT_FAILED".equals(status)));
            model.addAttribute("receiptAvailable", PAID.contains(status));
            model.addAttribute("stopped", "CANCELLED".equals(status) || "REFUNDED".equals(status));
            model.addAttribute("timeline", Timeline.of(order));
        }
        return "pages/order";
    }

    private Map<String, Object> ownedOrder(String id, HttpServletResponse response) {
        if (validId(id) == null) { response.setStatus(404); return null; }
        try { return gateway.user().map("/api/orders/" + id); }
        catch (SessionExpiredException e) { throw e; }
        catch (ApiException e) { response.setStatus(e.notFound() ? 404 : 502); return null; }
    }

    private static boolean awaiting(Map<String, Object> order) {
        return Set.of("PENDING", "PAYMENT_PENDING", "PAYMENT_FAILED").contains(String.valueOf(order.get("status")));
    }

    @GetMapping("/orders/{id}/receipt")
    public String receipt(@PathVariable String id, HttpServletRequest request, HttpServletResponse response,
                          Model model, RedirectAttributes flash) {
        Map<String, Object> order = ownedOrder(id, response);
        if (order == null) {
            model.addAttribute("order", null);
            model.addAttribute("loadFailed", response.getStatus() == 502);
            return "pages/order";
        }
        if (!PAID.contains(String.valueOf(order.get("status")))) {
            Toasts.info(flash, "A receipt is available after payment is confirmed.");
            return "redirect:/orders/" + id;
        }
        Map<String, Object> payment = null;
        try { payment = gateway.user().map("/api/payments/order/" + id); }
        catch (SessionExpiredException e) { throw e; }
        catch (ApiException ignored) { }
        String rawId = String.valueOf(order.get("id"));
        model.addAttribute("receiptNumber", "B001-" + rawId.substring(0, Math.min(8, rawId.length())).toUpperCase(Locale.ROOT));
        model.addAttribute("order", order);
        model.addAttribute("payment", payment);
        model.addAttribute("customerName", AuthName.of(request, order));
        BigDecimal subtotal = com.cronos.web.i18n.Formats.decimal(order.get("subtotal"));
        BigDecimal tax = com.cronos.web.i18n.Formats.decimal(order.get("tax"));
        BigDecimal total = com.cronos.web.i18n.Formats.decimal(order.get("total"));
        model.addAttribute("shipping", total.subtract(subtotal).subtract(tax).max(BigDecimal.ZERO));
        model.addAttribute("hasTax", tax.signum() > 0);
        return "pages/receipt";
    }

    private static final class AuthName {
        static String of(HttpServletRequest request, Map<String, Object> order) {
            com.cronos.web.session.Auth auth = com.cronos.web.session.Auth.of(request.getSession(false));
            String email = order.get("userEmail") == null ? "" : String.valueOf(order.get("userEmail"));
            if (auth != null && email.equalsIgnoreCase(auth.getEmail())) {
                String name = ((auth.getFirstName() == null ? "" : auth.getFirstName()) + " "
                        + (auth.getLastName() == null ? "" : auth.getLastName())).trim();
                if (!name.isBlank()) return name;
            }
            String address = order.get("shippingAddress") == null ? "" : String.valueOf(order.get("shippingAddress"));
            String recipient = address.split(",", 2)[0].trim();
            return recipient.isBlank() ? email : recipient;
        }
    }

    @PostMapping("/orders/{id}/pay")
    public String pay(@PathVariable String id, HttpServletRequest request, HttpServletResponse response, RedirectAttributes flash) {
        Map<String, Object> order = ownedOrder(id, response);
        if (order == null) return "redirect:/orders";
        if (PAID.contains(String.valueOf(order.get("status")))) {
            Toasts.info(flash, "This order is already paid.");
            return "redirect:/orders/" + id;
        }
        try {
            Map<String, Object> checkout = gateway.user().post("/api/payments/preference", Gateway.body("orderId", id,
                    "returnOrigin", origin(request)));
            return "redirect:" + checkout.get("checkoutUrl");
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException e) {
            Toasts.error(flash, "PAYMENT_PROVIDER_NOT_CONFIGURED".equals(e.code()) ? "Online payment is not available right now."
                    : e.messageOr("Payment could not be started"));
            return "redirect:/orders/" + id;
        }
    }

    @PostMapping("/orders/{id}/cancel")
    public String cancel(@PathVariable String id, RedirectAttributes flash) {
        try {
            gateway.user().post("/api/orders/" + id + "/cancel", null);
            Toasts.success(flash, "Order cancelled");
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException e) {
            Toasts.error(flash, e.messageOr("This order could not be cancelled"));
        }
        return "redirect:/orders/" + id;
    }

    /** The order's progress as six steps (the backend's OrderStatus values), with when each was reached. */
    public record Timeline(List<Step> steps) {
        public record Step(int number, String label, boolean done, boolean current, boolean lineDone, boolean last, Object at) { }

        private static final String[][] STEPS = {{"PENDING", "Order placed"}, {"PAYMENT_PENDING", "Payment pending"}, {"PAID", "Payment approved"},
                {"PROCESSING", "Preparing"}, {"SHIPPED", "Shipped"}, {"DELIVERED", "Delivered"}};
        private static final Map<String, Integer> RANK = Map.of("PENDING", 0, "PAYMENT_FAILED", 1, "PAYMENT_PENDING", 1, "PAID", 2,
                "PROCESSING", 3, "SHIPPED", 4, "DELIVERED", 5);

        @SuppressWarnings("unchecked")
        static Timeline of(Map<String, Object> order) {
            Map<String, Object> reachedAt = new HashMap<>();
            if (order.get("history") instanceof List<?> history) {
                for (Object h : history) {
                    if (h instanceof Map<?, ?> step) reachedAt.put(String.valueOf(step.get("to")), step.get("at"));
                }
            }
            String status = String.valueOf(order.get("status"));
            boolean stopped = "CANCELLED".equals(status) || "REFUNDED".equals(status);
            int rank = stopped
                    ? reachedAt.keySet().stream().filter(RANK::containsKey).mapToInt(RANK::get).max().orElse(0)
                    : RANK.getOrDefault(status, 0);
            List<Step> steps = new ArrayList<>();
            for (int i = 0; i < STEPS.length; i++) {
                boolean done = i < rank || (i == rank && (i == 0 || status.equals(STEPS[i][0]) || rank > 1));
                boolean current = !stopped && i == rank;
                Object at = reachedAt.get(STEPS[i][0]);
                if (at == null && i == 0) at = order.get("createdAt");
                steps.add(new Step(i + 1, STEPS[i][1], done, current, i < rank, i == STEPS.length - 1, (done || current) ? at : null));
            }
            return new Timeline(steps.stream().filter(Objects::nonNull).toList());
        }
    }
}
