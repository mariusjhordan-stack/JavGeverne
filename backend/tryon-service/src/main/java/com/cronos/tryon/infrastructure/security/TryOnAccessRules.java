package com.cronos.tryon.infrastructure.security;

import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AuthorizeHttpRequestsConfigurer;
import org.springframework.stereotype.Component;

/** Designs can be read by anyone; photos need a signed-in user (each sees only their own, enforced by the use case). */
@Component
public class TryOnAccessRules implements ApiAccessRules {

    @Override
    public void configure(AuthorizeHttpRequestsConfigurer<HttpSecurity>.AuthorizationManagerRequestMatcherRegistry auth) {
        auth.requestMatchers(HttpMethod.GET, "/api/tryon/designs/**").permitAll();
        auth.requestMatchers(HttpMethod.HEAD, "/api/tryon/designs/**").permitAll();
        auth.requestMatchers("/api/**").authenticated();
    }
}
