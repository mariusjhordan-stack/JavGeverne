package com.cronos.catalog.application.port.in;

import com.cronos.catalog.application.dto.Reservation;
import com.cronos.catalog.application.dto.StockItem;

import java.util.List;
import java.util.UUID;

/** Stock of the watches: held for orders, given back, confirmed when paid, or adjusted by an admin. */
public interface ManageStockUseCase {

    /** All or nothing; repeating it for the same order returns the same reservation. */
    Reservation reserve(UUID orderId, List<StockItem> items);

    /** Gives the units back. Safe to call any number of times; returns how many lines were released now. */
    int release(UUID orderId);

    /** The order was paid: the reserved units are sold. */
    void confirm(UUID orderId);

    /** Returns the stock after the change. */
    int adjust(UUID productId, int delta, String note, String actor);
}
