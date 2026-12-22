package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.*;

import org.junit.Test;

public class ReconnectPolicyTest {
    @Test public void firstDropRetriesDirectlyAfterAShortPause() {
        ReconnectPolicy policy = new ReconnectPolicy();
        assertEquals(ReconnectPolicy.QUICK_DELAY_MS, policy.afterDrop());
        assertFalse(policy.waitInBackground());
    }

    @Test public void aFailedQuickAttemptHandsTheWaitToAndroidAtOnce() {
        ReconnectPolicy policy = new ReconnectPolicy();
        policy.afterDrop();
        assertEquals(0L, policy.afterDrop());
        assertTrue(policy.waitInBackground());
    }

    @Test public void aFailedBackgroundWaitIsRenewedWithoutEnd() {
        ReconnectPolicy policy = new ReconnectPolicy();
        policy.afterDrop();
        policy.afterDrop();
        for (int i = 0; i < 5; i++) {
            assertEquals(ReconnectPolicy.RENEW_DELAY_MS, policy.afterDrop());
            assertTrue(policy.waitInBackground());
        }
    }

    @Test public void resetStartsAgainWithAQuickAttempt() {
        ReconnectPolicy policy = new ReconnectPolicy();
        policy.afterDrop();
        policy.afterDrop();
        policy.afterDrop();
        policy.reset();
        assertFalse(policy.waitInBackground());
        assertEquals(ReconnectPolicy.QUICK_DELAY_MS, policy.afterDrop());
        assertFalse(policy.waitInBackground());
    }

    @Test public void theWatchBackInRangeSkipsTheWaitButNotAgainRightAway() {
        ReconnectPolicy policy = new ReconnectPolicy();
        assertTrue(policy.backInRange(0));
        assertFalse(policy.backInRange(ReconnectPolicy.BACK_IN_RANGE_GAP_MS - 1));
        assertTrue(policy.backInRange(ReconnectPolicy.BACK_IN_RANGE_GAP_MS));
    }
}
