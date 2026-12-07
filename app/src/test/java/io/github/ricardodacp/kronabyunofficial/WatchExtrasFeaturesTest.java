package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.junit.Test;

public class WatchExtrasFeaturesTest {
    // ------------------------------------------------------------------ alert slots

    @Test public void alertSlotsOnlyAddWhatIsMissing() {
        // As read from a Nord set up by the official app: alarm and Get moving on one buzz, step goal off.
        int[] official = {3, 0, 0};
        assertArrayEquals(official, WatchAlertSlots.wanted(official, true, false, false));
        assertArrayEquals(new int[]{3, 0x10, 0}, WatchAlertSlots.wanted(official, true, true, false));
        assertArrayEquals(new int[]{2, 0, 0}, WatchAlertSlots.wanted(official, true, false, true));
        // A watch that never met the official app: the alarm and a kept Get moving get a slot; step goal stays off.
        assertArrayEquals(new int[]{2, 0, 1}, WatchAlertSlots.wanted(new int[]{0, 0, 0}, true, false, false));
        assertArrayEquals(new int[]{0, 0, 1}, WatchAlertSlots.wanted(new int[]{0, 0, 0}, false, false, false));
        assertArrayEquals(new int[]{0, 0, 0}, WatchAlertSlots.wanted(new int[]{0, 0, 0}, false, false, true));
        // Out of range switched off is taken out of every slot.
        assertArrayEquals(new int[]{2, 4, 1}, WatchAlertSlots.wanted(new int[]{0x12, 0x14, 0x11}, false, false, false));
    }

    @Test public void alertSlotRepliesAreSlotMaps() {
        assertArrayEquals(new int[]{3, 0, 0}, WatchAlertSlots.parse(java.util.Map.of(1L, 3L, 2L, 0L, 3L, 0L, 4L, 0L, 5L, 0L, 6L, 0L)));
        assertNull(WatchAlertSlots.parse(List.of(5L, 15L, 15L)));
        assertNull(WatchAlertSlots.parse(java.util.Map.of(1L, 3L)));
        assertNull(WatchAlertSlots.parse(java.util.Map.of(1L, 3L, 2L, -1L, 3L, 0L)));
    }

    // ------------------------------------------------------------------ phone alarm

    @Test public void phoneAlarmIsCopiedOnItsWeekdayWithinAWeek() {
        ZoneId lisbon = ZoneId.of("Europe/Lisbon");
        Instant now = Instant.parse("2026-12-05T10:00:00Z");
        long sunday = Instant.parse("2026-12-06T07:30:00Z").toEpochMilli();
        assertArrayEquals(new int[]{7, 30, WatchSettings.dayBit(6)}, PhoneAlarm.mirror(sunday, now, lisbon));
        assertNull(PhoneAlarm.mirror(Instant.parse("2026-12-20T07:30:00Z").toEpochMilli(), now, lisbon));
        assertNull(PhoneAlarm.mirror(Instant.parse("2026-12-05T09:00:00Z").toEpochMilli(), now, lisbon));
    }

    @Test public void phoneAlarmTakesTheLastPlace() {
        List<WatchSettings.Alarm> own = new java.util.ArrayList<>();
        for (int i = 0; i < 8; i++) own.add(new WatchSettings.Alarm(6 + i, 0, WatchSettings.ALL_DAYS, true));
        List<Integer> withCopy = PhoneAlarm.payload(own, new int[]{7, 30, 2});
        assertEquals(24, withCopy.size());
        assertEquals(List.of(7, 30, 2), withCopy.subList(21, 24));
        assertEquals(24, PhoneAlarm.payload(own, null).size());
        assertEquals(List.of(), PhoneAlarm.payload(List.of(), null));
    }

    // ------------------------------------------------------------------ morse

    @Test public void morseSpellsFourDigits() {
        List<Integer> timeline = Morse.time(LocalTime.of(7, 5), 100);
        // 0 7 0 5: 20 signs, so 39 steps (on, off, on, …).
        assertEquals(39, timeline.size());
        assertEquals(300, (int) timeline.get(0)); // 0 starts with a dash
        assertEquals(1200, (int) timeline.get(19)); // the pause between hours and minutes is the longest
        assertEquals(timeline.stream().mapToLong(Integer::longValue).sum(), Morse.duration(timeline));
    }

    // ------------------------------------------------------------------ reminders

    @Test public void remindersFollowTheirGridInsideTheDay() {
        LocalDateTime morning = LocalDateTime.of(2026, 12, 5, 8, 0);
        assertEquals(LocalDateTime.of(2026, 12, 5, 10, 0), Reminders.next(morning, 9 * 60, 21 * 60, 60));
        assertEquals(LocalDateTime.of(2026, 12, 5, 11, 0), Reminders.next(LocalDateTime.of(2026, 12, 5, 10, 0), 9 * 60, 21 * 60, 60));
        assertEquals(LocalDateTime.of(2026, 12, 6, 10, 0), Reminders.next(LocalDateTime.of(2026, 12, 5, 21, 0), 9 * 60, 21 * 60, 60));
        // The chime starts on the first hour.
        assertEquals(LocalDateTime.of(2026, 12, 6, 8, 0), Reminders.next(LocalDateTime.of(2026, 12, 5, 22, 30), 7 * 60, 22 * 60, 60));
    }

    // ------------------------------------------------------------------ phone-driven dials

    @Test public void dialAnglesFollowTheirScale() {
        WatchSettings.Face main = new WatchSettings.Face(2, 1);
        WatchSettings.Face hundred = new WatchSettings.Face(1, 1 << 3);
        WatchSettings.Face day24 = new WatchSettings.Face(1, 1 << 1);
        assertArrayEquals(new int[]{150, 150}, RemoteDials.angles(RemoteDials.Content.RAIN, 50.0, null, hundred, 1));
        assertArrayEquals(new int[]{300, 300}, RemoteDials.angles(RemoteDials.Content.DAY, 120.0, null, main, 0));
        assertArrayEquals(new int[]{0, 0}, RemoteDials.angles(RemoteDials.Content.RAIN, null, null, hundred, 1));
        assertArrayEquals(new int[]{120, 120}, RemoteDials.angles(RemoteDials.Content.TEMPERATURE, 20.0, null, main, 0));
        assertArrayEquals(new int[]{345, 345}, RemoteDials.angles(RemoteDials.Content.TEMPERATURE, -5.0, null, hundred, 1));
        assertArrayEquals(new int[]{225, 180}, RemoteDials.angles(RemoteDials.Content.SUN, null, LocalTime.of(19, 30), main, 0));
        assertArrayEquals(new int[]{292, 292}, RemoteDials.angles(RemoteDials.Content.NEXT_ALARM, null, LocalTime.of(19, 30), day24, 1));
        assertArrayEquals(new int[]{330, 330}, RemoteDials.angles(RemoteDials.Content.UV, 14.0, null, main, 0));
    }

    @Test public void dialContentsDependOnThePrintedScale() {
        WatchSettings.Face hundred = new WatchSettings.Face(1, 1 << 3);
        WatchSettings.Face weekdays = new WatchSettings.Face(1, 1 << 5);
        assertTrue(RemoteDials.fits(RemoteDials.Content.MOON, hundred, 1));
        assertFalse(RemoteDials.fits(RemoteDials.Content.SUN, hundred, 1));
        assertTrue(RemoteDials.contentsFor(weekdays, 2).isEmpty());
        assertEquals(RemoteDials.Content.values().length, RemoteDials.contentsFor(weekdays, 0).size());
        assertEquals(36, RemoteDials.watchMode(2));
    }

    @Test public void moonAndProgress() {
        assertEquals(0, RemoteDials.moonPhase(Instant.parse("2000-01-06T18:14:00Z")), 0.01);
        // The full moon of 2026-12-24 is near the middle of the cycle.
        assertEquals(50, RemoteDials.moonPhase(Instant.parse("2026-12-24T01:28:00Z")), 3);
        assertEquals(50, RemoteDials.dayProgress(LocalDateTime.of(2026, 12, 5, 12, 0)), 0.01);
        assertEquals(0, RemoteDials.yearProgress(LocalDateTime.of(2026, 1, 1, 0, 0)), 0.01);
    }

    @Test public void forecastIsReadFromOpenMeteo() throws Exception {
        String body = "{\"current\":{\"temperature_2m\":14.3,\"uv_index\":2.1},"
                + "\"hourly\":{\"time\":[\"2026-12-05T09:00\",\"2026-12-05T10:00\",\"2026-12-05T11:00\"],"
                + "\"precipitation_probability\":[10,35,60]},"
                + "\"daily\":{\"sunrise\":[\"2026-12-05T07:40\",\"2026-12-06T07:41\"],\"sunset\":[\"2026-12-05T17:15\",\"2026-12-06T17:15\"]}}";
        RemoteDials.Weather weather = RemoteDials.Weather.parse(body, LocalDateTime.of(2026, 12, 5, 10, 20));
        assertEquals(14.3, weather.temperature(), 0.001);
        assertEquals(35, weather.rain(), 0.001);
        assertEquals(LocalTime.of(17, 15), weather.nextSunEvent(LocalDateTime.of(2026, 12, 5, 10, 20)));
        assertEquals(LocalTime.of(7, 41), weather.nextSunEvent(LocalDateTime.of(2026, 12, 5, 18, 0)));
        assertTrue(RemoteDials.forecastUrl(38.7223, -9.1393).contains("latitude=38.72&longitude=-9.14"));
    }

    // ------------------------------------------------------------------ macro, vibration

    @Test public void macroKeepsItsStepsButNoMacros() {
        Macro macro = new Macro(3000, List.of(new Profiles.Action("torch", "", "Torch"),
                new Profiles.Action("watch_vibrate", "2", "Vibrate")));
        Macro read = Macro.read(macro.write());
        assertEquals(3000, read.pauseMs());
        assertEquals(2, read.steps().size());
        assertEquals("watch_vibrate", read.steps().get(1).type());
        assertTrue(Macro.read("{\"steps\":[{\"type\":\"macro\"}]}").steps().isEmpty());
        assertTrue(Macro.read("not json").steps().isEmpty());
    }

    @Test public void strongerPulsesKeepTheirCount() {
        assertEquals("400,300,400,300,400", Vibration.strongPulses(3));
        assertTrue(Vibration.valid(Vibration.strongPulses(9)));
    }
}
