package io.github.ricardodacp.kronabyunofficial;

/**
 * When to try the watch again after the link drops, and how. One quick direct attempt covers a short glitch; after
 * that Android waits for the watch with no time limit and links as soon as it is back in range, even while the phone
 * sleeps. A background wait that fails is renewed. Kept apart from {@link WatchService} so it can be tested without
 * Bluetooth.
 */
final class ReconnectPolicy {
    /** Direct attempts after a drop, before waiting for the watch in the background. */
    static final int QUICK_RECONNECTS = 1;
    static final long QUICK_DELAY_MS = 5_000L;
    static final long RENEW_DELAY_MS = 30_000L;

    private int attempts;

    /** A new watch, a user retry or a working link: the next drop starts again with a quick attempt. */
    void reset() {
        attempts = 0;
    }

    /** Called after a drop worth retrying: how long to wait before the next attempt. */
    long afterDrop() {
        long delay = attempts < QUICK_RECONNECTS ? QUICK_DELAY_MS
                : attempts == QUICK_RECONNECTS ? 0L : RENEW_DELAY_MS;
        attempts = Math.min(attempts + 1, QUICK_RECONNECTS + 1);
        return delay;
    }

    /** Whether the attempt about to run should hand the wait to Android rather than connect directly. */
    boolean waitInBackground() {
        return attempts > QUICK_RECONNECTS;
    }
}
