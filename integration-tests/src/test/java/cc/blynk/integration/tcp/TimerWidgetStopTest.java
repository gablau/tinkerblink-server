package cc.blynk.integration.tcp;

import cc.blynk.server.core.model.enums.PinType;
import cc.blynk.server.core.model.widgets.controls.Timer;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import java.time.LocalTime;
import java.time.ZoneId;

import static cc.blynk.integration.TestUtil.hardware;
import static cc.blynk.integration.TestUtil.ok;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * Timer widget with a stop time: firing, updating, removing, inactive dashboards.
 *
 * Split from TimerTest of the Blynk Project (created by Dmitriy
 * Dumanskiy) by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class TimerWidgetStopTest extends TimerTestBase {

    @Test
    public void testAddTimerWidgetWithStopTimeTriggered() throws Exception {
        startTimerWorker();
        Timer timer = new Timer();
        timer.id = 112;
        timer.x = 1;
        timer.y = 1;
        timer.pinType = PinType.DIGITAL;
        timer.pin = 5;
        timer.width = 2;
        timer.height = 1;
        timer.startValue = "1";
        timer.stopValue = "0";
        LocalTime localDateTime = LocalTime.now(ZoneId.of("UTC"));
        int curTime = localDateTime.toSecondOfDay();
        timer.startTime = curTime + 1;
        timer.stopTime = curTime + 2;

        clientPair.appClient.createWidget(1, timer);
        clientPair.appClient.verifyResult(ok(1));

        verify(clientPair.hardwareClient.responseMock, timeout(2500).times(2)).channelRead(any(), any());
        verify(clientPair.hardwareClient.responseMock, timeout(2000)).channelRead(any(), eq(hardware(7777, "dw 5 0")));
        verify(clientPair.hardwareClient.responseMock, timeout(2000)).channelRead(any(), eq(hardware(7777, "dw 5 1")));
    }

    @Test
    public void testAddTimerWidgetWithStopTimeAndRemove() throws Exception {
        startTimerWorker();
        Timer timer = new Timer();
        timer.id = 112;
        timer.x = 1;
        timer.y = 1;
        timer.pinType = PinType.DIGITAL;
        timer.pin = 5;
        timer.width = 2;
        timer.height = 1;
        timer.startValue = "1";
        timer.stopValue = "0";
        LocalTime localDateTime = LocalTime.now(ZoneId.of("UTC"));
        int curTime = localDateTime.toSecondOfDay();
        timer.startTime = curTime + 1;
        timer.stopTime = curTime + 2;

        clientPair.appClient.createWidget(1, timer);
        clientPair.appClient.verifyResult(ok(1));

        clientPair.appClient.deleteWidget(1, 112);
        clientPair.appClient.verifyResult(ok(2));

        verify(clientPair.hardwareClient.responseMock, after(2500).never()).channelRead(any(), any());
    }

    @Test
    public void testUpdateTimerWidgetWithStopTimeTriggered() throws Exception {
        startTimerWorker();
        Timer timer = new Timer();
        timer.id = 112;
        timer.x = 1;
        timer.y = 1;
        timer.width = 2;
        timer.height = 1;
        timer.pinType = PinType.DIGITAL;
        timer.pin = 5;
        timer.startValue = "1";
        timer.stopValue = "0";
        LocalTime localDateTime = LocalTime.now(ZoneId.of("UTC"));
        int curTime = localDateTime.toSecondOfDay();
        timer.startTime = curTime + 1;
        timer.stopTime = curTime + 2;

        clientPair.appClient.createWidget(1, timer);
        clientPair.appClient.verifyResult(ok(1));

        timer.startValue = "11";
        timer.stopValue = "10";

        clientPair.appClient.updateWidget(1, timer);
        clientPair.appClient.verifyResult(ok(1));

        verify(clientPair.hardwareClient.responseMock, timeout(2500).times(2)).channelRead(any(), any());
        verify(clientPair.hardwareClient.responseMock, timeout(2000)).channelRead(any(), eq(hardware(7777, "dw 5 11")));
        verify(clientPair.hardwareClient.responseMock, timeout(2000)).channelRead(any(), eq(hardware(7777, "dw 5 10")));
    }

    @Test
    public void testStopTimerTrigger() throws Exception {
        startTimerWorker();
        Timer timer = new Timer();
        timer.id = 112;
        timer.x = 1;
        timer.y = 1;
        timer.width = 2;
        timer.height = 1;
        timer.pinType = PinType.DIGITAL;
        timer.pin = 5;
        timer.startValue = "1";
        timer.stopValue = "0";
        LocalTime localDateTime = LocalTime.now(ZoneId.of("UTC"));
        int curTime = localDateTime.toSecondOfDay();
        timer.startTime = curTime + 1;
        timer.stopTime = curTime + 2;

        clientPair.appClient.createWidget(1, timer);
        clientPair.appClient.verifyResult(ok(1));

        timer.startTime = -1;
        timer.stopTime = -1;

        clientPair.appClient.updateWidget(1, timer);
        clientPair.appClient.verifyResult(ok(1));

        verify(clientPair.hardwareClient.responseMock, after(2500).times(0)).channelRead(any(), any());
        //verify(clientPair.hardwareClient.responseMock, timeout(2500).times(2)).channelRead(any(), any());
        //verify(clientPair.hardwareClient.responseMock, timeout(2000)).channelRead(any(), eq(hardware(7777, "dw 5 11")));
        //verify(clientPair.hardwareClient.responseMock, timeout(2000)).channelRead(any(), eq(hardware(7777, "dw 5 10")));
    }

    @Test
    public void testDashTimerNotTriggered() throws Exception {
        startTimerWorker();
        Timer timer = new Timer();
        timer.id = 112;
        timer.x = 1;
        timer.y = 1;
        timer.width = 2;
        timer.height = 1;
        timer.pinType = PinType.DIGITAL;
        timer.pin = 5;
        timer.startValue = "1";
        timer.stopValue = "0";
        LocalTime localDateTime = LocalTime.now(ZoneId.of("UTC"));
        int curTime = localDateTime.toSecondOfDay();
        timer.startTime = curTime + 1;
        timer.stopTime = curTime + 2;

        clientPair.appClient.createWidget(1, timer);
        clientPair.appClient.verifyResult(ok(1));

        clientPair.appClient.deleteDash(1);
        clientPair.appClient.verifyResult(ok(2));

        verify(clientPair.hardwareClient.responseMock, after(2500).times(0)).channelRead(any(), any());
    }
}
