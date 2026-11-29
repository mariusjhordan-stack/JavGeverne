# Architecture

## Services

| Service | Port | Database | Responsibility |
|---|---|---|---|
| api-gateway | 8080 | none | Verifies the JWT, injects identity, routes `/api/**`, rate limits credential endpoints, CORS, security headers |
| auth-service | 8081 | auth_db | Users, BCrypt, JWT issue, single-use refresh tokens, profile, addresses, admin user listing |
| catalog-service | 8082 | catalog_db | Products, brands, categories, favourites, inventory and atomic per-order stock reservations |
| order-service | 8083 | order_db | Orders priced from the catalogue, state machine and history, expiry of unpaid orders, fulfilment |
| payment-service | 8084 | payment_db | Stripe Checkout, signed webhook, verification, idempotent payment events, reconciliation |
| notification-service | 8085 | notification_db | Records and e-mails order and payment notifications |
| tryon-service | 8086 | tryon_db | 3D design (traits) of each watch for the virtual try-on; owner-only try-on photos composed in the browser |

One PostgreSQL instance, one database per service, no cross-database foreign keys. Services talk to each other over HTTP on the private network.

## Inside a service: hexagonal architecture (ports and adapters)

`catalog-service` is the reference: the other services are being moved to the same layout, one at a time.
`tryon-service` was built this way from the start: the domain validates design traits and photo rules, and the database,
the catalogue lookup and the image codec (ImageIO) each sit behind a `port/out` interface.

```
com.cronos.catalog
├── domain                      plain Java: models and business errors, no Spring, JPA or Jackson
│   ├── model                   Product, Brand, Category, StockReservation, StockMovement, MovementType
│   └── exception               CatalogException (kind + stable code; no HTTP status)
├── application                 use cases; talks to the outside only through ports
│   ├── port/in                 what the service offers: BrowseCatalog, ManageProducts, ManageStock, InventoryReport, Favorites, AdviseCustomer
│   ├── port/out                what it needs: product/brand/category/stock/favourite repositories, LanguageModelPort
│   ├── dto                     commands (NewProduct, ProductChanges) and read models (ProductView, Reservation...)
│   └── service                 implementations of the port/in interfaces
└── infrastructure              adapters: the only code that knows about HTTP, JPA or Gemini
    ├── adapter/in/web          REST controllers, request validation, error → HTTP mapping
    ├── adapter/out/persistence JPA entities, Spring Data repositories, mapper, one adapter per port
    ├── adapter/out/gemini      Gemini implementation of LanguageModelPort
    └── security                internal token filter and access rules
```

Rules (checked by `HexagonalArchitectureTest`):

- Dependencies point inwards only: infrastructure → application → domain.
- The domain imports nothing from Spring, Jakarta or Jackson.
- The application never imports infrastructure, JPA, Spring Data, Spring Web or HTTP classes. Spring appears there only as
  `@Service`, `@Transactional` and `@Value` — a deliberate, pragmatic exception.
- Controllers depend on `port/in` interfaces, never on service classes. Services depend on `port/out` interfaces, never on
  repositories or HTTP clients.
- The JSON of every endpoint is unchanged: paged answers are converted back to Spring's page format in the web adapter.

To move another service: create the three packages; turn entities into plain domain models plus `*Entity` classes in
persistence; put each external dependency (database, other services, Stripe, SMTP) behind a `port/out` interface with
an adapter; make controllers call `port/in` interfaces; replace `ApiException` in the core with a domain exception mapped
to HTTP in the web adapter; copy `HexagonalArchitectureTest`; run the service's tests before and after.

## Internal calls (all authenticated with `X-Internal-Token`)

| Caller → callee | Endpoint | Purpose |
|---|---|---|
| order → catalog | `POST /internal/stock/reservations` | Reserve stock for an order (all-or-nothing) and receive the official prices |
| order → catalog | `POST /internal/stock/reservations/{orderId}/release` · `/confirm` | Give stock back (cancel, expiry, refund) · mark it sold (paid). Both idempotent |
| order → notification | `POST /internal/notifications` | Order created, payment approved/rejected, cancelled, refunded, fulfilment steps. Best effort: never fails an order |
| payment → order | `GET /internal/orders/{id}` | Amount, currency, items and owner for a checkout |
| payment → order | `POST /internal/orders/{id}/payment-result` | `APPROVED | REJECTED | PENDING | REFUNDED`, applied idempotently |

tryon-service checks that a product exists with the public `GET /api/products/{id}` of catalog-service (no token, so it only
ever sees products on sale; 2 s connect and 3 s read timeouts). It keeps the product's name and brand with each photo. When
the catalogue cannot answer, saving a design or a photo fails with 503 `CATALOG_UNAVAILABLE`; reads never call it.

There is no message broker: HTTP is enough for this scale and keeps failures visible. The trade-off is that a failed
notification is not retried (it is logged and visible in the admin API); a failed payment-result is retried by Stripe and by the reconciliation job.

## Order states

`PENDING → PAYMENT_PENDING → PAID → PROCESSING → SHIPPED → DELIVERED`, with `PAYMENT_FAILED` (retry possible), `CANCELLED` and `REFUNDED`.
Payment states are set only by payment-service; administrators only move `PAID` orders through fulfilment or cancel. Every change is written to `order_status_history`, which the customer's tracking view reads.

## Stock

Stock is decremented by one conditional `UPDATE … WHERE stock >= :n`, so concurrent orders cannot oversell (tested with parallel requests).
Each reservation is stored per order (`RESERVED → CONFIRMED | RELEASED`) and every change is logged in `stock_movements`.

## Data and migrations

Flyway migrations live in each service (`db/migration`); Hibernate only validates. Tests run on H2 (PostgreSQL mode) with Flyway off; the e2e suite and
local runs use PostgreSQL. Catalogue migration V4/V7 seeds sample watches; remove them before a real launch.

## Frontend

React 19, Vite, Tailwind 4. State: auth (tokens, silent refresh), cart (local), compare (ids only). The browser never sends prices; return pages ask the
server for the verified status. Admin pages call `/api/admin/**` and are authorised again on the server.
