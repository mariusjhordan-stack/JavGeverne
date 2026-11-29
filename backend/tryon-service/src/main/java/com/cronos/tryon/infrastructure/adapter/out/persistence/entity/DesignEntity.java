package com.cronos.tryon.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "watch_designs")
public class DesignEntity {

    @Id
    @Column(name = "product_id")
    private UUID productId;

    /** A JSON object, written and read by DesignPersistenceAdapter. */
    @Column(nullable = false, columnDefinition = "TEXT")
    private String traits;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected DesignEntity() {}

    public DesignEntity(UUID productId, String traits) {
        this.productId = productId;
        this.traits = traits;
        this.updatedAt = Instant.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getProductId() { return productId; }
    public String getTraits() { return traits; }
    public Instant getUpdatedAt() { return updatedAt; }
}
