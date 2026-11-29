package com.cronos.catalog.application.dto;

import java.time.LocalDateTime;

public record CategoryView(Long id, String name, String description, String slug, LocalDateTime createdAt) {}
