# Contributing

Bug reports, test reports and pull requests are welcome. Please open them on
[GitHub](https://github.com/gablau/tinkerblink-server).

## Reporting a bug

Please include:

* the server version: it is in the jar name (`server-0.52.0.jar`), in the first lines of the log
  and on the Status page of the admin panel;
* the output of `java -version` and the operating system (`uname -a` on Linux), or the Docker
  image if you use Docker;
* the client involved: original Blynk app (version), another app, hardware library (version and
  board) or Node-RED (`node-red-contrib-blynk-ws` version);
* what you were trying to do and the simplest steps to reproduce it;
* the relevant part of the log (`logs/server.log`) and of your configuration.

**Remove secrets first**: device tokens, password hashes, `admin.pass`, ntfy and mail credentials
and real email addresses must not appear in a public issue.

### Example

```
Server version: 0.52.0 (jar, behind nginx)

Context:
A webhook on V5 stopped firing after the update.

Steps to reproduce:
1. ...
2. ...

$ java -version
openjdk version "21.0.5" 2024-10-15 LTS

Operating system: Debian 12, x86_64
Client: Blynk app 2.27.34 (Android), library 0.6.1 on ESP8266
```

## Security issues

Don't describe a vulnerability in a public issue. Use GitHub's private reporting ("Report a
vulnerability" in the Security tab) or contact the maintainer through
[GitHub](https://github.com/gablau) and wait for a fix before disclosing it.

## Pull requests

* Keep the compatibility promises of this fork: the protocol, the `.user` file format and the
  login hash don't change; the original app 2.27.34, the hardware libraries and
  `node-red-contrib-blynk-ws` must keep working. A command of a removed feature still gets an
  answer.
* Build with JDK 21 and Maven 3.9 or newer. `mvn test` must pass: the tests that use the database
  need a PostgreSQL on port 55432 (see "Tests" in the [README](README.md)).
* The build runs Checkstyle (`checkstyle.xml`): lines up to 120 characters, files ending with a
  newline.
* One change per pull request, with tests; commit messages in English. Describe user-visible
  changes in [CHANGELOG.md](CHANGELOG.md).
