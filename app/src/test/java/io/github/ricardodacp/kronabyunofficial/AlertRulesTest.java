package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class AlertRulesTest {
    private static AlertRules.Trigger trigger(String source, String person, String text) {
        return new AlertRules.Trigger(source, source, person, text);
    }

    private static AlertRules.Alert hour(int position, AlertRules.Trigger... triggers) {
        return new AlertRules.Alert(null, List.of(triggers), position, "s:2:n:n", 8, true);
    }

    private static PhoneNotifications.Packet packet(String app, String title, String body, boolean call) {
        return new PhoneNotifications.Packet(app, title, body, call);
    }

    @Test public void callsMatchAnyRingingCallButNotMessages() {
        AlertRules.Trigger calls = trigger(AlertRules.CALLS, "", "");
        assertTrue(calls.matches(packet("com.google.android.dialer", "Zoë", "Incoming call", true)));
        assertTrue(calls.matches(packet("com.whatsapp", "Rui", "Voice call", true)));
        assertFalse(calls.matches(packet("com.whatsapp", "Rui", "Hello", false)));
    }

    @Test public void personMatchesNamesWithoutAccentsAndNumbersWithoutPrefix() {
        assertTrue(AlertRules.samePerson("Zoe", "Zoë"));
        assertTrue(AlertRules.samePerson("zoë", "Message from ZOË"));
        assertTrue(AlertRules.samePerson("+351 912 345 678", "912345678"));
        assertTrue(AlertRules.samePerson("912 345 678", "+351 912 345 678"));
        assertFalse(AlertRules.samePerson("Rui", "Ana"));
        assertFalse(AlertRules.samePerson("912345678", ""));
    }

    @Test public void personMatchesTheWholeNameOnly() {
        assertTrue(AlertRules.samePerson("Ana", "Ana (2 messages)"));
        assertTrue(AlertRules.samePerson("Ana", "Mariana, Ana"));
        assertTrue(AlertRules.samePerson("Ana Silva", "ana silva: photo"));
        assertTrue(AlertRules.samePerson("Mum ❤️", "Mum ❤️"));
        assertFalse(AlertRules.samePerson("Ana", "Mariana"));
        assertFalse(AlertRules.samePerson("Ana", "Semana de saldos"));
        assertFalse(AlertRules.samePerson("Rui", "Ruído na rua"));
        assertFalse(AlertRules.samePerson("Ana", "Ana2"));
        assertFalse(AlertRules.samePerson("", "Ana"));
    }

    @Test public void namesInScriptsWithoutSpacesMatchNextToOtherWords() {
        assertTrue(AlertRules.samePerson("田中", "田中さん"));
        assertTrue(AlertRules.samePerson("さくら", "さくらから"));
        assertFalse(AlertRules.samePerson("田中", "山田"));
    }

    @Test public void aFewDigitsInTheTitleAreNotAPhoneNumber() {
        assertFalse(AlertRules.samePerson("+351 912 345 672", "Family (2 messages)"));
        assertFalse(AlertRules.samePerson("+351 912 345 672", "Room 672"));
        assertTrue(AlertRules.samePerson("+351 912 345 672", "912 345 672"));
    }

    @Test public void oneHourHoldsManySourcesWithTheSameSettings() {
        AlertRules.Alert two = hour(2, trigger("com.whatsapp", "", ""), trigger("com.google.android.gm", "", ""),
                trigger(AlertRules.CALLS, "", ""));
        List<AlertRules.Alert> all = List.of(two);
        assertSame(two, AlertRules.best(all, packet("com.whatsapp", "Rui", "Hello", false)));
        assertSame(two, AlertRules.best(all, packet("com.google.android.gm", "Bank", "Statement", false)));
        assertSame(two, AlertRules.best(all, packet("com.google.android.dialer", "Rui", "", true)));
        assertNull(AlertRules.best(all, packet("com.instagram.android", "Rui", "Hello", false)));
    }

    @Test public void theMostSpecificSourceWinsAcrossHours() {
        AlertRules.Alert app = hour(2, trigger("com.whatsapp", "", ""));
        AlertRules.Alert word = hour(4, trigger("com.whatsapp", "", "dinner"));
        AlertRules.Alert zoe = hour(6, trigger("com.whatsapp", "Zoë", ""), trigger(AlertRules.CALLS, "Zoë", ""));
        List<AlertRules.Alert> all = List.of(app, word, zoe);
        assertEquals(6, AlertRules.best(all, packet("com.whatsapp", "Zoë", "Dinner at 8?", false)).position());
        assertEquals(6, AlertRules.best(all, packet("com.google.android.dialer", "Zoë", "", true)).position());
        assertEquals(4, AlertRules.best(all, packet("com.whatsapp", "Rui", "Dinner tonight", false)).position());
        assertEquals(2, AlertRules.best(all, packet("com.whatsapp", "Rui", "Hello", false)).position());
        assertNull(AlertRules.best(List.of(app.withEnabled(false)), packet("com.whatsapp", "Rui", "Hello", false)));
    }

    @Test public void savingAnHourMovesItsSourcesOutOfOtherHours() {
        AlertRules.Alert one = hour(1, trigger(AlertRules.CALLS, "", ""), trigger("com.whatsapp", "", ""));
        AlertRules.Alert three = hour(3, trigger("com.google.android.calendar", "", ""));
        AlertRules.Alert five = hour(5, trigger("com.whatsapp", "", ""), trigger("com.whatsapp", "Zoë", ""), trigger("com.google.android.calendar", "", ""));
        List<AlertRules.Alert> saved = AlertRules.put(List.of(one, three), five);
        assertEquals(2, saved.size());
        assertEquals(List.of(trigger(AlertRules.CALLS, "", "")), saved.get(0).triggers());
        assertEquals(5, saved.get(1).position());
        assertEquals(one, AlertRules.owner(List.of(one, three), trigger("com.whatsapp", "", ""), five.id()));
        assertNull(AlertRules.owner(List.of(one, three), trigger("com.whatsapp", "Zoë", ""), five.id()));
    }

    @Test public void favouriteCallsMatchOnlyStarredContactsAndBeatOtherCalls() {
        AlertRules.Alert twelve = hour(12, trigger(AlertRules.FAVORITE_CALLS, "", ""));
        AlertRules.Alert three = hour(3, trigger(AlertRules.CALLS, "", ""));
        List<AlertRules.Alert> all = List.of(three, twelve);
        List<String> starred = List.of("Zoë", "+351 912 345 678");
        assertEquals(12, AlertRules.best(all, packet("com.google.android.dialer", "Zoe", "", true), starred).position());
        assertEquals(12, AlertRules.best(all, packet("com.whatsapp", "912345678", "", true), starred).position());
        assertEquals(3, AlertRules.best(all, packet("com.google.android.dialer", "Rui", "", true), starred).position());
        assertNull(AlertRules.best(List.of(twelve), packet("com.whatsapp", "Zoë", "Hello", false), starred));
        assertNull(AlertRules.best(List.of(twelve), packet("com.google.android.dialer", "Zoë", "", true)));
        assertTrue(AlertRules.usesFavorites(all));
        assertFalse(AlertRules.usesFavorites(List.of(three)));
    }

    @Test public void positionsBecomeMinuteMarksAndInvalidRulesAreRefused() {
        assertEquals(5, AlertRules.mark(1));
        assertEquals(15, AlertRules.mark(3));
        assertEquals(0, AlertRules.mark(12));
        assertThrows(IllegalArgumentException.class, () -> hour(13, trigger("com.whatsapp", "", "")));
        assertThrows(IllegalArgumentException.class, () -> trigger(" ", "", ""));
        assertThrows(IllegalArgumentException.class,
                () -> new AlertRules.Alert(null, List.of(trigger("com.whatsapp", "", "")), 1, "100,50", 8, true));
        assertEquals(8, new AlertRules.Alert(null, List.of(), 1, "", 99, true).seconds());
    }
}
