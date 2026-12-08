package io.github.ricardodacp.kronabyunofficial;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * A plain-text report to attach to a bug report, so users do not need adb: app, phone and watch
 * details plus the app's recent log lines. Android only lets an app read its own log, and the
 * app never logs notification text, names or numbers; the watch's Bluetooth address is hidden.
 * The report stays in English because it is read by the maintainer, not shown in the app.
 */
final class DiagnosticReport {
    static final String[] TAGS = {"ChronabyLink", "ChronabyService", "ChronabyAutomation", "ChronabyCrown", "ChronabyDials"};
    static final int MAX_LOG_LINES = 400;
    static final String HIDDEN_ADDRESS = "XX:XX:XX:XX:XX:XX";
    private static final Pattern BLUETOOTH_ADDRESS = Pattern.compile("(?i)(?<![0-9a-f:])[0-9a-f]{2}(?::[0-9a-f]{2}){5}(?![0-9a-f:])");

    private DiagnosticReport() { }

    /** Facts about the app, the phone and the selected watch; {@code null} values print as «unknown». */
    record Details(String appVersion, String android, String phone, String watchReference, String watchFamily,
                   String firmware, boolean connected, int commands, String language) { }

    /** Builds the whole report. Reads the log, so call it off the main thread. */
    static String build(Context context, String appVersion) {
        SharedPreferences preferences = context.getSharedPreferences(PulsoDatabase.SETTINGS_FILE, Context.MODE_PRIVATE);
        String address = preferences.getString("watch_address", "");
        String reference = WatchModels.currentReference(preferences);
        WatchService service = WatchService.active();
        boolean connected = service != null && service.ready();
        Details details = new Details(appVersion,
                Build.VERSION.RELEASE + " (API " + Build.VERSION.SDK_INT + ")",
                Build.MANUFACTURER + " " + Build.MODEL,
                reference, WatchModels.name(reference),
                address.isEmpty() ? null : preferences.getString("firmware_" + address, null),
                connected, connected ? service.watchCommands().size() : 0,
                Locale.getDefault().toLanguageTag());
        return format(details, readLog());
    }

    static String format(Details details, List<String> log) {
        StringBuilder report = new StringBuilder();
        report.append("Kronaby Unofficial diagnostic report\n\n");
        line(report, "App version", details.appVersion());
        line(report, "Android", details.android());
        line(report, "Phone", details.phone());
        line(report, "Language", details.language());
        line(report, "Watch reference", details.watchReference());
        line(report, "Watch family", details.watchFamily());
        line(report, "Firmware", details.firmware());
        line(report, "Connected", details.connected() ? "yes, " + details.commands() + " commands listed" : "no");
        report.append("\nRecent log (").append(log.size()).append(" lines, Bluetooth addresses hidden):\n");
        for (String entry : log) report.append(redact(entry)).append('\n');
        return report.toString();
    }

    private static void line(StringBuilder report, String name, String value) {
        report.append(name).append(": ").append(value == null || value.isEmpty() ? "unknown" : redact(value)).append('\n');
    }

    /** Replaces every Bluetooth address in {@code text}, which would otherwise identify the user's watch. */
    static String redact(String text) {
        return BLUETOOTH_ADDRESS.matcher(text).replaceAll(HIDDEN_ADDRESS);
    }

    /** Keeps the last {@code limit} lines, the ones nearest to the problem being reported. */
    static List<String> tail(Iterable<String> lines, int limit) {
        Deque<String> kept = new ArrayDeque<>(limit);
        for (String line : lines) {
            if (kept.size() == limit) kept.removeFirst();
            kept.addLast(line);
        }
        return new ArrayList<>(kept);
    }

    private static List<String> readLog() {
        List<String> command = new ArrayList<>(List.of("logcat", "-d", "-v", "time", "-s"));
        for (String tag : TAGS) command.add(tag + ":*");
        List<String> lines = new ArrayList<>();
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                for (String line; (line = reader.readLine()) != null; ) {
                    if (!line.startsWith("--------- beginning of")) lines.add(line);
                }
            }
            process.waitFor();
        } catch (Exception failed) {
            return List.of("Log not available: " + failed.getClass().getSimpleName());
        }
        return tail(lines, MAX_LOG_LINES);
    }
}
