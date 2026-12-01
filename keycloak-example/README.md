# Bookstore with Keycloak

The same bookstore as the [first example](../README.md), but **Keycloak** handles login, registration, token refresh and logout. Spring Boot is a pure **OAuth2 resource server**: it never sees a password and never creates a token. It only checks the tokens Keycloak issues.

- **Keycloak 26.8** in Docker Compose, on port **8180**
- **backend/**: Spring Boot 4.2 (Spring Security 7), Java 21, H2, on port **8081**
- **frontend/**: React + TypeScript + Vite with [oidc-client-ts](https://github.com/authts/oidc-client-ts), on port **5174**

All three ports differ from the first example's (8080, 5173), so both examples can run at the same time. The design and the reasons behind it are in [SPEC.md](SPEC.md).

## Run it

```bash
cd keycloak-example

# Terminal 1: Keycloak on http://localhost:8180 (first start takes ~20s)
docker compose up -d --wait

# Terminal 2: API on http://localhost:8081
cd backend
./mvnw spring-boot:run

# Terminal 3: UI on http://localhost:5174
cd frontend
npm install
npm run dev
```

Open http://localhost:5174 and click **Login**. You'll land on Keycloak's login page.

### Two different "admin" logins

| Where | Username | Password | What it is |
|---|---|---|---|
| Bookstore app (realm `bookstore`) | `admin` | `admin123` | Bookstore user with roles ADMIN, USER |
| Bookstore app (realm `bookstore`) | `user` | `user123` | Bookstore user with role USER |
| Keycloak admin console, http://localhost:8180/admin (realm `master`) | `admin` | `admin` | Manages Keycloak itself: realms, clients, users, roles |

They're unrelated accounts in different realms. Self-registered users (the **Register** button) get the `USER` role automatically.

### Reset and persistence

| Command | Effect |
|---|---|
| `docker compose stop` / `start` | Keeps users and console changes |
| `docker compose down` | Deletes everything. The next `up` imports [keycloak/realm-bookstore.json](keycloak/realm-bookstore.json) again |
| Restart the backend | Books and orders reset (H2 in memory) |

`--import-realm` only imports a realm that doesn't exist yet, so editing the JSON has no effect until you run `docker compose down`.

To keep changes made in the admin console, export them: in the `bookstore` realm, open **Realm settings → Action (top right) → Partial export**, include clients and roles, and merge what you need into `realm-bookstore.json`. A partial export leaves out users and secrets, so add users to the JSON by hand. (`kc.sh export` doesn't work here: the running dev server keeps its embedded database locked.)

## How Keycloak's port is changed

Keycloak listens on 8080 by default, the same as Spring Boot. [docker-compose.yml](docker-compose.yml) moves it **inside the container** and publishes the same number:

```yaml
environment:
  KC_HTTP_PORT: 8180
  KC_HOSTNAME: http://localhost:8180
ports:
  - "8180:8180"
```

A plain `"8180:8080"` mapping would also avoid the port clash. The reason to do it this way is the **issuer**. Keycloak writes its own URL into every token's `iss` claim, and Spring Boot rejects any token whose `iss` isn't exactly `issuer-uri`, port included. With the setup above, Keycloak's URL is `http://localhost:8180` everywhere: in the browser, in Spring Boot, and inside the container. `KC_HOSTNAME` pins it so it can't change with how Keycloak is reached.

The health endpoint is on Keycloak's management port (9000). That port isn't published, so it can't clash with anything on your machine. Only the container's health check uses it.

## Routes

| Endpoint | Access |
|---|---|
| `GET /api/books`, `GET /api/books/{id}` | Public |
| `POST/PUT/DELETE /api/books/**` | ADMIN |
| `POST /api/orders`, `GET /api/orders/me` | USER |
| `GET /api/orders/{id}` | Owner of the order (by `sub`), or ADMIN |
| `GET /api/orders` | ADMIN |
| `GET /api/me` | Any valid token |

There's no `/api/auth/**` any more. To call the API by hand, use [requests.http](requests.http) (VS Code REST Client). It gets tokens from Keycloak first.

## How auth works

```
Click Login ──► browser goes to Keycloak /auth?client_id=bookstore-spa&code_challenge=…   (PKCE, S256)
          │  the user types the password on KEYCLOAK's page, never on ours
          ▼
       Keycloak redirects to http://localhost:5174/callback?code=…
          │  oidc-client-ts POSTs code + code_verifier to Keycloak's token endpoint
          ▼
       access token (5 min) + ID token + refresh token          ← kept in sessionStorage

Each API call ──► Authorization: Bearer <access token>
          │  Spring: signature (Keycloak's RSA public key from JWKS), exp, iss, aud = bookstore-api
          │  realm_access.roles → ROLE_USER / ROLE_ADMIN   (Keycloak's built-in roles are dropped)
          ▼
       URL rules (SecurityConfig) + @PreAuthorize / @PostAuthorize (controllers)

~1 min before expiry ──► refresh_token grant at Keycloak (automaticSilentRenew)
Logout ──► Keycloak /logout?id_token_hint=…  → the SSO session ends → back to the app
```

Spring finds Keycloak's public keys by itself. On the **first request**, not at startup, it reads `http://localhost:8180/realms/bookstore/.well-known/openid-configuration`, follows its `jwks_uri`, and caches the keys. So the backend starts fine before Keycloak does. Public endpoints work, but any request with a token gets a **500** until Keycloak is reachable. That's safe (nobody gets in), but it isn't a 401.

## What changed compared to the first example

| First example | Here |
|---|---|
| `AuthController`, `AuthService`, login/register/refresh/logout endpoints | Gone. Keycloak's pages and endpoints do this |
| `RefreshToken` table, rotation, reuse detection | Gone. Keycloak issues and manages refresh tokens |
| `JwtService`, `JwtKeyConfig`, HS256 shared secret | Gone. Keycloak signs with RS256. One line, `issuer-uri`, replaces them |
| `User` table, BCrypt, `UserDetailsService` | Gone. Keycloak owns users |
| Flat `"roles": ["USER"]` claim | Nested `"realm_access": {"roles": [...]}` → `KeycloakRealmRoleConverter` |
| Order owner = username | Order owner = `sub` (stable UUID). Usernames can be changed in Keycloak |
| Access token in JS memory, refresh token in an HttpOnly cookie | Both in `sessionStorage`. Easier, but readable by XSS (see exercise 6) |
| No audience check | `audiences: bookstore-api`. Tokens for other apps in the realm are rejected |

## Where to look

| Concept | File |
|---|---|
| Keycloak port, import, health check | [docker-compose.yml](docker-compose.yml) |
| Realm, roles, clients, PKCE, audience mapper, demo users | [keycloak/realm-bookstore.json](keycloak/realm-bookstore.json) |
| `issuer-uri` and `audiences`: all the token-checking config | [backend/src/main/resources/application.yml](backend/src/main/resources/application.yml) |
| Filter chain, URL rules, stateless sessions, CORS | [SecurityConfig.java](backend/src/main/java/com/example/bookstore/security/SecurityConfig.java) |
| `realm_access.roles` → `ROLE_*` | [KeycloakRealmRoleConverter.java](backend/src/main/java/com/example/bookstore/security/KeycloakRealmRoleConverter.java) |
| Ownership by `sub` (IDOR protection) | [OrderController.java](backend/src/main/java/com/example/bookstore/order/OrderController.java) |
| Identity straight from the token | [MeController.java](backend/src/main/java/com/example/bookstore/user/MeController.java) |
| A fake Keycloak for tests (discovery + JWKS + signed tokens) | [FakeKeycloak.java](backend/src/test/java/com/example/bookstore/support/FakeKeycloak.java) |
| Security tests: issuer, audience, signature, expiry, roles, ownership | [SecurityRulesTest.java](backend/src/test/java/com/example/bookstore/SecurityRulesTest.java) |
| OIDC client settings | [frontend/src/auth/oidc.ts](frontend/src/auth/oidc.ts) |
| Login/logout/register redirects, roles for the UI | [frontend/src/auth/AuthContext.tsx](frontend/src/auth/AuthContext.tsx) |
| Finishing the code exchange | [frontend/src/pages/CallbackPage.tsx](frontend/src/pages/CallbackPage.tsx) |
| Bearer header, renew once on 401 | [frontend/src/api/client.ts](frontend/src/api/client.ts) |
| Access token vs ID token, probe endpoints | [frontend/src/pages/SecurityLabPage.tsx](frontend/src/pages/SecurityLabPage.tsx) (`/lab`) |

Run the backend tests with `cd backend && ./mvnw test`. They don't need Docker or Keycloak: [FakeKeycloak](backend/src/test/java/com/example/bookstore/support/FakeKeycloak.java) serves the discovery document and keys from inside the test JVM, so the real `issuer-uri` and `audiences` config is exercised.

## Things to try in the Security Lab (`/lab`)

- Compare the **access token** with the **ID token**. Look at `aud`, `azp` and `typ`.
- Send **my ID token (wrong audience)** to the API. It's validly signed by the same Keycloak, yet every call gets 401, because its `aud` is `bookstore-spa`, not `bookstore-api`.
- Send a **tampered** token to the public `GET /api/books`. It returns 401, not 200: a broken `Authorization` header is rejected before `permitAll` is even considered.
- As `user`, read order #1 (admin's) and order #2 (your own).

## Practice exercises

1. Move roles from realm roles to **client roles** (`resource_access.bookstore-api.roles`) and update the converter. When would you pick one over the other?
2. Log in, call the API once, then `docker compose stop`. Which calls still work, and why? (Hint: what has Spring already cached?) Then restart the backend while Keycloak is still stopped and call the API again.
3. In the admin console, go to Realm settings → Keys → Providers and add a new RSA key with a higher priority. Log in again and watch Spring accept the new `kid` without a restart.
4. Add a `MODERATOR` realm role that can edit but not delete books. What changes in Keycloak, in the converter's allow-list, and in the URL rules?
5. Add a confidential client `inventory-service` that uses the **client credentials** flow to call a new `POST /api/books/restock` endpoint. How do you tell a machine caller from a human one in the token?
6. Rebuild the frontend login as a **BFF**: Spring Boot becomes an OAuth2 *client* (`spring-boot-starter-oauth2-client`), keeps tokens on the server, and gives the browser only a session cookie. Compare the XSS exposure with `sessionStorage`.
7. Turn on OTP (two-factor) for `admin`: Authentication → Required actions → Configure OTP. No code changes.
8. Set the access token lifespan to 1 minute and end `user`'s session in the admin console (Users → user → Sessions). How long can the open app still call the API? Why? What would token introspection change?
9. Remove `audiences` from `application.yml` and run request 15 in `requests.http` again.
