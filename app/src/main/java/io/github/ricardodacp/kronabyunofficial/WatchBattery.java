package io.github.ricardodacp.kronabyunofficial;

import android.content.SharedPreferences;

/**
 * The watch's own verdict on its coin cell. Right after a connection the firmware sends the «error» event with
 * 22 (normal), 6 (low) or 5 (critical); see github.com/jonassjoh/kronaby, docs/protocol.md. There is no
 * percentage: «vbat» answers with millivolts whose scale is not known (a two-month-old cell reads about 2.44 V
 * while the watch reports it normal), so it is not used.
 */
final class WatchBattery {
    /** Gauge level for a low cell; at or below it the gauges turn red. */
    static final int LOW_LEVEL = 20;

    enum State {
        NORMAL(R.string.cell_normal, 100), LOW(R.string.cell_low, LOW_LEVEL), CRITICAL(R.string.cell_critical, 10);

        private final int label;
        /** Only a picture for the gauges, not a charge. */
        final int level;

        State(int label, int level) {
            this.label = label;
            this.level = level;
        }

        String label() { return Text.get(label); }

        boolean needsChange() { return this != NORMAL; }
    }

    record Reading(State state, long at) { }

    private WatchBattery() { }

    /** The state an «error» event carries, or null when the code is about something else. */
    static State fromErrorCode(Object payload) {
        if (!(payload instanceof Number code)) return null;
        return switch (code.intValue()) {
            case 22 -> State.NORMAL;
            case 6 -> State.LOW;
            case 5 -> State.CRITICAL;
            default -> null;
        };
    }

    static Reading read(SharedPreferences prefs, String address) {
        if (address == null || address.isEmpty()) return null;
        String name = prefs.getString("cell_state_" + address, null);
        if (name == null) return null;
        try {
            return new Reading(State.valueOf(name), prefs.getLong("cell_at_" + address, 0));
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }

    /**
     * Keeps the state and reports whether to warn: the first report that the cell needs changing, and again when
     * it turns critical. A normal report means a new cell, so a later low one warns again.
     */
    static boolean save(SharedPreferences prefs, String address, State state, long now) {
        Reading previous = read(prefs, address);
        boolean warn = state.needsChange() && (previous == null || previous.state().ordinal() < state.ordinal());
        prefs.edit().putString("cell_state_" + address, state.name()).putLong("cell_at_" + address, now)
                // The 0.9.2 voltage readings: dropped, the scale was wrong.
                .remove("vbat_mv_" + address).remove("vbat_at_" + address).remove("vbat_warned_" + address).apply();
        return warn;
    }
}
