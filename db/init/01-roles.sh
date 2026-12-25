#!/bin/sh
set -eu
# Runs once, on the first start with an empty data volume (official image entrypoint).
# Editing it later has no effect until the volume is recreated (scripts/db-reset.ps1).
# Keep LF line endings, or the entrypoint fails on this file.
#
# POSTGRES_USER (payments_owner) is the superuser the image creates; it runs Flyway and owns the tables.
# payments_app is the least-privilege role the app and tests use at runtime.

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  -v app_password="$PAYMENTS_APP_PASSWORD" -v db_name="$POSTGRES_DB" -v owner="$POSTGRES_USER" <<'EOSQL'
-- The server runs with log_statement=ddl, which would print the password below into
-- `docker compose logs`. Turn statement logging off for this session only, including the
-- text of a failing statement (log_min_error_statement), so a failed CREATE ROLE stays quiet too.
SET log_statement = 'none';
SET log_min_error_statement = 'panic';

-- Role Spring Boot and tests use at runtime. It never owns tables.
CREATE ROLE payments_app LOGIN PASSWORD :'app_password';

REVOKE ALL ON DATABASE :"db_name" FROM PUBLIC;
GRANT CONNECT ON DATABASE :"db_name" TO payments_app;

REVOKE CREATE ON SCHEMA public FROM PUBLIC;
GRANT USAGE ON SCHEMA public TO payments_app;

-- Tables the owner creates later (via Flyway) are readable and insertable by the app, nothing more.
-- UPDATE is granted per table in later Flyway migrations (only where a row really changes).
-- DELETE and TRUNCATE are never granted.
ALTER DEFAULT PRIVILEGES FOR ROLE :"owner" IN SCHEMA public GRANT SELECT, INSERT ON TABLES TO payments_app;
ALTER DEFAULT PRIVILEGES FOR ROLE :"owner" IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO payments_app;
EOSQL
