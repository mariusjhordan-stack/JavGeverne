package com.cronos.catalog.application.dto;

import java.math.BigDecimal;
import java.util.List;

/** Command: change some fields of a product; null means "leave as it is". Stock is not here on purpose. */
public record ProductChanges(String name, String description, String referenceNumber, Long brandId, Long categoryId,
                             BigDecimal price, String caseMaterial, String caseDiameter, String movementType,
                             String waterResistance, String crystalType, String dialColor, String strapMaterial,
                             String powerReserve, String imageUrl, List<String> gallery, Boolean featured, Boolean active) {}
