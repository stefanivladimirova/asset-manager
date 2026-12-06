-- Reset admin password to Admin@1234
-- BCrypt(cost=12) hash of 'Admin@1234' (verified)
UPDATE users
SET password_hash = '$2a$12$WPwFyjahnBIUEbQ2Z43BCOChcKrg5BMRRJ4wh4YOVtcpZwMYd.Mwi'
WHERE username = 'admin';
