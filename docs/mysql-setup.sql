-- Run as a MySQL administrator; choose your own application password.
CREATE DATABASE IF NOT EXISTS closet_muse CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER IF NOT EXISTS 'closet_muse'@'localhost' IDENTIFIED BY 'CHANGE_THIS_PASSWORD';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, REFERENCES ON closet_muse.* TO 'closet_muse'@'localhost';
-- The application creates its tables on first startup using src/main/resources/schema.sql.
