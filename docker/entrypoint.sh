#!/bin/sh
# Builds the server configuration and starts the server.
# - config/server.properties: settings of the container (only the differences from the defaults)
# - config/override.d/*.properties: your settings, read in name order; a later value wins
# - TINKERBLINK_DB_HOST set: writes db.properties and enables the PostgreSQL storage
set -e
cd /opt/tinkerblink

CONFIG=/tmp/server.properties
cat config/server.properties > "$CONFIG"
for f in config/override.d/*.properties; do
    if [ -f "$f" ]; then
        printf '\n' >> "$CONFIG"
        cat "$f" >> "$CONFIG"
    fi
done

if [ -n "$TINKERBLINK_DB_HOST" ]; then
    : "${TINKERBLINK_DB_USER:?TINKERBLINK_DB_USER is required with TINKERBLINK_DB_HOST}"
    : "${TINKERBLINK_DB_PASSWORD:?TINKERBLINK_DB_PASSWORD is required with TINKERBLINK_DB_HOST}"
    DB_PORT="${TINKERBLINK_DB_PORT:-5432}"
    umask 077
    cat > db.properties <<EOF
jdbc.url=jdbc:postgresql://$TINKERBLINK_DB_HOST:$DB_PORT/blynk?tcpKeepAlive=true&socketTimeout=150
user=$TINKERBLINK_DB_USER
password=$TINKERBLINK_DB_PASSWORD
connection.timeout.millis=30000
clean.reporting=true

reporting.jdbc.url=jdbc:postgresql://$TINKERBLINK_DB_HOST:$DB_PORT/blynk_reporting?tcpKeepAlive=true&socketTimeout=150
reporting.user=$TINKERBLINK_DB_USER
reporting.password=$TINKERBLINK_DB_PASSWORD
reporting.connection.timeout.millis=30000
EOF
    printf '\nenable.db=true\nreporting.enable.db=true\n' >> "$CONFIG"
fi

# shellcheck disable=SC2086
exec java $JAVA_OPTS -jar /opt/tinkerblink/server.jar -dataFolder /data -serverConfig "$CONFIG"
