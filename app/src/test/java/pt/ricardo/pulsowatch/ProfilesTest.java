package pt.ricardo.pulsowatch;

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
        old.set(0, 1, new Profiles.Action("http", "http://127.0.0.1:8080/c/3/ponto", "Nós"));
        old.set(2, 1, new Profiles.Action("http", "https://exemplo.pt/c/3/ponto", "Outro"));
        assertTrue(Profiles.upgradePadel(old));
        assertEquals(new Profiles.Action("padel", "ponto 3", "Nós"), old.action(0, 1));
        assertEquals("http", old.action(2, 1).type());
        assertFalse(Profiles.upgradePadel(old));
    }

    @Test public void editingACopyDoesNotChangeTheOriginal() {
        Profiles.Profile initial = Profiles.padel(1);
        Profiles.Profile duplicate = initial.copy("Treino");
        duplicate.set(0, 1, new Profiles.Action("ring", "", "Encontrar"));
        assertEquals("padel", initial.action(0, 1).type());
        assertEquals("ring", duplicate.action(0, 1).type());
        assertNotEquals(initial.id, duplicate.id);
    }

    @Test public void overlappingCrownGesturesFireOnceWhenBothAreAssigned() {
        Profiles.Profile profile = new Profiles.Profile("Casa");
        profile.set(1, 2, new Profiles.Action("media", "toggle", "Música"));
        profile.set(1, 11, new Profiles.Action("ring", "", "Encontrar"));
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
        Profiles.Profile scorer = new Profiles.Profile("Jogo de sábado");
        scorer.set(0, 1, new Profiles.Action("padel", "ponto 1", "Ponto para nós"));
        assertTrue(scorer.isPadel());
        scorer.set(0, 2, new Profiles.Action("camera", "", "Câmara"));
        assertFalse(scorer.isPadel());
        assertFalse(new Profiles.Profile("Dia a dia").isPadel());
    }
}
