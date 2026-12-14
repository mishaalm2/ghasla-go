-- Run as a MySQL administrator. Replace the password before running.
CREATE DATABASE IF NOT EXISTS ghasla CHARACTER SET utf8mb4;
CREATE USER IF NOT EXISTS 'ghasla_app'@'%' IDENTIFIED BY 'CHANGE_ME' REQUIRE SSL;
-- Least privilege: the application cannot create, alter or drop anything.
GRANT SELECT, INSERT, UPDATE, DELETE ON ghasla.* TO 'ghasla_app'@'%';
