package cc.blynk.server.api.http.logic.business;

import cc.blynk.server.core.dao.SessionDao;
import cc.blynk.server.core.model.auth.User;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.handler.codec.http.FullHttpRequest;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 13.05.16.
 * Modified by Gabriele Lauricella, 2026.
 */
@ChannelHandler.Sharable
public class AuthCookieHandler extends ChannelInboundHandlerAdapter {

    private final SessionDao sessionDao;
    private final String logoutUri;

    public AuthCookieHandler(SessionDao sessionDao, String adminRootPath) {
        this.sessionDao = sessionDao;
        this.logoutUri = adminRootPath + "/logout";
    }

    @Override
    public void channelRead(ChannelHandlerContext ctx, Object msg) throws Exception {
        if (msg instanceof FullHttpRequest) {
            FullHttpRequest request = (FullHttpRequest) msg;

            if (request.uri().equals(logoutUri)) {
                //invalidate the session on the server, not only the cookie in the browser
                sessionDao.deleteSessionFromCookie(request);
                ctx.channel().attr(SessionDao.userAttributeKey).set(null);
            } else {
                User user = sessionDao.getUserFromCookie(request);
                ctx.channel().attr(SessionDao.userAttributeKey).set(user);
            }
        }
        super.channelRead(ctx, msg);
    }

}
