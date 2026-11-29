package com.cronos.catalog.application.port.out;

import java.util.List;
import java.util.UUID;

public interface FavoriteRepositoryPort {

    /** Most recently added first. */
    List<UUID> productIds(UUID userId);

    boolean exists(UUID userId, UUID productId);

    void add(UUID userId, UUID productId);

    void remove(UUID userId, UUID productId);
}
