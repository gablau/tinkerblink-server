# Changelog

TinkerBlink Server continues the Blynk Legacy server after the end of the upstream project
(`blynkkk/blynk-server`, last commit June 2022, last release 0.41.17). Up to 0.50.0 it was
published as `gablau/blynk-server`.

The protocol, the `.user` file format and the login hash are unchanged: the original Blynk Legacy
app 2.27.34, hardware libraries (tested with 0.6.1 on ESP8266) and `node-red-contrib-blynk-ws` keep
working, and existing data folders load as they are. Commands that a removed feature used still
get an answer, so old clients don't break.

## 0.52.0 (2026-11-29)

A security release: the result of a review of the whole server. Registration from the app and
firmware updates through the server are removed.

### Added

- The admin panel shows the TinkerBlink icon on the login page, in the header and as the icon of
  the browser tab. `/favicon.ico` is the TinkerBlink icon too, instead of the Blynk logo.

### Changed

- The certificate of the SMTP server is checked. Before, any certificate presented by the
  configured host was accepted, so whoever could intercept the connection could read the SMTP
  password. An SMTP server with a self-signed certificate needs
  `mail.smtp.ssl.trust=<smtp host>` in `mail.properties`.
- One mail client for every SMTP provider: the sender is `mail.from` when set, otherwise
  `mail.smtp.username`. Before, `mail.from` was read only when the host was a SparkPost or Amazon
  SES one.
- The text of the mails is no longer written in the log at trace level: it may hold device tokens
  and password reset links.
- The default `server.properties` lists, commented out with their defaults, the other keys the
  server reads (`reporting.enable.db`, `store.minute.record.days`, `server.worker.threads`,
  `region`, `vendor.email`, …), and its comments no longer mention tweets.
- The page where a new password is chosen after a reset computes the password hash with the
  browser's Web Crypto API instead of loading CryptoJS 3.1.2 from cdnjs, so it loads nothing from
  other sites. It also refuses two different passwords and keeps the browser from saving the hash
  as the password. It needs HTTPS, as the links in the reset mails already use.
- `static/reset/site.css`, a 680 KB stylesheet of the old Blynk website that no page used, is no
  longer in the jar.
- The jar also has the native epoll transport for Linux ARM64: the linux/arm64 Docker image and a
  64-bit Raspberry Pi use it instead of NIO, as Linux x86_64 already did.

### Removed

- Registration from the app: `REGISTER` always answers `NOT_ALLOWED` and accounts are created
  from the admin panel. `allow.registration` and `hourly.registrations.limit` are gone, with the
  welcome mail and the "Registration from the app" line of the Status page of the panel.
- Firmware updates (OTA) through the server: the upload to `/admin/ota/start` and
  `/admin/ota/stop` answer 404, and the server no longer sends the `ota` command to the devices.
  At start the server deletes the firmware uploaded in the past (`static/ota/`): it was served to
  anyone and may hold Wi-Fi passwords and device tokens. The `deviceOtaInfo` field of the devices
  stays in the `.user` files.

### Security

- An app account could read any file the server can read, such as another user's `.user` file
  (password hash, device tokens) or `server.properties`: the clone code of
  `GET_PROJECT_BY_CLONE_CODE` became a file name without checks when the database is off. Only
  the codes the server generates are accepted now, and the file must be inside the `clone`
  folder. Also in the upstream server up to 0.41.17.
- A share token or a personal share link gave access to every project of the owner, not only
  the shared one: loading another project, its devices, values and charts, and sending commands
  to it with a link that has control. Commands for any other project are refused now
  (`NOT_ALLOWED`). Also in the upstream server up to 0.41.17 (share tokens).
- An admin panel session stayed valid, up to its 12 hours, after the administrator lost the
  rights, got a new password or was deleted. It ends now at the next request; the administrator
  logs in again.
- Deleting the account from the app (`DELETE_USER`) answers `NOT_ALLOWED`: accounts are deleted
  from the admin panel. Deleted from the app, an account left its device tokens working and its
  devices connected until the server restarted. Also in the upstream server up to 0.41.17.
- Without logging in, a client of the app port could announce a message of up to 4 GB and make
  the server buffer it, enough to fill the memory with a few connections. The length is checked
  before the body is read now: messages of the app may be up to twice `user.profile.max.size`
  (512 KB by default), longer ones close the connection. Also in the upstream server up to
  0.41.17.
- The log no longer contains share tokens (they were written at every new share token), device
  tokens (OTA requests, token mails at trace level) or the password hash of a refused
  registration. Messages of login, registration, sharing and password reset are written without
  their body at any level.
- With registration open, the app name and the email of a new account became part of file names
  without checks: an app name like `/../..` pointed the reporting folder of the user at the data
  folder, where the weekly cleanup could delete the `.user` files. Registration from the app is
  gone (see Removed), and emails with `/`, `\` or quotes are refused everywhere, the admin panel
  included. Also in the upstream server up to 0.41.17.
- `/{token}/email` and `/{token}/notify` of the HTTP API follow the limits of the firmware
  commands: one mail and one push per device every `notifications.frequency.user.quota.limit`
  seconds, the daily mail limit of the user, and a single valid recipient (the one of the Email
  widget first). Before, a device token was enough to send any number of mails to any number of
  addresses. Also in the upstream server up to 0.41.17.
- `POST /resetPassword` gives the same answer whether the account exists or not, and sends no
  new mail while a reset link of the same address is still valid (45 minutes): before, it told
  anyone which emails have an account and sent a mail at every request.
- The CSV exports of the graphs and the zips of the reports are downloaded without login from the
  link of their mail, and their names could be guessed (email, ids, date). The names end with 10
  random characters now, and the zips of the reports are deleted after
  `store.export.csv.report.days` like the exports (before, they were never deleted). Also in the
  upstream server up to 0.41.17.
- The url, headers and body of the Webhook widgets (often a bot token or an `Authorization`
  header) reached shared accesses, assigned projects, clones and `GET /{token}/project`; only the
  owner gets them now. `GET /{token}/project` no longer shows the push tokens of the Notification
  widget either. A cloned project arrives with its webhooks to configure again. Also in the
  upstream server up to 0.41.17.
- Webhooks have an HTTP client of their own that keeps no connection open: a connection opened by
  ntfy to a host of the LAN could be reused by a webhook to the same address, skipping the check
  that keeps webhooks away from the local network.
- Failed logins from IPv6 are counted by /64 prefix: a client usually has a whole /64 and could
  change address at every attempt.
- Clone codes (QR) of the projects work for 30 days: their files are deleted afterwards. Before,
  they were never deleted and an old QR kept working.
- At the first start the console shows the admin password only when it is generated, not the one
  written in `admin.pass` (the console ends up in the journal or in `docker logs`).
- The command-line client checks the certificate of the server in app mode; `-insecure` accepts
  any, for a test server with a self-signed one.
- `mail.properties` requires STARTTLS by default (`mail.smtp.starttls.required=true`): whoever was
  in the middle could remove it and read the SMTP password in clear. A relay without TLS in the
  LAN needs `mail.smtp.starttls.required=false`.

### Fixed

- Mails built from the templates (device token, template ID) no longer mix Windows and Unix line
  endings when the server runs on Windows.
- The password reset mail no longer has a stray `tokens.csv` attachment.
- With `store.minute.record.days=0` the minute files of the graphs are emptied; before, they
  were never truncated and every run of the weekly cleanup logged an error. A user folder with
  only hourly or daily files no longer logs an error either.
- App messages over WebSocket are read with the length of their frame: the old code used the
  capacity of the buffer and could fail on a frame with room left. Errors on a WebSocket of the
  app reach the handlers that log them and close the connection, instead of being ignored.
- The link in the password reset mail sent when the reset starts from the app (`/restore`) was
  always refused as an invalid request: the token of the app has 32 characters and the page
  wanted 64. Also in the upstream server up to 0.41.17.
- Behind a reverse proxy, devices connecting over WebSocket on the HTTPS port (Node-RED, for
  instance) record the address of the client as their last login address, as the apps already
  did, instead of the address of the proxy.

## 0.51.0 (2026-11-28)

First release with the TinkerBlink Server name and the first one with published Docker images.

### Added

- **Docker images** for linux/amd64 and linux/arm64, published with every release on Docker Hub
  (`gablau/tinkerblink-server`) and on GitHub Container Registry
  (`ghcr.io/gablau/tinkerblink-server`), tagged `<version>`, `<major>.<minor>` and `latest`.
  `docker-compose.yml` now runs the published image (`TINKERBLINK_VERSION`, default `latest`);
  `docker-compose.build.yml` builds it from the sources. docker/README.md has a quick start with
  `docker run`, without the repository.
- Docker memory: the container gets a limit (`TINKERBLINK_MEMORY`, default 512 MB) and Java takes 60%
  of it for the heap (`-XX:MaxRAMPercentage=60`), instead of a fixed `-Xmx256m`.
- `logs.console`: when `true` the main log also goes to the console. On by default in the Docker
  image, so `docker compose logs` shows it; off by default otherwise.

### Changed

- **Renamed to TinkerBlink Server**: repository `gablau/tinkerblink-server`, admin panel, startup
  messages and the `pom.xml` metadata. Protocol, data formats, Java packages, configuration
  properties and database names are unchanged.
- **Docker: names follow the rename.** Variables `BLYNK_*` become `TINKERBLINK_*`
  (`TINKERBLINK_HTTP_PORT`, `TINKERBLINK_DB_PASSWORD`...); Compose project, service and volumes
  are called `tinkerblink`; the server lives in `/opt/tinkerblink` and runs as user `tinkerblink`;
  the default database user is `tinkerblink`. To keep the data of a 0.50.0 Docker setup see
  "Coming from the 0.50.0 Docker files" in [docker/README.md](docker/README.md).
- **Smaller Docker image** (about 170 MB instead of 390 MB on amd64): Debian slim with a Java 21 runtime
  reduced with `jlink` to the modules the server uses, instead of the full Temurin JRE, and the
  jar stored once. The jar and the default configuration are owned by root, read-only for the server.
- **The main log file is now `logs/server.log`** (archived as `logs/archive/server.<date>.log.zip`)
  instead of `logs/blynk.log`: update fail2ban, logrotate or monitoring rules that read it.
- The mails sent by the server (device token, welcome, template ID) and the password reset page no
  longer carry the Blynk branding and links to the Blynk sites, which no longer exist.
- `/` on port 8080 (and on 9443 outside the local region) redirects to the project page instead of
  `www.blynk.cc`.
- The Windows start script is now `scripts/win/StartServer.cmd`.
- New defaults without the Blynk name: `admin.email=admin@example.com` (only used to create the
  first super admin, so existing installations are not affected) and `product.name=TinkerBlink`,
  the name used in the password reset mails (set `product.name=Blynk` to keep the old texts). The
  temporary folder used for CSV exports, and for the data when no data folder is given, is now
  `<tmp>/tinkerblink`. `ntfy.topic` keeps `blynk_{DASH_ID}`, so existing subscriptions keep working.
- The zip files of the CSV reports are named `<email>_report_<id>_<date>.zip` instead of
  `<email>_Blynk_<id>_<date>.zip`.

## 0.50.0 (2026-11-14)

Changes since upstream 0.41.17 / 0.41.18-SNAPSHOT.

### Requirements

- **Java 21** is required to build and to run the server (the jar no longer starts on Java 11).
- Maven 3.9 or newer to build; the build stops on older JDK or Maven versions.
- The admin panel is built with Node 24, which Maven downloads on the first build (Internet
  needed once). `-DskipUi` builds the jar without the panel.

### Added

- **New admin panel** at `/admin`, written in React + TypeScript and served from the jar. It
  replaces the old ng-admin panel and covers:
  - users: list, create, change password, grant or revoke admin rights, delete;
  - a user's projects and devices, with device tokens shown only on request, copied, regenerated
    or set to a chosen value;
  - project assignments and personal share links (see below);
  - devices online across all users, server status, read-only configuration with secrets masked.

  The panel talks to a new JSON API under `/admin/api`, documented in
  [docs/ADMIN-API.md](docs/ADMIN-API.md); a tour with screenshots is in
  [docs/ADMIN-PANEL.md](docs/ADMIN-PANEL.md). Every change made from the panel is written to the
  log.
- **Project assignments**: one or more projects of a user can be assigned to another user, who
  sees them in their own app next to their own projects. Each assignment allows either control of
  the devices or view only; projects can never be edited or have their history deleted this way.
  Works with the original app. Stored in `project_assignments.json` in the data folder; `.user`
  files are not touched.
- **Personal share links**: share links per person, each with its own name, token, permission
  (control or view only) and QR code in the original app's format. Each link can be revoked on its
  own, and that closes the apps connected with it. They work even when project sharing is off.
  Stored in `share_links.json`; the address written in the QR comes from `share.qr.host` and
  `share.qr.port`.
- **Push notifications through [ntfy](https://ntfy.sh)** (self-hosted or public), one topic per
  project. Configured with `ntfy.url`, `ntfy.token` or `ntfy.user` / `ntfy.password`,
  `ntfy.topic` (default `blynk_{DASH_ID}`), `ntfy.title` (default `{DASH_NAME}`) and
  `notification.offline.body`. Widget priority `normal` maps to ntfy priority 3 and `high` to 4.
- **30 new board types**: Arduino GIGA R1 WiFi, MKR WiFi 1010, Nano 33 IoT, Nano ESP32, Nano Every,
  Nano RP2040 Connect, UNO R4 Minima, UNO R4 WiFi, UNO WiFi Rev2; ESP32-C3, ESP32-C6 and ESP32-S3
  SuperMini; LOLIN C3 Mini, C3 Pico, D1 mini Lite, D1 mini Pro, D32, D32 Pro, S2 Mini, S2 Pico, S3,
  S3 Mini, S3 Mini Pro, S3 Pro; Raspberry Pi 3 A+/B+, 4 B/400, 5/500, Pico W, Pico 2 W and
  Zero/Zero W/Zero 2 W. Unknown board names are still stored as `Generic Board`.
- **Docker**: multi-stage `Dockerfile` (build with Maven + JDK 21, run on JRE 21 as a non-root
  user), `docker-compose.yml` without a database and `docker-compose.db.yml` that adds
  PostgreSQL 18. See [docker/README.md](docker/README.md).
- New configuration properties: `allow.registration`, `login.attempts.max`, `login.block.minutes`,
  `trusted.proxies`, `admin.session.hours`, `webhooks.allowed.hosts`, `reset.password.url`,
  `http.listen.address`, `http.cors.origins`, `tls.legacy.ciphers`, `tls.log.handshakes`,
  `share.qr.host`, `share.qr.port` and the `ntfy.*` properties above.
- `scripts/check-vulnerabilities.sh`: checks the libraries in the jar and the admin panel's npm
  packages against the OSV database.
- [docs/DEPLOY.md](docs/DEPLOY.md): how to move a running 0.41.17 server to this version and how to
  roll back. [docs/APP-CLIENT.md](docs/APP-CLIENT.md): what app developers need to know.
- The version is shown in the jar name, in the startup log and on the panel's status page.
- **Release binaries**: the server jar (`server-0.50.0.jar`, admin panel included) is attached to
  the GitHub release with its SHA-256 checksum (`server-0.50.0.jar.sha256`); check the download
  with `sha256sum -c server-0.50.0.jar.sha256`. To build them yourself, run
  `mvn clean package`, which puts the jar in `server/launcher/target/`.

### Changed

- Compiled for Java 21. Dependencies updated to current releases: Netty 4.2 (with the new I/O
  handler event loops), netty-tcnative, log4j2 (asynchronous loggers with disruptor 4, SLF4J 2
  routed to log4j2), Jackson, async-http-client 3 (built on Netty 4.2), PostgreSQL driver,
  HikariCP, Bouncy Castle (`jdk18on`), Angus Mail (`jakarta.mail`) instead of `javax.mail`, ZXing instead of QRGen (the
  jitpack repository is no longer needed), Mockito 5 and current Maven plugins.
- JPMS `module-info.java` descriptors removed: the server runs as a fat jar on the class path.
- Push notifications: one notification per project instead of one per registered phone; they no
  longer depend on push tokens sent by the app (only the Notification widget is needed), and
  logging out of the app doesn't stop them (the subscription lives in the ntfy app). Push tokens
  sent by the app are still accepted and stored.
- **App registration is closed by default** (`allow.registration=false`). Create users from the
  admin panel, or open registration temporarily.
- The admin panel only accepts loopback and private network addresses by default
  (`allowed.administrator.ips`), checked against the real client address also behind a proxy.
- Shared access (project share token): the device list no longer includes device tokens, and
  deleting the data history is refused.
- `ADD_PUSH_TOKEN` on an assigned project is accepted but not stored.
- Static files of older versions that are no longer in the jar are deleted from `static/` at
  startup (except `static/ota/`), so an old admin panel extracted by 0.41.17 doesn't stay online.
- `GET_SERVER` always answers with this server's host.
- Energy is unlimited: `GET_ENERGY` always returns 1000000 and nothing costs energy any more.
  The `energy` field stays in the `.user` file.
- The server exits with code 1 when startup fails (invalid certificate, port in use, bad
  configuration) instead of staying up without listening ports.
- At startup the log shows the address each port is bound to.

### Removed

Each removal keeps the related fields in the `.user` files readable.

- **MQTT hardware server** (port 8440, `hardware.mqtt.port`).
- **GCM/FCM push** (`gcm.properties`, which contained Blynk's FCM key): replaced by ntfy.
- **Twitter** notifications (`twitter4j.properties`). The firmware `tweet` command answers
  `NOT_ALLOWED`; the Twitter widget and the Eventor action are kept but do nothing.
- **SMS** notifications (`sms.properties`, launcher option `-smsConfig`). The firmware `sms`
  command answers `NOT_ALLOWED`; the SMS widget is kept.
- **Facebook login**: logins with app name `facebook` answer `NOT_ALLOWED`.
- **Energy purchases and redeem codes**: `ADD_ENERGY` and `REDEEM` answer `NOT_ALLOWED`.
- **App publishing** (exported apps, "faces", provisioning QR by email, project copies on
  registration, flashed tokens): the related commands answer `NOT_ALLOWED`. Read-only sharing,
  Wi-Fi provisioning tokens and project cloning by QR are kept.
- **Built-in Let's Encrypt client** (ACME challenges, automatic renewal, `contact.email`).
  Certificates it left in the working folder (`fullchain.crt`, `privkey.pem`) are still used,
  but no longer renewed; use a reverse proxy or set `server.ssl.cert` / `server.ssl.key`.
- **Multi-server support**: device redirects (`CONNECT_REDIRECT`), token forwarding between
  servers, user lookup on other servers, `force.port.80.for.redirect`.
- `restore.host`, replaced by `reset.password.url`.
- The old ng-admin panel (AngularJS 1.3, jQuery 2.2.2, Bootstrap 3, CryptoJS) and its APIs.
- Unused tables in the database schema (`redeem`, `purchase`, `flashed_tokens`,
  `forwarding_tokens`): new databases no longer have them; existing ones keep them, unused.
- Unused files: the old Docker files, `.travis.yml`, `apiary.apib`, the `tools` module, OWASP
  dependency-check (replaced by the OSV script), the empty `tcp-web-server` module, `build.sh`,
  old scripts and screenshots, an outdated WebSocket example and a stray SQL file that dropped the
  reporting tables.

### Security

- The admin password is no longer written to the log by the OTA upload, nor are configuration
  file contents (which held ntfy credentials) when edited from the panel.
- Failed logins are limited per client address on app login, sharing, admin panel and OTA upload
  (`login.attempts.max`, `login.block.minutes`). Behind a proxy the real address is taken from
  `X-Real-IP` / `X-Forwarded-For` only for addresses in `trusted.proxies`. Blocked addresses are
  logged as `Login blocked for <ip>`, a stable line for fail2ban.
- Admin sessions: `Secure; HttpOnly; SameSite=Strict` cookies, sessions that expire on the server
  (`admin.session.hours`, default 12) and a logout that really ends them. Changes require the
  `X-Requested-With` header (CSRF). Admin responses carry a strict Content-Security-Policy,
  `X-Frame-Options: DENY`, `X-Content-Type-Options: nosniff`, `Referrer-Policy: no-referrer` and,
  for the API, `Cache-Control: no-store`.
- Password hashes are compared in constant time.
- TLS: the cipher suite list is fixed in the code and ordered by server preference (TLS 1.3, then
  ECDHE with AES-GCM). The weak suites that ESP8266 devices need are still accepted
  (`tls.legacy.ciphers=true`); `tls.log.handshakes=true` logs which suite each client picks.
- The plain HTTP port (8080) can listen on its own address (`http.listen.address`), for example
  only on the LAN or on localhost, since device tokens travel in clear text there.
- Webhooks can no longer reach loopback, private, link-local, CGNAT or multicast addresses,
  checked on the resolved addresses; exceptions in `webhooks.allowed.hosts`.
- The HTTP client shared by webhooks and ntfy no longer keeps cookies: a cookie set by a webhook
  target was sent back with the later calls of every user to that host.
- Password reset links are built from `reset.password.url` with the email encoded (the old flow
  pointed to `blynk-cloud.com`, which no longer exists).
- Temporary `.bin` files in the data folder are read with a class filter; files with unexpected
  content are ignored and logged.
- Static file paths must stay inside their folder (path traversal check on the normalized path).
- CORS headers are sent only by the device HTTP API, as set by `http.cors.origins`.
- Removed dead code tied to security: an unreachable `/upload` handler and a mutual-TLS
  constructor that logged the key password.

### Fixed

- Admin panel forms failed when the browser added `;charset=UTF-8` to the form content type.
- The command-line client in app mode (`-mode app`) can log in again: it uses TLS, the app
  message framing and the password hash, like the app.
- Flaky tests: timestamp assertions compared as `float`, a daily report test scheduled before its
  data was ready, a QR code test image, a test server on a Windows-reserved port.
