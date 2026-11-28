package cc.blynk.integration.tcp;

import cc.blynk.integration.SingleServerInstancePerTest;

/**
 * Base of the timer tests. They mostly wait for timers to fire, so they are split in several classes
 * that run in parallel: {@link TimerEventTest}, {@link TimerWidgetStartTest},
 * {@link TimerWidgetStopTest} and {@link TimerWidgetTriggerTest}. The timer worker is started with
 * {@link SingleServerInstancePerTest#startTimerWorker()}.
 *
 * Split from TimerTest of the Blynk Project (created by Dmitriy
 * Dumanskiy) by Gabriele Lauricella, 2026.
 */
public abstract class TimerTestBase extends SingleServerInstancePerTest {
}
