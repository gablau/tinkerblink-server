package cc.blynk.core.http;

import io.netty.handler.codec.http.HttpResponse;

import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import static io.netty.handler.codec.http.HttpHeaderNames.ACCESS_CONTROL_ALLOW_ORIGIN;
import static io.netty.handler.codec.http.HttpHeaderNames.ORIGIN;
import static io.netty.handler.codec.http.HttpHeaderNames.VARY;

/**
 * CORS header of the HTTP API responses, from http.cors.origins:
 * "*" any site (the default, as the original server), empty no site,
 * otherwise a comma separated list of origins such as https://iot.example.com.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public final class HttpCors {

    private final boolean anyOrigin;
    private final Set<String> origins = new HashSet<>();

    public HttpCors(String originsProperty) {
        String value = originsProperty == null ? "*" : originsProperty;
        boolean any = false;
        for (String origin : value.split(",")) {
            String trimmed = origin.trim();
            if (trimmed.equals("*")) {
                any = true;
            } else if (!trimmed.isEmpty()) {
                origins.add(normalize(trimmed));
            }
        }
        this.anyOrigin = any;
    }

    public void apply(String requestOrigin, HttpResponse response) {
        if (anyOrigin) {
            response.headers().set(ACCESS_CONTROL_ALLOW_ORIGIN, "*");
            return;
        }
        if (origins.isEmpty()) {
            return;
        }
        //the answer depends on the Origin header: caches must keep it apart
        response.headers().add(VARY, ORIGIN);
        if (requestOrigin != null && origins.contains(normalize(requestOrigin))) {
            response.headers().set(ACCESS_CONTROL_ALLOW_ORIGIN, requestOrigin);
        }
    }

    private static String normalize(String origin) {
        String lower = origin.toLowerCase(Locale.ROOT);
        return lower.endsWith("/") ? lower.substring(0, lower.length() - 1) : lower;
    }

}
