package pt.ricardo.pulsowatch;

import org.junit.Test;
import java.time.LocalDate;
import java.util.List;
import static org.junit.Assert.*;

public class StepHistoryTest {
    @Test public void decodesTwoAndFourFieldsAndChecksCalendarDay() {
        LocalDate day = LocalDate.of(2026, 12, 1);
        assertEquals(Integer.valueOf(7000), StepHistory.decode(List.of(7000L, 1L), day));
        assertEquals(Integer.valueOf(0), StepHistory.decode(List.of(0L, 11L, 44L, 1L), day));
        assertNull(StepHistory.decode(List.of(9000L, 30L), day));
        assertNull(StepHistory.decode(List.of(-1L, 1L), day));
        assertNull(StepHistory.decode(List.of(1000L, 0L, 1L), day));
    }

    @Test public void aggregatesCalendarPeriodsAndDistinguishesZeroFromMissingDays() {
        LocalDate wednesday = LocalDate.of(2026, 12, 2);
        var week = StepHistory.days(StepHistory.Period.WEEK, wednesday, date -> {
            if (date.equals(wednesday)) return 8000;
            if (date.equals(wednesday.minusDays(1))) return 0;
            return null;
        });
        assertEquals(LocalDate.of(2026, 11, 30), week.get(0).date());
        assertEquals(LocalDate.of(2026, 12, 6), week.get(6).date());
        var summary = StepHistory.summarize(week, 8000);
        assertEquals(8000, summary.total());
        assertEquals(2, summary.recorded());
        assertEquals(4000, summary.average());
        assertEquals(1, summary.met());
        assertEquals(29, StepHistory.days(StepHistory.Period.MONTH, LocalDate.of(2028, 2, 15), date -> null).size());
    }

    @Test public void wheelUsesShortSignedArcAtAngleWrap() {
        assertEquals(2, HandCalibration.deltaDegrees(179, -179), 0);
        assertEquals(-2, HandCalibration.deltaDegrees(-179, 179), 0);
        assertEquals(15, HandCalibration.deltaDegrees(-90, -75), 0);
    }

    @Test public void readsLegacyStepKeys() {
        var day = PulsoDatabase.LegacyKey.parse("AA:BB:CC:DD:EE:FF.2026-12-01");
        assertEquals("AA:BB:CC:DD:EE:FF", day.watch());
        assertEquals(LocalDate.of(2026, 12, 1), day.day());
        assertFalse(day.goal());
        assertTrue(PulsoDatabase.LegacyKey.parse("AA:BB:CC:DD:EE:FF.goal").goal());
        assertNull(PulsoDatabase.LegacyKey.parse("AA:BB:CC:DD:EE:FF.outra"));
        assertNull(PulsoDatabase.LegacyKey.parse("semponto"));
    }
}
