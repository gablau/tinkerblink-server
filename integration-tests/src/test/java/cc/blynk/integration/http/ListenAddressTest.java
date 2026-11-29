package cc.blynk.integration.http;

import cc.blynk.integration.BaseTest;
import cc.blynk.server.Holder;
import cc.blynk.server.servers.BaseServer;
import cc.blynk.server.servers.application.MobileAndHttpsServer;
import cc.blynk.server.servers.hardware.HardwareAndHttpAPIServer;
import org.junit.After;
import org.junit.Test;

import java.net.InetSocketAddress;

import static cc.blynk.integration.TestUtil.createDefaultHolder;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/**
 * http.listen.address binds only the plain port; listen.address stays for the app port.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class ListenAddressTest extends BaseTest {

    //an HTTP port of its own: the other tests of the JVM use the usual one on 0.0.0.0 and leave
    //connections in TIME_WAIT on 127.0.0.1:<port>, and Windows then refuses to bind that address
    private static final int OWN_PORT_SHIFT = 50;

    private BaseServer httpServer;
    private BaseServer appServer;
    private Holder serversHolder;
    private String httpPort;
    private String httpsPort;

    @After
    public void shutdown() {
        if (httpServer != null) {
            httpServer.close().awaitUninterruptibly();
        }
        if (appServer != null) {
            appServer.close().awaitUninterruptibly();
        }
        if (serversHolder != null) {
            serversHolder.close();
        }
        properties.remove("http.listen.address");
        properties.remove("listen.address");
        if (httpPort != null) {
            properties.setProperty("http.port", httpPort);
        }
        if (httpsPort != null) {
            properties.setProperty("https.port", httpsPort);
        }
    }

    //listen.address binds the app port, and the plain port follows it when http.listen.address is
    //empty
    @Test
    public void bothPortsBoundToListenAddress() throws Exception {
        httpPort = properties.getProperty("http.port");
        httpsPort = properties.getProperty("https.port");
        properties.setProperty("http.port", String.valueOf(Integer.parseInt(httpPort) + OWN_PORT_SHIFT));
        properties.setProperty("https.port", String.valueOf(Integer.parseInt(httpsPort) + OWN_PORT_SHIFT));
        properties.setProperty("listen.address", "127.0.0.1");
        serversHolder = createDefaultHolder(properties, "no-db.properties");
        httpServer = new HardwareAndHttpAPIServer(serversHolder).start();
        appServer = new MobileAndHttpsServer(serversHolder).start();

        InetSocketAddress app = appServer.localAddress();
        assertEquals("127.0.0.1", app.getAddress().getHostAddress());
        assertEquals(properties.getHttpsPort(), app.getPort());
        assertEquals("127.0.0.1", httpServer.localAddress().getAddress().getHostAddress());
    }

    @Test
    public void plainPortBoundToItsOwnAddress() throws Exception {
        httpPort = properties.getProperty("http.port");
        properties.setProperty("http.port", String.valueOf(Integer.parseInt(httpPort) + OWN_PORT_SHIFT));
        properties.setProperty("http.listen.address", "127.0.0.1");
        serversHolder = createDefaultHolder(properties, "no-db.properties");
        httpServer = new HardwareAndHttpAPIServer(serversHolder).start();
        appServer = new MobileAndHttpsServer(serversHolder).start();

        InetSocketAddress http = httpServer.localAddress();
        assertEquals("127.0.0.1", http.getAddress().getHostAddress());
        assertEquals(properties.getHttpPort(), http.getPort());
        assertTrue(appServer.localAddress().getAddress().isAnyLocalAddress());
    }

}
