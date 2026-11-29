package cc.blynk.integration.tcp;

import cc.blynk.integration.SingleServerInstancePerTest;
import cc.blynk.integration.TestUtil;
import cc.blynk.server.Holder;
import cc.blynk.server.core.BlockingIOProcessor;
import cc.blynk.server.core.model.serialization.JsonParser;
import cc.blynk.server.notifications.mail.MailWrapper;
import cc.blynk.server.notifications.push.NtfyWrapper;
import cc.blynk.server.servers.application.MobileAndHttpsServer;
import cc.blynk.server.servers.hardware.HardwareAndHttpAPIServer;
import com.fasterxml.jackson.databind.JsonNode;
import com.sun.net.httpserver.HttpServer;
import org.asynchttpclient.DefaultAsyncHttpClient;
import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.TimeUnit;

import static cc.blynk.integration.BaseTest.getRelativeDataFolder;
import static cc.blynk.integration.TestUtil.ok;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;

/**
 * Pushes through the real NtfyWrapper to a local HTTP server playing ntfy: what reaches ntfy when a
 * device sends a notification.
 *
 * Created by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class NtfyEndToEndTest extends SingleServerInstancePerTest {

    private static final BlockingQueue<String[]> RECEIVED = new ArrayBlockingQueue<>(10);
    private static HttpServer ntfy;
    private static DefaultAsyncHttpClient ntfyClient;

    @BeforeClass
    //shadow parent method by purpose: the holder gets a real NtfyWrapper
    public static void init() throws Exception {
        //a ntfy server in the LAN (loopback here): pushes are not webhooks, the filter does not apply
        ntfy = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        ntfy.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            RECEIVED.add(new String[] {exchange.getRequestMethod(),
                    exchange.getRequestHeaders().getFirst("Authorization"), body});
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        ntfy.start();

        properties = TestUtil.testProperties();
        properties.setProperty("data.folder", getRelativeDataFolder("/profiles"));
        properties.setProperty("webhooks.allowed.hosts", "");

        ntfyClient = new DefaultAsyncHttpClient();
        NtfyWrapper ntfyWrapper = new NtfyWrapper("http://127.0.0.1:" + ntfy.getAddress().getPort(),
                "tk_test_token", null, null, "blynk_{DASH_ID}", "{DASH_NAME}", "TinkerBlink", ntfyClient);
        holder = new Holder(properties, mock(MailWrapper.class), ntfyWrapper,
                new BlockingIOProcessor(2, 100), "no-db.properties");
        hardwareServer = new HardwareAndHttpAPIServer(holder).start();
        appServer = new MobileAndHttpsServer(holder).start();
    }

    //the base class resets the mocks: here the NtfyWrapper is the real one
    @Override
    public void resetBeforeTest() throws Exception {
        this.clientPair = initClientPair();
        reset(holder.mailWrapper);
    }

    @AfterClass
    public static void stopNtfy() throws Exception {
        ntfy.stop(0);
        ntfyClient.close();
    }

    @Test
    public void aPushOfTheDeviceReachesNtfy() throws Exception {
        RECEIVED.clear();
        clientPair.hardwareClient.send("push Yo {DEVICE_NAME}!");
        clientPair.hardwareClient.verifyResult(ok(1));

        String[] request = RECEIVED.poll(5, TimeUnit.SECONDS);
        assertNotNull("no request reached ntfy", request);
        assertEquals("POST", request[0]);
        assertEquals("Bearer tk_test_token", request[1]);
        JsonNode message = JsonParser.MAPPER.readTree(request[2]);
        assertEquals("blynk_1", message.get("topic").asText());
        assertEquals("My Dashboard", message.get("title").asText());
        assertEquals("Yo My Device!", message.get("message").asText());
        assertEquals(3, message.get("priority").asInt());
    }

}
