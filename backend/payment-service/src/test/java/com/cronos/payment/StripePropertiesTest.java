package com.cronos.payment;

import com.cronos.payment.config.StripeProperties;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class StripePropertiesTest {
    private final StripeProperties properties = new StripeProperties("test", "secret", "https://api.stripe.com",
            "https://shop.cronos.test", "http://localhost:8080,https://preview.cronos.test", "", "", 300);

    @Test
    void allowedOriginReturnsToTheStoreThatStartedCheckout() {
        assertThat(properties.returnUrl("success", "http://localhost:8080"))
                .isEqualTo("http://localhost:8080/checkout/success");
        assertThat(properties.returnUrl("cancel", "https://preview.cronos.test"))
                .isEqualTo("https://preview.cronos.test/checkout/cancel");
    }

    @Test
    void unlistedOrMalformedOriginsCannotRedirectCustomers() {
        for (String origin : new String[]{"https://evil.test", "https://shop.cronos.test.evil.test",
                "https://shop.cronos.test/path", "//shop.cronos.test", "https://user@shop.cronos.test"}) {
            assertThat(properties.returnUrl("success", origin)).isEqualTo("https://shop.cronos.test/checkout/success");
        }
    }
}
