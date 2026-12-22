package io.github.ricardodacp.kronabyunofficial;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;

import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

final class WatchExtras implements AutoCloseable {
    private static final String CLOCK_MARKER = "clock.";
    private static final String CALIBRATION_MARKER = "calibration.";
    private static final int ALL_WEEKDAYS = 0xfe;
    private static final int GAUGE_ARC = 300;
    static final long HAND_POSITIONING_MS = 2500;
    private static final long CALIBRATION_TIMEOUT_MS = 120_000L;

    private final BatteryManager battery;
    private final WatchLink link;
    private final SharedPreferences recovery;
    private final PowerManager.WakeLock dialWake;
    /** Keeps the phone awake while it still has parts of a vibration to send, which are timed by the phone. */
    private final PowerManager.WakeLock vibrationWake;
    /** Time for the last part to reach the watch: a write can take a few seconds on the relaxed connection. */
    private static final long VIBRATION_WAKE_MARGIN_MS = 5_000;
    /** The main hands are showing the app's positions (mode 3), so a new position needs only the hands write. */
    private boolean dialShown;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Object dialCallbacks = new Object();
    private final Object vibrationCallbacks = new Object();
    private final Runnable calibrationTimeout = this::endCalibration;

    private String deviceKey;
    private Object capabilities;
    private boolean readingCapabilities;
    private int capabilityGeneration;
    private final List<Consumer<Object>> capabilityListeners = new ArrayList<>();
    private boolean closed;
    private int clockChange;
    private int calibrationChange;
    private boolean calibrationStarting;
    private List<Integer> hands = List.of();
    /** The phone-driven dials' current hands, so a temporary display can give the main dial back to them. */
    private java.util.function.Supplier<List<Integer>> remoteAngles;

    void setRemoteAngles(java.util.function.Supplier<List<Integer>> angles) {
        remoteAngles = angles;
    }

    /** A temporary display holds the main hands (until it ends or its recovery runs). */
    boolean temporaryDisplay() {
        return hasMarker(CLOCK_MARKER);
    }

    WatchExtras(Context context, WatchLink link) {
        this.battery = context.getSystemService(BatteryManager.class);
        this.link = link;
        recovery = context.getSharedPreferences("watch_recovery", Context.MODE_PRIVATE);
        PowerManager power = context.getSystemService(PowerManager.class);
        dialWake = power == null ? null : power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Chronaby:hands");
        if (dialWake != null) dialWake.setReferenceCounted(false);
        vibrationWake = power == null ? null : power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Chronaby:vibration");
        if (vibrationWake != null) vibrationWake.setReferenceCounted(false);
    }

    void onWatchReady(String stableDeviceKey) {
        if (closed || stableDeviceKey == null || stableDeviceKey.isEmpty() || stableDeviceKey.equals(deviceKey)) return;
        onWatchUnavailable();
        deviceKey = stableDeviceKey;
        if (hasMarker(CALIBRATION_MARKER)) {
            endCalibration();
        } else if (hasMarker(CLOCK_MARKER)) {
            restoreClock();
        }
    }

    void onWatchUnavailable() {
        dialShown = false;
        deviceKey = null;
        capabilities = null;
        capabilityGeneration++;
        readingCapabilities = false;
        List<Consumer<Object>> interrupted = List.copyOf(capabilityListeners);
        capabilityListeners.clear();
        for (Consumer<Object> callback : interrupted) main.post(() -> callback.accept(null));
        clockChange++;
        calibrationChange++;
        calibrationStarting = false;
        hands = List.of();
        main.removeCallbacksAndMessages(dialCallbacks);
        main.removeCallbacksAndMessages(vibrationCallbacks);
        main.removeCallbacks(calibrationTimeout);
        releaseDialWake();
        releaseVibrationWake();
    }

    boolean vibrate(int pulses) {
        return vibrate(vibrationPattern(pulses));
    }

    /**
     * Plays a timeline from {@link Vibration#parse}. The watch ignores long commands, so the timeline is cut
     * into short chunks that the phone sends on time, with the fast connection interval while it plays.
     */
    boolean vibrate(List<Integer> timeline) {
        return vibrate(timeline, null);
    }

    /** As {@link #vibrate(List)}; {@code onWrite}, when not null, hears whether the watch took the first part. */
    boolean vibrate(List<Integer> timeline, Consumer<Boolean> onWrite) {
        if (timeline == null || timeline.isEmpty() || !ready() || !link.supports("vibrator_start") || isCalibrating()) return false;
        List<Vibration.Chunk> chunks = Vibration.chunks(timeline);
        main.removeCallbacksAndMessages(vibrationCallbacks);
        int last = chunks.get(chunks.size() - 1).at();
        if (vibrationWake != null) vibrationWake.acquire(last + VIBRATION_WAKE_MARGIN_MS);
        if (chunks.size() > 1) link.boost(last + 3_000);
        long start = SystemClock.uptimeMillis();
        for (Vibration.Chunk chunk : chunks) {
            if (chunk.at() == 0) link.send("vibrator_start", chunk.pattern(), onWrite);
            else main.postAtTime(() -> {
                if (ready()) link.send("vibrator_start", chunk.pattern());
            }, vibrationCallbacks, start + chunk.at());
        }
        return true;
    }

    boolean vibrate(String spec) {
        return vibrate(Vibration.parse(spec));
    }

    /** Drops the rest of a long vibration and stops the motor. */
    void stopVibration() {
        main.removeCallbacksAndMessages(vibrationCallbacks);
        // The official app sends nil ({77: nil}, victorcrimea/kronaby).
        if (ready() && link.supports("vibrator_end")) link.send("vibrator_end", null);
    }

    /** Points the main hands at two minute marks (0–59; 0 = 12 o'clock) for a few seconds. */
    /** Asks for the fast connection for a while, e.g. while the buttons set something on the hands. */
    void boost(long millis) {
        if (ready()) link.boost(millis);
    }

    boolean showHands(int hourMark, int minuteMark, int seconds) {
        return showHands(hourMark, minuteMark, seconds, null);
    }

    /** As {@link #showHands(int, int, int)}; {@code onShown} runs once the watch has taken the hands' mode. */
    boolean showHands(int hourMark, int minuteMark, int seconds, Runnable onShown) {
        return showDial(markAngles(hourMark, minuteMark), seconds, null, 0, onShown, 1_000);
    }

    /**
     * Shows hands that change every second, e.g. a stopwatch or a timer.
     * The function gets the elapsed milliseconds and returns minute marks for the hour and minute hand.
     */
    boolean showLive(int seconds, java.util.function.LongFunction<int[]> marksAt) {
        int[] first = marksAt.apply(0);
        return showDial(markAngles(first[0], first[1]), seconds, elapsed -> {
            int[] marks = marksAt.apply(elapsed);
            return markAngles(marks[0], marks[1]);
        });
    }

    boolean showBattery(int seconds) {
        if (battery == null) return false;
        int percent = battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        return percent >= 0 && percent <= 100 && showValue(percent, 100, seconds);
    }

    boolean showValue(int value, int fullScale, int seconds) {
        return showValue(value, 0, fullScale, seconds);
    }

    boolean showValue(int value, int min, int max, int seconds) {
        return showDial(gaugeAngles(value, min, max), seconds, null);
    }

    boolean startTimer(int seconds) {
        return startTimer(seconds, null);
    }

    boolean startTimer(int seconds, Runnable onStarted) {
        if (seconds < 5 || seconds > 60) return false;
        int duration = seconds * 1000;
        // Five-second steps: the watch drops to its relaxed connection every few seconds, and a write can then take
        // two seconds, so one position per second arrives in uneven jumps. Steps of five land on time.
        return showDial(steppedCountdownAngles(0, duration, COUNTDOWN_STEP_MS), seconds,
                elapsed -> steppedCountdownAngles(elapsed, duration, COUNTDOWN_STEP_MS), HAND_POSITIONING_MS, onStarted,
                COUNTDOWN_STEP_MS);
    }

    static final int COUNTDOWN_STEP_MS = 5_000;
    /**
     * How early each five-second step is sent, so the hands start moving about a second before the countdown
     * reaches it: one second, plus the time the hands take to travel one step, plus how long the watch has lately
     * been taking to accept a position (it varies from a few milliseconds to a few seconds).
     */
    private static final long STEP_LEAD_MS = 1_000;
    private static final long STEP_TRAVEL_MS = 1_900;
    private long writeDelayMs = 700;

    private long stepEarly() {
        return Math.max(1_500, Math.min(4_500, STEP_LEAD_MS + STEP_TRAVEL_MS + writeDelayMs));
    }

    /**
     * Counts the end of a timer down on the hands, both on the seconds left out of one minute, in five-second
     * steps. Everything is measured from the timer's real end, so the hands match the phone's countdown.
     */
    boolean countdownTo(long endElapsed) {
        long remaining = endElapsed - SystemClock.elapsedRealtime() - HAND_POSITIONING_MS;
        if (remaining < 1_000) return false;
        int scale = 60_000;
        java.util.function.LongFunction<List<Integer>> live = ignored -> steppedCountdownAngles(
                scale - Math.max(0, endElapsed - SystemClock.elapsedRealtime() - stepEarly()), scale, COUNTDOWN_STEP_MS);
        List<Integer> first = steppedCountdownAngles(scale - Math.min(scale, remaining), scale, COUNTDOWN_STEP_MS);
        return showDialFor(first, remaining, live, HAND_POSITIONING_MS, null, COUNTDOWN_STEP_MS);
    }

    /** Both hands on the time left, rounded up to whole steps, as a fraction of one turn. */
    static List<Integer> steppedCountdownAngles(long elapsed, int duration, int step) {
        long left = Math.max(0, duration - Math.max(0, elapsed));
        long stepped = (left + step - 1) / step * step;
        int angle = (int) (Math.round(stepped * 360.0 / duration) % 360);
        return List.of(angle, angle);
    }

    private boolean showDial(List<Integer> angles, int seconds,
                             java.util.function.LongFunction<List<Integer>> live) {
        return showDial(angles, seconds, live, 0, null, 1_000);
    }

    private boolean showDial(List<Integer> angles, int seconds, java.util.function.LongFunction<List<Integer>> live,
                             long positioningMs, Runnable onStarted, int stepMs) {
        if (seconds < 1 || seconds > 3600) return false;
        return showDialFor(angles, seconds * 1000L, live, positioningMs, onStarted, stepMs);
    }

    private boolean showDialFor(List<Integer> angles, long durationMs, java.util.function.LongFunction<List<Integer>> live,
                                long positioningMs, Runnable onStarted, int stepMs) {
        if (angles == null || durationMs < 1_000 || durationMs > 3_600_000 || !hybridReady()
                || !link.supports("remote_data") || !link.supports("comp_def") || isCalibrating()) return false;
        if (!saveMarker(CLOCK_MARKER)) return false;

        int change = ++clockChange;
        main.removeCallbacksAndMessages(dialCallbacks);
        int duration = (int) durationMs;
        if (dialWake != null) dialWake.acquire(duration + 30_000L);
        // Hands that move every second need the fast connection; slower steps do without it.
        if (live != null && stepMs < COUNTDOWN_STEP_MS) link.boost(positioningMs + duration + 3_000L);
        main.postDelayed(this::restoreClock, dialCallbacks, 30_000L);
        Runnable start = () -> {
            main.removeCallbacksAndMessages(dialCallbacks);
            Runnable run = () -> {
                long deadline = SystemClock.elapsedRealtime() + duration;
                main.postDelayed(this::restoreClock, dialCallbacks, duration);
                if (onStarted != null) onStarted.run();
                if (live != null) scheduleLive(change, deadline, duration, live, stepMs, true);
            };
            if (positioningMs == 0) run.run();
            else main.postDelayed(run, dialCallbacks, positioningMs);
        };
        link.send("remote_data", angles, written -> {
            if (clockChange != change || closed) return;
            if (!written) {
                restoreClock();
                return;
            }
            // Already showing the app's hands: the new position is enough, no need to switch the mode again.
            if (dialShown) {
                start.run();
                return;
            }
            link.send("comp_def", List.of(3), modeWritten -> {
                if (clockChange != change || closed) return;
                if (!modeWritten) {
                    restoreClock();
                    return;
                }
                dialShown = true;
                start.run();
            });
        });
        return true;
    }

    /**
     * {@code catchUp} is set for the first step after the hands reached their start: when the next boundary is too
     * close to send early, that step goes at once instead of being skipped (a one-minute timer used to sit at 12
     * for ten seconds and then jump straight to 50 seconds).
     */
    private void scheduleLive(int change, long deadline, int duration,
                              java.util.function.LongFunction<List<Integer>> live, int stepMs, boolean catchUp) {
        long remaining = deadline - SystemClock.elapsedRealtime();
        if (remaining <= 0) {
            restoreClock();
            return;
        }
        // Wake on the next step boundary, counted back from the end, so every step lasts the same; long steps are
        // sent a little early so they arrive on the boundary.
        long early = stepMs >= COUNTDOWN_STEP_MS ? stepEarly() : 0;
        long toBoundary = remaining % stepMs;
        long delay = toBoundary > early ? toBoundary - early : catchUp ? 0 : toBoundary - early + stepMs;
        delay = Math.min(remaining, delay);
        main.postDelayed(() -> updateLive(change, deadline, duration, live, stepMs), dialCallbacks, delay);
    }

    private void updateLive(int change, long deadline, int duration,
                            java.util.function.LongFunction<List<Integer>> live, int stepMs) {
        long now = SystemClock.elapsedRealtime();
        if (now >= deadline) {
            restoreClock();
            return;
        }
        List<Integer> angles = live.apply(duration - (deadline - now));
        if (angles == null) {
            restoreClock();
            return;
        }
        long sent = SystemClock.elapsedRealtime();
        link.send("remote_data", angles, written -> {
            // A running average of how long the watch takes, so the next steps are sent early enough.
            if (written) writeDelayMs = (writeDelayMs * 2 + (SystemClock.elapsedRealtime() - sent)) / 3;
            if (clockChange != change || closed) return;
            if (written) scheduleLive(change, deadline, duration, live, stepMs, false);
            else restoreClock();
        });
    }

    boolean restoreClock() {
        if (!hybridReady() || !link.supports("comp_def") || isCalibrating()) return false;
        String marker = CLOCK_MARKER + deviceKey;
        int change = ++clockChange;
        dialShown = false;
        main.removeCallbacksAndMessages(dialCallbacks);
        // A main dial the phone drives gets its own hands back before its mode returns.
        List<Integer> remote = mainMode() == RemoteDials.MODE_REMOTE_MAIN && remoteAngles != null ? remoteAngles.get() : null;
        if (remote != null && link.supports("remote_data")) link.send("remote_data", remote);
        link.send("comp_def", List.of(mainMode()), written -> {
            if (clockChange == change) {
                if (written) recovery.edit().remove(marker).apply();
                releaseDialWake();
            }
        });
        return true;
    }

    boolean setWatchAlarm(int hour, int minute, int dayMask) {
        return sendWhenAvailable("alarm", alarmPayload(hour, minute, dayMask));
    }

    /** Replaces the watch's alarm list with the enabled alarms. */
    boolean setAlarms(List<WatchSettings.Alarm> alarms, Consumer<Boolean> onWrite) {
        List<Integer> payload;
        try {
            payload = WatchSettings.alarmsPayload(alarms);
        } catch (IllegalArgumentException tooMany) {
            return false;
        }
        return sendWhenAvailable("alarm", payload, onWrite);
    }

    /** Replaces the watch's alarm list with a ready payload, e.g. the app's alarms plus the phone's next one. */
    boolean setAlarmsPayload(List<Integer> payload, Consumer<Boolean> onWrite) {
        return sendWhenAvailable("alarm", payload, onWrite);
    }

    boolean setGetMoving(boolean enabled, int startHour, int endHour, Consumer<Boolean> onWrite) {
        return sendWhenAvailable("stillness", WatchSettings.stillnessPayload(enabled, startHour, endHour), onWrite);
    }

    /** Reuses metadata for this connection. The watch contents are still written only on an explicit action. */
    boolean readCapabilities(Consumer<Object> onReply) {
        if (!hybridReady() || !link.supports("cap")) return false;
        if (capabilities != null) {
            Object cached = capabilities;
            int request = capabilityGeneration;
            main.post(() -> onReply.accept(request == capabilityGeneration ? cached : null));
            return true;
        }
        capabilityListeners.add(onReply);
        if (readingCapabilities) return true;
        readingCapabilities = true;
        int request = capabilityGeneration;
        link.query("cap", List.of(), value -> {
            if (request != capabilityGeneration) return;
            readingCapabilities = false;
            capabilities = value instanceof Map<?, ?> ? value : null;
            List<Consumer<Object>> callbacks = List.copyOf(capabilityListeners);
            capabilityListeners.clear();
            for (Consumer<Object> callback : callbacks) callback.accept(capabilities);
        });
        return true;
    }

    boolean supportsDials() {
        return hybridReady() && link.supports("comp_def") && link.supports("cap");
    }

    boolean supportsCommand(String command) {
        return ready() && link.supports(command);
    }

    /** Writes the world-time offset (optional) and then one content mode per dial. */
    boolean applyDials(List<Integer> modes, List<Integer> timezone, Consumer<Boolean> onWrite) {
        if (modes == null || modes.isEmpty() || !supportsDials() || hasMarker(CLOCK_MARKER) || isCalibrating()) return false;
        if (timezone != null && !link.supports("timezone")) return false;
        int connection = capabilityGeneration;
        Runnable dials = () -> {
            if (connection != capabilityGeneration || !supportsDials() || isCalibrating() || hasMarker(CLOCK_MARKER)) {
                onWrite.accept(false);
                return;
            }
            dialShown = false;
            link.send("comp_def", modes, written -> {
                boolean applied = written && connection == capabilityGeneration;
                if (applied) recovery.edit().putInt("main_mode", modes.get(0)).apply();
                onWrite.accept(applied);
            });
        };
        if (timezone == null) dials.run();
        else link.send("timezone", timezone, written -> {
            if (written) dials.run();
            else onWrite.accept(false);
        });
        return true;
    }

    /** The main dial's own content, restored after a temporary display. */
    int mainMode() {
        int mode = recovery.getInt("main_mode", WatchSettings.MODE_TIME);
        return mode == WatchSettings.MODE_DATE || mode == WatchSettings.MODE_WORLD || mode == WatchSettings.MODE_STEPS
                || mode == RemoteDials.MODE_REMOTE_MAIN ? mode : WatchSettings.MODE_TIME;
    }

    boolean clearWatchAlarm() {
        return sendWhenAvailable("alarm", List.of());
    }

    boolean setWatchQuietHours(boolean enabled, int startHour, int startMinute, int endHour, int endMinute) {
        return sendWhenAvailable("dnd", quietHoursPayload(enabled, startHour, startMinute, endHour, endMinute));
    }

    boolean setStepGoal(int steps) {
        return steps > 0 && sendWhenAvailable("steps_target", steps);
    }

    boolean syncTime() {
        if (!ready() || !link.supports("datetime") || isCalibrating()) return false;
        if (!link.supports("cap")) return syncTime(false);
        String current = deviceKey;
        readCapabilities(value -> {
            if (current.equals(deviceKey) && value instanceof Map<?, ?>) {
                syncTime(Boolean.TRUE.equals(capability(value, 37)));
            }
        });
        return true;
    }

    boolean syncTime(boolean includeUtcOffset) {
        return sendWhenAvailable("datetime", dateTimePayload(ZonedDateTime.now(), includeUtcOffset));
    }

    boolean beginCalibration(Consumer<Boolean> onStarted) {
        if (!hybridReady() || !link.supports("cap") || !link.supports("recalibrate")
                || !(link.supports("recalibrate_hand") || link.supports("recalibrate_move"))
                || isCalibrating() || hasMarker(CLOCK_MARKER)) return false;
        int change = ++calibrationChange;
        calibrationStarting = true;
        readCapabilities(capabilities -> {
            if (calibrationChange != change || closed) {
                onStarted.accept(false);
                return;
            }
            List<Integer> availableHands = calibrationLayout(capabilities);
            if (availableHands.isEmpty() || !saveMarker(CALIBRATION_MARKER)) {
                calibrationStarting = false;
                onStarted.accept(false);
                return;
            }
            link.send("recalibrate", true, written -> {
                if (calibrationChange != change || closed) {
                    onStarted.accept(false);
                    return;
                }
                calibrationStarting = false;
                if (written) {
                    hands = availableHands;
                    scheduleCalibrationTimeout();
                } else {
                    endCalibration();
                }
                onStarted.accept(written);
            });
        });
        return true;
    }

    List<Integer> calibrationHands() {
        return hands;
    }

    boolean isCalibrating() {
        return calibrationStarting || !hands.isEmpty() || hasMarker(CALIBRATION_MARKER);
    }

    boolean moveCalibrationHand(int face, int hand, int steps, Consumer<Boolean> onMoved) {
        if (!hybridReady() || face < 0 || face >= hands.size() || hand < 0 || hand >= hands.get(face)
                || (steps != -10 && steps != -1 && steps != 1 && steps != 10)) return false;
        if (link.supports("recalibrate_hand")) {
            link.send("recalibrate_hand", List.of(face, hand, steps), onMoved);
        } else if (link.supports("recalibrate_move")) {
            link.send("recalibrate_move", List.of(face * 2 + hand, steps), onMoved);
        } else {
            return false;
        }
        scheduleCalibrationTimeout();
        return true;
    }

    boolean endCalibration() {
        if (!hybridReady() || !link.supports("recalibrate")) return false;
        String marker = CALIBRATION_MARKER + deviceKey;
        int change = ++calibrationChange;
        calibrationStarting = false;
        hands = List.of();
        main.removeCallbacks(calibrationTimeout);
        link.send("recalibrate", false, written -> {
            if (written && calibrationChange == change) {
                recovery.edit().remove(marker).apply();
                if (!closed && hasMarker(CLOCK_MARKER)) restoreClock();
            }
        });
        return true;
    }

    @Override public void close() {
        if (closed) return;
        if (isCalibrating()) {
            endCalibration();
        } else if (hasMarker(CLOCK_MARKER)) {
            restoreClock();
        }
        closed = true;
        main.removeCallbacksAndMessages(null);
        releaseDialWake();
        releaseVibrationWake();
    }

    private boolean ready() {
        return !closed && deviceKey != null && link.ready();
    }

    private boolean hybridReady() {
        return ready() && !link.supports("show_view");
    }

    private boolean sendWhenAvailable(String command, Object payload) {
        return sendWhenAvailable(command, payload, null);
    }

    private boolean sendWhenAvailable(String command, Object payload, Consumer<Boolean> onWrite) {
        if (payload == null || !ready() || !link.supports(command) || isCalibrating()) return false;
        link.send(command, payload, onWrite);
        return true;
    }

    private void scheduleCalibrationTimeout() {
        main.removeCallbacks(calibrationTimeout);
        main.postDelayed(calibrationTimeout, CALIBRATION_TIMEOUT_MS);
    }

    private void releaseDialWake() {
        if (dialWake != null && dialWake.isHeld()) dialWake.release();
    }

    private void releaseVibrationWake() {
        if (vibrationWake != null && vibrationWake.isHeld()) vibrationWake.release();
    }

    private boolean hasMarker(String purpose) {
        return deviceKey != null && recovery.getBoolean(purpose + deviceKey, false);
    }

    private boolean saveMarker(String purpose) {
        return hasMarker(purpose) || recovery.edit().putBoolean(purpose + deviceKey, true).commit();
    }

    static List<Integer> vibrationPattern(int pulses) {
        if (pulses < 1 || pulses > 9) return null;
        List<Integer> pattern = new ArrayList<>(pulses * 2 - 1);
        pattern.add(150);
        for (int p = 1; p < pulses; p++) {
            pattern.add(100);
            pattern.add(150);
        }
        return pattern;
    }

    static List<Integer> gaugeAngles(int value, int min, int max) {
        if (min >= max) return null;
        int limited = Math.max(min, Math.min(value, max));
        int angle = (int) Math.round((limited - (double) min) / (max - (double) min) * GAUGE_ARC);
        return List.of(angle, angle);
    }

    static List<Integer> markAngles(int hourMark, int minuteMark) {
        if (hourMark < 0 || hourMark > 59 || minuteMark < 0 || minuteMark > 59) return null;
        return List.of(hourMark * 6, minuteMark * 6);
    }

    /** Hour hand = minutes, minute hand = seconds, both on the minute marks; stops at 59:59. */
    static int[] durationMarks(long millis) {
        long totalSeconds = Math.max(0L, Math.min(millis / 1000L, 59L * 60L + 59L));
        return new int[]{(int) (totalSeconds / 60L), (int) (totalSeconds % 60L)};
    }

    static List<Integer> countdownAngles(long elapsed, int duration) {
        long secondsLeft = Math.max(0, duration - Math.max(0, elapsed) + 999L) / 1000L;
        int angle = (int) (Math.round(secondsLeft * 360_000.0 / duration) % 360);
        return List.of(angle, angle);
    }

    static List<Integer> alarmPayload(int hour, int minute, int dayMask) {
        if (!validTime(hour, minute) || dayMask == 0 || (dayMask & ~ALL_WEEKDAYS) != 0) return null;
        return List.of(hour, minute, dayMask);
    }

    /** [on, start hour, start minute, end hour, end minute]; «on» is 1 or 0, as the official app sends it. */
    static List<Integer> quietHoursPayload(boolean enabled, int startHour, int startMinute, int endHour, int endMinute) {
        if (!validTime(startHour, startMinute) || !validTime(endHour, endMinute)
                || (enabled && startHour == endHour && startMinute == endMinute)) return null;
        return List.of(enabled ? 1 : 0, startHour, startMinute, endHour, endMinute);
    }

    private static boolean validTime(int hour, int minute) {
        return hour >= 0 && hour < 24 && minute >= 0 && minute < 60;
    }

    static List<Integer> dateTimePayload(ZonedDateTime time, boolean includeUtcOffset) {
        List<Integer> payload = new ArrayList<>(List.of(time.getYear(), time.getMonthValue(), time.getDayOfMonth(),
                time.getHour(), time.getMinute(), time.getSecond(), time.getDayOfWeek().getValue() - 1));
        if (includeUtcOffset) payload.add(-time.getOffset().getTotalSeconds() / 60);
        return payload;
    }

    static List<Integer> calibrationLayout(Object capabilities) {
        Object modern = capability(capabilities, 21);
        Object reported = modern == null ? capability(capabilities, 1) : modern;
        if (!(reported instanceof List<?> faces) || faces.isEmpty() || faces.size() > 3) return List.of();
        List<Integer> counts = new ArrayList<>(faces.size());
        for (Object face : faces) {
            if (!(face instanceof List<?> fields) || fields.isEmpty()) return List.of();
            Object handNames = modern == null ? fields : fields.get(0);
            if (!(handNames instanceof List<?> handList) || handList.isEmpty() || handList.size() > 2) return List.of();
            counts.add(handList.size());
        }
        return List.copyOf(counts);
    }

    /** A yes/no field of the watch's «cap» map; false when missing. */
    static boolean capabilityFlag(Object capabilities, int number) {
        return Boolean.TRUE.equals(capability(capabilities, number));
    }

    private static Object capability(Object capabilities, int number) {
        if (!(capabilities instanceof Map<?, ?> fields)) return null;
        Object value = fields.get((long) number);
        return value != null ? value : fields.get(number);
    }
}
