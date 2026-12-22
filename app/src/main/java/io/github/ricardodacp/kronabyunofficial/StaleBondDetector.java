package io.github.ricardodacp.kronabyunofficial;

/**
 * Tells a pairing the watch has forgotten from a bad moment on the radio. A refused authentication is proof. A link
 * that fails to be established (0x3E) is not: it is how a forgotten pairing ends, but also how an attempt ends at the
 * edge of the range. Only several of those in a row, with no other ending in between, count as a stale pairing. Kept
 * apart from {@link WatchLink} so it can be tested without Bluetooth.
 */
final class StaleBondDetector {
    /** GATT_INSUFFICIENT_AUTHENTICATION and GATT_AUTH_FAIL. */
    private static final int INSUFFICIENT_AUTHENTICATION = 5;
    private static final int AUTHENTICATION_FAILED = 137;
    /** HCI 0x3E, connection failed to be established. */
    static final int NOT_ESTABLISHED = 62;
    /** With {@link ReconnectPolicy}'s pauses, about 45 seconds of attempts that all fail the same way. */
    static final int FAILURES_NEEDED = 4;

    private int failures;

    /** The person asked to connect, the link worked or the watch did not answer: whatever was counted says nothing now. */
    void reset() {
        failures = 0;
    }

    /**
     * An attempt over a saved pairing ended with {@code status}; {@code linking} is false once the link was up.
     * Returns whether the pairing is stale, and then starts counting again.
     */
    boolean failed(int status, boolean linking) {
        boolean stale = status == INSUFFICIENT_AUTHENTICATION || status == AUTHENTICATION_FAILED;
        if (!stale && linking && status == NOT_ESTABLISHED) stale = ++failures >= FAILURES_NEEDED;
        else failures = 0;
        if (stale) failures = 0;
        return stale;
    }
}
