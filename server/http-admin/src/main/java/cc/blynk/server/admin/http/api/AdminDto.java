package cc.blynk.server.admin.http.api;

import java.util.List;

/**
 * JSON bodies of the admin API. Only what the panel shows: never password hashes,
 * device tokens only through their own endpoint.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public final class AdminDto {

    private AdminDto() {
    }

    public static final class SessionInfo {
        public final String email;

        SessionInfo(String email) {
            this.email = email;
        }
    }

    public static final class UserSummary {
        public final String email;
        public final String appName;
        public final String name;
        public final boolean isSuperAdmin;
        public final int projects;
        public final int devices;
        public final int devicesOnline;
        public final long lastLoggedAt;
        public final String lastLoggedIP;
        public final long lastModifiedTs;
        public final int appsConnected;

        UserSummary(String email, String appName, String name, boolean isSuperAdmin, int projects,
                    int devices, int devicesOnline, long lastLoggedAt, String lastLoggedIP,
                    long lastModifiedTs, int appsConnected) {
            this.email = email;
            this.appName = appName;
            this.name = name;
            this.isSuperAdmin = isSuperAdmin;
            this.projects = projects;
            this.devices = devices;
            this.devicesOnline = devicesOnline;
            this.lastLoggedAt = lastLoggedAt;
            this.lastLoggedIP = lastLoggedIP;
            this.lastModifiedTs = lastModifiedTs;
            this.appsConnected = appsConnected;
        }
    }

    public static final class ProjectInfo {
        public final int id;
        public final String name;
        public final long createdAt;
        public final long updatedAt;
        public final int widgets;
        public final boolean isShared;
        public final List<DeviceInfo> devices;

        ProjectInfo(int id, String name, long createdAt, long updatedAt, int widgets, boolean isShared,
                    List<DeviceInfo> devices) {
            this.id = id;
            this.name = name;
            this.createdAt = createdAt;
            this.updatedAt = updatedAt;
            this.widgets = widgets;
            this.isShared = isShared;
            this.devices = devices;
        }
    }

    public static final class DeviceInfo {
        public final String owner;
        public final int projectId;
        public final String projectName;
        public final int id;
        public final String name;
        public final String boardType;
        public final String connectionType;
        public final boolean online;
        public final long connectTime;
        public final long disconnectTime;
        public final long dataReceivedAt;
        public final String lastLoggedIP;
        public final String libraryVersion;
        public final String firmwareVersion;
        public final boolean hasToken;

        DeviceInfo(String owner, int projectId, String projectName, int id, String name, String boardType,
                   String connectionType, boolean online, long connectTime, long disconnectTime,
                   long dataReceivedAt, String lastLoggedIP, String libraryVersion, String firmwareVersion,
                   boolean hasToken) {
            this.owner = owner;
            this.projectId = projectId;
            this.projectName = projectName;
            this.id = id;
            this.name = name;
            this.boardType = boardType;
            this.connectionType = connectionType;
            this.online = online;
            this.connectTime = connectTime;
            this.disconnectTime = disconnectTime;
            this.dataReceivedAt = dataReceivedAt;
            this.lastLoggedIP = lastLoggedIP;
            this.libraryVersion = libraryVersion;
            this.firmwareVersion = firmwareVersion;
            this.hasToken = hasToken;
        }
    }

    public static final class DeviceToken {
        public final String token;

        DeviceToken(String token) {
            this.token = token;
        }
    }

    public static final class ServerStatus {
        public final String version;
        public final String javaVersion;
        public final long startedAt;
        public final long uptimeMillis;
        public final long memoryUsedBytes;
        public final long memoryMaxBytes;
        public final int users;
        public final int appsConnected;
        public final int devicesConnected;
        public final boolean nativeTls;
        public final boolean nativeTransport;
        public final boolean registrationAllowed;
        public final boolean pushConfigured;
        public final boolean databaseEnabled;

        ServerStatus(String version, String javaVersion, long startedAt, long uptimeMillis, long memoryUsedBytes,
                     long memoryMaxBytes, int users, int appsConnected, int devicesConnected, boolean nativeTls,
                     boolean nativeTransport, boolean registrationAllowed, boolean pushConfigured,
                     boolean databaseEnabled) {
            this.version = version;
            this.javaVersion = javaVersion;
            this.startedAt = startedAt;
            this.uptimeMillis = uptimeMillis;
            this.memoryUsedBytes = memoryUsedBytes;
            this.memoryMaxBytes = memoryMaxBytes;
            this.users = users;
            this.appsConnected = appsConnected;
            this.devicesConnected = devicesConnected;
            this.nativeTls = nativeTls;
            this.nativeTransport = nativeTransport;
            this.registrationAllowed = registrationAllowed;
            this.pushConfigured = pushConfigured;
            this.databaseEnabled = databaseEnabled;
        }
    }

    public static final class ConfigEntry {
        public final String name;
        public final String value;
        public final boolean masked;

        ConfigEntry(String name, String value, boolean masked) {
            this.name = name;
            this.value = value;
            this.masked = masked;
        }
    }

    public static final class AssignmentInfo {
        public final String viewer;
        public final String owner;
        public final int dashId;
        public final String projectName;
        public final boolean control;
        //false when the owner or the project no longer exist, or the id clashes with a project of the viewer
        public final boolean active;

        AssignmentInfo(String viewer, String owner, int dashId, String projectName, boolean control,
                       boolean active) {
            this.viewer = viewer;
            this.owner = owner;
            this.dashId = dashId;
            this.projectName = projectName;
            this.control = control;
            this.active = active;
        }
    }

    public static final class ShareLinkInfo {
        public final String token;
        public final String owner;
        public final int dashId;
        public final String projectName;
        public final String name;
        public final boolean control;
        public final long createdAt;
        //apps connected now with this link
        public final int connected;
        //text of the QR code, read by the app ("Login with QR")
        public final String url;

        ShareLinkInfo(String token, String owner, int dashId, String projectName, String name, boolean control,
                      long createdAt, int connected, String url) {
            this.token = token;
            this.owner = owner;
            this.dashId = dashId;
            this.projectName = projectName;
            this.name = name;
            this.control = control;
            this.createdAt = createdAt;
            this.connected = connected;
            this.url = url;
        }
    }

    //request bodies: filled by Jackson through the fields

    public static final class DeviceTokenRequest {
        public String token;
    }

    public static final class ShareLinkRequest {
        public String owner;
        public int dashId;
        public String name;
        public boolean control;
    }

    public static final class AssignmentRequest {
        public String viewer;
        public String owner;
        public int dashId;
        public boolean control;
    }

    public static final class CreateUserRequest {
        public String email;
        public String password;
        public String name;
        public boolean isSuperAdmin;
    }

    public static final class PasswordRequest {
        public String password;
    }

    public static final class SuperAdminRequest {
        public boolean isSuperAdmin;
    }

}
