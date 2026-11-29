package com.cronos.catalog.application.service;

import com.cronos.catalog.application.dto.InventorySummary;
import com.cronos.catalog.application.dto.MovementView;
import com.cronos.catalog.application.dto.PageResult;
import com.cronos.catalog.application.dto.ProductView;
import com.cronos.catalog.application.port.in.InventoryReportUseCase;
import com.cronos.catalog.application.port.out.ProductRepositoryPort;
import com.cronos.catalog.application.port.out.StockMovementRepositoryPort;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class InventoryService implements InventoryReportUseCase {

    private static final int MAX_PAGE_SIZE = 100;

    private final ProductRepositoryPort products;
    private final StockMovementRepositoryPort movements;
    private final int lowStockThreshold;

    public InventoryService(ProductRepositoryPort products, StockMovementRepositoryPort movements,
                            @Value("${app.inventory.low-stock-threshold:3}") int lowStockThreshold) {
        this.products = products;
        this.movements = movements;
        this.lowStockThreshold = lowStockThreshold;
    }

    @Override
    public InventorySummary summary() {
        return new InventorySummary(products.count(), products.countActive(), products.totalUnitsInStock(),
                lowStockThreshold, products.findLowStock(lowStockThreshold).stream().map(ProductView::of).toList());
    }

    @Override
    public PageResult<MovementView> movements(UUID productId, int page, int size) {
        return movements.find(productId, Math.max(page, 0), Math.min(Math.max(size, 1), MAX_PAGE_SIZE)).map(MovementView::of);
    }
}
