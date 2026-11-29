# TinkerBlink Server (Blynk Legacy compatible): build from source with Maven, run on a minimal Java 21
# runtime on Debian slim. See docker/README.md for usage (with or without PostgreSQL).

# the jar is the same on every platform: build it once, natively, also for multi-platform images
FROM --platform=$BUILDPLATFORM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml checkstyle.xml ./
COPY server server
# only the poms: the modules are part of the reactor but are not built here
COPY client/pom.xml client/pom.xml
COPY integration-tests/pom.xml integration-tests/pom.xml
RUN mvn -B -q -DskipTests -pl server/launcher -am package

# Java runtime with only the modules the server uses (jdeps on the jar, plus the ones loaded at run
# time: zipfs for the static files, EC and charsets for TLS and mail, DNS, JFR and management)
FROM eclipse-temurin:21-jdk AS jre
RUN jlink --add-modules java.base,java.desktop,java.logging,java.management,java.naming,java.rmi,\
java.scripting,java.security.jgss,java.security.sasl,java.sql,java.transaction.xa,java.xml,\
jdk.charsets,jdk.crypto.ec,jdk.jfr,jdk.management,jdk.naming.dns,jdk.unsupported,jdk.zipfs \
    --strip-debug --no-man-pages --no-header-files --compress=zip-6 --output /jre

# glibc base: the bundled OpenSSL (netty-tcnative) does not run on musl/Alpine
FROM debian:trixie-slim
ENV JAVA_HOME=/opt/java \
    PATH=/opt/java/bin:$PATH \
    LANG=C.UTF-8
COPY --from=jre /jre /opt/java
# the server unpacks its static files next to the jar and the entrypoint writes db.properties there,
# so /opt/tinkerblink must be writable; the jar, the defaults and the script stay owned by root
# (no chown after the COPY: it would store the 28 MB jar a second time in a new layer)
RUN groupadd --system tinkerblink \
    && useradd --system --gid tinkerblink --home-dir /opt/tinkerblink --shell /usr/sbin/nologin tinkerblink \
    && mkdir -p /opt/tinkerblink/config/override.d /data /logs \
    && chown tinkerblink:tinkerblink /opt/tinkerblink /data /logs
WORKDIR /opt/tinkerblink
COPY --from=build /src/server/launcher/target/server-*.jar /opt/tinkerblink/server.jar
COPY docker/config/server.properties /opt/tinkerblink/config/server.properties
COPY --chmod=755 docker/entrypoint.sh /opt/tinkerblink/entrypoint.sh
USER tinkerblink

# 8080: hardware (plain TCP), HTTP API, WebSockets; 9443: app (TLS), HTTPS, admin panel
EXPOSE 8080 9443
VOLUME ["/data", "/logs"]
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s \
    CMD bash -c '</dev/tcp/127.0.0.1/9443' || exit 1
ENTRYPOINT ["/opt/tinkerblink/entrypoint.sh"]
