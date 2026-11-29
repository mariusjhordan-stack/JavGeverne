package com.cronos.catalog.infrastructure.adapter.out.persistence.jpa;

import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.StockMovementEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface StockMovementJpaRepository extends JpaRepository<StockMovementEntity, Long> {

    Page<StockMovementEntity> findByProductIdOrderByCreatedAtDescIdDesc(UUID productId, Pageable pageable);

    Page<StockMovementEntity> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);
}
