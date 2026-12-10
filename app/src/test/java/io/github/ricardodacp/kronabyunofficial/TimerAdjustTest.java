package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TimerAdjustTest {
    @Test public void endAlarmIsThreeStrongBuzzesTheWatchAccepts() {
        java.util.List<Integer> alarm = WatchTools.END_ALARM;
        // The pattern goes through the same check as a vibration picked in the app.
        StringBuilder spec = new StringBuilder();
        for (int step : alarm) spec.append(spec.length() == 0 ? "" : ",").append(step);
        assertEquals(alarm, Vibration.parse(spec.toString()));
        java.util.List<Vibration.Chunk> chunks = Vibration.chunks(alarm);
        assertEquals(3, chunks.size());
        for (Vibration.Chunk chunk : chunks) {
            // The Nord rejects a multi-step command such as [500, 200, 500]; a lone long buzz plays.
            assertEquals(1, chunk.pattern().size());
            org.junit.Assert.assertTrue(chunk.pattern().get(0) >= 700);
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
