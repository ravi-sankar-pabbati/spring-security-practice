package com.example.bookstore.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.example.bookstore.auth.AuthDtos.RegisterRequest;
import com.example.bookstore.config.AppProperties;
import com.example.bookstore.security.JwtService;
import com.example.bookstore.security.JwtService.AccessToken;
import com.example.bookstore.user.Role;
import com.example.bookstore.user.User;
import com.example.bookstore.user.UserRepository;

@Service
public class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final AuthenticationManager authenticationManager;
    private final UserDetailsService userDetailsService;
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AppProperties props;

    public AuthService(AuthenticationManager authenticationManager, UserDetailsService userDetailsService,
                       UserRepository users, RefreshTokenRepository refreshTokens,
                       PasswordEncoder passwordEncoder, JwtService jwtService, AppProperties props) {
        this.authenticationManager = authenticationManager;
        this.userDetailsService = userDetailsService;
        this.users = users;
        this.refreshTokens = refreshTokens;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.props = props;
    }

    /** Access token for the response body + raw refresh token for the cookie. */
    public record Tokens(AccessToken accessToken, String refreshToken, String username) {
    }

    @Transactional
    public Tokens register(RegisterRequest req) {
        if (users.existsByUsername(req.username())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Username already taken");
        }
        users.save(new User(req.username(), passwordEncoder.encode(req.password()), Set.of(Role.USER)));
        return issueTokens(userDetailsService.loadUserByUsername(req.username()));
    }

    @Transactional
    public Tokens login(String username, String password) {
        // Throws BadCredentialsException on wrong username OR password (same error on purpose,
        // so attackers can't tell which usernames exist).
        Authentication auth = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(username, password));
        return issueTokens((UserDetails) auth.getPrincipal());
    }

    /**
     * Refresh token ROTATION: each refresh token works once. If an already-used
     * token shows up again, someone may have stolen it -> revoke the whole family.
     */
    @Transactional(noRollbackFor = BadCredentialsException.class)
    public Tokens refresh(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BadCredentialsException("Missing refresh token");
        }
        RefreshToken stored = refreshTokens.findByTokenHash(hash(rawRefreshToken))
                .orElseThrow(() -> new BadCredentialsException("Invalid refresh token"));

        if (stored.isRevoked()) {
            refreshTokens.revokeAllForUser(stored.getUsername());
            throw new BadCredentialsException("Refresh token reuse detected");
        }
        if (stored.getExpiresAt().isBefore(Instant.now())) {
            throw new BadCredentialsException("Refresh token expired");
        }
        stored.revoke();
        // Reload the user so role changes take effect on the next access token
        return issueTokens(userDetailsService.loadUserByUsername(stored.getUsername()));
    }

    @Transactional
    public void logout(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        refreshTokens.findByTokenHash(hash(rawRefreshToken)).ifPresent(RefreshToken::revoke);
    }

    private Tokens issueTokens(UserDetails user) {
        AccessToken access = jwtService.createAccessToken(user);

        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String rawRefresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        refreshTokens.save(new RefreshToken(hash(rawRefresh), user.getUsername(),
                Instant.now().plus(props.jwt().refreshTokenTtl())));

        return new Tokens(access, rawRefresh, user.getUsername());
    }

    private static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
