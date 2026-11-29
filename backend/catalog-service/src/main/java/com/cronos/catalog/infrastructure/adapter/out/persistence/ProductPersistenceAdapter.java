package com.cronos.catalog.infrastructure.adapter.out.persistence;

import com.cronos.catalog.application.dto.PageResult;
import com.cronos.catalog.application.port.out.ProductCriteria;
import com.cronos.catalog.application.port.out.ProductRepositoryPort;
import com.cronos.catalog.application.port.out.ProductSort;
import com.cronos.catalog.domain.exception.CatalogException;
import com.cronos.catalog.domain.model.Product;
import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.ProductEntity;
import com.cronos.catalog.infrastructure.adapter.out.persistence.jpa.BrandJpaRepository;
import com.cronos.catalog.infrastructure.adapter.out.persistence.jpa.CategoryJpaRepository;
import com.cronos.catalog.infrastructure.adapter.out.persistence.jpa.ProductJpaRepository;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** PostgreSQL (through JPA) implementation of the product port. */
@Component
class ProductPersistenceAdapter implements ProductRepositoryPort {

    // The id as a tie-breaker keeps paging stable when two products share a price or a date.
    private static final Map<ProductSort, Sort> SORTS = Map.of(
            ProductSort.NEWEST, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id")),
            ProductSort.PRICE_ASC, Sort.by(Sort.Order.asc("price"), Sort.Order.asc("id")),
            ProductSort.PRICE_DESC, Sort.by(Sort.Order.desc("price"), Sort.Order.asc("id")),
            ProductSort.NAME, Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id")));

    private final ProductJpaRepository products;
    private final BrandJpaRepository brands;
    private final CategoryJpaRepository categories;
    private final PersistenceMapper mapper;

    ProductPersistenceAdapter(ProductJpaRepository products, BrandJpaRepository brands,
                              CategoryJpaRepository categories, PersistenceMapper mapper) {
        this.products = products;
        this.brands = brands;
        this.categories = categories;
        this.mapper = mapper;
    }

    @Override
    public PageResult<Product> search(ProductCriteria criteria, ProductSort sort, int page, int size) {
        Page<ProductEntity> result = products.findAll(specification(criteria), PageRequest.of(page, size, SORTS.get(sort)));
        return new PageResult<>(result.getContent().stream().map(mapper::toDomain).toList(), page, size, result.getTotalElements());
    }

    @Override
    public Optional<Product> findById(UUID id) {
        return products.findWithBrandAndCategoryById(id).map(mapper::toDomain);
    }

    @Override
    public List<Product> findFeatured() {
        return products.findByFeaturedTrueAndActiveTrueOrderByCreatedAtDesc().stream().map(mapper::toDomain).toList();
    }

    @Override
    public List<Product> findLowStock(int threshold) {
        return products.findByStockLessThanEqualAndActiveTrueOrderByStockAsc(threshold).stream().map(mapper::toDomain).toList();
    }

    @Override
    public boolean existsById(UUID id) {
        return products.existsById(id);
    }

    @Override
    public boolean existsByReferenceNumber(String referenceNumber) {
        return products.existsByReferenceNumber(referenceNumber);
    }

    @Override
    public Product save(Product product) {
        ProductEntity entity;
        if (product.getId() == null) {
            entity = new ProductEntity();
            entity.setStock(product.getStock()); // only at creation: afterwards stock changes atomically
        } else {
            entity = products.findById(product.getId()).orElseThrow(() -> CatalogException.notFound("Product"));
        }
        mapper.copy(product, entity);
        entity.setBrand(brands.getReferenceById(product.getBrand().id()));
        entity.setCategory(categories.getReferenceById(product.getCategory().id()));
        return mapper.toDomain(products.saveAndFlush(entity));
    }

    @Override
    public boolean decrementStock(UUID id, int quantity) {
        return products.decrementStock(id, quantity) > 0;
    }

    @Override
    public boolean adjustStock(UUID id, int delta) {
        return products.adjustStock(id, delta) > 0;
    }

    @Override
    public int currentStock(UUID id) {
        Integer stock = products.currentStock(id);
        return stock == null ? 0 : stock;
    }

    @Override
    public long count() {
        return products.count();
    }

    @Override
    public long countActive() {
        return products.countByActiveTrue();
    }

    @Override
    public long countActiveByBrand(Long brandId) {
        return products.countByBrandIdAndActiveTrue(brandId);
    }

    @Override
    public long totalUnitsInStock() {
        return products.totalUnitsInStock();
    }

    private static Specification<ProductEntity> specification(ProductCriteria c) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (!c.includeInactive()) predicates.add(cb.isTrue(root.get("active")));
            if (c.brandId() != null) predicates.add(cb.equal(root.get("brand").get("id"), c.brandId()));
            if (c.categoryId() != null) predicates.add(cb.equal(root.get("category").get("id"), c.categoryId()));
            if (c.minPrice() != null) predicates.add(cb.greaterThanOrEqualTo(root.get("price"), c.minPrice()));
            if (c.maxPrice() != null) predicates.add(cb.lessThanOrEqualTo(root.get("price"), c.maxPrice()));
            if (c.featured() != null) predicates.add(cb.equal(root.get("featured"), c.featured()));
            if (c.movementType() != null) predicates.add(cb.equal(root.get("movementType"), c.movementType()));
            if (c.text() != null) {
                // The customer's text is matched literally: %, _ and \ are escaped.
                String like = "%" + c.text().toLowerCase().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                var brand = root.join("brand", JoinType.INNER);
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), like, '\\'),
                        cb.like(cb.lower(brand.get("name")), like, '\\'),
                        cb.like(cb.lower(root.get("referenceNumber")), like, '\\')));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
