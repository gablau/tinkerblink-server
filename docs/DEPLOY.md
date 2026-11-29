# Moving to production

How to replace a Blynk 0.41.17 server (Debian x86_64, behind nginx, no Postgres; `blynk.example.com`
in the examples) with TinkerBlink Server without losing data, keeping the option to roll back. For Docker see
[docker/README.md](../docker/README.md); steps 1, 3, 5, 7 and 8 apply there too.

The paths in the examples (`/opt/blynk`, `/var/lib/blynk`) are only indicative: use those of your
current server.

## 1. What changes from 0.41.17

- **Java 21 is required.** The new jar does not start on Java 11.
- **Data format unchanged**: the `.user` files stay readable by 0.41.17, so you can roll back
  (step 8).
- **No registration from the app**: the app can no longer create accounts (`allow.registration`
  is gone). Create them from the Users page of the admin panel.
- **Admin panel only from loopback and private networks**, stricter cookies and sessions.
- **Failed logins limited**: after 5 failures within 10 minutes the address is blocked for 10
  minutes.
- **Push notifications via ntfy** instead of GCM (`ntfy.*`, optional).
- **The main log is `logs/server.log`** instead of `logs/blynk.log`: update fail2ban, logrotate or
  monitoring rules that read it.
- Removed: Twitter, SMS, Facebook login, energy purchases, exported apps, MQTT, built-in Let's
  Encrypt, multi-server. The commands the original app still sends keep getting an answer.

Details: [CHANGELOG.md](../CHANGELOG.md).

## 2. Java 21 next to Java 11

There is no need to remove Java 11 or change the default `java`: the service uses the full path.
From Debian 13 on, `apt install openjdk-21-jre-headless` is enough; on Debian 11 and 12 use the
Adoptium (Temurin) repository:

```bash
apt install -y wget apt-transport-https gpg
wget -qO - https://packages.adoptium.net/artifactory/api/gpg/key/public \
    | gpg --dearmor > /etc/apt/trusted.gpg.d/adoptium.gpg
echo "deb https://packages.adoptium.net/artifactory/deb $(. /etc/os-release; echo $VERSION_CODENAME) main" \
    > /etc/apt/sources.list.d/adoptium.list
apt update && apt install -y temurin-21-jre
/usr/lib/jvm/temurin-21-jre-amd64/bin/java -version
```

TLS towards the devices uses the BoringSSL bundled in the jar, which works only on a 64-bit JVM:
no problem on x86_64.

## 3. Backup

With the old server stopped for a moment, or at least right after a profile save
(`profile.save.worker.period`, every minute by default):

```bash
tar czf blynk-backup-$(date +%F).tgz \
    /var/lib/blynk          `# data folder: .user, data/, *.bin` \
    /opt/blynk              `# 0.41.17 jar, server.properties, mail.properties, certificates`
```

The `.user` files contain the password hash, which is enough to log in: keep the backup as safe
as a password.

## 4. Configuration

The server reads `server.properties` from the jar folder (or from `-serverConfig`). Properties it
no longer knows (`hardware.mqtt.port`, `contact.email`, `force.port.80.for.redirect`, Twitter and
GCM keys) are ignored: you can leave them or remove them.

To check in the production file:

| Property | What to do |
|---|---|
| `restore.host` | replace with `reset.password.url=https://blynk.example.com` (links in the password reset mails; needs `mail.properties`) |
| `mail.properties` | nothing for an SMTP server with a valid certificate and STARTTLS (port 587) or SSL (port 465); the certificate is now checked, so a self-signed one needs `mail.smtp.ssl.trust=<smtp host>`, and a relay without TLS needs `mail.smtp.starttls.required=false` |
| `allowed.administrator.ips` | if the current file has `0.0.0.0/0,::/0`, remove it or allow only the LAN, for instance `127.0.0.1,192.168.1.0/24` |
| `trusted.proxies` | leave empty if nginx runs on the same machine (loopback is always trusted), otherwise the address of nginx |
| `http.listen.address` | LAN address of the server, to keep port 8080 (tokens in clear) off the Internet |
| `allow.registration`, `hourly.registrations.limit` | remove: the app can no longer register accounts, create them from the admin panel |
| `server.ssl.cert`, `server.ssl.key` | real certificate for port 9443 (for instance the Let's Encrypt one used by nginx) |
| `ntfy.url`, `ntfy.token` (or `ntfy.user` + `ntfy.password`) | optional: push notifications through your private ntfy server |
| `tls.log.handshakes` | `true` for the first days (see step 7) |
| `share.qr.host`, `share.qr.port` | host and port the apps use to reach the server from outside, written in the QR codes of the share links created in the admin panel: `blynk.example.com` and `9443` |

The other new properties have suitable defaults: `login.attempts.max`, `login.block.minutes`,
`admin.session.hours`, `webhooks.allowed.hosts`, `http.cors.origins`, `tls.legacy.ciphers`,
`notification.offline.body`, `ntfy.topic`, `ntfy.title`. They are described in the
`server.properties` inside the jar (`server/core/src/main/resources/server.properties`).

If the working folder contains `fullchain.crt` and `privkey.pem` from the old Let's Encrypt
client, they still take precedence over `server.ssl.*` (with a warning in the log), but nothing
renews them any more: better point `server.ssl.cert` and `server.ssl.key` to the files renewed by
certbot.

## 5. nginx

nginx must pass the real client address (for the login limit and for the admin panel filter) and
**must not forward `/admin`**: if it did so without `X-Real-IP`, the server would see every
request coming from 127.0.0.1 and treat it as local.

```nginx
location /admin { return 404; }

location / {
    proxy_pass https://127.0.0.1:9443;
    proxy_ssl_verify off;                     # certificate of port 9443 towards localhost
    proxy_http_version 1.1;
    proxy_set_header Upgrade $http_upgrade;   # WebSocket (/websockets for Node-RED, /dashws for apps)
    proxy_set_header Connection "upgrade";
    proxy_set_header Host $host;
    proxy_set_header X-Real-IP $remote_addr;
    proxy_read_timeout 1h;
}
```

Adapt it to your current configuration: what matters is `X-Real-IP` and the `/admin` block. Keep
`proxy_pass` pointing at the address, without an `upstream` block with `keepalive`: the server reads
the client address once per connection, and a connection that nginx reused for other clients would
keep the address of the first one.

**`proxy_set_header X-Real-IP $remote_addr;` is required**, in every `location` that reaches the
server. The server trusts the `X-Real-IP` and `X-Forwarded-For` headers of connections from
loopback (nginx on the same machine) and of `trusted.proxies`, and nginx passes the headers of the
client as they are unless it sets them itself. Without that line a client could send its own
`X-Real-IP` and choose the address the server sees: a new one at every attempt to get around the
login limit, or a private one if `/admin` were ever proxied. `X-Forwarded-For` alone is not
enough: the server reads `X-Real-IP` first. Check it after a login that goes through nginx (over
WebSocket: Node-RED, or an app on `/dashws`): the "last login" address of the user in the admin
panel must be the public address of the client, not 127.0.0.1. The original app connects to port
9443 directly and is not affected.

Any other process on the server machine is trusted as well: do not run untrusted services that
could connect to port 9443 from loopback on behalf of others.

Firewall: port 9443 stays open (original app and devices over TLS), port 8080 only from the LAN.

## 6. systemd service

Dedicated user, no privileges, write access only to the folders it needs. The jar is
`server/launcher/target/server-0.52.0.jar`, copied as `/opt/blynk/server.jar`. The jar folder must
be writable: at every start the server unpacks `static/` there (admin panel, favicon, password
reset pages) and deletes the static files of older versions, including the old 0.41.17 panel and
the firmware uploaded for the removed OTA updates (`static/ota/`): it was served to anyone.

```ini
# /etc/systemd/system/blynk.service
[Unit]
Description=TinkerBlink Server
After=network-online.target
Wants=network-online.target

[Service]
User=blynk
Group=blynk
WorkingDirectory=/opt/blynk
ExecStart=/usr/lib/jvm/temurin-21-jre-amd64/bin/java -Xmx256m \
    -jar /opt/blynk/server.jar -dataFolder /var/lib/blynk
Restart=on-failure
RestartSec=10
SuccessExitStatus=143
NoNewPrivileges=true
ProtectSystem=strict
ProtectHome=true
PrivateTmp=true
ReadWritePaths=/opt/blynk /var/lib/blynk

[Install]
WantedBy=multi-user.target
```

With `Restart=on-failure` a failed start (invalid certificate, port in use) is retried: the
server now exits with code 1 instead of staying up with no open ports.

`logs.folder` defaults to `./logs`, that is `/opt/blynk/logs`; exported CSV files go to the
temporary folder, private thanks to `PrivateTmp`.

## 7. Switch-over and checks

1. **Dry run** on the same machine, before the switch: a copy of the data folder, different
   ports (for instance `http.port=18080`, `https.port=19443`, `listen.address=127.0.0.1`), then
   the tests of the next item, pointing the app to those ports through an SSH tunnel.
2. **Switch**: stop the old service, start the new one, check the log:
   ```bash
   systemctl stop <old service> && systemctl start blynk
   grep -E "openSSL|listening at|ERROR" /opt/blynk/logs/server.log
   ```
   You should see `Using native openSSL provider.` and the two `listening at` lines with the
   expected addresses, and no `ERROR`.
3. **Tests**:
   - original app 2.27.34: login, all projects, a command to a device, read-only sharing;
   - new app: login, projects, ntfy notifications if configured;
   - an ESP8266 in clear on port 8080 and one over TLS on port 9443 connect and send data;
   - Node-RED (`wss` through nginx): the nodes switch to "connected";
   - admin panel: reachable from the LAN, not from outside (mobile network);
   - HTTP API from outside through nginx: `https://blynk.example.com/<token>/isHardwareConnected`.
4. **First days**: with `tls.log.handshakes=true` the log records the TLS version and suite of
   every client (`TLS handshake from ...`), so you know which devices still use `AES128-SHA`.
   Then set it back to `false`.

### fail2ban (optional)

The server itself blocks an address after too many failed logins, for `login.block.minutes`.
fail2ban can block it longer on the firewall. The lines of `server.log` carry only the time:

```ini
# /etc/fail2ban/filter.d/blynk.conf
[Definition]
datepattern = ^%%H:%%M:%%S
failregex = WARN\s*- Login blocked for <HOST> for

# /etc/fail2ban/jail.d/blynk.conf
[blynk]
enabled = true
filter = blynk
logpath = /opt/blynk/logs/server.log
port = 9443,443
maxretry = 1
bantime = 1d
```

## 8. Rolling back

```bash
systemctl stop blynk && systemctl start <old service>
```

0.41.17 reads the `.user` files written by the new server, including the changes made in the
meantime (the format has not changed). You do get back GCM notifications instead of ntfy, open
registration and the security issues fixed since (see the Security section of
[CHANGELOG.md](../CHANGELOG.md)). If in doubt about the data, start again from the backup of
step 3.
