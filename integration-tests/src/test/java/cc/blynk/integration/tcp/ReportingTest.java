package cc.blynk.integration.tcp;

import cc.blynk.server.core.dao.ReportingDiskDao;
import cc.blynk.server.core.model.DashBoard;
import cc.blynk.server.core.model.device.BoardType;
import cc.blynk.server.core.model.device.Device;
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
import cc.blynk.server.core.model.widgets.ui.reporting.type.DailyReport;
import cc.blynk.server.core.model.widgets.ui.reporting.type.OneTimeReport;
import cc.blynk.server.core.model.widgets.ui.reporting.type.ReportDurationType;
import cc.blynk.utils.FileUtils;
import org.asynchttpclient.AsyncHttpClient;
import org.asynchttpclient.DefaultAsyncHttpClient;
import org.asynchttpclient.DefaultAsyncHttpClientConfig;
import org.asynchttpclient.Response;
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
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static cc.blynk.integration.TestUtil.illegalCommand;
import static cc.blynk.integration.TestUtil.ok;
import static cc.blynk.integration.TestUtil.reportZip;
import static cc.blynk.integration.TestUtil.sleep;
import static cc.blynk.integration.TestUtil.withRandomPart;
import static cc.blynk.integration.TestUtil.notAllowed;
import static cc.blynk.server.core.model.widgets.ui.reporting.ReportOutput.CSV_FILE_PER_DEVICE;
import static cc.blynk.server.core.model.widgets.ui.reporting.ReportOutput.CSV_FILE_PER_DEVICE_PER_PIN;
import static cc.blynk.server.core.model.widgets.ui.reporting.ReportResult.EXPIRED;
import static cc.blynk.server.core.model.widgets.ui.reporting.ReportResult.OK;
import static cc.blynk.server.core.protocol.enums.Command.GET_ENERGY;
import static cc.blynk.server.core.protocol.model.messages.MessageFactory.produce;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.matches;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * Device data deletion, report CRUD and daily reports.
 *
 * Modified by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class ReportingTest extends ReportingTestBase {

    @Test
    public void testDeleteAllDeviceData() throws Exception {
        Device device1 = new Device(2, "My Device2", BoardType.ESP8266);
        clientPair.appClient.createDevice(1, device1);

        String tempDir = holder.props.getProperty("data.folder");

        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }

        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.DIGITAL, (short) 8, GraphGranularityType.MINUTE));
        Path pinReportingDataPath11 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.DIGITAL, (short) 8, GraphGranularityType.HOURLY));
        Path pinReportingDataPath12 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.DIGITAL, (short) 8, GraphGranularityType.DAILY));

        Path pinReportingDataPath20 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.DIGITAL, (short) 8, GraphGranularityType.MINUTE));

        FileUtils.write(pinReportingDataPath10, 1.11D, 1111111);
        FileUtils.write(pinReportingDataPath11, 1.11D, 1111111);
        FileUtils.write(pinReportingDataPath12, 1.11D, 1111111);
        FileUtils.write(pinReportingDataPath20, 1.22D, 2222222);

        clientPair.appClient.send("deleteDeviceData 1-*");
        clientPair.appClient.verifyResult(ok(2));

        assertTrue(Files.notExists(pinReportingDataPath10));
        assertTrue(Files.notExists(pinReportingDataPath11));
        assertTrue(Files.notExists(pinReportingDataPath12));
        assertTrue(Files.notExists(pinReportingDataPath20));
    }

    @Test
    public void testDeleteDeviceDataFor1Device() throws Exception {
        Device device1 = new Device(2, "My Device2", BoardType.ESP8266);
        clientPair.appClient.createDevice(1, device1);

        String tempDir = holder.props.getProperty("data.folder");

        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }

        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.DIGITAL, (short) 8, GraphGranularityType.MINUTE));
        Path pinReportingDataPath11 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.DIGITAL, (short) 8, GraphGranularityType.HOURLY));
        Path pinReportingDataPath12 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.DIGITAL, (short) 8, GraphGranularityType.DAILY));

        Path pinReportingDataPath20 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.DIGITAL, (short) 8, GraphGranularityType.MINUTE));

        FileUtils.write(pinReportingDataPath10, 1.11D, 1111111);
        FileUtils.write(pinReportingDataPath11, 1.11D, 1111111);
        FileUtils.write(pinReportingDataPath12, 1.11D, 1111111);
        FileUtils.write(pinReportingDataPath20, 1.22D, 2222222);

        clientPair.appClient.deleteDeviceData(1, 2);
        clientPair.appClient.verifyResult(ok(2));

        assertTrue(Files.exists(pinReportingDataPath10));
        assertTrue(Files.exists(pinReportingDataPath11));
        assertTrue(Files.exists(pinReportingDataPath12));
        assertTrue(Files.notExists(pinReportingDataPath20));
    }

    @Test
    public void testDeleteDeviceDataForSpecificPin() throws Exception {
        Device device1 = new Device(2, "My Device2", BoardType.ESP8266);
        clientPair.appClient.createDevice(1, device1);

        String tempDir = holder.props.getProperty("data.folder");

        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }

        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.DIGITAL, (short) 8, GraphGranularityType.MINUTE));
        Path pinReportingDataPath11 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.DIGITAL, (short) 8, GraphGranularityType.HOURLY));
        Path pinReportingDataPath12 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.DIGITAL, (short) 8, GraphGranularityType.DAILY));
        Path pinReportingDataPath13 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 9, GraphGranularityType.DAILY));

        Path pinReportingDataPath20 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 2, PinType.DIGITAL, (short) 8, GraphGranularityType.MINUTE));

        FileUtils.write(pinReportingDataPath10, 1.11D, 1111111);
        FileUtils.write(pinReportingDataPath11, 1.11D, 1111111);
        FileUtils.write(pinReportingDataPath12, 1.11D, 1111111);
        FileUtils.write(pinReportingDataPath13, 1.11D, 1111111);
        FileUtils.write(pinReportingDataPath20, 1.22D, 2222222);

        clientPair.appClient.deleteDeviceData(1, 2, "d8");
        clientPair.appClient.verifyResult(ok(2));

        assertTrue(Files.exists(pinReportingDataPath10));
        assertTrue(Files.exists(pinReportingDataPath11));
        assertTrue(Files.exists(pinReportingDataPath12));
        assertTrue(Files.exists(pinReportingDataPath13));
        assertTrue(Files.notExists(pinReportingDataPath20));

        clientPair.appClient.deleteDeviceData(1, 0, "d8", "v9");
        clientPair.appClient.verifyResult(ok(3));

        assertTrue(Files.notExists(pinReportingDataPath10));
        assertTrue(Files.notExists(pinReportingDataPath11));
        assertTrue(Files.notExists(pinReportingDataPath12));
        assertTrue(Files.notExists(pinReportingDataPath13));
        assertTrue(Files.notExists(pinReportingDataPath20));
    }

    @Test
    public void createReportCRUD() throws Exception {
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

        clientPair.appClient.send("getEnergy");
        clientPair.appClient.verifyResult(produce(1, GET_ENERGY, "1000000"));

        clientPair.appClient.createWidget(1, reportingWidget);
        clientPair.appClient.verifyResult(ok(2));

        clientPair.appClient.send("getEnergy");
        clientPair.appClient.verifyResult(produce(3, GET_ENERGY, "1000000"));

        Report report = new Report(1, "My One Time Report",
                new ReportSource[] {reportSource},
                new OneTimeReport(TimeUnit.DAYS.toMillis(1)), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE, null, ZoneId.of("UTC"), 0, 0, null);

        clientPair.appClient.createReport(1, report);
        report = clientPair.appClient.parseReportFromResponse(4);
        assertNotNull(report);

        clientPair.appClient.send("getEnergy");
        clientPair.appClient.verifyResult(produce(5, GET_ENERGY, "1000000"));

        report = new Report(1, "Updated",
                new ReportSource[] {reportSource},
                new OneTimeReport(TimeUnit.DAYS.toMillis(1)), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE, null, ZoneId.of("UTC"), 0, 0, null);

        clientPair.appClient.updateReport(1, report);
        report = clientPair.appClient.parseReportFromResponse(6);
        assertNotNull(report);
        assertEquals("Updated", report.name);

        clientPair.appClient.deleteReport(1, report.id);
        clientPair.appClient.verifyResult(ok(7));

        clientPair.appClient.send("getEnergy");
        clientPair.appClient.verifyResult(produce(8, GET_ENERGY, "1000000"));
    }

    @Test
    public void testDailyReportIsTriggered() throws Exception {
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

        clientPair.appClient.send("addEnergy " + "100000" + "\0" + "1370-3990-1414-55681");
        clientPair.appClient.verifyResult(notAllowed(2));

        //a bit upfront
        long now = System.currentTimeMillis() + 1500;

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE, null, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 3000);

        Report report2 = new Report(2, "DailyReport2",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, now, now), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE, null, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report2);

        report = clientPair.appClient.parseReportFromResponse(4);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 3000);

        //expecting now is ignored as duration is INFINITE
        Report report3 = new Report(3, "DailyReport3",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, now + 86400_000, now + 86400_000), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE, null, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report3);

        report = clientPair.appClient.parseReportFromResponse(5);
        assertNotNull(report);
        assertEquals((double) System.currentTimeMillis(), report.nextReportAt, 3000);

        //now date is greater than end date, such reports are not accepted.
        Report report4 = new Report(4, "DailyReport4",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, now + 86400_000, now), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE, null, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report4);

        clientPair.appClient.verifyResult(illegalCommand(6));

        //trigger date is tomorrow
        Report report5 = new Report(5, "DailyReport5",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.CUSTOM, now + 86400_000, now + 86400_000), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE, null, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report5);

        report = clientPair.appClient.parseReportFromResponse(7);
        assertNotNull(report);
        assertEquals((double) (now + 86400_000), report.nextReportAt, 3000);

        //report wit the same id is not allowed
        Report report6 = new Report(5, "DailyReport6",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.CUSTOM, now + 86400_000, now + 86400_000), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE, null, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report6);

        clientPair.appClient.verifyResult(illegalCommand(8));

        int tries = 0;
        while (holder.reportScheduler.getCompletedTaskCount() < 3 && tries < 20) {
            sleep(100);
            tries++;
        }

        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"), eq("DailyReport"), any(), any());
        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"), eq("DailyReport2"), any(), any());
        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"), eq("DailyReport3"), any(), any());
        assertEquals(3, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(7, holder.reportScheduler.getTaskCount());
    }

    @Test
    public void testReportIdRemovedFromScheduler() throws Exception {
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

        clientPair.appClient.send("addEnergy " + "100000" + "\0" + "1370-3990-1414-55681");
        clientPair.appClient.verifyResult(notAllowed(2));

        //3 s upfront: the report runs at this second of the day; with less, a slow answer under load
        //made it already passed and moved the report to the next day
        long now = System.currentTimeMillis() + 3000;

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE, null, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 2000);

        Report report2 = new Report(2, "DailyReport2",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, now, now), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE, null, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report2);

        report2 = clientPair.appClient.parseReportFromResponse(4);
        assertNotNull(report2);
        assertEquals((double) now, report2.nextReportAt, 2000);

        int tries = 0;
        while (holder.reportScheduler.getCompletedTaskCount() < 2 && tries < 60) {
            sleep(100);
            tries++;
        }

        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"), eq("DailyReport"), any(), any());
        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"), eq("DailyReport2"), any(), any());
        assertEquals(2, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(4, holder.reportScheduler.getTaskCount());

        clientPair.appClient.send("loadProfileGzipped 1");
        DashBoard dashBoard = clientPair.appClient.parseDash(5);
        assertNotNull(dashBoard);
        reportingWidget = dashBoard.getReportingWidget();
        assertNotNull(reportingWidget);

        assertEquals(ReportResult.NO_DATA, reportingWidget.reports[0].lastRunResult);
        assertEquals(ReportResult.NO_DATA, reportingWidget.reports[1].lastRunResult);

        clientPair.appClient.deleteReport(1, 1);
        clientPair.appClient.verifyResult(ok(6));

        assertEquals(3, holder.reportScheduler.getTaskCount());

        clientPair.appClient.deleteReport(1, 2);
        clientPair.appClient.verifyResult(ok(7));

        assertEquals(2, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());
        assertEquals(0, holder.reportScheduler.map.size());
    }

    @Test
    public void testReportIdRemovedFromSchedulerWhenDashIsRemoved() throws Exception {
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

        clientPair.appClient.send("addEnergy " + "100000" + "\0" + "1370-3990-1414-55681");
        clientPair.appClient.verifyResult(notAllowed(2));

        //3 s upfront: the report runs at this second of the day; with less, a slow answer under load
        //made it already passed and moved the report to the next day
        long now = System.currentTimeMillis() + 3000;

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE, null, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(3);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 2000);

        Report report2 = new Report(2, "DailyReport2",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, now, now), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE, null, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report2);

        report2 = clientPair.appClient.parseReportFromResponse(4);
        assertNotNull(report2);
        assertEquals((double) now, report2.nextReportAt, 2000);

        int tries = 0;
        while (holder.reportScheduler.getCompletedTaskCount() < 2 && tries < 60) {
            sleep(100);
            tries++;
        }

        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"), eq("DailyReport"), any(), any());
        verify(holder.mailWrapper, never()).sendReportEmail(eq("test@gmail.com"), eq("DailyReport2"), any(), any());
        assertEquals(2, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(4, holder.reportScheduler.getTaskCount());

        clientPair.appClient.deleteDash(1);
        clientPair.appClient.verifyResult(ok(5));

        assertEquals(2, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());
        assertEquals(0, holder.reportScheduler.map.size());
    }

    @Test
    public void testDailyReportWithSinglePointIsTriggeredAndNullName() throws Exception {
        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        long pointNow = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, pointNow);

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

        //3 s upfront: the report runs at this second of the day; with less, a slow answer under load
        //made it already passed and moved the report to the next day
        long now = System.currentTimeMillis() + 3000;
        LocalTime localTime = LocalTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.of("UTC"));
        localTime = LocalTime.of(localTime.getHour(), localTime.getMinute());

        Report report = new Report(1, null,
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 2000);

        String date = LocalDate.now(report.tzName).toString();
        String filename = getUserName() + "_report_" + report.id + "_" + date;
        String downloadUrl = "http://127.0.0.1:" + properties.getHttpPort() + "/" + filename;
        verify(holder.mailWrapper, timeout(6000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your daily Report is ready"),
                matches(withRandomPart(downloadUrl, ".zip")),
                eq("Report name: Report<br>Period: Daily, at " + localTime));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());

        Path result = reportZip(filename);
        assertTrue(Files.exists(result));
        String resultCsvString = readStringFromFirstZipEntry(result);
        String[] split = resultCsvString.split("[,\n]");
        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(pointNow));
        assertEquals(nowFormatted, split[0]);
        assertEquals(1.11D, Double.parseDouble(split[1]), 0.0001);

        AsyncHttpClient httpclient = new DefaultAsyncHttpClient(
                new DefaultAsyncHttpClientConfig.Builder()
                        .setUserAgent(null)
                        .setKeepAlive(true)
                        .build()
        );
        Future<Response> f = httpclient.prepareGet(
                "http://127.0.0.1:" + properties.getHttpPort() + "/" + result.getFileName()).execute();
        Response response = f.get();
        assertEquals(200, response.getStatusCode());
        assertEquals("application/zip", response.getContentType());
        //without the random part of the name nothing is found
        assertEquals(404, httpclient.prepareGet(downloadUrl + ".zip").execute().get().getStatusCode());
        httpclient.close();
    }

    @Test
    public void testDailyReportWith24PointsCorrectlyFetched() throws Exception {
        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.HOURLY));
        long pointNow = System.currentTimeMillis();
        long pointNowTruncated = (pointNow / GraphGranularityType.HOURLY.period) * GraphGranularityType.HOURLY.period;
        pointNowTruncated -= TimeUnit.DAYS.toMillis(1);
        for (int i = 0; i < 24; i++) {
            FileUtils.write(pinReportingDataPath10, i, pointNowTruncated + TimeUnit.HOURS.toMillis(i));
        }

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

        //3 s upfront, taken after the data setup: the report runs at this second of the day; with less,
        //a slow answer under load made it already passed and moved the report to the next day
        long now = System.currentTimeMillis() + 3000;
        LocalTime localTime = LocalTime.ofInstant(Instant.ofEpochMilli(now), ZoneId.of("UTC"));
        localTime = LocalTime.of(localTime.getHour(), localTime.getMinute());

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.HOURLY, true, CSV_FILE_PER_DEVICE_PER_PIN,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);
        assertEquals((double) now, report.nextReportAt, 2000);

        String date = LocalDate.now(report.tzName).toString();
        String filename = getUserName() + "_report_" + report.id + "_" + date;
        String downloadUrl = "http://127.0.0.1:" + properties.getHttpPort() + "/" + filename;
        verify(holder.mailWrapper, timeout(6000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your daily DailyReport is ready"),
                matches(withRandomPart(downloadUrl, ".zip")),
                eq("Report name: DailyReport<br>Period: Daily, at " + localTime));
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());

        Path result = reportZip(filename);
        assertTrue(Files.exists(result));
        String resultCsvString = readStringFromFirstZipEntry(result);
        String[] split = resultCsvString.split("\n");
        assertEquals(24, split.length);
    }

    @Test
    public void testDailyReportWithSinglePointIsTriggeredAndExpired() throws Exception {
        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        long pointNow = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.11D, pointNow);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, null, true);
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

        //a bit upfront
        long now = System.currentTimeMillis() + 1500;

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.CUSTOM, now, now), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);
        assertEquals((double) System.currentTimeMillis(), report.nextReportAt, 3000);

        String date = LocalDate.now(report.tzName).toString();
        String filename = getUserName() + "_report_" + report.id + "_" + date;
        verify(holder.mailWrapper, timeout(3000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your daily DailyReport is ready"),
                matches(withRandomPart("http://127.0.0.1:" + properties.getHttpPort() + "/" + filename, ".zip")),
                any());
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(1, holder.reportScheduler.getTaskCount());

        Path result = reportZip(filename);
        assertTrue(Files.exists(result));
        String resultCsvString = readStringFromFirstZipEntry(result);
        String[] split = resultCsvString.split("[,\n]");
        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(pointNow));
        assertEquals(nowFormatted, split[0]);
        assertEquals(1.11D, Double.parseDouble(split[1]), 0.0001);

        clientPair.appClient.getWidget(1, 222222);
        ReportingWidget reportingWidget2 = (ReportingWidget) JsonParser.parseWidget(clientPair.appClient.getBody(3), 0);
        assertNotNull(reportingWidget2);
        assertEquals(EXPIRED, reportingWidget2.reports[0].lastRunResult);
    }

    @Test
    public void testDailyReportWithSinglePointIsTriggeredAndOneRecordIsFiltered() throws Exception {
        String tempDir = holder.props.getProperty("data.folder");
        Path userReportFolder = Paths.get(tempDir, "data", getUserName());
        if (Files.notExists(userReportFolder)) {
            Files.createDirectories(userReportFolder);
        }
        Path pinReportingDataPath10 = Paths.get(tempDir, "data", getUserName(),
                ReportingDiskDao.generateFilename(1, 0, PinType.VIRTUAL, (short) 1, GraphGranularityType.MINUTE));
        long pointNow = System.currentTimeMillis();
        FileUtils.write(pinReportingDataPath10, 1.12D, pointNow - TimeUnit.HOURS.toMillis(25));
        FileUtils.write(pinReportingDataPath10, 1.11D, pointNow);

        ReportDataStream reportDataStream = new ReportDataStream((short) 1, PinType.VIRTUAL, null, true);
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

        //a bit upfront
        long now = System.currentTimeMillis() + 1500;

        Report report = new Report(1, "DailyReport",
                new ReportSource[] {reportSource},
                new DailyReport(now, ReportDurationType.INFINITE, 0, 0), "test@gmail.com",
                GraphGranularityType.MINUTE, true, CSV_FILE_PER_DEVICE_PER_PIN,
                Format.ISO_SIMPLE, ZoneId.of("UTC"), 0, 0, null);
        clientPair.appClient.createReport(1, report);

        report = clientPair.appClient.parseReportFromResponse(2);
        assertNotNull(report);
        assertEquals((double) System.currentTimeMillis(), report.nextReportAt, 3000);

        String date = LocalDate.now(report.tzName).toString();
        String filename = getUserName() + "_report_" + report.id + "_" + date;
        verify(holder.mailWrapper, timeout(3000)).sendReportEmail(eq("test@gmail.com"),
                eq("Your daily DailyReport is ready"),
                matches(withRandomPart("http://127.0.0.1:" + properties.getHttpPort() + "/" + filename, ".zip")),
                any());
        sleep(200);
        assertEquals(1, holder.reportScheduler.getCompletedTaskCount());
        assertEquals(2, holder.reportScheduler.getTaskCount());

        Path result = reportZip(filename);
        assertTrue(Files.exists(result));
        String resultCsvString = readStringFromFirstZipEntry(result);
        String[] split = resultCsvString.split("[,\n]");
        String nowFormatted = DateTimeFormatter
                .ofPattern(Format.ISO_SIMPLE.pattern)
                .withZone(ZoneId.of("UTC"))
                .format(Instant.ofEpochMilli(pointNow));
        assertEquals(nowFormatted, split[0]);
        assertEquals(1.11D, Double.parseDouble(split[1]), 0.0001);

        clientPair.appClient.getWidget(1, 222222);
        ReportingWidget reportingWidget2 = (ReportingWidget) JsonParser.parseWidget(clientPair.appClient.getBody(3), 0);
        assertNotNull(reportingWidget2);
        assertEquals(OK, reportingWidget2.reports[0].lastRunResult);
    }

}
