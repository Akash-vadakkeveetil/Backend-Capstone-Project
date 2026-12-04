# Test cases

API test scenarios for the Bookworm backend, grouped by the customer journey in the capstone brief.
"Automated" means covered by a test in `src/test/java`; "Manual" means exercised by hand against the running API
(see `docs/AI-WORKFLOW.md`, section 6).

Automated suites:
- `OrderServiceTest` (14) and `PaymentServiceTest` (8): unit tests, run with `.\mvnw.cmd test`.
- `ShoppingJourneyIntegrationTest` (3): full HTTP journey against PostgreSQL started by Testcontainers.
  It needs a container engine and a login to `registry.redhat.io`; without one it is skipped.

| ID | Area | Scenario | Expected result | Coverage |
|---|---|---|---|---|
| TC-01 | Auth | Register with valid details | 201, profile returned, no password in response | Integration |
| TC-02 | Auth | Register with an existing email | 409 | Manual |
| TC-03 | Auth | Login with valid credentials | 200, bearer token | Integration |
| TC-04 | Auth | Login with a wrong password | 401, generic message | Manual |
| TC-05 | Auth | Call a protected endpoint without a token | 401 | Integration |
| TC-06 | Auth | Customer calls an admin endpoint | 403 | Integration |
| TC-07 | Catalogue | List books without logging in | 200, paged content | Integration |
| TC-08 | Catalogue | Filter by category, publisher, language, format, price; sort | Only matching books, correct order | Manual |
| TC-09 | Catalogue | Open a book and its related reads | 200, tentative delivery date present | Integration |
| TC-10 | Cart | Add a book, change quantity, remove, clear | Totals and item count update | Integration (add) / Manual |
| TC-11 | Cart | Quantity of 0 or above 10 | 400 `VALIDATION_FAILED` | Manual |
| TC-12 | Address | Create, update, delete an address; bad PIN or phone | 201/200/204; 400 for bad input | Integration (create) / Manual |
| TC-13 | Pricing | Subtotal below the free-delivery threshold | Delivery charge added | Unit |
| TC-14 | Pricing | Subtotal at or above the threshold | Delivery free | Unit |
| TC-15 | Pricing | Tax applied at the configured rate | Tax = subtotal x rate | Unit |
| TC-16 | Coupon | `SAVE100` (flat) and `WELCOME10` (percent) | Discount applied; never below zero | Unit |
| TC-17 | Coupon | Unknown coupon | 400 | Unit |
| TC-18 | Gift points | Redeem more than the balance | 400 | Unit |
| TC-19 | Gift points | Redeem within balance | Discount equals points x value | Unit |
| TC-20 | Order | Quote with an empty cart | 400 | Unit |
| TC-21 | Order | Create an order from the cart | 201, status `PENDING_PAYMENT` | Integration |
| TC-22 | Payment | Valid credit card | `SUCCESS`, order `CONFIRMED`, shipment created | Integration |
| TC-23 | Payment | Card fails the Luhn check | 400 | Integration / Unit |
| TC-24 | Payment | Expired card | 400 | Unit |
| TC-25 | Payment | Invalid UPI id (unit); valid UPI id and wallet | 400; success; success | Unit (invalid UPI) / Manual |
| TC-26 | Payment | Pay for an order twice | 409 | Integration / Unit |
| TC-27 | Payment | Card number and CVV are not stored | Only a masked reference is persisted | Unit / Manual (DB check) |
| TC-28 | Stock | Stock runs out before payment | Payment rejected, nothing changed | Unit |
| TC-28b | Stock | Last copy bought by two users at once | One succeeds, the other gets a stock conflict | Manual |
| TC-29 | Gift points | Points earned on a paid order | 1% of the paid total credited | Integration / Unit |
| TC-30 | Cancel | Cancel inside 48 hours | `CANCELLED`; stock restored; points reversed; payment `REFUNDED` | Integration / Unit |
| TC-31 | Cancel | Cancel after 48 hours | 409 `CANCEL_WINDOW_EXPIRED` | Unit |
| TC-32 | Cancel | Cancel an order twice | 409 | Integration |
| TC-33 | Orders | Read another user's order | 404 | Integration |
| TC-34 | Orders | Order history and "buy again" | History paged; items copied back to the cart | Integration (history) / Manual |
| TC-35 | Recommendations | Recommended books follow order history | Books related to past purchases | Manual |
| TC-36 | Security | Error responses | Generic text, no stack trace or SQL | Manual |
| TC-37 | Security | Response headers on the UI | CSP, no-referrer, frame-ancestors none | Manual |
