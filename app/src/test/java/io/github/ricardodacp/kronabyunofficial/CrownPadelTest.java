package io.github.ricardodacp.kronabyunofficial;

import org.junit.Test;
import java.util.List;
import static org.junit.Assert.*;

public class CrownPadelTest {
    @Test public void onlyThePadelSinglePressOnTheCrownIsManaged() {
        Profiles.Profile p = Profiles.padel(1);
        assertTrue(CrownPadel.usesCrown(p));
        p.set(1, 1, null);
        assertFalse(CrownPadel.usesCrown(p));
        p.set(1, 1, new Profiles.Action("padel", "desfazer 1", "Undo"));
        assertTrue(CrownPadel.usesCrown(p));
        assertFalse(CrownPadel.usesCrown(Profiles.everyday()));
    }

    @Test public void theWatchTimerActionLeavesTheCrownToTheWatch() {
        Profiles.Profile p = Profiles.everyday();
        p.set(1, 1, new Profiles.Action(ActionCatalog.WATCH_TIMER, "", ""));
        assertFalse(CrownPadel.usesCrown(p));
        p.set(1, 1, new Profiles.Action("timer", "", ""));
        assertTrue(CrownPadel.usesCrown(p));
    }

    @Test public void theWatchTimerOnlyFitsTheCrownSinglePress() {
        assertTrue(ActionCatalog.fits(ActionCatalog.WATCH_TIMER, 1, 1));
        assertFalse(ActionCatalog.fits(ActionCatalog.WATCH_TIMER, 1, 2));
        assertFalse(ActionCatalog.fits(ActionCatalog.WATCH_TIMER, 0, 1));
        assertTrue(ActionCatalog.fits("timer", 0, 3));
    }

    @Test public void thePayloadTouchesOnlyTheSingleCrownPress() {
        assertEquals(List.of(1, 1, 0, 15), CrownPadel.payload(CrownPadel.NONE));
        assertEquals(List.of(1, 1, 0, 14), CrownPadel.payload(CrownPadel.TIMER));
    }
}
