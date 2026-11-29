package cc.blynk.integration.https;

import cc.blynk.integration.BaseTest;
import cc.blynk.integration.MyHostVerifier;
import cc.blynk.integration.TestUtil;
import cc.blynk.integration.model.tcp.ClientPair;
import cc.blynk.integration.model.tcp.TestAppClient;
import cc.blynk.integration.model.tcp.TestHardClient;
import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.device.BoardType;
import cc.blynk.server.core.model.device.Device;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.server.core.model.serialization.JsonParser;
import cc.blynk.server.core.protocol.model.messages.ResponseMessage;
import cc.blynk.server.servers.BaseServer;
import cc.blynk.server.servers.application.MobileAndHttpsServer;
import cc.blynk.server.servers.hardware.HardwareAndHttpAPIServer;
import cc.blynk.utils.AppNameUtil;
import cc.blynk.utils.SHA256Util;
import com.fasterxml.jackson.databind.JsonNode;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.Result;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.apache.http.NameValuePair;
import org.apache.http.client.config.CookieSpecs;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpDelete;
import org.apache.http.client.methods.HttpEntityEnclosingRequestBase;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.methods.HttpPut;
import org.apache.http.client.methods.HttpUriRequest;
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

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Map;

import static cc.blynk.integration.TestUtil.invalidToken;
import static cc.blynk.integration.TestUtil.ok;
import static cc.blynk.server.core.protocol.enums.Response.NOT_ALLOWED;
import static cc.blynk.server.core.protocol.enums.Response.USER_NOT_AUTHENTICATED;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

/**
 * JSON API of the new admin panel (/admin/api).
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class AdminApiTest extends BaseTest {

    private static final String ADMIN = "admin@example.com";
    private static final String ADMIN_PASS = "admin-pass";

    private BaseServer appServer;
    private BaseServer httpServer;
    private CloseableHttpClient httpclient;
    private String api;
    private ClientPair clientPair;

    private static final class Answer {
        final int status;
        final String body;

        Answer(int status, String body) {
            this.status = status;
            this.body = body;
        }

        JsonNode json() throws Exception {
            return JsonParser.MAPPER.readTree(body);
        }
    }

    @Before
    public void init() throws Exception {
        appServer = new MobileAndHttpsServer(holder).start();
        httpServer = new HardwareAndHttpAPIServer(holder).start();
        api = String.format("https://localhost:%s/admin/api", properties.getHttpsPort());
        httpclient = newClient();
        holder.userDao.add(ADMIN, SHA256Util.makeHash(ADMIN_PASS, ADMIN), AppNameUtil.BLYNK, true);
        clientPair = initAppAndHardPair(properties);
    }

    @After
    public void shutdown() throws Exception {
        clientPair.stop();
        httpclient.close();
        appServer.close();
        httpServer.close();
    }

    @Test
    public void refusedWithoutLogin() throws Exception {
        assertEquals(401, call(new HttpGet(api + "/users")).status);
        assertEquals(401, call(new HttpGet(api + "/status")).status);
    }

    @Test
    public void answersAreNotCachedAndHaveSecurityHeaders() throws Exception {
        login();
        try (CloseableHttpResponse response = httpclient.execute(new HttpGet(api + "/users"))) {
            assertEquals("no-store", response.getFirstHeader("Cache-Control").getValue());
            assertTrue(response.getFirstHeader("Content-Security-Policy").getValue().contains("default-src 'self'"));
            assertEquals("no-referrer", response.getFirstHeader("Referrer-Policy").getValue());
        }
    }

    @Test
    public void changesNeedTheCsrfHeader() throws Exception {
        login();
        HttpPost post = new HttpPost(api + "/users");
        post.setEntity(new StringEntity("{\"email\":\"x@y.cc\",\"password\":\"12345678\"}",
                ContentType.APPLICATION_JSON));
        assertEquals(403, call(post).status);
        assertFalse(holder.userDao.isUserExists("x@y.cc", AppNameUtil.BLYNK));
    }

    @Test
    public void sessionAndUserList() throws Exception {
        login();
        assertEquals(ADMIN, call(new HttpGet(api + "/session")).json().get("email").asText());

        Answer users = call(new HttpGet(api + "/users"));
        assertEquals(200, users.status);
        assertFalse("no password hashes", users.body.contains("\"pass\""));
        assertFalse("no device tokens", users.body.contains(clientPair.token));
        JsonNode user = find(users.json(), "email", getUserName());
        assertEquals(1, user.get("projects").asInt());
        assertEquals(1, user.get("devicesOnline").asInt());
        assertEquals(1, user.get("appsConnected").asInt());
        assertFalse(user.get("isSuperAdmin").asBoolean());
        assertTrue(find(users.json(), "email", ADMIN).get("isSuperAdmin").asBoolean());
    }

    //the panel session of an administrator ends with the admin rights, with a new password and with the user
    @Test
    public void adminSessionEndsWithTheAdminRights() throws Exception {
        String other = "other.admin@example.com";
        holder.userDao.add(other, SHA256Util.makeHash("other-pass", other), AppNameUtil.BLYNK, true);
        login();
        try (CloseableHttpClient otherBrowser = newClient()) {
            login(otherBrowser, other, "other-pass");
            assertEquals(200, call(otherBrowser, new HttpGet(api + "/users")).status);

            assertEquals(200, call(json(new HttpPut(api + "/users/" + other + "/superadmin"),
                    "{\"isSuperAdmin\":false}")).status);
            assertEquals(401, call(otherBrowser, new HttpGet(api + "/users")).status);
            //rights given back: the old session stays closed, a new login works
            assertEquals(200, call(json(new HttpPut(api + "/users/" + other + "/superadmin"),
                    "{\"isSuperAdmin\":true}")).status);
            assertEquals(401, call(otherBrowser, new HttpGet(api + "/users")).status);
            login(otherBrowser, other, "other-pass");
            assertEquals(200, call(otherBrowser, new HttpGet(api + "/users")).status);

            assertEquals(200, call(json(new HttpPut(api + "/users/" + other + "/password"),
                    "{\"password\":\"other-pass-2\"}")).status);
            assertEquals(401, call(otherBrowser, new HttpGet(api + "/users")).status);
            login(otherBrowser, other, "other-pass-2");
            assertEquals(200, call(otherBrowser, new HttpGet(api + "/users")).status);

            assertEquals(200, call(csrf(new HttpDelete(api + "/users/" + other))).status);
            assertEquals(401, call(otherBrowser, new HttpGet(api + "/users")).status);
        }
        //the session of the administrator who made the changes is still valid
        assertEquals(200, call(new HttpGet(api + "/users")).status);
    }

    //wrong passwords on the panel login count as failed logins, for the panel and for the app: the limit
    //is per client address, whatever the channel
    @Test
    public void adminLoginBlockedAfterTooManyFailuresAlsoForTheApp() throws Exception {
        holder.props.setProperty("login.attempts.max", "3");
        try {
            for (int i = 0; i < 3; i++) {
                assertFalse(loginGivesSession(ADMIN, "wrong-pass"));
            }
            //blocked even with the right password
            assertFalse(loginGivesSession(ADMIN, ADMIN_PASS));

            TestAppClient app = new TestAppClient(properties);
            app.start();
            app.login(getUserName(), "1", "Android", "2.27.34");
            app.verifyResult(new ResponseMessage(1, NOT_ALLOWED));
            app.stop();
        } finally {
            holder.props.setProperty("login.attempts.max", "100000");
            holder.loginAttemptLimiter.clear();
        }
        assertTrue(loginGivesSession(ADMIN, ADMIN_PASS));
    }

    private boolean loginGivesSession(String email, String password) throws Exception {
        HttpPost post = new HttpPost(String.format("https://localhost:%s/admin/login", properties.getHttpsPort()));
        post.setEntity(new UrlEncodedFormEntity(List.<NameValuePair>of(
                new BasicNameValuePair("email", email),
                new BasicNameValuePair("password", SHA256Util.makeHash(password, email)))));
        try (CloseableHttpClient browser = newClient(); CloseableHttpResponse response = browser.execute(post)) {
            assertEquals(301, response.getStatusLine().getStatusCode());
            return response.getFirstHeader("set-cookie") != null;
        }
    }

    @Test
    public void createUserThatLogsInFromTheApp() throws Exception {
        login();
        String body = "{\"email\":\" New.User@Example.com \",\"password\":\"long-password\",\"name\":\"Luca\"}";
        Answer created = call(json(new HttpPost(api + "/users"), body));
        assertEquals(200, created.status);
        assertEquals("new.user@example.com", created.json().get("email").asText());
        User user = holder.userDao.getByName("new.user@example.com", AppNameUtil.BLYNK);
        assertEquals("Luca", user.name);
        assertFalse(user.isSuperAdmin);

        assertEquals(400, call(json(new HttpPost(api + "/users"), body)).status);
        assertEquals(400, call(json(new HttpPost(api + "/users"),
                "{\"email\":\"other@example.com\",\"password\":\"short\"}")).status);
        assertEquals(400, call(json(new HttpPost(api + "/users"),
                "{\"email\":\"not-an-email\",\"password\":\"long-password\"}")).status);

        TestAppClient app = new TestAppClient(properties);
        app.start();
        app.login("new.user@example.com", "long-password", "Android", "2.27.34");
        app.verifyResult(ok(1));
        app.stop();
    }

    @Test
    public void changePasswordDisconnectsTheOwnerApps() throws Exception {
        login();
        String user = getUserName();
        Answer changed = call(json(new HttpPut(api + "/users/" + user + "/password"),
                "{\"password\":\"new-password-1\"}"));
        assertEquals(200, changed.status);
        waitClosed(clientPair.appClient);

        TestAppClient app = new TestAppClient(properties);
        app.start();
        app.login(user, "1", "Android", "2.27.34");
        app.verifyResult(new ResponseMessage(1, USER_NOT_AUTHENTICATED));
        app.login(user, "new-password-1", "Android", "2.27.34");
        app.verifyResult(ok(2));
        app.stop();

        assertEquals(400, call(json(new HttpPut(api + "/users/" + user + "/password"),
                "{\"password\":\"1234\"}")).status);
        assertEquals(404, call(json(new HttpPut(api + "/users/nobody@x.cc/password"),
                "{\"password\":\"new-password-1\"}")).status);
    }

    @Test
    public void superAdminFlag() throws Exception {
        login();
        String user = getUserName();
        assertEquals(400, call(json(new HttpPut(api + "/users/" + ADMIN + "/superadmin"),
                "{\"isSuperAdmin\":false}")).status);
        Answer answer = call(json(new HttpPut(api + "/users/" + user + "/superadmin"),
                "{\"isSuperAdmin\":true}"));
        assertEquals(200, answer.status);
        assertTrue(holder.userDao.getByName(user, AppNameUtil.BLYNK).isSuperAdmin);
    }

    @Test
    public void deleteUserStopsItsTokens() throws Exception {
        login();
        String user = getUserName();
        assertEquals(400, call(csrf(new HttpDelete(api + "/users/" + ADMIN))).status);
        assertEquals(200, call(csrf(new HttpDelete(api + "/users/" + user))).status);
        assertFalse(holder.userDao.isUserExists(user, AppNameUtil.BLYNK));
        waitClosed(clientPair.hardwareClient);

        TestHardClient hard = new TestHardClient("localhost", properties.getHttpPort());
        hard.start();
        hard.login(clientPair.token);
        hard.verifyResult(invalidToken(1));
        hard.stop();
        assertEquals(404, call(csrf(new HttpDelete(api + "/users/" + user))).status);
    }

    @Test
    public void projectsDevicesAndTokens() throws Exception {
        login();
        String user = getUserName();
        JsonNode projects = call(new HttpGet(api + "/users/" + user + "/projects")).json();
        assertEquals(1, projects.size());
        JsonNode device = projects.get(0).get("devices").get(0);
        assertTrue(device.get("online").asBoolean());
        assertTrue(device.get("hasToken").asBoolean());
        assertNull(device.get("token"));

        JsonNode devices = call(new HttpGet(api + "/devices")).json();
        assertTrue(find(devices, "owner", user).get("online").asBoolean());

        String tokenUrl = api + "/users/" + user + "/projects/1/devices/0/token";
        assertEquals(clientPair.token, call(new HttpGet(tokenUrl)).json().get("token").asText());

        String newToken = call(csrf(new HttpPost(tokenUrl))).json().get("token").asText();
        assertNotEquals(clientPair.token, newToken);
        waitClosed(clientPair.hardwareClient);
        TestHardClient hard = new TestHardClient("localhost", properties.getHttpPort());
        hard.start();
        hard.login(clientPair.token);
        hard.verifyResult(invalidToken(1));
        hard.login(newToken);
        hard.verifyResult(ok(2));
        hard.stop();

        assertEquals(404, call(new HttpGet(api + "/users/" + user + "/projects/1/devices/7/token")).status);
    }

    //as /admin/users/token/assign of the old panel: a device keeps working with a token chosen by the admin
    @Test
    public void chosenDeviceToken() throws Exception {
        login();
        String tokenUrl = api + "/users/" + getUserName() + "/projects/1/devices/0/token";
        assertEquals(400, call(json(new HttpPut(tokenUrl), "{\"token\":\"short\"}")).status);
        assertEquals(400, call(json(new HttpPut(tokenUrl), "{\"token\":\"with spaces inside\"}")).status);
        assertEquals(404, call(json(new HttpPut(api + "/users/" + getUserName() + "/projects/1/devices/9/token"),
                "{\"token\":\"chosen-token-123\"}")).status);

        Answer set = call(json(new HttpPut(tokenUrl), "{\"token\":\"chosen-token-123\"}"));
        assertEquals(200, set.status);
        assertEquals("chosen-token-123", set.json().get("token").asText());
        waitClosed(clientPair.hardwareClient);

        String http = "http://localhost:" + properties.getHttpPort() + "/";
        HttpPut update = new HttpPut(http + "chosen-token-123/update/v10");
        update.setEntity(new StringEntity("[\"100\"]", ContentType.APPLICATION_JSON));
        assertEquals(200, call(update).status);
        Answer value = call(new HttpGet(http + "chosen-token-123/get/v10"));
        assertEquals(200, value.status);
        assertEquals("[\"100\"]", value.body);
        assertEquals(400, call(new HttpGet(http + clientPair.token + "/get/v10")).status);

        //a token already used by another device is refused
        clientPair.appClient.reset();
        clientPair.appClient.createDevice(1, new Device(1, "second", BoardType.ESP8266));
        String secondToken = clientPair.appClient.parseDevice(1).token;
        assertEquals(400, call(json(new HttpPut(tokenUrl), "{\"token\":\"" + secondToken + "\"}")).status);
    }

    @Test
    public void statusAndMaskedConfig() throws Exception {
        login();
        JsonNode status = call(new HttpGet(api + "/status")).json();
        assertTrue(status.get("users").asInt() >= 2);
        assertEquals(1, status.get("devicesConnected").asInt());
        assertTrue(status.get("uptimeMillis").asLong() >= 0);

        Answer config = call(new HttpGet(api + "/config"));
        assertFalse(config.body.contains("test-key-pass"));
        JsonNode entries = config.json();
        assertEquals("********", find(entries, "name", "server.ssl.key.pass").get("value").asText());
        assertTrue(find(entries, "name", "server.ssl.key.pass").get("masked").asBoolean());
        assertEquals("100000", find(entries, "name", "login.attempts.max").get("value").asText());
    }

    @Test
    public void assignProjectsToOtherUsers() throws Exception {
        login();
        String owner = getUserName();
        String viewer = "viewer@example.com";
        holder.userDao.add(viewer, SHA256Util.makeHash("viewer-pass", viewer), AppNameUtil.BLYNK);
        //a user with an own project whose id clashes with the owner's project 1
        String clash = "clash@example.com";
        holder.userDao.add(clash, SHA256Util.makeHash("clash-pass", clash), AppNameUtil.BLYNK);
        DashBoard own = new DashBoard();
        own.id = 1;
        holder.userDao.getByName(clash, AppNameUtil.BLYNK).profile.dashBoards = new DashBoard[] {own};

        String assign = "{\"viewer\":\"%s\",\"owner\":\"%s\",\"dashId\":%d,\"control\":%b}";
        assertEquals(400, call(json(new HttpPost(api + "/assignments"),
                String.format(assign, owner, owner, 1, true))).status);
        assertEquals(400, call(json(new HttpPost(api + "/assignments"),
                String.format(assign, viewer, owner, 99, true))).status);
        assertEquals(400, call(json(new HttpPost(api + "/assignments"),
                String.format(assign, clash, owner, 1, true))).status);
        assertEquals(400, call(json(new HttpPost(api + "/assignments"),
                String.format(assign, "nobody@example.com", owner, 1, true))).status);

        Answer assigned = call(json(new HttpPost(api + "/assignments"),
                String.format(assign, viewer, owner, 1, false)));
        assertEquals(200, assigned.status);
        assertEquals("My Dashboard", assigned.json().get("projectName").asText());
        //again with control: replaces the first one
        assertEquals(200, call(json(new HttpPost(api + "/assignments"),
                String.format(assign, viewer, owner, 1, true))).status);

        JsonNode list = call(new HttpGet(api + "/assignments")).json();
        assertEquals(1, list.size());
        JsonNode entry = find(list, "viewer", viewer);
        assertEquals(owner, entry.get("owner").asText());
        assertTrue(entry.get("control").asBoolean());
        assertTrue(entry.get("active").asBoolean());

        String delete = api + "/assignments/" + viewer + "/" + owner + "/1";
        assertEquals(200, call(csrf(new HttpDelete(delete))).status);
        assertEquals(404, call(csrf(new HttpDelete(delete))).status);
        assertEquals(0, call(new HttpGet(api + "/assignments")).json().size());
    }

    @Test
    public void personalShareLinks() throws Exception {
        login();
        String owner = getUserName();
        String link = "{\"owner\":\"%s\",\"dashId\":%d,\"name\":\"%s\",\"control\":%b}";
        assertEquals(400, call(json(new HttpPost(api + "/sharelinks"),
                String.format(link, owner, 99, "Mamma", true))).status);
        assertEquals(400, call(json(new HttpPost(api + "/sharelinks"),
                String.format(link, owner, 1, " ", true))).status);
        assertEquals(400, call(json(new HttpPost(api + "/sharelinks"),
                String.format(link, "nobody@example.com", 1, "Mamma", true))).status);

        Answer created = call(json(new HttpPost(api + "/sharelinks"),
                String.format(link, owner, 1, "Mamma", false)));
        assertEquals(200, created.status);
        String token = created.json().get("token").asText();
        assertEquals(32, token.length());
        assertEquals("My Dashboard", created.json().get("projectName").asText());
        assertEquals(1, call(new HttpGet(api + "/sharelinks")).json().size());

        //the QR is the one of the original app
        String expected = "blynk://token/projpriv/" + token + "?username=" + owner.replace("@", "%40")
                + "&server=127.0.0.1&port=" + properties.getHttpsPort() + "&dashId=1&dashTitle=My%20Dashboard";
        assertEquals(expected, created.json().get("url").asText());
        HttpGet qrRequest = new HttpGet(api + "/sharelinks/" + token + "/qr");
        try (CloseableHttpResponse response = httpclient.execute(qrRequest)) {
            assertEquals("image/png", response.getFirstHeader("Content-Type").getValue());
            BufferedImage image = ImageIO.read(response.getEntity().getContent());
            Result qr = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(
                    new BufferedImageLuminanceSource(image))), Map.of(DecodeHintType.PURE_BARCODE, Boolean.TRUE));
            assertEquals(expected, qr.getText());
        }

        //an app logged in with the link is disconnected by the revoke
        TestAppClient shared = new TestAppClient(properties);
        shared.start();
        shared.send("shareLogin " + owner + " " + token + " Android 24");
        shared.verifyResult(ok(1));
        assertEquals(1, call(new HttpGet(api + "/sharelinks")).json().get(0).get("connected").asInt());
        assertEquals(200, call(csrf(new HttpDelete(api + "/sharelinks/" + token))).status);
        waitClosed(shared);
        assertEquals(404, call(csrf(new HttpDelete(api + "/sharelinks/" + token))).status);
        assertEquals(0, call(new HttpGet(api + "/sharelinks")).json().size());
    }

    @Test
    public void plusSignInEmailPath() throws Exception {
        login();
        holder.userDao.add("a+b@example.com", SHA256Util.makeHash("x", "a+b@example.com"), AppNameUtil.BLYNK);
        assertEquals(200, call(json(new HttpPut(api + "/users/a+b@example.com/superadmin"),
                "{\"isSuperAdmin\":true}")).status);
        assertEquals(200, call(json(new HttpPut(api + "/users/a%2Bb%40example.com/superadmin"),
                "{\"isSuperAdmin\":false}")).status);
        assertFalse(holder.userDao.getByName("a+b@example.com", AppNameUtil.BLYNK).isSuperAdmin);
    }

    //a browser of its own: cookies are kept per client
    private static CloseableHttpClient newClient() throws Exception {
        return HttpClients.custom()
                .setSSLSocketFactory(new SSLConnectionSocketFactory(TestUtil.initUnsecuredSSLContext(),
                        new MyHostVerifier()))
                .setDefaultRequestConfig(RequestConfig.custom().setCookieSpec(CookieSpecs.STANDARD).build())
                .build();
    }

    private void login() throws Exception {
        login(httpclient, ADMIN, ADMIN_PASS);
    }

    private void login(CloseableHttpClient client, String email, String password) throws Exception {
        HttpPost post = new HttpPost(String.format("https://localhost:%s/admin/login", properties.getHttpsPort()));
        post.setEntity(new UrlEncodedFormEntity(List.<NameValuePair>of(
                new BasicNameValuePair("email", email),
                new BasicNameValuePair("password", SHA256Util.makeHash(password, email)))));
        //as fetch() in the browser panel sends it
        post.setHeader("Content-Type", "application/x-www-form-urlencoded;charset=UTF-8");
        try (CloseableHttpResponse response = client.execute(post)) {
            assertEquals(301, response.getStatusLine().getStatusCode());
            assertTrue(response.getFirstHeader("set-cookie").getValue().startsWith("session="));
        }
    }

    private static <T extends HttpUriRequest> T csrf(T request) {
        request.setHeader("X-Requested-With", "blynk-admin");
        return request;
    }

    private static HttpUriRequest json(HttpEntityEnclosingRequestBase request, String body) {
        request.setEntity(new StringEntity(body, ContentType.APPLICATION_JSON));
        return csrf(request);
    }

    private Answer call(HttpUriRequest request) throws Exception {
        return call(httpclient, request);
    }

    private static Answer call(CloseableHttpClient client, HttpUriRequest request) throws Exception {
        try (CloseableHttpResponse response = client.execute(request)) {
            String body = response.getEntity() == null ? "" : EntityUtils.toString(response.getEntity());
            return new Answer(response.getStatusLine().getStatusCode(), body);
        }
    }

    private static JsonNode find(JsonNode array, String field, String value) {
        for (JsonNode node : array) {
            if (value.equals(node.path(field).asText())) {
                return node;
            }
        }
        throw new AssertionError("No element with " + field + "=" + value + " in " + array);
    }

    //the apps of the viewer are disconnected by a new or removed assignment: they reconnect and load
    //the profile with or without the project
    @Test
    public void assignmentsReconnectTheAppsOfTheViewer() throws Exception {
        login();
        String owner = getUserName();
        String viewer = "viewer-app@example.com";
        holder.userDao.add(viewer, SHA256Util.makeHash("viewer-pass", viewer), AppNameUtil.BLYNK);
        TestAppClient viewerApp = viewerApp(viewer);
        viewerApp.send("loadProfileGzipped");
        assertEquals(0, viewerApp.parseProfile(2).dashBoards.length);

        String assign = "{\"viewer\":\"%s\",\"owner\":\"%s\",\"dashId\":1,\"control\":false}";
        assertEquals(200, call(json(new HttpPost(api + "/assignments"), String.format(assign, viewer, owner))).status);
        waitClosed(viewerApp);
        viewerApp = viewerApp(viewer);
        viewerApp.send("loadProfileGzipped");
        assertEquals("My Dashboard", viewerApp.parseProfile(2).dashBoards[0].name);

        //another owner with a project 1: the viewer already has a project with that id
        String other = "other-owner@example.com";
        holder.userDao.add(other, SHA256Util.makeHash("other-pass", other), AppNameUtil.BLYNK);
        DashBoard dash = new DashBoard();
        dash.id = 1;
        holder.userDao.getByName(other, AppNameUtil.BLYNK).profile.dashBoards = new DashBoard[] {dash};
        assertEquals(400, call(json(new HttpPost(api + "/assignments"), String.format(assign, viewer, other))).status);
        assertFalse(viewerApp.isClosed());

        assertEquals(200, call(csrf(new HttpDelete(api + "/assignments/" + viewer + "/" + owner + "/1"))).status);
        waitClosed(viewerApp);
        viewerApp = viewerApp(viewer);
        viewerApp.send("loadProfileGzipped");
        assertEquals(0, viewerApp.parseProfile(2).dashBoards.length);
        viewerApp.stop();
    }

    private TestAppClient viewerApp(String viewer) throws Exception {
        TestAppClient app = new TestAppClient(properties);
        app.start();
        app.login(viewer, "viewer-pass", "Android", "2.27.34");
        app.verifyResult(ok(1));
        return app;
    }

    //a deleted user takes away the projects assigned to others and the personal links: their apps are
    //disconnected
    @Test
    public void deletingTheOwnerEndsItsAssignmentsAndLinks() throws Exception {
        login();
        String owner = getUserName();
        String viewer = "viewer-of-deleted@example.com";
        holder.userDao.add(viewer, SHA256Util.makeHash("viewer-pass", viewer), AppNameUtil.BLYNK);
        assertEquals(200, call(json(new HttpPost(api + "/assignments"),
                "{\"viewer\":\"" + viewer + "\",\"owner\":\"" + owner + "\",\"dashId\":1,\"control\":true}")).status);
        Answer link = call(json(new HttpPost(api + "/sharelinks"),
                "{\"owner\":\"" + owner + "\",\"dashId\":1,\"name\":\"Mamma\",\"control\":true}"));
        String token = link.json().get("token").asText();

        TestAppClient viewerApp = viewerApp(viewer);
        TestAppClient linkApp = new TestAppClient(properties);
        linkApp.start();
        linkApp.send("shareLogin " + owner + " " + token + " Android 24");
        linkApp.verifyResult(ok(1));

        assertEquals(200, call(csrf(new HttpDelete(api + "/users/" + owner))).status);
        waitClosed(viewerApp);
        waitClosed(linkApp);
        assertEquals(0, call(new HttpGet(api + "/assignments")).json().size());
        assertEquals(0, call(new HttpGet(api + "/sharelinks")).json().size());

        //the viewer itself is still there, without the project
        viewerApp = viewerApp(viewer);
        viewerApp.send("loadProfileGzipped");
        assertEquals(0, viewerApp.parseProfile(2).dashBoards.length);
        viewerApp.stop();
    }

    @Test
    public void refusalsOfUnknownUsersLinksAndNames() throws Exception {
        login();
        String user = getUserName();
        assertEquals(404, call(new HttpGet(api + "/users/nobody@example.com/projects")).status);
        assertEquals(404, call(new HttpGet(api + "/users/nobody@example.com/projects/1/devices/0/token")).status);
        assertEquals(404, call(csrf(new HttpPost(api + "/users/nobody@example.com/projects/1/devices/0/token")))
                .status);
        assertEquals(404, call(json(new HttpPut(api + "/users/nobody@example.com/superadmin"),
                "{\"isSuperAdmin\":true}")).status);
        assertEquals(404, call(new HttpGet(api + "/sharelinks/no-such-token/qr")).status);
        assertEquals(404, call(csrf(new HttpDelete(api + "/assignments/nobody@example.com/" + user + "/1"))).status);

        String longName = "x".repeat(61);
        assertEquals(400, call(json(new HttpPost(api + "/sharelinks"),
                "{\"owner\":\"" + user + "\",\"dashId\":1,\"name\":\"" + longName + "\",\"control\":true}")).status);
        assertEquals(200, call(json(new HttpPost(api + "/sharelinks"),
                "{\"owner\":\"" + user + "\",\"dashId\":1,\"name\":\"" + longName.substring(1)
                        + "\",\"control\":true}")).status);
    }

    private static void waitClosed(cc.blynk.client.core.BaseClient client) throws InterruptedException {
        for (int i = 0; i < 100 && !client.isClosed(); i++) {
            Thread.sleep(50);
        }
        assertTrue(client.isClosed());
    }

}
