# App walkthrough

This walkthrough shows the running app as an anonymous visitor, as a `USER` and as an `ADMIN`. Each step names the security rule it demonstrates and where that rule lives in the code.

All screenshots come from a real run against the local backend (`./mvnw spring-boot:run`) and frontend (`npm run dev`). Demo accounts: `admin / admin123` (ADMIN, USER) and `user / user123` (USER).

## 1. Anonymous visitor

### Public book catalog

`GET /api/books` is public, so anyone can browse. The navbar shows only public links, and each book says **Login to order** instead of offering an Order button.

![Books page, logged out](screenshots/01-books-anonymous.png)

Rule: `.requestMatchers(HttpMethod.GET, "/api/books", "/api/books/*").permitAll()` in [SecurityConfig.java](../backend/src/main/java/com/example/bookstore/security/SecurityConfig.java).

### Protected page redirects to login

Opening `/orders` without a session sends you to the login page. The app remembers where you were going and returns you there after login.

![Redirect to login](screenshots/02-login-redirect.png)

This happens in [ProtectedRoute.tsx](../frontend/src/auth/ProtectedRoute.tsx). It is **UX only**: the backend would reject the API call anyway.

### Wrong password returns 401

The backend sends the same generic message whether the username or the password was wrong. That way an attacker can't use the login form to find out which usernames exist.

![Bad credentials](screenshots/03-login-bad-credentials.png)

The message is set in [GlobalExceptionHandler.java](../backend/src/main/java/com/example/bookstore/config/GlobalExceptionHandler.java).

### Registration

New accounts always get the `USER` role, and the request has no field for choosing a role. Taking an existing username returns `409 Conflict`.

![Register duplicate username](screenshots/04-register-duplicate.png)

## 2. Logged in as `user` (USER role)

### Ordering a book

After login, the navbar shows the username, a `USER` badge and **My Orders**, and each book gets an Order button. The order's owner is taken from the JWT's `sub` claim, never from the request body, so a user can't place an order as someone else.

![Books as user, after ordering](screenshots/05-books-as-user-ordered.png)

### My Orders

`GET /api/orders/me` returns only the caller's own orders. The admin's order #1 isn't listed.

![My orders](screenshots/06-my-orders.png)

### Session survives a page reload

The access token is kept only in JavaScript memory, so a reload deletes it. On startup the app calls `POST /api/auth/refresh`. The browser sends the HttpOnly `refresh_token` cookie with that call, gets a new access token back, and the user stays logged in.

![After reload, still logged in](screenshots/07-my-orders-after-reload.png)

See `refreshSession()` in [client.ts](../frontend/src/api/client.ts) and `refresh()` in [AuthService.java](../backend/src/main/java/com/example/bookstore/auth/AuthService.java).

### Admin page → 403 Forbidden

When a `USER` opens `/admin/books` directly, the route guard sends them to a 403 page. The admin links are hidden from the navbar too.

![Forbidden page](screenshots/08-forbidden-admin-page.png)

### Security Lab: the backend enforces the same rules

The Lab at `/lab` decodes the JWT so you can see its claims (`iss`, `sub`, `exp`, `iat`, `roles`). It also calls each endpoint with no UI checks in between:

| Endpoint | Rule | Result as `user` |
|---|---|---|
| `GET /api/books` | public | 200 |
| `GET /api/users/me` | authenticated | 200 |
| `GET /api/orders/me` | USER | 200 |
| `GET /api/orders` | ADMIN | **403** |
| `GET /api/orders/1` | owner or ADMIN | **403**: order #1 belongs to `admin` |
| `POST /api/books` | ADMIN | **403** |

![Security Lab as user](screenshots/09-lab-as-user.png)

The `GET /api/orders/1` row shows an **ownership check**, which prevents IDOR (insecure direct object reference). Having the USER role is not enough; you must also own the order. This uses `@PostAuthorize("returnObject.username() == authentication.name or hasRole('ADMIN')")` in [OrderController.java](../backend/src/main/java/com/example/bookstore/order/OrderController.java).

### Tampered token → 401 everywhere

Changing one character of the signature makes every call fail with **401**, even the public `GET /api/books`.

![Tampered token](screenshots/10-lab-tampered-token.png)

> **Why does a public endpoint return 401 here?** `BearerTokenAuthenticationFilter` validates any `Authorization: Bearer ...` header *before* authorization rules like `permitAll()` are checked. A request with **no** token can read public endpoints. A request with an **invalid** token is rejected outright, because it is either an attack or a bug.

## 3. Logged in as `admin` (ADMIN + USER roles)

### Manage Books

The admin sees **Manage Books** and **All Orders** in the navbar, plus both role badges. Here a new book ("Spring in Action") has just been added.

![Admin manage books](screenshots/11-admin-manage-books.png)

These endpoints are protected twice: by the URL rule `.requestMatchers("/api/books/**").hasRole("ADMIN")` and by `@PreAuthorize("hasRole('ADMIN')")` on each method in [BookController.java](../backend/src/main/java/com/example/bookstore/book/BookController.java). If one rule is edited by mistake, the other still applies.

### All Orders

`GET /api/orders` returns every user's orders and is allowed only for `ADMIN`.

![Admin all orders](screenshots/12-admin-all-orders.png)

### Security Lab as admin

The admin token's `roles` claim is `["ADMIN", "USER"]`, so every call succeeds, including reading order #1 and creating a book (201).

![Security Lab as admin](screenshots/13-lab-as-admin.png)

## 4. Logout

Logout revokes the refresh token in the database and clears the cookie. Any later `POST /api/auth/refresh` returns 401, and the UI goes back to anonymous mode.

![After logout](screenshots/14-after-logout.png)

## Regenerating these screenshots

The screenshots were taken with Playwright driving a headless Chrome. To retake them:

1. Restart the backend so the data is fresh.
2. Repeat the same flow: as anonymous, as `user`, then as `admin`.
3. Save the images over the files in `docs/screenshots/`, keeping the same names.

Order IDs depend on the order of actions. The admin must place an order **before** the user does, so that order #1 belongs to the admin.
