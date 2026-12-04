# Backend-Capstone-Project

Backend for the **Bookworm** e-bookstore (browse, cart, checkout, payment, order history, cancel within 48 hours, gift points), built with IBM Bob.

- Java 21, Spring Boot 4.2, Spring Data JPA, Spring Security (stateless JWT)
- PostgreSQL 18, schema managed by Flyway (`src/main/resources/db/migration`)
- API contract: [`docs/openapi.yaml`](docs/openapi.yaml)

## Run locally

1. Create the database and a limited role (once):
   ```sql
   CREATE ROLE bookworm_app LOGIN PASSWORD '<choose-a-password>';
   CREATE DATABASE bookworm OWNER bookworm_app;
   ```
2. Set secrets as environment variables (never commit them):
   ```powershell
   $env:DB_PASSWORD = "<the password above>"
   $env:JWT_SECRET  = [Convert]::ToBase64String((1..48 | ForEach-Object { Get-Random -Maximum 256 }))
   ```
3. Build, test and start:
   ```powershell
   .\mvnw.cmd clean install
   .\mvnw.cmd spring-boot:run
   ```
   The API listens on `http://127.0.0.1:8080`. Flyway creates the schema and seeds the catalogue on first start.

Optional overrides: `DB_URL` (default `jdbc:postgresql://127.0.0.1:5432/bookworm`), `DB_USERNAME` (default `bookworm_app`).

## Container

The [`Dockerfile`](Dockerfile) builds on Red Hat OpenJDK 21 images (`registry.redhat.io`, log in first) and runs as non-root UID 185. No secrets are baked in:

```powershell
podman build -t bookworm-backend .
podman run --rm --read-only --cap-drop=ALL -p 127.0.0.1:8080:8080 `
  -e DB_URL=jdbc:postgresql://<db-host>:5432/bookworm -e DB_PASSWORD -e JWT_SECRET `
  -e SERVER_ADDRESS=<container-internal-ip> bookworm-backend
```
`SERVER_ADDRESS` defaults to `127.0.0.1`; set it to the container's specific internal IP, never `0.0.0.0`.

## Web UI

A dependency-free single-page frontend (`src/main/resources/static`: `index.html`, `css/app.css`, `js/app.js`) is served by the same app. After starting the backend, open `http://127.0.0.1:8080/`. It talks to the REST API above and runs under a strict Content-Security-Policy (`script-src 'self'`, no inline scripts or styles).

## Main endpoints

| Area | Endpoints |
|---|---|
| Auth | `POST /api/v1/auth/register`, `POST /api/v1/auth/login`, `GET /api/v1/users/me` |
| Catalogue | `GET /api/v1/categories`, `/publishers`, `/books` (search, filter, sort, paging), `/books/{id}`, `/books/{id}/related`, `/books/recommended`, `/books/bestsellers`, `/books/new-launches` |
| Reviews / wishlist | `GET/POST /api/v1/books/{id}/reviews`, `GET /api/v1/wishlist`, `PUT/DELETE /api/v1/wishlist/{bookId}` |
| Cart | `GET/DELETE /api/v1/cart`, `POST /cart/items`, `PUT/DELETE /cart/items/{bookId}` |
| Addresses | `GET/POST /api/v1/addresses`, `PUT/DELETE /addresses/{id}` |
| Orders | `POST /orders/quote`, `POST /orders`, `GET /orders`, `GET /orders/{id}`, `POST /orders/{id}/cancel`, `POST /orders/{id}/buy-again` |
| Payment / shipping | `POST /orders/{id}/payments`, `GET /orders/{id}/shipment`, `GET /gift-points` |
| Admin | `POST /api/v1/admin/books` (ADMIN role) |

## Business rules

- Tax and delivery charge are configurable; delivery is free from a subtotal threshold.
- Coupons (`SAVE100` flat, `WELCOME10` percent) and gift points reduce the payable amount.
- Payment is a **simulated gateway** (credit/debit card with Luhn and expiry checks, UPI, wallet). Card numbers and CVV are validated and discarded; only a masked reference is stored.
- A confirmed order can be cancelled within 48 hours of confirmation; stock, gift points and payment are reversed.
- Gift points: 1% of the paid total is earned on purchase and reversed on cancellation.

## Tests

```powershell
.\mvnw.cmd test
```
Unit tests cover pricing, coupons, gift points, the 48-hour cancellation rule and payment validation.

`ShoppingJourneyIntegrationTest` runs the full purchase-and-cancel journey over HTTP against PostgreSQL via Testcontainers. It is skipped when no container engine is available (set `TEST_POSTGRES_IMAGE` to use another image). Scenarios are listed in [`docs/TEST-CASES.md`](docs/TEST-CASES.md). GitHub Actions (`.github/workflows/ci.yml`) runs `mvnw verify` on every push and pull request.


## Security notes

- Secrets only via environment variables; the server binds to `127.0.0.1`.
- Passwords are stored as BCrypt hashes; JWTs are signed with HS256 and expire after 60 minutes.
- Errors returned to clients are generic; details are logged server-side only.