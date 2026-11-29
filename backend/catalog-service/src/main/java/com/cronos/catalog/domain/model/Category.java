package com.cronos.catalog.domain.model;

import java.time.LocalDateTime;

/** Family of watches (dive, dress, chronograph...). Read-only for this service. */
public record Category(Long id, String name, String description, String slug, LocalDateTime createdAt) {}
