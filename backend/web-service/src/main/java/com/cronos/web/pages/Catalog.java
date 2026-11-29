package com.cronos.web.pages;

import com.cronos.web.gateway.ApiException;
import com.cronos.web.gateway.Gateway;
import com.cronos.web.gateway.SessionExpiredException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Catalogue reads shared by several pages. A list that cannot be loaded is shown empty, as the React pages did. */
@Component
public class Catalog {
    private final Gateway gateway;

    public Catalog(Gateway gateway) {
        this.gateway = gateway;
    }

    public List<Map<String, Object>> brands() {
        return quietly(() -> gateway.pub().list("/api/brands"));
    }

    public List<Map<String, Object>> categories() {
        return quietly(() -> gateway.pub().list("/api/categories"));
    }

    public List<Map<String, Object>> featured() {
        return quietly(() -> gateway.pub().list("/api/products/featured"));
    }

    public Map<String, Object> product(String id) {
        return gateway.pub().map("/api/products/" + id);
    }

    /** One page of products: {content, totalPages, totalElements}. */
    public Map<String, Object> products(Object... query) {
        return gateway.pub().map("/api/products", query);
    }

    @SuppressWarnings("unchecked")
    public static List<Map<String, Object>> content(Map<String, Object> page) {
        if (page == null || !(page.get("content") instanceof List<?> list)) return new ArrayList<>();
        return new ArrayList<>((List<Map<String, Object>>) list);
    }

    public static int totalPages(Map<String, Object> page) {
        return page != null && page.get("totalPages") instanceof Number n ? n.intValue() : 1;
    }

    static <T> List<T> quietly(Supplier<List<T>> call) {
        try {
            List<T> list = call.get();
            return list == null ? new ArrayList<>() : list;
        } catch (SessionExpiredException e) {
            throw e;
        } catch (ApiException e) {
            return new ArrayList<>();
        }
    }

    static int stock(Map<String, Object> product) {
        return product.get("stock") instanceof Number n ? n.intValue() : 0;
    }
}
