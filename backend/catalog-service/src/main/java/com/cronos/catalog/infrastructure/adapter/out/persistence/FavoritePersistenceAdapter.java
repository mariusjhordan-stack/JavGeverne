package com.cronos.catalog.infrastructure.adapter.out.persistence;

import com.cronos.catalog.application.port.out.FavoriteRepositoryPort;
import com.cronos.catalog.infrastructure.adapter.out.persistence.entity.FavoriteEntity;
import com.cronos.catalog.infrastructure.adapter.out.persistence.jpa.FavoriteJpaRepository;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.UUID;

@Component
class FavoritePersistenceAdapter implements FavoriteRepositoryPort {

    private final FavoriteJpaRepository favorites;

    FavoritePersistenceAdapter(FavoriteJpaRepository favorites) {
        this.favorites = favorites;
    }

    @Override
    public List<UUID> productIds(UUID userId) {
        return favorites.findProductIds(userId);
    }

    @Override
    public boolean exists(UUID userId, UUID productId) {
        return favorites.existsById(new FavoriteEntity.Key(userId, productId));
    }

    @Override
    public void add(UUID userId, UUID productId) {
        favorites.save(new FavoriteEntity(userId, productId));
    }

    @Override
    public void remove(UUID userId, UUID productId) {
        favorites.remove(userId, productId);
    }
}
