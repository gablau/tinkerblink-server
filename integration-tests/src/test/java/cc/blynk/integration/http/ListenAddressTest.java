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

    private BaseServer httpServer;
    private BaseServer appServer;
    private Holder serversHolder;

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
    }

    @Test
    public void plainPortBoundToItsOwnAddress() throws Exception {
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
