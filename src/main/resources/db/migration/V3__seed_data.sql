-- Insert 2 Landlords (Passwords are just plaintext for this test, we will hash them in Phase 4)
INSERT INTO landlords (id, email, password_hash, full_name) 
VALUES 
(1, 'landlord1@test.com', 'password', 'Landlord One'),
(2, 'landlord2@test.com', 'password', 'Landlord Two');

-- Insert Properties owned by Landlord 1
INSERT INTO properties (landlord_id, name, address, property_type) 
VALUES 
(1, 'Masaki Villa', '123 Masaki Rd, Dar es Salaam', 'RESIDENTIAL'),
(1, 'Kariakoo Plaza', '456 Kariakoo St, Dar es Salaam', 'COMMERCIAL');

-- Insert Properties owned by Landlord 2
INSERT INTO properties (landlord_id, name, address, property_type) 
VALUES 
(2, 'Arusha Lodge', '789 Njiro Rd, Arusha', 'RESIDENTIAL');