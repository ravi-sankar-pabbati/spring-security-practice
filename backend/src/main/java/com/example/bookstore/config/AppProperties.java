package com.example.bookstore.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public record AppProperties(Jwt jwt, RefreshCookie refreshCookie, Cors cors) {

    public record Jwt(String secret, String issuer, Duration accessTokenTtl, Duration refreshTokenTtl) {
    }

    public record RefreshCookie(String name, boolean secure) {
    }

    public record Cors(List<String> allowedOrigins) {
    }
}
