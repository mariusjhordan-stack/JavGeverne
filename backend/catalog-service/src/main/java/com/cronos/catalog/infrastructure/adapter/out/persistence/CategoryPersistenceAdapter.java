package com.cronos.catalog.infrastructure.adapter.out.persistence;

import com.cronos.catalog.application.port.out.CategoryRepositoryPort;
import com.cronos.catalog.domain.model.Category;
import com.cronos.catalog.infrastructure.adapter.out.persistence.jpa.CategoryJpaRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class CategoryPersistenceAdapter implements CategoryRepositoryPort {

    private final CategoryJpaRepository categories;
    private final PersistenceMapper mapper;

    CategoryPersistenceAdapter(CategoryJpaRepository categories, PersistenceMapper mapper) {
        this.categories = categories;
        this.mapper = mapper;
    }

    @Override
    public List<Category> findAll() {
        return categories.findAll(Sort.by("id")).stream().map(mapper::toDomain).toList();
    }

    @Override
    public Optional<Category> findById(Long id) {
        return categories.findById(id).map(mapper::toDomain);
    }
}
