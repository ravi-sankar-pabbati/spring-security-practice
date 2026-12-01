# spring-security-practice

A small bookstore app for practicing **Spring Security with JWT** authentication and role-based authorization.

- **backend/**: Spring Boot 4.2 (Spring Security 7) REST API, Java 21, H2 in-memory DB
- **frontend/**: React + TypeScript + Vite
- **[keycloak-example/](keycloak-example/README.md)**: the same bookstore with **Keycloak** as the login provider (Docker Compose, port 8180). Spring Boot only validates Keycloak's tokens. It can run next to this one.

📸 **[App walkthrough with screenshots](docs/WALKTHROUGH.md)**

![Security Lab](docs/screenshots/09-lab-as-user.png)

## Run it

```bash
# Terminal 1: API on http://localhost:8080
cd backend
./mvnw spring-boot:run

# Terminal 2: UI on http://localhost:5173
cd frontend
npm install
npm run dev
```

Open http://localhost:5173 and log in with one of the demo accounts:

| Username | Password | Roles |
|---|---|---|
| `admin` | `admin123` | ADMIN, USER |
| `user` | `user123` | USER |

The data is in-memory and resets on every backend restart. To browse the tables, open the H2 console at http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:bookstore`, user `sa`, empty password).

## Routes

| Endpoint | Access |
|---|---|
| `POST /api/auth/register`, `/login`, `/refresh`, `/logout` | Public |
| `GET /api/books`, `GET /api/books/{id}` | Public |
| `POST/PUT/DELETE /api/books/**` | ADMIN |
| `POST /api/orders`, `GET /api/orders/me` | USER |
| `GET /api/orders/{id}` | Owner of the order, or ADMIN |
| `GET /api/orders` | ADMIN |
| `GET /api/users/me` | Any logged-in user |

To call these by hand, use [requests.http](requests.http).

## How auth works

```
Login ──► POST /api/auth/login {username, password}
          │  AuthenticationManager checks the BCrypt hash in the DB
          ▼
       Response body: { accessToken (JWT, 15 min) }      ← kept in JS memory only
       Set-Cookie:    refresh_token (random, 7 days)      ← HttpOnly, SameSite=Strict, Path=/api/auth

Each API call ──► Authorization: Bearer <JWT>
          │  oauth2ResourceServer validates signature + exp + issuer (no DB lookup)
          │  "roles" claim → ROLE_USER / ROLE_ADMIN
          ▼
       URL rules (SecurityConfig) + @PreAuthorize / @PostAuthorize (controllers)

Access token expires / page reload ──► POST /api/auth/refresh (cookie sent automatically)
          │  old refresh token revoked, new one issued (rotation)
          │  reusing an old one → all of that user's sessions revoked (theft detection)
```

## Where to look

| Concept | File |
|---|---|
| Filter chain, URL rules, stateless sessions, CORS | `backend/.../security/SecurityConfig.java` |
| Signing / verifying keys (HS256) | `backend/.../security/JwtKeyConfig.java` |
| Building the JWT and its claims | `backend/.../security/JwtService.java` |
| Login, refresh rotation, reuse detection | `backend/.../auth/AuthService.java` |
| HttpOnly refresh cookie | `backend/.../auth/AuthController.java` |
| Method security and ownership checks (IDOR) | `backend/.../order/OrderController.java` |
| JSON 401 vs 403 responses | `backend/.../security/JsonSecurityErrorHandlers.java` |
| Security tests | `backend/src/test/.../SecurityRulesTest.java` |
| Axios interceptors, silent refresh | `frontend/src/api/client.ts` |
| Route guards (UX only, not real security) | `frontend/src/auth/ProtectedRoute.tsx` |
| Decode the token and probe endpoints in the browser | `frontend/src/pages/SecurityLabPage.tsx` (`/lab`) |

Run the backend tests with `cd backend && ./mvnw test`.

## Practice exercises

1. Set `access-token-ttl: 30s` in `application.yml` and watch the UI refresh tokens silently (browser DevTools → Network).
2. Set `logging.level.org.springframework.security: DEBUG` and read the filter chain log for one request.
3. Write your own `OncePerRequestFilter` that validates the JWT instead of `oauth2ResourceServer`. Learn the internals, then switch back.
4. Add a `MODERATOR` role that can edit books but not delete them.
5. Add an `ADMIN` endpoint that changes a user's roles. Notice that existing access tokens keep the old roles until they expire. Why?
6. Switch from HS256 to RS256 with a generated key pair, and expose the public key at `/.well-known/jwks.json`.
7. Add login rate limiting (for example, lock the account after 5 failed attempts).
8. Move from H2 to PostgreSQL with Docker Compose.
