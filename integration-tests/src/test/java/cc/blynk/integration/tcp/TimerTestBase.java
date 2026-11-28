package cc.blynk.integration.tcp;

import cc.blynk.integration.SingleServerInstancePerTest;
import org.junit.After;
import org.junit.Before;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Base of the timer tests. They mostly wait for timers to fire, so they are split in several classes
 * that run in parallel: {@link TimerEventTest}, {@link TimerWidgetStartTest},
 * {@link TimerWidgetStopTest} and {@link TimerWidgetTriggerTest}.
 *
 * Split from TimerTest of the Blynk Project (created by Dmitriy
 * Dumanskiy) by Gabriele Lauricella, 2026.
 */
public abstract class TimerTestBase extends SingleServerInstancePerTest {

    private static final long MAX_MILLIS_INTO_SECOND = 300;
    private static final long FIRST_TICK_DELAY_MILLIS = 200;

    protected ScheduledExecutorService ses;

    @Before
    public void initSES() {
        ses = Executors.newScheduledThreadPool(1);
    }

    @After
    public void closeSES() {
        ses.shutdownNow();
    }

    /**
     * Runs the timer worker once per second, ticking early in each second. The tests then read the
     * current second and set a timer for "now + 1 s": the worker fires the timers of the second it
     * runs in, so the read must fall in the same second as the ticks, with time left to send the
     * timer before the next tick. Started at a random moment, a second boundary between the start
     * and the read (likely under load, with parallel forks) moved the firing tick past the waits of
     * the tests.
     */
    protected void startTimerWorker() throws InterruptedException {
        long millisInSecond = System.currentTimeMillis() % 1000;
        if (millisInSecond > MAX_MILLIS_INTO_SECOND) {
            Thread.sleep(1000 - millisInSecond);
        }
        ses.scheduleAtFixedRate(holder.timerWorker, FIRST_TICK_DELAY_MILLIS, 1000, TimeUnit.MILLISECONDS);
    }

}
