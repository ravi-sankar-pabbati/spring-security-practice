package com.example.bookstore.security;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Turns Keycloak's realm roles into Spring authorities.
 *
 * <pre>
 * Keycloak puts roles here (nested, not a flat "roles" claim like our first example):
 *   "realm_access": { "roles": ["default-roles-bookstore", "offline_access", "uma_authorization", "USER"] }
 * We produce:
 *   [ROLE_USER]
 * </pre>
 *
 * Only roles on the allow-list become authorities. Keycloak adds its own built-in roles to every
 * token, and an admin could create new realm roles at any time; neither should silently start
 * meaning something to this API.
 */
public class KeycloakRealmRoleConverter implements Converter<Jwt, Collection<GrantedAuthority>> {

    static final Set<String> APP_ROLES = Set.of("USER", "ADMIN");

    @Override
    public Collection<GrantedAuthority> convert(Jwt jwt) {
        return rawRoles(jwt).stream()
                .filter(APP_ROLES::contains) // exact match: "user" or "Admin" are not accepted
                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority("ROLE_" + role))
                .toList();
    }

    /** Everything in realm_access.roles, unfiltered. Empty if the claim is missing or malformed. */
    public static List<String> rawRoles(Jwt jwt) {
        if (!(jwt.getClaims().get("realm_access") instanceof Map<?, ?> realmAccess)) {
            return List.of();
        }
        if (!(realmAccess.get("roles") instanceof Collection<?> roles)) {
            return List.of();
        }
        return roles.stream().filter(String.class::isInstance).map(String.class::cast).toList();
    }
}
