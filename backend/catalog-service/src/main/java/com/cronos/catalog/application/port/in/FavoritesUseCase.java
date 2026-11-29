package com.cronos.catalog.application.port.in;

import com.cronos.catalog.application.dto.ProductView;

import java.util.List;
import java.util.UUID;

/** A signed-in customer's favourite watches. */
public interface FavoritesUseCase {

    List<ProductView> list(UUID userId);

    void add(UUID userId, UUID productId);

    void remove(UUID userId, UUID productId);
}
