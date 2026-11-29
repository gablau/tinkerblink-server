package cc.blynk.integration.tcp;

import cc.blynk.integration.SingleServerInstancePerTest;
import cc.blynk.integration.TestUtil;
import cc.blynk.server.core.model.enums.PinType;
import cc.blynk.server.core.model.widgets.others.webhook.WebHook;
import cc.blynk.server.servers.application.MobileAndHttpsServer;
import cc.blynk.server.servers.hardware.HardwareAndHttpAPIServer;
import com.sun.net.httpserver.HttpServer;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import java.net.InetSocketAddress;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static cc.blynk.integration.BaseTest.getRelativeDataFolder;
import static cc.blynk.integration.TestUtil.createHolderWithIOMock;
import static cc.blynk.integration.TestUtil.hardware;
import static cc.blynk.integration.TestUtil.ok;
import static cc.blynk.server.core.model.widgets.others.webhook.SupportedWebhookMethod.GET;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * Webhooks may not reach the server itself or the local network, unless the host is in
 * webhooks.allowed.hosts: here only "localhost" is allowed, by name.
 *
 * Created by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class WebhookLocalNetworkTest extends SingleServerInstancePerTest {

    private static HttpServer target;

    @BeforeClass
    //shadow parent method by purpose: the allowed hosts are read when the holder is created
    public static void init() throws Exception {
        properties = TestUtil.testProperties();
        properties.setProperty("data.folder", getRelativeDataFolder("/profiles"));
        properties.setProperty("webhooks.allowed.hosts", "localhost");

        holder = createHolderWithIOMock(properties, "no-db.properties");
        hardwareServer = new HardwareAndHttpAPIServer(holder).start();
        appServer = new MobileAndHttpsServer(holder).start();

        target = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        target.start();
    }

    @AfterClass
    public static void stopTarget() {
        target.stop(0);
    }

    private static CountDownLatch serve(String path) {
        CountDownLatch requested = new CountDownLatch(1);
        target.createContext(path, exchange -> {
            byte[] body = "reached".getBytes();
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
            requested.countDown();
        });
        return requested;
    }

    private void webhookOnV123(String url) throws Exception {
        WebHook webHook = new WebHook();
        webHook.url = url;
        webHook.method = GET;
        webHook.pin = 123;
        webHook.pinType = PinType.VIRTUAL;
        webHook.width = 2;
        webHook.height = 1;
        clientPair.appClient.createWidget(1, webHook);
        clientPair.appClient.verifyResult(ok(1));
    }

    //127.0.0.1 is local and only the name "localhost" is allowed: the call never leaves the server
    @Test
    public void aLocalAddressNotAllowedIsNeverCalled() throws Exception {
        CountDownLatch requested = serve("/blocked");
        webhookOnV123("http://127.0.0.1:" + target.getAddress().getPort() + "/blocked");

        clientPair.hardwareClient.send("hardware vw 123 10");

        assertFalse(requested.await(1, TimeUnit.SECONDS));
        verify(clientPair.hardwareClient.responseMock, after(300).never())
                .channelRead(any(), eq(hardware(888, "vw 123 reached")));
        //the device keeps working
        clientPair.hardwareClient.send("ping");
        clientPair.hardwareClient.verifyResult(ok(2));
    }

    //the same server, called with the allowed name
    @Test
    public void anAllowedHostIsCalled() throws Exception {
        CountDownLatch requested = serve("/allowed");
        webhookOnV123("http://localhost:" + target.getAddress().getPort() + "/allowed");

        clientPair.hardwareClient.send("hardware vw 123 10");

        assertTrue(requested.await(5, TimeUnit.SECONDS));
        verify(clientPair.hardwareClient.responseMock, timeout(2000))
                .channelRead(any(), eq(hardware(888, "vw 123 reached")));
    }

}
