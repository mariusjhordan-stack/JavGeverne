package com.cronos.tryon.application.port.in;

import com.cronos.tryon.application.dto.DesignView;

import java.util.Map;
import java.util.UUID;

/** Administrator: giving a catalogue product its design, changing it and removing it. */
public interface ManageDesignsUseCase {

    /** Creates or replaces the design of a product the catalogue knows. */
    DesignView saveDesign(UUID productId, Map<String, Object> traits);

    void deleteDesign(UUID productId);
}
