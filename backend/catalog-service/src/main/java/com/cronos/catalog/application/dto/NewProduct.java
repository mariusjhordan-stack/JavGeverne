package com.cronos.catalog.application.dto;

import java.math.BigDecimal;
import java.util.List;

/** Command: create a product. Already validated in form by the web adapter; the rules are checked here. */
public record NewProduct(String name, String description, String referenceNumber, Long brandId, Long categoryId,
                         BigDecimal price, Integer stock, String caseMaterial, String caseDiameter, String movementType,
                         String waterResistance, String crystalType, String dialColor, String strapMaterial,
                         String powerReserve, String imageUrl, List<String> gallery, Boolean featured) {}
