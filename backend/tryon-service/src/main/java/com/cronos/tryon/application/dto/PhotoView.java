package com.cronos.tryon.application.dto;

import com.cronos.tryon.domain.model.TryOnPhoto;

import java.time.Instant;
import java.util.UUID;

/**
 * A saved try-on photo without its bytes (the JSON of /api/tryon/photos). The picture itself is served by
 * /api/tryon/photos/{id}/image. Width, height and size (in bytes) describe that stored JPEG.
 */
public record PhotoView(UUID id, UUID productId, String productName, String brandName,
                        int width, int height, int size, Instant createdAt) {

    public static PhotoView of(TryOnPhoto p) {
        return new PhotoView(p.id(), p.productId(), p.productName(), p.brandName(), p.width(), p.height(), p.size(), p.createdAt());
    }
}
