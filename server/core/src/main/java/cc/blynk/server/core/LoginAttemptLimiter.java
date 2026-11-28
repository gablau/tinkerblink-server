package cc.blynk.server.core;

import cc.blynk.utils.properties.ServerProperties;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Blocks a client address after too many failed logins (app, sharing, admin panel, OTA upload).
 * Blocking is per address, not per email: blocking an email would let anyone lock the owner out.
 * Settings are read on every call, so the admin panel can change them at runtime:
 * login.attempts.max (default 5) failures within login.block.minutes (default 10) block the
 * address for login.block.minutes.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public class LoginAttemptLimiter {

    private static final Logger log = LogManager.getLogger(LoginAttemptLimiter.class);

    private static final int MAX_TRACKED_ADDRESSES = 10_000;

    private final ServerProperties props;
    private final LongSupplier clock;
    private final ConcurrentHashMap<String, Attempts> attempts = new ConcurrentHashMap<>();

    public LoginAttemptLimiter(ServerProperties props) {
        this(props, System::currentTimeMillis);
    }

    LoginAttemptLimiter(ServerProperties props, LongSupplier clock) {
        this.props = props;
        this.clock = clock;
    }

    public boolean isBlocked(String address) {
        Attempts current = attempts.get(address);
        return current != null && current.blockedUntil > clock.getAsLong();
    }

    public void failed(String address, String what) {
        long now = clock.getAsLong();
        long period = periodMillis();
        int max = maxAttempts();
        Attempts current = attempts.compute(address, (key, old) -> {
            Attempts updated = old == null || (now - old.firstFailure > period && old.blockedUntil <= now)
                    ? new Attempts(now)
                    : old;
            updated.failures++;
            if (updated.failures >= max && updated.blockedUntil <= now) {
                updated.blockedUntil = now + period;
                updated.justBlocked = true;
            }
            return updated;
        });
        if (current.justBlocked) {
            current.justBlocked = false;
            //stable text, usable by fail2ban
            log.warn("Login blocked for {} for {} min after {} failed attempts ({}).",
                    address, period / 60_000, current.failures, what);
        }
        if (attempts.size() > MAX_TRACKED_ADDRESSES) {
            attempts.values().removeIf(a -> a.blockedUntil <= now && now - a.firstFailure > period);
        }
    }

    public void succeeded(String address) {
        attempts.remove(address);
    }

    public void clear() {
        attempts.clear();
    }

    private int maxAttempts() {
        return props.getIntProperty("login.attempts.max", 5);
    }

    private long periodMillis() {
        return props.getIntProperty("login.block.minutes", 10) * 60_000L;
    }

    private static final class Attempts {
        final long firstFailure;
        int failures;
        long blockedUntil;
        boolean justBlocked;

        Attempts(long firstFailure) {
            this.firstFailure = firstFailure;
        }
    }

}
