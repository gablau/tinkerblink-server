package cc.blynk.integration.tcp;

import cc.blynk.server.core.dao.ReportingDiskDao;
import cc.blynk.server.core.model.device.BoardType;
import cc.blynk.server.core.model.device.Device;
import cc.blynk.server.core.model.enums.PinType;
import cc.blynk.server.core.model.widgets.outputs.graph.GraphGranularityType;
import cc.blynk.server.core.model.widgets.ui.reporting.Format;
import cc.blynk.server.core.model.widgets.ui.reporting.Report;
import cc.blynk.server.core.model.widgets.ui.reporting.ReportingWidget;
import cc.blynk.server.core.model.widgets.ui.reporting.source.ReportDataStream;
import cc.blynk.server.core.model.widgets.ui.reporting.source.ReportSource;
import cc.blynk.server.core.model.widgets.ui.reporting.source.TileTemplateReportSource;
import cc.blynk.server.core.model.widgets.ui.reporting.type.DailyReport;
import cc.blynk.server.core.model.widgets.ui.reporting.type.ReportDurationType;
import cc.blynk.utils.FileUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static cc.blynk.integration.TestUtil.ok;
import static cc.blynk.integration.TestUtil.sleep;
import static cc.blynk.server.core.model.widgets.ui.reporting.ReportOutput.CSV_FILE_PER_DEVICE;
import static cc.blynk.server.core.model.widgets.ui.reporting.ReportOutput.CSV_FILE_PER_DEVICE_PER_PIN;
import static cc.blynk.server.core.model.widgets.ui.reporting.ReportOutput.MERGED_CSV;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * Names and content of the CSV files of the reports.
 *
 * Split from ReportingTest of the Blynk Project (created by Dmitriy
 * Dumanskiy) by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class ReportingCsvFileTest extends ReportingTestBase {

    @Test
    public void testFinalFileNameCSVPerDevicePerPin() throws Exception {
        Device device1 = new Device(2, "My Device2 with big name", BoardType.ESP8266);
        clientPair.appClient.createDevice(1, device1);

        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        long pointNow = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, pointNow);

        Path pinReportingDataPath20 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        FileUtils.write(pinReportingDataPath20, 1.11D, pointNow);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature,yes", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0, 2}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(2));

        //3 s upfront: the report runs at this second of the day; with less, a slow answer under load
        //made it already passed and moved the report to the next day
        long now = System.currentTimeMillis() + 3000;
        LocalTime localTime = LocalTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.of("UTC"));
        localTime = LocalTime.of(localTime.getHour(), localTime.getMinute());

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 2000);

        String date = reportDay(now, report);
        String filename = getUserName() + "_report_" + report.id + "_" + date + ".zip";
        String downloadUrl = "http://127.0.0.1:" + properties.getHttpPort() + "/" + filename;
        verify(holder.mailWrapper, timeout(6000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your daily DailyReport is ready"),
                eq(downloadUrl),
                eq("Report name: DailyReport<br>Period: Daily, at " + localTime));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_report_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        ZipFile zipFile = new ZipFile(result.toString());

        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        assertTrue(entries.hasMoreElements());

        ZipEntry entry = entries.nextElement();
        assertNotNull(entry);
        assertEquals("MyDevice_0_Temperatureyes.csv", entry.getName());

        ZipEntry entry2 = entries.nextElement();
        assertNotNull(entry2);
        assertEquals("MyDevice2withbig_2_Temperatureyes.csv", entry2.getName());

    }

    @Test
    public void testFinalFileNameCSVPerDevice() throws Exception {
        Device device1 = new Device(2, "My Device2 with big name", BoardType.ESP8266);
        clientPair.appClient.createDevice(1, device1);

        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        long pointNow = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, pointNow);

        Path pinReportingDataPath20 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        FileUtils.write(pinReportingDataPath20, 1.11D, pointNow);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, null, true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0, 2}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(2));

        //3 s upfront: the report runs at this second of the day; with less, a slow answer under load
        //made it already passed and moved the report to the next day
        long now = System.currentTimeMillis() + 3000;
        LocalTime localTime = LocalTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.of("UTC"));
        localTime = LocalTime.of(localTime.getHour(), localTime.getMinute());

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 2000);

        String date = reportDay(now, report);
        String filename = getUserName() + "_report_" + report.id + "_" + date + ".zip";
        String downloadUrl = "http://127.0.0.1:" + properties.getHttpPort() + "/" + filename;
        verify(holder.mailWrapper, timeout(6000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your daily DailyReport is ready"),
                eq(downloadUrl),
                eq("Report name: DailyReport<br>Period: Daily, at " + localTime));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_report_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        ZipFile zipFile = new ZipFile(result.toString());

        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        assertTrue(entries.hasMoreElements());

        ZipEntry entry = entries.nextElement();
        assertNotNull(entry);
        assertEquals("MyDevice_0.csv", entry.getName());

        ZipEntry entry2 = entries.nextElement();
        assertNotNull(entry2);
        assertEquals("MyDevice2withbig_2.csv", entry2.getName());

        String resultCsvString = readStringFromFirstZipEntry(result);
        assertNotNull(resultCsvString);

        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(pointNow));
        assertEquals(resultCsvString, nowFormatted + ",v1,1.11\n");
    }

    @Test
    public void testFinalFileNameCSVPerDeviceUtf8() throws Exception {
        Device device1 = new Device(2, "My Device2 with big name", BoardType.ESP8266);
        clientPair.appClient.createDevice(1, device1);

        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        long pointNow = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, pointNow);

        Path pinReportingDataPath20 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        FileUtils.write(pinReportingDataPath20, 1.11D, pointNow);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Мій датастрім", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0, 2}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(2));

        //3 s upfront: the report runs at this second of the day; with less, a slow answer under load
        //made it already passed and moved the report to the next day
        long now = System.currentTimeMillis() + 3000;
        LocalTime localTime = LocalTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.of("UTC"));
        localTime = LocalTime.of(localTime.getHour(), localTime.getMinute());

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 2000);

        String date = reportDay(now, report);
        String filename = getUserName() + "_report_" + report.id + "_" + date + ".zip";
        String downloadUrl = "http://127.0.0.1:" + properties.getHttpPort() + "/" + filename;
        verify(holder.mailWrapper, timeout(6000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your daily DailyReport is ready"),
                eq(downloadUrl),
                eq("Report name: DailyReport<br>Period: Daily, at " + localTime));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_report_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        ZipFile zipFile = new ZipFile(result.toString());

        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        assertTrue(entries.hasMoreElements());

        ZipEntry entry = entries.nextElement();
        assertNotNull(entry);
        assertEquals("MyDevice_0.csv", entry.getName());

        ZipEntry entry2 = entries.nextElement();
        assertNotNull(entry2);
        assertEquals("MyDevice2withbig_2.csv", entry2.getName());

        String resultCsvString = readStringFromFirstZipEntry(result);
        assertNotNull(resultCsvString);

        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(pointNow));
        assertEquals(nowFormatted + ",Мій датастрім,1.11\n", resultCsvString);
    }

    @Test
    public void testFinalFileNameCSVPerDevice2() throws Exception {
        Device device1 = new Device(2, "My Device2 with big name", BoardType.ESP8266);
        clientPair.appClient.createDevice(1, device1);

        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        Path pinReportingDataPath20 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 2, GraphGranularityType.MINUTE));
        long pointNow = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, pointNow);
        FileUtils.write(pinReportingDataPath20, 1.12D, pointNow);

        Path pinReportingDataPath12 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        Path pinReportingDataPath22 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 2, GraphGranularityType.MINUTE));
        FileUtils.write(pinReportingDataPath12, 1.13D, pointNow);
        FileUtils.write(pinReportingDataPath22, 1.14D, pointNow);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, null, true);
        ReportDataStream reportDataStream2 = new ReportDataStream((short) 2, PinType.VIRTUAL, null, true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream, reportDataStream2},
                1,
                new int[] {0, 2}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(2));

        //3 s upfront: the report runs at this second of the day; with less, a slow answer under load
        //made it already passed and moved the report to the next day
        long now = System.currentTimeMillis() + 3000;
        LocalTime localTime = LocalTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.of("UTC"));
        localTime = LocalTime.of(localTime.getHour(), localTime.getMinute());

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 2000);

        String date = reportDay(now, report);
        String filename = getUserName() + "_report_" + report.id + "_" + date + ".zip";
        String downloadUrl = "http://127.0.0.1:" + properties.getHttpPort() + "/" + filename;
        verify(holder.mailWrapper, timeout(6000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your daily DailyReport is ready"),
                eq(downloadUrl),
                eq("Report name: DailyReport<br>Period: Daily, at " + localTime));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_report_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        ZipFile zipFile = new ZipFile(result.toString());

        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        assertTrue(entries.hasMoreElements());

        ZipEntry entry = entries.nextElement();
        assertNotNull(entry);
        assertEquals("MyDevice_0.csv", entry.getName());

        ZipEntry entry2 = entries.nextElement();
        assertNotNull(entry2);
        assertEquals("MyDevice2withbig_2.csv", entry2.getName());

        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(pointNow));

        String resultCsvString = readStringFromZipEntry(zipFile, entry);
        assertNotNull(resultCsvString);
        assertEquals(resultCsvString, nowFormatted + ",v1,1.11\n" + nowFormatted + ",v2,1.12\n");

        String resultCsvString2 = readStringFromZipEntry(zipFile, entry2);
        assertNotNull(resultCsvString2);
        assertEquals(resultCsvString2, nowFormatted + ",v1,1.13\n" + nowFormatted + ",v2,1.14\n");
    }

    @Test
    public void testFinalFileNameCSVPerDeviceUnicode() throws Exception {
        Device device1 = new Device(2, "Мій девайс", BoardType.ESP8266);
        clientPair.appClient.createDevice(1, device1);

        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        long pointNow = System.currentTimeMillis();

        Path pinReportingDataPath12 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        Path pinReportingDataPath22 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 2, GraphGranularityType.MINUTE));
        FileUtils.write(pinReportingDataPath12, 1.13D, pointNow);
        FileUtils.write(pinReportingDataPath22, 1.14D, pointNow);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, null, true);
        ReportDataStream reportDataStream2 = new ReportDataStream((short) 2, PinType.VIRTUAL, null, true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream, reportDataStream2},
                1,
                new int[] {2}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(2));

        //3 s upfront: the report runs at this second of the day; with less, a slow answer under load
        //made it already passed and moved the report to the next day
        long now = System.currentTimeMillis() + 3000;
        LocalTime localTime = LocalTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.of("UTC"));
        localTime = LocalTime.of(localTime.getHour(), localTime.getMinute());

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 2000);

        String date = reportDay(now, report);
        String filename = getUserName() + "_report_" + report.id + "_" + date + ".zip";
        String downloadUrl = "http://127.0.0.1:" + properties.getHttpPort() + "/" + filename;
        verify(holder.mailWrapper, timeout(6000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your daily DailyReport is ready"),
                eq(downloadUrl),
                eq("Report name: DailyReport<br>Period: Daily, at " + localTime));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_report_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        ZipFile zipFile = new ZipFile(result.toString());

        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        assertTrue(entries.hasMoreElements());

        ZipEntry entry = entries.nextElement();
        assertNotNull(entry);
        assertEquals("Мійдевайс_2.csv", entry.getName());

        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(pointNow));

        String resultCsvString = readStringFromZipEntry(zipFile, entry);
        assertNotNull(resultCsvString);
        assertEquals(nowFormatted + ",v1,1.13\n" + nowFormatted + ",v2,1.14\n", resultCsvString);
    }

    @Test
    public void testFinalFileNameCSVPerDevice2DataStreamWithName() throws Exception {
        Device device1 = new Device(2, "My Device2 with big name", BoardType.ESP8266);
        clientPair.appClient.createDevice(1, device1);

        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        Path pinReportingDataPath20 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 2, GraphGranularityType.MINUTE));
        long pointNow = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, pointNow);
        FileUtils.write(pinReportingDataPath20, 1.12D, pointNow);

        Path pinReportingDataPath12 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        Path pinReportingDataPath22 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 2, GraphGranularityType.MINUTE));
        FileUtils.write(pinReportingDataPath12, 1.13D, pointNow);
        FileUtils.write(pinReportingDataPath22, 1.14D, pointNow);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportDataStream reportDataStream2 = new ReportDataStream((short) 2, PinType.VIRTUAL, "Humidity", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream, reportDataStream2},
                1,
                new int[] {0, 2}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(2));

        //3 s upfront: the report runs at this second of the day; with less, a slow answer under load
        //made it already passed and moved the report to the next day
        long now = System.currentTimeMillis() + 3000;
        LocalTime localTime = LocalTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.of("UTC"));
        localTime = LocalTime.of(localTime.getHour(), localTime.getMinute());

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 2000);

        String date = reportDay(now, report);
        String filename = getUserName() + "_report_" + report.id + "_" + date + ".zip";
        String downloadUrl = "http://127.0.0.1:" + properties.getHttpPort() + "/" + filename;
        verify(holder.mailWrapper, timeout(6000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your daily DailyReport is ready"),
                eq(downloadUrl),
                eq("Report name: DailyReport<br>Period: Daily, at " + localTime));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_report_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        ZipFile zipFile = new ZipFile(result.toString());

        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        assertTrue(entries.hasMoreElements());

        ZipEntry entry = entries.nextElement();
        assertNotNull(entry);
        assertEquals("MyDevice_0.csv", entry.getName());

        ZipEntry entry2 = entries.nextElement();
        assertNotNull(entry2);
        assertEquals("MyDevice2withbig_2.csv", entry2.getName());

        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(pointNow));

        String resultCsvString = readStringFromZipEntry(zipFile, entry);
        assertNotNull(resultCsvString);
        assertEquals(resultCsvString, nowFormatted + ",Temperature,1.11\n" + nowFormatted + ",Humidity,1.12\n");

        String resultCsvString2 = readStringFromZipEntry(zipFile, entry2);
        assertNotNull(resultCsvString2);
        assertEquals(resultCsvString2, nowFormatted + ",Temperature,1.13\n" + nowFormatted + ",Humidity,1.14\n");
    }

    @Test
    public void testFinalFileNameCSVMerged2DataStreamWithName() throws Exception {
        Device device1 = new Device(2, "My Device2 with big name", BoardType.ESP8266);
        clientPair.appClient.createDevice(1, device1);

        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        Path pinReportingDataPath20 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 2, GraphGranularityType.MINUTE));
        long pointNow = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, pointNow);
        FileUtils.write(pinReportingDataPath20, 1.12D, pointNow);

        Path pinReportingDataPath12 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        Path pinReportingDataPath22 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 2, GraphGranularityType.MINUTE));
        FileUtils.write(pinReportingDataPath12, 1.13D, pointNow);
        FileUtils.write(pinReportingDataPath22, 1.14D, pointNow);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportDataStream reportDataStream2 = new ReportDataStream((short) 2, PinType.VIRTUAL, "Humidity", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream, reportDataStream2},
                1,
                new int[] {0, 2}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(2));

        //3 s upfront: the report runs at this second of the day; with less, a slow answer under load
        //made it already passed and moved the report to the next day
        long now = System.currentTimeMillis() + 3000;
        LocalTime localTime = LocalTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.of("UTC"));
        localTime = LocalTime.of(localTime.getHour(), localTime.getMinute());

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, MERGED_CSV,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 2000);

        String date = reportDay(now, report);
        String filename = getUserName() + "_report_" + report.id + "_" + date + ".zip";
        String downloadUrl = "http://127.0.0.1:" + properties.getHttpPort() + "/" + filename;
        verify(holder.mailWrapper, timeout(6000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your daily DailyReport is ready"),
                eq(downloadUrl),
                eq("Report name: DailyReport<br>Period: Daily, at " + localTime));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_report_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        ZipFile zipFile = new ZipFile(result.toString());

        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        assertTrue(entries.hasMoreElements());

        ZipEntry entry = entries.nextElement();
        assertNotNull(entry);
        assertEquals("DailyReport.csv", entry.getName());

        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(pointNow));

        String resultCsvString = readStringFromZipEntry(zipFile, entry);
        assertNotNull(resultCsvString);
        assertEquals(resultCsvString, nowFormatted + ",Temperature,My Device,1.11\n" + nowFormatted + ",Humidity,My Device,1.12\n"
                +                     nowFormatted + ",Temperature,My Device2 with big name,1.13\n" + nowFormatted + ",Humidity,My Device2 with big name,1.14\n");
    }

    @Test
    public void testFinalFileNameCSVMerged2DataStreamWithNameCorrectEscaping() throws Exception {
        Device device1 = new Device(2, "My Device2 with \"big\" name", BoardType.ESP8266);
        clientPair.appClient.createDevice(1, device1);

        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        Path pinReportingDataPath20 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 2, GraphGranularityType.MINUTE));
        long pointNow = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, pointNow);
        FileUtils.write(pinReportingDataPath20, 1.12D, pointNow);

        Path pinReportingDataPath12 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        Path pinReportingDataPath22 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 2, GraphGranularityType.MINUTE));
        FileUtils.write(pinReportingDataPath12, 1.13D, pointNow);
        FileUtils.write(pinReportingDataPath22, 1.14D, pointNow);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportDataStream reportDataStream2 = new ReportDataStream((short) 2, PinType.VIRTUAL, "Humidity", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream, reportDataStream2},
                1,
                new int[] {0, 2}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(2));

        //3 s upfront: the report runs at this second of the day; with less, a slow answer under load
        //made it already passed and moved the report to the next day
        long now = System.currentTimeMillis() + 3000;
        LocalTime localTime = LocalTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.of("UTC"));
        localTime = LocalTime.of(localTime.getHour(), localTime.getMinute());

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, MERGED_CSV,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 2000);

        String date = reportDay(now, report);
        String filename = getUserName() + "_report_" + report.id + "_" + date + ".zip";
        String downloadUrl = "http://127.0.0.1:" + properties.getHttpPort() + "/" + filename;
        verify(holder.mailWrapper, timeout(6000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your daily DailyReport is ready"),
                eq(downloadUrl),
                eq("Report name: DailyReport<br>Period: Daily, at " + localTime));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_report_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        ZipFile zipFile = new ZipFile(result.toString());

        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        assertTrue(entries.hasMoreElements());

        ZipEntry entry = entries.nextElement();
        assertNotNull(entry);
        assertEquals("DailyReport.csv", entry.getName());

        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(pointNow));

        String resultCsvString = readStringFromZipEntry(zipFile, entry);
        assertNotNull(resultCsvString);
        assertEquals(resultCsvString, nowFormatted + ",Temperature,My Device,1.11\n" + nowFormatted + ",Humidity,My Device,1.12\n"
                +                     nowFormatted + ",Temperature,\"My Device2 with \"\"big\"\" name\",1.13\n" + nowFormatted + ",Humidity,\"My Device2 with \"\"big\"\" name\",1.14\n");
    }

    @Test
    public void testFinalFileNameCSVMerged2DataStreamWithNameCorrectEscaping2() throws Exception {
        Device device1 = new Device(2, "My Device2 with, big name", BoardType.ESP8266);
        clientPair.appClient.createDevice(1, device1);

        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        Path pinReportingDataPath20 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 2, GraphGranularityType.MINUTE));
        long pointNow = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, pointNow);
        FileUtils.write(pinReportingDataPath20, 1.12D, pointNow);

        Path pinReportingDataPath12 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        Path pinReportingDataPath22 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.VIRTUAL, (short) 2, GraphGranularityType.MINUTE));
        FileUtils.write(pinReportingDataPath12, 1.13D, pointNow);
        FileUtils.write(pinReportingDataPath22, 1.14D, pointNow);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportDataStream reportDataStream2 = new ReportDataStream((short) 2, PinType.VIRTUAL, "Humidity", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream, reportDataStream2},
                1,
                new int[] {0, 2}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(2));

        //3 s upfront: the report runs at this second of the day; with less, a slow answer under load
        //made it already passed and moved the report to the next day
        long now = System.currentTimeMillis() + 3000;
        LocalTime localTime = LocalTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.of("UTC"));
        localTime = LocalTime.of(localTime.getHour(), localTime.getMinute());

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, MERGED_CSV,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 2000);

        String date = reportDay(now, report);
        String filename = getUserName() + "_report_" + report.id + "_" + date + ".zip";
        String downloadUrl = "http://127.0.0.1:" + properties.getHttpPort() + "/" + filename;
        verify(holder.mailWrapper, timeout(6000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your daily DailyReport is ready"),
                eq(downloadUrl),
                eq("Report name: DailyReport<br>Period: Daily, at " + localTime));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_report_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        ZipFile zipFile = new ZipFile(result.toString());

        Enumeration<? extends ZipEntry> entries = zipFile.entries();
        assertTrue(entries.hasMoreElements());

        ZipEntry entry = entries.nextElement();
        assertNotNull(entry);
        assertEquals("DailyReport.csv", entry.getName());

        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(pointNow));

        String resultCsvString = readStringFromZipEntry(zipFile, entry);
        assertNotNull(resultCsvString);
        assertEquals(resultCsvString, nowFormatted + ",Temperature,My Device,1.11\n" + nowFormatted + ",Humidity,My Device,1.12\n"
                +                     nowFormatted + ",Temperature,\"My Device2 with, big name\",1.13\n" + nowFormatted + ",Humidity,\"My Device2 with, big name\",1.14\n");
    }

    //day in the name of the report file: the one of the run, 3 s ahead. LocalDate.now() gave the day
    //before when the test started in the last seconds before midnight in the time zone of the report
    private static String reportDay(long runAt, Report report) {
        return LocalDate.ofInstant(Instant.ofEpochMilli(runAt), report.tzName).toString();
    }

}
