package com.cronos.catalog.application.port.out;

import com.cronos.catalog.domain.model.Brand;

import java.util.List;
import java.util.Optional;

public interface BrandRepositoryPort {

    /** Ordered by id. */
    List<Brand> findAll();

    Optional<Brand> findById(Long id);

    Optional<Brand> findBySlug(String slug);
}
