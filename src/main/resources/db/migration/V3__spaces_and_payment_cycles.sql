-- Tanzanian rental shapes.
--   * A unit is now a "space" of a kind: ROOM (apartments / nyumba za kupanga), FRAME (fremu in a plaza
--     or along a street) or WHOLE (a whole house rented as one; created automatically, never listed).
--   * Rooms are described by type, not bedroom count: single, self-contained, room + sitting room, full flat.
--   * Leases no longer have a monthly due day. Tenants commonly pay 3, 6 or 12 months in advance,
--     so a lease has a payment cycle and the app works out "paid through" from the payments received.

ALTER TABLE units
    ADD COLUMN kind      VARCHAR(10)  NOT NULL DEFAULT 'ROOM' AFTER label, -- ROOM, FRAME, WHOLE
    ADD COLUMN room_type VARCHAR(20)  NULL AFTER kind,                     -- SINGLE, SELF_CONTAINED, ROOM_SITTING, FLAT
    ADD COLUMN size_sqm  DECIMAL(7, 1) NULL AFTER bedrooms;                -- frames: floor area

UPDATE units u JOIN properties p ON p.id = u.property_id
SET u.kind = 'FRAME' WHERE p.property_type = 'COMMERCIAL';

UPDATE units u JOIN properties p ON p.id = u.property_id
SET u.kind = 'WHOLE' WHERE p.property_type = 'HOUSE';

UPDATE units SET room_type = 'SINGLE' WHERE kind = 'ROOM';

-- Every whole house gets its one (hidden) space so leases and payments work the same everywhere.
INSERT INTO units (landlord_id, property_id, label, kind)
SELECT p.landlord_id, p.id, 'HOUSE', 'WHOLE'
FROM properties p
WHERE p.property_type = 'HOUSE'
  AND NOT EXISTS (SELECT 1 FROM units u WHERE u.property_id = p.id);

ALTER TABLE leases DROP CHECK ck_lease_due_day;
ALTER TABLE leases DROP COLUMN due_day;
ALTER TABLE leases
    ADD COLUMN cycle_months TINYINT NOT NULL DEFAULT 1 AFTER monthly_rent, -- paid every 1, 3, 6 or 12 months
    ADD CONSTRAINT ck_lease_cycle CHECK (cycle_months IN (1, 3, 6, 12));
