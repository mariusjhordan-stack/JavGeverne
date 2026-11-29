package com.cronos.catalog.infrastructure.adapter.out.persistence.jpa;

import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.BrandEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface BrandJpaRepository extends JpaRepository<BrandEntity, Long> {

    Optional<BrandEntity> findBySlug(String slug);
}
