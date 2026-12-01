package com.example.bookstore.security;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.example.bookstore.config.AppProperties;

@Configuration
@EnableMethodSecurity // enables @PreAuthorize / @PostAuthorize
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // Stateless JWT API: no server session, no session cookie.
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF attacks ride on cookies the browser sends automatically. Our API is
                // authorized by the Authorization header, which browsers never auto-send.
                // (The refresh cookie is SameSite=Strict + path-limited, see AuthController.)
                .csrf(csrf -> csrf.disable())
                .cors(cors -> {})
                // The H2 console renders in frames
                .headers(h -> h.frameOptions(f -> f.sameOrigin()))

                // ---- URL-level rules: first match wins, so go from specific to general ----
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/books", "/api/books/*").permitAll()
                        .requestMatchers("/api/books/**").hasRole("ADMIN")      // POST/PUT/DELETE
                        .requestMatchers(HttpMethod.GET, "/api/orders").hasRole("ADMIN") // all orders
                        .requestMatchers("/api/orders/**").hasRole("USER")
                        .requestMatchers("/h2-console/**", "/error").permitAll()
                        .anyRequest().authenticated())

                // Validates "Authorization: Bearer <jwt>" on every request using our JwtDecoder
                .oauth2ResourceServer(rs -> rs
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(JsonSecurityErrorHandlers.unauthorized()))

                .exceptionHandling(e -> e
                        .authenticationEntryPoint(JsonSecurityErrorHandlers.unauthorized())
                        .accessDeniedHandler(JsonSecurityErrorHandlers.forbidden()));

        return http.build();
    }

    /** Maps the JWT "roles" claim ["ADMIN","USER"] to authorities ROLE_ADMIN, ROLE_USER. */
    @Bean
    JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("roles");
        authorities.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }

    /** Used by the login endpoint to check username + password against the DB. */
    @Bean
    AuthenticationManager authenticationManager(UserDetailsService uds, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(uds);
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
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
        config.setAllowCredentials(true); // allow the refresh cookie
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
