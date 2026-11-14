#!/bin/bash
# Known vulnerabilities (OSV, https://osv.dev) of the libraries packed in the server jar
# and of the npm packages of the admin panel (build tools included).
# Needs JDK 21 and Maven in the PATH (source setenv.sh) and Internet access.
# Exit code: 0 none, 1 some found, 2 error.
cd "$(dirname "$0")/.." || exit 2
# "compile" first: the modules of this project then come from the reactor, not from ~/.m2
mvn -B -q compile dependency:list -pl server/launcher -am -DincludeScope=runtime -DskipUi \
    -DoutputFile=target/runtime-dependencies.txt || exit 2
java scripts/OsvCheck.java server/launcher/target/runtime-dependencies.txt \
    server/http-admin/admin-ui/package-lock.json
