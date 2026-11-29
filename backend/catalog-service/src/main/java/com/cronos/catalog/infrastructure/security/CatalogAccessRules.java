package com.cronos.catalog.infrastructure.security;

import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

@Component
public class CatalogAccessRules implements ApiAccessRules {

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers(HttpMethod.GET, "/api/products/**", "/api/brands/**", "/api/categories/**").permitAll();
        auth.requestMatchers(HttpMethod.POST, "/api/advisor/chat").permitAll();
        auth.requestMatchers("/api/**").authenticated();
    }
}
