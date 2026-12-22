package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.*;

import java.util.List;
import org.junit.Test;

public class UnreadRemindersTest {
    private static final long EVERY = 5 * 60_000L;

    private final UnreadReminders<String> reminders = new UnreadReminders<>();

    private List<String> take(long now) {
        return reminders.take(now).stream().map(UnreadReminders.Due::key).toList();
    }

    @Test public void remindsAtEachIntervalAndStopsAfterTheLast() {
        reminders.follow("a", "alert", 1_000, EVERY, 2);
        assertEquals(1_000 + EVERY, reminders.nextDue());
        assertEquals(List.of(), take(EVERY));
        assertEquals(List.of("a"), take(1_000 + EVERY));
        assertEquals(1_000 + 2 * EVERY, reminders.nextDue());
        assertEquals(List.of("a"), take(1_000 + 2 * EVERY));
        assertEquals(-1, reminders.nextDue());
    }

    @Test public void aLateAlarmGivesOneReminderAndKeepsTheInterval() {
        reminders.follow("a", "alert", 0, EVERY, 3);
        assertEquals(List.of("a"), take(4 * EVERY));
        assertEquals(5 * EVERY, reminders.nextDue());
    }

    @Test public void theNextAlarmIsForTheEarliestNotification() {
        reminders.follow("a", "alert", 0, EVERY, 3);
        reminders.follow("b", "alert", 1_000, EVERY / 5, 3);
        assertEquals(1_000 + EVERY / 5, reminders.nextDue());
        assertTrue(reminders.stop("b"));
        assertFalse(reminders.stop("b"));
        assertEquals(EVERY, reminders.nextDue());
    }

    @Test public void aNewMessageInTheSameNotificationStartsAgain() {
        reminders.follow("a", "old", 0, EVERY, 1);
        reminders.follow("a", "new", 1_000, EVERY, 1);
        assertEquals(List.of(), take(EVERY));
        assertEquals("new", reminders.take(1_000 + EVERY).get(0).what());
    }

    @Test public void oneTooManyDropsTheOldest() {
        for (int i = 0; i <= UnreadReminders.MAX; i++) reminders.follow("n" + i, "alert", i, EVERY, 1);
        assertFalse(reminders.stop("n0"));
        assertEquals(UnreadReminders.MAX, take(EVERY + UnreadReminders.MAX).size());
    }
}
