package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TimerAdjustTest {
    @Test public void endAlarmIsLongerThanThreeTapsAndFitsTheWatch() {
        java.util.List<Integer> alarm = WatchTools.END_ALARM;
        // The pattern goes through the same check as a vibration picked in the app.
        StringBuilder spec = new StringBuilder();
        for (int step : alarm) spec.append(spec.length() == 0 ? "" : ",").append(step);
        assertEquals(alarm, Vibration.parse(spec.toString()));
        int buzzing = 0;
        for (int i = 0; i < alarm.size(); i += 2) buzzing += alarm.get(i);
        assertEquals(4500, buzzing);
        for (Vibration.Chunk chunk : Vibration.chunks(alarm)) {
            org.junit.Assert.assertTrue(chunk.pattern().size() <= Vibration.MAX_ENTRIES);
        }
    }

    @Test public void topPusherAddsOneOrFive() {
        assertEquals(1, WatchTools.adjustment(0, 1));
        assertEquals(5, WatchTools.adjustment(0, 3));
    }

    @Test public void bottomPusherTakesAway() {
        assertEquals(-1, WatchTools.adjustment(2, 1));
        assertEquals(-5, WatchTools.adjustment(2, 3));
    }

    @Test public void crownAndOtherGesturesDoNotChangeMinutes() {
        assertEquals(0, WatchTools.adjustment(1, 1));
        assertEquals(0, WatchTools.adjustment(0, 2));
        assertEquals(0, WatchTools.adjustment(2, 4));
    }

    @Test public void counterPushersCountByOneOrTen() {
        assertEquals(1, WatchTools.tallyStep(0, 1));
        assertEquals(10, WatchTools.tallyStep(0, 3));
        assertEquals(-1, WatchTools.tallyStep(2, 1));
        assertEquals(-10, WatchTools.tallyStep(2, 3));
        assertEquals(0, WatchTools.tallyStep(1, 1));
    }
}
