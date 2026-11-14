# Admin panel API

JSON API used by the new admin panel (phase 5, see [PIANO.md](PIANO.md), in Italian). Code in
`server/http-admin/src/main/java/cc/blynk/server/admin/http/api/` (`AdminApiLogic.java` for the
endpoints, `AdminDto.java` for the JSON bodies); tests in `AdminApiTest` (integration) and
`AdminApiLogicTest`.

The old ng-admin panel and its APIs (`/admin/users`, `/admin/stats`, `/admin/config`,
`/admin/hardwareInfo`) were removed in version 0.50.0. Outside this API, only the panel login and
logout and the OTA endpoints (`/admin/ota/...`) remain.

## Where it answers

On the HTTPS port (`https.port`, default 9443), under the `admin.rootPath` prefix (default
`/admin`):

```
https://<host>:9443/admin/api/...
```

The same protections as the panel apply: it answers only to the addresses in
`allowed.administrator.ips` (default loopback and private networks; behind nginx the real client
address counts, see `trusted.proxies`). Other connections are closed without an answer.

## Authentication

1. **Login**: `POST /admin/login`, an `application/x-www-form-urlencoded` form with:
   - `email`: email of a user with `isSuperAdmin=true`;
   - `password`: not the plain password, but the same hash the app sends:
     `Base64( SHA-256( password + SHA-256( lowercase(email) ) ) )`, where the SHA-256 values are
     raw bytes (not hex) and the password is UTF-8.

   The answer is always a `301` redirect to `/admin`, with right or wrong credentials alike: the
   login succeeded if there is a `Set-Cookie: session=...` header. The cookie is
   `Secure; HttpOnly; SameSite=Strict` and lasts `admin.session.hours` hours (default 12), on the
   server too.
2. **API requests**: the browser sends the `session` cookie back by itself. Without a valid
   session every endpoint answers `401`.
3. **Logout**: `POST /admin/logout` invalidates the session on the server too.

Failed logins count towards the shared limit (`login.attempts.max` failures within
`login.block.minutes` minutes block the address).

Computing the hash in JavaScript (browser, Web Crypto):

```js
async function loginHash(email, password) {
  const enc = new TextEncoder();
  const emailHash = new Uint8Array(await crypto.subtle.digest('SHA-256', enc.encode(email.toLowerCase())));
  const pass = enc.encode(password);
  const data = new Uint8Array(pass.length + emailHash.length);
  data.set(pass);
  data.set(emailHash, pass.length);
  const hash = new Uint8Array(await crypto.subtle.digest('SHA-256', data));
  return btoa(String.fromCharCode(...hash));
}
```

## CSRF protection

Every request that changes something (`POST`, `PUT`, `DELETE`) must carry the header:

```
X-Requested-With: blynk-admin
```

Without it the answer is `403`. Another site cannot add a custom header without a CORS preflight
request, which the panel does not accept; on top of that the cookie is `SameSite=Strict`.

## Format

- JSON bodies in UTF-8: requests with `Content-Type: application/json`, answers with
  `application/json;charset=utf-8`.
- All fields of the answers are always present (including `false`, `0` and `null`), unlike in the
  `.user` files.
- Dates and durations in milliseconds (Unix epoch for dates); `0` means "never".
- Emails in the path must be encoded with `encodeURIComponent` (`@` → `%40`, `+` → `%2B`); the
  server converts them to lower case. An unencoded `+` is still read as `+`.
- The API works on the users of the Blynk app (`appName` = `Blynk`), the only ones left after the
  removal of exported apps.

### Errors

| Code | When | Body |
|---|---|---|
| 400 | invalid data or operation not allowed | English message to show to the user (`text/plain`) |
| 401 | not authenticated | `Not logged in.` |
| 403 | `X-Requested-With` missing | `Missing X-Requested-With header.` |
| 404 | user, project or device not found; unknown path | empty |
| 500 | unexpected error | text |

## Action log

Every change, and even just showing a token, writes a line to `blynk.log` with the administrator's
email, never with passwords or tokens:

```
Admin admin@example.com: created user luca@example.com.
Admin admin@example.com: changed the password of luca@example.com.
Admin admin@example.com: luca@example.com is now super admin.
Admin admin@example.com: deleted user luca@example.com.
Admin admin@example.com: shown the token of device 0 in project 1 of luca@example.com.
Admin admin@example.com: new token for device 0 in project 1 of luca@example.com.
Admin admin@example.com: chosen token for device 0 in project 1 of luca@example.com.
```

## Endpoints

Paths relative to `/admin/api`.

| Method | Path | Description |
|---|---|---|
| GET | `/session` | logged-in administrator |
| GET | `/users` | list of users |
| POST | `/users` | create a user |
| PUT | `/users/{email}/password` | change the password |
| PUT | `/users/{email}/superadmin` | grant or revoke admin rights |
| DELETE | `/users/{email}` | delete a user |
| GET | `/users/{email}/projects` | projects and devices of a user |
| GET | `/users/{email}/projects/{dashId}/devices/{deviceId}/token` | show a device token |
| POST | `/users/{email}/projects/{dashId}/devices/{deviceId}/token` | regenerate a device token |
| PUT | `/users/{email}/projects/{dashId}/devices/{deviceId}/token` | give the device a chosen token |
| GET | `/assignments` | projects assigned to other users |
| POST | `/assignments` | assign a project (or change the permission) |
| DELETE | `/assignments/{viewer}/{owner}/{dashId}` | revoke an assignment |
| GET | `/sharelinks` | personal share links |
| POST | `/sharelinks` | create a share link |
| DELETE | `/sharelinks/{token}` | revoke a share link |
| GET | `/sharelinks/{token}/qr` | PNG image of the link's QR code |
| GET | `/devices` | all devices of all users |
| GET | `/status` | server status |
| GET | `/config` | configuration, with secrets masked |

### GET /session

```json
{ "email": "admin@example.com" }
```

Lets the interface know who is logged in (and whether the session is still valid).

### GET /users

List sorted by email.

```json
[
  {
    "email": "luca@example.com",
    "appName": "Blynk",
    "name": "Luca",
    "isSuperAdmin": false,
    "projects": 2,
    "devices": 3,
    "devicesOnline": 1,
    "lastLoggedAt": 1791100000000,
    "lastLoggedIP": "192.168.1.30",
    "lastModifiedTs": 1791100500000,
    "appsConnected": 1
  }
]
```

| Field | Meaning |
|---|---|
| `name` | optional name, `null` if not set |
| `projects`, `devices`, `devicesOnline` | number of projects, of devices and of devices connected now |
| `lastLoggedAt`, `lastLoggedIP` | last login from the app (`0` and `null` if never) |
| `lastModifiedTs` | last change to the profile |
| `appsConnected` | owner's apps connected now (shared accesses excluded) |

### POST /users

```json
{ "email": "luca@example.com", "password": "a-password", "name": "Luca", "isSuperAdmin": false }
```

- `email` required: trimmed, converted to lower case, validated as in registration from the app
  (it needs a real domain: `user@test.local` is rejected).
- `password` required, at least 8 characters. It travels in plain text inside TLS; the server
  stores the same hash the app computes, so the user can log in from the app right away with this
  password.
- `name` and `isSuperAdmin` optional (default `null` and `false`).

Answer: the created user, in the `GET /users` format.

`400` errors: invalid email, password too short, user already exists.

It works with registration closed too (`allow.registration=false`): it is the intended way to
create accounts.

### PUT /users/{email}/password

```json
{ "password": "new-password" }
```

Sets the new password (at least 8 characters). The owner's connected apps are disconnected and
must log in again with the new password; shared accesses (sharing links) stay connected. Answer:
the user, in the `GET /users` format.

Errors: `400` password too short, `404` user not found.

### PUT /users/{email}/superadmin

```json
{ "isSuperAdmin": true }
```

A super admin can log in to the panel. Answer: the user, in the `GET /users` format.

Errors: `400` if the administrator tries to remove their own rights (nobody might be left to
restore them), `404` user not found.

### DELETE /users/{email}

Deletes the user:

- closes all their connections (apps, shared accesses, devices);
- invalidates at once the device and sharing tokens of their projects;
- moves the `.user` file to the `deleted/` folder of the data folder (recoverable by hand);
- deletes the data history on disk and, with the database enabled, their rows;
- revokes the share links of their projects;
- removes the assignments of their projects to other users (those users' apps reconnect) and the
  assignments of projects to them.

Answer:

```json
{ "email": "luca@example.com" }
```

Errors: `400` if the administrator tries to delete themselves, `404` user not found.

### GET /users/{email}/projects

```json
[
  {
    "id": 1,
    "name": "Irrigation",
    "createdAt": 1600000000000,
    "updatedAt": 1791000000000,
    "widgets": 24,
    "isShared": true,
    "devices": [
      {
        "owner": "luca@example.com",
        "projectId": 1,
        "projectName": "Irrigation",
        "id": 0,
        "name": "Garden ESP8266",
        "boardType": "ESP8266",
        "connectionType": "WI_FI",
        "online": true,
        "connectTime": 1791100000000,
        "disconnectTime": 1791090000000,
        "dataReceivedAt": 1791100400000,
        "lastLoggedIP": "192.168.1.40",
        "libraryVersion": "0.6.1",
        "firmwareVersion": "1.0.3",
        "hasToken": true
      }
    ]
  }
]
```

| Project field | Meaning |
|---|---|
| `widgets` | number of widgets |
| `isShared` | sharing enabled from the app (classic project token) |

| Device field | Meaning |
|---|---|
| `boardType` | board name as in the app (`null` if not set) |
| `connectionType` | `WI_FI`, `ETHERNET`, `USB`, `BLUETOOTH`, `BLE`, `GSM` or `null` |
| `online` | connected now |
| `connectTime`, `disconnectTime` | last connection and last disconnection |
| `dataReceivedAt` | last data received |
| `libraryVersion`, `firmwareVersion` | from the info message the device sends at login (`null` if it did not send it) |
| `hasToken` | the device has a token; the token can only be read with its own endpoint |

### GET /users/{email}/projects/{dashId}/devices/{deviceId}/token

```json
{ "token": "0123456789abcdef0123456789abcdef" }
```

Shows the device token (`null` if it has none). The action is logged. The interface should call it
only when the user explicitly asks to see or copy the token.

`404` error: user, project or device not found.

### POST /users/{email}/projects/{dashId}/devices/{deviceId}/token

No body. Generates a new token, like "Refresh token" in the app: the old one stops working at once
and the connected device is disconnected (it will reconnect only with firmware updated to the new
token).

```json
{ "token": "fedcba9876543210fedcba9876543210" }
```

`404` error: user, project or device not found.

### PUT /users/{email}/projects/{dashId}/devices/{deviceId}/token

```json
{ "token": "the-token-already-in-the-firmware" }
```

Gives the device a chosen token: for example the token already programmed into a device's
firmware, after the project was recreated, without reprogramming it. The old token stops working
and the connected device is disconnected. 8 to 64 characters among letters, digits, `-` and `_`.
Answer as for `POST` (the token). Errors: `400` invalid token or already used by another device,
`404` user, project or device not found. Replaces `/admin/users/token/assign` and `/token/force`
of the old panel.

### Projects assigned to other users

A project of one user (the owner) can be assigned to another user (the viewer): the viewer sees it
in their app, with their own login, together with their own projects. It works with the original
app unchanged. Assignments are stored in `project_assignments.json` in the data folder; the
`.user` files do not change (0.41.17 ignores the assignments).

What the viewer can do in the app:

| | View only | Control |
|---|---|---|
| see values, charts, history, device status | yes | yes |
| receive real-time updates | yes | yes |
| use buttons, sliders and the other commands to devices | no (`NOT_ALLOWED`) | yes |
| edit the project, widgets, devices, reports | no | no |
| delete the project or the history, see or regenerate tokens | no | no |

Notes for the app:

- the original app does not know the project is not its own: it still shows the edit button; if
  the viewer changes something, the server answers `NOT_ALLOWED` and the change stays only on the
  phone until the profile is loaded again;
- in the profile (`LOAD_PROFILE_GZIPPED`) assigned projects are written as for shared access (no
  token, status or IP of the devices) and also carry
  `"assigned": {"owner": "<email>", "control": true|false}`: the original app ignores it, a new
  app can use it to hide editing;
- activating an assigned project with control activates the owner's project (needed for commands
  to reach the devices); deactivating it changes nothing for the owner;
- every assignment, permission change or revocation disconnects the viewer's apps, which reconnect
  and reload the profile;
- if the owner deletes the project or their account, the assignments disappear and the viewers'
  apps are disconnected in the same way.

### GET /assignments

```json
[
  {
    "viewer": "luca@example.com",
    "owner": "mario@example.com",
    "dashId": 873636177,
    "projectName": "Irrigation",
    "control": false,
    "active": true
  }
]
```

`active` is `false` when the assignment has no effect: owner or project deleted, or the viewer has
a project of their own (or another assigned project) with the same id. The app identifies projects
only by id, so on a conflict the viewer's own project wins.

### POST /assignments

```json
{ "viewer": "luca@example.com", "owner": "mario@example.com", "dashId": 873636177, "control": false }
```

Creates the assignment or, if it already exists, changes its permission. Answer: the assignment in
the `GET /assignments` format.

`400` errors: user not found, viewer equal to the owner, project not found, id already used by a
project of the viewer or by another project assigned to them.

### DELETE /assignments/{viewer}/{owner}/{dashId}

Revokes the assignment. Answer `{ "email": "<viewer>" }`; `404` if it does not exist.

### Personal share links

A link gives a person without an account access to a project, with the QR code that the original
app reads from "QR login" (on the login screen). It is the usual shared access
(`SHARE_LOGIN owner-email token`), but every link has its own token and is revoked on its own:

- it has a name (who it is for) and a permission: `control` true (commands to devices, like
  sharing from the app) or false (view only: commands answer `NOT_ALLOWED`);
- it works even if sharing of the project is off in the app: the classic project token and the
  links are independent;
- revoking it closes at once the apps connected with that link; links disappear with the project
  or with the owner;
- like any shared access: no device tokens, no history deletion, no changes to the project;
- stored in `share_links.json` in the data folder; 0.41.17 ignores them.

The QR code contains:

```
blynk://token/projpriv/<token>?username=<owner>&server=<host>&port=<port>&dashId=<id>&dashTitle=<project name>
```

with host and port taken from `share.qr.host` and `share.qr.port` (when empty: `server.host` and
`https.port`): they must be the address the apps use to reach the server from outside.

### GET /sharelinks

```json
[
  {
    "token": "a1B2c3D4e5F6g7H8i9J0k1L2m3N4o5P6",
    "owner": "mario@example.com",
    "dashId": 873636177,
    "projectName": "Irrigation",
    "name": "Mum",
    "control": true,
    "createdAt": 1791100000000,
    "connected": 1,
    "url": "blynk://token/projpriv/a1B2c3D4e5F6g7H8i9J0k1L2m3N4o5P6?username=mario%40example.com&server=iot.example.com&port=9443&dashId=873636177&dashTitle=Irrigation"
  }
]
```

`connected` is the number of apps connected now with the link; `url` is the text of the QR code.

### POST /sharelinks

```json
{ "owner": "mario@example.com", "dashId": 873636177, "name": "Mum", "control": true }
```

Creates the link with a new token and answers in the `GET /sharelinks` format. `400` errors: user
or project not found, name empty or longer than 60 characters.

### DELETE /sharelinks/{token}

Revokes the link and disconnects the apps using it. Answer `{ "email": "<owner>" }`; `404` if it
does not exist.

### GET /sharelinks/{token}/qr

300×300 PNG image of the link's QR code (`image/png`); `404` if it does not exist.

### GET /devices

All devices of all users, in the device format of `GET /users/{email}/projects`, sorted by owner,
project and id. Used by the panel's devices page (`#/devices`).

### GET /status

```json
{
  "version": "0.50.0",
  "javaVersion": "21.0.12.1+1-LTS",
  "startedAt": 1791103225249,
  "uptimeMillis": 15067,
  "memoryUsedBytes": 72424128,
  "memoryMaxBytes": 268435456,
  "users": 2,
  "appsConnected": 1,
  "devicesConnected": 4,
  "nativeTls": true,
  "nativeTransport": true,
  "registrationAllowed": false,
  "pushConfigured": true,
  "databaseEnabled": false
}
```

| Field | Meaning |
|---|---|
| `memoryUsedBytes`, `memoryMaxBytes` | memory used by the JVM and maximum (`-Xmx`) |
| `appsConnected` | open app connections, shared accesses included |
| `devicesConnected` | open device connections |
| `nativeTls` | TLS with OpenSSL (BoringSSL): required for ESP8266 devices over TLS |
| `nativeTransport` | Linux epoll transport (`false` on Windows and macOS) |
| `registrationAllowed` | value of `allow.registration` |
| `pushConfigured` | `ntfy.url` is set |
| `databaseEnabled` | value of `enable.db` |

### GET /config

Effective server properties (`server.properties` from the jar plus the files and startup options),
sorted by name. Read only: the panel no longer changes the configuration.

```json
[
  { "name": "admin.pass", "value": "********", "masked": true },
  { "name": "allow.registration", "value": "false", "masked": false },
  { "name": "ntfy.token", "value": "", "masked": true }
]
```

Properties whose name is, or ends with a `.` or `_` followed by, `pass`, `password`, `secret`,
`token` or `apikey` are secret and shown as `********` (for example `admin.pass`,
`server.ssl.key.pass`, `ntfy.password`, `ntfy.token`). An empty secret stays empty, so you can see
that it is not set. `mail.properties` and `db.properties` are not shown.

## curl example

```bash
A=https://127.0.0.1:9443/admin
HASH=...   # login hash computed as above
curl -sk -c cookies.txt --data-urlencode email=admin@example.com --data-urlencode "password=$HASH" $A/login
curl -sk -b cookies.txt $A/api/users
curl -sk -b cookies.txt -X POST $A/api/users \
     -H 'X-Requested-With: blynk-admin' -H 'Content-Type: application/json' \
     -d '{"email":"luca@example.com","password":"a-password","name":"Luca"}'
```
