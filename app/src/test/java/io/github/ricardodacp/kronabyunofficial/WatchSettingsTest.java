package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.*;

import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class WatchSettingsTest {
    @Test public void onlyEnabledAlarmsAreSentAsAFlatList() {
        List<WatchSettings.Alarm> alarms = List.of(
                new WatchSettings.Alarm(7, 0, WatchSettings.WORKDAYS, true),
                new WatchSettings.Alarm(9, 30, WatchSettings.WEEKEND, false),
                new WatchSettings.Alarm(22, 15, WatchSettings.dayBit(6), true));
        assertEquals(List.of(7, 0, 0x3e, 22, 15, 0x80), WatchSettings.alarmsPayload(alarms));
        assertEquals(List.of(), WatchSettings.alarmsPayload(List.of()));
        assertEquals("Weekdays", alarms.get(0).daysText());
        assertEquals("Sun", alarms.get(2).daysText());
        assertThrows(IllegalArgumentException.class, () -> new WatchSettings.Alarm(7, 0, 1, true));
    }

    @Test public void stillnessIsOffWithZerosAndNeedsAnOrderedWindow() {
        assertEquals(List.of(60, 10, 8, 19), WatchSettings.stillnessPayload(true, 8, 19));
        assertEquals(List.of(0, 0, 0, 0), WatchSettings.stillnessPayload(false, 8, 19));
        assertNull(WatchSettings.stillnessPayload(true, 19, 8));
        assertNull(WatchSettings.stillnessPayload(true, 8, 24));
    }

    @Test public void dialLayoutComesFromTheCapabilities() {
        // Apex-like: main 0–12/0–60, right 0–100 and 1–31, left 0–24 and weekdays.
        Map<Long, Object> cap = Map.of(21L, List.of(
                List.of(List.of("h", "m"), 0b101L),
                List.of(List.of("r"), 0b11000L),
                List.of(List.of("l"), 0b100010L)), 4L, true);
        List<WatchSettings.Face> faces = WatchSettings.faces(cap);
        assertEquals(3, faces.size());
        assertEquals(2, faces.get(0).hands());
        assertTrue(WatchSettings.remoteHands(cap));
        assertEquals(List.of(5, 1, 0, 4), WatchSettings.modesFor(faces.get(0), 0));
        assertEquals(List.of(0, 4), WatchSettings.modesFor(faces.get(1), 1));
        assertEquals(List.of(5, 1, 28), WatchSettings.modesFor(faces.get(2), 2));
    }

    @Test public void olderLayoutHasOnlyHandCounts() {
        List<WatchSettings.Face> faces = WatchSettings.faces(Map.of(1L, List.of(List.of("h", "m"), List.of("s"))));
        assertEquals(2, faces.size());
        assertEquals(List.of(5, 1), WatchSettings.modesFor(faces.get(1), 1));
        assertEquals(List.of(), WatchSettings.faces(Map.of()));
    }

    @Test public void worldTimeIsTheOffsetAheadWrappedIntoADay() {
        Instant winter = Instant.parse("2026-01-15T12:00:00Z");
        assertEquals(List.of(19, 0), WatchSettings.timezonePayload(ZoneId.of("America/New_York"), ZoneId.of("Europe/Lisbon"), winter));
        assertEquals(List.of(5, 30), WatchSettings.timezonePayload(ZoneId.of("Asia/Kolkata"), ZoneId.of("Europe/Lisbon"), winter));
        assertEquals(List.of(0, 0), WatchSettings.timezonePayload(ZoneId.of("UTC"), ZoneId.of("Europe/Lisbon"), winter));
    }
}
