package com.cronos.tryon.infrastructure.adapter.in.web.dto;

import java.util.Map;

/** Body of PUT /api/admin/tryon/designs/{productId}. The traits are checked by the domain (DesignTraits). */
public record DesignRequest(Map<String, Object> traits) {}
