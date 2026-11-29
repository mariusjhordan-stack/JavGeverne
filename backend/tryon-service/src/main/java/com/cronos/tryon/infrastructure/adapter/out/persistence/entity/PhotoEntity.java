package com.cronos.tryon.infrastructure.adapter.out.persistence.entity;

import jakarta.persistence.*;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/** A try-on photo without its bytes (they are in PhotoImageEntity), so listing never loads an image. */
@Entity
@Table(name = "tryon_photos")
public class PhotoEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "owner_id", nullable = false)
    private UUID ownerId;

    @Column(name = "product_id", nullable = false)
    private UUID productId;

    @Column(name = "product_name", nullable = false, length = 255)
    private String productName;

    @Column(name = "brand_name", length = 255)
    private String brandName;

    @Column(nullable = false)
    private int width;

    @Column(nullable = false)
    private int height;

    @Column(name = "size_bytes", nullable = false)
    private int sizeBytes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected PhotoEntity() {}

    public PhotoEntity(UUID ownerId, UUID productId, String productName, String brandName, int width, int height, int sizeBytes) {
        this.ownerId = ownerId;
        this.productId = productId;
        this.productName = productName;
        this.brandName = brandName;
        this.width = width;
        this.height = height;
        this.sizeBytes = sizeBytes;
    }

    @PrePersist
    protected void onCreate() {
        // PostgreSQL keeps microseconds: the date returned now is the one later listings show.
        createdAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public UUID getId() { return id; }
    public UUID getOwnerId() { return ownerId; }
    public UUID getProductId() { return productId; }
    public String getProductName() { return productName; }
    public String getBrandName() { return brandName; }
    public int getWidth() { return width; }
    public int getHeight() { return height; }
    public int getSizeBytes() { return sizeBytes; }
    public Instant getCreatedAt() { return createdAt; }
}
