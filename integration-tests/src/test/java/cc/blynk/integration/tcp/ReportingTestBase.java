package cc.blynk.integration.tcp;

import cc.blynk.integration.BaseTest;
import cc.blynk.integration.model.tcp.ClientPair;
import cc.blynk.server.servers.BaseServer;
import cc.blynk.server.servers.application.MobileAndHttpsServer;
import cc.blynk.server.servers.hardware.HardwareAndHttpAPIServer;
import org.junit.After;
import org.junit.Before;

import java.io.BufferedInputStream;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static java.nio.charset.StandardCharsets.UTF_16;
import static org.mockito.Mockito.reset;

/**
 * Base of the reporting tests, split in several classes so that they run in parallel:
 * {@link ReportingTest}, {@link ReportingCsvFileTest} and {@link ReportingOneTimeTest}.
 *
 * Split from ReportingTest of the Blynk Project (created by Dmitriy
 * Dumanskiy) by Gabriele Lauricella, 2026.
 */
public abstract class ReportingTestBase extends BaseTest {

    protected BaseServer appServer;
    protected BaseServer hardwareServer;
    protected ClientPair clientPair;

    @Before
    public void init() throws Exception {
        this.hardwareServer = new HardwareAndHttpAPIServer(holder).start();
        this.appServer = new MobileAndHttpsServer(holder).start();

        this.clientPair = initAppAndHardPair();
        reset(holder.mailWrapper);
    }

    @After
    public void shutdown() {
        this.appServer.close();
        this.hardwareServer.close();
        this.clientPair.stop();
    }

    protected String readStringFromFirstZipEntry(Path path) throws Exception {
        ZipFile zipFile = new ZipFile(path.toString());

        Enumeration<? extends ZipEntry> entries = zipFile.entries();

        if (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            return readStringFromZipEntry(zipFile, entry);
        }
        throw new RuntimeException("Error reading result gzip file " + path.toString());
    }

    protected String readStringFromZipEntry(ZipFile zipFile, ZipEntry entry) throws Exception {
        try (BufferedInputStream bis = new BufferedInputStream(zipFile.getInputStream(entry))) {
            return new String(bis.readAllBytes(), UTF_16);
        }
    }
}
