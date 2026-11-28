package cc.blynk.server.admin.http.handlers;

import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.handler.codec.http.HttpHeaders;
import io.netty.handler.codec.http.HttpResponse;

import static io.netty.handler.codec.http.HttpHeaderNames.CACHE_CONTROL;

/**
 * Security headers on every answer of the admin pipeline (panel pages, static files, API).
 * The panel (admin-ui) has no inline scripts or styles, so the policy allows only files of this server.
 *
 * Created by Gabriele Lauricella, 2026.
 */
@ChannelHandler.Sharable
public class AdminSecurityHeadersHandler extends ChannelOutboundHandlerAdapter {

    static final String CONTENT_SECURITY_POLICY = "default-src 'self'; script-src 'self'; style-src 'self'; "
            + "img-src 'self' data:; connect-src 'self'; object-src 'none'; base-uri 'none'; "
            + "form-action 'self'; frame-ancestors 'none'";

    @Override
    public void write(ChannelHandlerContext ctx, Object msg, ChannelPromise promise) throws Exception {
        if (msg instanceof HttpResponse) {
            HttpHeaders headers = ((HttpResponse) msg).headers();
            headers.set("Content-Security-Policy", CONTENT_SECURITY_POLICY)
                    .set("X-Content-Type-Options", "nosniff")
                    .set("X-Frame-Options", "DENY")
                    .set("Referrer-Policy", "no-referrer");
            //API answers carry tokens and user data: never cached; static files keep their own policy
            if (!headers.contains(CACHE_CONTROL)) {
                headers.set(CACHE_CONTROL, "no-store");
            }
        }
        super.write(ctx, msg, promise);
    }

}
