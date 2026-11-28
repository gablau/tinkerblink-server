package cc.blynk.integration.https;

import cc.blynk.integration.BaseTest;
import cc.blynk.integration.MyHostVerifier;
import cc.blynk.integration.TestUtil;
import cc.blynk.integration.model.http.ResponseUserEntity;
import cc.blynk.integration.model.tcp.ClientPair;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.server.servers.BaseServer;
import cc.blynk.server.servers.application.MobileAndHttpsServer;
import cc.blynk.server.servers.hardware.HardwareAndHttpAPIServer;
import cc.blynk.utils.AppNameUtil;
import cc.blynk.utils.SHA256Util;
import org.apache.http.Header;
import org.apache.http.NameValuePair;
import org.apache.http.client.config.CookieSpecs;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.methods.HttpPut;
import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.message.BasicNameValuePair;
import org.apache.http.util.EntityUtils;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import javax.net.ssl.SSLContext;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 24.12.15.
 * Modified by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class HttpsAdminServerTest extends BaseTest {

    private static BaseServer httpServer;
    private BaseServer httpAdminServer;
    private CloseableHttpClient httpclient;
    private String httpsAdminServerUrl;
    private String httpServerUrl;
    private User admin;
    private ClientPair clientPair;


    @After
    public void shutdown() {
        //wait for the ports to be free: the next test binds the same ones
        httpAdminServer.close().awaitUninterruptibly();
        httpServer.close().awaitUninterruptibly();
        clientPair.stop();
    }

    @Before
    public void init() throws Exception {
        this.httpAdminServer = new MobileAndHttpsServer(holder).start();

        httpsAdminServerUrl = String.format("https://localhost:%s/admin", properties.getHttpsPort());
        httpServerUrl = String.format("http://localhost:%s/", properties.getHttpPort());

        SSLContext sslcontext = TestUtil.initUnsecuredSSLContext();

        // Allow TLSv1 protocol only
        SSLConnectionSocketFactory sslsf = new SSLConnectionSocketFactory(sslcontext, new MyHostVerifier());
        this.httpclient = HttpClients.custom()
                .setSSLSocketFactory(sslsf)
                .setDefaultRequestConfig(RequestConfig.custom().setCookieSpec(CookieSpecs.STANDARD).build())
                .build();

        httpServer = new HardwareAndHttpAPIServer(holder).start();

        String name = "admin@example.com";
        String pass = "admin";
        admin = new User(name, SHA256Util.makeHash(pass, name), AppNameUtil.BLYNK, "local", "127.0.0.1", false, true);
        holder.userDao.add(admin);

        clientPair = initAppAndHardPair(properties);
    }

    @Override
    public String getDataFolder() {
        return getRelativeDataFolder("/profiles");
    }

    @Test
    public void testGetWrongUrl() throws Exception {
        String testUser = "dima@dima.ua";
        HttpPut request = new HttpPut(httpsAdminServerUrl + "/urs213213/" + "xxx/" + testUser);
        request.setEntity(new StringEntity(new ResponseUserEntity("123").toString(), ContentType.APPLICATION_JSON));

        try (CloseableHttpResponse response = httpclient.execute(request)) {
            assertEquals(404, response.getStatusLine().getStatusCode());
        }
    }

    //the new panel (admin-ui) is one page: it shows its own login when the API answers 401
    @Test
    public void adminLoginFlowSupport()  throws Exception {
        assertPanelPage();
        login(admin.email, admin.pass);
        assertPanelPage();
    }

    private void assertPanelPage() throws Exception {
        try (CloseableHttpResponse response = httpclient.execute(new HttpGet(httpsAdminServerUrl))) {
            assertEquals(200, response.getStatusLine().getStatusCode());
            String page = TestUtil.consumeText(response);
            assertTrue(page.contains("<div id=\"root\">"));
            assertTrue(page.contains("/static/panel/assets/"));
            String csp = response.getFirstHeader("Content-Security-Policy").getValue();
            assertTrue(csp.contains("script-src 'self'"));
            assertTrue(csp.contains("frame-ancestors 'none'"));
            assertEquals("nosniff", response.getFirstHeader("X-Content-Type-Options").getValue());
            assertEquals("DENY", response.getFirstHeader("X-Frame-Options").getValue());
        }
    }

    @Test
    public void adminLoginOnlyForSuperUser()  throws Exception {
        String name = "admin@example.com";
        String pass = "admin";

        User admin = new User(name, SHA256Util.makeHash(pass, name), AppNameUtil.BLYNK, "local", "127.0.0.1", false, false);
        holder.userDao.add(admin);

        HttpPost loginRequest = new HttpPost(httpsAdminServerUrl + "/login");
        List <NameValuePair> nvps = new ArrayList<>();
        nvps.add(new BasicNameValuePair("email", admin.email));
        nvps.add(new BasicNameValuePair("password", admin.pass));
        loginRequest.setEntity(new UrlEncodedFormEntity(nvps));

        try (CloseableHttpResponse response = httpclient.execute(loginRequest)) {
            assertEquals(301, response.getStatusLine().getStatusCode());
            Header header = response.getFirstHeader("Location");
            assertNotNull(header);
            assertEquals("/admin", header.getValue());
            Header cookieHeader = response.getFirstHeader("set-cookie");
            assertNull(cookieHeader);
        }
    }

    @Test
    public void testSessionCookieIsSecure() throws Exception {
        //cookie attribute names are case insensitive (Netty writes HTTPOnly)
        String cookie = login(admin.email, admin.pass).toLowerCase();
        assertTrue(cookie, cookie.contains("httponly"));
        assertTrue(cookie, cookie.contains("secure"));
        assertTrue(cookie, cookie.contains("samesite=strict"));
        assertTrue(cookie, cookie.contains("max-age=43200"));
    }

    @Test
    public void testLogoutInvalidatesTheSessionOnTheServer() throws Exception {
        String cookie = login(admin.email, admin.pass);
        String session = cookie.substring(0, cookie.indexOf(';'));

        try (CloseableHttpResponse response = httpclient.execute(new HttpPost(httpsAdminServerUrl + "/logout"))) {
            assertEquals(301, response.getStatusLine().getStatusCode());
        }

        //the old cookie no longer works, even if a client keeps it
        HttpGet request = new HttpGet(httpsAdminServerUrl + "/api/session");
        request.setHeader("Cookie", session);
        try (CloseableHttpResponse response = httpclient.execute(request)) {
            assertEquals(401, response.getStatusLine().getStatusCode());
        }
    }

    @Test
    public void testAdminRefusedForForwardedPublicAddress() {
        //the test client connects from loopback, a trusted proxy: the forwarded address is checked
        HttpGet request = new HttpGet(httpsAdminServerUrl);
        request.setHeader("X-Real-IP", "93.184.216.34");
        assertThrows(IOException.class, () -> httpclient.execute(request).close());
    }

    @Test
    public void testApiRefusedWithoutSession() throws Exception {
        HttpGet request = new HttpGet(httpsAdminServerUrl + "/api/users");

        try (CloseableHttpResponse response = httpclient.execute(request)) {
            assertEquals(401, response.getStatusLine().getStatusCode());
        }
    }

    @Test
    public void testApiRefusedWithFakeCookie() throws Exception {
        HttpGet request = new HttpGet(httpsAdminServerUrl + "/api/users");
        request.setHeader("Cookie", "session=123");

        try (CloseableHttpResponse response = httpclient.execute(request)) {
            assertEquals(401, response.getStatusLine().getStatusCode());
        }
    }

    @Test
    public void testApiRefusedWithFakeCookieWhileAnotherSessionExists() throws Exception {
        login(admin.email, admin.pass);

        SSLContext sslcontext = TestUtil.initUnsecuredSSLContext();
        // Allow TLSv1 protocol only
        SSLConnectionSocketFactory sslsf = new SSLConnectionSocketFactory(sslcontext, new MyHostVerifier());
        CloseableHttpClient httpclient2 = HttpClients.custom()
                .setSSLSocketFactory(sslsf)
                .setDefaultRequestConfig(RequestConfig.custom().setCookieSpec(CookieSpecs.STANDARD).build())
                .build();


        HttpGet request = new HttpGet(httpsAdminServerUrl + "/api/users");
        request.setHeader("Cookie", "session=123");

        try (CloseableHttpResponse response = httpclient2.execute(request)) {
            assertEquals(401, response.getStatusLine().getStatusCode());
        }
    }

    private String login(String name, String pass) throws Exception {
        HttpPost loginRequest = new HttpPost(httpsAdminServerUrl + "/login");
        List <NameValuePair> nvps = new ArrayList<>();
        nvps.add(new BasicNameValuePair("email", name));
        nvps.add(new BasicNameValuePair("password", pass));
        loginRequest.setEntity(new UrlEncodedFormEntity(nvps));

        try (CloseableHttpResponse response = httpclient.execute(loginRequest)) {
            assertEquals(301, response.getStatusLine().getStatusCode());
            Header header = response.getFirstHeader("Location");
            assertNotNull(header);
            assertEquals("/admin", header.getValue());
            Header cookieHeader = response.getFirstHeader("set-cookie");
            assertNotNull(cookieHeader);
            assertTrue(cookieHeader.getValue().startsWith("session="));
            return cookieHeader.getValue();
        }
    }

    @Test
    public void testGetAdminPage() throws Exception {
        HttpGet request = new HttpGet(httpsAdminServerUrl);

        try (CloseableHttpResponse response = httpclient.execute(request)) {
            assertEquals(200, response.getStatusLine().getStatusCode());
        }
    }

    //the page links the TinkerBlink icon built by Vite: it must arrive as an image, or the browser drops it
    @Test
    public void adminPageIconIsServedAsSvg() throws Exception {
        String page;
        try (CloseableHttpResponse response = httpclient.execute(new HttpGet(httpsAdminServerUrl))) {
            assertEquals(200, response.getStatusLine().getStatusCode());
            page = EntityUtils.toString(response.getEntity());
        }
        Matcher icon = Pattern.compile("<link rel=\"icon\" type=\"image/svg\\+xml\" href=\"([^\"]+\\.svg)\"")
                .matcher(page);
        assertTrue(page, icon.find());

        String iconUrl = httpsAdminServerUrl.replace("/admin", "") + icon.group(1);
        try (CloseableHttpResponse response = httpclient.execute(new HttpGet(iconUrl))) {
            assertEquals(200, response.getStatusLine().getStatusCode());
            assertEquals("image/svg+xml", response.getFirstHeader("Content-Type").getValue());
            assertTrue(EntityUtils.toString(response.getEntity()).startsWith("<svg"));
        }
    }

    @Test
    public void testGetFavIconHttps() throws Exception {
        HttpGet request = new HttpGet(httpsAdminServerUrl.replace("/admin", "") + "/favicon.ico");

        try (CloseableHttpResponse response = httpclient.execute(request)) {
            assertEquals(200, response.getStatusLine().getStatusCode());
        }
    }

    @Test
    public void getStaticFile() throws Exception {
        HttpGet request = new HttpGet(httpsAdminServerUrl.replace("admin", "static/panel/index.html"));

        try (CloseableHttpResponse response = httpclient.execute(request)) {
            assertEquals(200, response.getStatusLine().getStatusCode());
        }
    }

    @Test
    public void getStaticFilePathOperationVulnerability() throws Exception {
        HttpGet request = new HttpGet(httpsAdminServerUrl.replace("admin", "static/../../../../../../../../etc/passwd"));

        try (CloseableHttpResponse response = httpclient.execute(request)) {
            assertEquals(404, response.getStatusLine().getStatusCode());
        }
    }

    @Test
    public void getStaticFilePathOperationVulnerability2() throws Exception {
        HttpGet request = new HttpGet(httpsAdminServerUrl.replace("admin", "/static/./..././..././..././..././..././..././..././..././.../etc/passwd"));

        try (CloseableHttpResponse response = httpclient.execute(request)) {
            assertEquals(404, response.getStatusLine().getStatusCode());
        }
    }

    @Test
    public void getStaticFilePathOperationVulnerability3() throws Exception {
        HttpGet request = new HttpGet(httpsAdminServerUrl.replace("admin", "static//...//...//...//...//...//...//...//...//.../etc/passwd"));

        try (CloseableHttpResponse response = httpclient.execute(request)) {
            assertEquals(404, response.getStatusLine().getStatusCode());
        }
    }

    @Test
    public void corsOnlyOnTheHttpApi() throws Exception {
        String origin = "https://somewhere.example";
        for (String url : new String[] {httpServerUrl + clientPair.token + "/isHardwareConnected",
                httpServerUrl + "badtoken/get/v1"}) {
            HttpGet api = new HttpGet(url);
            api.setHeader("Origin", origin);
            try (CloseableHttpResponse response = httpclient.execute(api)) {
                assertEquals(url, "*", response.getFirstHeader("Access-Control-Allow-Origin").getValue());
            }
        }

        for (String url : new String[] {httpServerUrl + "static/favicon.ico",
                httpsAdminServerUrl.replace("admin", "static/panel/index.html"), httpsAdminServerUrl + "/api/users"}) {
            HttpGet other = new HttpGet(url);
            other.setHeader("Origin", origin);
            try (CloseableHttpResponse response = httpclient.execute(other)) {
                assertNull(url, response.getFirstHeader("Access-Control-Allow-Origin"));
            }
        }
    }

    //raw requests: the http client would normalize the dots before sending them
    @Test
    public void getStaticFileRawTraversalRefused() throws Exception {
        assertEquals(200, rawGetStatus("/static/favicon.ico"));
        for (String path : new String[] {"/static/../../pom.xml", "/static/..%2f..%2fpom.xml",
                "/static/%2e%2e/%2e%2e/pom.xml", "/static\\..\\..\\pom.xml", "/static/..\\..\\pom.xml",
                "/static//../../pom.xml", "/static/x:y"}) {
            assertEquals(path, 404, rawGetStatus(path));
        }
    }

    private static int rawGetStatus(String path) throws IOException {
        try (Socket socket = new Socket("localhost", properties.getHttpPort())) {
            socket.setSoTimeout(5000);
            OutputStream out = socket.getOutputStream();
            out.write(("GET " + path + " HTTP/1.1\r\nHost: localhost\r\nConnection: close\r\n\r\n")
                    .getBytes(StandardCharsets.ISO_8859_1));
            out.flush();
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), StandardCharsets.ISO_8859_1));
            String statusLine = in.readLine();
            return Integer.parseInt(statusLine.split(" ")[1]);
        }
    }

    @Test
    public void testGetFavIconHttp() throws Exception {
        HttpGet request = new HttpGet(httpServerUrl + "favicon.ico");

        try (CloseableHttpResponse response = httpclient.execute(request)) {
            assertEquals(200, response.getStatusLine().getStatusCode());
        }
    }

}
