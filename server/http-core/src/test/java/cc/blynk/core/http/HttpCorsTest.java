package cc.blynk.core.http;

import io.netty.handler.codec.http.DefaultHttpResponse;
import io.netty.handler.codec.http.HttpResponse;
import org.junit.Test;

import static io.netty.handler.codec.http.HttpHeaderNames.ACCESS_CONTROL_ALLOW_ORIGIN;
import static io.netty.handler.codec.http.HttpHeaderNames.VARY;
import static io.netty.handler.codec.http.HttpResponseStatus.OK;
import static io.netty.handler.codec.http.HttpVersion.HTTP_1_1;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

/**
 * Created by Gabriele Lauricella, 2026.
 */
public class HttpCorsTest {

    private static HttpResponse apply(String property, String origin) {
        HttpResponse response = new DefaultHttpResponse(HTTP_1_1, OK);
        new HttpCors(property).apply(origin, response);
        return response;
    }

    @Test
    public void anyOriginByDefault() {
        assertEquals("*", apply(null, null).headers().get(ACCESS_CONTROL_ALLOW_ORIGIN));
        assertEquals("*", apply("*", "https://evil.example").headers().get(ACCESS_CONTROL_ALLOW_ORIGIN));
    }

    @Test
    public void emptyMeansNoHeader() {
        HttpResponse response = apply("", "https://iot.example.com");
        assertNull(response.headers().get(ACCESS_CONTROL_ALLOW_ORIGIN));
        assertNull(response.headers().get(VARY));
    }

    @Test
    public void listedOriginsOnly() {
        String property = " https://iot.example.com/ , http://192.168.1.20:1880";
        assertEquals("https://IOT.example.com",
                apply(property, "https://IOT.example.com").headers().get(ACCESS_CONTROL_ALLOW_ORIGIN));
        assertEquals("http://192.168.1.20:1880",
                apply(property, "http://192.168.1.20:1880").headers().get(ACCESS_CONTROL_ALLOW_ORIGIN));

        HttpResponse other = apply(property, "https://evil.example");
        assertNull(other.headers().get(ACCESS_CONTROL_ALLOW_ORIGIN));
        assertEquals("origin", other.headers().get(VARY).toLowerCase());
        assertNull(apply(property, null).headers().get(ACCESS_CONTROL_ALLOW_ORIGIN));
    }

}
