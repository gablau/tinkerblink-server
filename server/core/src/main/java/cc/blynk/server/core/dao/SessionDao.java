package cc.blynk.server.core.dao;

import cc.blynk.server.core.model.auth.Session;
import cc.blynk.server.core.model.auth.User;
import io.netty.channel.Channel;
import io.netty.channel.EventLoop;
import io.netty.channel.group.DefaultChannelGroup;
import io.netty.handler.codec.http.FullHttpRequest;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.cookie.Cookie;
import io.netty.handler.codec.http.cookie.ServerCookieDecoder;
import io.netty.util.AttributeKey;
import io.netty.util.concurrent.GlobalEventExecutor;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Holds session info related to specific user.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 2/18/2015.
 * Modified by Gabriele Lauricella, 2026.
 */
public class SessionDao {

    public final static AttributeKey<User> userAttributeKey = AttributeKey.valueOf("user");
    private static final Logger log = LogManager.getLogger(SessionDao.class);

    public final ConcurrentHashMap<UserKey, Session> userSession = new ConcurrentHashMap<>();

    public Session get(UserKey userKey) {
        return userSession.get(userKey);
    }

    //threadsafe
    public Session getOrCreateSessionByUser(UserKey key, EventLoop initialEventLoop) {
        Session group = userSession.get(key);
        //only one side came
        if (group == null) {
            Session value = new Session(initialEventLoop);
            group = userSession.putIfAbsent(key, value);
            if (group == null) {
                log.trace("Creating unique session for user: {}", key);
                return value;
            }
        }

        return group;
    }




    public static final String SESSION_COOKIE = "session";
    //admin panel sessions: they expire on the server too, whatever the cookie says
    private final ConcurrentHashMap<String, AdminSession> httpSession = new ConcurrentHashMap<>();

    public String generateNewSession(User user, long ttlMillis) {
        long now = System.currentTimeMillis();
        httpSession.values().removeIf(session -> session.expiresAt <= now);
        String sessionId = UUID.randomUUID().toString();
        httpSession.put(sessionId, new AdminSession(user, user.pass, now + ttlMillis));
        return sessionId;
    }

    public void deleteSessionFromCookie(FullHttpRequest request) {
        String sessionId = getSessionId(request);
        if (sessionId != null) {
            httpSession.remove(sessionId);
        }
    }

    public boolean isValid(Cookie cookie) {
        return cookie.name().equals(SESSION_COOKIE);
    }

    public User getUserFromCookie(FullHttpRequest request) {
        String sessionId = getSessionId(request);
        if (sessionId == null) {
            return null;
        }
        AdminSession session = httpSession.get(sessionId);
        if (session == null) {
            return null;
        }
        //the session ends with the admin rights and with a new password, not only when it expires
        if (session.expiresAt <= System.currentTimeMillis() || !session.user.isSuperAdmin
                || !Objects.equals(session.user.pass, session.passAtLogin)) {
            httpSession.remove(sessionId);
            return null;
        }
        return session.user;
    }

    private String getSessionId(FullHttpRequest request) {
        String cookieString = request.headers().get(HttpHeaderNames.COOKIE);
        if (cookieString != null) {
            Set<Cookie> cookies = ServerCookieDecoder.STRICT.decode(cookieString);
            for (Cookie cookie : cookies) {
                if (isValid(cookie)) {
                    return cookie.value();
                }
            }
        }
        return null;
    }

    public void closeHardwareChannelByDashId(UserKey userKey, int dashId) {
        Session session = userSession.get(userKey);
        session.closeHardwareChannelByDashId(dashId);
    }

    public void close() {
        System.out.println("Closing all sockets...");
        DefaultChannelGroup allChannels = new DefaultChannelGroup(GlobalEventExecutor.INSTANCE);
        userSession.forEach((userKey, session) -> {
            allChannels.addAll(session.appChannels);
            allChannels.addAll(session.hardwareChannels);
        });
        allChannels.close().awaitUninterruptibly();
    }

    public void closeAppChannelsByUser(UserKey userKey) {
        Session session = userSession.get(userKey);
        if (session != null) {
            for (Channel appChannel : session.appChannels) {
                appChannel.close();
            }
        }
    }

    //the admin panel sessions of a deleted user
    public void removeAdminSessions(User user) {
        httpSession.values().removeIf(session -> session.user == user);
    }

    private static final class AdminSession {
        final User user;
        final String passAtLogin;
        final long expiresAt;

        AdminSession(User user, String passAtLogin, long expiresAt) {
            this.user = user;
            this.passAtLogin = passAtLogin;
            this.expiresAt = expiresAt;
        }
    }
}
