package cc.blynk.server.core;

import cc.blynk.utils.properties.ServerProperties;
import io.netty.util.NetUtil;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Blocks a client address after too many failed logins (app, sharing, admin panel).
 * Blocking is per address, not per email: blocking an email would let anyone lock the owner out.
 * Settings are read on every call, so the admin panel can change them at runtime:
 * login.attempts.max (default 5) failures within login.block.minutes (default 10) block the
 * address for login.block.minutes. IPv6 clients are counted by /64 prefix.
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
        Attempts current = attempts.get(key(address));
        return current != null && current.blockedUntil > clock.getAsLong();
    }

    public void failed(String address, String what) {
        long now = clock.getAsLong();
        long period = periodMillis();
        int max = maxAttempts();
        Attempts current = attempts.compute(key(address), (key, old) -> {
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
        attempts.remove(key(address));
    }

    /**
     * What the attempts are counted on: the address, or for IPv6 its /64 prefix. An IPv6 client usually
     * gets a whole /64 and could change address at every attempt. The address is parsed without any
     * name lookup (it may come from a header of a proxy).
     */
    static String key(String address) {
        if (address == null || address.indexOf(':') < 0) {
            return address;
        }
        int zone = address.indexOf('%');
        byte[] ip = NetUtil.createByteArrayFromIpAddressString(zone < 0 ? address : address.substring(0, zone));
        if (ip == null) {
            return address;
        }
        if (ip.length == 4) {
            return NetUtil.bytesToIpAddress(ip);
        }
        if (isIpv4Mapped(ip)) {
            //IPv4 written as IPv6 (::ffff:1.2.3.4): counted as that IPv4 address
            return (ip[12] & 0xff) + "." + (ip[13] & 0xff) + "." + (ip[14] & 0xff) + "." + (ip[15] & 0xff);
        }
        StringBuilder prefix = new StringBuilder();
        for (int i = 0; i < 8; i += 2) {
            prefix.append(String.format("%x", ((ip[i] & 0xff) << 8) | (ip[i + 1] & 0xff))).append(':');
        }
        return prefix.append(":/64").toString();
    }

    private static boolean isIpv4Mapped(byte[] ip) {
        for (int i = 0; i < 10; i++) {
            if (ip[i] != 0) {
                return false;
            }
        }
        return ip[10] == (byte) 0xff && ip[11] == (byte) 0xff;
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
