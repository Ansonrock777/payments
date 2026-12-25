-- V1: proves Flyway runs as the owner role. Tables arrive from V2 (M1.1).
-- Roles come from db/init/01-roles.sh, in Docker Compose and in the tests alike.
COMMENT ON SCHEMA public IS 'Payments schema, managed by Flyway migrations';
