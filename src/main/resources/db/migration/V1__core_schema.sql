-- PropertyManager core schema.
-- Every business table carries landlord_id: rows are isolated per landlord (the "tenant" of the SaaS).
-- Money is DECIMAL(14,2); amounts are in the landlord's currency (default TZS).

CREATE TABLE landlords (
    id               BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    email            VARCHAR(150) NOT NULL,
    password_hash    VARCHAR(255) NOT NULL,
    full_name        VARCHAR(120) NOT NULL,
    phone            VARCHAR(30),
    preferred_locale VARCHAR(5)   NOT NULL DEFAULT 'en',
    currency         CHAR(3)      NOT NULL DEFAULT 'TZS',
    created_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT uq_landlord_email UNIQUE (email)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE properties (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    landlord_id   BIGINT       NOT NULL,
    name          VARCHAR(150) NOT NULL,
    address       VARCHAR(255) NOT NULL,
    city          VARCHAR(80),
    property_type VARCHAR(20)  NOT NULL, -- APARTMENT, HOUSE, COMMERCIAL, MIXED
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_property_landlord FOREIGN KEY (landlord_id) REFERENCES landlords (id) ON DELETE CASCADE,
    INDEX idx_property_landlord (landlord_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE units (
    id           BIGINT        NOT NULL AUTO_INCREMENT PRIMARY KEY,
    landlord_id  BIGINT        NOT NULL,
    property_id  BIGINT        NOT NULL,
    label        VARCHAR(40)   NOT NULL, -- e.g. "A2", "Shop 3"
    bedrooms     TINYINT,
    default_rent DECIMAL(14, 2),
    created_at   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_unit_landlord FOREIGN KEY (landlord_id) REFERENCES landlords (id) ON DELETE CASCADE,
    CONSTRAINT fk_unit_property FOREIGN KEY (property_id) REFERENCES properties (id) ON DELETE CASCADE,
    CONSTRAINT uq_unit_label UNIQUE (property_id, label),
    INDEX idx_unit_landlord (landlord_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE tenants (
    id               BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    landlord_id      BIGINT       NOT NULL,
    full_name        VARCHAR(120) NOT NULL,
    phone            VARCHAR(30)  NOT NULL,
    email            VARCHAR(150),
    preferred_locale VARCHAR(5)   NOT NULL DEFAULT 'sw',
    notes            VARCHAR(500),
    created_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_tenant_landlord FOREIGN KEY (landlord_id) REFERENCES landlords (id) ON DELETE CASCADE,
    INDEX idx_tenant_landlord (landlord_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE leases (
    id           BIGINT         NOT NULL AUTO_INCREMENT PRIMARY KEY,
    landlord_id  BIGINT         NOT NULL,
    unit_id      BIGINT         NOT NULL,
    tenant_id    BIGINT         NOT NULL,
    start_date   DATE           NOT NULL,
    end_date     DATE,                      -- NULL = open-ended
    monthly_rent DECIMAL(14, 2) NOT NULL,
    due_day      TINYINT        NOT NULL DEFAULT 5, -- rent due on this day of each month
    deposit      DECIMAL(14, 2),
    status       VARCHAR(10)    NOT NULL DEFAULT 'ACTIVE', -- ACTIVE, ENDED
    created_at   TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_lease_landlord FOREIGN KEY (landlord_id) REFERENCES landlords (id) ON DELETE CASCADE,
    CONSTRAINT fk_lease_unit FOREIGN KEY (unit_id) REFERENCES units (id) ON DELETE RESTRICT,
    CONSTRAINT fk_lease_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id) ON DELETE RESTRICT,
    CONSTRAINT ck_lease_due_day CHECK (due_day BETWEEN 1 AND 28),
    CONSTRAINT ck_lease_rent CHECK (monthly_rent > 0),
    INDEX idx_lease_landlord (landlord_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE payments (
    id          BIGINT         NOT NULL AUTO_INCREMENT PRIMARY KEY,
    landlord_id BIGINT         NOT NULL,
    lease_id    BIGINT         NOT NULL,
    amount      DECIMAL(14, 2) NOT NULL,
    paid_on     DATE           NOT NULL,
    method      VARCHAR(15)    NOT NULL, -- MPESA, TIGOPESA, AIRTEL, BANK, CASH
    reference   VARCHAR(60),             -- mobile-money / bank reference code
    notes       VARCHAR(255),
    created_at  TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_payment_landlord FOREIGN KEY (landlord_id) REFERENCES landlords (id) ON DELETE CASCADE,
    CONSTRAINT fk_payment_lease FOREIGN KEY (lease_id) REFERENCES leases (id) ON DELETE CASCADE,
    CONSTRAINT ck_payment_amount CHECK (amount > 0),
    INDEX idx_payment_landlord (landlord_id, paid_on),
    INDEX idx_payment_lease (lease_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- Reminders drafted by Claude (and edited by the landlord) for a lease in arrears.
CREATE TABLE reminders (
    id           BIGINT         NOT NULL AUTO_INCREMENT PRIMARY KEY,
    landlord_id  BIGINT         NOT NULL,
    lease_id     BIGINT         NOT NULL,
    locale       VARCHAR(5)     NOT NULL,
    tone         VARCHAR(10)    NOT NULL, -- GENTLE, FIRM
    amount_due   DECIMAL(14, 2) NOT NULL,
    body         TEXT           NOT NULL,
    status       VARCHAR(10)    NOT NULL DEFAULT 'DRAFT', -- DRAFT, SENT
    sent_at      TIMESTAMP      NULL,
    created_at   TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_reminder_landlord FOREIGN KEY (landlord_id) REFERENCES landlords (id) ON DELETE CASCADE,
    CONSTRAINT fk_reminder_lease FOREIGN KEY (lease_id) REFERENCES leases (id) ON DELETE CASCADE,
    INDEX idx_reminder_landlord (landlord_id, created_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
