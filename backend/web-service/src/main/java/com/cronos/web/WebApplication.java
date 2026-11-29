package com.cronos.web;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The storefront: pages are rendered on the server with Thymeleaf from the API gateway's data. The browser keeps no
 * token; the session lives here, and the few interactive pieces (3D view, try-on, advisor) reach the API through
 * {@code /api/**}, which this application forwards to the gateway with the session's credentials.
 */
@SpringBootApplication
public class WebApplication {
    public static void main(String[] args) {
        SpringApplication.run(WebApplication.class, args);
    }
}
