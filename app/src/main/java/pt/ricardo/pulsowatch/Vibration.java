package pt.ricardo.pulsowatch;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Watch vibrations as one text spec:
 * <ul>
 *   <li>{@code s:3:n:f} — simple: count, shape (t tap, n normal, l long), strength (n normal, f strong);</li>
 *   <li>a pattern name, e.g. {@code sos} or {@code coracao};</li>
 *   <li>{@code r:120:n.n.l...} — rhythm: tempo in beats per minute and eighth-note cells
 *       ({@code .} rest, {@code t} tap, {@code n} normal, {@code l} long);</li>
 *   <li>{@code 1}–{@code 9} pulses, or a list of on/off milliseconds, from older versions.</li>
 * </ul>
 * Specs become an on/off timeline; {@link #chunks} cuts it into commands the watch accepts.
 */
final class Vibration {
    /** One watch command: at most 17 entries, a short payload and a short total time. */
    static final int MAX_ENTRIES = 17;
    static final int MAX_STEP_MS = 2000;
    static final int MAX_CHUNK_MS = 1400;
    static final int MAX_CHUNK_BYTES = 17;
    static final int MAX_TOTAL_MS = 20_000;

    record Chunk(int at, List<Integer> pattern) { }

    /** Named patterns, in the order the picker shows them. */
    static final String[] PATTERNS = {"coracao", "crescente", "ondas", "sos", "porta", "rock", "galope", "telefone", "forte"};
    static final String[] PATTERN_NAMES = {"Batimento cardíaco", "Crescente", "Ondas", "SOS", "Bater à porta", "Bum bum pá", "Galope", "Telefone antigo", "Três longas"};
    static final String[] PATTERN_HINTS = {"Dois toques, como o coração", "Cada vibração mais longa", "Sobe e desce",
            "Três curtas, três longas, três curtas", "Toc, toc-toc, toc, toc… toc-toc", "O ritmo de estádio: duas batidas e uma palma",
            "Três toques rápidos, duas vezes", "Dois toques longos de campainha", "Para não deixar passar"};

    // Older preset keys still accepted in saved settings.
    static final String[] PRESETS = {"curta", "longa", "dupla", "tripla", "coracao", "crescente", "sos", "forte"};
    static final String[] PRESET_NAMES = {"Curta", "Longa", "Dupla", "Tripla", "Batimento cardíaco", "Crescente", "SOS", "Três longas"};

    static final String[] SHAPES = {"t", "n", "l"};
    static final String[] SHAPE_NAMES = {"Toque", "Normal", "Longa"};
    static final String[] STRENGTHS = {"n", "f"};
    static final String[] STRENGTH_NAMES = {"Normal", "Forte"};

    private Vibration() { }

    static String simple(int count, String shape, String strength) {
        return "s:" + count + ":" + shape + ":" + strength;
    }

    static String rhythm(int bpm, String cells) {
        return "r:" + bpm + ":" + cells;
    }

    /** The full on/off timeline in milliseconds, starting with "on", or null when the spec is not valid. */
    static List<Integer> parse(String spec) {
        String value = spec == null ? "" : spec.trim().toLowerCase(Locale.ROOT);
        List<Integer> timeline;
        if (value.isEmpty()) timeline = pulses(1);
        else if (value.matches("[1-9]")) timeline = pulses(Integer.parseInt(value));
        else if (value.startsWith("s:")) timeline = simpleTimeline(value);
        else if (value.startsWith("r:")) timeline = rhythmTimeline(value);
        else {
            timeline = pattern(value);
            if (timeline == null) timeline = custom(value);
        }
        if (timeline == null || timeline.isEmpty() || timeline.size() % 2 == 0) return null;
        int total = 0;
        for (int i = 0; i < timeline.size(); i++) {
            int step = timeline.get(i);
            if (step > MAX_STEP_MS || (i % 2 == 0 && step < 20) || step < 0) return null;
            total += step;
        }
        return total <= MAX_TOTAL_MS ? List.copyOf(timeline) : null;
    }

    /** The «stronger» notification: as many pulses, 400 ms each with 300 ms between. */
    static String strongPulses(int pulses) {
        StringBuilder spec = new StringBuilder("400");
        for (int p = 1; p < Math.max(1, Math.min(9, pulses)); p++) spec.append(",300,400");
        return spec.toString();
    }

    static boolean valid(String spec) {
        return parse(spec) != null;
    }

    static int duration(String spec) {
        List<Integer> timeline = parse(spec);
        if (timeline == null) return 0;
        int total = 0;
        for (int step : timeline) total += step;
        return total;
    }

    static String describe(String spec) {
        String value = spec == null ? "" : spec.trim().toLowerCase(Locale.ROOT);
        if (value.isEmpty() || value.equals("1")) return "1 impulso";
        if (value.matches("[2-9]")) return value + " impulsos";
        if (value.startsWith("s:")) {
            String[] parts = value.split(":");
            if (parts.length == 4) {
                int count = Integer.parseInt(parts[1]);
                String shape = switch (parts[2]) {
                    case "t" -> count == 1 ? "toque" : "toques";
                    case "l" -> count == 1 ? "longa" : "longas";
                    default -> count == 1 ? "normal" : "normais";
                };
                return count + " " + shape + (parts[3].equals("f") ? (count == 1 ? " forte" : " fortes") : "");
            }
        }
        if (value.startsWith("r:")) {
            String[] parts = value.split(":");
            return parts.length == 3 ? "Ritmo a " + parts[1] + " bpm" : "Ritmo";
        }
        for (int i = 0; i < PATTERNS.length; i++) if (PATTERNS[i].equals(value)) return PATTERN_NAMES[i];
        for (int i = 0; i < PRESETS.length; i++) if (PRESETS[i].equals(value)) return PRESET_NAMES[i];
        return "Padrão " + value;
    }

    /**
     * Cuts a timeline into watch commands. Each chunk starts with "on", ends with "on", keeps within the
     * entry, payload and time limits, and says when (ms after the start) it must be sent.
     */
    static List<Chunk> chunks(List<Integer> timeline) {
        List<Chunk> chunks = new ArrayList<>();
        if (timeline == null || timeline.isEmpty()) return chunks;
        int clock = 0;
        int index = 0;
        while (index < timeline.size()) {
            int start = clock;
            List<Integer> pattern = new ArrayList<>();
            int bytes = 1;
            int time = 0;
            // Always take at least one "on" step, shortened if it alone breaks the time limit.
            int first = Math.min(timeline.get(index), MAX_CHUNK_MS);
            pattern.add(first);
            bytes += intBytes(first);
            time += first;
            clock += timeline.get(index);
            index++;
            while (index + 1 < timeline.size()) {
                int off = timeline.get(index);
                int on = timeline.get(index + 1);
                if (pattern.size() + 2 > MAX_ENTRIES || bytes + intBytes(off) + intBytes(on) > MAX_CHUNK_BYTES
                        || time + off + on > MAX_CHUNK_MS) break;
                pattern.add(off);
                pattern.add(on);
                bytes += intBytes(off) + intBytes(on);
                time += off + on;
                clock += off + on;
                index += 2;
            }
            chunks.add(new Chunk(start, List.copyOf(pattern)));
            if (index < timeline.size()) {
                clock += timeline.get(index);
                index++;
            }
        }
        return chunks;
    }

    static int intBytes(int value) {
        return value < 128 ? 1 : value < 256 ? 2 : 3;
    }

    static List<Integer> pulses(int count) {
        if (count < 1 || count > 9) return null;
        List<Integer> pattern = new ArrayList<>(count * 2 - 1);
        pattern.add(150);
        for (int p = 1; p < count; p++) {
            pattern.add(100);
            pattern.add(150);
        }
        return pattern;
    }

    private static List<Integer> simpleTimeline(String value) {
        String[] parts = value.split(":");
        if (parts.length != 4 || !parts[1].matches("[1-9]")) return null;
        int count = Integer.parseInt(parts[1]);
        boolean strong = parts[3].equals("f");
        if (!parts[3].matches("[nf]")) return null;
        int on;
        int off;
        switch (parts[2]) {
            case "t" -> { on = 60; off = 160; }
            case "n" -> { on = 180; off = 170; }
            case "l" -> { on = 550; off = 260; }
            default -> { return null; }
        }
        if (strong) {
            // The motor only switches on and off: stronger means longer pulses that blend together.
            on = Math.min(900, Math.round(on * 1.7f));
            off = Math.round(off * 0.7f);
        }
        List<Integer> timeline = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (i > 0) timeline.add(off);
            timeline.add(on);
        }
        return timeline;
    }

    private static List<Integer> rhythmTimeline(String value) {
        String[] parts = value.split(":");
        if (parts.length != 3 || !parts[1].matches("[0-9]{2,3}") || !parts[2].matches("[.tnl]{1,32}")) return null;
        int bpm = Integer.parseInt(parts[1]);
        if (bpm < 40 || bpm > 240) return null;
        int cell = Math.round(60000f / bpm / 2f);
        List<Integer> timeline = new ArrayList<>();
        int pendingOff = 0;
        for (char c : parts[2].toCharArray()) {
            int on = switch (c) {
                case 't' -> Math.min(70, Math.round(cell * 0.35f));
                case 'n' -> Math.round(cell * 0.6f);
                case 'l' -> Math.round(cell * 0.92f);
                default -> 0;
            };
            if (on == 0) {
                if (!timeline.isEmpty()) pendingOff += cell;
                continue;
            }
            if (!timeline.isEmpty()) timeline.add(pendingOff);
            timeline.add(Math.max(20, on));
            pendingOff = cell - on;
        }
        return timeline.isEmpty() ? null : timeline;
    }

    private static List<Integer> pattern(String key) {
        return switch (key) {
            case "curta" -> List.of(120);
            case "longa" -> List.of(700);
            case "dupla" -> List.of(150, 120, 150);
            case "tripla" -> List.of(150, 120, 150, 120, 150);
            case "coracao", "coração" -> List.of(120, 100, 220, 600, 120, 100, 220);
            case "crescente" -> List.of(80, 200, 160, 200, 260, 200, 400, 200, 600);
            case "ondas" -> List.of(80, 120, 160, 120, 300, 120, 160, 120, 80, 400, 80, 120, 160, 120, 300, 120, 160, 120, 80);
            case "sos" -> List.of(120, 120, 120, 120, 120, 350, 400, 150, 400, 150, 400, 350, 120, 120, 120, 120, 120);
            case "porta" -> List.of(90, 210, 90, 60, 90, 210, 90, 330, 90, 210, 90);
            case "rock" -> List.of(220, 160, 220, 160, 90, 500, 220, 160, 220, 160, 90);
            case "galope" -> List.of(70, 70, 70, 70, 150, 300, 70, 70, 70, 70, 150);
            case "telefone" -> List.of(40, 30, 40, 30, 40, 30, 40, 30, 40, 30, 40, 400, 40, 30, 40, 30, 40, 30, 40, 30, 40, 30, 40);
            case "forte" -> List.of(400, 300, 400, 300, 400);
            default -> null;
        };
    }

    private static List<Integer> custom(String value) {
        if (!value.matches("[0-9]+(\\s*[,;\\s]\\s*[0-9]+)*")) return null;
        String[] parts = value.split("\\s*[,;\\s]\\s*");
        if (parts.length % 2 == 0 || parts.length > 99) return null;
        List<Integer> pattern = new ArrayList<>(parts.length);
        for (String part : parts) {
            if (part.length() > 5) return null;
            pattern.add(Integer.parseInt(part));
        }
        return pattern;
    }
}
