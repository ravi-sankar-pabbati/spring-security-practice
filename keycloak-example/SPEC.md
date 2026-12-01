# Spec: Bookstore with Keycloak as the authentication provider

Status: implemented. Section 13 lists where the build differs from the first draft.

## 1. Goal

Build a second version of the bookstore where **Keycloak** handles login instead of our own Spring Boot code. Spring Boot becomes a pure **OAuth2 resource server**. It never sees a password and never issues a token.

The domain (books and orders) and the access rules stay the same as the first example on purpose. That way the two versions can be compared side by side, and the difference is only *who issues the token and how the backend trusts it*.

### What this example should teach

| Concept | Where you see it |
|---|---|
| OpenID Connect discovery (`issuer-uri` → `.well-known/openid-configuration` → JWKS) | `application.yml` with one line of config |
| RS256 signature check with public keys fetched from Keycloak (no shared secret) | Spring's `JwtDecoder`, built automatically |
| Authorization Code flow with PKCE for a browser app | React login, the redirect to Keycloak and back |
| Mapping Keycloak's nested `realm_access.roles` claim to `ROLE_*` authorities | a custom `Converter<Jwt, ...>` |
| Audience (`aud`) validation: a token for another app must be rejected | an audience mapper in Keycloak + `audiences` in Spring |
| Identity by `sub` (a stable UUID), not by username | orders owned by `sub` |
| Single sign-out (RP-initiated logout) | logout button → Keycloak's `end_session_endpoint` |
| Running infrastructure with Docker Compose on a non-default port | `docker-compose.yml` |

### Not in scope (first version)

- Backend-for-Frontend (BFF) pattern, where tokens never reach the browser. Listed as an exercise.
- Social login (Google, GitHub), MFA, custom Keycloak themes.
- Running the Spring Boot app or the React app in Docker. Only Keycloak runs in Docker.
- A production Keycloak setup (HTTPS, external database, clustering).

## 2. Ports

Keycloak listens on **8080** by default, which is the same port as Spring Boot. All ports below are chosen so this example can run **at the same time** as the first bookstore example.

| Process | Port | Runs in |
|---|---|---|
| Keycloak | **8180** | Docker Compose |
| Spring Boot API (this example) | **8081** | host (`./mvnw spring-boot:run`) |
| React UI (this example) | **5174** | host (`npm run dev`) |
| First bookstore example (unchanged) | 8080 / 5173 | host |

### How the Keycloak port is changed

We change the port **inside the container** with `KC_HTTP_PORT=8180` and publish the same number (`8180:8180`). We do not use only a port mapping like `8180:8080`.

Why it matters: Keycloak writes its own URL into every token's `iss` (issuer) claim, and Spring Boot rejects tokens whose issuer doesn't match `issuer-uri` exactly. If Keycloak's URL is `http://localhost:8180` both inside and outside the container, the issuer is the same for the browser, for Spring Boot and for Keycloak itself, and there is nothing to get confused about. We also set `KC_HOSTNAME=http://localhost:8180` so the issuer is fixed no matter how Keycloak is reached.

Keycloak also has a management port (9000 by default) for `/health` and `/metrics`. We **don't publish it** to the host, so it can't clash with anything. The container health check uses it from inside the container.

## 3. Folder layout

```
keycloak-example/
├── SPEC.md                     ← this file
├── README.md                   how to run it, demo users, where to look
├── docker-compose.yml          Keycloak only
├── keycloak/
│   └── realm-bookstore.json    realm, roles, clients, demo users (imported on startup)
├── backend/                    Spring Boot 4.2, Java 21, H2 (books + orders only)
└── frontend/                   React + TypeScript + Vite
```

The first example in `backend/` and `frontend/` at the repo root stays untouched.

## 4. Docker Compose

```yaml
services:
  keycloak:
    image: quay.io/keycloak/keycloak:26.x   # pin the exact current version when implementing
    command: ["start-dev", "--import-realm"]
    environment:
      KC_HTTP_PORT: 8180
      KC_HOSTNAME: http://localhost:8180
      KC_HEALTH_ENABLED: "true"
      KC_BOOTSTRAP_ADMIN_USERNAME: admin   # Keycloak admin console login, dev only
      KC_BOOTSTRAP_ADMIN_PASSWORD: admin
    ports:
      - "8180:8180"
    volumes:
      - ./keycloak:/opt/keycloak/data/import:ro
    healthcheck:
      # The Keycloak image has no curl, so the check uses bash's /dev/tcp
      test: ["CMD-SHELL", "exec 3<>/dev/tcp/localhost/9000 && echo -e 'GET /health/ready HTTP/1.1\\r\\nHost: localhost\\r\\nConnection: close\\r\\n\\r\\n' >&3 && grep -q '\"UP\"' <&3"]
      interval: 10s
      retries: 15
```

Behaviour to document in the README:

- `start-dev` uses an embedded database inside the container. `docker compose down` deletes it, and the next `up` imports `realm-bookstore.json` again. That is the "reset everything" button.
- `--import-realm` only imports a realm that doesn't exist yet. Edits made in the admin console survive `stop`/`start`, but not `down`.
- To save console edits back to the JSON file, use the admin console's Partial export. `kc.sh export` can't run next to the dev server because the embedded database is locked.
- Admin console: http://localhost:8180/admin (`admin` / `admin`).

## 5. Keycloak realm (`realm-bookstore.json`)

| Item | Value |
|---|---|
| Realm | `bookstore` |
| Realm roles | `USER`, `ADMIN` |
| Default roles | `USER` is added to the realm's default roles, so every self-registered user gets it |
| User registration | enabled (Keycloak's own registration page replaces our `/register`) |
| Access token lifespan | 5 min (Keycloak default; short so silent refresh is easy to watch) |

### Clients

**`bookstore-spa`**: the React app.

- Public client (no secret, because a browser can't keep one).
- Standard flow (Authorization Code) only. Implicit flow, direct access grants (password grant) and service accounts all off.
- PKCE required, method `S256`.
- Valid redirect URIs: `http://localhost:5174/*`
- Valid post-logout redirect URIs: `http://localhost:5174/*`
- Web origins: `http://localhost:5174` (so Keycloak sends CORS headers for the token endpoint).
- Protocol mapper **Audience**: adds `bookstore-api` to the access token's `aud` claim.

**`bookstore-api`**: represents the Spring Boot API.

- Bearer-only in practice: no flows enabled. It exists so `bookstore-api` is a real audience value.

**`bookstore-dev-cli`** (dev only): public client with the password grant on, plus the same audience mapper. Used by `requests.http` and curl to get a token without a browser.

**`other-app`** (dev only): public client with the password grant on and **no** audience mapper. Its tokens are valid Keycloak tokens for the same users, and the API must reject them.

### Demo users

| Username | Password | Realm roles |
|---|---|---|
| `admin` | `admin123` | ADMIN, USER |
| `user` | `user123` | USER |

Same credentials as the first example. These are **Keycloak realm users**, separate from the Keycloak admin console login (`admin` / `admin` in the `master` realm). The README must point this out because it's an easy mix-up.

### Example access token (trimmed)

```json
{
  "iss": "http://localhost:8180/realms/bookstore",
  "aud": ["bookstore-api", "account"],
  "azp": "bookstore-spa",
  "sub": "5c1f…-uuid",
  "preferred_username": "user",
  "realm_access": { "roles": ["USER", "default-roles-bookstore", "offline_access", "uma_authorization"] },
  "scope": "openid profile email",
  "exp": 1764590000
}
```

Note that roles are nested under `realm_access.roles` and that Keycloak adds its own built-in roles. The backend must only turn `USER` and `ADMIN` into authorities.

## 6. Backend (Spring Boot resource server)

### Dependencies

`spring-boot-starter-webmvc`, `spring-boot-starter-security`, `spring-boot-starter-security-oauth2-resource-server`, `spring-boot-starter-data-jpa`, `spring-boot-starter-validation`, `h2`, plus the matching test starters. Same as the first example.

### Configuration

```yaml
server:
  port: 8081

spring:
  security:
    oauth2:
      resourceserver:
        jwt:
          issuer-uri: http://localhost:8180/realms/bookstore
          audiences: bookstore-api
```

With `issuer-uri`, Spring finds the JWKS URL through OIDC discovery and checks `iss`, `exp`, `nbf` and the signature. `audiences` adds the `aud` check. The discovery call happens on the **first request**, not at startup, so the backend can start before Keycloak is up. The README should mention this.

### What gets deleted compared to the first example

| First example | Keycloak example |
|---|---|
| `AuthController`, `AuthService`, `AuthDtos` | gone: Keycloak does login, refresh and logout |
| `RefreshToken`, `RefreshTokenRepository` | gone: Keycloak issues and rotates refresh tokens |
| `JwtService`, `JwtKeyConfig` (HS256 secret) | gone: Keycloak signs with RS256, Spring fetches the public keys |
| `User`, `UserRepository`, `DbUserDetailsService`, `Role` | gone: Keycloak owns users |
| `PasswordEncoder`, `AuthenticationManager` beans | gone: the backend never sees a password |
| `DataSeeder` | kept, but seeds books only (and maybe one order per demo user, see open question 3) |

### What gets added

`KeycloakRealmRoleConverter` (`Converter<Jwt, Collection<GrantedAuthority>>`):

- reads `realm_access.roles`,
- keeps only `USER` and `ADMIN` (an allow-list, so Keycloak's built-in roles never become authorities),
- prefixes them with `ROLE_`,
- the principal name stays Spring's default, `sub`, so `authentication.name` in `@PostAuthorize` is the stable user id. (The first draft used `preferred_username` here. That would make `authentication.name` look like the right thing to compare against an owner, which is exactly the mistake this example warns about.)

### Endpoints and rules

| Endpoint | Access |
|---|---|
| `GET /api/books`, `GET /api/books/{id}` | Public |
| `POST/PUT/DELETE /api/books/**` | ADMIN |
| `POST /api/orders`, `GET /api/orders/me` | USER |
| `GET /api/orders/{id}` | Owner of the order (`order.ownerSub == jwt.sub`), or ADMIN |
| `GET /api/orders` | ADMIN |
| `GET /api/me` | Any valid token. Returns `sub`, `preferred_username`, `email`, `azp`, `aud`, the raw Keycloak roles and the mapped authorities, read from the token |

### Data model change

`BookOrder` stores `ownerSub` (Keycloak user id, a UUID string) and `ownerUsername` (copied from `preferred_username` at order time, for display only). Authorization checks always use `ownerSub`. Usernames can change in Keycloak; `sub` can't.

### Kept as-is

Stateless sessions, CSRF off (bearer tokens only), JSON 401/403 handlers, `@EnableMethodSecurity`, `GlobalExceptionHandler`, CORS for `http://localhost:5174`.

## 7. Frontend (React SPA)

### Library

**`oidc-client-ts`** with **`react-oidc-context`**. They implement standard OpenID Connect, so the code would work against any OIDC provider, not just Keycloak. (`keycloak-js` is the alternative; see open question 2.)

Settings:

```ts
{
  authority: "http://localhost:8180/realms/bookstore",
  client_id: "bookstore-spa",
  redirect_uri: "http://localhost:5174/callback",
  post_logout_redirect_uri: "http://localhost:5174/",
  response_type: "code",            // Authorization Code + PKCE (S256), done by the library
  scope: "openid profile email",
  automaticSilentRenew: true,       // uses the refresh token before the access token expires
  userStore: new WebStorageStateStore({ store: window.sessionStorage }),
}
```

Token storage: `sessionStorage`, so a page reload keeps the user logged in without a round trip. The README should explain the trade-off against the first example, where the access token was kept only in JS memory and the refresh token in an HttpOnly cookie: any XSS can read `sessionStorage`. This is the main argument for the BFF pattern (exercise 6).

### Pages

| Page | Change from the first example |
|---|---|
| Books, My Orders, Admin Books, Admin Orders, Forbidden | same, minus anything that called `/api/auth/*` |
| Login | removed: the Login button calls `signinRedirect()` and the user sees Keycloak's login page |
| Register | removed: link to Keycloak's registration page instead |
| `/callback` | new: finishes the code exchange, then goes back to the page the user came from |
| Logout | calls `signoutRedirect()` → Keycloak ends the SSO session → back to `/` |
| Security Lab (`/lab`) | shows the decoded token with the Keycloak-specific claims highlighted (`iss`, `aud`, `azp`, `realm_access`, `sid`, `scope`) and probes each endpoint |

`api/client.ts`: an Axios request interceptor adds `Authorization: Bearer <access_token>` from the OIDC user. On a 401 it tries `signinSilent()` once, then falls back to `signinRedirect()`.

Vite dev server on port 5174, proxying `/api` to `http://localhost:8081`. Keycloak is called directly from the browser (not proxied), because the redirect flow has to happen on Keycloak's own origin.

## 8. Tests

Backend tests must **not** need a running Keycloak:

- `FakeKeycloak`: a JDK `HttpServer` inside the test JVM that serves the discovery document and JWKS, and signs RS256 tokens shaped like Keycloak's. Tests point `issuer-uri` at it, so the real production config (discovery, signature, `iss`, `aud`, role converter) is exercised. The first draft used `jwt()` from `spring-security-test`, but that skips both the decoder and our converter.
- `SecurityRulesTest`: the rule matrix (anonymous, USER, ADMIN, owner vs non-owner), plus wrong audience, wrong issuer, unknown signing key, expired token, a token with no app roles, and ownership by `sub` when two users share a username.
- A unit test for `KeycloakRealmRoleConverter`: missing claim, empty or malformed roles, Keycloak built-in roles are ignored, lower-case `user` is not accepted, the first example's flat `roles` claim is ignored.

Stretch (not done): one end-to-end test with Testcontainers' Keycloak module that imports the same realm file and gets a real token.

## 9. Acceptance criteria

1. `docker compose up -d` in `keycloak-example/` starts Keycloak on http://localhost:8180, and the `bookstore` realm with both demo users is already there.
2. The first bookstore example (8080/5173) and this one (8081/5174/8180) can all run at the same time with no port conflicts.
3. Clicking Login on http://localhost:5174 shows Keycloak's login page. After logging in as `user`, the app shows the username and a `USER` badge.
4. `user` can order a book and see it in My Orders. `user` gets 403 on every ADMIN endpoint and on another user's order.
5. `admin` can manage books and see all orders.
6. A newly registered user (through Keycloak's registration page) gets `USER` automatically and can order.
7. A page reload keeps the user logged in. With the access token lifespan set to 1 minute, the Network tab shows silent renewal and no logout.
8. Logout ends the Keycloak session: clicking Login again asks for the password.
9. A token issued for a different client (no `bookstore-api` in `aud`) is rejected with 401. This can be shown in the Lab or with `requests.http`.
10. `./mvnw test` passes with Keycloak not running.
11. `keycloak-example/README.md` covers how to run it, the two kinds of "admin" login, how to reset, and a "where to look" table like the first example.

## 10. Build order

1. `docker-compose.yml` + `realm-bookstore.json`. Check: get a token by hand from the token endpoint and paste it into jwt.io.
2. Backend: copy books/orders, delete the auth code, add `issuer-uri`, the role converter and `/api/me`. Check with `requests.http`, using a token from step 1.
3. Backend tests.
4. Frontend: OIDC provider, callback route, Axios interceptor, then the pages.
5. Security Lab page.
6. README, walkthrough screenshots, exercises.

Note for step 1: the SPA client has direct access grants turned off, so by-hand tokens come from the dev-only `bookstore-dev-cli` client.

## 11. Practice exercises (for the README)

1. Move roles from realm roles to **client roles** (`resource_access.bookstore-api.roles`) and update the converter. When would you pick one over the other?
2. Stop Keycloak while the backend runs. Which requests still work, and for how long? (Hint: Spring caches the JWKS.)
3. Rotate the realm's signing key in the admin console. Watch Spring pick up the new key without a restart.
4. Add a `MODERATOR` role in Keycloak that can edit but not delete books. Notice that no backend user code changes.
5. Add a confidential client `inventory-service` that uses the **client credentials** flow to call a new `POST /api/books/restock` endpoint. How do you tell a machine caller from a human one in the token?
6. Rebuild the frontend login as a **BFF**: Spring Boot becomes an OAuth2 *client* (`spring-boot-starter-oauth2-client`), keeps tokens on the server, and gives the browser only a session cookie. Compare the XSS exposure with `sessionStorage`.
7. Turn on OTP (two-factor) for the `admin` user in Keycloak. No code changes.
8. Set `access token lifespan` to 30 seconds and revoke a user's session in the admin console. How long can they still call the API? Why?

## 12. Decisions

1. **Domain:** reuse books and orders, so the two examples compare directly.
2. **Frontend library:** `oidc-client-ts` + `react-oidc-context`.
3. **Seed orders:** the realm JSON fixes the demo users' ids, so the backend seeds order #1 (admin's) and order #2 (user's).
4. **Ports:** Keycloak 8180, API 8081, UI 5174.

## 13. Changes made during implementation

- **Principal name stays `sub`** (section 6) instead of `preferred_username`.
- **Tests use a fake Keycloak**, not `jwt()` (section 8).
- **Two dev-only clients**, `bookstore-dev-cli` and `other-app` (section 5), for `requests.http` and the wrong-audience demo.
- **The Security Lab can send the ID token to the API.** It's signed by the same Keycloak, but its `aud` is `bookstore-spa`, so every call gets 401. This shows acceptance criterion 9 in the UI.
- **Keycloak's built-in roles had to be declared** in the realm JSON (`offline_access`, `uma_authorization`). When a realm file lists its own roles, Keycloak doesn't create those, and the import fails because `default-roles-bookstore` refers to them.
- **Spring Security 7 adds a `FACTOR_BEARER` authority** to every bearer-token login, next to our `ROLE_*` ones. `/api/me` shows it.
- **Without Keycloak, token requests get 500**, not 401. Discovery happens on the first request; if Keycloak is unreachable, that request fails with a server error. It still fails closed.
- **The example token in section 5:** `aud` contains `account` because the default client scopes add it.
