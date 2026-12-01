package com.example.bookstore.user;

import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.example.bookstore.security.KeycloakRealmRoleConverter;

/**
 * Any authenticated user. There is no user table: everything comes from the validated token.
 * Compare "keycloakRoles" (raw claim) with "authorities" (what Spring actually checks).
 */
@RestController
public class MeController {

    public record MeResponse(String sub, String username, String email, String clientId,
                             List<String> audience, List<String> keycloakRoles, List<String> authorities) {
    }

    @GetMapping("/api/me")
    public MeResponse me(@AuthenticationPrincipal Jwt jwt, JwtAuthenticationToken auth) {
        return new MeResponse(
                jwt.getSubject(),
                jwt.getClaimAsString("preferred_username"),
                jwt.getClaimAsString("email"),
                jwt.getClaimAsString("azp"), // "authorized party": the client the token was issued to
                jwt.getAudience(),
                KeycloakRealmRoleConverter.rawRoles(jwt),
                auth.getAuthorities().stream().map(GrantedAuthority::getAuthority).sorted().toList());
    }
}
