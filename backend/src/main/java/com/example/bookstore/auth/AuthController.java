package com.example.bookstore.auth;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.bookstore.auth.AuthDtos.LoginRequest;
import com.example.bookstore.auth.AuthDtos.RegisterRequest;
import com.example.bookstore.auth.AuthDtos.TokenResponse;
import com.example.bookstore.auth.AuthService.Tokens;
import com.example.bookstore.config.AppProperties;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final String COOKIE_PATH = "/api/auth"; // browser sends it ONLY to auth endpoints

    private final AuthService authService;
    private final AppProperties props;

    public AuthController(AuthService authService, AppProperties props) {
        this.authService = authService;
        this.props = props;
    }

    @PostMapping("/register")
    public ResponseEntity<TokenResponse> register(@Valid @RequestBody RegisterRequest req) {
        return withTokens(HttpStatus.CREATED, authService.register(req));
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest req) {
        return withTokens(HttpStatus.OK, authService.login(req.username(), req.password()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<TokenResponse> refresh(
            @CookieValue(name = "${app.refresh-cookie.name}", required = false) String refreshToken) {
        return withTokens(HttpStatus.OK, authService.refresh(refreshToken));
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = "${app.refresh-cookie.name}", required = false) String refreshToken) {
        authService.logout(refreshToken);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshCookie("", Duration.ZERO).toString())
                .build();
    }

    private ResponseEntity<TokenResponse> withTokens(HttpStatus status, Tokens tokens) {
        var access = tokens.accessToken();
        var body = new TokenResponse(access.value(), "Bearer", access.expiresAt(),
                tokens.username(), access.roles());
        return ResponseEntity.status(status)
                .header(HttpHeaders.SET_COOKIE,
                        refreshCookie(tokens.refreshToken(), props.jwt().refreshTokenTtl()).toString())
                .body(body);
    }

    /**
     * HttpOnly  -> JavaScript can't read it (XSS can't steal it)
     * SameSite  -> browser won't send it on cross-site requests (CSRF protection)
     * Path      -> only sent to /api/auth/*, never to the rest of the API
     */
    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(props.refreshCookie().name(), value)
                .httpOnly(true)
                .secure(props.refreshCookie().secure())
                .sameSite("Strict")
                .path(COOKIE_PATH)
                .maxAge(maxAge)
                .build();
    }
}
