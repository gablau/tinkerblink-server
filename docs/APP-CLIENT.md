# The server as seen by the apps

What developers of an app for this server need to know (the TinkerBlink app, or any other
client): the differences from the original Blynk 0.41.17 server and the new features.
The binary protocol does not change: commands, message format and login hash are the usual ones,
and the original app 2.27.34 works unchanged. Response codes mentioned below:
`5` USER_NOT_AUTHENTICATED, `6` NOT_ALLOWED, `9` INVALID_TOKEN, `200` OK.

## Connection

| Port | Use |
|---|---|
| 9443 | apps (TLS over the binary protocol), HTTPS, WebSocket `/dashws` (app protocol) and `/websockets` (devices), admin panel `/admin` |
| 8080 | plain-text devices, HTTP API, device WebSocket `/websockets`: LAN only, the app does not use it |

- TLS 1.2 and 1.3; the server prefers ECDHE with AES-GCM. It also accepts older suites, which the
  ESP8266 devices need.
- Behind a reverse proxy (nginx) the apps can use port 443 with a real certificate: see
  [DEPLOY.md](DEPLOY.md).
- A test server needs a certificate the app accepts (see "Local test server").

## Accounts and login

- **No registration**: `REGISTER` always answers `6` NOT_ALLOWED. Accounts are created by the
  administrator from the admin panel. The app should show a clear message instead of a generic
  error.
- **Wrong password**: `5` USER_NOT_AUTHENTICATED, as always.
- **Too many failed logins**: after `login.attempts.max` failures (default 5) within
  `login.block.minutes` minutes (default 10) the IP address is blocked for the same time. While
  blocked, every login from that IP, even with the right password, answers `6` NOT_ALLOWED. This
  also applies to `SHARE_LOGIN`. The app must not retry automatically after a password error: it
  would lock itself out.
- **Facebook login**: no longer exists, answers `6` NOT_ALLOWED.
- **Password changed from the admin panel**: the server closes the connections of that user's apps
  (not those of shared accesses). On reconnection the old password gets `5`: the app should ask
  for the new password instead of silently retrying.
- **Deleted user**: connections are closed and the next login answers USER_NOT_REGISTERED (`3`).

## Push notifications

- GCM/Firebase is gone. Notifications (Notification widget, Eventor, timers, HTTP API `/notify`,
  device offline) go to a private **ntfy** server, one topic per project: by default
  `blynk_<project id>`, titled with the project name. The ntfy server URL, credentials and topic
  format are set by the administrator in `server.properties` (`ntfy.*`).
- `ADD_PUSH_TOKEN` is still accepted (the original app sends it), but the token is not used.

## Removed features and their answers

| Commands | Answer |
|---|---|
| `GET_ENERGY` | always `1000000`: energy is no longer checked or consumed |
| `REDEEM`, `ADD_ENERGY` (purchases) | `6` NOT_ALLOWED |
| exported apps: `CREATE_APP`, `UPDATE_APP`, `DELETE_APP`, `UPDATE_FACE`, `EMAIL_QR`, `GET_PROJECT_BY_TOKEN`, `ASSIGN_TOKEN` | `6` NOT_ALLOWED |
| `LOAD_PROFILE_GZIPPED` with the preview of a published app | `6` NOT_ALLOWED |
| `DELETE_USER` (delete the account from the app) | `6` NOT_ALLOWED: accounts are deleted from the admin panel |
| `GET_SERVER` | answers with this same server (no more multi-server) |

Twitter, SMS and MQTT were removed on the device side.

## Board types

Besides the boards of the original app, the server knows 30 newer ones used by the new app (for
example Arduino UNO R4 WiFi, Nano ESP32, ESP32-C3/C6/S3 SuperMini, LOLIN boards, Raspberry Pi
5/500 and Pico 2 W). A board name the server does not know is stored as `Generic Board`.

## Shared access (QR and `SHARE_LOGIN`)

Works as before, with two security restrictions:

- `GET_DEVICES` returns the devices **without tokens**: a token lets anyone control the device
  through the HTTP API without logging in;
- `DELETE_DEVICE_DATA` (history deletion) answers `6` NOT_ALLOWED.

Besides the classic project token (the one from `GET_SHARE_TOKEN`), `SHARE_LOGIN` accepts the
**personal share links** created from the admin panel. Their QR code uses the format of the
original app:

```
blynk://token/projpriv/<token>?username=<owner email>&server=<host>&port=<port>&dashId=<id>&dashTitle=<name>
```

(values encoded as `android.net.Uri` does, spaces as `%20`). The app does `SHARE_LOGIN` with
`username` and the token, then connects as for any shared access. Differences:

- a link can be **view only**: `HARDWARE` answers `6` NOT_ALLOWED;
- it works even with sharing of the project turned off;
- when the administrator revokes it the server closes the connection, and the next `SHARE_LOGIN`
  answers `6` NOT_ALLOWED: the app should say that the access is no longer valid instead of
  retrying.

## Assigned projects

The administrator can assign to a user (the viewer) one or more projects of other users.
The viewer sees them in their app, with their own login, together with their own projects. Panel
side details in [ADMIN-API.md](ADMIN-API.md).

### How to recognize them

In the profile (`LOAD_PROFILE_GZIPPED`, both without a body and with the project id) an assigned
project also carries:

```json
"assigned": { "owner": "mario@example.com", "control": true }
```

and is written as for shared access: devices without `token`, without status, IP, connection
times and hardware info; no `sharedToken`. The original app ignores `assigned`.
Device status is read with `GET_DEVICES` (there too without tokens) and with the
`HARDWARE_CONNECTED` and `DEVICE_OFFLINE` events.

### What the server does

| Command on the assigned project | `control: true` | `control: false` |
|---|---|---|
| `ACTIVATE_DASHBOARD` | activates the owner's project, then sends the values (`APP_SYNC`) | OK, then sends the values; the owner's project does not change |
| `DEACTIVATE_DASHBOARD` | OK, no effect for the owner | same as on the left |
| `APP_SYNC`, `GET_ENHANCED_GRAPH_DATA`, `GET_WIDGET`, `GET_DEVICES` (without tokens), `LOAD_PROFILE_GZIPPED <id>` | as for an own project | same as on the left |
| `HARDWARE` (widget commands) | reaches the devices, the other viewers and the owner's apps | `6` NOT_ALLOWED |
| `ADD_PUSH_TOKEN` | OK, nothing stored | same as on the left |
| any other command on the project: changing or deleting project, widgets, devices, tags, reports, settings; tokens and sharing; `DELETE_DEVICE_DATA`, `DELETE_ENHANCED_GRAPH_DATA`, `EXPORT_GRAPH_DATA`, `EMAIL` | `6` NOT_ALLOWED | `6` NOT_ALLOWED |

- The viewer receives in real time the device updates (`HARDWARE` with
  `<project id>-<device id>`), the commands from the other apps (`APP_SYNC`) and the
  `HARDWARE_CONNECTED` and `DEVICE_OFFLINE` events, only for the projects assigned to them.
- Commands to devices work only if the owner's project is active: with `control`, the viewer's
  `ACTIVATE_DASHBOARD` activates it.
- `CREATE_DASH` with the id of an assigned project answers `6`. Ids are random numbers, but the app
  should avoid generating one already present in the profile, assigned projects included.
- When the administrator assigns, changes the permission of or revokes a project, or the owner
  deletes it, the server **closes the connection** of the viewer's app. The app should reconnect
  and reload the profile, as after a network drop.

### What the new app should do

- Show projects with `assigned` as read only: no editing or deleting of the project, widgets and
  devices, no tokens, sharing or history deletion; possibly show the owner.
- With `control: false` show the command widgets disabled (or read only) and not send `HARDWARE`.
- Handle `6` NOT_ALLOWED on refused commands without leaving the interface in a state different
  from the server (for example by restoring the widget's previous value).

The original app knows nothing about this: it shows the edit button, and the changes are refused
by the server and stay only on the phone until the profile is loaded again.

## Local test server

Build and startup in the [README](../README.md#build), configuration in [DEPLOY.md](DEPLOY.md). To
connect an emulator:

- address of the PC as seen from the emulator: `10.0.2.2` (Android Studio), `10.0.3.2`
  (Genymotion); from a real phone the PC's LAN IP, with the server listening on that address
  (`listen.address`) and the port open in the firewall;
- certificate: the self-signed certificate generated by the server does not have the right names,
  so for testing use a certificate with SAN `localhost`, `10.0.2.2` and the PC's IP, signed by a
  local CA (`server.ssl.cert` / `server.ssl.key`). On the emulator install the CA certificate
  (Settings → Security → Install a certificate → CA certificate);
- by default Android does not let apps trust user-installed certificates: the new app needs a
  `network_security_config` that accepts them, at least in debug builds. The original app accepts
  any certificate.
