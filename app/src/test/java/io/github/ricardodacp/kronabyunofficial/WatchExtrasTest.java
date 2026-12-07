package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class WatchExtrasTest {
    @Test
    public void vibrationStaysWithinTheWatchPatternLimit() {
        assertEquals(List.of(150), WatchExtras.vibrationPattern(1));
        assertEquals(List.of(150, 100, 150), WatchExtras.vibrationPattern(2));
        assertEquals(17, WatchExtras.vibrationPattern(9).size());
        assertNull(WatchExtras.vibrationPattern(0));
        assertNull(WatchExtras.vibrationPattern(10));
    }

    @Test
    public void gaugeKeepsTheEndsDistinctAndUsesBothHands() {
        assertEquals(List.of(0, 0), WatchExtras.gaugeAngles(0, 0, 100));
        assertEquals(List.of(150, 150), WatchExtras.gaugeAngles(50, 0, 100));
        assertEquals(List.of(300, 300), WatchExtras.gaugeAngles(100, 0, 100));
    }

    @Test
    public void gaugeSupportsSignedValuesAndClampsOutOfRangeReadings() {
        assertEquals(List.of(150, 150), WatchExtras.gaugeAngles(10, -20, 40));
        assertEquals(List.of(0, 0), WatchExtras.gaugeAngles(-50, -20, 40));
        assertEquals(List.of(300, 300), WatchExtras.gaugeAngles(70, -20, 40));
        assertNull(WatchExtras.gaugeAngles(70, 40, 40));
    }

    @Test
    public void countdownProgressDependsOnTheDeadlineEvenWhenSamplesAreSkipped() {
        assertEquals(List.of(0, 0), WatchExtras.countdownAngles(0, 60_000));
        assertEquals(List.of(0, 0), WatchExtras.countdownAngles(999, 60_000));
        assertEquals(List.of(354, 354), WatchExtras.countdownAngles(1_000, 60_000));
        assertEquals(List.of(180, 180), WatchExtras.countdownAngles(30_000, 60_000));
        assertEquals(List.of(0, 0), WatchExtras.countdownAngles(60_000, 60_000));
    }

    @Test
    public void alarmUsesWatchWeekdayBitsAndRejectsAnInvalidSchedule() {
        assertEquals(List.of(23, 45, 130), WatchExtras.alarmPayload(23, 45, 130));
        assertNull(WatchExtras.alarmPayload(24, 45, 130));
        assertNull(WatchExtras.alarmPayload(23, 60, 130));
        assertNull(WatchExtras.alarmPayload(23, 45, 0));
        assertNull(WatchExtras.alarmPayload(23, 45, 131));
    }

    @Test
    public void quietHoursCanCrossMidnight() {
        assertEquals(List.of(1, 23, 15, 7, 45), WatchExtras.quietHoursPayload(true, 23, 15, 7, 45));
        assertNull(WatchExtras.quietHoursPayload(true, 23, 15, 23, 15));
        assertEquals(List.of(0, 0, 0, 0, 0), WatchExtras.quietHoursPayload(false, 0, 0, 0, 0));
    }

    @Test
    public void timeSyncUsesMondayAsZeroAndNegatesTheLocalOffset() {
        ZonedDateTime sunday = ZonedDateTime.parse("2026-12-06T15:20:30+05:30[Asia/Kolkata]");
        assertEquals(List.of(2026, 12, 6, 15, 20, 30, 6), WatchExtras.dateTimePayload(sunday, false));
        assertEquals(List.of(2026, 12, 6, 15, 20, 30, 6, -330), WatchExtras.dateTimePayload(sunday, true));
    }

    @Test
    public void calibrationReadsTheReportedHandCountsForEachFace() {
        assertEquals(List.of(2, 1), WatchExtras.calibrationLayout(Map.of(21L,
                List.of(List.of(List.of(0, 1), 7), List.of(List.of(0), 8)))));
        assertEquals(List.of(2), WatchExtras.calibrationLayout(Map.of(1L, List.of(List.of(0, 1)))));
        assertEquals(List.of(), WatchExtras.calibrationLayout(Map.of(21L, List.of(List.of(List.of(0, 1, 2), 7)))));
    }
}
