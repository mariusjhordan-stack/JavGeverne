package com.cronos.catalog.application.dto;

/** One message of the advisor conversation; role is "user" (the customer) or "model" (the advisor). */
public record ChatMessage(String role, String text) {}
