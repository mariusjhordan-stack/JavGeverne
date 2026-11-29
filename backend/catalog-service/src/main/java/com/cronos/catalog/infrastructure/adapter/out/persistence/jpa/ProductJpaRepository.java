package com.cronos.catalog.infrastructure.adapter.out.persistence.jpa;

import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.ProductEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Spring Data access to the products table. Only the persistence adapter uses it. */
public interface ProductJpaRepository extends JpaRepository<ProductEntity, UUID>, JpaSpecificationExecutor<ProductEntity> {

    @Override
    @EntityGraph(attributePaths = {"brand", "category"})
    Page<ProductEntity> findAll(Specification<ProductEntity> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"brand", "category"})
    Optional<ProductEntity> findWithBrandAndCategoryById(UUID id);

    @EntityGraph(attributePaths = {"brand", "category"})
    List<ProductEntity> findByFeaturedTrueAndActiveTrueOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"brand", "category"})
    List<ProductEntity> findByStockLessThanEqualAndActiveTrueOrderByStockAsc(int threshold);

    /** Atomic: the row is only updated while enough stock remains, so concurrent orders cannot oversell. */
    @Modifying(flushAutomatically = true)
    @Query("update ProductEntity p set p.stock = p.stock - :quantity "
            + "where p.id = :id and p.active = true and :quantity > 0 and p.stock >= :quantity")
    int decrementStock(@Param("id") UUID id, @Param("quantity") int quantity);

    @Modifying(flushAutomatically = true)
    @Query("update ProductEntity p set p.stock = p.stock + :delta where p.id = :id and p.stock + :delta >= 0")
    int adjustStock(@Param("id") UUID id, @Param("delta") int delta);

    @Query("select p.stock from ProductEntity p where p.id = :id")
    Integer currentStock(@Param("id") UUID id);

    long countByActiveTrue();

    long countByBrandIdAndActiveTrue(Long brandId);

    @Query("select coalesce(sum(p.stock), 0) from ProductEntity p where p.active = true")
    long totalUnitsInStock();

    boolean existsByReferenceNumber(String referenceNumber);
}
