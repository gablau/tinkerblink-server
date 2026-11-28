package cc.blynk.server.core;

import cc.blynk.utils.properties.ServerProperties;
import org.junit.Before;
import org.junit.Test;

import java.util.Collections;
import java.util.concurrent.atomic.AtomicLong;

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
