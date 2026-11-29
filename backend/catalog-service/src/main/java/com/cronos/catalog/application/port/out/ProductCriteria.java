package com.cronos.catalog.application.port.out;

import com.cronos.catalog.domain.model.MovementType;

import java.math.BigDecimal;

/** Search already checked by the application: the persistence adapter only has to translate it. */
public record ProductCriteria(String text, Long brandId, Long categoryId, BigDecimal minPrice, BigDecimal maxPrice,
                              MovementType movementType, Boolean featured, boolean includeInactive) {}
