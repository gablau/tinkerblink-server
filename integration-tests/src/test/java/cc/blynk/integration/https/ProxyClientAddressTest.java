package cc.blynk.integration.https;

import cc.blynk.integration.MyHostVerifier;
import cc.blynk.integration.SingleServerInstancePerTest;
import cc.blynk.integration.TestUtil;
import cc.blynk.integration.model.websocket.AppWebSocketClient;
import cc.blynk.integration.model.websocket.WebSocketClient;
import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.Profile;
import cc.blynk.server.core.protocol.model.messages.ResponseMessage;
import cc.blynk.server.servers.application.MobileAndHttpsServer;
import cc.blynk.server.servers.hardware.HardwareAndHttpAPIServer;
import cc.blynk.utils.AppNameUtil;
import io.netty.handler.codec.http.DefaultHttpHeaders;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import java.io.IOException;
import java.io.StringReader;
import java.util.Properties;

import static cc.blynk.integration.TestUtil.createDefaultHolder;
import static cc.blynk.integration.TestUtil.ok;
import static cc.blynk.server.core.protocol.enums.Response.NOT_ALLOWED;
import static cc.blynk.server.core.protocol.enums.Response.USER_NOT_AUTHENTICATED;
import static cc.blynk.utils.StringUtils.WEBSOCKETS_PATH;
import static cc.blynk.utils.StringUtils.WEBSOCKET_WEB_PATH;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * Behind nginx every connection comes from 127.0.0.1: the server takes the client address from
 * X-Real-IP, sent by the proxy. Here the test plays the proxy on loopback. The address must reach the
 * app and device logins over WebSocket (last login address, login limit) and the admin panel filter,
 * which is built with the default list of server.properties (loopback and private networks).
 *
 * Created by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class ProxyClientAddressTest extends SingleServerInstancePerTest {

    private static String defaultAdminIps;

    @BeforeClass
    //shadow parent method by purpose: the admin filter is built with the default list
    public static void init() throws Exception {
        defaultAdminIps = defaultServerProperty("allowed.administrator.ips");
        properties = TestUtil.testProperties();
        properties.setProperty("data.folder", TestUtil.getDataFolder());
        properties.setProperty("allowed.administrator.ips", defaultAdminIps);
        //false in the server.properties of the tests
        properties.setProperty("allow.store.ip", "true");
        holder = createDefaultHolder(properties, "no-db.properties");
        hardwareServer = new HardwareAndHttpAPIServer(holder).start();
        appServer = new MobileAndHttpsServer(holder).start();
    }

    //the value in the server.properties of the server jar, not in the one of the tests
    private static String defaultServerProperty(String key) throws IOException {
        Properties props = new Properties();
        props.load(new StringReader(TestUtil.serverJarProperties()));
        return props.getProperty(key);
    }

    private AppWebSocketClient appBehindProxy(String clientAddress) throws Exception {
        DefaultHttpHeaders headers = new DefaultHttpHeaders();
        headers.set("X-Real-IP", clientAddress);
        AppWebSocketClient app = new AppWebSocketClient("localhost", properties.getHttpsPort(),
                WEBSOCKET_WEB_PATH, headers);
        app.start();
        return app;
    }

    @Test
    public void appLoginOverWebSocketRecordsTheAddressOfTheClient() throws Exception {
        AppWebSocketClient app = appBehindProxy("203.0.113.7");
        app.login(getUserName(), "1");
        app.verifyResult(ok(1));
        app.stop();

        assertEquals("203.0.113.7", holder.userDao.getByName(getUserName(), AppNameUtil.BLYNK).lastLoggedIP);
    }

    //Node-RED and other devices over WebSocket on the HTTPS port, through nginx
    @Test
    public void deviceLoginOverWebSocketRecordsTheAddressOfTheClient() throws Exception {
        DefaultHttpHeaders headers = new DefaultHttpHeaders();
        headers.set("X-Real-IP", "203.0.113.9");
        WebSocketClient device = new WebSocketClient("localhost", properties.getHttpsPort(),
                WEBSOCKETS_PATH, true, headers);
        device.start();
        device.send("login " + clientPair.token);
        verify(device.responseMock, timeout(2000)).channelRead(any(), eq(ok(1)));
        //the answer to a ping comes after the login is complete
        device.send("ping");
        verify(device.responseMock, timeout(2000)).channelRead(any(), eq(ok(2)));
        device.stop();

        Profile profile = holder.userDao.getByName(getUserName(), AppNameUtil.BLYNK).profile;
        DashBoard dash = profile.getDashById(1);
        assertEquals("203.0.113.9", profile.getDeviceById(dash, 0).lastLoggedIP);
    }

    //the limit counts the failures of the client address, not of the proxy: other clients behind the
    //same nginx can still log in
    @Test
    public void loginLimitBlocksOnlyTheClientBehindTheProxy() throws Exception {
        holder.props.setProperty("login.attempts.max", "3");
        try {
            for (int i = 0; i < 3; i++) {
                AppWebSocketClient attacker = appBehindProxy("203.0.113.8");
                attacker.login(getUserName(), "wrong-pass");
                attacker.verifyResult(new ResponseMessage(1, USER_NOT_AUTHENTICATED));
                attacker.stop();
            }
            AppWebSocketClient attacker = appBehindProxy("203.0.113.8");
            attacker.login(getUserName(), "1");
            attacker.verifyResult(new ResponseMessage(1, NOT_ALLOWED));
            attacker.stop();

            AppWebSocketClient other = appBehindProxy("198.51.100.20");
            other.login(getUserName(), "1");
            other.verifyResult(ok(1));
            other.stop();
        } finally {
            holder.props.setProperty("login.attempts.max", "100000");
            holder.loginAttemptLimiter.clear();
        }
    }

    @Test
    public void defaultAdminListAcceptsOnlyLoopbackAndPrivateNetworks() throws Exception {
        assertNotNull(defaultAdminIps);
        assertEquals(200, adminPageStatus(null));
        for (String lan : new String[] {"192.168.1.20", "10.1.2.3", "172.16.0.1", "172.31.255.254"}) {
            assertEquals(lan, 200, adminPageStatus(lan));
        }
        for (String outside : new String[] {"203.0.113.7", "172.32.0.1", "8.8.8.8"}) {
            assertEquals(outside, -1, adminPageStatus(outside));
        }
    }

    //status of /admin for a client behind the proxy (null: the request comes from loopback itself),
    //-1 when the server closes the connection without answering
    private int adminPageStatus(String clientAddress) throws Exception {
        HttpGet get = new HttpGet(String.format("https://localhost:%s/admin", properties.getHttpsPort()));
        if (clientAddress != null) {
            get.setHeader("X-Real-IP", clientAddress);
        }
        try (CloseableHttpClient browser = HttpClients.custom()
                .setSSLSocketFactory(new SSLConnectionSocketFactory(TestUtil.initUnsecuredSSLContext(),
                        new MyHostVerifier()))
                .disableAutomaticRetries()
                .build();
             CloseableHttpResponse response = browser.execute(get)) {
            return response.getStatusLine().getStatusCode();
        } catch (IOException closed) {
            return -1;
        }
    }

}
