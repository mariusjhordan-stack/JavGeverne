package com.cronos.tryon.application.port.out;

import java.util.UUID;

/** What this service needs to know about a catalogue product. */
public record CatalogProduct(UUID id, String name, String brandName) {}
