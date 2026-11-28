package cc.blynk.server.notifications.push;

import cc.blynk.server.notifications.push.enums.Priority;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.asynchttpclient.DefaultAsyncHttpClient;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;

/**
 * Sends pushes to a local HTTP server and checks the requests ntfy would receive.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class NtfyWrapperTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final BlockingQueue<ReceivedRequest> requests = new LinkedBlockingQueue<>();
    private HttpServer server;
    private DefaultAsyncHttpClient httpClient;
    private String url;

    @Before
    public void startServer() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            requests.add(new ReceivedRequest(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                    exchange.getRequestHeaders().getFirst("Authorization"), body));
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        url = "http://127.0.0.1:" + server.getAddress().getPort() + "/";
        httpClient = new DefaultAsyncHttpClient();
    }

    @After
    public void stopServer() throws Exception {
        httpClient.close();
        server.stop(0);
    }

    @Test
    public void publishesJsonToTheProjectTopic() throws Exception {
        NtfyWrapper ntfy = new NtfyWrapper(url, "tk_secret", null, null, "blynk_{DASH_ID}", "{DASH_NAME}", "Blynk", httpClient);

        ntfy.send(1648420504, "Café is too warm", Priority.normal, "Temperature 31° 🔥");

        ReceivedRequest request = requests.poll(5, TimeUnit.SECONDS);
        assertEquals("POST", request.method);
        assertEquals("/", request.path);
        assertEquals("Bearer tk_secret", request.authorization);
        JsonNode json = MAPPER.readTree(request.body);
        assertEquals("blynk_1648420504", json.get("topic").asText());
        assertEquals("Café is too warm", json.get("title").asText());
        assertEquals("Temperature 31° 🔥", json.get("message").asText());
        assertEquals(3, json.get("priority").asInt());
    }

    @Test
    public void highPriorityAndTitlePlaceholders() throws Exception {
        NtfyWrapper ntfy = new NtfyWrapper(url, "", null, null, "home-{DASH_ID}", "{PRODUCT_NAME}: {DASH_NAME} ({DASH_ID})",
                "Blynk", httpClient);

        ntfy.send(7, "Garden", Priority.high, "Pump on");

        ReceivedRequest request = requests.poll(5, TimeUnit.SECONDS);
        assertNull(request.authorization);
        JsonNode json = MAPPER.readTree(request.body);
        assertEquals("home-7", json.get("topic").asText());
        assertEquals("Blynk: Garden (7)", json.get("title").asText());
        assertEquals(4, json.get("priority").asInt());
    }

    @Test
    public void basicAuthWithUserAndPassword() throws Exception {
        NtfyWrapper ntfy = new NtfyWrapper(url, "", "blynk", "pàss:word", "blynk_{DASH_ID}", "{DASH_NAME}",
                "Blynk", httpClient);

        ntfy.send(1, "Home", Priority.normal, "Hello");

        String expected = "Basic " + Base64.getEncoder()
                .encodeToString("blynk:pàss:word".getBytes(StandardCharsets.UTF_8));
        assertEquals(expected, requests.poll(5, TimeUnit.SECONDS).authorization);
    }

    @Test
    public void tokenWinsOverUserAndPassword() throws Exception {
        NtfyWrapper ntfy = new NtfyWrapper(url, "tk_secret", "blynk", "password", "blynk_{DASH_ID}", "{DASH_NAME}",
                "Blynk", httpClient);

        ntfy.send(1, "Home", Priority.normal, "Hello");

        assertEquals("Bearer tk_secret", requests.poll(5, TimeUnit.SECONDS).authorization);
    }

    @Test
    public void emptyTitleIsLeftOut() throws Exception {
        NtfyWrapper ntfy = new NtfyWrapper(url, null, null, null, "blynk_{DASH_ID}", "{DASH_NAME}", "Blynk", httpClient);

        ntfy.send(1, null, Priority.normal, "Hello");

        JsonNode json = MAPPER.readTree(requests.poll(5, TimeUnit.SECONDS).body);
        assertFalse(json.has("title"));
    }

    @Test
    public void nothingIsSentWithoutUrl() throws Exception {
        NtfyWrapper ntfy = new NtfyWrapper("", "tk", null, null, "blynk_{DASH_ID}", "{DASH_NAME}", "Blynk", httpClient);

        ntfy.send(1, "Home", Priority.normal, "Hello");

        assertNull(requests.poll(500, TimeUnit.MILLISECONDS));
    }

    @Test
    public void nothingIsSentWithInvalidTopic() throws Exception {
        NtfyWrapper ntfy = new NtfyWrapper(url, "tk", null, null, "my topic {DASH_ID}", "{DASH_NAME}", "Blynk", httpClient);

        ntfy.send(1, "Home", Priority.normal, "Hello");

        assertNull(requests.poll(500, TimeUnit.MILLISECONDS));
    }

    private static final class ReceivedRequest {
        final String method;
        final String path;
        final String authorization;
        final String body;

        ReceivedRequest(String method, String path, String authorization, String body) {
            this.method = method;
            this.path = path;
            this.authorization = authorization;
            this.body = body;
        }
    }

}
