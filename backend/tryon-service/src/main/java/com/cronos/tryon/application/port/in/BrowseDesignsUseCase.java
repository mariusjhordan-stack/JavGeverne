package com.cronos.tryon.application.port.in;

import com.cronos.tryon.application.dto.DesignView;

import java.util.List;
import java.util.UUID;

/** Anyone: the designs the storefront draws its watches with. */
public interface BrowseDesignsUseCase {

    /** Every design, ordered by product id. */
    List<DesignView> listDesigns();

    DesignView getDesign(UUID productId);
}
