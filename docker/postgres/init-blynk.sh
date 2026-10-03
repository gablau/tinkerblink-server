#!/bin/sh
# Runs once, when the PostgreSQL volume is empty. Creates the blynk and blynk_reporting databases
# from the schema files of the repository, with BLYNK_DB_USER instead of their hardcoded test/test user.
set -e
: "${BLYNK_DB_USER:?}" "${BLYNK_DB_PASSWORD:?}"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres <<EOSQL
CREATE USER "$BLYNK_DB_USER" WITH PASSWORD '$BLYNK_DB_PASSWORD';
CREATE ROLE readaccess;
EOSQL

for schema in create_schema.sql reporting_schema.sql; do
    sed -e "/^create user test with password 'test';/Id" \
        -e "/^CREATE ROLE readaccess;/d" \
        -e "s/ TO test;/ TO \"$BLYNK_DB_USER\";/" \
        "/blynk-schema/$schema" \
        | psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname postgres
done
