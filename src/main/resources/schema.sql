-- Ghasla Go relational schema (H2 and MySQL 8). Fields ending in _enc are AES-256-GCM encrypted.
CREATE TABLE IF NOT EXISTS providers (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    name             VARCHAR(80)   NOT NULL,
    type             VARCHAR(20)   NOT NULL,
    service_name     VARCHAR(80)   NOT NULL,
    description      VARCHAR(500),
    bag_limit        INT           NOT NULL,
    price_per_bag    DECIMAL(8,2)  NOT NULL,
    turnaround_hours INT           NOT NULL,
    location         VARCHAR(120)  NOT NULL,
    latitude         DECIMAL(9,6)  NOT NULL,
    longitude        DECIMAL(9,6)  NOT NULL,
    pickup_hours     VARCHAR(60)   NOT NULL,
    active           BOOLEAN       NOT NULL,
    updated_at       TIMESTAMP(6)  NOT NULL,
    version          BIGINT        NOT NULL,
    CONSTRAINT ck_provider_limit CHECK (bag_limit > 0),
    CONSTRAINT ck_provider_price CHECK (price_per_bag > 0)
);

CREATE TABLE IF NOT EXISTS users (
    id                    BIGINT AUTO_INCREMENT PRIMARY KEY,
    email                 VARCHAR(160) NOT NULL,
    password_hash         VARCHAR(255) NOT NULL,
    full_name             VARCHAR(100) NOT NULL,
    phone_enc             VARCHAR(255),
    role                  VARCHAR(20)  NOT NULL,
    provider_id           BIGINT,
    totp_secret_enc       VARCHAR(255),
    enabled               BOOLEAN      NOT NULL,
    created_at            TIMESTAMP(6) NOT NULL,
    deletion_requested_at TIMESTAMP(6) NULL,
    anonymized            BOOLEAN      NOT NULL,
    CONSTRAINT uk_user_email UNIQUE (email),
    CONSTRAINT fk_user_provider FOREIGN KEY (provider_id) REFERENCES providers (id)
);

CREATE TABLE IF NOT EXISTS pickup_slots (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    provider_id BIGINT       NOT NULL,
    starts_at   TIMESTAMP(6) NOT NULL,
    ends_at     TIMESTAMP(6) NOT NULL,
    capacity    INT          NOT NULL,
    booked      INT          NOT NULL,
    CONSTRAINT uk_slot_provider_start UNIQUE (provider_id, starts_at),
    CONSTRAINT ck_slot_capacity CHECK (booked >= 0 AND booked <= capacity),
    CONSTRAINT fk_slot_provider FOREIGN KEY (provider_id) REFERENCES providers (id)
);

CREATE TABLE IF NOT EXISTS orders (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    reference            VARCHAR(12)   NOT NULL,
    customer_id          BIGINT        NOT NULL,
    provider_id          BIGINT        NOT NULL,
    slot_id              BIGINT        NOT NULL,
    address_enc          VARCHAR(512),
    district             VARCHAR(60)   NOT NULL,
    notes_enc            VARCHAR(512),
    bag_count            INT           NOT NULL,
    price_per_bag        DECIMAL(8,2)  NOT NULL,
    total_sar            DECIMAL(10,2) NOT NULL,
    status               VARCHAR(20)   NOT NULL,
    return_code_enc      VARCHAR(255),
    code_failed_attempts INT           NOT NULL,
    code_locked          BOOLEAN       NOT NULL,
    cash_collected       BOOLEAN       NOT NULL,
    hold_reason          VARCHAR(300),
    request_id           VARCHAR(64)   NOT NULL,
    created_at           TIMESTAMP(6)  NOT NULL,
    updated_at           TIMESTAMP(6)  NOT NULL,
    closed_at            TIMESTAMP(6)  NULL,
    address_purged       BOOLEAN       NOT NULL,
    version              BIGINT        NOT NULL,
    CONSTRAINT uk_order_reference UNIQUE (reference),
    CONSTRAINT uk_order_customer_request UNIQUE (customer_id, request_id),
    CONSTRAINT ck_order_bags CHECK (bag_count > 0),
    CONSTRAINT fk_order_customer FOREIGN KEY (customer_id) REFERENCES users (id),
    CONSTRAINT fk_order_provider FOREIGN KEY (provider_id) REFERENCES providers (id),
    CONSTRAINT fk_order_slot FOREIGN KEY (slot_id) REFERENCES pickup_slots (id)
);

CREATE TABLE IF NOT EXISTS bags (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id   BIGINT       NOT NULL,
    tag        VARCHAR(20)  NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_bag_tag UNIQUE (tag),
    CONSTRAINT fk_bag_order FOREIGN KEY (order_id) REFERENCES orders (id)
);

CREATE TABLE IF NOT EXISTS trips (
    id             BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id       BIGINT       NOT NULL,
    leg            VARCHAR(10)  NOT NULL,
    driver_id      BIGINT       NOT NULL,
    status         VARCHAR(24)  NOT NULL,
    failure_reason VARCHAR(200),
    created_at     TIMESTAMP(6) NOT NULL,
    custody_at     TIMESTAMP(6) NULL,
    closed_at      TIMESTAMP(6) NULL,
    version        BIGINT       NOT NULL,
    CONSTRAINT fk_trip_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_trip_driver FOREIGN KEY (driver_id) REFERENCES users (id)
);

CREATE TABLE IF NOT EXISTS order_events (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    event_id    VARCHAR(64)  NOT NULL,
    order_id    BIGINT       NOT NULL,
    trip_id     BIGINT,
    type        VARCHAR(30)  NOT NULL,
    actor_id    BIGINT,
    actor_role  VARCHAR(20),
    tags        VARCHAR(400),
    from_status VARCHAR(20),
    to_status   VARCHAR(20),
    note        VARCHAR(300),
    created_at  TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_event_id UNIQUE (event_id),
    CONSTRAINT fk_event_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_event_trip FOREIGN KEY (trip_id) REFERENCES trips (id),
    CONSTRAINT fk_event_actor FOREIGN KEY (actor_id) REFERENCES users (id)
);

CREATE TABLE IF NOT EXISTS auth_sessions (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    token_hash VARCHAR(64)  NOT NULL,
    user_id    BIGINT       NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    expires_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_session_token UNIQUE (token_hash),
    CONSTRAINT fk_session_user FOREIGN KEY (user_id) REFERENCES users (id)
);
