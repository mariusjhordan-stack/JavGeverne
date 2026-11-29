package com.cronos.tryon.infrastructure.adapter.out.persistence;

import com.cronos.tryon.application.port.out.DesignRepositoryPort;
import com.cronos.tryon.domain.model.WatchDesign;
import com.cronos.tryon.infrastructure.adapter.out.persistence.entity.DesignEntity;
import com.cronos.tryon.infrastructure.adapter.out.persistence.jpa.DesignJpaRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Traits are kept as a JSON object in one text column: no JSON column type, so H2 in the tests behaves like PostgreSQL. */
@Component
class DesignPersistenceAdapter implements DesignRepositoryPort {

    private static final Logger log = LoggerFactory.getLogger(DesignPersistenceAdapter.class);

    private final DesignJpaRepository designs;
    private final ObjectMapper json;

    DesignPersistenceAdapter(DesignJpaRepository designs, ObjectMapper json) {
        this.designs = designs;
        this.json = json;
    }

    @Override
    public List<WatchDesign> findAll() {
        return designs.findAll().stream().map(this::toDomain).toList();
    }

    @Override
    public Optional<WatchDesign> findByProductId(UUID productId) {
        return designs.findById(productId).map(this::toDomain);
    }

    /** One merge: inserts the row or replaces the traits of the existing one. */
    @Override
    public WatchDesign save(WatchDesign design) {
        designs.save(new DesignEntity(design.productId(), write(design.traits())));
        return design;
    }

    @Override
    public boolean delete(UUID productId) {
        return designs.remove(productId) > 0;
    }

    private WatchDesign toDomain(DesignEntity e) {
        return new WatchDesign(e.getProductId(), read(e.getProductId(), e.getTraits()));
    }

    private String write(Map<String, Object> traits) {
        try {
            return json.writeValueAsString(traits);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    private Map<String, Object> read(UUID productId, String value) {
        try {
            return json.readValue(value, new TypeReference<LinkedHashMap<String, Object>>() {});
        } catch (JsonProcessingException | IllegalArgumentException e) {
            // A damaged row draws a plain watch instead of breaking the whole list.
            log.warn("Design of product {} is not valid JSON", productId);
            return Map.of();
        }
    }
}
