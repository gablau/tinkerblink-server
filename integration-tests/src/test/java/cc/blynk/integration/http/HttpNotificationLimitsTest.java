package cc.blynk.integration.http;

import cc.blynk.integration.BaseTest;
import cc.blynk.integration.TestUtil;
import cc.blynk.server.api.http.pojo.EmailPojo;
import cc.blynk.server.api.http.pojo.PushMessagePojo;
import cc.blynk.server.core.model.serialization.JsonParser;
import cc.blynk.server.servers.BaseServer;
import cc.blynk.server.servers.hardware.HardwareAndHttpAPIServer;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static org.junit.Assert.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * /{token}/email and /{token}/notify follow the limits of the firmware commands: a device token must not
 * be enough to send mails to anyone or to flood the pushes.
 *
 * Created by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class HttpNotificationLimitsTest extends BaseTest {

    private static final String TOKEN = "4ae3851817194e2596cf1b7103603ef8";

    private BaseServer httpServer;
    private CloseableHttpClient httpclient;
    private String url;

    @Override
    public String getDataFolder() {
        return getRelativeDataFolder("/profiles");
    }

    @Before
    public void init() throws Exception {
        httpServer = new HardwareAndHttpAPIServer(holder).start();
        httpclient = HttpClients.createDefault();
        url = String.format("http://localhost:%s/%s/", properties.getHttpPort(), TOKEN);
    }

    @After
    public void shutdown() throws Exception {
        httpclient.close();
        httpServer.close();
    }

    private String post(String path, Object body) throws Exception {
        HttpPost request = new HttpPost(url + path);
        request.setEntity(new StringEntity(JsonParser.MAPPER.writeValueAsString(body), ContentType.APPLICATION_JSON));
        try (CloseableHttpResponse response = httpclient.execute(request)) {
            String text = TestUtil.consumeText(response);
            return response.getStatusLine().getStatusCode() + " " + text;
        }
    }

    @Test
    public void mailGoesToOneValidRecipient() throws Exception {
        assertEquals("400 Invalid email receiver.",
                post("email", new EmailPojo("a@example.com,b@example.com", "Body", "Subject")));
        verify(holder.mailWrapper, after(300).never()).sendText(any(), any(), any());
    }

    //notifications.frequency.user.quota.limit is 60 seconds in the test configuration
    @Test
    public void oneMailAndOnePushPerQuotaPeriod() throws Exception {
        assertEquals("200 ", post("email", new EmailPojo("a@example.com", "Body", "Subject")));
        assertEquals("400 Notification limit reached.",
                post("email", new EmailPojo("a@example.com", "Body", "Subject")));
        verify(holder.mailWrapper, timeout(1000).times(1)).sendText(eq("a@example.com"), any(), any());

        assertEquals("200 ", post("notify", new PushMessagePojo("hello")));
        assertEquals("400 Notification limit reached.", post("notify", new PushMessagePojo("hello")));
    }

}
