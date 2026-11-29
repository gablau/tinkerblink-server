# TinkerBlink Server: personal fork of the Blynk Legacy server

TinkerBlink Server (`gablau/tinkerblink-server`, published as `gablau/blynk-server` up to 0.50.0)
is a fork of the Blynk Legacy server (upstream `blynkkk/blynk-server` no longer exists, last
commit June 2022). The product name is TinkerBlink, like the app; "Blynk" stays only where it
describes compatibility or is part of the protocol, the data or the configuration (Java packages
`cc.blynk.*`, app name `Blynk` at login, `ntfy.topic=blynk_{DASH_ID}`, database names `blynk` and
`blynk_reporting`). Docker and build variables start with `TINKERBLINK_`. It runs the owner's home
automation: production runs 0.41.17 on its public host (`blynk.example.com` in the docs; Debian x86_64, behind nginx, no Postgres). A
security, Java and code cleanup upgrade is in progress: plan, decisions and status in
`docs-dev/PIANO.md` (Italian), to be read before working. What changed so far:
[CHANGELOG.md](CHANGELOG.md).

`docs-dev/` (`PIANO.md`, `SICUREZZA.md`) holds the owner's development notes: it is in
`.gitignore` and must never be committed, and the published docs must not link to it. Keep
updating those notes there, in Italian.

Related project: [TinkerBlink](https://github.com/gablau/tinkerblink), the new Expo app for this
server. Its `docs/protocol.md` describes the protocol as seen by the client; the decisions shared
with the app (for example notifications via ntfy) are in the owner's local notes.

Working language with the user: Italian. Code, code comments, documentation, admin panel texts
and commit messages: English (only the local notes in `docs-dev/` are in Italian).

## Constraints not to break

- **Protocol, `.user` file format and login hash don't change.** The original Blynk Legacy app
  2.27.34, the new app, the ESP8266 devices (library 0.6.1) and Node-RED
  (`node-red-contrib-blynk-ws`) must keep working.
- When a feature is removed, the commands the original app still sends (for example `ADD_PUSH`
  at login, `GET_ENERGY`) stay and answer OK.
- Profile fields no longer used stay readable: after every model change run the round-trip test
  on the real files (see "Tests").
- Device tokens, password hashes and URLs with credentials must never be printed or committed.
  The real `.user` files live outside the repo, in a private folder: always work on a copy.
- The version changes only when the user asks to prepare a release (0.50.0 released on 2026-11-14,
  0.51.0 on 2026-11-28, 0.52.0 on 2026-11-29).

## Working rules

- **Always ask before every commit**, showing the files and the proposed message.
- **Push to the remote only when the user asks.**
- Commit messages in English, without a `Co-Authored-By` line.
- Work on `master` (the modernization was merged there for 0.50.0); release tags are `v<version>`.
- One commit per step, with build and tests green; update `CHANGELOG.md` for user-visible changes.
- Java file headers: keep the original credit (`The Blynk Project.` / `Created by Dmitriy
  Dumanskiy.`) and add ` * Modified by Gabriele Lauricella, <year>.` to an upstream file the
  first time it changes; new files get ` * Created by Gabriele Lauricella, <year>.` in the class
  javadoc.

## Layout

```
pom.xml                    Maven parent (dependency versions), 0.52.0
server/
  utils/                   properties (*.properties), hashing, tokens, validators, data structures
  notifications/           email, push (ntfy: NtfyWrapper, configured with ntfy.* in
                           server.properties, one topic per project)
  core/                    model (User, Profile, DashBoard, widgets), DAOs, protocol, Holder,
                           optional DB (Postgres), reporting, workers
  http-core/               small HTTP framework on Netty (@Path, @GET…), static files, upload
  http-admin/              admin panel: React UI in admin-ui/, API /admin/api
                           (AdminApiLogic)
  http-api/                device HTTP API (/{token}/get, update, notify…), password reset,
                           WebSocket
  tcp-app-server/          app commands (handlers/main/logic/**) and sharing
  tcp-hardware-server/     device commands (tweet and sms answer NOT_ALLOWED)
  launcher/                ServerLauncher (main), the three Netty servers, periodic workers;
                           builds the fat jar server-<version>.jar
client/                    command-line client, used by the integration tests
integration-tests/         integration tests: start real servers on test ports
CHANGELOG.md               changes since upstream 0.41.17
docs-dev/                  local, not committed: PIANO.md (plan, decisions, status) and
                           SICUREZZA.md (security analysis S1–S33), in Italian
docs/DEPLOY.md             moving production from 0.41.17 and rolling back
docs/ADMIN-API.md          JSON API of the new admin panel (/admin/api)
docs/ADMIN-PANEL.md        tour of the admin panel; screenshots in docs/images/ (demo data only)
docs/APP-CLIENT.md         the server as seen by apps: differences, assigned projects, test server
Dockerfile, docker-compose*.yml, docker/   image and compose (with or without PostgreSQL),
                           instructions in docker/README.md
buildtools/                JDK 21 (Temurin 21.0.12), Maven 3.9.16, test Postgres 14.5;
                           JDK 11 and Maven 3.8.6 from 2022 are still there, unused
                           (excluded from git)
```

Default ports (`server/core/src/main/resources/server.properties`): **9443** app, HTTPS,
WebSocket and admin panel; **8080** plain HTTP API and hardware (MQTT removed). Separate listen
addresses: `listen.address` for 9443, `http.listen.address` for 8080 (LAN or localhost only:
device tokens travel in clear text).

Useful entry points:
- `server/core/.../server/Holder.java`: creates and wires all services.
- `server/launcher/.../servers/application/MobileAndHttpsServer.java` and
  `servers/hardware/HardwareAndHttpAPIServer.java`: Netty pipelines of ports 9443 and 8080.
- `server/core/.../core/protocol/enums/Command.java`: command codes.
- `server/core/.../core/model/serialization/JsonParser.java`: reading and writing `.user` files.

## Build

Use the JDK and Maven in `buildtools/` (Maven is not in the PATH). From Git Bash, in the root:

```bash
source setenv.sh                  # JDK 21 and Maven from buildtools/ in the shell PATH
mvn clean package -DskipTests     # ~45 s; jar in server/launcher/target/server-<version>.jar
```

- `pom.xml` compiles with `release 21`: JDK 21 is needed both to build and to run the jar (the
  JDK 11 in `buildtools/` is no longer enough). `maven-enforcer` stops the build with an older
  JDK or with Maven before 3.9.
- Known vulnerabilities in the jar's libraries: `scripts/check-vulnerabilities.sh` (OSV database,
  needs Internet; exit code 1 if it finds any).
- Logging: log4j2 with asynchronous loggers (disruptor 4); libraries using SLF4J 2 (HikariCP,
  async-http-client) go through `log4j-slf4j2-impl`.
- Checkstyle runs on every build (`checkstyle.xml`) and fails it: lines up to 120 characters,
  files ending with an LF newline.
- Start: `java -jar server-<version>.jar -dataFolder <folder>`.
- **Admin panel** (`server/http-admin/admin-ui/`, React + TypeScript + Vite, English texts):
  built by `mvn package`/`mvn test` with `frontend-maven-plugin` (Node 24 downloaded into
  `server/http-admin/target/node`, archive in `~/.m2`; Internet needed the first time) into
  `target/classes/static/panel`, served as `/static/panel/` and opened from `/admin`.
  - `-DskipUi` skips the panel build in Java-only loops (the jar is then without the panel);
  - UI development: `cd server/http-admin/admin-ui && npm install && npm run dev`, with a local
    server on 9443 (or `TINKERBLINK_SERVER=https://host:port`); `npm run build` also checks types;
  - no inline scripts or styles: admin pages have a strict Content-Security-Policy
    (`AdminSecurityHeadersHandler`); API documented in `docs/ADMIN-API.md`;
  - tests of the panel: Vitest + Testing Library in jsdom (`src/**/*.test.tsx`), against the fake API
    of `src/test/fakeApi.ts`; `npm test` in `admin-ui`, and `mvn test` runs them in the `test` phase
    (skipped with `-DskipUi` or `-DskipTests`);
  - the icon is `src/assets/tinkerblink.svg`, the same drawing as the app icon (dark variant).

## Docker

```bash
docker compose up -d                                                      # published image, no database
docker compose -f docker-compose.yml -f docker-compose.db.yml up -d       # with PostgreSQL (.env with the passwords)
docker compose -f docker-compose.yml -f docker-compose.build.yml up -d --build   # image built from these sources
```

- `docker-compose.yml` runs `gablau/tinkerblink-server:${TINKERBLINK_VERSION:-latest}`: to test
  local changes always add `-f docker-compose.build.yml`. Memory: `mem_limit`
  `TINKERBLINK_MEMORY` (512m) and `-XX:MaxRAMPercentage=60` (heap about 308 MB).

- Multi-stage image: Maven 3.9 + JDK 21 build; runtime `debian:trixie-slim` (glibc: netty-tcnative
  does not run on Alpine) with a `jlink` Java 21 reduced to the modules in the `Dockerfile` list;
  non-root user `tinkerblink`, server in `/opt/tinkerblink`, data in `/data`, logs in `/logs`.
  Adding a library that needs another JDK module means adding it to that list (check with `jdeps`
  on the unpacked jar). Configuration: `docker/config/server.properties` +
  `config/override.d/*.properties`; with `TINKERBLINK_DB_HOST` the entrypoint generates
  `db.properties` and enables the database.
- To try it without touching the real volumes: `-p <test project>`, ports with
  `TINKERBLINK_HTTP_PORT` / `TINKERBLINK_HTTPS_PORT`, and an override that mounts a copy of the
  `.user` files on `/data`; at the end `down -v`.
- Published images: `.github/workflows/docker.yml` builds linux/amd64 + linux/arm64 when a tag
  `v<version>` is pushed (or by hand for an existing tag) and pushes `gablau/tinkerblink-server`
  and `ghcr.io/gablau/tinkerblink-server` (`<version>`, `<major>.<minor>`, `latest`). Repository
  secrets `DOCKERHUB_USERNAME` and `DOCKERHUB_TOKEN`; actions pinned to commit SHAs (version in the
  comment), GitHub setting: only GitHub and `docker/*` actions allowed. The Maven stage runs on
  `$BUILDPLATFORM`, so arm64 only emulates the JRE stage. Local check of both platforms:
  `docker buildx build --platform linux/arm64 -t tinkerblink-test:arm64 --load .`
- Smoke test of the image: `bash scripts/docker-smoke.sh [image]` (without an image it builds one):
  start with epoll and OpenSSL (a module missing from the jlink list fails here), `/admin` 200, `/`
  301, `override.d` order, entrypoint errors and `db.properties` mode. The workflow runs it on the
  amd64 image before pushing anything. Works from Git Bash on Windows too.

## Tests

```bash
dbstart.cmd                       # test Postgres on 55432 (needed by the DB tests)
mvn test                          # ~1.5 min: 854 tests, 0 failed, 2 skipped, plus 47 of the admin panel (JDK 21, 2026-11-29)
mvn test -pl server/core -am -Dtest=TestName -DfailIfNoTests=false     # a single test
dbstop.cmd
```

- Fast loops while working (the full suite is still required before every commit). Times
  measured on 2026-10-03 with Maven 3.9.16 and JDK 21:
  - `mvn -o test -pl '!integration-tests'`: everything except integration tests, ~50 s
    (~2 min the first time after a full build);
  - `mvn -o test -pl <module> -am`: only the touched module and its dependencies, ~30–40 s
    for `server/core`;
  - `mvn -o -T 1C package -DskipTests`: parallel build, ~36 s instead of ~46 s;
  - `-o` skips the checks on remote repositories. Dropping `clean` doesn't save time (the fat
    jar is rebuilt anyway), but avoids redoing everything.
- **Don't run `integration-tests` alone with `-pl integration-tests`**: the server modules are
  then taken as jars from `~/.m2` instead of `target/classes` (the panel and the static files of
  the jars may be old). Run it inside the full reactor.
- **Integration tests run in parallel**: 6 JVMs (surefire forks, `-Dit.forks=N` to change it,
  max 8; `-Dit.forks=1` runs them one by one, ~4 min). Each test class stays in one JVM, so a
  long class is a bottleneck: `TimerTest` and `ReportingTest` were split for this
  (`TimerTestBase`, `ReportingTestBase`). What makes the forks independent:
  - test properties always come from `TestUtil.testProperties()`, never from
    `new ServerProperties(...)`: fork N shifts the ports by `(N-1)*100` (base 10443, 18080),
    and URLs in assertions use `properties.getHttpPort()` / `getHttpsPort()`, never fixed numbers;
  - every fork has its own `java.io.tmpdir` (`integration-tests/target/it-tmp/N`, created by
    antrun): data folders, CSV exports (`ReportingTruncateWorker` empties that folder) and
    native libraries don't collide;
  - only `CloneWorkFlowTest` uses the test Postgres.
- A local test server must not listen on the test ports (10443–10943, 18080–18580 with
  6 forks) while the suite runs, or the integration tests fail with `BindException`.
- The app cannot register accounts: the tests create their users on the server
  (`holder.userDao.add`, as `TestUtil.initAppAndHardPair` does); where a test used to register,
  a `ping` takes the message id of the registration. The test configuration
  (`integration-tests/src/test/resources/server.properties`) raises `login.attempts.max`: the
  tests try wrong passwords all the time. Tests that check login blocking change the
  `holder.props` properties on the fly and restore them in a `finally`.
- Rules against timing failures (each one fixed a test that failed now and then under load):
  - workers of the holder run through `SingleServerInstancePerTest`: `startTimerWorker()` (aligned
    to the second, see its comment) and `runEverySecond(...)`, stopped after each test; never a
    bare `Executors.newScheduledThreadPool(...)`: the holder is shared by the class and a worker
    left running fires the timers twice in the next test;
  - before `appClient.reset()` after a command that is followed by server pushes (activation: app
    syncs after the OK), call `appClient.waitForPendingMessages()`: the answer to a ping comes after
    all of them, so no late message is counted after the reset;
  - `never(...)` checks only the moment it runs: use it for messages that really must not come,
    never right after a request whose answer is just slow;
  - daily reports are scheduled at least 3 s ahead (`System.currentTimeMillis() + 3000`) and
    `nextReportAt` is compared with that time: with 1 s a slow answer moved them to the next day;
  - `ListenAddressTest` binds 127.0.0.1 on a port of its own: on Windows a specific address cannot
    be bound while connections of the other tests are in TIME_WAIT on it.
- Millisecond timestamp assertions must be written in `double`
  (`assertEquals((double) expected, actual, delta)`): with `long` and an integer delta JUnit picks
  the `float` overload, whose resolution at 1.8·10¹² is 131 s, and tests fail at random.
- The test Postgres (`buildtools/pgsql_data`, user and password `test`) is separate from the
  system Postgres on 5432: don't touch that one.
- **Round-trip of the real files**: `RealUserFileRoundTripTest` loads and re-saves every `.user`
  in the given folder and reports the JSON paths that differ, never the values. Skipped without
  the property.
  ```bash
  mvn test -pl server/core -am -Dtest=RealUserFileRoundTripTest -DfailIfNoTests=false \
      -Dblynk.real.data.dir=<folder with a COPY of the .user files>
  ```
- Tests write logs in the module folder (`server.log*`, older runs `blynk.log*`): don't commit them.

## Pitfalls of this environment (Windows + Git Bash)

- Don't edit sources with Python scripts via heredoc: in the past they wrote NUL bytes, mangled
  non-ASCII characters and turned LF files into CRLF. Use the file editing tools or `sed -i`,
  then check with `git diff --stat` (repo files are LF).
- `pg_ctl start` launched from the shell doesn't return while the server runs: start it in the
  background or with `dbstart.cmd`. `dbinit.cmd`, `dbstart.cmd` and `dbstop.cmd` are local helpers
  of this machine (absolute paths, `buildtools/`), excluded in `.git/info/exclude`; the Postgres
  log goes to `buildtools/pgsql.log`.
- The integration tests open and close many connections: the Windows TCP settings in the local
  `TcpSettings.reg` (ephemeral ports up to 65534, `TcpTimedWaitDelay` 30 s) are applied on this
  machine; on a new one, import it (as administrator) if the tests fail with `BindException`.
- Maven logs contain non-UTF-8 characters: `grep` needs `-a`.
- `npx vitest` / `npm test` started from a folder written with a lowercase drive letter (`c:\...`,
  as some tools pass it) load Vitest twice and every suite fails with "Vitest failed to find the
  current suite". A `cd` in Git Bash gives `C:` again; Maven is not affected.
- `grep -P` fails with the default locale ("supports only unibyte and UTF-8 locales"): prefix the
  command with `LC_ALL=C.UTF-8`.
- Windows reserves port ranges that change over time (Hyper-V/WinNAT): a test failing with
  `BindException: Address already in use` on a free port should be checked with
  `netsh interface ipv4 show excludedportrange protocol=tcp`. On 2026-10-03 the range
  19026–19125 forced moving a test port (on 2026-11-14 the reserved ranges included 28081–28580).
  If a fork port falls in a reserved range, change `PORT_OFFSET_PER_FORK` in `TestUtil`.
- Integration tests failing all together at startup with `Could not self-attach to current VM
  using external process` (Mockito): Windows has run out of commit memory, not free RAM (check
  `FreeVirtualMemory` in `Win32_OperatingSystem`). Each fork and its attach process is a JVM; with
  the Android emulator, Gradle or Docker running, use `-Dit.forks=3` (seen on 2026-11-28).
