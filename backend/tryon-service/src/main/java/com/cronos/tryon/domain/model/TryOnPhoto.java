package com.cronos.tryon.domain.model;

import java.time.Instant;
import java.util.UUID;

/**
 * A try-on picture a customer chose to keep. Width, height and size describe the stored JPEG; product name and brand
 * are a snapshot taken when it was saved, so the picture keeps its caption if the catalogue changes later.
 * id and createdAt are null until the photo has been stored.
 */
public record TryOnPhoto(UUID id, UUID ownerId, UUID productId, String productName, String brandName,
                         int width, int height, int size, Instant createdAt) {}
