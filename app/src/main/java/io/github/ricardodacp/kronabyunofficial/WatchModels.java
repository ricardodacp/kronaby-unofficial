package io.github.ricardodacp.kronabyunofficial;

import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The watch family and dial layout for the product reference a Kronaby reports in Bluetooth's Device Information
 * («A1000-1610»). The watch only gives the reference; the families come from retailer listings and kronaby.com pages
 * that name both, and only references with a clear match are here. The dial layouts come from the product photos on
 * kronaby.com; the newer references (Sekel 3123, 3125, 3759, 3777, 0713, Carat 1400, Diver 3778) are the product codes
 * kronaby.com sells today, assumed to report as A1000- and the same four digits. See docs/protocol.md, «Model references».
 */
final class WatchModels {
    /** What marks the hours. */
    enum Numerals { NONE, QUARTERS, ALL }

    /** The hour indices: dots on the minute track, or applied batons of three weights. */
    enum Indices { DOTS, THIN_BATONS, BATONS, BOLD_BATONS }

    /** The scale around the dial: 0–100 over 300°, minutes in fives, or a diver's rotating bezel. */
    enum Flange { PERCENT, MINUTES, DIVER }

    /** A sub-dial: a 0–100 scale (steps or battery) or the day of the week. */
    enum Subdial { PERCENT, WEEKDAY }

    /**
     * A dial layout. {@code subdials} has one entry per hour position (index 0 is twelve); null where there is none.
     */
    record Dial(Numerals numerals, Indices indices, Flange flange, Subdial[] subdials) {
        static Dial of(Numerals numerals, Indices indices, Flange flange) {
            return new Dial(numerals, indices, flange, new Subdial[12]);
        }

        Dial with(int hour, Subdial subdial) {
            Subdial[] next = subdials.clone();
            next[hour % 12] = subdial;
            return new Dial(numerals, indices, flange, next);
        }

        boolean hasSubdials() {
            return !subdialHours().isEmpty();
        }

        /** The hour positions of the sub-dials, clockwise from twelve. */
        List<Integer> subdialHours() {
            List<Integer> hours = new ArrayList<>();
            for (int hour = 0; hour < 12; hour++) if (subdials[hour] != null) hours.add(hour);
            return hours;
        }
    }

    /** For a watch whose reference is not known yet: dots, the quarter numerals and the 0–100 flange. */
    static final Dial GENERIC = Dial.of(Numerals.QUARTERS, Indices.DOTS, Flange.PERCENT);
    /** Nord, 38 and 41 mm: a numeral at every hour, a dot beside each, the 0–100 flange. */
    static final Dial NORD = Dial.of(Numerals.ALL, Indices.DOTS, Flange.PERCENT);
    /** Sekel 38 mm and Carat: thin batons only, the 0–100 flange. */
    static final Dial SLIM = Dial.of(Numerals.NONE, Indices.THIN_BATONS, Flange.PERCENT);
    /** Sekel 43 mm: batons, minutes on the flange, a 0–100 sub-dial at six. */
    static final Dial SEKEL_43 = Dial.of(Numerals.NONE, Indices.BATONS, Flange.MINUTES).with(6, Subdial.PERCENT);
    /** Sekel 41 mm: bold batons with lume plots, minutes on the flange, a 0–100 sub-dial at six. */
    static final Dial SEKEL_41 = Dial.of(Numerals.NONE, Indices.BOLD_BATONS, Flange.MINUTES).with(6, Subdial.PERCENT);
    /** Apex: numerals and dots, minutes on the flange, a 0–100 sub-dial at six. */
    static final Dial APEX = Dial.of(Numerals.ALL, Indices.DOTS, Flange.MINUTES).with(6, Subdial.PERCENT);
    /** Apex A1000-3112: the day of the week at nine and a 0–100 sub-dial at three. */
    static final Dial APEX_DUO = Dial.of(Numerals.ALL, Indices.DOTS, Flange.MINUTES).with(9, Subdial.WEEKDAY).with(3, Subdial.PERCENT);
    /** Diver, 45.7 mm: a rotating diver's bezel, bold lume batons, the day of the week at nine and 0–100 at three. */
    static final Dial DIVER = Dial.of(Numerals.NONE, Indices.BOLD_BATONS, Flange.DIVER).with(9, Subdial.WEEKDAY).with(3, Subdial.PERCENT);

    private record Model(String family, Dial dial) { }

    private static final Map<String, Model> MODELS = new HashMap<>();

    private static void add(String family, Dial dial, String... references) {
        for (String reference : references) MODELS.put(reference, new Model(family, dial));
    }

    static {
        // Nord: 38 mm (BT002 movement) and 41 mm.
        add("Nord", NORD, "0710", "0711", "0712", "0793", "1610", "3126", "3128");
        // Sekel: 38, 41 and 43 mm, each with its own dial.
        add("Sekel", SLIM, "0556", "0657", "0658");
        add("Sekel", SEKEL_43, "0713", "0714", "0715", "0719", "0720");
        add("Sekel", SEKEL_41, "3122");
        // The later Sekel 41 mm: thin batons and the 0–100 flange, like the 38 mm.
        add("Sekel", SLIM, "3123", "3125", "3759", "3777");
        // Apex: 43 mm (BT001 movement). 1602 and 1603 have no photo on kronaby.com; they take the usual Apex dial.
        add("Apex", APEX, "0729", "0730", "0731", "1426", "1602", "1603");
        add("Apex", APEX_DUO, "3112");
        // Carat: 38 mm.
        add("Carat", SLIM, "0717", "1400", "1401", "2447");
        // Diver: 45.7 mm.
        add("Diver", DIVER, "3778");
    }

    private WatchModels() { }

    private static Model model(String reference) {
        if (reference == null) return null;
        String code = reference.trim().toUpperCase(Locale.ROOT).replace(" ", "");
        if (!code.matches("A1000-?\\d{4}")) return null;
        return MODELS.get(code.substring(code.length() - 4));
    }

    /** «Kronaby Nord» for «A1000-1610» (also «A10001610»), or null when the reference is not known. */
    static String name(String reference) {
        Model model = model(reference);
        return model == null ? null : "Kronaby " + model.family;
    }

    /** The reference the selected watch last reported, or null. */
    static String currentReference(SharedPreferences preferences) {
        String address = preferences.getString("watch_address", "");
        return address.isEmpty() ? null : preferences.getString("watch_model_" + address, null);
    }

    /** The dial layout of the selected watch; {@link #GENERIC} when its reference is not known. */
    static Dial current(SharedPreferences preferences) {
        return dial(currentReference(preferences));
    }

    /**
     * The hour position on the watch of each dial it reports (cap field 21, in its order), or -1: always for the main
     * dial, and for every small dial when they cannot be matched to this model's sub-dials. One sub-dial matches by
     * count; with several, the printed scales tell them apart (days of the week, 0–100).
     */
    static int[] faceHours(Dial dial, List<WatchSettings.Face> faces) {
        int[] hours = new int[faces.size()];
        java.util.Arrays.fill(hours, -1);
        List<Integer> positions = dial.subdialHours();
        if (faces.size() - 1 != positions.size() || positions.isEmpty()) return hours;
        if (positions.size() == 1) {
            hours[1] = positions.get(0);
            return hours;
        }
        List<Integer> used = new ArrayList<>();
        for (int i = 1; i < faces.size(); i++) {
            WatchModels.Subdial kind = faces.get(i).weekdays() ? Subdial.WEEKDAY : faces.get(i).percent() ? Subdial.PERCENT : null;
            int match = -1;
            for (int hour : positions) if (dial.subdials()[hour] == kind && !used.contains(hour)) { match = hour; break; }
            if (match < 0) {
                java.util.Arrays.fill(hours, -1);
                return hours;
            }
            used.add(match);
            hours[i] = match;
        }
        return hours;
    }

    /** «Main dial and small dial at 6 o’clock» for a model with sub-dials; null for one with the main dial only. */
    static String dialsSummary(Dial dial) {
        List<Integer> positions = dial.subdialHours();
        if (positions.isEmpty()) return null;
        return positions.size() == 1 ? Text.get(R.string.dials_main_and_small, positions.get(0) == 0 ? 12 : positions.get(0))
                : Text.get(R.string.dials_main_and_smalls, positions.size());
    }

    /** The dial layout for a reference; {@link #GENERIC} when it is not known. */
    static Dial dial(String reference) {
        Model model = model(reference);
        return model == null ? GENERIC : model.dial;
    }
}
