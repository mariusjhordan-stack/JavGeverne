package com.cronos.catalog.infrastructure.adapter.in.web;

import com.cronos.catalog.application.dto.ProductView;
import com.cronos.catalog.application.port.in.FavoritesUseCase;
import com.cronos.catalog.infrastructure.security.RequestUser;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/favorites")
public class FavoriteController {

    private final FavoritesUseCase favorites;

    public FavoriteController(FavoritesUseCase favorites) {
        this.favorites = favorites;
    }

    @GetMapping
    public List<ProductView> list(@AuthenticationPrincipal RequestUser user) {
        return favorites.list(user.id());
    }

    @PutMapping("/{productId}")
    public Map<String, Object> add(@AuthenticationPrincipal RequestUser user, @PathVariable UUID productId) {
        favorites.add(user.id(), productId);
        return Map.of("productId", productId, "favorite", true);
    }

    @DeleteMapping("/{productId}")
    public ResponseEntity<Void> remove(@AuthenticationPrincipal RequestUser user, @PathVariable UUID productId) {
        favorites.remove(user.id(), productId);
        return ResponseEntity.noContent().build();
    }
}
