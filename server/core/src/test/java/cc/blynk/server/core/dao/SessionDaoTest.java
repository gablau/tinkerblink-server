package cc.blynk.server.core.dao;

import cc.blynk.server.core.model.auth.User;
import io.netty.handler.codec.http.DefaultFullHttpRequest;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpMethod;
import io.netty.handler.codec.http.HttpVersion;
import org.junit.Test;

import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

/**
 * Sessions of the admin panel end on the server, whatever the cookie of the browser says.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class SessionDaoTest {

    private static User admin() {
        User user = new User();
        user.email = "admin@example.com";
        user.pass = "hash";
        user.isSuperAdmin = true;
        return user;
    }

    private static FullHttpRequest request(String sessionId) {
        FullHttpRequest request = new DefaultFullHttpRequest(HttpVersion.HTTP_1_1, HttpMethod.GET, "/admin/api/session");
        request.headers().set(HttpHeaderNames.COOKIE, SessionDao.SESSION_COOKIE + "=" + sessionId);
        return request;
    }

    @Test
    public void aSessionEndsWhenItExpires() throws Exception {
        SessionDao sessionDao = new SessionDao();
        User admin = admin();
        String sessionId = sessionDao.generateNewSession(admin, 50);

        assertSame(admin, sessionDao.getUserFromCookie(request(sessionId)));
        Thread.sleep(100);
        assertNull(sessionDao.getUserFromCookie(request(sessionId)));
    }

    @Test
    public void aSessionEndsWithTheRightsTheNewPasswordOrTheUser() {
        SessionDao sessionDao = new SessionDao();
        User admin = admin();

        String rights = sessionDao.generateNewSession(admin, 60_000);
        admin.isSuperAdmin = false;
        assertNull(sessionDao.getUserFromCookie(request(rights)));
        admin.isSuperAdmin = true;
        //the session closed stays closed
        assertNull(sessionDao.getUserFromCookie(request(rights)));

        String password = sessionDao.generateNewSession(admin, 60_000);
        admin.pass = "new-hash";
        assertNull(sessionDao.getUserFromCookie(request(password)));

        String deleted = sessionDao.generateNewSession(admin, 60_000);
        sessionDao.removeAdminSessions(admin);
        assertNull(sessionDao.getUserFromCookie(request(deleted)));
    }

    @Test
    public void anUnknownSessionGivesNoUser() {
        SessionDao sessionDao = new SessionDao();
        assertNull(sessionDao.getUserFromCookie(request("not-a-session")));
    }

}
