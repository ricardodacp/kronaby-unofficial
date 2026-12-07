package io.github.ricardodacp.kronabyunofficial;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/** The time as four Morse digits (24-hour), for the watch's motor: dot = one unit, dash = three. */
final class Morse {
    static final int DEFAULT_DOT_MS = 150;
    private static final String[] DIGITS = {"-----", ".----", "..---", "...--", "....-", ".....", "-....", "--...", "---..", "----."};

    private Morse() { }

    /** On/off timeline: one unit between signs, a long pause between digits so each can be counted. */
    static List<Integer> time(LocalTime time, int dotMs) {
        int dot = Math.max(60, Math.min(300, dotMs));
        String digits = String.format(java.util.Locale.ROOT, "%02d%02d", time.getHour(), time.getMinute());
        List<Integer> timeline = new ArrayList<>();
        for (int d = 0; d < digits.length(); d++) {
            String signs = DIGITS[digits.charAt(d) - '0'];
            for (int s = 0; s < signs.length(); s++) {
                if (!timeline.isEmpty()) timeline.add(s == 0 ? (d == 2 ? dot * 12 : dot * 7) : dot);
                timeline.add(signs.charAt(s) == '.' ? dot : dot * 3);
            }
        }
        return timeline;
    }

    static long duration(List<Integer> timeline) {
        long total = 0;
        for (int step : timeline) total += step;
        return total;
    }
}
