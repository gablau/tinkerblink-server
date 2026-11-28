package cc.blynk.core.http.rest;

import cc.blynk.utils.http.MediaType;
import io.netty.buffer.ByteBuf;
import io.netty.handler.codec.http.HttpContent;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpRequest;
import io.netty.handler.codec.http.QueryStringDecoder;
import io.netty.handler.codec.http.multipart.DefaultHttpDataFactory;
import io.netty.handler.codec.http.multipart.HttpPostRequestDecoder;
import io.netty.handler.codec.http.multipart.InterfaceHttpData;

import java.io.Closeable;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 06.12.15.
 * Modified by Gabriele Lauricella, 2026.
 */
public class URIDecoder extends QueryStringDecoder implements Closeable {

    public final String[] paths;
    public final Map<String, String> pathData;
    //Origin header of the request, null if not sent
    public final String origin;
    public String contentType;
    public Map<String, String> headers;

    private HttpPostRequestDecoder decoder;
    private ByteBuf bodyData;

    public URIDecoder(HttpRequest httpRequest, Map<String, String> extractedParams) {
        super(httpRequest.uri());
        this.paths = path().split("/");
        if (httpRequest.method() == HttpMethod.PUT || httpRequest.method() == HttpMethod.POST) {
            if (httpRequest instanceof HttpContent) {
                this.contentType = httpRequest.headers().get(HttpHeaderNames.CONTENT_TYPE);
                //browsers' fetch() adds ";charset=UTF-8"
                if (contentType != null && contentType.toLowerCase(Locale.ROOT)
                        .startsWith(MediaType.APPLICATION_FORM_URLENCODED)) {
                    this.decoder = new HttpPostRequestDecoder(new DefaultHttpDataFactory(false), httpRequest);
                } else {
                    this.bodyData = ((HttpContent) httpRequest).content();
                }
            }
        }
        this.pathData = extractedParams;
        this.origin = httpRequest.headers().get(HttpHeaderNames.ORIGIN);
    }

    public List<InterfaceHttpData> getBodyHttpDatas() {
        return decoder.getBodyHttpDatas();
    }

    public String getContentAsString() {
        return bodyData.toString(StandardCharsets.UTF_8);
    }

    @Override
    public void close() {
        if (decoder != null) {
            decoder.destroy();
        }
    }
}
