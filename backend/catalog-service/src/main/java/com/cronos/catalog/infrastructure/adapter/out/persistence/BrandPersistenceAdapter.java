package com.cronos.catalog.infrastructure.adapter.out.persistence;

import com.cronos.catalog.application.port.out.BrandRepositoryPort;
import com.cronos.catalog.domain.model.Brand;
import com.cronos.catalog.infrastructure.adapter.out.persistence.jpa.BrandJpaRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

@Component
class BrandPersistenceAdapter implements BrandRepositoryPort {

    private final BrandJpaRepository brands;
    private final PersistenceMapper mapper;

    BrandPersistenceAdapter(BrandJpaRepository brands, PersistenceMapper mapper) {
        this.brands = brands;
        this.mapper = mapper;
    }

    @Override
    public List<Brand> findAll() {
        return brands.findAll(Sort.by("id")).stream().map(mapper::toDomain).toList();
    }

    @Override
    public Optional<Brand> findById(Long id) {
        return brands.findById(id).map(mapper::toDomain);
    }

    @Override
    public Optional<Brand> findBySlug(String slug) {
        return brands.findBySlug(slug).map(mapper::toDomain);
    }
}
