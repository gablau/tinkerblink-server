#!/usr/bin/env bash
# Smoke test of the Docker image: starts it and checks what a broken image would get wrong.
#   scripts/docker-smoke.sh [image]     (default: builds tinkerblink-smoke:local from this folder)
# - the server starts with the native transport (epoll) and OpenSSL: a module missing from the jlink
#   runtime of the Dockerfile shows up here;
# - /admin answers 200 on the HTTPS port, / redirects on both ports, the admin API needs a session;
# - config/override.d: the later file wins;
# - entrypoint: TINKERBLINK_DB_HOST without TINKERBLINK_DB_USER stops the container with a message,
#   and the db.properties it writes is readable only by its owner.
# Needs docker and curl; containers and volumes are removed at the end. Exit code 0 when all is fine.
set -euo pipefail
#Git Bash on Windows rewrites arguments that look like paths (/opt/...): not for docker
export MSYS_NO_PATHCONV=1

IMAGE="${1:-}"
if [ -z "$IMAGE" ]; then
    IMAGE=tinkerblink-smoke:local
    docker build -q -t "$IMAGE" "$(dirname "$0")/.." > /dev/null
fi

RUN_ID="tinkerblink-smoke-$$"
WORK="$(mktemp -d)"
FAILED=0

cleanup() {
    docker rm -f "$RUN_ID-main" "$RUN_ID-override" "$RUN_ID-nouser" "$RUN_ID-db" > /dev/null 2>&1 || true
    docker volume rm "$RUN_ID-data" > /dev/null 2>&1 || true
    rm -rf "$WORK"
}
trap cleanup EXIT

check() {
    local what="$1" expected="$2" actual="$3"
    if [ "$expected" = "$actual" ]; then
        echo "ok   $what"
    else
        echo "FAIL $what: expected '$expected', got '$actual'"
        FAILED=1
    fi
}

wait_started() {
    local container="$1"
    for _ in $(seq 1 60); do
        if docker logs "$container" 2>&1 | grep -q "successfully started"; then
            return 0
        fi
        if [ "$(docker inspect -f '{{.State.Running}}' "$container" 2>/dev/null)" != "true" ]; then
            break
        fi
        sleep 1
    done
    echo "FAIL $container did not start:"
    docker logs "$container" 2>&1 | tail -20
    exit 1
}

host_port() {
    docker port "$1" "$2" | head -1 | sed 's/.*://'
}

http_code() {
    curl -sk -o /dev/null -w '%{http_code}' --max-time 10 "$1"
}

echo "== $IMAGE: start"
docker volume create "$RUN_ID-data" > /dev/null
docker run -d --name "$RUN_ID-main" -v "$RUN_ID-data:/data" \
    -p 127.0.0.1::9443 -p 127.0.0.1::8080 "$IMAGE" > /dev/null
wait_started "$RUN_ID-main"
HTTPS="$(host_port "$RUN_ID-main" 9443)"
HTTP="$(host_port "$RUN_ID-main" 8080)"
LOGS="$(docker logs "$RUN_ID-main" 2>&1)"
check "native transport (epoll)" yes "$(echo "$LOGS" | grep -q 'Using native epoll transport' && echo yes || echo no)"
check "native OpenSSL" yes "$(echo "$LOGS" | grep -q 'Using native openSSL provider' && echo yes || echo no)"
check "admin panel on the HTTPS port" 200 "$(http_code "https://127.0.0.1:$HTTPS/admin")"
check "admin API without session" 401 "$(http_code "https://127.0.0.1:$HTTPS/admin/api/session")"
check "redirect of / on the HTTPS port" 301 "$(http_code "https://127.0.0.1:$HTTPS/")"
check "redirect of / on the HTTP port" 301 "$(http_code "http://127.0.0.1:$HTTP/")"

echo "== override.d: the later file wins"
mkdir -p "$WORK/override.d"
printf 'http.port=8081\n' > "$WORK/override.d/10-first.properties"
printf 'http.port=8082\n' > "$WORK/override.d/20-second.properties"
chmod -R a+rX "$WORK"
#copied into the container as a tar stream, not mounted: works with Docker Desktop on Windows too
docker create --name "$RUN_ID-override" -p 127.0.0.1::8082 "$IMAGE" > /dev/null
tar -C "$WORK" -cf - override.d | docker cp - "$RUN_ID-override:/opt/tinkerblink/config/"
docker start "$RUN_ID-override" > /dev/null
wait_started "$RUN_ID-override"
check "HTTP port from the last override file" 301 \
    "$(http_code "http://127.0.0.1:$(host_port "$RUN_ID-override" 8082)/")"

echo "== entrypoint: database settings"
docker run --name "$RUN_ID-nouser" -e TINKERBLINK_DB_HOST=db.example.com "$IMAGE" > /dev/null 2>&1 || true
check "TINKERBLINK_DB_HOST without user: stopped" yes \
    "$([ "$(docker inspect -f '{{.State.ExitCode}}' "$RUN_ID-nouser")" != 0 ] && echo yes || echo no)"
check "TINKERBLINK_DB_HOST without user: message" yes \
    "$(docker logs "$RUN_ID-nouser" 2>&1 | grep -q 'TINKERBLINK_DB_USER is required' && echo yes || echo no)"
docker run -d --name "$RUN_ID-db" -e TINKERBLINK_DB_HOST=127.0.0.1 -e TINKERBLINK_DB_USER=smoke \
    -e TINKERBLINK_DB_PASSWORD=smoke-test "$IMAGE" > /dev/null
sleep 3
check "db.properties readable only by its owner" 600 \
    "$(docker exec "$RUN_ID-db" stat -c '%a' /opt/tinkerblink/db.properties 2>/dev/null || echo missing)"

if [ "$FAILED" -ne 0 ]; then
    echo "Smoke test FAILED"
    exit 1
fi
echo "Smoke test passed"
