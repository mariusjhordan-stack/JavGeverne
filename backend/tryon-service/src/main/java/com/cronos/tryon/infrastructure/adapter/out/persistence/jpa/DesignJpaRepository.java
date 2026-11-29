package com.cronos.tryon.infrastructure.adapter.out.persistence.jpa;

import com.cronos.tryon.infrastructure.adapter.out.persistence.entity.DesignEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface DesignJpaRepository extends JpaRepository<DesignEntity, UUID> {

    @Modifying
    @Query("delete from DesignEntity d where d.productId = :productId")
    int remove(@Param("productId") UUID productId);
}
