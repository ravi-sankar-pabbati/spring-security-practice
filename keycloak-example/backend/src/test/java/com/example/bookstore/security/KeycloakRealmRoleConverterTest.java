package com.example.bookstore.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

class KeycloakRealmRoleConverterTest {

    final KeycloakRealmRoleConverter converter = new KeycloakRealmRoleConverter();

    static Jwt jwtWith(String claim, Object value) {
        return Jwt.withTokenValue("t").header("alg", "none").subject("s").claim(claim, value).build();
    }

    List<String> authorities(Jwt jwt) {
        return converter.convert(jwt).stream().map(GrantedAuthority::getAuthority).toList();
    }

    @Test
    void mapsAppRolesAndIgnoresKeycloakBuiltIns() {
        Jwt jwt = jwtWith("realm_access", Map.of("roles",
                List.of("default-roles-bookstore", "offline_access", "uma_authorization", "ADMIN", "USER")));
        assertThat(authorities(jwt)).containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_USER");
    }

    @Test
    void roleNamesAreCaseSensitive() {
        assertThat(authorities(jwtWith("realm_access", Map.of("roles", List.of("user", "Admin"))))).isEmpty();
    }

    @Test
    void missingClaimMeansNoAuthorities() {
        assertThat(authorities(jwtWith("scope", "openid"))).isEmpty();
    }

    @Test
    void emptyOrMalformedClaimMeansNoAuthorities() {
        assertThat(authorities(jwtWith("realm_access", Map.of("roles", List.of())))).isEmpty();
        assertThat(authorities(jwtWith("realm_access", Map.of("roles", "ADMIN")))).isEmpty();
        assertThat(authorities(jwtWith("realm_access", "ADMIN"))).isEmpty();
    }

    @Test
    void flatRolesClaimFromFirstExampleIsNotUsed() {
        // The first bookstore put roles in a top-level "roles" claim. Keycloak doesn't.
        assertThat(authorities(jwtWith("roles", List.of("ADMIN")))).isEmpty();
    }
}
