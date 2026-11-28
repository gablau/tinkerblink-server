package cc.blynk.utils.properties;

import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;

/**
 * Created by Gabriele Lauricella, 2026.
 */
public class ResetPasswordUrlTest {

    @Test
    public void defaultsToThisServerOverHttps() {
        ServerProperties props = new ServerProperties(Map.of("server.host", "iot.local", "https.port", "9443"));
        assertEquals("https://iot.local:9443", props.getResetPasswordUrl());
    }

    @Test
    public void configuredUrlWithoutTrailingSlash() {
        ServerProperties props = new ServerProperties(Map.of("server.host", "iot.local",
                "reset.password.url", "https://iot.example.com/"));
        assertEquals("https://iot.example.com", props.getResetPasswordUrl());
    }

}
