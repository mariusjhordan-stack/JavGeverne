package com.cronos.catalog.application.port.out;

import com.cronos.catalog.domain.model.StockReservation;

import java.util.List;
import java.util.UUID;

public interface StockReservationRepositoryPort {

    /** The order's reservations, locked until the transaction ends so two calls cannot act on them at once. */
    List<StockReservation> lockByOrderId(UUID orderId);

    StockReservation save(StockReservation reservation);
}
