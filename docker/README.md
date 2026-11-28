# TinkerBlink Server with Docker

The image runs as a non-root user on Debian slim, with a Java 21 runtime reduced to the modules the
server uses (`jlink`), for linux/amd64 and linux/arm64 (64-bit Raspberry Pi OS included). Every
release is published as:

- `gablau/tinkerblink-server` on Docker Hub;
- `ghcr.io/gablau/tinkerblink-server` on GitHub Container Registry.

Tags: the version (`0.51.0`), the minor version (`0.51`, which follows its patch releases) and
`latest`.

## Quick start without the repository

```bash
docker run -d --name tinkerblink --restart unless-stopped \
    -p 8080:8080 -p 9443:9443 -m 512m -e JAVA_OPTS=-XX:MaxRAMPercentage=60 -e TZ=Europe/Rome \
    -v tinkerblink-data:/data -v tinkerblink-logs:/logs \
    gablau/tinkerblink-server:latest
docker logs tinkerblink | grep -A2 "Admin url"   # admin panel and its first password
```

Your settings go in `.properties` files mounted on `/opt/tinkerblink/config/override.d`
(`-v /path/to/override.d:/opt/tinkerblink/config/override.d:ro`), see [Configuration](#configuration).

## With Docker Compose

| Variant | Command | Where the data lives |
|---|---|---|
| Without database | `docker compose up -d` | `.user` files in the `tinkerblink-data` volume |
| With PostgreSQL | `docker compose -f docker-compose.yml -f docker-compose.db.yml up -d` | `.user` files **and** database (users, statistics, history) |

Run the commands from the repository root: the PostgreSQL variant takes the database scripts from
the repository. Compose uses the published image (`TINKERBLINK_VERSION`, default `latest`); to
build it from the sources instead, add `-f docker-compose.build.yml` to the files and `--build` to
`up`:

```bash
docker compose -f docker-compose.yml -f docker-compose.build.yml up -d --build
```

To update: `docker compose pull && docker compose up -d` (or change `TINKERBLINK_VERSION` first).

## Memory

The container gets `TINKERBLINK_MEMORY` (default `512m`) and Java takes 60% of it for the heap
(`-XX:MaxRAMPercentage=60` in `TINKERBLINK_JAVA_OPTS`); the rest is for the other memory of the JVM
(classes, threads, network buffers). For many devices and users raise `TINKERBLINK_MEMORY`; a fixed
heap still works with `TINKERBLINK_JAVA_OPTS=-Xmx256m`.

## Ports

| Port | Use |
|---|---|
| 8080 | Devices (plain hardware protocol), HTTP API, WebSocket. **LAN only**: do not expose it to the Internet: device tokens travel in clear text |
| 9443 | App (TLS), HTTPS, WebSocket `/dashws`, admin panel `/admin` |

Change the published ports with `TINKERBLINK_HTTP_PORT` and `TINKERBLINK_HTTPS_PORT` in the `.env` file.

Device tokens travel in clear on port 8080: set `TINKERBLINK_HTTP_BIND` in `.env` to the LAN address of
the host (for instance `TINKERBLINK_HTTP_BIND=192.168.1.20`), or to `127.0.0.1` if only nginx uses it,
and do not forward it from the router. Without Docker, do the same with `http.listen.address` in
`server.properties` (separate from `listen.address`, which still applies to port 9443).

## First start

If the data has no super admin, the server creates one with a random password and prints it only
once:

```bash
docker compose logs tinkerblink | grep -A2 "Admin url"
```

## Logs

The main log (`server.log`) goes both to the `tinkerblink-logs` volume (`/logs`, with daily archives)
and to the console, so `docker compose logs -f tinkerblink` shows it live. `worker.log`,
`stats.log` and `postgres.log` stay only in `/logs`. To keep the main log only in the files, put
`logs.console=false` in an `override.d` file.

## Configuration

The container starts from the default `server.properties`, then applies
`docker/config/server.properties` (logs in `/logs`, admin panel only from private networks) and
finally your files in `/opt/tinkerblink/config/override.d/`, mounted from `docker/override.d/` (in name
order; the last value wins).

1. Create `docker/override.d/50-local.properties`, for instance:
   ```properties
   server.host=iot.example.com
   reset.password.url=https://iot.example.com
   ntfy.url=https://ntfy.example.com
   ntfy.token=tk_xxxxxxxx
   #certificates mounted in /opt/tinkerblink/certs
   server.ssl.cert=/opt/tinkerblink/certs/fullchain.pem
   server.ssl.key=/opt/tinkerblink/certs/privkey.pem
   server.ssl.key.pass=
   ```
2. Uncomment the `./docker/override.d` line (and, if needed, `./docker/certs`) in
   `docker-compose.yml`.
3. Run `docker compose up -d` to apply.

The server starts with registration closed (`allow.registration=false`): create accounts from the
Users page of the admin panel, logged in as the super admin. To let someone register from the app
instead, put `allow.registration=true` in an `override.d` file, register, then remove it. The
admin panel answers only from loopback and private networks.

If nginx sits in front of the container (for port 443 and `/dashws`), add
`trusted.proxies=172.16.0.0/12` (the Docker network nginx connects from) and have nginx send
`proxy_set_header X-Real-IP $remote_addr;`: this way the failed-login limit and the logs see the
real client address. Do not forward `/admin`.

ESP8266 boards connecting over TLS to port 9443 use old suites (`AES128-SHA`), available only with
the OpenSSL bundled in the jar for 64-bit systems (x86_64 or ARM 64): do not run the image on a
32-bit system.

Without certificates the server uses a self-signed one: the original app accepts it, the new app
and browsers do not (put nginx with Let's Encrypt in front of port 9443, or mount the
certificates).

`docker/override.d/`, `docker/certs/` and `.env` are excluded from git and from the image.

## PostgreSQL variant

Create a `.env` file in the repository root:

```properties
POSTGRES_PASSWORD=a-long-password
TINKERBLINK_DB_USER=tinkerblink
TINKERBLINK_DB_PASSWORD=another-long-password
```

At the first start `docker/postgres/init-db.sh` creates the `blynk` and `blynk_reporting`
databases from the repository's own SQL scripts (`server/core/src/main/resources/*.sql`), with the
user `TINKERBLINK_DB_USER` instead of the `test` user hardcoded in the scripts. The server receives
`TINKERBLINK_DB_HOST=postgres` (or your `TINKERBLINK_DB_HOST` and `TINKERBLINK_DB_PORT`), generates its
`db.properties` (mode 600) and turns on `enable.db` and `reporting.enable.db`.

The scripts run only on an empty volume: to recreate the databases from scratch use
`docker compose ... down -v` (**this deletes all database data**).

The image is PostgreSQL 18. From version 18 the official image keeps the data in
`/var/lib/postgresql/<major>/docker`, so the volume is mounted on `/var/lib/postgresql`. A new
major version doesn't read the data of the previous one: to move existing data to a newer
PostgreSQL (or from an older setup that used PostgreSQL 16 and `/var/lib/postgresql/data`), dump
the two databases with the old container, start the new one on an empty volume (the scripts
create the tables) and load the data:

```bash
DB="docker compose -f docker-compose.yml -f docker-compose.db.yml"
$DB exec -T postgres pg_dump -U postgres --data-only blynk > blynk.sql
$DB exec -T postgres pg_dump -U postgres --data-only blynk_reporting > blynk_reporting.sql
# update the image, then start on an empty volume (down -v deletes the old one: keep the dumps!)
$DB down -v && $DB pull && $DB up -d
$DB exec -T postgres psql -U postgres -d blynk < blynk.sql
$DB exec -T postgres psql -U postgres -d blynk_reporting < blynk_reporting.sql
```

## Existing data

To use the `.user` files of your current server, copy them into the volume before the first
start:

```bash
docker compose create tinkerblink
docker compose cp /path/to/user/files/. tinkerblink:/data/
docker compose up -d
```

or replace the `tinkerblink-data` volume with a bind-mounted folder (`./data:/data`).

## Coming from the 0.50.0 Docker files

Up to 0.50.0 the Compose project, the service and the volumes were called `blynk`, and the
variables started with `BLYNK_` (`BLYNK_HTTP_PORT`, `BLYNK_DB_PASSWORD`...). Now they are called
`tinkerblink` and `TINKERBLINK_`:

1. rename the variables in your `.env` file (`BLYNK_` becomes `TINKERBLINK_`); with PostgreSQL,
   also set `TINKERBLINK_DB_USER=blynk`, the user the old setup created;
2. stop the old stack (`docker compose -p blynk down`, without `-v`) and copy the old volumes
   into the new ones:
   ```bash
   for v in data logs pgdata; do
       docker volume create "tinkerblink_tinkerblink-$v"
       docker run --rm -v "blynk_blynk-$v:/from:ro" -v "tinkerblink_tinkerblink-$v:/to" \
           debian:trixie-slim cp -a /from/. /to/
   done
   ```
   (`pgdata` only exists with PostgreSQL);
3. start the new stack and check the data, then remove the old volumes with
   `docker volume rm blynk_blynk-data blynk_blynk-logs blynk_blynk-pgdata`.

## Variables

| Variable | Default | Use |
|---|---|---|
| `TINKERBLINK_HTTP_PORT`, `TINKERBLINK_HTTPS_PORT` | 8080, 9443 | published ports |
| `TINKERBLINK_HTTP_BIND` | `0.0.0.0` | host address on which port 8080 is published |
| `TINKERBLINK_VERSION` | `latest` | image tag to run (`gablau/tinkerblink-server:<tag>`) |
| `TINKERBLINK_MEMORY` | `512m` | memory limit of the container |
| `TINKERBLINK_JAVA_OPTS` | `-XX:MaxRAMPercentage=60` | JVM options (heap as a share of `TINKERBLINK_MEMORY`) |
| `TZ` | `UTC` | time zone (logs, reports, timers), e.g. `Europe/Rome` |
| `POSTGRES_PASSWORD` | none (required) | PostgreSQL superuser |
| `TINKERBLINK_DB_USER`, `TINKERBLINK_DB_PASSWORD` | `tinkerblink`, none (required) | the server's database user |
| `TINKERBLINK_DB_HOST`, `TINKERBLINK_DB_PORT` | `postgres`, 5432 | database server; set them to use an existing PostgreSQL instead of the bundled one (with `docker-compose.db.yml`) |
