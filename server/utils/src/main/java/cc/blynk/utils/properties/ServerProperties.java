package cc.blynk.utils.properties;

import cc.blynk.utils.AppNameUtil;
import cc.blynk.utils.IPUtils;
import cc.blynk.utils.JarUtil;

import java.nio.file.Paths;
import java.util.Map;

/**
 * Java properties class wrapper.
 * Loads properties file from class path. After that loads properties
 * from dir where jar file is. On every stage properties override previous.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 2/12/2015.
 * Modified by Gabriele Lauricella, 2026.
 */
public class ServerProperties extends BaseProperties {

    public static final String SERVER_PROPERTIES_FILENAME = "server.properties";

    private static final String STATIC_FILES_FOLDER = "static";

    //this is reusable properties so we want to fetch them only once
    public final boolean isUnpacked;
    public final String vendorEmail;
    public final String productName;
    public final String region;
    public final String host;

    public ServerProperties(Map<String, String> cmdProperties, String serverConfig) {
        super(cmdProperties, serverConfig);
        this.isUnpacked = JarUtil.unpackStaticFiles(jarPath, STATIC_FILES_FOLDER);
        this.vendorEmail = getVendorEmail();
        this.productName = getProductName();
        this.region = getRegion();
        this.host = getServerHost();
    }

    public ServerProperties(Map<String, String> cmdProperties) {
        this(cmdProperties, SERVER_PROPERTIES_FILENAME);
    }

    public boolean isLocalRegion() {
        return region.equals("local");
    }

    private String getProductName() {
        return getProperty("product.name", AppNameUtil.BLYNK);
    }

    private String getVendorEmail() {
        return getProperty("vendor.email");
    }

    private String getRegion() {
        return getProperty("region", "local");
    }

    //new users can register from the app only when allow.registration=true (default false)
    public boolean isRegistrationAllowed() {
        return getBoolProperty("allow.registration");
    }

    public String getNtfyUrl() {
        return getProperty("ntfy.url");
    }

    public String getNtfyToken() {
        return getProperty("ntfy.token");
    }

    public String getNtfyUser() {
        return getProperty("ntfy.user");
    }

    public String getNtfyPassword() {
        return getProperty("ntfy.password");
    }

    public String getNtfyTopic() {
        return getProperty("ntfy.topic", "blynk_" + Placeholders.DASH_ID);
    }

    public String getNtfyTitle() {
        return getProperty("ntfy.title", Placeholders.DASH_NAME);
    }

    public String getOfflineNotificationBody() {
        return getProperty("notification.offline.body", "Your " + Placeholders.DEVICE_NAME + " went offline.");
    }

    public String getDataFolder() {
        return getProperty("data.folder");
    }

    public String getReportingFolder() {
        return Paths.get(getDataFolder(), "data").toString();
    }

    public int getHttpPort() {
        return getIntProperty("http.port");
    }

    public int getHttpsPort() {
        return getIntProperty("https.port");
    }

    //address of the https/app port; empty means all interfaces
    public String getListenAddress() {
        String address = getProperty("listen.address");
        return address == null ? "" : address.trim();
    }

    //address of the plain http/hardware port; empty means the same as listen.address
    public String getHttpListenAddress() {
        String address = getProperty("http.listen.address");
        if (address == null || address.isBlank()) {
            return getListenAddress();
        }
        return address.trim();
    }

    private String getServerHost() {
        String host = getHostProperty();
        if (host == null || host.isEmpty()) {
            var netInterface = getProperty("net.interface", "eth");
            return IPUtils.resolveHostIP(netInterface);
        } else {
            return host;
        }
    }

    //base url of the links in the reset password mails (/restore, /landing), without the trailing slash
    public String getResetPasswordUrl() {
        String url = getProperty("reset.password.url");
        if (url == null || url.isBlank()) {
            return "https://" + host + ":" + getProperty("https.port");
        }
        return url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    //address and port the apps use to reach this server, written in the QR of the share links
    public String getShareQrHost() {
        String value = getProperty("share.qr.host");
        return value == null || value.isBlank() ? host : value.trim();
    }

    public int getShareQrPort() {
        String value = getProperty("share.qr.port");
        return value == null || value.isBlank() ? getHttpsPort() : Integer.parseInt(value.trim());
    }

    private String getHostProperty() {
        return getProperty("server.host");
    }

    public String getAdminUrl(String host) {
        String httpsPort = getHttpsPortOrBlankIfDefaultAsString();
        return "https://" + host + httpsPort + getAdminRootPath();
    }

    public boolean isDBEnabled() {
        return getBoolProperty("enable.db");
    }

    public boolean isReportingDBEnabled() {
        return getBoolProperty("reporting.enable.db");
    }

    private String getHttpsPortOrBlankIfDefaultAsString() {
        if (force80Port()) {
            //means default port 443 is used, so no need to attach it
            return "";
        }
        String httpsPort = getProperty("https.port");
        if (httpsPort == null || httpsPort.equals("443")) {
            return "";
        }
        return ":" + httpsPort;
    }

    private boolean force80Port() {
        return getBoolProperty("force.port.80.for.csv");
    }

    public String getHttpsPortAsString() {
        return force80Port() ? "443" : getProperty("https.port");
    }

    public boolean getAllowStoreIp() {
        return getBoolProperty("allow.store.ip");
    }

    public boolean isRawDBEnabled() {
        return getBoolProperty("enable.raw.db.data.store");
    }
}
