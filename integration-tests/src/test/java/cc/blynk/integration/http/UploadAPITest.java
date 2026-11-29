package cc.blynk.integration.http;


import cc.blynk.integration.BaseTest;
import cc.blynk.integration.MyHostVerifier;
import cc.blynk.server.servers.BaseServer;
import cc.blynk.server.servers.application.MobileAndHttpsServer;
import cc.blynk.server.servers.hardware.HardwareAndHttpAPIServer;
import org.apache.http.HttpEntity;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.mime.HttpMultipartMode;
import org.apache.http.entity.mime.MultipartEntityBuilder;
import org.apache.http.entity.mime.content.ByteArrayBody;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import static cc.blynk.integration.TestUtil.initUnsecuredSSLContext;
import static org.junit.Assert.assertEquals;

/**
 * There is no upload at all: the open /upload of the original server is gone, and so is the OTA upload
 * of the admin panel (firmware updates were removed). A POST with a file finds nothing on either port.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 24.12.15.
 * Modified by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class UploadAPITest extends BaseTest {

    private BaseServer httpServer;
    private BaseServer httpsServer;
    private CloseableHttpClient httpclient;

    @Before
    public void init() throws Exception {
        httpServer = new HardwareAndHttpAPIServer(holder).start();
        httpsServer = new MobileAndHttpsServer(holder).start();
        SSLConnectionSocketFactory sslsf = new SSLConnectionSocketFactory(initUnsecuredSSLContext(),
                new MyHostVerifier());
        httpclient = HttpClients.custom().setSSLSocketFactory(sslsf).build();
    }

    @After
    public void shutdown() throws Exception {
        httpclient.close();
        httpServer.close();
        httpsServer.close();
    }

    private String httpUrl(String path) {
        return "http://localhost:" + properties.getHttpPort() + path;
    }

    private String httpsUrl(String path) {
        return "https://localhost:" + properties.getHttpsPort() + path;
    }

    private int upload(String url) throws Exception {
        HttpEntity entity = MultipartEntityBuilder.create()
                .setMode(HttpMultipartMode.BROWSER_COMPATIBLE)
                .addPart("upfile", new ByteArrayBody(new byte[] {1, 2, 3}, ContentType.APPLICATION_OCTET_STREAM,
                        "firmware.bin"))
                .build();
        HttpPost post = new HttpPost(url);
        post.setEntity(entity);
        try (CloseableHttpResponse response = httpclient.execute(post)) {
            return response.getStatusLine().getStatusCode();
        }
    }

    @Test
    public void noUploadOnThePlainPort() throws Exception {
        assertEquals(404, upload(httpUrl("/upload")));
        assertEquals(404, upload(httpUrl("/admin/ota/start")));
    }

    @Test
    public void noUploadOnTheHttpsPort() throws Exception {
        assertEquals(404, upload(httpsUrl("/upload")));
        assertEquals(404, upload(httpsUrl("/admin/ota/start")));
    }

}
