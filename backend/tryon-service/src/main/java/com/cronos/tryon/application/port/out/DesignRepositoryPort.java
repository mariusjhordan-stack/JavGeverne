package com.cronos.tryon.application.port.out;

import com.cronos.tryon.domain.model.WatchDesign;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Where designs are kept. */
public interface DesignRepositoryPort {

    List<WatchDesign> findAll();

    Optional<WatchDesign> findByProductId(UUID productId);

    /** Inserts or replaces the design of that product. */
    WatchDesign save(WatchDesign design);

    /** @return false when there was no design to remove. */
    boolean delete(UUID productId);
}
