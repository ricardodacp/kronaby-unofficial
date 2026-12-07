package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.util.List;
import org.junit.Test;

public class WatchModelsTest {
    @Test
    public void referenceNamesTheFamily() {
        assertEquals("Kronaby Nord", WatchModels.name("A1000-1610"));
        assertEquals("Kronaby Nord", WatchModels.name(" a10001610 "));
        assertEquals("Kronaby Apex", WatchModels.name("A1000-3112"));
        assertNull(WatchModels.name("A1000-1609"));
        assertNull(WatchModels.name("Kronaby"));
        assertNull(WatchModels.name(null));
    }

    @Test
    public void nordShowsEveryHourNumeral() {
        WatchModels.Dial nord = WatchModels.dial("A1000-1610");
        assertSame(WatchModels.NORD, nord);
        assertEquals(WatchModels.Numerals.ALL, nord.numerals());
        assertEquals(WatchModels.Flange.PERCENT, nord.flange());
        assertFalse(nord.hasSubdials());
    }

    @Test
    public void eachSekelSizeHasItsOwnDial() {
        assertSame(WatchModels.SLIM, WatchModels.dial("A1000-0556"));
        assertSame(WatchModels.SEKEL_43, WatchModels.dial("A1000-0714"));
        assertSame(WatchModels.SEKEL_41, WatchModels.dial("A1000-3122"));
        assertEquals(WatchModels.Subdial.PERCENT, WatchModels.SEKEL_43.subdials()[6]);
        assertEquals(WatchModels.Indices.BOLD_BATONS, WatchModels.SEKEL_41.indices());
    }

    @Test
    public void apexDuoHasTwoSubdials() {
        WatchModels.Dial duo = WatchModels.dial("A1000-3112");
        assertEquals(WatchModels.Subdial.WEEKDAY, duo.subdials()[9]);
        assertEquals(WatchModels.Subdial.PERCENT, duo.subdials()[3]);
        assertNull(duo.subdials()[6]);
        assertTrue(WatchModels.APEX.hasSubdials());
    }

    @Test
    public void newerReferencesAndTheDiver() {
        assertEquals("Kronaby Diver", WatchModels.name("A1000-3778"));
        assertSame(WatchModels.DIVER, WatchModels.dial("A1000-3778"));
        assertEquals(WatchModels.Flange.DIVER, WatchModels.DIVER.flange());
        assertSame(WatchModels.SLIM, WatchModels.dial("A1000-3777"));
        assertSame(WatchModels.SEKEL_43, WatchModels.dial("A1000-0713"));
    }

    @Test
    public void reportedDialsAreMatchedToTheirPositions() {
        WatchSettings.Face main = new WatchSettings.Face(2, 1);
        WatchSettings.Face percent = new WatchSettings.Face(1, 1 << 3);
        WatchSettings.Face weekdays = new WatchSettings.Face(1, 1 << 5);
        assertArrayEquals(new int[]{-1, 6}, WatchModels.faceHours(WatchModels.SEKEL_43, List.of(main, percent)));
        // Two sub-dials: told apart by their printed scales, in whatever order the watch reports them.
        assertArrayEquals(new int[]{-1, 3, 9}, WatchModels.faceHours(WatchModels.APEX_DUO, List.of(main, percent, weekdays)));
        assertArrayEquals(new int[]{-1, 9, 3}, WatchModels.faceHours(WatchModels.DIVER, List.of(main, weekdays, percent)));
        // A count or scale that does not fit the model leaves the small dials unnamed.
        assertArrayEquals(new int[]{-1, -1}, WatchModels.faceHours(WatchModels.NORD, List.of(main, percent)));
        assertArrayEquals(new int[]{-1, -1, -1}, WatchModels.faceHours(WatchModels.APEX_DUO, List.of(main, percent, percent)));
        assertArrayEquals(new int[]{-1}, WatchModels.faceHours(WatchModels.APEX, List.of(main)));
    }

    @Test
    public void savedFacesRoundTrip() {
        List<WatchSettings.Face> faces = List.of(new WatchSettings.Face(2, 1), new WatchSettings.Face(1, 40));
        assertEquals(faces, WatchSettings.readFaces(WatchSettings.facesJson(faces)));
        assertEquals(List.of(), WatchSettings.readFaces("not json"));
        assertEquals(List.of(), WatchSettings.readFaces(null));
    }

    @Test
    public void unknownReferenceGetsTheGenericDial() {
        assertSame(WatchModels.GENERIC, WatchModels.dial("A1000-1609"));
        assertSame(WatchModels.GENERIC, WatchModels.dial(null));
        assertEquals(WatchModels.Numerals.QUARTERS, WatchModels.GENERIC.numerals());
    }
}
