-- Bookworm e-bookstore schema (derived from wireframes + architecture slide)

CREATE TABLE users (
    id            BIGSERIAL PRIMARY KEY,
    email         VARCHAR(255) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    first_name    VARCHAR(100) NOT NULL,
    last_name     VARCHAR(100) NOT NULL,
    phone         VARCHAR(20),
    role          VARCHAR(20)  NOT NULL DEFAULT 'CUSTOMER',
    gift_points   INTEGER      NOT NULL DEFAULT 0 CHECK (gift_points >= 0),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE addresses (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    first_name VARCHAR(100) NOT NULL,
    last_name  VARCHAR(100) NOT NULL,
    email      VARCHAR(255),
    phone      VARCHAR(20)  NOT NULL,
    line1      VARCHAR(255) NOT NULL,
    line2      VARCHAR(255),
    city       VARCHAR(100) NOT NULL,
    state      VARCHAR(100) NOT NULL,
    pin        VARCHAR(10)  NOT NULL,
    country    VARCHAR(100) NOT NULL DEFAULT 'India',
    is_default BOOLEAN      NOT NULL DEFAULT FALSE
);
CREATE INDEX idx_addresses_user ON addresses (user_id);

CREATE TABLE categories (
    id   BIGSERIAL PRIMARY KEY,
    name VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE publishers (
    id   BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL UNIQUE
);

CREATE TABLE authors (
    id   BIGSERIAL PRIMARY KEY,
    name VARCHAR(150) NOT NULL,
    bio  TEXT
);

CREATE TABLE books (
    id             BIGSERIAL PRIMARY KEY,
    title          VARCHAR(255)  NOT NULL,
    description    TEXT,
    isbn           VARCHAR(20),
    author_id      BIGINT        NOT NULL REFERENCES authors (id),
    publisher_id   BIGINT        NOT NULL REFERENCES publishers (id),
    language       VARCHAR(50)   NOT NULL DEFAULT 'English',
    format         VARCHAR(20)   NOT NULL CHECK (format IN ('PAPERBACK', 'HARDCOVER', 'EBOOK')),
    price          NUMERIC(10,2) NOT NULL CHECK (price >= 0),
    stock          INTEGER       NOT NULL DEFAULT 0 CHECK (stock >= 0),
    cover_image_url VARCHAR(500),
    units_sold     INTEGER       NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_books_author ON books (author_id);
CREATE INDEX idx_books_publisher ON books (publisher_id);
CREATE INDEX idx_books_price ON books (price);

CREATE TABLE book_categories (
    book_id     BIGINT NOT NULL REFERENCES books (id) ON DELETE CASCADE,
    category_id BIGINT NOT NULL REFERENCES categories (id),
    PRIMARY KEY (book_id, category_id)
);

CREATE TABLE reviews (
    id         BIGSERIAL PRIMARY KEY,
    book_id    BIGINT      NOT NULL REFERENCES books (id) ON DELETE CASCADE,
    user_id    BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    rating     INTEGER     NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment    VARCHAR(100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (book_id, user_id)
);

CREATE TABLE wishlist_items (
    id       BIGSERIAL PRIMARY KEY,
    user_id  BIGINT NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    book_id  BIGINT NOT NULL REFERENCES books (id) ON DELETE CASCADE,
    UNIQUE (user_id, book_id)
);

CREATE TABLE cart_items (
    id       BIGSERIAL PRIMARY KEY,
    user_id  BIGINT  NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    book_id  BIGINT  NOT NULL REFERENCES books (id) ON DELETE CASCADE,
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    UNIQUE (user_id, book_id)
);

CREATE TABLE coupons (
    code           VARCHAR(40) PRIMARY KEY,
    discount_type  VARCHAR(10)   NOT NULL CHECK (discount_type IN ('FLAT', 'PERCENT')),
    discount_value NUMERIC(10,2) NOT NULL CHECK (discount_value > 0),
    active         BOOLEAN       NOT NULL DEFAULT TRUE,
    expires_at     TIMESTAMPTZ
);

CREATE TABLE orders (
    id                    BIGSERIAL PRIMARY KEY,
    user_id               BIGINT        NOT NULL REFERENCES users (id),
    status                VARCHAR(20)   NOT NULL
        CHECK (status IN ('PENDING_PAYMENT', 'CONFIRMED', 'CANCELLED')),
    subtotal              NUMERIC(10,2) NOT NULL,
    tax                   NUMERIC(10,2) NOT NULL,
    delivery_charge       NUMERIC(10,2) NOT NULL,
    coupon_code           VARCHAR(40),
    coupon_discount       NUMERIC(10,2) NOT NULL DEFAULT 0,
    gift_points_redeemed  INTEGER       NOT NULL DEFAULT 0,
    gift_points_discount  NUMERIC(10,2) NOT NULL DEFAULT 0,
    total                 NUMERIC(10,2) NOT NULL CHECK (total >= 0),
    ship_first_name       VARCHAR(100)  NOT NULL,
    ship_last_name        VARCHAR(100)  NOT NULL,
    ship_phone            VARCHAR(20)   NOT NULL,
    ship_line1            VARCHAR(255)  NOT NULL,
    ship_line2            VARCHAR(255),
    ship_city             VARCHAR(100)  NOT NULL,
    ship_state            VARCHAR(100)  NOT NULL,
    ship_pin              VARCHAR(10)   NOT NULL,
    ship_country          VARCHAR(100)  NOT NULL,
    created_at            TIMESTAMPTZ   NOT NULL DEFAULT now(),
    confirmed_at          TIMESTAMPTZ,
    cancelled_at          TIMESTAMPTZ
);
CREATE INDEX idx_orders_user ON orders (user_id, created_at DESC);

CREATE TABLE order_items (
    id         BIGSERIAL PRIMARY KEY,
    order_id   BIGINT        NOT NULL REFERENCES orders (id) ON DELETE CASCADE,
    book_id    BIGINT        NOT NULL REFERENCES books (id),
    title      VARCHAR(255)  NOT NULL,
    unit_price NUMERIC(10,2) NOT NULL,
    quantity   INTEGER       NOT NULL CHECK (quantity > 0)
);
CREATE INDEX idx_order_items_order ON order_items (order_id);

CREATE TABLE payments (
    id              BIGSERIAL PRIMARY KEY,
    order_id        BIGINT        NOT NULL REFERENCES orders (id),
    method          VARCHAR(20)   NOT NULL CHECK (method IN ('CREDIT_CARD', 'DEBIT_CARD', 'UPI', 'WALLET')),
    status          VARCHAR(20)   NOT NULL CHECK (status IN ('SUCCESS', 'FAILED', 'REFUNDED')),
    amount          NUMERIC(10,2) NOT NULL,
    transaction_ref VARCHAR(64)   NOT NULL,
    masked_instrument VARCHAR(30),
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now()
);
CREATE INDEX idx_payments_order ON payments (order_id);

CREATE TABLE shipments (
    id                      BIGSERIAL PRIMARY KEY,
    order_id                BIGINT      NOT NULL UNIQUE REFERENCES orders (id),
    status                  VARCHAR(20) NOT NULL CHECK (status IN ('PROCESSING', 'SHIPPED', 'DELIVERED', 'CANCELLED')),
    estimated_delivery_date DATE        NOT NULL,
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE gift_points_ledger (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    order_id   BIGINT       REFERENCES orders (id),
    points     INTEGER      NOT NULL,
    reason     VARCHAR(30)  NOT NULL CHECK (reason IN ('EARNED', 'REDEEMED', 'REFUNDED', 'REVERSED')),
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_ledger_user ON gift_points_ledger (user_id);
