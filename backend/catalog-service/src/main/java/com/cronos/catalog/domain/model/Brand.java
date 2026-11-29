package com.cronos.catalog.domain.model;

import java.time.LocalDateTime;

/** Watch house (Rolex, Omega, the store's own lines...). Read-only for this service. */
public record Brand(Long id, String name, String slug, String description, String story, String logoUrl,
                    String imageUrl, String country, LocalDateTime createdAt) {}
