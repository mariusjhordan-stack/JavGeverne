package com.cronos.catalog.application.port.out;

import com.cronos.catalog.domain.model.Category;

import java.util.List;
import java.util.Optional;

public interface CategoryRepositoryPort {

    /** Ordered by id. */
    List<Category> findAll();

    Optional<Category> findById(Long id);
}
