package com.example.bookstore.auth;

import java.time.Instant;
import java.util.List;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) {
    }

    public record RegisterRequest(
            @NotBlank @Size(min = 3, max = 30)
            @Pattern(regexp = "^[a-zA-Z0-9_.-]+$", message = "only letters, digits, _ . - allowed")
            String username,
            @NotBlank @Size(min = 8, max = 72, message = "must be 8-72 characters") // BCrypt max is 72 bytes
            String password) {
    }

    /** The refresh token is NOT in the body - it goes in an HttpOnly cookie. */
    public record TokenResponse(String accessToken, String tokenType, Instant expiresAt,
                                String username, List<String> roles) {
    }
}
