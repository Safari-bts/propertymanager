-- Maintenance requests: a tenant's repair issue on a unit, tracked to resolution.
-- Isolated per landlord like every other business table.

CREATE TABLE maintenance_requests (
    id           BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    landlord_id  BIGINT       NOT NULL,
    unit_id      BIGINT       NOT NULL,
    tenant_id    BIGINT,                            -- who reported it (optional: landlord may log it)
    title        VARCHAR(150) NOT NULL,             -- e.g. "Kitchen sink leaking"
    description  VARCHAR(1000),
    category     VARCHAR(15)  NOT NULL DEFAULT 'OTHER', -- PLUMBING, ELECTRICAL, STRUCTURAL, APPLIANCE, PEST, OTHER
    priority     VARCHAR(10)  NOT NULL DEFAULT 'MEDIUM', -- LOW, MEDIUM, HIGH, URGENT
    status       VARCHAR(12)  NOT NULL DEFAULT 'OPEN',   -- OPEN, IN_PROGRESS, RESOLVED
    reported_on  DATE         NOT NULL,
    resolved_on  DATE,
    cost         DECIMAL(14, 2),                    -- repair cost, once known
    created_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    CONSTRAINT fk_maint_landlord FOREIGN KEY (landlord_id) REFERENCES landlords (id) ON DELETE CASCADE,
    CONSTRAINT fk_maint_unit FOREIGN KEY (unit_id) REFERENCES units (id) ON DELETE CASCADE,
    CONSTRAINT fk_maint_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id) ON DELETE SET NULL,
    CONSTRAINT ck_maint_resolved CHECK (status <> 'RESOLVED' OR resolved_on IS NOT NULL),
    INDEX idx_maint_landlord (landlord_id, status),
    INDEX idx_maint_unit (unit_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- A reminder can now be about rent arrears or about a maintenance issue.
ALTER TABLE reminders
    ADD COLUMN topic VARCHAR(12) NOT NULL DEFAULT 'ARREARS' AFTER lease_id, -- ARREARS, MAINTENANCE
    ADD COLUMN maintenance_request_id BIGINT NULL AFTER topic,
    ADD CONSTRAINT fk_reminder_maint FOREIGN KEY (maintenance_request_id)
        REFERENCES maintenance_requests (id) ON DELETE SET NULL;
