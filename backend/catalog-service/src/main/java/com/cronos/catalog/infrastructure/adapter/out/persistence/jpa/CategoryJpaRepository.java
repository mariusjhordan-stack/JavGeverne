package com.cronos.catalog.infrastructure.adapter.out.persistence.jpa;

import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.CategoryEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryJpaRepository extends JpaRepository<CategoryEntity, Long> {}
