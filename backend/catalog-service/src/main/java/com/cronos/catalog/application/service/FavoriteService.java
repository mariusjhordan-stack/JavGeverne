package com.cronos.catalog.application.service;

import com.cronos.catalog.application.dto.ProductView;
import com.cronos.catalog.application.port.in.FavoritesUseCase;
import com.cronos.catalog.application.port.out.FavoriteRepositoryPort;
import com.cronos.catalog.application.port.out.ProductRepositoryPort;
import com.cronos.catalog.domain.exception.CatalogException;
import com.cronos.catalog.domain.model.Product;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class FavoriteService implements FavoritesUseCase {

    private static final int MAX_FAVORITES = 200;

    private final FavoriteRepositoryPort favorites;
    private final ProductRepositoryPort products;

    public FavoriteService(FavoriteRepositoryPort favorites, ProductRepositoryPort products) {
        this.favorites = favorites;
        this.products = products;
    }

    /** Products that were deactivated since they were saved are left out. */
    @Override
    public List<ProductView> list(UUID userId) {
        return favorites.productIds(userId).stream()
                .map(products::findById)
                .flatMap(Optional::stream)
                .filter(Product::isAvailable)
                .map(ProductView::of).toList();
    }

    @Override
    @Transactional
    public void add(UUID userId, UUID productId) {
        if (!products.existsById(productId)) {
            throw CatalogException.notFound("Product");
        }
        if (favorites.exists(userId, productId)) {
            return;
        }
        if (favorites.productIds(userId).size() >= MAX_FAVORITES) {
            throw CatalogException.conflict("TOO_MANY_FAVORITES", "Favourites list is full");
        }
        favorites.add(userId, productId);
    }

    @Override
    @Transactional
    public void remove(UUID userId, UUID productId) {
        favorites.remove(userId, productId);
    }
}
