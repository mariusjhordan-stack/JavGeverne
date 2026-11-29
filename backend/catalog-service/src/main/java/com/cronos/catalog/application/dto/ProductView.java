package com.cronos.catalog.application.dto;

import com.cronos.catalog.domain.model.Product;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/** A product as the outside world sees it (the JSON of /api/products). */
public record ProductView(
    UUID id,
    String name,
    String description,
    String referenceNumber,
    Long brandId,
    String brandName,
    String brandSlug,
    Long categoryId,
    String categoryName,
    String categorySlug,
    BigDecimal price,
    String currency,
    Integer stock,
    String caseMaterial,
    String caseDiameter,
    String movementType,
    String waterResistance,
    String crystalType,
    String dialColor,
    String strapMaterial,
    String powerReserve,
    String imageUrl,
    List<String> gallery,
    Boolean featured,
    Boolean active,
    LocalDateTime createdAt,
    LocalDateTime updatedAt
) {

    public static ProductView of(Product p) {
        return new ProductView(
                p.getId(), p.getName(), p.getDescription(), p.getReferenceNumber(),
                p.getBrand().id(), p.getBrand().name(), p.getBrand().slug(),
                p.getCategory().id(), p.getCategory().name(), p.getCategory().slug(),
                p.getPrice(), p.getCurrency(), p.getStock(),
                p.getCaseMaterial(), p.getCaseDiameter(), p.getMovementType().name(), p.getWaterResistance(),
                p.getCrystalType(), p.getDialColor(), p.getStrapMaterial(), p.getPowerReserve(),
                p.getImageUrl(), p.getGallery(), p.isFeatured(), p.isActive(),
                p.getCreatedAt(), p.getUpdatedAt());
    }
}
