package cc.blynk.server.api.http.logic.business;

import cc.blynk.server.core.dao.SessionDao;
import cc.blynk.server.core.model.auth.User;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.handler.codec.http.DefaultFullHttpRequest;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpVersion;
import org.junit.Test;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

/**
 * Created by Gabriele Lauricella, 2026.
 */
public class AuthCookieHandlerTest {

    private static FullHttpRequest request(HttpMethod method, String uri, String sessionId) {
        FullHttpRequest request = new DefaultFullHttpRequest(HttpVersion.HTTP_1_1, method, uri);
        request.headers().set(HttpHeaderNames.COOKIE, SessionDao.SESSION_COOKIE + "=" + sessionId);
        return request;
    }

    private static User userSeenBy(EmbeddedChannel channel, FullHttpRequest request) {
        channel.writeInbound(request);
        FullHttpRequest passed = channel.readInbound();
        passed.release();
        return channel.attr(SessionDao.userAttributeKey).get();
    }

    @Test
    public void logoutUsesTheConfiguredAdminRootPath() {
        SessionDao sessionDao = new SessionDao();
        User admin = new User();
        //only administrators get a panel session, and it ends if the rights are removed
        admin.isSuperAdmin = true;
        String sessionId = sessionDao.generateNewSession(admin, 60_000);
        EmbeddedChannel channel = new EmbeddedChannel(new AuthCookieHandler(sessionDao, "/manage"));

        assertSame(admin, userSeenBy(channel, request(HttpMethod.GET, "/manage/api/session", sessionId)));
        //the default path is just another URL when the panel lives elsewhere
        assertSame(admin, userSeenBy(channel, request(HttpMethod.POST, "/admin/logout", sessionId)));

        assertNull(userSeenBy(channel, request(HttpMethod.POST, "/manage/logout", sessionId)));
        assertNull(userSeenBy(channel, request(HttpMethod.GET, "/manage/api/session", sessionId)));
        channel.finishAndReleaseAll();
    }

}
