package pt.ricardo.pulsowatch;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.security.SecureRandom;
import java.util.Locale;

/** Button actions that use the watch hands and vibration: stopwatch, timer, dice and tally counter. */
final class WatchTools {
    private static final int STOPWATCH_VIEW_SECONDS = 60;
    private static final int RESULT_SECONDS = 8;

    private final WatchExtras extras;
    private final SharedPreferences preferences;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SecureRandom random = new SecureRandom();
    private final Runnable timerEnd = this::timerFinished;
    private long stopwatchStart = -1;
    private long timerDeadline = -1;

    WatchTools(WatchExtras extras, SharedPreferences preferences) {
        this.extras = extras;
        this.preferences = preferences;
    }

    /** Runs a tool action and returns the message for the screen, or null when the type is not a tool. */
    String run(String type, String value) {
        String config = value == null ? "" : value.trim();
        return switch (type) {
            case "watch_vibrate" -> {
                if (!Vibration.valid(config)) yield "Padrão de vibração inválido";
                yield extras.vibrate(config) ? "Vibração enviada · " + Vibration.describe(config) : "Vibração indisponível neste relógio";
            }
            case "watch_hands" -> hands(config);
            case "stopwatch" -> stopwatch();
            case "timer" -> timer(config);
            case "dice" -> dice(config);
            case "tally" -> tally(config);
            default -> null;
        };
    }

    private String hands(String config) {
        int[] marks = handsConfig(config);
        if (marks == null) throw new IllegalArgumentException("Escreve duas marcas de 0 a 59 e, opcionalmente, os segundos");
        return extras.showHands(marks[0], marks[1], marks[2]) ? "Ponteiros apontados" : "O relógio não aceitou os ponteiros";
    }

    private String stopwatch() {
        long now = SystemClock.elapsedRealtime();
        if (stopwatchStart < 0) {
            stopwatchStart = now;
            long start = stopwatchStart;
            extras.vibrate(1);
            extras.showLive(STOPWATCH_VIEW_SECONDS, elapsed -> WatchExtras.durationMarks(SystemClock.elapsedRealtime() - start));
            return "Cronómetro iniciado";
        }
        long elapsed = now - stopwatchStart;
        stopwatchStart = -1;
        int[] marks = WatchExtras.durationMarks(elapsed);
        extras.vibrate(2);
        extras.showHands(marks[0], marks[1], RESULT_SECONDS);
        return String.format(Locale.ROOT, "Cronómetro parado em %d:%02d", marks[0], marks[1]);
    }

    private String timer(String config) {
        if (timerDeadline > 0) {
            timerDeadline = -1;
            main.removeCallbacks(timerEnd);
            extras.restoreClock();
            extras.vibrate(2);
            return "Temporizador cancelado";
        }
        int seconds = duration(config);
        if (seconds < 5 || seconds > 3600) throw new IllegalArgumentException("Usa entre 5 segundos e 60 minutos, por exemplo 90 ou 1:30");
        long deadline = SystemClock.elapsedRealtime() + seconds * 1000L;
        timerDeadline = deadline;
        main.postDelayed(timerEnd, seconds * 1000L);
        extras.vibrate(1);
        if (seconds == 60) extras.startTimer(seconds, () -> {
            if (timerDeadline != deadline) return;
            timerDeadline = SystemClock.elapsedRealtime() + 60_000L;
            main.removeCallbacks(timerEnd);
            main.postDelayed(timerEnd, 60_000L);
        });
        else extras.showLive(seconds, elapsed -> WatchExtras.durationMarks(elapsed >= seconds * 1000L
                ? 0 : seconds * 1000L - elapsed + 999));
        return "Temporizador de " + formatDuration(seconds) + " iniciado";
    }

    private void timerFinished() {
        if (timerDeadline < 0) return;
        timerDeadline = -1;
        extras.vibrate("forte");
    }

    private String dice(String config) {
        int sides = config.isEmpty() ? 6 : parse(config, 2, 12);
        if (sides < 0) throw new IllegalArgumentException("Usa um dado de 2 a 12 faces");
        int roll = random.nextInt(sides) + 1;
        int mark = (roll % 12) * 5;
        extras.showHands(mark, mark, RESULT_SECONDS);
        return "Dado: " + roll;
    }

    private String tally(String config) {
        int count = preferences.getInt("tally_value", 0);
        String value = config.isEmpty() ? "+1" : config;
        if (value.equals("0") || value.equalsIgnoreCase("zerar")) {
            count = 0;
        } else if (!value.equalsIgnoreCase("mostrar")) {
            if (!value.matches("[+-][0-9]{1,3}")) throw new IllegalArgumentException("Usa +1, -1, 0 ou mostrar");
            count = Math.max(0, Math.min(3599, count + Integer.parseInt(value)));
        }
        preferences.edit().putInt("tally_value", count).apply();
        extras.showHands(count / 60, count % 60, RESULT_SECONDS);
        return "Contador: " + count;
    }

    void close() {
        main.removeCallbacksAndMessages(null);
    }

    /** "hour minute [seconds]" as minute marks; seconds 1–120, default 8. */
    static int[] handsConfig(String config) {
        String[] parts = (config == null ? "" : config.trim()).split("[\\s,:]+");
        if (parts.length < 2 || parts.length > 3) return null;
        int hour = parse(parts[0], 0, 59);
        int minute = parse(parts[1], 0, 59);
        int seconds = parts.length == 3 ? parse(parts[2], 1, 120) : RESULT_SECONDS;
        if (hour < 0 || minute < 0 || seconds < 0) return null;
        return new int[]{hour, minute, seconds};
    }

    /** "90", "1:30" or "5m" → seconds; -1 when invalid. */
    static int duration(String config) {
        String value = config == null ? "" : config.trim().toLowerCase(Locale.ROOT);
        if (value.isEmpty()) return 60;
        if (value.matches("[0-9]{1,2}:[0-5][0-9]")) {
            String[] parts = value.split(":");
            return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
        }
        if (value.matches("[0-9]{1,2}\\s*m(in)?")) return Integer.parseInt(value.replaceAll("[^0-9]", "")) * 60;
        if (value.matches("[0-9]{1,4}\\s*s?")) return Integer.parseInt(value.replaceAll("[^0-9]", ""));
        return -1;
    }

    static String formatDuration(int seconds) {
        return seconds % 60 == 0 ? seconds / 60 + " min" : String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    private static int parse(String value, int min, int max) {
        try {
            int parsed = Integer.parseInt(value.trim());
            return parsed >= min && parsed <= max ? parsed : -1;
        } catch (NumberFormatException error) {
            return -1;
        }
    }
}
