package pt.ricardo.pulsowatch;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;

import java.security.SecureRandom;
import java.util.Locale;

/** Button actions that use the watch hands and vibration: stopwatch, timer, dice and tally counter, and their modes. */
final class WatchTools {
    private static final int STOPWATCH_VIEW_SECONDS = 60;
    private static final int RESULT_SECONDS = 8;
    /** Without a press for this long, a mode closes and the hands go back to the time. */
    static final int ADJUST_SECONDS = 30;
    /** A paused stopwatch waits longer before it gives the buttons back. */
    static final int PAUSED_SECONDS = 60;

    /**
     * A function that keeps the pushers and crown for itself after its gesture: the timer while its minutes are set,
     * the stopwatch while it runs or waits paused, the counter and the dice for a short while after each press.
     */
    enum Mode { NONE, TIMER, STOPWATCH, TALLY, DICE }

    private final WatchExtras extras;
    private final SharedPreferences preferences;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SecureRandom random = new SecureRandom();
    private final Runnable timerEnd = this::timerFinished;
    private final Runnable modeTimeout = this::leaveMode;
    private long timerDeadline = -1;
    /** Token for the timer's scheduled steps (minute pulses, last minute, end), so a cancel removes them all. */
    private final Object timerSteps = new Object();
    private int timerRun;
    private Mode mode = Mode.NONE;
    /** Minutes being set on the watch before the timer starts. */
    private int adjusting = -1;
    /** Stopwatch time before the current run, and when the current run began (-1 when stopped). */
    private long banked;
    private long runningSince = -1;
    private String diceConfig = "";

    /** Keeps the phone's processor awake while a timer runs, so the minute taps and the end come on time. */
    private final android.os.PowerManager.WakeLock timerWake;

    WatchTools(WatchExtras extras, SharedPreferences preferences) {
        this(extras, preferences, null);
    }

    WatchTools(WatchExtras extras, SharedPreferences preferences, android.os.PowerManager.WakeLock timerWake) {
        this.extras = extras;
        this.preferences = preferences;
        this.timerWake = timerWake;
        if (timerWake != null) timerWake.setReferenceCounted(false);
    }

    /** Told when a timer starts (with its length) and when it ends or is cancelled, for the phone's notification. */
    interface TimerListener {
        void started(int seconds);
        void stopped();
    }

    private TimerListener timerListener;

    void setTimerListener(TimerListener listener) {
        timerListener = listener;
    }

    /** Cancels a running timer from the phone. */
    String cancelRunningTimer() {
        return timerDeadline > 0 ? cancelTimer() : null;
    }

    private void holdAwake(long millis) {
        if (timerWake != null) timerWake.acquire(millis);
    }

    private void letSleep() {
        if (timerWake != null && timerWake.isHeld()) timerWake.release();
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
            case "dice" -> dice(config, RESULT_SECONDS);
            case "tally" -> tally(config, RESULT_SECONDS);
            default -> null;
        };
    }

    /** Runs a tool from a watch button: the functions with more presses open their mode on the watch. */
    String fromWatch(String type, String value) {
        String config = value == null ? "" : value.trim();
        return switch (type) {
            case "timer" -> timerFromWatch(config);
            case "stopwatch" -> stopwatchFromWatch();
            case "tally" -> {
                String result = tally(config, ADJUST_SECONDS);
                enter(Mode.TALLY, ADJUST_SECONDS);
                yield result + " · cima +1, baixo −1, duplo ±10";
            }
            case "dice" -> {
                String result = dice(config, ADJUST_SECONDS);
                diceConfig = config;
                enter(Mode.DICE, ADJUST_SECONDS);
                yield result + " · um toque lança outra vez";
            }
            default -> run(type, value);
        };
    }

    boolean inMode() {
        return mode != Mode.NONE;
    }

    /** The action type that owns the buttons now, so its own gesture can still run; null with no mode. */
    String modeType() {
        return switch (mode) {
            case TIMER -> "timer";
            case STOPWATCH -> "stopwatch";
            case TALLY -> "tally";
            case DICE -> "dice";
            case NONE -> null;
        };
    }

    /**
     * A press while a mode owns the buttons; returns the message, or null when the gesture has no part in it.
     * Releases are swallowed so they cannot complete a deferred crown action. A long press on the crown always leaves.
     */
    String press(int button, int gesture) {
        if (mode == Mode.NONE) return null;
        if (gesture == 12) return "";
        if (button == 1 && gesture == 2) {
            leaveMode();
            return "Saiu";
        }
        return switch (mode) {
            case TIMER -> {
                int change = adjustment(button, gesture);
                if (change != 0) {
                    int next = Math.max(0, Math.min(60, adjusting + change));
                    if (next == adjusting) {
                        // Below zero or past 60 nothing moves; keep the setting open.
                        enter(Mode.TIMER, ADJUST_SECONDS);
                        yield adjusting + " min";
                    }
                    adjusting = next;
                    showAdjust();
                    yield adjusting + " min";
                }
                if (button == 1 && gesture == 1) {
                    if (adjusting == 0) {
                        enter(Mode.TIMER, ADJUST_SECONDS);
                        yield "escolhe pelo menos 1 minuto";
                    }
                    yield startAdjusted();
                }
                yield null;
            }
            case STOPWATCH -> {
                if (gesture != 1) yield null;
                if (button == 0) yield runningSince >= 0 ? pauseStopwatch() : resumeStopwatch();
                if (button == 2) yield resetStopwatch();
                showStopwatch();
                yield "A mostrar " + formatDuration((int) (stopwatchElapsed() / 1000));
            }
            case TALLY -> {
                if (button == 2 && gesture == 2) {
                    preferences.edit().putInt("tally_value", 0).apply();
                    showCount(0, ADJUST_SECONDS);
                    enter(Mode.TALLY, ADJUST_SECONDS);
                    yield "Contador: 0";
                }
                int step = tallyStep(button, gesture);
                if (step == 0) yield null;
                String result = tally((step > 0 ? "+" : "") + step, ADJUST_SECONDS);
                enter(Mode.TALLY, ADJUST_SECONDS);
                yield result;
            }
            case DICE -> {
                if (gesture != 1) yield null;
                String result = dice(diceConfig, ADJUST_SECONDS);
                enter(Mode.DICE, ADJUST_SECONDS);
                yield result;
            }
            case NONE -> null;
        };
    }

    /** Minutes a press adds while setting the timer: top +1 or +5 on a double press, bottom the same taken away. */
    static int adjustment(int button, int gesture) {
        int step = gesture == 1 ? 1 : gesture == 3 ? 5 : 0;
        if (button == 0) return step;
        if (button == 2) return -step;
        return 0;
    }

    /** What a press adds to the counter in its mode: top +1 or +10 on a double press, bottom the same taken away. */
    static int tallyStep(int button, int gesture) {
        int step = gesture == 1 ? 1 : gesture == 3 ? 10 : 0;
        if (button == 0) return step;
        if (button == 2) return -step;
        return 0;
    }

    /** Opens or keeps a mode; {@code seconds} without a press closes it, 0 keeps it until it is left. */
    private void enter(Mode next, int seconds) {
        mode = next;
        main.removeCallbacks(modeTimeout);
        if (seconds > 0) main.postDelayed(modeTimeout, seconds * 1000L);
        // Presses in a mode move the hands; the fast connection keeps that close to the click. It is asked for a
        // moment after the hands are sent, because switching the connection stalls the write in flight.
        long fast = (seconds > 0 ? seconds : 60) * 1000L;
        main.postDelayed(() -> extras.boost(fast), 600);
    }

    private void leaveMode() {
        if (mode == Mode.NONE) return;
        mode = Mode.NONE;
        main.removeCallbacks(modeTimeout);
        adjusting = -1;
        banked = 0;
        runningSince = -1;
        extras.restoreClock();
        extras.vibrate(2);
    }

    private String hands(String config) {
        int[] marks = handsConfig(config);
        if (marks == null) throw new IllegalArgumentException("Escreve duas marcas de 0 a 59 e, opcionalmente, os segundos");
        return extras.showHands(marks[0], marks[1], marks[2]) ? "Ponteiros apontados" : "O relógio não aceitou os ponteiros";
    }

    // ------------------------------------------------------------------ stopwatch

    /** From an automation: the first call starts, the next stops, without taking over the buttons. */
    private String stopwatch() {
        if (runningSince >= 0 || banked > 0) return stopStopwatch();
        banked = 0;
        runningSince = SystemClock.elapsedRealtime();
        extras.vibrate(1);
        showStopwatch();
        return "Cronómetro iniciado";
    }

    /**
     * From a watch button: starts and keeps the buttons while it runs. Top pauses and continues, bottom goes back
     * to zero, a crown press shows the time again, and the stopwatch's own gesture stops it and shows the result.
     */
    private String stopwatchFromWatch() {
        if (mode == Mode.STOPWATCH || runningSince >= 0 || banked > 0) return stopStopwatch();
        banked = 0;
        runningSince = SystemClock.elapsedRealtime();
        enter(Mode.STOPWATCH, 0);
        extras.vibrate(1);
        showStopwatch();
        return "Cronómetro iniciado · cima pausa, baixo zera, coroa mostra";
    }

    private long stopwatchElapsed() {
        return banked + (runningSince >= 0 ? SystemClock.elapsedRealtime() - runningSince : 0);
    }

    private void showStopwatch() {
        if (runningSince >= 0) extras.showLive(STOPWATCH_VIEW_SECONDS, elapsed -> WatchExtras.durationMarks(stopwatchElapsed()));
        else {
            int[] marks = WatchExtras.durationMarks(banked);
            extras.showHands(marks[0], marks[1], PAUSED_SECONDS);
        }
    }

    private String pauseStopwatch() {
        banked = stopwatchElapsed();
        runningSince = -1;
        enter(Mode.STOPWATCH, PAUSED_SECONDS);
        extras.vibrate(1);
        showStopwatch();
        return "Pausa em " + formatDuration((int) (banked / 1000));
    }

    private String resumeStopwatch() {
        runningSince = SystemClock.elapsedRealtime();
        enter(Mode.STOPWATCH, 0);
        extras.vibrate(1);
        showStopwatch();
        return "Continua";
    }

    private String resetStopwatch() {
        banked = 0;
        runningSince = -1;
        enter(Mode.STOPWATCH, PAUSED_SECONDS);
        showStopwatch();
        return "A zero";
    }

    private String stopStopwatch() {
        int[] marks = WatchExtras.durationMarks(stopwatchElapsed());
        banked = 0;
        runningSince = -1;
        if (mode == Mode.STOPWATCH) {
            mode = Mode.NONE;
            main.removeCallbacks(modeTimeout);
        }
        extras.vibrate(2);
        extras.showHands(marks[0], marks[1], RESULT_SECONDS);
        return String.format(Locale.ROOT, "Cronómetro parado em %d:%02d", marks[0], marks[1]);
    }

    // ------------------------------------------------------------------ timer

    private String timer(String config) {
        if (timerDeadline > 0) return cancelTimer();
        int seconds = duration(config);
        if (seconds < 5 || seconds > 3600) throw new IllegalArgumentException("Usa entre 5 segundos e 60 minutos, por exemplo 90 ou 1:30");
        return startTimer(seconds);
    }

    /**
     * The timer from a watch button: a running timer is cancelled, a timer being set starts, and otherwise the
     * hands go to twelve to set the minutes from zero. While setting, the top pusher adds and the bottom one takes
     * away (one minute per press, five per double press) and the crown starts it.
     */
    private String timerFromWatch(String config) {
        if (timerDeadline > 0) return cancelTimer();
        if (mode == Mode.TIMER) return adjusting > 0 ? startAdjusted() : "Escolhe pelo menos 1 minuto";
        adjusting = 0;
        showAdjust();
        extras.vibrate(1);
        return "A acertar · cima +1, baixo −1, duplo ±5, coroa arranca";
    }

    private void showAdjust() {
        enter(Mode.TIMER, ADJUST_SECONDS);
        // Both hands on the minute mark and they stay there; 0 and 60 minutes both point at twelve.
        int mark = adjusting % 60;
        extras.showHands(mark, mark, ADJUST_SECONDS);
    }

    private String startAdjusted() {
        int minutes = adjusting;
        adjusting = -1;
        mode = Mode.NONE;
        main.removeCallbacks(modeTimeout);
        return startTimer(minutes * 60);
    }

    private String cancelTimer() {
        timerDeadline = -1;
        timerRun++;
        main.removeCallbacksAndMessages(timerSteps);
        main.removeCallbacks(timerEnd);
        letSleep();
        if (timerListener != null) timerListener.stopped();
        extras.restoreClock();
        extras.vibrate(2);
        return "Temporizador cancelado";
    }

    /**
     * Runs a timer: the hands go back to the time, and the last minute
     * is shown on the hands, from twelve back round to twelve second by second; at zero the watch rings ({@link #END_ALARM}).
     */
    private String startTimer(int seconds) {
        main.removeCallbacksAndMessages(timerSteps);
        main.removeCallbacks(timerEnd);
        int run = ++timerRun;
        long start = SystemClock.uptimeMillis();
        timerDeadline = SystemClock.elapsedRealtime() + seconds * 1000L;
        holdAwake(seconds * 1000L + 20_000L);
        if (timerListener != null) timerListener.started(seconds);
        int lastMinute = Math.max(0, seconds - 60);
        extras.vibrate(1);
        if (lastMinute > 0) extras.restoreClock();
        long end = timerDeadline;
        // The end is fixed from the start, like the countdown in the notification; the hands follow it.
        main.postAtTime(timerEnd, timerSteps, start + seconds * 1000L - END_LEAD_MS);
        // The hands need a moment to reach twelve, so the last minute is shown that much early.
        long lastStart = Math.max(0, lastMinute * 1000L - WatchExtras.HAND_POSITIONING_MS);
        main.postAtTime(() -> {
            if (run == timerRun) extras.countdownTo(end);
        }, timerSteps, start + lastStart);
        return "Temporizador de " + formatDuration(seconds) + " iniciado";
    }

    /** Hands to twelve, then the alarm once they are there, then straight back to the time. */
    private void timerFinished() {
        if (timerDeadline < 0) return;
        timerDeadline = -1;
        if (timerListener != null) timerListener.stopped();
        int run = timerRun;
        extras.showHands(0, 0, 10);
        main.postAtTime(() -> {
            if (run != timerRun) return;
            extras.vibrate(END_ALARM);
            main.postAtTime(() -> {
                if (run != timerRun) return;
                extras.restoreClock();
                letSleep();
            }, timerSteps, SystemClock.uptimeMillis() + END_BUZZ_MS);
        }, timerSteps, SystemClock.uptimeMillis() + END_SETTLE_MS);
    }

    /**
     * The end of a timer: three rounds of three long buzzes, about seven seconds. The motor only switches on and
     * off, so a stronger alarm is made of longer and more buzzes; three short taps were easy to miss.
     */
    static final java.util.List<Integer> END_ALARM = java.util.List.of(
            500, 200, 500, 200, 500, 600,
            500, 200, 500, 200, 500, 600,
            500, 200, 500, 200, 500);

    /** How early the hands leave the last second for twelve, how long they take to get there, and the alarm. */
    private static final long END_LEAD_MS = 400;
    private static final long END_SETTLE_MS = 900;
    private static final long END_BUZZ_MS = END_ALARM.stream().mapToLong(Integer::longValue).sum() + 300;

    // ------------------------------------------------------------------ dice and counter

    private String dice(String config, int seconds) {
        int sides = config.isEmpty() ? 6 : parse(config, 2, 12);
        if (sides < 0) throw new IllegalArgumentException("Usa um dado de 2 a 12 faces");
        int roll = random.nextInt(sides) + 1;
        int mark = (roll % 12) * 5;
        extras.showHands(mark, mark, seconds);
        return "Dado: " + roll;
    }

    private String tally(String config, int seconds) {
        int count = preferences.getInt("tally_value", 0);
        String value = config.isEmpty() ? "+1" : config;
        if (value.equals("0") || value.equalsIgnoreCase("zerar")) {
            count = 0;
        } else if (!value.equalsIgnoreCase("mostrar")) {
            if (!value.matches("[+-][0-9]{1,3}")) throw new IllegalArgumentException("Usa +1, -1, 0 ou mostrar");
            count = Math.max(0, Math.min(3599, count + Integer.parseInt(value)));
        }
        preferences.edit().putInt("tally_value", count).apply();
        showCount(count, seconds);
        return "Contador: " + count;
    }

    private void showCount(int count, int seconds) {
        extras.showHands(count / 60, count % 60, seconds);
    }

    void close() {
        main.removeCallbacksAndMessages(null);
        letSleep();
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
