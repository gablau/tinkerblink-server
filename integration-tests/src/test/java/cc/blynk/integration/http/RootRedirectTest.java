package cc.blynk.integration.http;

import cc.blynk.integration.BaseTest;
import cc.blynk.integration.MyHostVerifier;
import cc.blynk.integration.TestUtil;
import cc.blynk.server.Holder;
import cc.blynk.server.servers.BaseServer;
import cc.blynk.server.servers.application.MobileAndHttpsServer;
import cc.blynk.server.servers.hardware.HardwareAndHttpAPIServer;
import cc.blynk.utils.properties.ServerProperties;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.junit.After;
import org.junit.Test;

import java.util.Map;

import static cc.blynk.integration.TestUtil.createDefaultHolder;
import static cc.blynk.utils.StringUtils.PROJECT_PAGE;
import static org.junit.Assert.assertEquals;

/**
 * What / answers on both ports: with region=local (the default) the HTTPS port opens the admin
 * panel, with any other region it sends to the project page, like the plain port always does.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class RootRedirectTest extends BaseTest {

    private Holder serversHolder;
    private BaseServer httpServer;
    private BaseServer appServer;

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
    }

    private void start(ServerProperties props) throws Exception {
        props.setProperty("data.folder", getDataFolder());
        serversHolder = createDefaultHolder(props, "no-db.properties");
        httpServer = new HardwareAndHttpAPIServer(serversHolder).start();
        appServer = new MobileAndHttpsServer(serversHolder).start();
    }

    @Test
    public void localRegionOpensTheAdminPanel() throws Exception {
        ServerProperties props = TestUtil.testProperties(Map.of("region", "local"));
        start(props);
        assertEquals("/admin", redirectOf("https://localhost:" + props.getHttpsPort() + "/"));
        assertEquals(PROJECT_PAGE, redirectOf("http://localhost:" + props.getHttpPort() + "/"));
    }

    @Test
    public void otherRegionsSendToTheProjectPage() throws Exception {
        //test-region in the server.properties of the tests
        start(properties);
        assertEquals(PROJECT_PAGE, redirectOf("https://localhost:" + properties.getHttpsPort() + "/"));
        assertEquals(PROJECT_PAGE, redirectOf("http://localhost:" + properties.getHttpPort() + "/"));
    }

    //Location of the 301 answer
    private static String redirectOf(String url) throws Exception {
        try (CloseableHttpClient client = HttpClients.custom()
                .setSSLSocketFactory(new SSLConnectionSocketFactory(TestUtil.initUnsecuredSSLContext(),
                        new MyHostVerifier()))
                .disableRedirectHandling()
                .build();
             CloseableHttpResponse response = client.execute(new HttpGet(url))) {
            assertEquals(url, 301, response.getStatusLine().getStatusCode());
            return response.getFirstHeader("Location").getValue();
        }
    }

}
