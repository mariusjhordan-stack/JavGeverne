package com.cronos.payment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "stripe")
public record StripeProperties(
        String secretKey,
        String webhookSecret,
        String apiBaseUrl,
        String frontendUrl,
        String allowedFrontendOrigins,
        String successUrl,
        String cancelUrl,
        long webhookMaxAgeSeconds
) {
    public boolean isConfigured() {
        return secretKey != null && !secretKey.isBlank();
    }

    public boolean hasWebhookSecret() {
        return webhookSecret != null && !webhookSecret.isBlank();
    }

    public String returnUrl(String kind, String requestedOrigin) {
        String explicit = "success".equals(kind) ? successUrl : cancelUrl;
        if (explicit != null && !explicit.isBlank()) {
            return explicit;
        }
        String base = allowedOrigin(requestedOrigin) ? requestedOrigin : frontendUrl;
        base = base.endsWith("/") ? base.substring(0, base.length() - 1) : base;
        return base + "/checkout/" + kind;
    }

    private boolean allowedOrigin(String origin) {
        if (origin == null || origin.isBlank()) return false;
        try {
            java.net.URI uri = java.net.URI.create(origin);
            if (!uri.isAbsolute() || uri.getHost() == null || uri.getRawUserInfo() != null
                    || uri.getRawPath() != null && !uri.getRawPath().isEmpty()
                    || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || !("http".equals(uri.getScheme()) || "https".equals(uri.getScheme()))) return false;
            String allowed = frontendUrl + "," + (allowedFrontendOrigins == null ? "" : allowedFrontendOrigins);
            return java.util.Arrays.stream(allowed.split(",")).map(String::trim).anyMatch(origin::equals);
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
