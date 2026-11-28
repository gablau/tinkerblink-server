package cc.blynk.core.http.utils;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 07.07.16.
 * Modified by Gabriele Lauricella, 2026.
 */
public final class ContentTypeUtil {

    private ContentTypeUtil() {
    }

    public static String getContentType(String fileName) {
        if (fileName.endsWith(".ico")) {
            return "image/x-icon";
        }
        if (fileName.endsWith(".js")) {
            return "application/javascript";
        }
        if (fileName.endsWith(".css")) {
            return "text/css";
        }
        if (fileName.endsWith(".png")) {
            return "image/png";
        }
        //the TinkerBlink icon of the admin panel
        if (fileName.endsWith(".svg")) {
            return "image/svg+xml";
        }
        if (fileName.endsWith(".gz")) {
            return "application/x-gzip";
        }
        if (fileName.endsWith(".zip")) {
            return "application/zip";
        }
        if (fileName.endsWith(".bin")) {
            return "application/octet-stream";
        }

        return "text/html";
    }

}
