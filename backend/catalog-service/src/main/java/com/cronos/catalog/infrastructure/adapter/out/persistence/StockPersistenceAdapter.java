package com.cronos.catalog.infrastructure.adapter.out.persistence;

import com.cronos.catalog.application.dto.PageResult;
import com.cronos.catalog.application.port.out.StockMovementRepositoryPort;
import com.cronos.catalog.application.port.out.StockReservationRepositoryPort;
import com.cronos.catalog.domain.model.StockMovement;
import com.cronos.catalog.domain.model.StockReservation;
import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.StockMovementEntity;
import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.StockReservationEntity;
import com.cronos.catalog.infrastructure.adapter.out.persistence.jpa.StockMovementJpaRepository;
import com.cronos.catalog.infrastructure.adapter.out.persistence.jpa.StockReservationJpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

/** Stock ledger and reservations in PostgreSQL. */
@Component
class StockPersistenceAdapter implements StockMovementRepositoryPort, StockReservationRepositoryPort {

    private final StockMovementJpaRepository movements;
    private final StockReservationJpaRepository reservations;
    private final PersistenceMapper mapper;

    StockPersistenceAdapter(StockMovementJpaRepository movements, StockReservationJpaRepository reservations,
                            PersistenceMapper mapper) {
        this.movements = movements;
        this.reservations = reservations;
        this.mapper = mapper;
    }

    @Override
    public void save(StockMovement m) {
        movements.save(new StockMovementEntity(m.productId(), m.delta(), m.stockAfter(), m.reason(), m.reference(), m.actor()));
    }

    @Override
    public PageResult<StockMovement> find(UUID productId, int page, int size) {
        PageRequest pageable = PageRequest.of(page, size);
        Page<StockMovementEntity> result = productId == null
                ? movements.findAllByOrderByCreatedAtDescIdDesc(pageable)
                : movements.findByProductIdOrderByCreatedAtDescIdDesc(productId, pageable);
        return new PageResult<>(result.getContent().stream().map(mapper::toDomain).toList(), page, size, result.getTotalElements());
    }

    @Override
    public List<StockReservation> lockByOrderId(UUID orderId) {
        return reservations.lockByOrderId(orderId).stream().map(mapper::toDomain).toList();
    }

    @Override
    public StockReservation save(StockReservation r) {
        StockReservationEntity entity = r.getId() == null
                ? new StockReservationEntity(r.getOrderId(), r.getProductId(), r.getQuantity(), r.getUnitPrice())
                : reservations.findById(r.getId()).orElseThrow();
        entity.setStatus(r.getStatus());
        return mapper.toDomain(reservations.save(entity));
    }
}
