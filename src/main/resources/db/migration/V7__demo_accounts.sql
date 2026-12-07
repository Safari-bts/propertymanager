-- Demo accounts: filled with invented data from the admin centre and safe to wipe and refill.
-- A demo account never sends email.
ALTER TABLE landlords ADD COLUMN is_demo BOOLEAN NOT NULL DEFAULT false;
