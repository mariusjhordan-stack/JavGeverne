package com.cronos.catalog.infrastructure.adapter.out.persistence;

import com.cronos.catalog.domain.model.Brand;
import com.cronos.catalog.domain.model.Category;
import com.cronos.catalog.domain.model.Product;
import com.cronos.catalog.domain.model.StockMovement;
import com.cronos.catalog.domain.model.StockReservation;
import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.BrandEntity;
import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.CategoryEntity;
import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.ProductEntity;
import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.StockMovementEntity;
import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.StockReservationEntity;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.List;

/** Translates between the database rows (entities) and the domain model, both ways. */
@Component
class PersistenceMapper {

    private final ObjectMapper json;

    PersistenceMapper(ObjectMapper json) {
        this.json = json;
    }

    Brand toDomain(BrandEntity b) {
        return new Brand(b.getId(), b.getName(), b.getSlug(), b.getDescription(), b.getStory(), b.getLogoUrl(),
                b.getImageUrl(), b.getCountry(), b.getCreatedAt());
    }

    Category toDomain(CategoryEntity c) {
        return new Category(c.getId(), c.getName(), c.getDescription(), c.getSlug(), c.getCreatedAt());
    }

    Product toDomain(ProductEntity e) {
        Product p = new Product();
        p.setId(e.getId());
        p.setName(e.getName());
        p.setDescription(e.getDescription());
        p.setReferenceNumber(e.getReferenceNumber());
        p.setBrand(toDomain(e.getBrand()));
        p.setCategory(toDomain(e.getCategory()));
        p.setPrice(e.getPrice());
        p.setCurrency(e.getCurrency());
        p.setStock(e.getStock() == null ? 0 : e.getStock());
        p.setCaseMaterial(e.getCaseMaterial());
        p.setCaseDiameter(e.getCaseDiameter());
        p.setMovementType(e.getMovementType());
        p.setWaterResistance(e.getWaterResistance());
        p.setCrystalType(e.getCrystalType());
        p.setDialColor(e.getDialColor());
        p.setStrapMaterial(e.getStrapMaterial());
        p.setPowerReserve(e.getPowerReserve());
        p.setImageUrl(e.getImageUrl());
        p.setGallery(readGallery(e.getGalleryUrls()));
        p.setFeatured(Boolean.TRUE.equals(e.getFeatured()));
        p.setActive(Boolean.TRUE.equals(e.getActive()));
        p.setCreatedAt(e.getCreatedAt());
        p.setUpdatedAt(e.getUpdatedAt());
        return p;
    }

    /** Copies the editable fields; brand and category are set by the adapter (they are references to other rows). */
    void copy(Product p, ProductEntity e) {
        e.setName(p.getName());
        e.setDescription(p.getDescription());
        e.setReferenceNumber(p.getReferenceNumber());
        e.setPrice(p.getPrice());
        e.setCurrency(p.getCurrency());
        e.setCaseMaterial(p.getCaseMaterial());
        e.setCaseDiameter(p.getCaseDiameter());
        e.setMovementType(p.getMovementType());
        e.setWaterResistance(p.getWaterResistance());
        e.setCrystalType(p.getCrystalType());
        e.setDialColor(p.getDialColor());
        e.setStrapMaterial(p.getStrapMaterial());
        e.setPowerReserve(p.getPowerReserve());
        e.setImageUrl(p.getImageUrl());
        e.setGalleryUrls(writeGallery(p.getGallery()));
        e.setFeatured(p.isFeatured());
        e.setActive(p.isActive());
    }

    StockMovement toDomain(StockMovementEntity m) {
        return new StockMovement(m.getId(), m.getProductId(), m.getDelta(), m.getStockAfter(), m.getReason(),
                m.getReference(), m.getActor(), m.getCreatedAt());
    }

    StockReservation toDomain(StockReservationEntity r) {
        return new StockReservation(r.getId(), r.getOrderId(), r.getProductId(), r.getQuantity(), r.getUnitPrice(), r.getStatus());
    }

    // The gallery is kept as a JSON array in one text column.
    private String writeGallery(List<String> gallery) {
        try {
            return json.writeValueAsString(gallery == null ? List.of() : gallery);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private List<String> readGallery(String value) {
        if (value == null || value.isBlank()) return List.of();
        try {
            return json.readValue(value, new TypeReference<List<String>>() {});
        } catch (Exception e) {
            return List.of();
        }
    }
}
