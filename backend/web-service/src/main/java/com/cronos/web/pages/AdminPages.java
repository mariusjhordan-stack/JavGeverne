package com.cronos.web.pages;

import com.cronos.web.gateway.ApiException;
import com.cronos.web.gateway.Gateway;
import com.cronos.web.gateway.SessionExpiredException;
import com.cronos.web.i18n.Formats;
import com.cronos.web.view.Toasts;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** The administration "atelier". Every call is authorised again by the gateway with the administrator's own token. */
@Controller
@RequestMapping("/admin")
public class AdminPages {
    static final List<String[]> SECTIONS = List.of(new String[] {"/admin", "Overview", "layout-dashboard"},
            new String[] {"/admin/products", "Products", "watch"}, new String[] {"/admin/inventory", "Inventory", "boxes"},
            new String[] {"/admin/orders", "Orders", "clipboard-list"}, new String[] {"/admin/payments", "Payments", "credit-card"},
            new String[] {"/admin/customers", "Customers", "users"});
    private static final List<String> STATUSES = List.of("", "PENDING", "PAYMENT_PENDING", "PAYMENT_FAILED", "PAID", "PROCESSING", "SHIPPED",
            "DELIVERED", "CANCELLED", "REFUNDED");

    private final Gateway gateway;
    private final Catalog catalog;

    public AdminPages(Gateway gateway, Catalog catalog) {
        this.gateway = gateway;
        this.catalog = catalog;
    }

    private void frame(Model model) {
        model.addAttribute("sections", SECTIONS);
    }

    @GetMapping
    public String overview(Model model) {
        frame(model);
        try {
            Map<String, Object> orders = gateway.user().map("/api/admin/orders/stats");
            Map<String, Object> payments = gateway.user().map("/api/admin/payments/stats");
            Map<String, Object> inventory = gateway.user().map("/api/admin/inventory/summary");
            Map<String, Object> recent = gateway.user().map("/api/admin/orders", "size", 6);
            Map<String, Object> byStatus = asMap(orders.get("byStatus"));
            int total = num(orders.get("totalOrders"));
            int toFulfil = num(byStatus.get("PAID")) + num(byStatus.get("PROCESSING"));
            int awaiting = num(byStatus.get("PENDING")) + num(byStatus.get("PAYMENT_PENDING"));
            int settled = toFulfil + num(byStatus.get("SHIPPED")) + num(byStatus.get("DELIVERED"));
            Map<String, Object> paymentStates = asMap(payments.get("byStatus"));
            int paymentsTotal = paymentStates.values().stream().mapToInt(AdminPages::num).sum();
            List<?> low = inventory.get("lowStock") instanceof List<?> l ? l : List.of();
            int products = num(inventory.get("totalProducts"));
            model.addAttribute("orders", orders);
            model.addAttribute("payments", payments);
            model.addAttribute("inventory", inventory);
            model.addAttribute("lowStock", low);
            model.addAttribute("recent", Catalog.content(recent));
            model.addAttribute("total", total);
            model.addAttribute("toFulfil", toFulfil);
            model.addAttribute("awaiting", awaiting);
            model.addAttribute("failedPayments", num(byStatus.get("PAYMENT_FAILED")));
            model.addAttribute("settledShare", share(settled, total));
            model.addAttribute("fulfilShare", share(toFulfil, total));
            model.addAttribute("awaitingShare", share(awaiting, total));
            model.addAttribute("stockShare", products == 0 ? 1.0 : 1 - (double) low.size() / products);
            model.addAttribute("paymentStates", paymentStates);
            model.addAttribute("paymentsTotal", paymentsTotal);
            model.addAttribute("failed", false);
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException e) {
            model.addAttribute("failed", true);
        }
        return "admin/overview";
    }

    @GetMapping("/products")
    public String products(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "") String q,
                           @RequestParam(required = false) String edit, Model model, RedirectAttributes flash) {
        frame(model);
        Map<String, Object> data = gateway.user().map("/api/admin/products", "page", page, "q", q, "size", 12, "sort", "name");
        List<Map<String, Object>> list = Catalog.content(data);
        Map<String, Object> editing = null;
        if ("new".equals(edit)) editing = new com.cronos.web.view.Record(Map.of("id", "new", "stock", 0, "movementType", "AUTOMATIC", "featured", false));
        else if (edit != null) {
            editing = list.stream().filter(p -> edit.equals(String.valueOf(p.get("id")))).findFirst().orElse(null);
            if (editing == null) {
                try {
                    editing = gateway.user().map("/api/admin/products/" + edit);
                } catch (SessionExpiredException e) {
                    throw e;
                } catch (ApiException ignored) {
                    editing = null;
                }
            }
        }
        if (editing != null && editing.get("gallery") instanceof List<?> gallery) {
            editing = new com.cronos.web.view.Record(editing);
            editing.put("galleryText", String.join("\n", gallery.stream().map(String::valueOf).toList()));
        }
        model.addAttribute("data", list);
        model.addAttribute("page", page);
        model.addAttribute("totalPages", Catalog.totalPages(data));
        model.addAttribute("q", q);
        model.addAttribute("editing", editing);
        model.addAttribute("brands", catalog.brands());
        model.addAttribute("categories", catalog.categories());
        return "admin/products";
    }

    @PostMapping("/products")
    public String saveProduct(@RequestParam Map<String, String> form, RedirectAttributes flash) {
        String id = form.getOrDefault("id", "new");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", form.get("name"));
        payload.put("referenceNumber", form.getOrDefault("referenceNumber", ""));
        payload.put("brandId", Long.valueOf(form.get("brandId")));
        payload.put("categoryId", Long.valueOf(form.get("categoryId")));
        payload.put("price", Double.valueOf(form.get("price")));
        for (String field : List.of("movementType", "caseMaterial", "caseDiameter", "waterResistance", "dialColor", "description", "imageUrl")) {
            payload.put(field, form.getOrDefault(field, ""));
        }
        payload.put("gallery", Arrays.stream(form.getOrDefault("gallery", "").split("\n")).map(String::trim).filter(s -> !s.isEmpty()).toList());
        payload.put("featured", form.containsKey("featured"));
        try {
            if ("new".equals(id)) {
                payload.put("stock", Integer.valueOf(form.getOrDefault("stock", "0").isBlank() ? "0" : form.get("stock")));
                gateway.user().post("/api/admin/products", payload);
            } else {
                gateway.user().put("/api/admin/products/" + id, payload);
            }
            Toasts.success(flash, "Saved");
            return "redirect:/admin/products";
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException e) {
            Toasts.error(flash, e.messageOr("Could not save the product"));
            return "redirect:/admin/products?edit=" + id;
        }
    }

    @PostMapping("/products/{id}/visibility")
    public String toggle(@PathVariable String id, @RequestParam boolean active, @RequestParam(defaultValue = "/admin/products") String back,
                         RedirectAttributes flash) {
        run(flash, () -> gateway.user().put("/api/admin/products/" + id, Map.of("active", active)));
        return "redirect:" + StorePages.safeBack(back);
    }

    @PostMapping("/products/{id}/stock")
    public String adjust(@PathVariable String id, @RequestParam int delta, @RequestParam(defaultValue = "/admin/products") String back,
                         RedirectAttributes flash) {
        if (delta != 0) run(flash, () -> gateway.user().post("/api/admin/products/" + id + "/stock-adjustments", Map.of("delta", delta, "note", "Manual adjustment")));
        return "redirect:" + StorePages.safeBack(back);
    }

    @GetMapping("/inventory")
    public String inventory(@RequestParam(defaultValue = "0") int page, Model model) {
        frame(model);
        Map<String, Object> summary = gateway.user().map("/api/admin/inventory/summary");
        Map<String, Object> movements = gateway.user().map("/api/admin/inventory/movements", "page", page, "size", 15);
        List<?> low = summary.get("lowStock") instanceof List<?> l ? l : List.of();
        int products = num(summary.get("totalProducts"));
        model.addAttribute("summary", summary);
        model.addAttribute("lowStock", low);
        model.addAttribute("activeShare", share(num(summary.get("activeProducts")), products));
        model.addAttribute("lowShare", share(low.size(), products));
        model.addAttribute("movements", Catalog.content(movements));
        model.addAttribute("page", page);
        model.addAttribute("totalPages", Catalog.totalPages(movements));
        return "admin/inventory";
    }

    @GetMapping("/orders")
    public String orders(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "") String status, Model model,
                         RedirectAttributes flash) {
        frame(model);
        List<Map<String, Object>> list = List.of();
        int pages = 0;
        try {
            Map<String, Object> data = gateway.user().map("/api/admin/orders", "page", page, "size", 15, "status", status);
            list = Catalog.content(data);
            pages = Catalog.totalPages(data);
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException e) {
            model.addAttribute("loadError", true);
        }
        model.addAttribute("data", list);
        model.addAttribute("page", page);
        model.addAttribute("totalPages", pages);
        model.addAttribute("status", status);
        model.addAttribute("statuses", STATUSES);
        return "admin/orders";
    }

    @GetMapping("/orders/{id}")
    public String order(@PathVariable String id, Model model) {
        frame(model);
        Map<String, Object> order = null;
        try {
            order = gateway.user().map("/api/admin/orders/" + id);
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException ignored) {
            // "Order not found."
        }
        model.addAttribute("order", order);
        return "admin/order";
    }

    @PostMapping("/orders/{id}/status")
    public String move(@PathVariable String id, @RequestParam String status, RedirectAttributes flash) {
        try {
            gateway.user().put("/api/admin/orders/" + id + "/status", Map.of("status", status));
            String label = Formats.ORDER_STATUS.containsKey(status) ? Formats.ORDER_STATUS.get(status).label().toLowerCase() : status;
            Toasts.add(flash, "success", "Order is now", label);
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException e) {
            Toasts.error(flash, e.messageOr("Something went wrong. Please try again."));
        }
        return "redirect:/admin/orders/" + id;
    }

    @GetMapping("/payments")
    public String payments(@RequestParam(defaultValue = "0") int page, Model model) {
        frame(model);
        Map<String, Object> data = quiet(() -> gateway.user().map("/api/admin/payments", "page", page, "size", 15));
        model.addAttribute("data", Catalog.content(data));
        model.addAttribute("page", page);
        model.addAttribute("totalPages", Catalog.totalPages(data));
        return "admin/payments";
    }

    @GetMapping("/customers")
    public String customers(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "") String q, Model model) {
        frame(model);
        Map<String, Object> data = quiet(() -> gateway.user().map("/api/admin/users", "page", page, "size", 15, "q", q));
        model.addAttribute("data", Catalog.content(data));
        model.addAttribute("page", page);
        model.addAttribute("totalPages", Catalog.totalPages(data));
        model.addAttribute("q", q);
        return "admin/customers";
    }

    @GetMapping("/customers/{id}")
    public String customer(@PathVariable String id, Model model) {
        frame(model);
        Map<String, Object> customer = quiet(() -> gateway.user().map("/api/admin/users/" + id));
        model.addAttribute("customer", customer);
        model.addAttribute("orders", customer == null ? List.of()
                : Catalog.content(quiet(() -> gateway.user().map("/api/admin/orders", "userId", id, "size", 20))));
        return "admin/customer";
    }

    private static void run(RedirectAttributes flash, Runnable call) {
        try {
            call.run();
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException e) {
            Toasts.error(flash, e.messageOr("Something went wrong. Please try again."));
        }
    }

    private static Map<String, Object> quiet(Supplier<Map<String, Object>> call) {
        try {
            return call.get();
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException e) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> m ? new com.cronos.web.view.Record((Map<String, Object>) m) : new com.cronos.web.view.Record();
    }

    static int num(Object value) {
        return value instanceof Number n ? n.intValue() : 0;
    }

    private static double share(int part, int whole) {
        return whole == 0 ? 0 : (double) part / whole;
    }
}
