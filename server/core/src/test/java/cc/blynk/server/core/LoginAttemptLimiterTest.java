package cc.blynk.server.core;

import cc.blynk.utils.properties.ServerProperties;
import org.junit.Before;
import org.junit.Test;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * Created by Gabriele Lauricella, 2026.
 */
public class LoginAttemptLimiterTest {

    private static final long MINUTE = 60_000L;

    private final AtomicLong now = new AtomicLong(1_000_000L);
    private LoginAttemptLimiter limiter;

    @Before
    public void setUp() {
        ServerProperties props = new ServerProperties(Collections.emptyMap());
        props.setProperty("login.attempts.max", "3");
        props.setProperty("login.block.minutes", "10");
        limiter = new LoginAttemptLimiter(props, now::get);
    }

    @Test
    public void blockedAfterMaxFailures() {
        limiter.failed("1.2.3.4", "test");
        limiter.failed("1.2.3.4", "test");
        assertFalse(limiter.isBlocked("1.2.3.4"));

        limiter.failed("1.2.3.4", "test");
        assertTrue(limiter.isBlocked("1.2.3.4"));
        assertFalse(limiter.isBlocked("5.6.7.8"));
    }

    //an IPv6 client usually has a whole /64: changing address at every attempt does not help
    @Test
    public void ipv6IsCountedByPrefix() {
        limiter.failed("2001:db8:1:2::1", "test");
        limiter.failed("2001:db8:1:2:aaaa::5", "test");
        limiter.failed("2001:0db8:0001:0002:ffff:ffff:ffff:ffff", "test");

        assertTrue(limiter.isBlocked("2001:db8:1:2::77"));
        assertTrue(limiter.isBlocked("2001:db8:1:2::1%eth0"));
        assertFalse(limiter.isBlocked("2001:db8:1:3::1"));
    }

    @Test
    public void keysOfTheAddresses() {
        assertEquals("1.2.3.4", LoginAttemptLimiter.key("1.2.3.4"));
        assertEquals("2001:db8:1:2::/64", LoginAttemptLimiter.key("2001:db8:1:2:3:4:5:6"));
        assertEquals("1.2.3.4", LoginAttemptLimiter.key("::ffff:1.2.3.4"));
        assertEquals("0:0:0:0::/64", LoginAttemptLimiter.key("::1"));
        //not an address (a header of a proxy): counted as it is, never looked up
        assertEquals("not:an:address", LoginAttemptLimiter.key("not:an:address"));
    }

    @Test
    public void unblockedAfterThePeriod() {
        for (int i = 0; i < 3; i++) {
            limiter.failed("1.2.3.4", "test");
        }
        now.addAndGet(9 * MINUTE);
        assertTrue(limiter.isBlocked("1.2.3.4"));

        now.addAndGet(MINUTE + 1);
        assertFalse(limiter.isBlocked("1.2.3.4"));

        //counting starts again
        limiter.failed("1.2.3.4", "test");
        assertFalse(limiter.isBlocked("1.2.3.4"));
    }

    @Test
    public void oldFailuresDoNotCount() {
        limiter.failed("1.2.3.4", "test");
        limiter.failed("1.2.3.4", "test");
        now.addAndGet(11 * MINUTE);
        limiter.failed("1.2.3.4", "test");
        assertFalse(limiter.isBlocked("1.2.3.4"));
    }

    @Test
    public void successResetsTheFailures() {
        limiter.failed("1.2.3.4", "test");
        limiter.failed("1.2.3.4", "test");
        limiter.succeeded("1.2.3.4");
        limiter.failed("1.2.3.4", "test");
        limiter.failed("1.2.3.4", "test");
        assertFalse(limiter.isBlocked("1.2.3.4"));
    }

}
