package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.*;
import org.junit.Test;

public class ProfilesTest {
    @Test public void padelStartsWithSeparateTeamButtonsAndLongUndo() {
        Profiles.Profile padel = Profiles.padel(2);
        assertEquals("ponto 2", padel.action(0, 1).value());
        assertEquals("adversario 2", padel.action(2, 1).value());
        assertEquals("desfazer 2", padel.action(2, 2).value());
        assertEquals("resultado 2", padel.action(1, 1).value());
        assertEquals("profile", padel.action(1, 11).type());
        assertNull(padel.action(2, 12));
    }

    @Test public void olderScorerRequestsBecomePadelActions() {
        Profiles.Profile old = new Profiles.Profile("Padel");
        old.set(0, 1, new Profiles.Action("http", "http://127.0.0.1:8080/c/3/ponto", "Us"));
        old.set(2, 1, new Profiles.Action("http", "https://example.com/c/3/ponto", "Other"));
        assertTrue(Profiles.upgradePadel(old));
        assertEquals(new Profiles.Action("padel", "ponto 3", "Us"), old.action(0, 1));
        assertEquals("http", old.action(2, 1).type());
        assertFalse(Profiles.upgradePadel(old));
    }

    @Test public void editingACopyDoesNotChangeTheOriginal() {
        Profiles.Profile initial = Profiles.padel(1);
        Profiles.Profile duplicate = initial.copy("Training");
        duplicate.set(0, 1, new Profiles.Action("ring", "", "Find"));
        assertEquals("padel", initial.action(0, 1).type());
        assertEquals("ring", duplicate.action(0, 1).type());
        assertNotEquals(initial.id, duplicate.id);
    }

    @Test public void overlappingCrownGesturesFireOnceWhenBothAreAssigned() {
        Profiles.Profile profile = new Profiles.Profile("Home");
        profile.set(1, 2, new Profiles.Action("media", "toggle", "Music"));
        profile.set(1, 11, new Profiles.Action("ring", "", "Find"));
        Profiles.GestureDispatch dispatch = new Profiles.GestureDispatch();
        assertNull(dispatch.accept(profile, 1, 2));
        assertEquals("ring", dispatch.accept(profile, 1, 11).type());
        assertNull(dispatch.accept(profile, 1, 12));
        assertNull(dispatch.accept(profile, 1, 2));
        assertEquals("media", dispatch.accept(profile, 1, 12).type());
    }

    @Test public void padelProfilesAreRecognised() {
        assertTrue(Profiles.padel(1).isPadel());
        Profiles.Profile named = new Profiles.Profile("padel ");
        assertTrue(named.isPadel());
        Profiles.Profile scorer = new Profiles.Profile("Saturday match");
        scorer.set(0, 1, new Profiles.Action("padel", "ponto 1", "Point for us"));
        assertTrue(scorer.isPadel());
        scorer.set(0, 2, new Profiles.Action("camera", "", "Camera"));
        assertFalse(scorer.isPadel());
        assertFalse(new Profiles.Profile("Everyday").isPadel());
    }

    @Test public void onlyProfilesWithPadelCommandsAreHiddenWithTheIntegrationOff() {
        assertTrue(Profiles.padel(1).hasPadel());
        // A profile the user named «Padel» for something else stays visible.
        assertFalse(new Profiles.Profile("Padel").hasPadel());
        Profiles.Profile mixed = new Profiles.Profile("Weekend");
        mixed.set(0, 1, new Profiles.Action("camera", "", "Camera"));
        assertFalse(mixed.hasPadel());
        mixed.set(2, 1, new Profiles.Action("padel", "adversario 2", "Point for them"));
        assertTrue(mixed.hasPadel());
    }
}
