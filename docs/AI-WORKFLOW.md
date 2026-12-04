# AI-assisted development workflow (IBM Bob)

This document records how the Bookworm backend was designed and built with an agentic IDE (IBM Bob),
following the capstone workflow: wireframes -> data model -> OpenAPI spec -> Spring Boot code -> run -> test -> git.

## 1. Analyse the brief and wireframes
- Bob read the capstone deck (`.pptx`) and the seven wireframe images (architecture, catalogue,
  product page, cart/checkout, payment, confirmation).
- From the architecture slide it identified six domains: **Member, Store, Catalog, Order, Payment, Shipping**.
- Entities derived: User, Address, Category, Publisher, Author, Book, Review, Wishlist, Cart, Order,
  OrderItem, Payment, Shipment, Coupon, GiftPointsLedger.
- Features derived: login/guest browse, category/brand/language/format/price filters and sort,
  recommendations from order history, related reads, tentative delivery date, cart, address, coupon,
  gift points, card/debit/UPI/wallet payment, confirmation, order history with "buy again",
  cancel within 48 hours.

## 2. Environment setup (done through Bob's terminal)
- Checked what was installed (nothing), then installed JDK 21 (Temurin) and Git with `winget`.
- Maven is not in winget, so the project uses the Maven Wrapper (`mvnw`).
- PostgreSQL 18 was installed by the user; Bob helped recover a lost `postgres` password
  (temporary `trust` in `pg_hba.conf`, reset, then restored `scram-sha-256`) and created a limited
  `bookworm_app` role. Passwords were generated randomly and stored outside the repo.

## 3. Spec first: OpenAPI
- `docs/openapi.yaml` was written **before** any controller, covering auth, catalogue, reviews, wishlist,
  cart, addresses, orders (quote, checkout, cancel, buy-again), payments, shipments, gift points, admin.
- Controllers and DTOs were then implemented to match it (paths, status codes, validation limits).

## 4. Data model and code generation
- Schema is versioned with Flyway: `V1__init_schema.sql` (17 tables with constraints and indexes) and
  `V2__seed_catalogue.sql` (the books, categories and coupons shown in the wireframes).
- Hibernate runs with `ddl-auto=validate`, so the migrations are the single source of truth.
- Layers: `domain` (JPA entities), `repository` (Spring Data + a `Specification` for book search),
  `service` (business rules), `controller`, `dto`, `config`, `exception`.

## 5. Decisions Bob made and why
| Topic | Decision |
|---|---|
| Auth | Stateless JWT (HS256, 60 min), BCrypt cost 12, constant-time-ish login for unknown emails |
| Secrets | `DB_PASSWORD` and `JWT_SECRET` only from environment variables; app fails to start without them |
| Network | Server bound to `127.0.0.1` |
| Errors | RFC 9457 problem responses, generic text for clients, details logged server-side |
| Payments | Simulated gateway: Luhn + expiry validation, only the masked instrument is stored |
| Stock | Atomic `UPDATE ... WHERE stock >= qty` at payment time, so two buyers cannot oversell |
| Orders | Row lock (`PESSIMISTIC_WRITE`) when paying or cancelling to avoid double-pay or double-cancel |
| Cancellation | Allowed for confirmed orders within 48 h of confirmation; restores stock, refunds redeemed points, reverses earned points, marks payment `REFUNDED` and shipment `CANCELLED` |

## 6. Verification
- The app was started against PostgreSQL: Flyway applied both migrations and Hibernate validated the schema.
- The full journey was exercised through the real HTTP API: register, login, search/filter,
  book detail and related reads, cart, address, coupon quote, checkout, card payment, shipment,
  gift points, recommendations from history, buy-again, cancel.
- Negative cases checked: wrong password (401), duplicate email (409), invalid and expired card (400),
  paying twice (409), cancelling twice (409), another user's order (404), customer on admin route (403),
  validation errors (400), cancel after 48 h (409 `CANCEL_WINDOW_EXPIRED`, tested by backdating `confirmed_at`).
- Rows were then inspected directly in PostgreSQL (orders, payments, stock, shipments, hashed passwords).
- **22 unit tests** (`OrderServiceTest`, `PaymentServiceTest`) cover pricing, coupons, gift points,
  the 48-hour rule and payment validation. Run with `.\mvnw.cmd test`.

## 7. Issues found and fixed along the way
- Login timing for unknown emails: replaced a hard-coded dummy hash with one generated at start-up.
- Recommendation query returned unordered rows: added `ORDER BY unitsSold DESC, id` for stable results.
- Removed an unused helper and a redundant `@Validated` flagged during compile/review.
- Schema/entity alignment: changed `rating` to `INTEGER` and gave `wishlist_items` a surrogate key
  so Hibernate validation passes.
- My own API test script initially sent a null address id; the API correctly returned `400 VALIDATION_FAILED`.
- The default `contextLoads` test was removed because it needs a live database; replaced with focused unit tests.

## 8. Limitations / next steps
- Payment gateway is simulated; wallet has no balance logic.
- Logout is client-side (stateless tokens); the JWT secret changes per run if generated per session.
- Added: `ShoppingJourneyIntegrationTest` (Testcontainers + real PostgreSQL, full register-to-cancel journey),
  a GitHub Actions workflow (`.github/workflows/ci.yml`: `mvnw verify` plus dependency review) and
  `docs/TEST-CASES.md` (37 scenarios mapped to automated or manual coverage).
  The integration test could not run on this machine (no container engine), so it is compiled but skipped here;
  CI is where it is expected to run, which needs `RH_REGISTRY_USER` / `RH_REGISTRY_TOKEN` repository secrets.
- Not done: test cases generated with the ICA agent itself (the ICA tool is not available in this environment).
  `docs/TEST-CASES.md` was written by Bob and should be replaced or compared with ICA output.
- Containerised: multi-stage `Dockerfile` on Red Hat OpenJDK 21 images, non-root UID 185, no baked-in secrets;
  run with `--read-only --cap-drop=ALL`. The image build itself has not been executed here (needs `registry.redhat.io` login and a container engine).

## 9. Git workflow
- Branch `feature/api-implementation`, commit "Implement Spring Boot API for e-commerce", pull request to `main`.
