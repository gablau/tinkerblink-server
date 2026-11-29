package cc.blynk.integration.https;

import cc.blynk.integration.BaseTest;
import cc.blynk.integration.TestUtil;
import cc.blynk.server.servers.BaseServer;
import cc.blynk.server.servers.hardware.HardwareAndHttpAPIServer;
import cc.blynk.utils.AppNameUtil;
import cc.blynk.utils.SHA256Util;
import cc.blynk.utils.TokenGeneratorUtil;
import org.apache.http.NameValuePair;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.message.BasicNameValuePair;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.ArgumentCaptor;
import org.mockito.junit.MockitoJUnitRunner;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.contains;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.verify;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 24.12.15.
 * Modified by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class HttpResetPassTest extends BaseTest {

    private static BaseServer httpServer;
    private CloseableHttpClient httpclient;
    private String httpServerUrl;

    @After
    public void shutdown() throws Exception {
        httpServer.close();
        httpclient.close();
    }

    @Before
    public void init() throws Exception {
        httpServerUrl = String.format("http://localhost:%s/", properties.getHttpPort());

        // Allow TLSv1 protocol only
        this.httpclient = HttpClients.createDefault();

        httpServer = new HardwareAndHttpAPIServer(holder).start();
        //the pool is saved and read back with the data folder: a link sent by another test would stop
        //the next request for the same email
        holder.tokensPool.getTokens().clear();
    }

    @Override
    public String getDataFolder() {
        return getRelativeDataFolder("/profiles");
    }

    @Test
    public void submitResetPasswordRequest() throws Exception {
        String email = "dmitriy@blynk.cc";
        HttpPost resetPassRequest = new HttpPost(httpServerUrl + "/resetPassword");
        List <NameValuePair> nvps = new ArrayList<>();
        nvps.add(new BasicNameValuePair("email", email));
        nvps.add(new BasicNameValuePair("appName", AppNameUtil.BLYNK));
        resetPassRequest.setEntity(new UrlEncodedFormEntity(nvps));

        try (CloseableHttpResponse response = httpclient.execute(resetPassRequest)) {
            assertEquals(200, response.getStatusLine().getStatusCode());
            String data = TestUtil.consumeText(response);
            assertNotNull(data);
            assertEquals("Email was sent.", data);
        }

        String productName = properties.productName;
        verify(holder.mailWrapper).sendHtml(eq(email),
                eq("Password reset request for the " + productName + " app."),
                contains("/landing?token="));

        verify(holder.mailWrapper).sendHtml(eq(email),
                eq("Password reset request for the " + productName + " app."),
                contains("You recently made a request to reset your password for the " + productName + " app. To complete the process, click the link below."));

        verify(holder.mailWrapper).sendHtml(eq(email),
                eq("Password reset request for the " + productName + " app."),
                contains("If you did not request a password reset from " + productName + ", please ignore this message."));
    }

    private String requestReset(String email) throws Exception {
        HttpPost post = new HttpPost(httpServerUrl + "/resetPassword");
        post.setEntity(new UrlEncodedFormEntity(List.of(
                new BasicNameValuePair("email", email),
                new BasicNameValuePair("appName", AppNameUtil.BLYNK))));
        try (CloseableHttpResponse response = httpclient.execute(post)) {
            assertEquals(200, response.getStatusLine().getStatusCode());
            return TestUtil.consumeText(response);
        }
    }

    //the answer does not tell which emails have an account, and a pending link is not sent again
    @Test
    public void resetRequestsDoNotRevealAccountsNorRepeatMails() throws Exception {
        assertEquals("Email was sent.", requestReset("nobody@example.com"));
        verify(holder.mailWrapper, after(300).never()).sendHtml(eq("nobody@example.com"), any(), any());

        String email = "dmitriy@blynk.cc";
        assertEquals("Email was sent.", requestReset(email));
        assertEquals("Email was sent.", requestReset(email));
        verify(holder.mailWrapper, after(300).times(1)).sendHtml(eq(email), any(), any());
    }

    //from the mail to the new password: the page computes the hash itself and loads no external script
    @Test
    public void resetFromTheMailLink() throws Exception {
        String email = "dmitriy@blynk.cc";
        HttpPost resetPassRequest = new HttpPost(httpServerUrl + "/resetPassword");
        resetPassRequest.setEntity(new UrlEncodedFormEntity(List.of(
                new BasicNameValuePair("email", email),
                new BasicNameValuePair("appName", AppNameUtil.BLYNK))));
        try (CloseableHttpResponse response = httpclient.execute(resetPassRequest)) {
            assertEquals(200, response.getStatusLine().getStatusCode());
        }

        ArgumentCaptor<String> mail = ArgumentCaptor.forClass(String.class);
        verify(holder.mailWrapper).sendHtml(eq(email), any(), mail.capture());
        Matcher link = Pattern.compile("/landing\\?token=([A-Za-z0-9_-]{64})").matcher(mail.getValue());
        assertTrue(link.find());
        String token = link.group(1);

        try (CloseableHttpResponse response = httpclient.execute(new HttpGet(httpServerUrl + "landing?token=" + token))) {
            assertEquals(200, response.getStatusLine().getStatusCode());
            String page = TestUtil.consumeText(response);
            assertTrue(page.contains("value=\"" + email + "\""));
            assertTrue(page.contains("crypto.subtle.digest"));
            assertFalse(page, page.contains("<script src"));
        }

        String hash = SHA256Util.makeHash("new-password", email);
        HttpPost update = new HttpPost(httpServerUrl + "updatePassword");
        update.setEntity(new UrlEncodedFormEntity(List.of(
                new BasicNameValuePair("password", hash),
                new BasicNameValuePair("token", token),
                new BasicNameValuePair("email", email))));
        try (CloseableHttpResponse response = httpclient.execute(update)) {
            assertEquals(200, response.getStatusLine().getStatusCode());
            assertEquals("Password was successfully reset.", TestUtil.consumeText(response));
        }
        assertEquals(hash, holder.userDao.getByName(email, AppNameUtil.BLYNK).pass);

        //the token works once
        try (CloseableHttpResponse response = httpclient.execute(new HttpGet(httpServerUrl + "landing?token=" + token))) {
            assertEquals(400, response.getStatusLine().getStatusCode());
        }
    }

    @Test
    public void correctToken() throws Exception {
        String token = TokenGeneratorUtil.generateNewToken() + TokenGeneratorUtil.generateNewToken();
        HttpGet getRestorePage = new HttpGet(httpServerUrl + "/restore?token=" + token);

        try (CloseableHttpResponse response = httpclient.execute(getRestorePage)) {
            assertEquals(200, response.getStatusLine().getStatusCode());
            String data = TestUtil.consumeText(response);
            assertNotNull(data);
        }
    }

    @Test
    public void getRestorePageXss() throws Exception {
        HttpGet getRestorePage = new HttpGet(httpServerUrl + "/restore?token=123");

        try (CloseableHttpResponse response = httpclient.execute(getRestorePage)) {
            assertEquals(400, response.getStatusLine().getStatusCode());
            String data = TestUtil.consumeText(response);
            assertNotNull(data);
            assertEquals("Invalid request parameters.", data);
        }
    }

    @Test
    public void getRestorePageXss2() throws Exception {
        String token = TokenGeneratorUtil.generateNewToken() + TokenGeneratorUtil.generateNewToken();
        HttpGet getRestorePage = new HttpGet(httpServerUrl + "/restore?token=" + token + "&email=123");

        try (CloseableHttpResponse response = httpclient.execute(getRestorePage)) {
            assertEquals(400, response.getStatusLine().getStatusCode());
            String data = TestUtil.consumeText(response);
            assertNotNull(data);
            assertEquals("Invalid request parameters.", data);
        }
    }

    @Test
    public void getRestorePageXss3() throws Exception {
        String token = "a".repeat(63) + "/";
        HttpGet getRestorePage = new HttpGet(httpServerUrl + "/restore?token=" + token);

        try (CloseableHttpResponse response = httpclient.execute(getRestorePage)) {
            assertEquals(400, response.getStatusLine().getStatusCode());
            String data = TestUtil.consumeText(response);
            assertNotNull(data);
            assertEquals("Invalid request parameters.", data);
        }
    }

}
