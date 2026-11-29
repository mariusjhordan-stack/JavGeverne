package com.cronos.web.pages;

import com.cronos.web.gateway.ApiException;
import com.cronos.web.gateway.Gateway;
import com.cronos.web.i18n.Formats;
import com.cronos.web.i18n.Translations;
import com.cronos.web.session.Auth;
import com.cronos.web.session.Visitor;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** The public storefront: home, collection, families, maisons, editorial pages and the watch itself. */
@Controller
public class StorePages {
    static final String HERO = "/images/editorial/hero.webp";
    static final Map<String, String> EDITORIAL = Map.of(
            "hero", HERO, "heritage", "/images/editorial/heritage.webp", "craft", "/images/editorial/craft.webp",
            "craftDetail", "/images/editorial/craft-detail.webp", "lifestyle", "/images/editorial/lifestyle.webp",
            "collectionSport", "/images/editorial/collection-sport.webp", "collectionDress", "/images/editorial/collection-dress.webp",
            "collectionDive", "/images/editorial/collection-dive.webp", "collectionChronograph", "/images/editorial/collection-chronograph.webp");
    private static final Map<String, String> FAMILY_IMAGES = Map.of(
            "sport", EDITORIAL.get("collectionSport"), "dress", EDITORIAL.get("collectionDress"), "dive", EDITORIAL.get("collectionDive"),
            "chronograph", EDITORIAL.get("collectionChronograph"), "field", "/images/products/3d/piloto-azul-detail.webp",
            "minimalist", "/images/products/3d/norte-38-detail.webp", "digital", "/images/products/3d/pixel-oro-detail.webp");
    static final String MAISON_NOTICE = "Independent academic demonstration. Cronos Genève is not affiliated with, authorised by or sponsored by this maison, and sells no real products.";
    private static final List<String[]> SORTS = List.of(new String[] {"", "Sort by"}, new String[] {"newest", "Newest first"},
            new String[] {"price_asc", "Price: low to high"}, new String[] {"price_desc", "Price: high to low"}, new String[] {"name", "Name"});

    private final Catalog catalog;
    private final Gateway gateway;
    private final ObjectMapper json;

    public StorePages(Catalog catalog, Gateway gateway, ObjectMapper json) {
        this.catalog = catalog;
        this.gateway = gateway;
        this.json = json;
    }

    @GetMapping("/")
    public String home(Model model) {
        List<Map<String, Object>> featured = catalog.featured();
        model.addAttribute("lead", featured.isEmpty() ? null : featured.get(0));
        model.addAttribute("rest", featured.size() > 1 ? featured.subList(1, Math.min(5, featured.size())) : List.of());
        model.addAttribute("brands", catalog.brands());
        model.addAttribute("img", EDITORIAL);
        model.addAttribute("figures", List.of(new String[] {"28,800", "Vibrations per hour"}, new String[] {"0.01", "Millimetre tolerance"},
                new String[] {"70", "Hours of reserve"}));
        return "pages/home";
    }

    @GetMapping({"/collection", "/catalog"})
    public String collection(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String brandId,
                             @RequestParam(defaultValue = "") String categoryId, @RequestParam(defaultValue = "") String sort,
                             @RequestParam(defaultValue = "0") int page, Model model) {
        List<Map<String, Object>> products;
        int totalPages;
        boolean failed = false;
        try {
            Map<String, Object> result = catalog.products("page", Math.max(0, page), "size", 12, "q", q, "brandId", brandId,
                    "categoryId", categoryId, "sort", sort);
            products = Catalog.content(result);
            totalPages = Catalog.totalPages(result);
        } catch (ApiException e) {
            products = List.of();
            totalPages = 0;
            failed = true;
        }
        model.addAttribute("products", products);
        model.addAttribute("failed", failed);
        model.addAttribute("totalPages", totalPages);
        model.addAttribute("page", Math.max(0, page));
        model.addAttribute("q", q);
        model.addAttribute("brandId", brandId);
        model.addAttribute("categoryId", categoryId);
        model.addAttribute("sort", sort);
        model.addAttribute("sorts", SORTS);
        model.addAttribute("sortLabel", SORTS.stream().filter(s -> s[0].equals(sort)).map(s -> s[1]).findFirst().orElse("Sort by"));
        model.addAttribute("brands", catalog.brands());
        model.addAttribute("categories", catalog.categories());
        model.addAttribute("filtersActive", !q.isBlank() || !brandId.isBlank() || !categoryId.isBlank());
        model.addAttribute("base", query("/collection", "q", q, "brandId", brandId, "categoryId", categoryId, "sort", sort));
        return "pages/catalog";
    }

    @GetMapping("/collections")
    public String collections(Model model) {
        model.addAttribute("categories", catalog.categories());
        model.addAttribute("images", FAMILY_IMAGES);
        model.addAttribute("heroImage", EDITORIAL.get("collectionChronograph"));
        return "pages/collections";
    }

    @GetMapping("/maisons")
    public String maisons(Model model) {
        model.addAttribute("brands", catalog.brands());
        model.addAttribute("heroImage", HERO);
        model.addAttribute("notice", MAISON_NOTICE);
        return "pages/maisons";
    }

    @GetMapping("/maisons/{slug}")
    public String maison(@PathVariable String slug, Model model, HttpServletResponse response) {
        Map<String, Object> brand;
        try {
            brand = gateway.pub().map("/api/brands/" + slug);
        } catch (ApiException e) {
            if (!e.notFound()) throw e;
            response.setStatus(404);
            model.addAttribute("missing", true);
            return "pages/maison";
        }
        List<Map<String, Object>> products = List.of();
        try {
            products = Catalog.content(catalog.products("brandId", brand.get("id"), "size", 24));
        } catch (ApiException ignored) {
            // the maison is still shown without its pieces
        }
        model.addAttribute("missing", false);
        model.addAttribute("brand", brand);
        model.addAttribute("products", products);
        model.addAttribute("heroImage", brand.get("imageUrl") == null || String.valueOf(brand.get("imageUrl")).isBlank() ? HERO : brand.get("imageUrl"));
        model.addAttribute("notice", MAISON_NOTICE);
        return "pages/maison";
    }

    @GetMapping("/heritage")
    public String heritage(Model model) {
        model.addAttribute("img", EDITORIAL);
        model.addAttribute("chapters", List.of(
                new String[] {"1987", "A small room in Geneva", "Cronos Genève began as a workbench and a conviction: that a watch should be chosen slowly, and explained honestly."},
                new String[] {"1999", "The catalogue as a craft", "Every reference was documented by hand: movement, case, dial, strap. Specifications are never an afterthought here."},
                new String[] {"2012", "Beyond the counter", "We opened the house to collectors everywhere, keeping the same slow, personal manner of advice."},
                new String[] {"Today", "Still unhurried", "A tighter selection, better explained. We would rather show fewer pieces than rush a decision."}));
        return "pages/heritage";
    }

    @GetMapping("/craftsmanship")
    public String craftsmanship(Model model) {
        model.addAttribute("img", EDITORIAL);
        model.addAttribute("topics", List.of(
                new String[] {"Movement", "The calibre is the heart of the watch. Automatic movements wind themselves from the motion of the wrist; manual calibres ask for a daily ritual; quartz trades ceremony for accuracy."},
                new String[] {"Case & crystal", "Oystersteel, gold and titanium each wear differently. Sapphire crystal resists scratches almost as hard as diamond, so a dial stays clear for decades."},
                new String[] {"Water resistance", "Quoted in metres, but meant as a pressure rating, not a depth you should swim to. A screw-down crown and gaskets are what actually keep water out."},
                new String[] {"Power reserve", "How long a wound watch keeps running when it is taken off. Seventy hours means it will carry on through a long weekend without a wrist."}));
        return "pages/craftsmanship";
    }

    @GetMapping("/product/{id}")
    public String product(@PathVariable String id, @RequestParam(required = false) String tryon, HttpServletRequest request,
                          HttpServletResponse response, Model model) throws JsonProcessingException {
        Map<String, Object> product;
        try {
            product = catalog.product(id);
        } catch (ApiException e) {
            if (!e.notFound() && e.status() != 400) throw e;
            response.setStatus(404);
            return "pages/product-missing";
        }
        List<String> images = new ArrayList<>();
        if (product.get("imageUrl") instanceof String main && !main.isBlank()) images.add(main);
        if (product.get("gallery") instanceof List<?> gallery) {
            gallery.stream().filter(Objects::nonNull).map(String::valueOf).filter(s -> !s.isBlank() && !images.contains(s)).forEach(images::add);
        }
        List<Map<String, Object>> related = List.of();
        try {
            related = Catalog.content(catalog.products("categoryId", product.get("categoryId"), "size", 5)).stream()
                    .filter(p -> !id.equals(p.get("id"))).limit(4).toList();
        } catch (ApiException ignored) {
            // related pieces are optional
        }
        boolean favorite = false;
        if (Auth.of(request.getSession(false)) != null) {
            try {
                favorite = gateway.user().list("/api/favorites").stream().anyMatch(f -> id.equals(f.get("id")));
            } catch (ApiException ignored) {
                // shown as not saved
            }
        }
        model.addAttribute("product", product);
        model.addAttribute("images", images);
        model.addAttribute("related", related);
        model.addAttribute("favorite", favorite);
        model.addAttribute("inStock", Catalog.stock(product) > 0);
        model.addAttribute("stock", Catalog.stock(product));
        model.addAttribute("tryOn", tryon != null);
        model.addAttribute("specs", Specs.of(product));
        model.addAttribute("productJson", json.writeValueAsString(product).replace("</", "<\\/"));
        return "pages/product";
    }

    @GetMapping("/order-confirmation/{id}")
    public String legacyConfirmation(@PathVariable String id) {
        return "redirect:/orders/" + id;
    }

    /** Language and currency, chosen in the menu next to the bag. */
    @PostMapping("/preferences")
    public String preferences(@RequestParam(required = false) String language, @RequestParam(required = false) String currency,
                              @RequestParam(defaultValue = "/") String back, HttpServletResponse response) {
        if (Translations.supported(language)) Visitor.write(response, Visitor.LANGUAGE, language);
        if (currency != null && Formats.CURRENCIES.stream().anyMatch(c -> c.code().equals(currency))) Visitor.write(response, Visitor.CURRENCY, currency);
        return "redirect:" + safeBack(back);
    }

    /** Only paths of this site are followed, so a crafted link cannot send the visitor elsewhere. */
    static String safeBack(String back) {
        if (back == null || !back.startsWith("/") || back.startsWith("//") || back.startsWith("/\\")) return "/";
        return back;
    }

    /** A path with only the parameters that have a value, ready for "&page=" to be added. */
    static String query(String path, String... pairs) {
        StringBuilder url = new StringBuilder(path);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            if (pairs[i + 1] == null || pairs[i + 1].isBlank()) continue;
            url.append(url.indexOf("?") < 0 ? '?' : '&').append(pairs[i]).append('=')
                    .append(java.net.URLEncoder.encode(pairs[i + 1], java.nio.charset.StandardCharsets.UTF_8));
        }
        return url.toString();
    }

    static Map<String, Object> mapOf(Object... pairs) {
        Map<String, Object> map = new com.cronos.web.view.Record();
        for (int i = 0; i + 1 < pairs.length; i += 2) map.put(String.valueOf(pairs[i]), pairs[i + 1]);
        return map;
    }
}
