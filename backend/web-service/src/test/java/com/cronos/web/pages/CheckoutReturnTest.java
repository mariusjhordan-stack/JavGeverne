package com.cronos.web.pages;

import com.cronos.web.session.SignInRequired;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class CheckoutReturnTest {
    @Test
    void signInPreservesTheStripeReturnQuery() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/checkout/success");
        request.setQueryString("order=123e4567-e89b-12d3-a456-426614174000&session_id=cs_test_123");
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertThat(new SignInRequired().preHandle(request, response, null)).isFalse();
        String from = URLDecoder.decode(response.getRedirectedUrl().substring("/login?from=".length()), StandardCharsets.UTF_8);
        assertThat(StorePages.safeBack(from))
                .isEqualTo("/checkout/success?order=123e4567-e89b-12d3-a456-426614174000&session_id=cs_test_123");
    }
}
