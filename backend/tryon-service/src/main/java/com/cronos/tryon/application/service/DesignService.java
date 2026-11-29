package com.cronos.tryon.application.service;

import com.cronos.tryon.application.dto.DesignView;
import com.cronos.tryon.application.port.in.BrowseDesignsUseCase;
import com.cronos.tryon.application.port.in.ManageDesignsUseCase;
import com.cronos.tryon.application.port.out.CatalogPort;
import com.cronos.tryon.application.port.out.DesignRepositoryPort;
import com.cronos.tryon.domain.exception.TryOnException;
import com.cronos.tryon.domain.model.DesignTraits;
import com.cronos.tryon.domain.model.WatchDesign;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DesignService implements BrowseDesignsUseCase, ManageDesignsUseCase {

    private final DesignRepositoryPort designs;
    private final CatalogPort catalog;

    public DesignService(DesignRepositoryPort designs, CatalogPort catalog) {
        this.designs = designs;
        this.catalog = catalog;
    }

    /** Ordered by the id as text, which is also how PostgreSQL orders uuid values. */
    @Override
    @Transactional(readOnly = true)
    public List<DesignView> listDesigns() {
        return designs.findAll().stream()
                .sorted(Comparator.comparing(design -> design.productId().toString()))
                .map(DesignView::of).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public DesignView getDesign(UUID productId) {
        return designs.findByProductId(productId).map(DesignView::of)
                .orElseThrow(() -> TryOnException.notFound("Design"));
    }

    /** Not transactional on purpose: no database connection is held while the catalogue answers. */
    @Override
    public DesignView saveDesign(UUID productId, Map<String, Object> traits) {
        WatchDesign design = new WatchDesign(productId, DesignTraits.validate(traits));
        if (catalog.findProduct(productId).isEmpty()) {
            throw TryOnException.notFound("Product");
        }
        return DesignView.of(designs.save(design));
    }

    @Override
    @Transactional
    public void deleteDesign(UUID productId) {
        if (!designs.delete(productId)) {
            throw TryOnException.notFound("Design");
        }
    }
}
