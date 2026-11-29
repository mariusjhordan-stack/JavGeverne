package com.cronos.catalog.application.port.out;

import com.cronos.catalog.application.dto.PageResult;
import com.cronos.catalog.domain.model.StockMovement;

import java.util.UUID;

public interface StockMovementRepositoryPort {

    void save(StockMovement movement);

    /** Newest first; productId null = all products. */
    PageResult<StockMovement> find(UUID productId, int page, int size);
}
