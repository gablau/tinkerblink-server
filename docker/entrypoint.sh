#!/bin/sh
# Builds the server configuration and starts the server.
# - config/server.properties: settings of the container (only the differences from the defaults)
# - config/override.d/*.properties: your settings, read in name order; a later value wins
# - BLYNK_DB_HOST set: writes db.properties and enables the PostgreSQL storage
set -e
cd /opt/blynk

CONFIG=/tmp/server.properties
cat config/server.properties > "$CONFIG"
for f in config/override.d/*.properties; do
    if [ -f "$f" ]; then
        printf '\n' >> "$CONFIG"
        cat "$f" >> "$CONFIG"
    fi
done

if [ -n "$BLYNK_DB_HOST" ]; then
    : "${BLYNK_DB_USER:?BLYNK_DB_USER is required with BLYNK_DB_HOST}"
    : "${BLYNK_DB_PASSWORD:?BLYNK_DB_PASSWORD is required with BLYNK_DB_HOST}"
    DB_PORT="${BLYNK_DB_PORT:-5432}"
    umask 077
    cat > db.properties <<EOF
jdbc.url=jdbc:postgresql://$BLYNK_DB_HOST:$DB_PORT/blynk?tcpKeepAlive=true&socketTimeout=150
user=$BLYNK_DB_USER
password=$BLYNK_DB_PASSWORD
connection.timeout.millis=30000
clean.reporting=true

reporting.jdbc.url=jdbc:postgresql://$BLYNK_DB_HOST:$DB_PORT/blynk_reporting?tcpKeepAlive=true&socketTimeout=150
reporting.user=$BLYNK_DB_USER
reporting.password=$BLYNK_DB_PASSWORD
reporting.connection.timeout.millis=30000
EOF
    printf '\nenable.db=true\nreporting.enable.db=true\n' >> "$CONFIG"
fi

# shellcheck disable=SC2086
exec java $JAVA_OPTS -jar /opt/blynk/server.jar -dataFolder /data -serverConfig "$CONFIG"
