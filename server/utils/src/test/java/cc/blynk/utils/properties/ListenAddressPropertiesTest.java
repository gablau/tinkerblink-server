package cc.blynk.utils.properties;

import org.junit.Test;

import java.util.Map;

import static org.junit.Assert.assertEquals;

/**
 * Created by Gabriele Lauricella, 2026.
 */
public class ListenAddressPropertiesTest {

    @Test
    public void allInterfacesByDefault() {
        ServerProperties props = new ServerProperties(Map.of());
        assertEquals("", props.getListenAddress());
        assertEquals("", props.getHttpListenAddress());
    }

    @Test
    public void plainPortFollowsListenAddressWhenNotSet() {
        ServerProperties props = new ServerProperties(Map.of("listen.address", "192.168.1.20"));
        assertEquals("192.168.1.20", props.getHttpListenAddress());
    }

    @Test
    public void plainPortHasItsOwnAddress() {
        ServerProperties props = new ServerProperties(Map.of("http.listen.address", " 127.0.0.1 "));
        assertEquals("", props.getListenAddress());
        assertEquals("127.0.0.1", props.getHttpListenAddress());
    }

}
