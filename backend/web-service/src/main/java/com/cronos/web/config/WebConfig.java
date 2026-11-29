package com.cronos.web.config;

import com.cronos.web.session.Csrf;
import com.cronos.web.session.SignInRequired;
import org.springframework.boot.web.server.MimeMappings;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.servlet.server.ConfigurableServletWebServerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;

/** Caching of the static files (same lifetimes nginx gave them), form protection and the private pages. */
@Configuration
public class WebConfig implements WebMvcConfigurer {
    private final Csrf csrf;
    private final SignInRequired signIn;

    public WebConfig(Csrf csrf, SignInRequired signIn) {
        this.csrf = csrf;
        this.signIn = signIn;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(csrf).addPathPatterns("/**");
        registry.addInterceptor(signIn).addPathPatterns("/checkout", "/checkout/**", "/profile", "/profile/**", "/orders", "/orders/**",
                "/admin", "/admin/**");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/assets/**").addResourceLocations("classpath:/static/assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        registry.addResourceHandler("/images/**").addResourceLocations("classpath:/static/images/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(30)).cachePublic().immutable());
        registry.addResourceHandler("/mediapipe/**").addResourceLocations("classpath:/static/mediapipe/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic());
        registry.addResourceHandler("/models/**").addResourceLocations("classpath:/static/models/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
        registry.addResourceHandler("/favicon.svg").addResourceLocations("classpath:/static/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(1)).cachePublic());
    }

    /** Types the 3D view and the hand tracker need, which the servlet container does not know. */
    @Bean
    public WebServerFactoryCustomizer<ConfigurableServletWebServerFactory> mimeTypes() {
        return factory -> {
            MimeMappings mappings = new MimeMappings(MimeMappings.DEFAULT);
            mappings.add("glb", "model/gltf-binary");
            mappings.add("wasm", "application/wasm");
            mappings.add("tflite", "application/octet-stream");
            mappings.add("binarypb", "application/octet-stream");
            mappings.add("data", "application/octet-stream");
            mappings.add("webp", "image/webp");
            factory.setMimeMappings(mappings);
        };
    }
}
