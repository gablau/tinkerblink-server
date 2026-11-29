# TinkerBlink Server

Self-hosted server compatible with **Blynk Legacy**: a maintained fork of the open source Blynk
Legacy server, updated to Java 21 and current libraries, with security fixes, a new admin panel and
push notifications through [ntfy](https://ntfy.sh).

- The original **Blynk Legacy app 2.27.34**, the legacy **hardware libraries** (Arduino, ESP8266,
  ESP32, Raspberry Pi...) and **`node-red-contrib-blynk-ws`** keep working.
- An existing **data folder** (`.user` files) of a Blynk 0.41.x server loads as it is.
- Images for **linux/amd64** and **linux/arm64** (64-bit Raspberry Pi OS included), non-root user,
  Debian slim with a reduced Java 21 runtime.

Source code, documentation and issues: <https://github.com/gablau/tinkerblink-server>

## Quick start

```bash
docker run -d --name tinkerblink --restart unless-stopped \
    -p 8080:8080 -p 9443:9443 -m 512m -e JAVA_OPTS=-XX:MaxRAMPercentage=60 -e TZ=Europe/Rome \
    -v tinkerblink-data:/data -v tinkerblink-logs:/logs \
    gablau/tinkerblink-server:latest
docker logs tinkerblink | grep -A2 "Admin url"
```

At the first start the server creates a super admin and prints its password once in the log. The
admin panel is at `https://<host>:9443/admin` and answers only from loopback and private networks.
App registration is closed: create the accounts from the admin panel.

Docker Compose files (with or without PostgreSQL) are in the repository:
[docker/README.md](https://github.com/gablau/tinkerblink-server/blob/master/docker/README.md).

## Ports

| Port | Use |
|---|---|
| 8080 | Devices (plain hardware protocol), HTTP API, WebSocket. **LAN only**: device tokens travel in clear text |
| 9443 | App (TLS), HTTPS, WebSocket `/dashws`, admin panel `/admin` |

## Volumes and configuration

| Path | Content |
|---|---|
| `/data` | user profiles (`.user` files) and server data: back it up |
| `/logs` | `server.log` (also printed on the console, `docker logs`), `worker.log`, daily archives |
| `/opt/tinkerblink/config/override.d` | your `*.properties` files, read in name order after the defaults |

Example of `override.d/50-local.properties`:

```properties
server.host=iot.example.com
reset.password.url=https://iot.example.com
server.ssl.cert=/opt/tinkerblink/certs/fullchain.pem
server.ssl.key=/opt/tinkerblink/certs/privkey.pem
ntfy.url=https://ntfy.example.com
ntfy.token=tk_xxxxxxxx
```

Without certificates the server uses a self-signed one. All the properties are described in the
[server.properties](https://github.com/gablau/tinkerblink-server/blob/master/server/core/src/main/resources/server.properties)
of the repository.

## Environment variables

| Variable | Use |
|---|---|
| `JAVA_OPTS` | JVM options, for instance `-XX:MaxRAMPercentage=60` with a memory limit, or `-Xmx256m` |
| `TZ` | time zone of logs, reports and timers (default UTC) |
| `TINKERBLINK_DB_HOST`, `TINKERBLINK_DB_PORT`, `TINKERBLINK_DB_USER`, `TINKERBLINK_DB_PASSWORD` | optional PostgreSQL storage (databases `blynk` and `blynk_reporting`) |

## Tags

`latest`, the version (for instance `0.52.0`) and the minor version (`0.52`, which follows its patch
releases). Pin a version to update only when you choose. Changes:
[CHANGELOG.md](https://github.com/gablau/tinkerblink-server/blob/master/CHANGELOG.md).

## License

GPL v3, like the server it comes from. TinkerBlink is an independent project, not affiliated with
or endorsed by Blynk Inc.; "Blynk" is a trademark of Blynk Inc. and is used here only to describe
compatibility.
