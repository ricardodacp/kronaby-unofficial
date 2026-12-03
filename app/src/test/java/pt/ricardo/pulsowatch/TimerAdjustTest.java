package pt.ricardo.pulsowatch;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class TimerAdjustTest {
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
