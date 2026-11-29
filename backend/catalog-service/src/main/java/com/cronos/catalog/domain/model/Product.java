package com.cronos.catalog.domain.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * A watch in the catalogue. Plain Java: it knows nothing about the database, the web or Spring.
 * Stock is only changed through the stock use cases, never by editing the product.
 */
public class Product {

    public static final String CURRENCY = "USD";

    private UUID id;
    private String name;
    private String description;
    private String referenceNumber;
    private Brand brand;
    private Category category;
    private BigDecimal price;
    private String currency = CURRENCY;
    private int stock;
    private String caseMaterial;
    private String caseDiameter;
    private MovementType movementType = MovementType.AUTOMATIC;
    private String waterResistance;
    private String crystalType;
    private String dialColor;
    private String strapMaterial;
    private String powerReserve;
    private String imageUrl;
    private List<String> gallery = List.of();
    private boolean featured;
    private boolean active = true;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    /** Can be shown in the store and sold. */
    public boolean isAvailable() {
        return active;
    }

    public boolean hasStock() {
        return stock > 0;
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getReferenceNumber() { return referenceNumber; }
    public void setReferenceNumber(String referenceNumber) { this.referenceNumber = referenceNumber; }
    public Brand getBrand() { return brand; }
    public void setBrand(Brand brand) { this.brand = brand; }
    public Category getCategory() { return category; }
    public void setCategory(Category category) { this.category = category; }
    public BigDecimal getPrice() { return price; }
    public void setPrice(BigDecimal price) { this.price = price; }
    public String getCurrency() { return currency; }
    public void setCurrency(String currency) { this.currency = currency; }
    public int getStock() { return stock; }
    public void setStock(int stock) { this.stock = stock; }
    public String getCaseMaterial() { return caseMaterial; }
    public void setCaseMaterial(String caseMaterial) { this.caseMaterial = caseMaterial; }
    public String getCaseDiameter() { return caseDiameter; }
    public void setCaseDiameter(String caseDiameter) { this.caseDiameter = caseDiameter; }
    public MovementType getMovementType() { return movementType; }
    public void setMovementType(MovementType movementType) { this.movementType = movementType; }
    public String getWaterResistance() { return waterResistance; }
    public void setWaterResistance(String waterResistance) { this.waterResistance = waterResistance; }
    public String getCrystalType() { return crystalType; }
    public void setCrystalType(String crystalType) { this.crystalType = crystalType; }
    public String getDialColor() { return dialColor; }
    public void setDialColor(String dialColor) { this.dialColor = dialColor; }
    public String getStrapMaterial() { return strapMaterial; }
    public void setStrapMaterial(String strapMaterial) { this.strapMaterial = strapMaterial; }
    public String getPowerReserve() { return powerReserve; }
    public void setPowerReserve(String powerReserve) { this.powerReserve = powerReserve; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public List<String> getGallery() { return gallery; }
    public void setGallery(List<String> gallery) { this.gallery = gallery == null ? List.of() : List.copyOf(gallery); }
    public boolean isFeatured() { return featured; }
    public void setFeatured(boolean featured) { this.featured = featured; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
