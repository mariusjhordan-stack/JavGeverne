package com.cronos.catalog.application.port.in;

import com.cronos.catalog.application.dto.InventorySummary;
import com.cronos.catalog.application.dto.MovementView;
import com.cronos.catalog.application.dto.PageResult;

import java.util.UUID;

/** Administrator: stock figures and the history of movements. */
public interface InventoryReportUseCase {

    InventorySummary summary();

    /** productId null = all products. */
    PageResult<MovementView> movements(UUID productId, int page, int size);
}
