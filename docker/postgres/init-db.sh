#!/bin/sh
# Runs once, when the PostgreSQL volume is empty. Creates the blynk and blynk_reporting databases
# from the schema files of the repository, with TINKERBLINK_DB_USER instead of their hardcoded test/test user.
set -e
: "${TINKERBLINK_DB_USER:?}" "${TINKERBLINK_DB_PASSWORD:?}"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<EOSQL
CREATE USER "$TINKERBLINK_DB_USER" WITH PASSWORD '$TINKERBLINK_DB_PASSWORD';
CREATE ROLE readaccess;
EOSQL

for schema in create_schema.sql reporting_schema.sql; do
    sed -e "/^create user test with password 'test';/Id" \
        -e "/^CREATE ROLE readaccess;/d" \
        -e "s/ TO test;/ TO \"$TINKERBLINK_DB_USER\";/" \
        "/schema/$schema" \
        | psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres
done
