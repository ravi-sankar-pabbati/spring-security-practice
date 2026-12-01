package com.example.bookstore.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * A 60-line stand-in for Keycloak, so tests don't need Docker.
 *
 * It serves the only two URLs a resource server ever calls:
 *   /realms/bookstore/.well-known/openid-configuration   (discovery: "where are your keys?")
 *   /realms/bookstore/protocol/openid-connect/certs        (JWKS: the public keys)
 * and signs tokens with the matching private key, shaped like Keycloak's.
 * The app under test uses its REAL config (issuer-uri, audiences, role converter) against it.
 */
public final class FakeKeycloak {

    private static final RSAKey SIGNING_KEY = newKey("fake-keycloak-key");
    private static final HttpServer SERVER = start();
    public static final String ISSUER = "http://localhost:" + SERVER.getAddress().getPort() + "/realms/bookstore";

    private FakeKeycloak() {
    }

    // ------------------------------------------------------------------ tokens

    public record Token(String sub, String username, Object aud, List<String> realmRoles,
                        String issuer, Instant expiresAt, RSAKey key) {

        public Token aud(Object aud) {
            return new Token(sub, username, aud, realmRoles, issuer, expiresAt, key);
        }

        public Token issuer(String issuer) {
            return new Token(sub, username, aud, realmRoles, issuer, expiresAt, key);
        }

        public Token expiresAt(Instant expiresAt) {
            return new Token(sub, username, aud, realmRoles, issuer, expiresAt, key);
        }

        public Token signedBy(RSAKey key) {
            return new Token(sub, username, aud, realmRoles, issuer, expiresAt, key);
        }

        /** Like Keycloak, add its built-in roles next to ours; the app must ignore them. */
        public String sign() {
            var roles = new java.util.ArrayList<>(List.of("default-roles-bookstore", "offline_access"));
            roles.addAll(realmRoles);
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .issuer(issuer)
                    .subject(sub)
                    .claim("aud", aud)
                    .claim("azp", "bookstore-spa")
                    .claim("preferred_username", username)
                    .claim("email", username + "@bookstore.local")
                    .claim("realm_access", Map.of("roles", roles))
                    .claim("scope", "openid profile email")
                    .jwtID(UUID.randomUUID().toString())
                    .issueTime(Date.from(expiresAt.minusSeconds(300)))
                    .expirationTime(Date.from(expiresAt))
                    .build();
            try {
                SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(key.getKeyID()).build(), claims);
                jwt.sign(new RSASSASigner(key));
                return jwt.serialize();
            } catch (JOSEException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    /** A valid token for the bookstore API, expiring in 5 minutes like Keycloak's default. */
    public static Token token(String sub, String username, String... realmRoles) {
        return new Token(sub, username, List.of("bookstore-api", "account"), List.of(realmRoles),
                ISSUER, Instant.now().plusSeconds(300), SIGNING_KEY);
    }

    /** A key pair the fake Keycloak does NOT publish: tokens signed with it must be rejected. */
    public static RSAKey foreignKey() {
        return newKey("attacker-key");
    }

    // ------------------------------------------------------------------ server

    private static HttpServer start() {
        try {
            HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/realms/bookstore/.well-known/openid-configuration", ex -> json(ex, """
                    {"issuer":"%1$s","jwks_uri":"%1$s/protocol/openid-connect/certs",
                     "id_token_signing_alg_values_supported":["RS256"]}""".formatted(ISSUER)));
            server.createContext("/realms/bookstore/protocol/openid-connect/certs",
                    ex -> json(ex, new JWKSet(SIGNING_KEY.toPublicJWK()).toString()));
            server.start();
            return server;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void json(HttpExchange ex, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().add("Content-Type", "application/json");
        ex.sendResponseHeaders(200, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }

    private static RSAKey newKey(String kid) {
        try {
            return new RSAKeyGenerator(2048).keyID(kid).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
