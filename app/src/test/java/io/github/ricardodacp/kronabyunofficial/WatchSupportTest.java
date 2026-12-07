package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.*;

import java.util.EnumSet;
import java.util.Set;
import org.junit.Test;

public class WatchSupportTest {
    private static final Set<String> HYBRID = Set.of("alert_assign", "vibrator_start", "alarm", "stillness",
            "steps_target", "comp_def", "cap", "remote_data", "datetime", "recalibrate", "recalibrate_hand",
            "forget_device", "triggers", "onboarding_done");
    private static final Set<WatchSupport.Feature> NONE = EnumSet.noneOf(WatchSupport.Feature.class);

    @Test public void fullHybridWithTheAlertLacksNothing() {
        assertTrue(WatchSupport.missing(HYBRID::contains, true, NONE).isEmpty());
    }

    @Test public void capWithoutField27TakesOnlyTheOutOfRangeAlert() {
        assertEquals(EnumSet.of(WatchSupport.Feature.OUT_OF_RANGE), WatchSupport.missing(HYBRID::contains, false, NONE));
    }

    @Test public void unknownCapKeepsWhatWasLearnt() {
        assertTrue(WatchSupport.missing(HYBRID::contains, null, NONE).isEmpty());
        assertEquals(EnumSet.of(WatchSupport.Feature.OUT_OF_RANGE),
                WatchSupport.missing(HYBRID::contains, null, EnumSet.of(WatchSupport.Feature.OUT_OF_RANGE)));
    }

    @Test public void noAlertAssignMeansNoOutOfRangeAlertWhateverCapSays() {
        Set<String> commands = new java.util.HashSet<>(HYBRID);
        commands.remove("alert_assign");
        assertTrue(WatchSupport.missing(commands::contains, true, NONE).contains(WatchSupport.Feature.OUT_OF_RANGE));
    }

    @Test public void watchWithAScreenHasNoHandFeatures() {
        Set<String> commands = new java.util.HashSet<>(HYBRID);
        commands.add("show_view");
        Set<WatchSupport.Feature> missing = WatchSupport.missing(commands::contains, true, NONE);
        assertTrue(missing.containsAll(EnumSet.of(WatchSupport.Feature.DIALS, WatchSupport.Feature.HANDS,
                WatchSupport.Feature.CALIBRATION)));
        assertFalse(missing.contains(WatchSupport.Feature.ALARMS));
    }

    @Test public void calibrationNeedsOneWayToMoveAHand() {
        Set<String> commands = new java.util.HashSet<>(HYBRID);
        commands.remove("recalibrate_hand");
        assertTrue(WatchSupport.missing(commands::contains, true, NONE).contains(WatchSupport.Feature.CALIBRATION));
        commands.add("recalibrate_move");
        assertFalse(WatchSupport.missing(commands::contains, true, NONE).contains(WatchSupport.Feature.CALIBRATION));
    }

    @Test public void signatureListsFeaturesInOrder() {
        assertEquals("OUT_OF_RANGE,HANDS",
                WatchSupport.signature(EnumSet.of(WatchSupport.Feature.HANDS, WatchSupport.Feature.OUT_OF_RANGE)));
        assertEquals("", WatchSupport.signature(NONE));
    }

    @Test public void reasonNamesTheWatchOnlyWhenTheNameSaysMoreThanTheBrand() {
        WatchSupport.Feature range = WatchSupport.Feature.OUT_OF_RANGE;
        assertTrue(range.reason("Kronaby").startsWith("This watch does not have"));
        assertTrue(range.reason(null).startsWith("This watch does not have"));
        assertTrue(range.reason(" Kronaby Nord ").startsWith("The Kronaby Nord does not have"));
        assertEquals("The goal stays in the app: the Kronaby Nord does not take it", WatchSupport.Feature.STEP_GOAL.reason("Kronaby Nord"));
    }
}
