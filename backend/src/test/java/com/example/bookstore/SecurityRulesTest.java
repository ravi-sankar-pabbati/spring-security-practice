package com.example.bookstore;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityRulesTest {

    @Autowired
    MockMvc mvc;

    // jwt() fakes a validated token - lets us test authorization rules without logging in
    static RequestPostProcessor asUser() {
        return jwt().jwt(j -> j.subject("user")).authorities(new SimpleGrantedAuthority("ROLE_USER"));
    }

    static RequestPostProcessor asAdmin() {
        return jwt().jwt(j -> j.subject("admin")).authorities(
                new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_USER"));
    }

    static final String NEW_BOOK = """
            {"title":"Test Book","author":"Tester","price":10.00}""";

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
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void userCannotCreateBook() throws Exception {
        mvc.perform(post("/api/books").with(asUser())
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_BOOK))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCanCreateBook() throws Exception {
        mvc.perform(post("/api/books").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON).content(NEW_BOOK))
                .andExpect(status().isCreated());
    }

    @Test
    void userCannotListAllOrders() throws Exception {
        mvc.perform(get("/api/orders").with(asUser())).andExpect(status().isForbidden());
    }

    @Test
    void adminCanListAllOrders() throws Exception {
        mvc.perform(get("/api/orders").with(asAdmin())).andExpect(status().isOk());
    }

    @Test
    void userCannotReadSomeoneElsesOrder() throws Exception {
        String body = mvc.perform(post("/api/orders").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"bookId":1,"quantity":1}"""))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String id = body.replaceAll(".*\"id\":(\\d+).*", "$1");

        mvc.perform(get("/api/orders/" + id).with(asUser())).andExpect(status().isForbidden());
        mvc.perform(get("/api/orders/" + id).with(asAdmin())).andExpect(status().isOk());
    }

    @Test
    void realLoginIssuesWorkingJwtAndRefreshCookie() throws Exception {
        String body = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"user","password":"user123"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken", notNullValue()))
                .andExpect(jsonPath("$.roles", hasItem("USER")))
                .andExpect(cookie().httpOnly("refresh_token", true))
                .andReturn().getResponse().getContentAsString();
        String token = body.replaceAll(".*\"accessToken\":\"([^\"]+)\".*", "$1");

        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("user"));
    }

    @Test
    void wrongPasswordIs401() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"username":"user","password":"wrong"}"""))
                .andExpect(status().isUnauthorized());
    }
}
