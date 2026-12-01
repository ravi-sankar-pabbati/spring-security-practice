package com.example.bookstore;

import static com.example.bookstore.config.DataSeeder.ADMIN_SUB;
import static com.example.bookstore.config.DataSeeder.USER_SUB;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.example.bookstore.support.FakeKeycloak;

/**
 * Real RS256 tokens, real issuer-uri discovery, real audience check, real role converter.
 * Only Keycloak itself is replaced (see FakeKeycloak), so no Docker is needed.
 */
@SpringBootTest
@AutoConfigureMockMvc
class SecurityRulesTest {

    @DynamicPropertySource
    static void pointAtFakeKeycloak(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri", () -> FakeKeycloak.ISSUER);
    }

    @Autowired
    MockMvc mvc;

    static final FakeKeycloak.Token USER = FakeKeycloak.token(USER_SUB, "user", "USER");
    static final FakeKeycloak.Token ADMIN = FakeKeycloak.token(ADMIN_SUB, "admin", "ADMIN", "USER");

    static RequestPostProcessor bearer(FakeKeycloak.Token token) {
        String jwt = token.sign();
        return request -> {
            request.addHeader("Authorization", "Bearer " + jwt);
            return request;
        };
    }

    static final String NEW_BOOK = """
            {"title":"Test Book","author":"Tester","price":10.00}""";

    // ---------------------------------------------------------------- authentication (401)

    @Test
    void booksArePublic() throws Exception {
        mvc.perform(get("/api/books")).andExpect(status().isOk());
    }

    @Test
    void protectedEndpointWithoutTokenIs401() throws Exception {
        mvc.perform(get("/api/orders/me")).andExpect(status().isUnauthorized());
    }

    @Test
    void garbageTokenIs401() throws Exception {
        mvc.perform(get("/api/me").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenForAnotherAudienceIs401() throws Exception {
        // Same realm, same signing key, same user - but issued for a different client.
        mvc.perform(get("/api/me").with(bearer(USER.aud("account")))).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/me").with(bearer(USER.aud(List.of("other-app", "account")))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenFromAnotherIssuerIs401() throws Exception {
        mvc.perform(get("/api/me").with(bearer(USER.issuer("http://localhost:8180/realms/other"))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tokenSignedWithUnknownKeyIs401() throws Exception {
        mvc.perform(get("/api/me").with(bearer(USER.signedBy(FakeKeycloak.foreignKey()))))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void expiredTokenIs401() throws Exception {
        // Spring allows 60s of clock skew by default, so go well past it
        mvc.perform(get("/api/me").with(bearer(USER.expiresAt(Instant.now().minusSeconds(120)))))
                .andExpect(status().isUnauthorized());
    }

    // ---------------------------------------------------------------- identity from the token

    @Test
    void meShowsIdentityAndOnlyAppRolesBecomeAuthorities() throws Exception {
        mvc.perform(get("/api/me").with(bearer(USER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sub").value(USER_SUB))
                .andExpect(jsonPath("$.username").value("user"))
                .andExpect(jsonPath("$.keycloakRoles.length()").value(3))
                // ROLE_USER comes from our converter. FACTOR_BEARER is added by Spring Security 7
                // itself: it records HOW the user authenticated, for multi-factor rules.
                .andExpect(jsonPath("$.authorities", containsInAnyOrder("FACTOR_BEARER", "ROLE_USER")));
    }

    @Test
    void tokenWithoutAppRolesIsAuthenticatedButForbidden() throws Exception {
        var noRoles = FakeKeycloak.token("a1b2c3d4-0000-4000-8000-0000000000ff", "nobody");
        mvc.perform(get("/api/me").with(bearer(noRoles))).andExpect(status().isOk());
        mvc.perform(get("/api/orders/me").with(bearer(noRoles))).andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- authorization (403)

    @Test
    void userCannotCreateBook() throws Exception {
        mvc.perform(post("/api/books").with(bearer(USER))
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_BOOK))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanCreateBook() throws Exception {
        mvc.perform(post("/api/books").with(bearer(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_BOOK))
                .andExpect(status().isCreated());
    }

    @Test
    void userCannotListAllOrders() throws Exception {
        mvc.perform(get("/api/orders").with(bearer(USER))).andExpect(status().isForbidden());
    }

    @Test
    void adminCanListAllOrders() throws Exception {
        mvc.perform(get("/api/orders").with(bearer(ADMIN))).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- ownership by "sub"

    @Test
    void seededOrderOneBelongsToAdmin() throws Exception {
        mvc.perform(get("/api/orders/1").with(bearer(USER))).andExpect(status().isForbidden());
        mvc.perform(get("/api/orders/1").with(bearer(ADMIN))).andExpect(status().isOk());
    }

    @Test
    void placedOrderIsOwnedBySubNotUsername() throws Exception {
        mvc.perform(post("/api/orders").with(bearer(USER))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"bookId":2,"quantity":1}"""))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.ownerSub").value(USER_SUB))
                .andExpect(jsonPath("$.username").value("user"));

        // Someone renamed in Keycloak to "user" has a different sub, so they can't see user's orders
        var impostor = FakeKeycloak.token("a1b2c3d4-0000-4000-8000-0000000000ee", "user", "USER");
        mvc.perform(get("/api/orders/2").with(bearer(impostor))).andExpect(status().isForbidden());
        mvc.perform(get("/api/orders/2").with(bearer(USER))).andExpect(status().isOk());
    }
}
