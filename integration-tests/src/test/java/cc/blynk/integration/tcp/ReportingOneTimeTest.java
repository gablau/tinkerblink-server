package cc.blynk.integration.tcp;

import cc.blynk.server.core.dao.ReportingDiskDao;
import cc.blynk.server.core.model.enums.PinType;
import cc.blynk.server.core.model.serialization.JsonParser;
import cc.blynk.server.core.model.widgets.outputs.graph.GraphGranularityType;
import cc.blynk.server.core.model.widgets.ui.reporting.Format;
import cc.blynk.server.core.model.widgets.ui.reporting.Report;
import cc.blynk.server.core.model.widgets.ui.reporting.ReportResult;
import cc.blynk.server.core.model.widgets.ui.reporting.ReportingWidget;
import cc.blynk.server.core.model.widgets.ui.reporting.source.ReportDataStream;
import cc.blynk.server.core.model.widgets.ui.reporting.source.ReportSource;
import cc.blynk.server.core.model.widgets.ui.reporting.source.TileTemplateReportSource;
import cc.blynk.server.core.model.widgets.ui.reporting.type.DayOfMonth;
import cc.blynk.server.core.model.widgets.ui.reporting.type.MonthlyReport;
import cc.blynk.server.core.model.widgets.ui.reporting.type.OneTimeReport;
import cc.blynk.server.core.model.widgets.ui.reporting.type.ReportDurationType;
import cc.blynk.server.core.protocol.model.messages.ResponseMessage;
import cc.blynk.utils.AppNameUtil;
import cc.blynk.utils.FileUtils;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.TimeUnit;

import static cc.blynk.integration.TestUtil.illegalCommandBody;
import static cc.blynk.integration.TestUtil.ok;
import static cc.blynk.integration.TestUtil.sleep;
import static cc.blynk.server.core.model.widgets.ui.reporting.ReportOutput.CSV_FILE_PER_DEVICE_PER_PIN;
import static cc.blynk.server.core.model.widgets.ui.reporting.ReportResult.OK;
import static cc.blynk.server.core.protocol.enums.Response.QUOTA_LIMIT;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * One-time and expired reports.
 *
 * Split from ReportingTest of the Blynk Project (created by Dmitriy
 * Dumanskiy) by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class ReportingOneTimeTest extends ReportingTestBase {

    @Test
    public void testOneTimeReportIsTriggered() throws Exception {
        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        long now = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, now);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(1));

        Report report = new Report(1, "OneTime Report",
                new ReportSource[] {reportSource},
                new OneTimeReport(TimeUnit.DAYS.toMillis(1)), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);

        clientPair.appClient.createReport(1, report);
        report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals(0, report.lastReportAt);

        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"),
                any(),
                any(),
                any());

        clientPair.appClient.exportReport(1, 1);
        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals((double) System.currentTimeMillis(), report.lastReportAt, 2000);
        assertEquals(OK, report.lastRunResult);

        String date = LocalDate.now(report.tzName).toString();
        String filename = getUserName() + "_Blynk_" + report.id + "_" + date + ".zip";
        verify(holder.mailWrapper, timeout(3000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your one time OneTime Report is ready"),
                eq("http://127.0.0.1:" + properties.getHttpPort() + "/" + filename),
                eq("Report name: OneTime Report<br>Period: One time"));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(1, holder.reportScheduler.getTaskCount());
        assertEquals(0, holder.reportScheduler.map.size());
        assertEquals(0, holder.reportScheduler.getActiveCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_" + AppNameUtil.BLYNK + "_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        String resultCsvString = readStringFromFirstZipEntry(result);
        assertNotNull(resultCsvString);
        String[] split = resultCsvString.split("[,\n]");
        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(now));
        assertEquals(nowFormatted, split[0]);
        assertEquals(1.11D, Double.parseDouble(split[1]), 0.0001);
    }

    @Test
    public void testOneTimeReportWithWrongSources() throws Exception {
        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        long now = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, now);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0}
        );
        ReportSource reportSource2 = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(1));

        Report report = new Report(1, "OneTime Report",
                new ReportSource[] {reportSource, reportSource2},
                new OneTimeReport(TimeUnit.DAYS.toMillis(1)), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);

        clientPair.appClient.createReport(1, report);
        report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals(0, report.lastReportAt);

        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"),
                any(),
                any(),
                any());

        clientPair.appClient.exportReport(1, 1);
        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals((double) System.currentTimeMillis(), report.lastReportAt, 2000);
        assertEquals(OK, report.lastRunResult);

        String date = LocalDate.now(report.tzName).toString();
        String filename = getUserName() + "_Blynk_" + report.id + "_" + date + ".zip";
        verify(holder.mailWrapper, timeout(3000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your one time OneTime Report is ready"),
                eq("http://127.0.0.1:" + properties.getHttpPort() + "/" + filename),
                eq("Report name: OneTime Report<br>Period: One time"));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(1, holder.reportScheduler.getTaskCount());
        assertEquals(0, holder.reportScheduler.map.size());
        assertEquals(0, holder.reportScheduler.getActiveCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_" + AppNameUtil.BLYNK + "_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        String resultCsvString = readStringFromFirstZipEntry(result);
        assertNotNull(resultCsvString);
        String[] split = resultCsvString.split("[,\n]");
        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(now));
        assertEquals(nowFormatted, split[0]);
        assertEquals(1.11D, Double.parseDouble(split[1]), 0.0001);
    }

    @Test
    public void testMultipleReceiversFroOneTimeReport() throws Exception {
        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        long now = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, now);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(1));

        Report report = new Report(1, "OneTime Report",
                new ReportSource[] {reportSource},
                new OneTimeReport(TimeUnit.DAYS.toMillis(1)), "test@gmail.com,test2@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);

        clientPair.appClient.createReport(1, report);
        report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals(0, report.lastReportAt);

        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com,test2@gmail.com"),
                any(),
                any(),
                any());

        clientPair.appClient.exportReport(1, 1);
        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals((double) System.currentTimeMillis(), report.lastReportAt, 2000);
        assertEquals(OK, report.lastRunResult);

        String date = LocalDate.now(report.tzName).toString();
        String filename = getUserName() + "_Blynk_" + report.id + "_" + date + ".zip";
        verify(holder.mailWrapper, timeout(3000)).sendReportEmail(eq("test@gmail.com,test2@gmail.com"),
                eq("Your one time OneTime Report is ready"),
                eq("http://127.0.0.1:" + properties.getHttpPort() + "/" + filename),
                eq("Report name: OneTime Report<br>Period: One time"));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(1, holder.reportScheduler.getTaskCount());
        assertEquals(0, holder.reportScheduler.map.size());
        assertEquals(0, holder.reportScheduler.getActiveCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_" + AppNameUtil.BLYNK + "_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        String resultCsvString = readStringFromFirstZipEntry(result);
        assertNotNull(resultCsvString);
        String[] split = resultCsvString.split("[,\n]");
        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(now));
        assertEquals(nowFormatted, split[0]);
        assertEquals(1.11D, Double.parseDouble(split[1]), 0.0001);
    }

    @Test
    public void testStreamsAreCorrectlyFiltered() throws Exception {
        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath11 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        Path pinReportingDataPath12 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 2, GraphGranularityType.MINUTE));
        long now = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath11, 1.11D, now);
        FileUtils.write(pinReportingDataPath12, 1.12D, now);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportDataStream reportDataStream2 = new ReportDataStream((short) 2, PinType.VIRTUAL, "Temperature2", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream, reportDataStream2},
                1,
                new int[] {0}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(1));

        reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", false);
        Report report = new Report(1, "OneTime Report",
                new ReportSource[] {new TileTemplateReportSource(
                        new ReportDataStream[] {reportDataStream, reportDataStream2},
                        1,
                        new int[] {0}
                )},
                new OneTimeReport(TimeUnit.DAYS.toMillis(1)), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);

        clientPair.appClient.createReport(1, report);
        report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals(0, report.lastReportAt);

        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"),
                any(),
                any(),
                any());

        clientPair.appClient.exportReport(1, 1);
        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals((double) System.currentTimeMillis(), report.lastReportAt, 2000);
        assertEquals(OK, report.lastRunResult);

        String date = LocalDate.now(report.tzName).toString();
        String filename = getUserName() + "_Blynk_" + report.id + "_" + date + ".zip";
        verify(holder.mailWrapper, timeout(3000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your one time OneTime Report is ready"),
                eq("http://127.0.0.1:" + properties.getHttpPort() + "/" + filename),
                eq("Report name: OneTime Report<br>Period: One time"));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(1, holder.reportScheduler.getTaskCount());
        assertEquals(0, holder.reportScheduler.map.size());
        assertEquals(0, holder.reportScheduler.getActiveCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_" + AppNameUtil.BLYNK + "_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        String resultCsvString = readStringFromFirstZipEntry(result);
        assertNotNull(resultCsvString);
        String[] split = resultCsvString.split("[,\n]");
        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(now));
        assertEquals(2, split.length);
        assertEquals(nowFormatted, split[0]);
        assertEquals(1.12D, Double.parseDouble(split[1]), 0.0001);
    }

    @Test
    public void testExportIsLimited() throws Exception {
        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        long now = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, now);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(1));

        Report report = new Report(1, "OneTime Report",
                new ReportSource[] {reportSource},
                new OneTimeReport(TimeUnit.DAYS.toMillis(1)), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);

        clientPair.appClient.createReport(1, report);
        report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals(0, report.lastReportAt);

        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"),
                any(),
                any(),
                any());

        clientPair.appClient.exportReport(1, 1);
        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals((double) System.currentTimeMillis(), report.lastReportAt, 2000);
        assertEquals(OK, report.lastRunResult);

        clientPair.appClient.exportReport(1, 1);
        clientPair.appClient.verifyResult(new ResponseMessage(4, QUOTA_LIMIT));
    }

    @Test
    public void testOneTimeReportIsTriggeredWithAnotherFormat() throws Exception {
        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        long now = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, now);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(1));

        Report report = new Report(1, "OneTime Report",
                new ReportSource[] {reportSource},
                new OneTimeReport(TimeUnit.DAYS.toMillis(1)), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN,
                Format.TS, ZoneId.of("UTC"), 0, 0, null);

        clientPair.appClient.createReport(1, report);
        report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals(0, report.lastReportAt);

        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"),
                any(),
                any(),
                any());

        clientPair.appClient.exportReport(1, 1);
        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals((double) System.currentTimeMillis(), report.lastReportAt, 2000);
        assertEquals(OK, report.lastRunResult);

        String date = LocalDate.now(report.tzName).toString();
        String filename = getUserName() + "_Blynk_" + report.id + "_" + date + ".zip";
        verify(holder.mailWrapper, timeout(3000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your one time OneTime Report is ready"),
                eq("http://127.0.0.1:" + properties.getHttpPort() + "/" + filename),
                eq("Report name: OneTime Report<br>Period: One time"));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(1, holder.reportScheduler.getTaskCount());
        assertEquals(0, holder.reportScheduler.map.size());
        assertEquals(0, holder.reportScheduler.getActiveCount());

        Path result = Paths.get(FileUtils.CSV_DIR,
                getUserName() + "_" + AppNameUtil.BLYNK + "_" + report.id + "_" + date + ".zip");
        assertTrue(Files.exists(result));
        String resultCsvString = readStringFromFirstZipEntry(result);
        assertNotNull(resultCsvString);
        String[] split = resultCsvString.split("[,\n]");
        assertEquals((double) now, Long.parseLong(split[0]), 2000);
        assertEquals(1.11D, Double.parseDouble(split[1]), 0.0001);
    }

    @Test
    public void testOneTimeReportIsTriggeredWithCustomJson() throws Exception {
        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(1));

        clientPair.appClient.createReport(1, "{\"id\":12838,\"name\":\"Report\",\"reportSources\":[{\"type\":\"TILE_TEMPLATE\",\"templateId\":11844,\"deviceIds\":[0],\"reportDataStreams\":[{\"pin\":1,\"pinType\":\"VIRTUAL\",\"label\":\"Temperature\",\"isSelected\":true},{\"pin\":0,\"pinType\":\"VIRTUAL\",\"label\":\"Humidity\",\"isSelected\":true},{\"pin\":2,\"pinType\":\"VIRTUAL\",\"label\":\"Heat\",\"isSelected\":true}]}],\"reportType\":{\"type\":\"ONE_TIME\",\"rangeMillis\":86400000},\"recipients\":\"alexkipar@gmail.com\",\"granularityType\":\"HOURLY\",\"isActive\":true,\"reportOutput\":\"CSV_FILE_PER_DEVICE_PER_PIN\",\"tzName\":\"Europe/Kiev\",\"nextReportAt\":0,\"lastReportAt\":1528309698795,\"lastRunResult\":\"ERROR\"}");
        Report report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);

        clientPair.appClient.exportReport(1, 12838);
        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals((double) System.currentTimeMillis(), report.lastReportAt, 2000);
        assertEquals(ReportResult.NO_DATA, report.lastRunResult);
    }

    @Test
    public void testOneTimeReportIsTriggeredAndNoData() throws Exception {
        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(1));

        Report report = new Report(1, "OneTime Report",
                new ReportSource[] {reportSource},
                new OneTimeReport(TimeUnit.DAYS.toMillis(1)), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN, null, ZoneId.of("UTC"), 0, 0, null);

        clientPair.appClient.createReport(1, report);
        report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals(0, report.lastReportAt);

        clientPair.appClient.exportReport(1, 1);
        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals((double) System.currentTimeMillis(), report.lastReportAt, 2000);
        assertEquals(ReportResult.NO_DATA, report.lastRunResult);

        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"),
                any(),
                any(),
                any());
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(1, holder.reportScheduler.getTaskCount());
        assertEquals(0, holder.reportScheduler.map.size());
        assertEquals(0, holder.reportScheduler.getActiveCount());
    }

    @Test
    public void testOneTimeReportIsTriggeredAndNoData2() throws Exception {
        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        FileUtils.write(pinReportingDataPath10, 1.11D, 111111);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(1));

        Report report = new Report(1, "OneTime Report",
                new ReportSource[] {reportSource},
                new OneTimeReport(TimeUnit.DAYS.toMillis(1)), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN, null, ZoneId.of("UTC"), 0, 0, null);

        clientPair.appClient.createReport(1, report);
        report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals(0, report.lastReportAt);

        clientPair.appClient.exportReport(1, 1);
        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals(0, report.nextReportAt);
        assertEquals((double) System.currentTimeMillis(), report.lastReportAt, 2000);
        assertEquals(ReportResult.NO_DATA, report.lastRunResult);

        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"),
                any(),
                any(),
                any());
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(1, holder.reportScheduler.getTaskCount());
        assertEquals(0, holder.reportScheduler.map.size());
        assertEquals(0, holder.reportScheduler.getActiveCount());
    }

    @Test
    public void testExpiredReportIsNotAddedToTheProject() throws Exception {
        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.id = 222222;
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(1));

        long now = System.currentTimeMillis() + 1500;

        Report report = new Report(1, "MonthlyReport",
                new ReportSource[] {reportSource},
                new MonthlyReport(now, ReportDurationType.CUSTOM, now, now, DayOfMonth.FIRST), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN, null, ZoneId.of("UTC"), 0, 0, null);

        clientPair.appClient.createReport(1, report);
        clientPair.appClient.verifyResult(illegalCommandBody(2));

        clientPair.appClient.getWidget(1, 222222);
        ReportingWidget reportingWidget2 = (ReportingWidget) JsonParser.parseWidget(clientPair.appClient.getBody(3), 0);
        assertNotNull(reportingWidget2);
        assertEquals(0, reportingWidget2.reports.length);

        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"),
                any(),
                any(),
                any());
        sleep(200);
        assertEquals(0, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(0, holder.reportScheduler.getTaskCount());
        assertEquals(0, holder.reportScheduler.map.size());
        assertEquals(0, holder.reportScheduler.getActiveCount());
    }

    @Test
    public void testExpiredReportIsNotAddedToTheProject2() throws Exception {
        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, "Temperature", true);
        ReportSource reportSource = new TileTemplateReportSource(
                new ReportDataStream[] {reportDataStream},
                1,
                new int[] {0}
        );

        ReportingWidget reportingWidget = new ReportingWidget();
        reportingWidget.id = 222222;
        reportingWidget.height = 1;
        reportingWidget.width = 1;
        reportingWidget.reportSources = new ReportSource[] {
                reportSource
        };

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(1));

        long now = System.currentTimeMillis() + 1500;

        Report report = new Report(1, "MonthlyReport",
                new ReportSource[] {reportSource},
                new MonthlyReport(now, ReportDurationType.CUSTOM, now, now + 30L * 86400_000, DayOfMonth.FIRST), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN, null, ZoneId.of("UTC"), 0, 0, null);

        clientPair.appClient.createReport(1, report);
        report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);

        report = new Report(1, "MonthlyReport2",
                new ReportSource[] {reportSource},
                new MonthlyReport(now, ReportDurationType.CUSTOM, now, now, DayOfMonth.FIRST), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN, null, ZoneId.of("UTC"), 0, 0, null);

        clientPair.appClient.updateReport(1, report);
        clientPair.appClient.verifyResult(illegalCommandBody(3));

        clientPair.appClient.getWidget(1, 222222);
        ReportingWidget reportingWidget2 = (ReportingWidget) JsonParser.parseWidget(clientPair.appClient.getBody(4), 0);
        assertNotNull(reportingWidget2);
        assertEquals(1, reportingWidget2.reports.length);
        assertEquals("MonthlyReport", reportingWidget2.reports[0].name);
    }

}
