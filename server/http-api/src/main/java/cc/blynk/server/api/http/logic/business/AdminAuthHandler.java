package cc.blynk.server.api.http.logic.business;

import cc.blynk.core.http.BaseHttpHandler;
import cc.blynk.core.http.Response;
import cc.blynk.core.http.annotation.Consumes;
import cc.blynk.core.http.annotation.Context;
import cc.blynk.core.http.annotation.FormParam;
import cc.blynk.core.http.annotation.POST;
import cc.blynk.core.http.annotation.Path;
import cc.blynk.server.Holder;
import cc.blynk.server.core.ClientIp;
import cc.blynk.server.core.LoginAttemptLimiter;
import cc.blynk.server.core.dao.SessionDao;
import cc.blynk.server.core.dao.UserDao;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.utils.AppNameUtil;
import cc.blynk.utils.SHA256Util;
import cc.blynk.utils.properties.ServerProperties;
import cc.blynk.utils.http.MediaType;
import io.netty.channel.ChannelHandler;
import io.netty.channel.ChannelHandlerContext;
import io.netty.handler.codec.http.cookie.Cookie;
import io.netty.handler.codec.http.cookie.CookieHeaderNames;
import io.netty.handler.codec.http.cookie.DefaultCookie;
import io.netty.handler.codec.http.cookie.ServerCookieEncoder;

import static cc.blynk.core.http.Response.redirect;
import static io.netty.handler.codec.http.HttpHeaderNames.SET_COOKIE;

/**
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 09.12.15.
 * Modified by Gabriele Lauricella, 2026.
 */
@Path("")
@ChannelHandler.Sharable
public class AdminAuthHandler extends BaseHttpHandler {

    private final UserDao userDao;
    private final LoginAttemptLimiter loginAttemptLimiter;
    private final ServerProperties props;

    public AdminAuthHandler(Holder holder, String adminRootPath) {
        super(holder, adminRootPath);
        this.userDao = holder.userDao;
        this.loginAttemptLimiter = holder.loginAttemptLimiter;
        this.props = holder.props;
    }

    @POST
    @Consumes(value = MediaType.APPLICATION_FORM_URLENCODED)
    @Path("/login")
    public Response login(@Context ChannelHandlerContext ctx,
                          @FormParam("email") String email,
                          @FormParam("password") String password) {

        if (email == null || password == null) {
            return redirect(rootPath);
        }

        String ip = ClientIp.of(ctx.channel());
        if (loginAttemptLimiter.isBlocked(ip)) {
            log.warn("Admin login of '{}' refused: {} is blocked after too many failed logins.", email, ip);
            return redirect(rootPath);
        }

        User user = userDao.getByName(email, AppNameUtil.BLYNK);

        if (user == null || !user.isSuperAdmin || !SHA256Util.isSameHash(user.pass, password)) {
            log.warn("Admin login failed for '{}'. {}", email, ip);
            loginAttemptLimiter.failed(ip, "admin login");
            return redirect(rootPath);
        }

        loginAttemptLimiter.succeeded(ip);
        Response response = redirect(rootPath);

        log.debug("Admin login is successful. Redirecting to {}", rootPath);

        int sessionSeconds = props.getIntProperty("admin.session.hours", 12) * 3600;
        String sessionId = sessionDao.generateNewSession(user, sessionSeconds * 1000L);
        Cookie cookie = makeDefaultSessionCookie(sessionId, sessionSeconds);
        response.headers().add(SET_COOKIE, ServerCookieEncoder.STRICT.encode(cookie));

        return response;
    }

    @POST
    @Path("/logout")
    public Response logout() {
        Response response = redirect(rootPath);
        Cookie cookie = makeDefaultSessionCookie("", 0);
        response.headers().add(SET_COOKIE, ServerCookieEncoder.STRICT.encode(cookie));
        return response;
    }

    //the admin panel is served only over TLS; SameSite=Strict also stops cross-site requests (CSRF)
    private static Cookie makeDefaultSessionCookie(String sessionId, int maxAge) {
        DefaultCookie cookie = new DefaultCookie(SessionDao.SESSION_COOKIE, sessionId);
        cookie.setMaxAge(maxAge);
        cookie.setSecure(true);
        cookie.setHttpOnly(true);
        cookie.setSameSite(CookieHeaderNames.SameSite.Strict);
        return cookie;
    }

}
