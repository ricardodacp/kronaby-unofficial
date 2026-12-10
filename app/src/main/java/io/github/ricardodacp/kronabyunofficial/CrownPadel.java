package io.github.ricardodacp.kronabyunofficial;

import android.content.SharedPreferences;
import android.util.Log;
import java.util.List;

/**
 * Turns off the watch's own Timer on a crown press while the active profile gives that press an app action, and
 * gives it back otherwise, including when the press is set to the watch's own Timer.
 */
final class CrownPadel {
    static final String ENABLED = "padel_crown_pause_timer";
    static final int NONE = 15;
    static final int TIMER = 14;
    private static final String RESTORE = "padel_restore_crown_timer_";

    private final WatchLink link;
    private final SharedPreferences preferences;
    private String address;
    private boolean wanted;
    private boolean busy;
    private boolean suspended;
    private int generation;
    private Runnable settled;

    CrownPadel(WatchLink link, SharedPreferences preferences) {
        this.link = link;
        this.preferences = preferences;
    }

    static boolean usesCrown(Profiles.Profile profile) {
        Profiles.Action press = profile == null ? null : profile.action(1, 1);
        return press != null && !ActionCatalog.WATCH_TIMER.equals(press.type());
    }

    static List<Integer> payload(int mode) { return List.of(1, 1, 0, mode); }

    void connected(String address, boolean suppress) {
        if (!address.equals(this.address)) {
            unavailable();
            this.address = address;
        }
        request(suppress, null);
    }

    void request(boolean suppress, Runnable finished) {
        wanted = suppress;
        if (finished != null) settled = finished;
        reconcile();
    }

    void unavailable() {
        generation++;
        address = null;
        busy = suspended = false;
        finishPending();
    }

    private void reconcile() {
        if (busy) return;
        if (address == null || !link.supports("comp_btn")) { finishPending(); return; }
        String key = RESTORE + address;
        boolean hiding = wanted;
        if ((hiding && suspended) || (!hiding && !preferences.getBoolean(key, false))) {
            finishPending();
            return;
        }
        if (hiding && !preferences.edit().putBoolean(key, true).commit()) {
            finishPending();
            return;
        }
        busy = true;
        int operation = generation;
        link.send("comp_btn", payload(hiding ? NONE : TIMER), acknowledged -> {
            if (generation != operation) return;
            busy = false;
            if (acknowledged) {
                suspended = hiding;
                if (!hiding) preferences.edit().remove(key).commit();
                Log.i("ChronabyCrown", hiding ? "Crown freed from the watch's Timer" : "Watch's Timer back on the crown");
            } else {
                Log.w("ChronabyCrown", "The watch did not confirm the crown change");
            }
            if (wanted != hiding) reconcile();
            else finishPending();
        });
    }

    private void finishPending() {
        Runnable callback = settled;
        settled = null;
        if (callback != null) callback.run();
    }
}
