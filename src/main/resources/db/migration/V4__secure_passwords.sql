-- Updates the test users' passwords to the BCrypt hash for the word "password"
UPDATE landlords 
SET password_hash = '$2a$10$GRLdNijSQMUvl/au9ofL.eDwmoohzzS7.rmNSJZ.0FxO/BTk76klW' 
WHERE email IN ('landlord1@test.com', 'landlord2@test.com');