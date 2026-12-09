-- Account security: password reset codes, signing out every device, and consent to the terms.

-- Email codes now serve two purposes: VERIFY (prove the email at sign-up) and RESET (forgot password).
ALTER TABLE email_codes ADD COLUMN purpose VARCHAR(10) NOT NULL DEFAULT 'VERIFY';
DROP INDEX idx_email_code_landlord;
CREATE INDEX idx_email_code_landlord ON email_codes (landlord_id, purpose, id);

-- Raised whenever the password changes or the landlord signs out everywhere: older sessions stop working.
ALTER TABLE landlords ADD COLUMN session_stamp       INTEGER NOT NULL DEFAULT 0;
ALTER TABLE landlords ADD COLUMN password_changed_at TIMESTAMPTZ;

-- When the landlord accepted the terms and privacy policy, and which version.
ALTER TABLE landlords ADD COLUMN terms_accepted_at TIMESTAMPTZ;
ALTER TABLE landlords ADD COLUMN terms_version     VARCHAR(10);
