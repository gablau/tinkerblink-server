# Admin panel

The admin panel is served by the server itself at `https://<host>:9443/admin` (the path is set by
`admin.rootPath`). Only super admin accounts can log in, and by default only from loopback and
private network addresses (`allowed.administrator.ips`). The first super admin is created at the
first start: see "First start: the admin user" in the [README](../README.md).

The screenshots below come from a demo server with made-up users and projects. The JSON API used
by the panel is documented in [ADMIN-API.md](ADMIN-API.md).

## Users

![Users page](images/admin-users.png)

The list of all users of the app: projects owned and assigned, devices online, apps connected
now, last login from the app. **New user** creates an account with email and password (at least 8
characters): the user then logs in to the app with them. App registration is closed by default,
so this is the usual way to add people.

## User details

![User details](images/admin-user.png)

Clicking a user opens their page:

- **Change password**: the user's apps are disconnected and must log in again with the new
  password; shared access and assigned projects of other users are not affected.
- **Role and deletion**: make the user an administrator (they can open this panel) or a regular
  user, or delete the user. Deleting closes their apps and invalidates their device tokens and
  share links at once. You cannot delete yourself or remove your own admin role.
- **Assigned projects of other users**: projects of other users that this user sees in their app,
  next to their own, with **control** (buttons and commands work) or **view only** (values and
  charts). Projects can never be edited this way, and the data history can't be deleted.
- **Projects**: each project with its devices (board, connection, status, last contact, IP,
  library and firmware version). Device tokens are hidden until **Show**; **Regenerate** gives the
  device a new token (the firmware must be updated), **Set…** gives it a chosen token, for example
  to restore the one already flashed in a device.
- **Share links** (in each project): personal links for people without an account. Each link has
  a name, a permission (control or view only) and its own QR code, which the original app reads
  from the QR login option of its login screen. **Revoke** closes the apps connected with that
  link at once.

A user with an assigned project shows it in the same section, with its owner and permission:

![Assigned project](images/admin-user-assigned.png)

## Devices

![Devices page](images/admin-devices.png)

All devices of all users, with a search box (user, project, device, IP) and an "Online only"
filter.

## Status

![Status page](images/admin-status.png)

Server version, Java version, uptime and memory; users, apps and devices connected; whether the
native TLS provider is active (needed by ESP8266 boards that connect over TLS), registration,
ntfy push notifications and the database.

## Configuration

![Configuration page](images/admin-config.png)

The configuration values in use, read-only, with a search box. Passwords and tokens are masked.
To change a value, edit `server.properties` and restart the server.
