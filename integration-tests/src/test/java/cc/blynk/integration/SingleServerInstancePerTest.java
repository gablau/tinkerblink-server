package cc.blynk.integration;

import cc.blynk.integration.model.tcp.ClientPair;
import cc.blynk.server.Holder;
import cc.blynk.server.servers.BaseServer;
import cc.blynk.server.servers.application.MobileAndHttpsServer;
import cc.blynk.server.servers.hardware.HardwareAndHttpAPIServer;
import cc.blynk.utils.properties.ServerProperties;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import static cc.blynk.integration.TestUtil.createDefaultHolder;
import static org.mockito.Mockito.reset;

/**
 * use when you need only 1 server instance per test class and not per test method
 *
 * Modified by Gabriele Lauricella, 2026.
 */
public abstract class SingleServerInstancePerTest extends CounterBase {

    private static final long MAX_MILLIS_INTO_SECOND = 300;
    private static final long FIRST_TICK_DELAY_MILLIS = 200;

    protected static ServerProperties properties;
    protected static BaseServer appServer;
    protected static BaseServer hardwareServer;
    protected static Holder holder;
    protected ClientPair clientPair;

    private ScheduledExecutorService workersExecutor;

    @BeforeClass
    public static void init() throws Exception {
        properties = TestUtil.testProperties();
        properties.setProperty("data.folder", TestUtil.getDataFolder());
        holder = createDefaultHolder(properties, "no-db.properties");
        hardwareServer = new HardwareAndHttpAPIServer(holder).start();
        appServer = new MobileAndHttpsServer(holder).start();
    }

    @AfterClass
    public static void shutdown() {
        appServer.close();
        hardwareServer.close();
        holder.close();
    }

    @After
    public void closeClients() {
        this.clientPair.stop();
    }

    /**
     * Runs the timer worker once per second, ticking early in each second, until the end of the test.
     * The tests then read the current second and set a timer for "now + 1 s" or "now + 2 s": the
     * worker fires the timers of the second it runs in, so the read must fall in the same second as
     * the ticks, with time left to send the timer before the next tick. Started at a random moment, a
     * second boundary between the start and the read (likely under load, with parallel forks) moved
     * the firing tick past the waits of the tests. The worker is stopped after each test: the holder
     * is shared by the whole class, and a worker left running fires every timer twice in the next
     * test.
     */
    protected void startTimerWorker() throws InterruptedException {
        long millisInSecond = System.currentTimeMillis() % 1000;
        if (millisInSecond > MAX_MILLIS_INTO_SECOND) {
            Thread.sleep(1000 - millisInSecond);
        }
        workers().scheduleAtFixedRate(holder.timerWorker, FIRST_TICK_DELAY_MILLIS, 1000, TimeUnit.MILLISECONDS);
    }

    /**
     * Runs a worker of the holder (for instance readingWidgetsWorker) every second until the end of
     * the test.
     */
    protected void runEverySecond(Runnable worker) {
        workers().scheduleAtFixedRate(worker, 0, 1000, TimeUnit.MILLISECONDS);
    }

    private ScheduledExecutorService workers() {
        if (workersExecutor == null) {
            workersExecutor = Executors.newScheduledThreadPool(1);
        }
        return workersExecutor;
    }

    @After
    public void stopWorkers() {
        if (workersExecutor != null) {
            workersExecutor.shutdownNow();
            workersExecutor = null;
        }
    }

    @Before
    public void resetBeforeTest() throws Exception {
        this.clientPair = initClientPair();
        reset(holder.mailWrapper);
        reset(holder.ntfyWrapper);
    }

    public ClientPair initAppAndHardPair() throws Exception {
        return TestUtil.initAppAndHardPair(holder, "localhost",
                properties.getHttpsPort(), properties.getHttpPort(),
                getUserName(), "1", changeProfileTo(), properties, 10000);
    }

    protected String changeProfileTo() {
        return "user_profile_json.txt";
    }

    protected ClientPair initClientPair() throws Exception {
        return initAppAndHardPair();
    }

}
