package cc.blynk.integration.tcp;

import cc.blynk.server.core.model.DataStream;
import cc.blynk.server.core.model.enums.PinType;
import cc.blynk.server.core.model.widgets.controls.Timer;
import cc.blynk.server.core.model.widgets.others.eventor.Eventor;
import cc.blynk.server.core.model.widgets.others.eventor.Rule;
import cc.blynk.server.core.model.widgets.others.eventor.TimerTime;
import cc.blynk.server.core.model.widgets.others.eventor.model.action.BaseAction;
import cc.blynk.server.core.model.widgets.others.eventor.model.action.SetPinAction;
import cc.blynk.server.core.model.widgets.others.eventor.model.action.SetPinActionType;
import cc.blynk.server.core.model.widgets.others.eventor.model.action.notification.NotifyAction;
import cc.blynk.server.notifications.push.enums.Priority;
import cc.blynk.utils.DateTimeUtils;
import org.junit.Ignore;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.mockito.junit.MockitoJUnitRunner;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

import static cc.blynk.integration.TestUtil.hardware;
import static cc.blynk.integration.TestUtil.ok;
import static cc.blynk.server.workers.timer.TimerWorker.TIMER_MSG_ID;
import static org.junit.Assert.assertNotEquals;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * Timer events of the Eventor (split from the old TimerTest, see TimerTestBase).
 *
 * Split from TimerTest of the Blynk Project (created by Dmitriy
 * Dumanskiy) by Gabriele Lauricella, 2026.
 */
@RunWith(MockitoJUnitRunner.class)
public class TimerEventTest extends TimerTestBase {

    @Test
    public void testTimerEvent() throws Exception {
        startTimerWorker();

        TimerTime timerTime = new TimerTime(
                0,
                new int[] {1,2,3,4,5,6,7},
                //adding 2 seconds just to be sure we no gonna miss timer event
                LocalTime.now(DateTimeUtils.UTC).toSecondOfDay() + 2,
                DateTimeUtils.UTC
        );

        DataStream dataStream = new DataStream((short) 1,PinType.VIRTUAL);
        SetPinAction setPinAction = new SetPinAction(dataStream, "1", SetPinActionType.CUSTOM);

        Eventor eventor = new Eventor(new Rule[] {
                new Rule(dataStream, timerTime, null, new BaseAction[] {setPinAction}, true)
        });

        clientPair.appClient.createWidget(1, eventor);
        clientPair.appClient.verifyResult(ok(1));

        verify(clientPair.appClient.responseMock, timeout(3000)).channelRead(any(), eq(hardware(TIMER_MSG_ID, "1-0 vw 1 1")));
        verify(clientPair.hardwareClient.responseMock, timeout(3000)).channelRead(any(), eq(hardware(TIMER_MSG_ID, "vw 1 1")));
    }

    @Test
    public void testTimerEventNotActive() throws Exception {
        startTimerWorker();

        TimerTime timerTime = new TimerTime(
                0,
                new int[] {1,2,3,4,5,6,7},
                //adding 2 seconds just to be sure we no gonna miss timer event
                LocalTime.now(DateTimeUtils.UTC).toSecondOfDay() + 2,
                DateTimeUtils.UTC
        );

        DataStream dataStream = new DataStream((short)1,PinType.VIRTUAL);
        SetPinAction setPinAction = new SetPinAction(dataStream, "1", SetPinActionType.CUSTOM);

        Eventor eventor = new Eventor(new Rule[] {
                new Rule(dataStream, timerTime, null, new BaseAction[] {setPinAction}, true)
        });

        clientPair.appClient.createWidget(1, eventor);
        clientPair.appClient.verifyResult(ok(1));

        verify(clientPair.appClient.responseMock, timeout(3000)).channelRead(any(), eq(hardware(TIMER_MSG_ID, "1-0 vw 1 1")));
        verify(clientPair.hardwareClient.responseMock, timeout(3000)).channelRead(any(), eq(hardware(TIMER_MSG_ID, "vw 1 1")));

        clientPair.appClient.reset();
        clientPair.hardwareClient.reset();

        eventor = new Eventor(new Rule[] {
                new Rule(dataStream, new TimerTime(
                        0,
                        new int[] {1,2,3,4,5,6,7},
                        //adding 2 seconds just to be sure we no gonna miss timer event
                        LocalTime.now(DateTimeUtils.UTC).toSecondOfDay() + 1,
                        DateTimeUtils.UTC
                ),
                        null, new BaseAction[] {setPinAction}, false)
        });

        clientPair.appClient.updateWidget(1, eventor);
        clientPair.appClient.verifyResult(ok(1));

        verify(clientPair.appClient.responseMock, after(1500).never()).channelRead(any(), eq(hardware(TIMER_MSG_ID, "1-0 vw 1 1")));
        verify(clientPair.hardwareClient.responseMock, after(1500).never()).channelRead(any(), eq(hardware(TIMER_MSG_ID, "vw 1 1")));
    }

    @Test
    public void testTimerEventWithMultiActions() throws Exception {
        TimerTime timerTime = new TimerTime(
                0,
                new int[] {1,2,3,4,5,6,7},
                //adding 2 seconds just to be sure we no gonna miss timer event
                LocalTime.now(DateTimeUtils.UTC).toSecondOfDay() + 2,
                DateTimeUtils.UTC
        );

        DataStream dataStream = new DataStream((short)1,PinType.VIRTUAL);
        SetPinAction setPinAction = new SetPinAction(dataStream, "1", SetPinActionType.CUSTOM);

        DataStream dataStream2 = new DataStream((short)2,PinType.VIRTUAL);
        SetPinAction setPinAction2 = new SetPinAction(dataStream2, "2", SetPinActionType.CUSTOM);

        Rule rule = new Rule(null, timerTime, null, new BaseAction[] {setPinAction, setPinAction2}, true);

        Eventor eventor = new Eventor(new Rule[] {
                rule
        });

        clientPair.appClient.createWidget(1, eventor);
        clientPair.appClient.verifyResult(ok(1));

        startTimerWorker();

        verify(clientPair.appClient.responseMock, timeout(2100)).channelRead(any(), eq(hardware(TIMER_MSG_ID, "1-0 vw 1 1")));
        verify(clientPair.appClient.responseMock, timeout(2100)).channelRead(any(), eq(hardware(TIMER_MSG_ID, "1-0 vw 2 2")));
        verify(clientPair.hardwareClient.responseMock, timeout(2100)).channelRead(any(), eq(hardware(TIMER_MSG_ID, "vw 1 1")));
        verify(clientPair.hardwareClient.responseMock, timeout(2100)).channelRead(any(), eq(hardware(TIMER_MSG_ID, "vw 2 2")));
    }

    @Test
    @Ignore
    public void testTimerEventWithMultiActions1() throws Exception {
        startTimerWorker();

        TimerTime timerTime = new TimerTime(
                0,
                new int[] {1,2,3,4,5,6,7},
                //adding 2 seconds just to be sure we no gonna miss timer event
                LocalTime.now(DateTimeUtils.UTC).toSecondOfDay() + 2,
                DateTimeUtils.UTC
        );

        DataStream dataStream = new DataStream((short) 1,PinType.VIRTUAL);
        SetPinAction setPinAction = new SetPinAction(dataStream, "1", SetPinActionType.CUSTOM);
        NotifyAction notifyAction = new NotifyAction("Hello");
        Rule rule = new Rule(null, timerTime, null, new BaseAction[] {setPinAction, notifyAction}, true);

        Eventor eventor = new Eventor(new Rule[] {
                rule
        });

        clientPair.appClient.createWidget(1, eventor);
        clientPair.appClient.verifyResult(ok(1));

        verify(holder.ntfyWrapper, timeout(2000).times(1)).send(eq(1), any(), eq(Priority.normal), eq("Hello"));

        verify(clientPair.appClient.responseMock, timeout(2000)).channelRead(any(), eq(hardware(TIMER_MSG_ID, "1-0 vw 1 1")));
        verify(clientPair.hardwareClient.responseMock, timeout(2000)).channelRead(any(), eq(hardware(TIMER_MSG_ID, "vw 1 1")));
    }

    @Test
    public void testIsTimeMethod() {
        ZonedDateTime currentDateTime = ZonedDateTime.now(DateTimeUtils.UTC).withHour(23);
        //kiev is +2, so as currentDateTime has 23 hour. kiev should be always ahead.
        LocalDateTime userDateTime = currentDateTime.withZoneSameInstant(ZoneId.of("Europe/Kiev")).toLocalDateTime();
        assertNotEquals(currentDateTime.getDayOfWeek(), userDateTime.getDayOfWeek());
    }

    @Test
    public void testTimerEventWithWrongDayDontWork() throws Exception {
        startTimerWorker();

        ZonedDateTime now = ZonedDateTime.now(DateTimeUtils.UTC);
        int currentDayIndex = now.getDayOfWeek().ordinal();

        int[] days = new int[] {1,2,3,4,5,6,7};
        //removing today day from expected days so timer doesnt work.
        days[currentDayIndex] = -1;

        TimerTime timerTime = new TimerTime(
                0,
                days,
                //adding 2 seconds just to be sure we no gonna miss timer event
                LocalTime.now(DateTimeUtils.UTC).toSecondOfDay() + 1,
                DateTimeUtils.UTC
        );

        DataStream dataStream = new DataStream((short)1,PinType.VIRTUAL);
        SetPinAction setPinAction = new SetPinAction(dataStream, "1", SetPinActionType.CUSTOM);
        Rule rule = new Rule(null, timerTime, null,  new BaseAction[] {setPinAction}, true);

        Eventor eventor = new Eventor(new Rule[] {
                rule
        });

        clientPair.appClient.createWidget(1, eventor);
        clientPair.appClient.verifyResult(ok(1));

        verify(clientPair.appClient.responseMock, after(700).never()).channelRead(any(), eq(hardware(TIMER_MSG_ID, "1-0 vw 1 1")));
        verify(clientPair.hardwareClient.responseMock, after(700).never()).channelRead(any(), eq(hardware(TIMER_MSG_ID, "vw 1 1")));
    }
}
