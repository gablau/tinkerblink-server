package cc.blynk.server;

import cc.blynk.server.core.BlockingIOProcessor;
import cc.blynk.server.core.ClientIp;
import cc.blynk.server.core.LoginAttemptLimiter;
import cc.blynk.server.core.dao.FileManager;
import cc.blynk.server.core.dao.ProjectAssignmentDao;
import cc.blynk.server.core.dao.ReportingDiskDao;
import cc.blynk.server.core.dao.SessionDao;
import cc.blynk.server.core.dao.ShareLinkDao;
import cc.blynk.server.core.dao.TokenManager;
import cc.blynk.server.core.dao.UserDao;
import cc.blynk.server.core.dao.UserKey;
import cc.blynk.server.core.model.auth.User;
import cc.blynk.server.core.model.widgets.ui.reporting.ReportScheduler;
import cc.blynk.server.core.processors.EventorProcessor;
import cc.blynk.server.core.processors.WebhookNameResolver;
import cc.blynk.server.core.stats.GlobalStats;
import cc.blynk.server.db.DBManager;
import cc.blynk.server.db.ReportingDBManager;
import cc.blynk.server.internal.token.TokensPool;
import cc.blynk.server.notifications.mail.MailWrapper;
import cc.blynk.server.notifications.push.NtfyWrapper;
import cc.blynk.server.transport.TransportTypeHolder;
import cc.blynk.server.workers.ReadingWidgetsWorker;
import cc.blynk.server.workers.timer.TimerWorker;
import cc.blynk.utils.FileUtils;
import cc.blynk.utils.properties.MailProperties;
import cc.blynk.utils.properties.ServerProperties;
import io.netty.channel.epoll.Epoll;
import io.netty.util.internal.SystemPropertyUtil;
import org.asynchttpclient.DefaultAsyncHttpClient;
import org.asynchttpclient.DefaultAsyncHttpClientConfig;

import java.util.concurrent.ConcurrentMap;

/**
 * Just a holder for all necessary objects for server instance creation.
 *
 * The Blynk Project.
 * Created by Dmitriy Dumanskiy.
 * Created on 28.09.15.
 * Modified by Gabriele Lauricella, 2026.
 */
public class Holder {

    public final FileManager fileManager;

    public final SessionDao sessionDao;

    public final UserDao userDao;

    public final TokenManager tokenManager;

    public final ReportingDiskDao reportingDiskDao;

    public final DBManager dbManager;
    public final ReportingDBManager reportingDBManager;

    public final GlobalStats stats;

    public final ServerProperties props;

    public final BlockingIOProcessor blockingIOProcessor;
    public final TransportTypeHolder transportTypeHolder;
    public final MailWrapper mailWrapper;
    public final NtfyWrapper ntfyWrapper;
    public final TimerWorker timerWorker;
    public final ReadingWidgetsWorker readingWidgetsWorker;
    public final ReportScheduler reportScheduler;

    public final EventorProcessor eventorProcessor;
    public final DefaultAsyncHttpClient asyncHttpClient;
    //webhooks only: no pooled connections, so every call resolves the name again through
    //WebhookNameResolver (a connection opened by ntfy to a LAN host must not serve a webhook)
    public final DefaultAsyncHttpClient webhookHttpClient;


    public final Limits limits;
    public final TextHolder textHolder;

    public final String downloadUrl;

    public final SslContextHolder sslContextHolder;

    public final TokensPool tokensPool;

    public final LoginAttemptLimiter loginAttemptLimiter;

    public final ProjectAssignmentDao projectAssignments;

    public final ShareLinkDao shareLinks;

    public final ClientIp clientIp;

    public final WebhookNameResolver webhookNameResolver;

    public Holder(ServerProperties serverProperties, MailProperties mailProperties, boolean restore) {
        disableNettyLeakDetector();
        this.props = serverProperties;

        this.fileManager = new FileManager(serverProperties.getDataFolder(), serverProperties.host);
        this.sessionDao = new SessionDao();
        this.blockingIOProcessor = new BlockingIOProcessor(
                serverProperties.getIntProperty("blocking.processor.thread.pool.limit", 6),
                serverProperties.getIntProperty("notifications.queue.limit", 2000)
        );

        this.dbManager = new DBManager(blockingIOProcessor, serverProperties.isDBEnabled());
        this.reportingDBManager = new ReportingDBManager(blockingIOProcessor, serverProperties.isReportingDBEnabled());

        if (restore) {
            try {
                ConcurrentMap<UserKey, User> allUsers = dbManager.userDBDao.getAllUsers(serverProperties.region);
                this.userDao = new UserDao(allUsers, serverProperties.region, serverProperties.host);
            } catch (Exception e) {
                System.out.println("Error restoring data from DB!");
                e.printStackTrace();
                throw new RuntimeException(e);
            }
        } else {
            this.userDao = new UserDao(fileManager.deserializeUsers(), serverProperties.region, serverProperties.host);
        }

        this.tokenManager = new TokenManager(this.userDao.users);
        this.stats = new GlobalStats();
        this.reportingDiskDao = new ReportingDiskDao(serverProperties.getReportingFolder(),
                serverProperties.isRawDBEnabled() && reportingDBManager.isDBEnabled());

        this.transportTypeHolder = new TransportTypeHolder(serverProperties);

        this.asyncHttpClient = newHttpClient();
        this.webhookHttpClient = newHttpClient(false);

        this.mailWrapper = new MailWrapper(mailProperties, serverProperties.productName);
        this.ntfyWrapper = new NtfyWrapper(serverProperties.getNtfyUrl(), serverProperties.getNtfyToken(),
                serverProperties.getNtfyUser(), serverProperties.getNtfyPassword(),
                serverProperties.getNtfyTopic(), serverProperties.getNtfyTitle(),
                serverProperties.productName, asyncHttpClient);


        this.eventorProcessor = new EventorProcessor(
                ntfyWrapper, mailWrapper, blockingIOProcessor, stats);
        this.timerWorker = new TimerWorker(userDao, sessionDao, ntfyWrapper);
        this.readingWidgetsWorker = new ReadingWidgetsWorker(sessionDao, userDao, props.getAllowWithoutActiveApp());
        this.limits = new Limits(props);
        this.textHolder = new TextHolder(serverProperties);

        this.downloadUrl = FileUtils.downloadUrl(serverProperties.host,
                props.getProperty("http.port"),
                props.getBoolProperty("force.port.80.for.csv")
        );
        this.reportScheduler = new ReportScheduler(1, downloadUrl, mailWrapper, reportingDiskDao, userDao.users);

        this.sslContextHolder = new SslContextHolder(props);
        this.tokensPool = new TokensPool(serverProperties.getReportingFolder());
        this.loginAttemptLimiter = new LoginAttemptLimiter(serverProperties);
        this.projectAssignments = new ProjectAssignmentDao(serverProperties.getDataFolder());
        this.shareLinks = new ShareLinkDao(serverProperties.getDataFolder());
        this.clientIp = new ClientIp(serverProperties.getProperty("trusted.proxies"));
        this.webhookNameResolver = new WebhookNameResolver(serverProperties.getProperty("webhooks.allowed.hosts"));
    }

    //for tests only
    public Holder(ServerProperties serverProperties,
                  MailWrapper mailWrapper,
                  NtfyWrapper ntfyWrapper,
                  BlockingIOProcessor blockingIOProcessor,
                  String dbFileName) {
        disableNettyLeakDetector();
        this.props = serverProperties;

        this.fileManager = new FileManager(serverProperties.getDataFolder(), serverProperties.host);
        this.sessionDao = new SessionDao();
        this.userDao = new UserDao(fileManager.deserializeUsers(), serverProperties.region, serverProperties.host);
        this.blockingIOProcessor = blockingIOProcessor;

        this.dbManager = new DBManager(dbFileName, blockingIOProcessor, serverProperties.isDBEnabled());
        this.reportingDBManager = new ReportingDBManager(
                dbFileName, blockingIOProcessor, serverProperties.isReportingDBEnabled());

        this.tokenManager = new TokenManager(this.userDao.users);
        this.stats = new GlobalStats();
        this.reportingDiskDao = new ReportingDiskDao(serverProperties.getReportingFolder(),
                serverProperties.isRawDBEnabled() && reportingDBManager.isDBEnabled());

        this.transportTypeHolder = new TransportTypeHolder(serverProperties);

        this.mailWrapper = mailWrapper;
        this.ntfyWrapper = ntfyWrapper;


        this.eventorProcessor = new EventorProcessor(
                ntfyWrapper, mailWrapper, blockingIOProcessor, stats);
        this.asyncHttpClient = newHttpClient();
        this.webhookHttpClient = newHttpClient(false);

        this.timerWorker = new TimerWorker(userDao, sessionDao, ntfyWrapper);
        this.readingWidgetsWorker = new ReadingWidgetsWorker(sessionDao, userDao, props.getAllowWithoutActiveApp());
        this.limits = new Limits(props);
        this.textHolder = new TextHolder(serverProperties);

        this.downloadUrl = FileUtils.downloadUrl(serverProperties.host,
                props.getProperty("http.port"),
                props.getBoolProperty("force.port.80.for.csv")
        );
        this.reportScheduler = new ReportScheduler(1, downloadUrl, mailWrapper, reportingDiskDao, userDao.users);

        this.sslContextHolder = new SslContextHolder(props);
        this.tokensPool = new TokensPool(serverProperties.getReportingFolder());
        this.loginAttemptLimiter = new LoginAttemptLimiter(serverProperties);
        this.projectAssignments = new ProjectAssignmentDao(serverProperties.getDataFolder());
        this.shareLinks = new ShareLinkDao(serverProperties.getDataFolder());
        this.clientIp = new ClientIp(serverProperties.getProperty("trusted.proxies"));
        this.webhookNameResolver = new WebhookNameResolver(serverProperties.getProperty("webhooks.allowed.hosts"));

    }

    private static void disableNettyLeakDetector() {
        String leakProperty = SystemPropertyUtil.get("io.netty.leakDetection.level");
        //we do not pass any with JVM option
        if (leakProperty == null) {
            System.setProperty("io.netty.leakDetection.level", "disabled");
        }
    }

    /**
     * The HTTP client of webhooks and ntfy, shared by all users: no cookie store, otherwise a cookie
     * set by a webhook target would be sent back with the later calls of every user to that host.
     */
    static DefaultAsyncHttpClient newHttpClient() {
        return newHttpClient(true);
    }

    static DefaultAsyncHttpClient newHttpClient(boolean keepAlive) {
        return new DefaultAsyncHttpClient(new DefaultAsyncHttpClientConfig.Builder()
                .setUserAgent(null)
                .setKeepAlive(keepAlive)
                .setCookieStore(null)
                .setUseNativeTransport(Epoll.isAvailable())
                .setUseOpenSsl(SslContextHolder.isOpenSslAvailable())
                .build()
        );
    }

    public void close() {
        sessionDao.close();

        transportTypeHolder.close();
        asyncHttpClient.close();
        webhookHttpClient.close();

        reportingDiskDao.close();

        System.out.println("Stopping BlockingIOProcessor...");
        blockingIOProcessor.close();
        reportScheduler.shutdown();
        System.out.println("Stopping DBManager...");
        dbManager.close();
        reportingDBManager.close();
        tokensPool.close();
    }
}
