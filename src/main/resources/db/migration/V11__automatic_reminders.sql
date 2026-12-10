-- Automatic reminders to tenants, emailed from our no-reply address. On by default; the landlord can switch them off.
ALTER TABLE landlords ADD COLUMN tenant_reminders_enabled    BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE landlords ADD COLUMN tenant_reminders_checked_on DATE; -- last day we looked for reminders to send

-- Sent by the app on its own, rather than by the landlord.
ALTER TABLE reminders ADD COLUMN automatic BOOLEAN NOT NULL DEFAULT FALSE;
