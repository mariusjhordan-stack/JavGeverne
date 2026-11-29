package com.cronos.tryon.application.dto;

import com.cronos.tryon.domain.model.WatchDesign;

import java.util.Map;
import java.util.UUID;

/** A design as the outside world sees it (the JSON of /api/tryon/designs). */
public record DesignView(UUID productId, Map<String, Object> traits) {

    public static DesignView of(WatchDesign design) {
        return new DesignView(design.productId(), design.traits());
    }
}
