package io.github.ricardodacp.kronabyunofficial;

import java.util.List;
import java.util.Map;

/**
 * The watch's own alerts (alarm, Get moving, step goal, phone out of range) each vibrate in one of three slots: one,
 * two or three buzzes. «alert_assign» holds one bit mask per slot. A type in no slot stays silent, and only the
 * official app sets them, so a watch reset or never paired with it rings its alarms without a sound. Protocol from
 * the jonassjoh/kronaby and victorcrimea/kronaby projects. Checked on a Nord: reading with {@code []} answers
 * {slot: mask} for slots 1–6, and writing [mask 1, mask 2, mask 3] sets slots 1–3 (reading with {@code 0} answers
 * something else). This app writes only what is missing or what the person switched, and keeps the rest.
 */
final class WatchAlertSlots {
    static final int ALARM = 0x01;
    static final int GET_MOVING = 0x02;
    static final int STEP_GOAL = 0x04;
    static final int OUT_OF_RANGE = 0x10;
    /** The «cap» field that says the watch can tell the phone went away. */
    static final int OUT_OF_RANGE_CAPABILITY = 27;

    private WatchAlertSlots() { }

    /** Slots 1–3 from the watch's {slot: mask} reply, or null when the reply is something else. */
    static int[] parse(Object reply) {
        if (!(reply instanceof Map<?, ?> fields)) return null;
        int[] slots = new int[3];
        for (int i = 0; i < 3; i++) {
            Object value = fields.get((long) (i + 1));
            if (value == null) value = fields.get(i + 1);
            if (!(value instanceof Number mask) || mask.intValue() < 0 || mask.intValue() > 0xff) return null;
            slots[i] = mask.intValue();
        }
        return slots;
    }

    /**
     * What to write: the alarm in some slot (three buzzes when it has none) and Get moving too while this app keeps
     * it on (one buzz), the out-of-range alert in slot two when wanted and nowhere when not, and the alarm left out
     * while {@code alarmMuted} (a ringing alarm without a slot goes on silently: the way to end it from the phone).
     * The step-goal alert is left as the watch has it: taking its slot away is probably how the official app turns it
     * off (a Nord set up by that app had it in no slot).
     */
    static int[] wanted(int[] current, boolean getMoving, boolean outOfRange, boolean alarmMuted) {
        int[] next = current.clone();
        int all = next[0] | next[1] | next[2];
        if (getMoving && (all & GET_MOVING) == 0) next[0] |= GET_MOVING;
        if ((all & ALARM) == 0) next[2] |= ALARM;
        for (int i = 0; i < 3; i++) next[i] &= ~OUT_OF_RANGE;
        if (outOfRange) next[1] |= OUT_OF_RANGE;
        if (alarmMuted) for (int i = 0; i < 3; i++) next[i] &= ~ALARM;
        return next;
    }

    static List<Integer> payload(int[] slots) {
        return List.of(slots[0], slots[1], slots[2]);
    }

    /** The official app's vibration of each slot (ids 8–10), normal or stronger: continuous pulses. */
    static List<List<Integer>> vibrations(boolean stronger) {
        return stronger
                ? List.of(List.of(8, 600), List.of(9, 400, 300, 400), List.of(10, 330, 250, 330, 250, 330))
                : List.of(List.of(8, 50, 25, 80, 25, 35, 25, 35, 25, 40, 25, 90),
                        List.of(9, 31, 30, 61, 30, 110, 300, 31, 30, 61, 30, 110),
                        List.of(10, 31, 30, 190, 300, 50, 30, 90, 300, 50, 30, 90));
    }
}
