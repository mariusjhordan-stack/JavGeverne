package com.cronos.web.pages;

import com.cronos.web.gateway.ApiException;
import com.cronos.web.i18n.Formats;
import com.cronos.web.session.Visitor;
import com.cronos.web.view.Toasts;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * The bag and the comparison. Both live in cookies; the page's script updates them at once when a button is pressed
 * (as localStorage did), and these forms do the same work when scripts are off.
 */
@Controller
public class BagPages {
    private final Catalog catalog;

    public BagPages(Catalog catalog) {
        this.catalog = catalog;
    }

    /** The bag's pieces with today's catalogue details; a piece that no longer exists is dropped. */
    static List<Map<String, Object>> items(Catalog catalog, HttpServletRequest request, HttpServletResponse response) {
        Map<String, Integer> cart = Visitor.cart(request);
        List<Map<String, Object>> items = new ArrayList<>();
        Map<String, Integer> kept = new LinkedHashMap<>();
        cart.forEach((id, quantity) -> {
            try {
                Map<String, Object> p = catalog.product(id);
                items.add(StorePages.mapOf("productId", id, "name", p.get("name"), "price", p.get("price"), "currency", p.get("currency"),
                        "image", p.get("imageUrl"), "brandName", p.get("brandName"), "stock", p.get("stock"), "quantity", quantity,
                        "lineTotal", Formats.decimal(p.get("price")).multiply(BigDecimal.valueOf(quantity))));
                kept.put(id, quantity);
            } catch (ApiException e) {
                if (!e.notFound() && e.status() != 400) {
                    kept.put(id, quantity); // the catalogue is down: keep the piece for later
                }
            }
        });
        if (!kept.equals(cart) && response != null) Visitor.saveCart(response, kept);
        return items;
    }

    static BigDecimal total(List<Map<String, Object>> items) {
        return items.stream().map(i -> (BigDecimal) i.get("lineTotal")).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @GetMapping("/cart")
    public String cart(HttpServletRequest request, HttpServletResponse response, Model model) {
        List<Map<String, Object>> items = items(catalog, request, response);
        model.addAttribute("items", items);
        model.addAttribute("total", total(items));
        return "pages/cart";
    }

    @PostMapping("/cart/add")
    public String add(@RequestParam String productId, @RequestParam(defaultValue = "1") int quantity, @RequestParam(defaultValue = "/cart") String back,
                      HttpServletRequest request, HttpServletResponse response, RedirectAttributes flash) {
        Map<String, Integer> cart = Visitor.cart(request);
        cart.merge(productId, Math.max(1, quantity), Integer::sum);
        Visitor.saveCart(response, cart);
        Toasts.add(flash, "success", "added to your bag", null);
        return "redirect:" + StorePages.safeBack(back);
    }

    @PostMapping("/cart/update")
    public String update(@RequestParam String productId, @RequestParam int quantity, HttpServletRequest request, HttpServletResponse response) {
        Map<String, Integer> cart = Visitor.cart(request);
        if (quantity <= 0) cart.remove(productId);
        else if (cart.containsKey(productId)) cart.put(productId, quantity);
        Visitor.saveCart(response, cart);
        return "redirect:/cart";
    }

    @PostMapping("/cart/remove")
    public String remove(@RequestParam String productId, HttpServletRequest request, HttpServletResponse response) {
        Map<String, Integer> cart = Visitor.cart(request);
        cart.remove(productId);
        Visitor.saveCart(response, cart);
        return "redirect:/cart";
    }

    @GetMapping("/compare")
    public String compare(@RequestParam(required = false) String pick, @RequestParam(defaultValue = "") String q,
                          HttpServletRequest request, HttpServletResponse response, Model model) {
        List<String> ids = Visitor.compare(request);
        List<String> kept = new ArrayList<>();
        List<Map<String, Object>> selected = new ArrayList<>();
        for (String id : ids) {
            try {
                selected.add(catalog.product(id));
                kept.add(id);
            } catch (ApiException e) {
                if (!e.notFound() && e.status() != 400) kept.add(id);
            }
        }
        if (!kept.equals(ids)) Visitor.saveCompare(response, kept);
        List<Map<String, Object>> slots = new ArrayList<>(selected);
        while (slots.size() < Visitor.MAX_COMPARE) slots.add(null);

        Formats fmt = new Formats(Visitor.language(request), Visitor.currency(request), Visitor.zone(request));
        List<Map.Entry<String, Function<Map<String, Object>, Object>>> rows = List.of(
                Map.entry("Brand", p -> p.get("brandName")),
                Map.entry("Reference", p -> p.get("referenceNumber")),
                Map.entry("Price", p -> fmt.money(p.get("price"), (String) p.get("currency"))),
                Map.entry("Movement", p -> p.get("movementType") == null ? null : String.valueOf(p.get("movementType")).toLowerCase()),
                Map.entry("Case material", p -> p.get("caseMaterial")),
                Map.entry("Case diameter", p -> fmt.withUnit(p.get("caseDiameter"), "mm")),
                Map.entry("Water resistance", p -> p.get("waterResistance")),
                Map.entry("Crystal", p -> p.get("crystalType")),
                Map.entry("Dial", p -> p.get("dialColor")),
                Map.entry("Strap", p -> p.get("strapMaterial")),
                Map.entry("Power reserve", p -> p.get("powerReserve")),
                Map.entry("Availability", p -> Catalog.stock(p) > 0 ? "In stock" : "Out of stock"));
        List<Map<String, Object>> table = new ArrayList<>();
        for (var row : rows) {
            List<String> values = selected.stream().map(p -> {
                Object v = row.getValue().apply(p);
                return v == null || String.valueOf(v).isBlank() ? "—" : String.valueOf(v);
            }).toList();
            table.add(StorePages.mapOf("label", row.getKey(), "values", values));
        }

        List<Map<String, Object>> choices = List.of();
        if (pick != null) {
            try {
                choices = Catalog.content(catalog.products("size", 120, "q", q, "sort", "name")).stream()
                        .filter(p -> !kept.contains(String.valueOf(p.get("id")))).toList();
            } catch (ApiException ignored) {
                // an empty list says it all
            }
        }
        model.addAttribute("slots", slots);
        model.addAttribute("selected", selected);
        model.addAttribute("table", table);
        model.addAttribute("picking", pick != null);
        model.addAttribute("q", q);
        model.addAttribute("choices", choices);
        return "pages/compare";
    }

    @PostMapping("/compare/add")
    public String compareAdd(@RequestParam String productId, @RequestParam(defaultValue = "/compare") String back,
                             HttpServletRequest request, HttpServletResponse response, RedirectAttributes flash) {
        List<String> ids = Visitor.compare(request);
        if (ids.contains(productId)) Toasts.info(flash, "Already in comparison");
        else if (ids.size() >= Visitor.MAX_COMPARE) Toasts.error(flash, "You can compare up to 3 watches");
        else {
            ids.add(productId);
            Visitor.saveCompare(response, ids);
            Toasts.success(flash, "Added to comparison");
        }
        return "redirect:" + StorePages.safeBack(back);
    }

    @PostMapping("/compare/remove")
    public String compareRemove(@RequestParam String productId, HttpServletRequest request, HttpServletResponse response) {
        List<String> ids = Visitor.compare(request);
        ids.remove(productId);
        Visitor.saveCompare(response, ids);
        return "redirect:/compare";
    }
}
