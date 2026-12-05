package pt.ricardo.pulsowatch;

import android.content.SharedPreferences;

/**
 * The watch's coin cell, read as a voltage. Kronaby firmware answers «vbat» with millivolts and has no percentage
 * (the «bat» event never comes from these watches). A lithium coin cell sits near 3 V for most of its life and
 * then falls, so the voltage says little about how full it is but clearly says when it is running out.
 * The thresholds are estimates from typical CR20xx discharge curves, not Kronaby figures.
 */
final class WatchBattery {
    /** At or above: «Normal». */
    static final int NORMAL_MV = 2700;
    /** Below: «Fraca», time to change the cell. Between the two: «A gastar-se». */
    static final int LOW_MV = 2500;
    private static final int EMPTY_MV = 2300;
    private static final int FULL_MV = 3100;
    /** {@link #level} at or below this is a low cell; matches {@link #LOW_MV}. */
    static final int LOW_LEVEL = (LOW_MV - 1 - EMPTY_MV) * 100 / (FULL_MV - EMPTY_MV);

    enum State { NORMAL, WEARING, LOW }

    record Reading(int millivolts, long at) {
        State state() {
            return millivolts >= NORMAL_MV ? State.NORMAL : millivolts >= LOW_MV ? State.WEARING : State.LOW;
        }

        /** 0–100 for the gauges; only a picture of the voltage between empty and fresh, not a charge. */
        int level() {
            return Math.max(0, Math.min(100, (millivolts - EMPTY_MV) * 100 / (FULL_MV - EMPTY_MV)));
        }

        String label() {
            return switch (state()) {
                case NORMAL -> "Normal";
                case WEARING -> "A gastar-se";
                case LOW -> "Fraca";
            };
        }

        String volts() {
            return String.format(java.util.Locale.forLanguageTag("pt-PT"), "%.2f V", millivolts / 1000f);
        }
    }

    private WatchBattery() { }

    static Reading read(SharedPreferences prefs, String address) {
        if (address == null || address.isEmpty()) return null;
        int millivolts = prefs.getInt("vbat_mv_" + address, -1);
        return millivolts <= 0 ? null : new Reading(millivolts, prefs.getLong("vbat_at_" + address, 0));
    }

    /**
     * Keeps the reading and reports whether this is the moment to warn: the second low reading in a row, once per
     * cell. A reading back at «Normal» means a new cell, so the warning can come again later.
     */
    static boolean save(SharedPreferences prefs, String address, int millivolts, long now) {
        Reading previous = read(prefs, address);
        Reading next = new Reading(millivolts, now);
        String warned = "vbat_warned_" + address;
        boolean warn = next.state() == State.LOW && previous != null && previous.state() == State.LOW
                && !prefs.getBoolean(warned, false);
        SharedPreferences.Editor edit = prefs.edit().putInt("vbat_mv_" + address, millivolts).putLong("vbat_at_" + address, now);
        if (warn) edit.putBoolean(warned, true);
        if (next.state() == State.NORMAL) edit.remove(warned);
        edit.apply();
        return warn;
    }
}
