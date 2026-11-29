package com.cronos.tryon.domain.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

/**
 * The 3D design of one catalogue product: the traits the browser draws the watch with (see {@link DesignTraits}).
 * New or changed designs are checked by DesignTraits before they are stored.
 */
public record WatchDesign(UUID productId, Map<String, Object> traits) {

    public WatchDesign {
        Objects.requireNonNull(productId, "productId");
        traits = Collections.unmodifiableMap(new LinkedHashMap<>(traits == null ? Map.of() : traits));
    }
}
