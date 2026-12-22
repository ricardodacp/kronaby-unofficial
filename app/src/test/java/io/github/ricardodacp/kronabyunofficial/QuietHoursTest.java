package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class QuietHoursTest {
    private static final int H = 60;

    private static PhoneNotifications.Packet call(String title) {
        return new PhoneNotifications.Packet("com.google.android.dialer", title, "Incoming call", true);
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
        assertTrue(off.allows(message("com.whatsapp", "Rui", "Hello"), 23 * H, List.of()));
        QuietHours.Settings on = night(false);
        assertTrue(on.allows(message("com.whatsapp", "Rui", "Hello"), 12 * H, List.of()));
        assertTrue(on.allows(call("Rui"), 12 * H, List.of()));
    }

    @Test public void duringSilenceOnlyChosenContactsPass() {
        QuietHours.Settings on = night(false, new QuietHours.Contact("Zoë", List.of("+351 912 345 678")));
        int late = 2 * H;
        assertTrue(on.allows(call("Zoë"), late, List.of()));
        assertTrue(on.allows(call("912345678"), late, List.of()));
        assertTrue(on.allows(message("com.whatsapp", "Zoe", "Are you there yet?"), late, List.of()));
        assertFalse(on.allows(call("Rui"), late, List.of()));
        assertFalse(on.allows(message("com.whatsapp", "Rui", "Zoë said hello"), late, List.of()));
        assertFalse(on.allows(message("com.google.android.calendar", "", "Meeting"), late, List.of()));
    }

    @Test public void favoritesPassOnlyWhenChosen() {
        List<String> starred = List.of("Ana", "+351 961 111 222");
        assertTrue(night(true).allows(call("Ana"), 23 * H, starred));
        assertTrue(night(true).allows(call("+351961111222"), 23 * H, starred));
        assertTrue(night(true).allows(message("com.whatsapp", "Ana", "Good night"), 23 * H, starred));
        assertFalse(night(true).allows(call("Rui"), 23 * H, starred));
        assertFalse(night(false).allows(call("Ana"), 23 * H, starred));
        assertTrue(night(true).usesFavorites());
        assertFalse(new QuietHours.Settings(false, 0, 1, true, List.of()).usesFavorites());
    }

    @Test public void lookalikeTitlesStaySilent() {
        List<String> starred = List.of("Ana", "+351 912 345 672");
        QuietHours.Settings on = night(true, new QuietHours.Contact("Rui", List.of("+351 913 000 003")));
        assertFalse(on.allows(message("com.example.news", "Semana de saldos", "50% off"), 3 * H, starred));
        assertFalse(on.allows(message("com.whatsapp", "Football (2 messages)", "Hi"), 3 * H, starred));
        assertFalse(on.allows(message("com.whatsapp", "Football (3 messages)", "Hi"), 3 * H, starred));
        assertTrue(on.allows(message("com.whatsapp", "Ana (2 messages)", "Hi"), 3 * H, starred));
    }

    @Test public void contactNeedsNameOrNumberAndDropsShortNumbers() {
        assertThrows(IllegalArgumentException.class, () -> new QuietHours.Contact(" ", List.of("112")));
        QuietHours.Contact contact = new QuietHours.Contact("Dad", List.of("112", "+351 913 000 000", "+351 913 000 000"));
        assertEquals(List.of("+351 913 000 000"), contact.numbers());
    }

    @Test public void addingTheSameNameReplacesIt() {
        List<QuietHours.Contact> list = QuietHours.add(List.of(new QuietHours.Contact("Zoë", List.of())),
                new QuietHours.Contact("zoe", List.of("912345678")));
        assertEquals(1, list.size());
        assertEquals(List.of("912345678"), list.get(0).numbers());
    }

    @Test public void summaries() {
        assertEquals("22:00–07:00", QuietHours.span(22 * H, 7 * H));
        assertEquals("Nobody", QuietHours.exceptions(night(false)));
        assertEquals("Favourites", QuietHours.exceptions(night(true)));
        assertEquals("Favourites and Zoë", QuietHours.exceptions(night(true, new QuietHours.Contact("Zoë", List.of()))));
        assertEquals("Favourites and 2 contacts", QuietHours.exceptions(night(true,
                new QuietHours.Contact("Zoë", List.of()), new QuietHours.Contact("Dad", List.of()))));
        assertEquals("Zoë and Dad", QuietHours.exceptions(night(false,
                new QuietHours.Contact("Zoë", List.of()), new QuietHours.Contact("Dad", List.of()))));
    }
}
