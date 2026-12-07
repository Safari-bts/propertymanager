-- Day 4: reminders drafted by Claude, reviewed and sent by the landlord.
--   * Every reminder goes to a tenant. It is about a lease (rent due soon / in arrears) or a maintenance issue,
--     so lease_id becomes optional and tenant_id is added.
--   * Claude writes each message twice, in English and Kiswahili; the landlord sends one (locale).
--   * source records who wrote the draft: CLAUDE, or TEMPLATE when Claude could not be reached.
-- No reminder rows exist before this migration, so the body column can simply be replaced.

DELETE FROM reminders;

ALTER TABLE reminders
    ALTER COLUMN lease_id DROP NOT NULL,
    ALTER COLUMN amount_due DROP NOT NULL,
    DROP COLUMN body,
    ADD COLUMN tenant_id BIGINT NOT NULL,
    ADD COLUMN body_en   TEXT   NOT NULL,
    ADD COLUMN body_sw   TEXT   NOT NULL,
    ADD COLUMN source    VARCHAR(10) NOT NULL DEFAULT 'CLAUDE', -- CLAUDE, TEMPLATE
    ADD CONSTRAINT fk_reminder_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id) ON DELETE CASCADE,
    ADD CONSTRAINT ck_reminder_subject CHECK (lease_id IS NOT NULL OR maintenance_request_id IS NOT NULL);

-- topic: RENT_DUE (paid period ending soon), ARREARS (overdue), MAINTENANCE (update on a repair)
-- tone:  FRIENDLY, FIRM
CREATE INDEX idx_reminder_tenant ON reminders (tenant_id);
