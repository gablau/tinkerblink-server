# TinkerBlink Server (Blynk Legacy compatible): build from source with Maven, run on the Java 21 JRE.
# See docker/README.md for usage (with or without PostgreSQL).

FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml checkstyle.xml ./
COPY server server
COPY client client
# only the pom: the module is part of the reactor but its tests are not built here
COPY integration-tests/pom.xml integration-tests/pom.xml
RUN mvn -B -q -DskipTests -pl server/launcher -am package

FROM eclipse-temurin:21-jre
RUN groupadd --system blynk \
    && useradd --system --gid blynk --home-dir /opt/blynk --shell /usr/sbin/nologin blynk \
    && mkdir -p /opt/blynk/config/override.d /data /logs
WORKDIR /opt/blynk
COPY --from=build /src/server/launcher/target/server-*.jar /opt/blynk/server.jar
COPY docker/config/server.properties /opt/blynk/config/server.properties
COPY docker/entrypoint.sh /opt/blynk/entrypoint.sh
# the server unpacks its static files next to the jar, so /opt/blynk must be writable
RUN chmod 755 /opt/blynk/entrypoint.sh && chown -R blynk:blynk /opt/blynk /data /logs
USER blynk

# 8080: hardware (plain TCP), HTTP API, WebSockets; 9443: app (TLS), HTTPS, admin panel
EXPOSE 8080 9443
VOLUME ["/data", "/logs"]
HEALTHCHECK --interval=30s --timeout=5s --start-period=60s \
    CMD bash -c '</dev/tcp/127.0.0.1/9443' || exit 1
ENTRYPOINT ["/opt/blynk/entrypoint.sh"]
