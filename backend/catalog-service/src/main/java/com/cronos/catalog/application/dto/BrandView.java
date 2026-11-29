package com.cronos.catalog.application.dto;

public record BrandView(Long id, String name, String slug, String description, String story, String imageUrl,
                        String country, long productCount) {}
