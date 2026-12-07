package pt.ricardo.pulsowatch;

import java.util.Locale;
import java.util.Map;

/**
 * The watch family for the product reference a Kronaby reports in Bluetooth's Device Information («A1000-1610»).
 * The watch only gives the reference; the families come from retailer listings and kronaby.com pages that name
 * both, and only references with a clear match are here. See docs/protocol.md, «Model references».
 */
final class WatchModels {
    private static final Map<String, String> FAMILIES = Map.ofEntries(
            // Nord: 38 mm (BT002 movement) and 41 mm.
            Map.entry("0710", "Nord"), Map.entry("0711", "Nord"), Map.entry("0712", "Nord"), Map.entry("0793", "Nord"),
            Map.entry("1610", "Nord"), Map.entry("3126", "Nord"), Map.entry("3128", "Nord"),
            // Sekel: 38, 41 and 43 mm.
            Map.entry("0556", "Sekel"), Map.entry("0657", "Sekel"), Map.entry("0658", "Sekel"), Map.entry("0714", "Sekel"),
            Map.entry("0715", "Sekel"), Map.entry("0719", "Sekel"), Map.entry("0720", "Sekel"), Map.entry("3122", "Sekel"),
            // Apex: 43 mm (BT001 movement).
            Map.entry("0729", "Apex"), Map.entry("0730", "Apex"), Map.entry("0731", "Apex"), Map.entry("1426", "Apex"),
            Map.entry("1602", "Apex"), Map.entry("1603", "Apex"), Map.entry("3112", "Apex"),
            // Carat: 38 mm.
            Map.entry("0717", "Carat"), Map.entry("1401", "Carat"), Map.entry("2447", "Carat"));

    private WatchModels() { }

    /** «Kronaby Nord» for «A1000-1610» (also «A10001610»), or null when the reference is not known. */
    static String name(String reference) {
        if (reference == null) return null;
        String code = reference.trim().toUpperCase(Locale.ROOT).replace(" ", "");
        if (!code.matches("A1000-?\\d{4}")) return null;
        String family = FAMILIES.get(code.substring(code.length() - 4));
        return family == null ? null : "Kronaby " + family;
    }
}
