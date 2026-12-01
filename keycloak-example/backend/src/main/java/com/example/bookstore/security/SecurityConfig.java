package com.example.bookstore.security;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.example.bookstore.config.AppProperties;

/**
 * Compared to the first example, this API no longer logs anyone in. There is no
 * AuthenticationManager, no PasswordEncoder, no /api/auth/** and no signing key.
 * Keycloak issues tokens; this class only decides what a valid token may do.
 */
@Configuration
@EnableMethodSecurity // enables @PreAuthorize / @PostAuthorize
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // Stateless API: no server session, no session cookie.
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF attacks ride on cookies the browser sends automatically. This API is
                // authorized only by the Authorization header, which browsers never auto-send.
                .csrf(csrf -> csrf.disable())
                .cors(cors -> {})
                // The H2 console renders in frames
                .headers(h -> h.frameOptions(f -> f.sameOrigin()))

                // ---- URL-level rules: first match wins, so go from specific to general ----
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/books", "/api/books/*").permitAll()
                        .requestMatchers("/api/books/**").hasRole("ADMIN")      // POST/PUT/DELETE
                        .requestMatchers(HttpMethod.GET, "/api/orders").hasRole("ADMIN") // all orders
                        .requestMatchers("/api/orders/**").hasRole("USER")
                        .requestMatchers("/h2-console/**", "/error").permitAll()
                        .anyRequest().authenticated())

                // Validates "Authorization: Bearer <jwt>" with the JwtDecoder that Spring Boot
                // builds from spring.security.oauth2.resourceserver.jwt.issuer-uri
                .oauth2ResourceServer(rs -> rs
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(JsonSecurityErrorHandlers.unauthorized()))

                .exceptionHandling(e -> e
                        .authenticationEntryPoint(JsonSecurityErrorHandlers.unauthorized())
                        .accessDeniedHandler(JsonSecurityErrorHandlers.forbidden()));

        return http.build();
    }

    /**
     * Validated Jwt -> Authentication.
     * Authorities come from realm_access.roles (see KeycloakRealmRoleConverter).
     * The principal name stays the default, the "sub" claim, so authentication.name
     * is Keycloak's stable user id and ownership checks can compare it directly.
     */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(new KeycloakRealmRoleConverter());
        return converter;
    }

    /**
     * Only needed if the browser calls the API from another origin.
     * In dev the Vite proxy makes calls same-origin, but this shows how CORS is configured.
     */
    @Bean
    CorsConfigurationSource corsConfigurationSource(AppProperties props) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(props.cors().allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
