package cc.blynk.server;

import com.sun.net.httpserver.HttpServer;
import org.asynchttpclient.DefaultAsyncHttpClient;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

/**
 * The HTTP client is shared by the webhooks of all users: a cookie set by one target must not be sent
 * back with later requests.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class HttpClientCookiesTest {

    private HttpServer server;
    private DefaultAsyncHttpClient httpClient;
    private final List<String> cookieHeaders = new CopyOnWriteArrayList<>();

    @Before
    public void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            cookieHeaders.add(String.valueOf(exchange.getRequestHeaders().getFirst("Cookie")));
            exchange.getResponseHeaders().add("Set-Cookie", "session=secret-of-user-a; Path=/");
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        server.start();
        httpClient = Holder.newHttpClient();
    }

    @After
    public void stop() throws Exception {
        httpClient.close();
        server.stop(0);
    }

    @Test
    public void cookiesAreNotKeptBetweenRequests() throws Exception {
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/hook";
        assertNull(httpClient.getConfig().getCookieStore());

        assertEquals(200, httpClient.prepareGet(url).execute().get(5, TimeUnit.SECONDS).getStatusCode());
        assertEquals(200, httpClient.prepareGet(url).execute().get(5, TimeUnit.SECONDS).getStatusCode());

        assertEquals(List.of("null", "null"), cookieHeaders);
    }

}
