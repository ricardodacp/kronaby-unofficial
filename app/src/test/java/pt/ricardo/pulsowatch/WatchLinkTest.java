package pt.ricardo.pulsowatch;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static pt.ricardo.pulsowatch.MessagePackTest.hex;

import org.junit.Test;

public class WatchLinkTest {
    @Test
    public void retriesEveryLostLinkButNotEndsThatNeedThePerson() {
        // The link dropped in the middle of a write overnight and the app never tried again.
        assertTrue(WatchLink.retryable("Não foi possível escrever no relógio"));
        assertTrue(WatchLink.retryable("O relógio demorou demasiado a responder"));
        assertTrue(WatchLink.retryable("Relógio desligado"));
        assertTrue(WatchLink.retryable(WatchLink.NO_ANSWER));
        assertTrue(WatchLink.retryable("Ligação Bluetooth interrompida (8)"));
        assertFalse(WatchLink.retryable(WatchLink.NOT_PAIRED));
        assertFalse(WatchLink.retryable(WatchLink.STALE_BOND));
        assertFalse(WatchLink.retryable(WatchLink.CONNECTING));
        assertFalse(WatchLink.retryable(WatchLink.WAITING));
        assertFalse(WatchLink.retryable(WatchLink.PAIRING));
    }

    @Test
    public void discoversCommandNamesAcrossPagesWithoutAssumingIds() {
        WatchLink.CommandMap discovery = new WatchLink.CommandMap();
        assertTrue(discovery.addPage(hex("81 00 81 08 a6 62 75 74 74 6f 6e")));
        assertTrue(discovery.addPage(hex("81 00 81 51 ae 76 69 62 72 61 74 6f 72 5f 73 74 61 72 74")));
        assertFalse(discovery.addPage(hex("81 00 c0")));
        assertEquals(Long.valueOf(8), discovery.idFor("button"));
        assertEquals(Long.valueOf(81), discovery.idFor("vibrator_start"));
        assertEquals("button", discovery.nameFor(8L));
        assertNull(discovery.idFor("unknown"));
    }

    @Test
    public void repeatedPageTerminatesDiscovery() {
        WatchLink.CommandMap discovery = new WatchLink.CommandMap();
        byte[] page = hex("81 00 81 08 a6 62 75 74 74 6f 6e");
        assertTrue(discovery.addPage(page));
        assertFalse(discovery.addPage(page));
    }

    @Test
    public void emptyMapTerminatesDiscovery() {
        assertFalse(new WatchLink.CommandMap().addPage(hex("80")));
        assertFalse(new WatchLink.CommandMap().addPage(hex("81 00 80")));
    }

    @Test
    public void conflictingIdsAndNamesAreRejected() {
        WatchLink.CommandMap discovery = new WatchLink.CommandMap();
        assertTrue(discovery.addPage(hex("81 00 81 08 a6 62 75 74 74 6f 6e")));
        assertThrows(IllegalArgumentException.class,
                () -> discovery.addPage(hex("81 00 81 09 a6 62 75 74 74 6f 6e")));
        assertThrows(IllegalArgumentException.class,
                () -> discovery.addPage(hex("81 00 81 08 a3 62 61 74")));
    }

    @Test
    public void rejectsResponseForDifferentCommand() {
        assertThrows(IllegalArgumentException.class,
                () -> WatchLink.replyValue("steps_day", 42, hex("81 2b 92 05 09")));
    }
}
