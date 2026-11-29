# TinkerBlink Server

A self-hosted server compatible with Blynk Legacy: a maintained fork of the open source Blynk
Legacy server.

Blynk Legacy is the first generation of the [Blynk](https://blynk.io) platform: a mobile app where
you build a control panel for Arduino, ESP8266, ESP32, Raspberry Pi and similar boards by dragging
widgets, and a server that relays messages between the app and the devices. Blynk discontinued the
legacy platform and its open source server (`blynkkk/blynk-server`, last release 0.41.17, last
commit June 2022).

This repository is a maintained fork of that server: updated to Java 21 and current libraries,
with security fixes, a new admin panel, push notifications through [ntfy](https://ntfy.sh) and
the cloud-only features removed. It is a Java server built on [Netty](https://netty.io).

Compatibility is the main goal:

- the original **Blynk Legacy app 2.27.34** keeps working (pointed to this server);
- **hardware libraries** of the legacy platform (tested with 0.6.1 on ESP8266) and
  **`node-red-contrib-blynk-ws`** keep working;
- the **binary protocol**, the **`.user` file format** and the login hash are unchanged: an
  existing data folder loads as it is, and 0.41.17 can still read it;
- commands of removed features still get an answer (OK or `NOT_ALLOWED`), so old clients don't
  break.

What changed compared with 0.41.17 is listed in [CHANGELOG.md](CHANGELOG.md).

TinkerBlink is an independent project, not affiliated with or endorsed by Blynk Inc. "Blynk" is a
trademark of Blynk Inc. and is used here only to describe compatibility.

## Contents

- [Requirements](#requirements)
- [Build](#build)
- [Run](#run)
- [Ports](#ports)
- [First start: the admin user](#first-start-the-admin-user)
- [Admin panel](#admin-panel)
- [Configuration](#configuration)
  - [Push notifications (ntfy)](#push-notifications-ntfy)
  - [Mail](#mail)
  - [TLS certificates and reverse proxy](#tls-certificates-and-reverse-proxy)
  - [PostgreSQL (optional)](#postgresql-optional)
- [Docker](#docker)
- [Running as a service](#running-as-a-service)
- [Upgrading from 0.41.17](#upgrading-from-04117)
- [Connecting apps and devices](#connecting-apps-and-devices)
- [HTTP API](#http-api)
- [Protocol](#protocol)
- [Tests](#tests)
- [Use of AI](#use-of-ai)
- [License and credits](#license-and-credits)

## Requirements

- **Java 21** to run the server (the jar does not start on older versions).
- To build: **JDK 21** and **Maven 3.9** or newer; the build stops on older versions. The admin
  panel (React + TypeScript) is built with Node 24, which Maven downloads by itself on the first
  build (Internet needed once).
- A 64-bit system (x86_64 or ARM64) is recommended: TLS uses the OpenSSL (BoringSSL) bundled in
  the jar, which only works on 64-bit JVMs, and it is what keeps the old cipher suites needed by
  ESP8266 boards connecting over TLS.

## Build

```bash
mvn clean package -DskipTests
```

The server jar is `server/launcher/target/server-0.51.0.jar`. Add `-DskipUi` to skip the admin
panel build when working only on the Java code (the jar is then built without the panel).

`scripts/check-vulnerabilities.sh` checks the libraries in the jar and the panel's npm packages
against the [OSV](https://osv.dev) database (needs Internet; exits with 1 when it finds any).

## Run

```bash
java -jar server-0.51.0.jar -dataFolder /path/to/data
```

The data folder holds the `.user` files and is created if missing. At every start the server
unpacks its static files (admin panel, password reset pages) into a `static/` folder next to the
jar, so that folder must be writable. Logs go to `./logs` (`logs.folder`); with
`logs.console=true` the main log is also printed on the console.

Launcher options:

| Option | Meaning |
|---|---|
| `-dataFolder <folder>` | data folder (`data.folder`) |
| `-serverConfig <file>` | `server.properties` to use instead of the one next to the jar |
| `-mailConfig <file>` | `mail.properties` to use instead of the one next to the jar |
| `-hardPort <port>` | plain port (`http.port`, default 8080) |
| `-appPort <port>` | TLS port (`https.port`, default 9443) |
| `-workerThreads <n>` | Netty worker threads (`server.worker.threads`, default: 2 × CPU cores) |
| `-restore` | load the users from the PostgreSQL database instead of the `.user` files |

If startup fails (invalid certificate, port in use, bad configuration) the server exits with code
1. On Windows, [scripts/win/StartServer.cmd](scripts/win/README.md) starts the newest
`server*.jar` in its folder.

## Ports

| Port | Property | Used by |
|---|---|---|
| 9443 | `https.port` | apps (TLS), devices over TLS, HTTPS API, WebSocket `/dashws` (app protocol) and `/websockets` (device protocol), admin panel `/admin` |
| 8080 | `http.port` | devices in plain TCP, HTTP API, WebSocket `/websockets` |

`listen.address` sets the address port 9443 binds to (empty: all interfaces).
`http.listen.address` sets the address of port 8080 only (empty: same as `listen.address`).
Device tokens travel in clear text on port 8080: bind it to the LAN address, or to `127.0.0.1`
when only a local reverse proxy uses it, and don't forward it from the router. At startup the log
shows the address each port is bound to.

## First start: the admin user

If the data folder has no super admin, the server creates one at startup with the email in
`admin.email` (default `admin@example.com`) and the password in `admin.pass`. If `admin.pass` is
empty (the default), it generates a random 24-character password. The admin URL, email and
password are printed once on the console (standard output, not the log file): with systemd look
in the journal, with Docker in `docker compose logs`.

App registration is **closed by default** (`allow.registration=false`): the app gets
`NOT_ALLOWED` when it tries to register. Create users from the admin panel, or set
`allow.registration=true` for the time needed and then back to `false`.

## Admin panel

`https://<host>:9443/admin` (path set by `admin.rootPath`). Log in with a super admin account.

![Admin panel, users page](docs/images/admin-users.png)

From the panel you can (a tour with screenshots is in [docs/ADMIN-PANEL.md](docs/ADMIN-PANEL.md)):

- list, create and delete users, change passwords, grant or revoke admin rights;
- see a user's projects and devices, show, copy, regenerate or set device tokens;
- assign projects of one user to another user (control or view only), shown in the other user's
  app next to their own projects;
- create personal share links (control or view only, each with its own QR code for the original
  app), revocable one by one;
- see online devices, server status and the configuration (secrets masked).

Firmware for OTA updates is uploaded outside the panel, with a multipart `POST` to
`/admin/ota/start` (optionally `?token=<device token>` for a single device) authenticated with a
super admin account through HTTP Basic auth.

The panel only answers loopback and private network addresses by default
(`allowed.administrator.ips`, CIDR notation allowed). Sessions last `admin.session.hours` (12 by
default). Every change made from the panel is logged. The JSON API behind the panel is documented
in [docs/ADMIN-API.md](docs/ADMIN-API.md).

## Configuration

Settings are read in this order, each overriding the previous one:

1. the defaults inside the jar,
   [server/core/src/main/resources/server.properties](server/core/src/main/resources/server.properties),
   where every property is described;
2. `server.properties` next to the jar, or the file given with `-serverConfig`;
3. the launcher options.

`mail.properties` and `db.properties` are read the same way (from the jar folder; mail also from
`-mailConfig`). Some properties worth knowing besides those described below:

| Property | Default | Meaning |
|---|---|---|
| `server.host` | IP of `net.interface` | host name of the server, used in links and QR codes |
| `allow.registration` | `false` | lets the app create accounts |
| `login.attempts.max`, `login.block.minutes` | 5, 10 | failed logins (app, sharing, admin, OTA) after which the client address is blocked, and for how long |
| `trusted.proxies` | empty | reverse proxies allowed to pass the client address in `X-Real-IP` / `X-Forwarded-For` (loopback is always trusted) |
| `share.qr.host`, `share.qr.port` | `server.host`, `https.port` | address written in the QR codes of share links |
| `reset.password.url` | `https://<server.host>:<https.port>` | base URL of the links in password reset mails |
| `webhooks.allowed.hosts` | empty | hosts that webhooks may call even if local (loopback and private addresses are refused) |
| `http.cors.origins` | `*` | origins allowed to read the device HTTP API from a browser |
| `hard.socket.idle.timeout` | 10 | seconds without traffic after which a device connection is closed |
| `log.level` | `info` | `trace`, `debug`, `info` or `error` |

Blocked addresses are logged as `Login blocked for <ip>`, a stable line for fail2ban (example in
[docs/DEPLOY.md](docs/DEPLOY.md)).

### Push notifications (ntfy)

Notifications (Notification widget, Eventor, timers, HTTP API `/notify`, "device went offline")
are published to an [ntfy](https://ntfy.sh) server, self-hosted or public, one topic per project.
Users subscribe to their project's topic in the ntfy app. Leave `ntfy.url` empty to disable
push notifications.

```properties
ntfy.url=https://ntfy.example.com
# either an access token or user and password; the token wins if both are set
ntfy.token=
ntfy.user=
ntfy.password=
# {DASH_ID} project id, {DASH_NAME} project name, {PRODUCT_NAME} product.name
ntfy.topic=blynk_{DASH_ID}
ntfy.title={DASH_NAME}
notification.offline.body=Your {DEVICE_NAME} went offline.
```

Widget priority `normal` becomes ntfy priority 3, `high` becomes 4. Push tokens sent by the app
are still accepted but not used.

### Mail

Mail is used by the Email widget, the HTTP API `/email` and password reset. Put a
`mail.properties` next to the jar (or pass `-mailConfig`), for any SMTP server:

```properties
mail.smtp.auth=true
mail.smtp.starttls.enable=true
mail.smtp.starttls.required=true
mail.smtp.host=smtp.example.com
mail.smtp.port=587
mail.smtp.username=tinkerblink@example.com
mail.smtp.password=
#optional sender, for instance when the username is not an address (Amazon SES, SparkPost)
#mail.from={PRODUCT_NAME} <tinkerblink@example.com>
```

The sender is `mail.from` (`{PRODUCT_NAME}` becomes `product.name`), or `mail.smtp.username`
when `mail.from` is not set. With `mail.smtp.auth=false` the server sends without logging in, for
instance through a relay on the LAN; a relay without TLS also needs
`mail.smtp.starttls.required=false` (by default the connection must switch to TLS before anything
is sent). The file is passed to Jakarta Mail, so other `mail.smtp.*` properties work too. The
certificate of the SMTP server is checked: for a self-signed one add
`mail.smtp.ssl.trust=<smtp host>`. Example:
[server/notifications/email/src/main/resources/mail.properties](server/notifications/email/src/main/resources/mail.properties).

### TLS certificates and reverse proxy

```properties
server.ssl.cert=/etc/letsencrypt/live/example.com/fullchain.pem
server.ssl.key=/etc/letsencrypt/live/example.com/privkey.pem
server.ssl.key.pass=
```

Without valid `server.ssl.cert` and `server.ssl.key` the server generates a self-signed
certificate at startup and logs a warning. The original app accepts it; browsers and stricter
clients don't. Certificates left in the working folder by the Let's Encrypt client of older
versions (`fullchain.crt`, `privkey.pem`) are still used, with a warning, but nothing renews them:
point `server.ssl.*` to certificates renewed by certbot or another ACME client instead.

TLS 1.2 and 1.3 are accepted, preferring ECDHE with AES-GCM. The old suites needed by ESP8266
boards stay enabled (`tls.legacy.ciphers=true`); `tls.log.handshakes=true` logs the suite each
client picks, to find out whether you still need them.

A reverse proxy such as nginx can serve port 443 with a real certificate in front of port 9443
(WebSockets included). Have it send `X-Real-IP`, list it in `trusted.proxies` if it is not on the
same machine, and **do not proxy `/admin`**. The original app and devices still connect to 9443
directly with the binary protocol. An nginx example is in [docs/DEPLOY.md](docs/DEPLOY.md).

### PostgreSQL (optional)

The server works without a database: the `.user` files in the data folder are the primary
storage. A PostgreSQL database can be added to also store users and cloned projects
(`enable.db`, database `blynk`) and statistics and reporting data (`reporting.enable.db`, database
`blynk_reporting`, plus `enable.raw.db.data.store` for raw pin values).

1. Create the databases with the scripts in the repository:
   `psql -f server/core/src/main/resources/create_schema.sql` (database `blynk`) and
   `reporting_schema.sql` (database `blynk_reporting`). They create a user `test` with password
   `test`: change it.
2. Put a `db.properties` next to the jar with the connection settings, starting from
   [server/core/src/main/resources/db.properties](server/core/src/main/resources/db.properties)
   (`jdbc.url`, `user`, `password` and the `reporting.*` equivalents).
3. Set `enable.db=true` and `reporting.enable.db=true` in `server.properties`.

The Docker variant with PostgreSQL does all of this by itself.

## Docker

Every release is published as a Docker image for linux/amd64 and linux/arm64:
`gablau/tinkerblink-server` on Docker Hub and `ghcr.io/gablau/tinkerblink-server`. It runs as a
non-root user on Debian slim with a reduced Java 21 runtime. `docker-compose.yml` runs it without a
database, `docker-compose.db.yml` adds PostgreSQL:

```bash
docker compose up -d
docker compose -f docker-compose.yml -f docker-compose.db.yml up -d
```

`docker-compose.build.yml` builds the image from the sources instead (multi-stage `Dockerfile`:
Maven and JDK 21, then the runtime). Configuration, memory, volumes, certificates and the import of
existing data are described in [docker/README.md](docker/README.md).

## Running as a service

[docs/DEPLOY.md](docs/DEPLOY.md) has a hardened systemd unit, installing Java 21 on Debian,
an nginx example, fail2ban and checks to run after the switch.

## Upgrading from 0.41.17

- Install **Java 21**; the old Java can stay for rollback.
- Back up the data folder and the old jar folder.
- Keep your `server.properties`: properties of removed features (`hardware.mqtt.port`,
  `contact.email`, Twitter and GCM settings…) are ignored. Replace `restore.host` with
  `reset.password.url`, and review `allowed.administrator.ips`, `allow.registration` and
  `http.listen.address`.
- Start the new jar on the same data folder. The `.user` files stay readable by 0.41.17, so you
  can go back by starting the old jar again.

Step by step, with rollback: [docs/DEPLOY.md](docs/DEPLOY.md).

## Connecting apps and devices

**Original app**: on the login screen open the custom server settings and enter the host of this
server and port 9443. Log in with an account created from the admin panel.

![Custom server icon](docs/login.png)
![Server properties menu](docs/custom.png)

**Devices**: give the server address to the library, for example on ESP8266:

```cpp
Blynk.begin(auth, ssid, pass, "your_host", 8080);                    // plain TCP
Blynk.begin(auth, ssid, pass, IPAddress(192, 168, 1, 10), 8080);
```

or the TLS variant of the library (for example `BlynkSimpleEsp8266_SSL.h`) on port 9443.

Developers of new apps will find the differences from the original server (closed registration,
login limits, assigned projects, share links, removed commands) in
[docs/APP-CLIENT.md](docs/APP-CLIENT.md).

## HTTP API

Devices and scripts can read and write pins with the device token, on both ports
(`http://host:8080` and `https://host:9443`). Pins are written as `V1`, `D2`, `A0`.

| Request | Meaning |
|---|---|
| `GET /{token}/get/{pin}` | pin value(s) as a JSON array |
| `GET /{token}/update/{pin}?value=1` | write a pin (repeat `value` for several values) |
| `GET /{token}/update/{pin}?color=%23D3435C` | set a widget property: `label`, `color`, `onLabel`, `offLabel`, `labels`, `min`, `max`, `url`, … |
| `PUT /{token}/update/{pin}` | write a pin, body a JSON array such as `["1"]` |
| `PUT /{token}/extra/pin/{pin}` | write values with timestamps, body `[{"value":"1","timestamp":1700000000000}]` |
| `GET /{token}/isHardwareConnected` | `true` / `false` |
| `GET /{token}/isAppConnected` | `true` / `false` |
| `GET /{token}/project` | project JSON (without tokens) |
| `GET /{token}/rtc` | value of the RTC widget |
| `GET /{token}/qr` | PNG QR code to clone the project in the app |
| `POST /{token}/notify` | push notification through ntfy, body `{"body":"text"}` (Notification widget required, active project, at most 255 characters) |
| `POST /{token}/email` | mail, body `{"to":"…","subj":"…","title":"text"}` (Email widget and mail settings required) |

Errors answer HTTP 400 with a short message (for example `Invalid token.`).
`GET /{token}/data/{pin}` (CSV history) answers `This API is no longer supported.` The pages
`/restore` and `/landing` are used by the password reset links.

## Protocol

The app and the devices keep a TCP connection open (TLS on 9443, or plain TCP on 8080 for
devices) and exchange binary messages. Message Id and Length are big endian; the body is a
command-specific string whose parts are separated by `\0`.

Devices (hardware side):

| Command | Message Id | Length/Status | Body     |
|:-------:|:----------:|:-------------:|:--------:|
| 1 byte  | 2 bytes    | 2 bytes       | Variable |

Apps (mobile side):

| Command | Message Id | Length/Status | Body     |
|:-------:|:----------:|:-------------:|:--------:|
| 1 byte  | 2 bytes    | 4 bytes       | Variable |

WebSockets (`/dashws`): command (1 byte), message id (2 bytes), body; when the command is 0
(response) the body is a 4-byte response code.

Codes: [Command.java](server/core/src/main/java/cc/blynk/server/core/protocol/enums/Command.java)
and [Response.java](server/core/src/main/java/cc/blynk/server/core/protocol/enums/Response.java);
library side: [BlynkProtocolDefs.h](https://github.com/blynkkk/blynk-library/blob/7e942d661bc54ded310bf5d00edee737d0ca44d7/src/Blynk/BlynkProtocolDefs.h).
More in [docs/README_FOR_APP_DEVS.md](docs/README_FOR_APP_DEVS.md) and
[docs/APP-CLIENT.md](docs/APP-CLIENT.md). A command line client for manual tests is in
[client/](client/README.md).

## Tests

```bash
mvn test
```

Runs the unit tests and the integration tests, which start real servers on test ports. Some tests
need a PostgreSQL on `localhost:55432` with user and password `test` and the `blynk` and
`blynk_reporting` databases created by the scripts above (settings in
`server/core/src/test/resources/db-test.properties` and
`integration-tests/src/test/resources/db-test.properties`); without it they fail. Keep this
database separate from any production PostgreSQL.

- `mvn test -pl '!integration-tests'` runs everything except the integration tests.
- Run the integration tests within the whole reactor, not with `-pl integration-tests` alone:
  otherwise the server modules come from the local Maven repository and some tests fail.
- `RealUserFileRoundTripTest` loads and saves again every `.user` file of a folder and reports the
  JSON paths that differ (never the values). Run it on a **copy** of your data before upgrading:
  ```bash
  mvn test -pl server/core -am -Dtest=RealUserFileRoundTripTest -DfailIfNoTests=false \
      -Dblynk.real.data.dir=/path/to/copy
  ```

## Use of AI

The work on this fork (everything after the upstream history, see [CHANGELOG.md](CHANGELOG.md))
was done with an AI coding assistant: **Claude** by Anthropic, used through
**[Claude Code](https://claude.com/claude-code)**. The original server code comes from the Blynk
team.

- **The author** set the goals and the requirements, made the decisions (what to keep and what to
  remove, security trade-offs, compatibility with the original app and the devices, admin panel
  features), runs the server for a real home automation setup, tested the changes with the apps,
  ESP8266 devices and Node-RED, and reviewed the results.
- **Claude** analysed the upstream code and its security, and wrote most of the changes: the Java
  and dependency updates, the removal of the cloud-only features, the security fixes, the new admin
  panel and its API, project assignments and share links, the tests, the documentation and the
  commit messages. It also ran the test suite and tried each change on test servers with copies
  of real data.

AI-written code can contain mistakes like any other code: bug reports are welcome.

## License and credits

TinkerBlink Server is released under the [GNU General Public License v3](license.txt), like the
server it comes from.

The original Blynk server was created by Dmitriy Dumanskiy and the Blynk team (Blynk Inc.); this
fork keeps their code and history. Thanks to all the contributors of the original project and of the legacy Blynk
libraries.
