package com.cronos.catalog.infrastructure.adapter.out.persistence.jpa;

import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.FavoriteEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface FavoriteJpaRepository extends JpaRepository<FavoriteEntity, FavoriteEntity.Key> {

    @Query("select f.productId from FavoriteEntity f where f.userId = :userId order by f.createdAt desc")
    List<UUID> findProductIds(@Param("userId") UUID userId);

    @Modifying
    @Query("delete from FavoriteEntity f where f.userId = :userId and f.productId = :productId")
    int remove(@Param("userId") UUID userId, @Param("productId") UUID productId);
}
