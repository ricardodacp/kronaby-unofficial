package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.*;

import org.junit.Test;

public class StaleBondDetectorTest {
    private static final int LINK_TIMEOUT = 8;

    private final StaleBondDetector detector = new StaleBondDetector();

    private boolean notEstablished() {
        return detector.failed(StaleBondDetector.NOT_ESTABLISHED, true);
    }

    @Test public void oneFailureToEstablishTheLinkIsNotAStalePairing() {
        assertFalse(notEstablished());
    }

    @Test public void onlyFailuresInARowMakeAStalePairing() {
        for (int i = 1; i < StaleBondDetector.FAILURES_NEEDED; i++) assertFalse(notEstablished());
        assertTrue(notEstablished());
        // The next series starts from nothing, so «Try again» gets the same chances.
        assertFalse(notEstablished());
    }

    @Test public void anyOtherEndingStartsTheCountAgain() {
        for (int i = 1; i < StaleBondDetector.FAILURES_NEEDED; i++) notEstablished();
        assertFalse(detector.failed(LINK_TIMEOUT, true));
        assertFalse(notEstablished());
        for (int i = 2; i < StaleBondDetector.FAILURES_NEEDED; i++) notEstablished();
        detector.reset();
        assertFalse(notEstablished());
    }

    @Test public void aLinkThatWasAlreadyUpDoesNotCount() {
        for (int i = 0; i < 2 * StaleBondDetector.FAILURES_NEEDED; i++) {
            assertFalse(detector.failed(StaleBondDetector.NOT_ESTABLISHED, false));
        }
    }

    @Test public void refusedAuthenticationIsProofAtOnce() {
        assertTrue(detector.failed(5, false));
        assertTrue(detector.failed(137, true));
    }
}
