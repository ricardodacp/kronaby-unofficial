package pt.ricardo.pulsowatch;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class QuietHoursTest {
    private static final int H = 60;

    private static PhoneNotifications.Packet call(String title) {
        return new PhoneNotifications.Packet("com.google.android.dialer", title, "Chamada recebida", true);
    }

    private static PhoneNotifications.Packet message(String app, String title, String text) {
        return new PhoneNotifications.Packet(app, title, text, false);
    }

    private static QuietHours.Settings night(boolean favorites, QuietHours.Contact... contacts) {
        return new QuietHours.Settings(true, 22 * H, 7 * H, favorites, List.of(contacts));
    }

    @Test public void spanWithinOneDayIncludesStartAndExcludesEnd() {
        assertFalse(QuietHours.inside(13 * H, 15 * H, 13 * H - 1));
        assertTrue(QuietHours.inside(13 * H, 15 * H, 13 * H));
        assertTrue(QuietHours.inside(13 * H, 15 * H, 15 * H - 1));
        assertFalse(QuietHours.inside(13 * H, 15 * H, 15 * H));
    }

    @Test public void spanPastMidnightCoversLateEveningAndEarlyMorning() {
        assertTrue(QuietHours.inside(22 * H, 7 * H, 22 * H));
        assertTrue(QuietHours.inside(22 * H, 7 * H, 23 * H + 59));
        assertTrue(QuietHours.inside(22 * H, 7 * H, 0));
        assertTrue(QuietHours.inside(22 * H, 7 * H, 6 * H + 59));
        assertFalse(QuietHours.inside(22 * H, 7 * H, 7 * H));
        assertFalse(QuietHours.inside(22 * H, 7 * H, 12 * H));
        assertFalse(QuietHours.inside(22 * H, 7 * H, 21 * H + 59));
    }

    @Test public void spanEndingAtMidnightAndMinuteValues() {
        assertTrue(QuietHours.inside(23 * H + 30, 0, 23 * H + 45));
        assertFalse(QuietHours.inside(23 * H + 30, 0, 0));
        assertTrue(QuietHours.inside(0, 6 * H + 15, 6 * H + 14));
        assertFalse(QuietHours.inside(0, 6 * H + 15, 6 * H + 15));
    }

    @Test public void equalStartAndEndIsNoSilence() {
        for (int minute = 0; minute < QuietHours.DAY; minute += 30) assertFalse(QuietHours.inside(8 * H, 8 * H, minute));
    }

    @Test public void offOrOutsideTheSpanEverythingPasses() {
        QuietHours.Settings off = new QuietHours.Settings(false, 22 * H, 7 * H, false, List.of());
        assertTrue(off.allows(message("com.whatsapp", "Rui", "Olá"), 23 * H, List.of()));
        QuietHours.Settings on = night(false);
        assertTrue(on.allows(message("com.whatsapp", "Rui", "Olá"), 12 * H, List.of()));
        assertTrue(on.allows(call("Rui"), 12 * H, List.of()));
    }

    @Test public void duringSilenceOnlyChosenContactsPass() {
        QuietHours.Settings on = night(false, new QuietHours.Contact("Mãe", List.of("+351 912 345 678")));
        int late = 2 * H;
        assertTrue(on.allows(call("Mãe"), late, List.of()));
        assertTrue(on.allows(call("912345678"), late, List.of()));
        assertTrue(on.allows(message("com.whatsapp", "Mae", "Já chegaste?"), late, List.of()));
        assertFalse(on.allows(call("Rui"), late, List.of()));
        assertFalse(on.allows(message("com.whatsapp", "Rui", "Mãe disse olá"), late, List.of()));
        assertFalse(on.allows(message("com.google.android.calendar", "", "Reunião"), late, List.of()));
    }

    @Test public void favoritesPassOnlyWhenChosen() {
        List<String> starred = List.of("Ana", "+351 961 111 222");
        assertTrue(night(true).allows(call("Ana"), 23 * H, starred));
        assertTrue(night(true).allows(call("+351961111222"), 23 * H, starred));
        assertTrue(night(true).allows(message("com.whatsapp", "Ana", "Boa noite"), 23 * H, starred));
        assertFalse(night(true).allows(call("Rui"), 23 * H, starred));
        assertFalse(night(false).allows(call("Ana"), 23 * H, starred));
        assertTrue(night(true).usesFavorites());
        assertFalse(new QuietHours.Settings(false, 0, 1, true, List.of()).usesFavorites());
    }

    @Test public void contactNeedsNameOrNumberAndDropsShortNumbers() {
        assertThrows(IllegalArgumentException.class, () -> new QuietHours.Contact(" ", List.of("112")));
        QuietHours.Contact contact = new QuietHours.Contact("Pai", List.of("112", "+351 913 000 000", "+351 913 000 000"));
        assertEquals(List.of("+351 913 000 000"), contact.numbers());
    }

    @Test public void addingTheSameNameReplacesIt() {
        List<QuietHours.Contact> list = QuietHours.add(List.of(new QuietHours.Contact("Mãe", List.of())),
                new QuietHours.Contact("mae", List.of("912345678")));
        assertEquals(1, list.size());
        assertEquals(List.of("912345678"), list.get(0).numbers());
    }

    @Test public void summaries() {
        assertEquals("22:00–07:00", QuietHours.span(22 * H, 7 * H));
        assertEquals("Ninguém", QuietHours.exceptions(night(false)));
        assertEquals("Favoritos", QuietHours.exceptions(night(true)));
        assertEquals("Favoritos e Mãe", QuietHours.exceptions(night(true, new QuietHours.Contact("Mãe", List.of()))));
        assertEquals("Favoritos e 2 contactos", QuietHours.exceptions(night(true,
                new QuietHours.Contact("Mãe", List.of()), new QuietHours.Contact("Pai", List.of()))));
        assertEquals("Mãe e Pai", QuietHours.exceptions(night(false,
                new QuietHours.Contact("Mãe", List.of()), new QuietHours.Contact("Pai", List.of()))));
    }
}
