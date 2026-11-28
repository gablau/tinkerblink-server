package cc.blynk.core.http;

import cc.blynk.server.Holder;
import cc.blynk.server.core.ClientIp;
import cc.blynk.server.core.LoginAttemptLimiter;
import cc.blynk.server.core.dao.UserDao;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.utils.SHA256Util;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpRequest;
import io.netty.util.AttributeKey;

import java.nio.charset.StandardCharsets;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 24.12.15.
 * Modified by Gabriele Lauricella, 2026.
 */
public abstract class AuthHeadersBaseHttpHandler extends BaseHttpHandler {

    public static final AttributeKey<User> USER = AttributeKey.newInstance("USER");

    private final UserDao userDao;
    private final LoginAttemptLimiter loginAttemptLimiter;

    public AuthHeadersBaseHttpHandler(Holder holder, String rootPath) {
        super(holder, rootPath);
        this.userDao = holder.userDao;
        this.loginAttemptLimiter = holder.loginAttemptLimiter;
    }

    @Override
    public boolean process(ChannelHandlerContext ctx, HttpRequest req) {
        try {
            User superAdmin = validateAuth(userDao, loginAttemptLimiter, ctx.channel(), req);
            if (superAdmin != null) {
                ctx.channel().attr(USER).set(superAdmin);
                return super.process(ctx, req);
            }
        } catch (IllegalAccessException e) {
            //return 403 and stop processing.
            ctx.writeAndFlush(Response.forbidden(e.getMessage()));
            return true;
        }

        return false;
    }

    public static User validateAuth(UserDao userDao, LoginAttemptLimiter limiter,
                                    Channel channel, HttpRequest req) throws IllegalAccessException {
        String auth = req.headers().get(HttpHeaderNames.AUTHORIZATION);
        if (auth != null) {
            String ip = ClientIp.of(channel);
            if (limiter.isBlocked(ip)) {
                log.warn("OTA basic auth refused: {} is blocked after too many failed logins.", ip);
                throw new IllegalAccessException("Authentication failed.");
            }
            try {
                String encodedAuth = auth.substring("Basic ".length());
                String decoded = new String(java.util.Base64.getDecoder().decode(encodedAuth), StandardCharsets.UTF_8);
                //the password may contain ':'
                String[] userAndPass = decoded.split(":", 2);
                String user = userAndPass[0].toLowerCase();
                String pass = userAndPass[1];

                User superUser = userDao.getSuperAdmin();
                String passHash = SHA256Util.makeHash(pass, user);

                //never log the password
                log.info("Header auth attempt. User: {}", user);
                if (superUser != null && superUser.email.equals(user)
                        && SHA256Util.isSameHash(superUser.pass, passHash)) {
                    limiter.succeeded(ip);
                    return superUser;
                } else {
                    limiter.failed(ip, "OTA basic auth");
                    throw new IllegalAccessException("Authentication failed.");
                }
            } catch (IllegalAccessException iae) {
                log.error("Error invoking OTA handler. {}", iae.getMessage());
                throw iae;
            } catch (Exception e) {
                log.error("Error invoking OTA handler.");
            }
        }
        return null;
    }
}
