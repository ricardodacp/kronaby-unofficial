package pt.ricardo.pulsowatch;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.BatteryManager;
import android.os.SystemClock;
import android.view.View;

import java.time.LocalTime;
import java.util.Locale;
import java.util.Random;
import java.util.function.Supplier;

/**
 * A flat drawing of the dial that plays, on a loop, what an action does to the hands: the clock, the press,
 * the hands doing their work with the current settings, and the way back to the time.
 */
final class HandsDemo extends View {
    private static final long CLOCK = 1400;
    private static final long BACK = 900;
    private static final long PULSE = 650;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float density;
    private final String kind;
    private final Supplier<String> config;
    private final int battery;
    private final boolean animated;
    private long start = -1;

    /** Where the hands are and what the caption says at one moment. */
    private record Frame(float hour, float minute, String label, String value, boolean shake) { }

    static boolean shows(String kind) {
        return kind.matches("watch_hands|watch_battery|stopwatch|timer|dice|tally");
    }

    HandsDemo(Context context, String kind, Supplier<String> config) {
        super(context);
        this.kind = kind;
        this.config = config;
        density = context.getResources().getDisplayMetrics().density;
        BatteryManager manager = context.getSystemService(BatteryManager.class);
        int level = manager == null ? -1 : manager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        battery = level >= 0 && level <= 100 ? level : 72;
        animated = ValueAnimator.areAnimatorsEnabled();
        text.setTextAlign(Paint.Align.CENTER);
        setContentDescription("Ilustração dos ponteiros: " + explain());
    }

    private String explain() {
        return switch (kind) {
            case "stopwatch" -> "o gesto põe os ponteiros a zero e a contar; o botão de cima pausa e continua, o de baixo volta a zero "
                    + "e o mesmo gesto para e mostra o tempo.";
            case "timer" -> "os ponteiros vão às 12 e apontam os minutos; o botão de cima soma 1, ou 5 com duplo toque, o de baixo tira. "
                    + "A coroa arranca: os ponteiros voltam às horas e no último minuto contam de 5 em 5 segundos até às 12, "
                    + "onde o relógio vibra três vezes.";
            case "dice" -> "os dois ponteiros rodam e param juntos na marca do resultado; um toque num botão lança outra vez.";
            case "tally" -> "o gesto muda o contador; depois o botão de cima soma 1, ou 10 com duplo toque, e o de baixo tira. "
                    + "O ponteiro das horas conta os grupos de 60 e o dos minutos as unidades.";
            case "watch_hands" -> "os ponteiros vão para as marcas escolhidas e ficam lá uns segundos; depois voltam às horas.";
            default -> "os dois ponteiros juntos mostram a bateria na escala de 0 a 100; depois voltam às horas.";
        };
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        start = SystemClock.uptimeMillis();
    }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int width = MeasureSpec.getSize(widthSpec);
        setMeasuredDimension(width, (int) Math.min(dp(320), width * 0.95f));
    }

    // ------------------------------------------------------------------ timeline

    private long length() {
        return switch (kind) {
            case "stopwatch" -> 7000;
            case "timer" -> 11000;
            case "dice" -> 4800;
            case "tally" -> 5000;
            case "watch_hands" -> 3200;
            default -> 3400;
        };
    }

    /** Presses in the segment as {time, control}: control -1 is the action's own gesture, drawn as a ring. */
    private long[][] presses() {
        return switch (kind) {
            case "stopwatch" -> new long[][]{{0, -1}, {2300, 0}, {3100, 2}, {3900, 0}, {5400, -1}};
            case "tally" -> new long[][]{{0, -1}, {1200, 0}, {2200, 0}, {2380, 0}, {3400, 2}};
            case "dice" -> new long[][]{{0, -1}, {2400, 0}};
            case "timer" -> new long[][]{{0, -1}, {TIMER_MINUS, 2}, {TIMER_PLUS, 0}, {TIMER_FIVE, 0}, {TIMER_FIVE + 180, 0}, {TIMER_START, 1}};
            default -> new long[][]{{0, -1}};
        };
    }

    private static final long TIMER_MINUS = 900;
    private static final long TIMER_PLUS = 1900;
    private static final long TIMER_FIVE = 2900;
    private static final long TIMER_START = 3900;
    /** Running with the time on the hands, a light tap each minute. */
    private static final long TIMER_LAST = 6600;
    /** The last minute, sped up: from twelve back round to twelve. */
    private static final long TIMER_END = 9600;

    /** A still moment that says the most, for when animations are off. */
    private long still() {
        return switch (kind) {
            case "timer" -> CLOCK + TIMER_LAST + 1500;
            case "stopwatch" -> CLOCK + 2700;
            default -> CLOCK + length() - 200;
        };
    }

    private Frame frame(long t) {
        float[] clock = clock();
        long total = CLOCK + length() + BACK;
        long loop = t / total;
        long u = t % total;
        if (u < CLOCK) return new Frame(clock[0], clock[1], "Agora", time(), false);
        if (u < CLOCK + length()) return segment(u - CLOCK, loop, clock);
        Frame end = segment(length() - 1, loop, clock);
        float p = ease((u - CLOCK - length()) / (float) BACK);
        return new Frame(toward(end.hour, clock[0], p), toward(end.minute, clock[1], p), "Volta às horas", time(), false);
    }

    private Frame segment(long s, long loop, float[] clock) {
        String value = config.get() == null ? "" : config.get().trim();
        switch (kind) {
            case "stopwatch" -> {
                // Start, count, pause with the top pusher, zero with the bottom one, continue, stop with the gesture.
                if (s < 500) {
                    float p = ease(s / 500f);
                    return new Frame(toward(clock[0], 0, p), toward(clock[1], 0, p), "Arranca", "0:00", false);
                }
                if (s < 2300) return counting(s, 500, 2300, 0, 40, "A contar");
                if (s < 3100) return counting(2300, 500, 2300, 0, 40, "Cima, toque: pausa");
                if (s < 3900) {
                    float p = ease((s - 3100) / 450f);
                    return new Frame(toward(40 / 60f, 0, p), toward(40, 0, p), "Baixo, toque: a zero", "0:00", false);
                }
                if (s < 5400) return counting(s, 3900, 5400, 0, 25, "Cima, toque: continua");
                return counting(5400, 3900, 5400, 0, 25, "Parado com o mesmo gesto");
            }
            case "timer" -> {
                // Set from zero: −1 does nothing at twelve, +1, +5, then the crown starts six minutes.
                if (s < TIMER_START) {
                    int from, to;
                    long since;
                    String label;
                    if (s < TIMER_MINUS) { from = -1; to = 0; since = s; label = "A acertar"; }
                    else if (s < TIMER_PLUS) { from = 0; to = 0; since = s - TIMER_MINUS; label = "Baixo, toque: já está no zero"; }
                    else if (s < TIMER_FIVE) { from = 0; to = 1; since = s - TIMER_PLUS; label = "Cima, toque: +1"; }
                    else { from = 1; to = 6; since = s - TIMER_FIVE - 180; label = "Cima, duplo toque: +5"; }
                    float p = ease(Math.max(0, since) / 450f);
                    float hour = from < 0 ? toward(clock[0], to, p) : toward(from, to, p);
                    float minute = from < 0 ? toward(clock[1], to, p) : toward(from, to, p);
                    return new Frame(hour, minute, label, (p < 0.5f && from >= 0 ? from : to) + " min", false);
                }
                if (s < TIMER_LAST) {
                    // Back to the time while the minutes run (sped up here).
                    float p = ease((s - TIMER_START) / 500f);
                    long running = s - TIMER_START;
                    int minutesLeft = 6 - (int) (running / 540);
                    return new Frame(toward(6, clock[0], p), toward(6, clock[1], p),
                            running < 900 ? "Coroa: arranca" : "A contar, com as horas", Math.max(1, minutesLeft) + ":00", false);
                }
                if (s < TIMER_LAST + 500) {
                    float p = ease((s - TIMER_LAST) / 500f);
                    return new Frame(toward(clock[0], 0, p), toward(clock[1], 0, p), "Último minuto", "1:00", false);
                }
                if (s < TIMER_END) {
                    // Five-second steps, as on the watch.
                    float left = 60 * (1 - (s - TIMER_LAST - 500) / (float) (TIMER_END - TIMER_LAST - 500));
                    float mark = (float) Math.ceil(left / 5) * 5;
                    return new Frame(mark, mark, "Último minuto", duration((int) Math.ceil(left)), false);
                }
                return new Frame(0, 0, "Fim: vibra 3 vezes", "0:00", s < TIMER_END + 1200);
            }
            case "dice" -> {
                int sides = 6;
                try { sides = Math.max(2, Math.min(12, Integer.parseInt(value))); } catch (NumberFormatException ignored) { }
                Random rolls = new Random(loop * 7919L + sides);
                int first = rolls.nextInt(sides) + 1;
                int second = rolls.nextInt(sides) + 1;
                float one = (first % 12) * 5;
                float two = (second % 12) * 5;
                if (s < 1400) {
                    float p = ease(s / 1400f);
                    return new Frame(clock[0] + (forward(clock[0], one) + 120) * p, clock[1] + (forward(clock[1], one) + 120) * p,
                            "A lançar", "…", false);
                }
                if (s < 2400) return new Frame(one, one, "Saiu", Integer.toString(first), false);
                if (s < 3600) {
                    float p = ease((s - 2400) / 1200f);
                    float turn = one + (forward(one, two) + 60) * p;
                    return new Frame(turn, turn, "Cima, toque: lança outra vez", "…", false);
                }
                return new Frame(two, two, "Saiu", Integer.toString(second), false);
            }
            case "tally" -> {
                // The action's own step, then the pushers: +1, +10 on a double press, −1.
                String step = value.isEmpty() ? "+1" : value;
                int first = count(59, step);
                int[] counts = {first, Math.min(3599, first + 1), Math.min(3599, first + 11), Math.max(0, Math.min(3599, first + 10))};
                long[] at = {0, 1200, 2380, 3400};
                String[] labels = {step.equals("mostrar") ? "Contador" : "Contador · era 59", "Cima, toque: +1", "Cima, duplo toque: +10", "Baixo, toque: −1"};
                int index = 0;
                while (index < at.length - 1 && s >= at[index + 1]) index++;
                float p = ease(Math.min(1f, (s - at[index]) / 450f));
                int to = counts[index];
                float fromHour = index == 0 ? clock[0] : counts[index - 1] / 60f;
                float fromMinute = index == 0 ? clock[1] : counts[index - 1] % 60;
                return new Frame(toward(fromHour, to / 60f, p), toward(fromMinute, to % 60, p), labels[index], Integer.toString(to), false);
            }
            case "watch_hands" -> {
                int[] marks = WatchTools.handsConfig(value);
                if (marks == null) marks = new int[]{15, 45, 8};
                float p = ease(Math.min(1f, s / 900f));
                return new Frame(toward(clock[0], marks[0], p), toward(clock[1], marks[1], p),
                        "Durante " + marks[2] + " s", "Horas " + marks[0] + " · minutos " + marks[1], false);
            }
            default -> {
                float target = battery / 2f;
                float p = ease(Math.min(1f, s / 1200f));
                return new Frame(toward(clock[0], target, p), toward(clock[1], target, p), "Bateria do telemóvel", battery + " %", false);
            }
        }
    }

    /** The 60-second timer runs on the watch's own countdown: both hands on the fraction of one turn. */
    /** The stopwatch between {@code from} and {@code to} ms of the segment, counting {@code first} to {@code last} seconds. */
    private Frame counting(long s, long from, long to, float first, float last, String label) {
        float seconds = first + (last - first) * Math.min(1f, (s - from) / (float) (to - from));
        return new Frame(seconds / 60f, seconds % 60f, label, duration((int) seconds), false);
    }

    private static float[] countdown(float left, int total) {
        if (total == 60) {
            float mark = left / total * 60f;
            return new float[]{mark, mark};
        }
        float clamped = Math.max(0, left);
        return new float[]{Math.min(59.99f, clamped / 60f), clamped % 60f};
    }

    private static int count(int current, String step) {
        if (step.equals("0")) return 0;
        if (step.equals("mostrar")) return current;
        try {
            return Math.max(0, Math.min(3599, current + Integer.parseInt(step)));
        } catch (NumberFormatException error) {
            return current + 1;
        }
    }

    private static float[] clock() {
        LocalTime now = LocalTime.now();
        return new float[]{(now.getHour() % 12) * 5 + now.getMinute() / 12f, now.getMinute() + now.getSecond() / 60f};
    }

    private static String time() {
        LocalTime now = LocalTime.now();
        return String.format(Locale.ROOT, "%d:%02d", now.getHour(), now.getMinute());
    }

    private static String duration(int seconds) {
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }

    /** The shorter way round from one mark to another, as a point between them. */
    private static float toward(float from, float to, float p) {
        float delta = ((to - from) % 60 + 90) % 60 - 30;
        return from + delta * p;
    }

    private static float forward(float from, float to) {
        return ((to - from) % 60 + 60) % 60;
    }

    private static float ease(float p) {
        float clamped = Math.max(0, Math.min(1, p));
        return 1 - (float) Math.pow(1 - clamped, 3);
    }

    // ------------------------------------------------------------------ drawing

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        long t = animated ? SystemClock.uptimeMillis() - Math.max(0, start) : still();
        Frame frame = frame(t);
        float width = getWidth();
        float height = getHeight();

        text.setTypeface(PulseUi.REGULAR);
        text.setTextSize(dp(14));
        text.setColor(PulseUi.SLATE);
        canvas.drawText(frame.label, width / 2f, dp(26), text);
        text.setTypeface(PulseUi.NUMERAL);
        text.setTextSize(dp(24));
        text.setColor(PulseUi.INK);
        canvas.drawText(frame.value, width / 2f, dp(56), text);

        float top = dp(72);
        // Room around the dial for the scale numbers and the ring a press sends out.
        float radius = Math.min(width / 2f - dp(44), (height - top - dp(64)) / 2f);
        float cx = width / 2f;
        float cy = top + dp(30) + radius;
        if (frame.shake) cx += (float) Math.sin(t / 22.0) * dp(2.5f);

        // Press: a brass ring leaves the bezel.
        long u = t % (CLOCK + length() + BACK);
        boolean pushers = kind.matches("timer|stopwatch|tally|dice");
        long[] lit = new long[]{-1, -1, -1};
        for (long[] press : presses()) {
            long since = u - CLOCK - press[0];
            if (press[1] >= 0) {
                if (since >= 0 && (lit[(int) press[1]] < 0 || since < lit[(int) press[1]])) lit[(int) press[1]] = since;
                continue;
            }
            if (animated && since >= 0 && since < PULSE) {
                float p = since / (float) PULSE;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(dp(2));
                paint.setColor((PulseUi.BRASS & 0x00FFFFFF) | ((int) (200 * (1 - p)) << 24));
                canvas.drawCircle(cx, cy, radius + dp(4) + p * dp(16), paint);
            }
        }

        if (pushers) {
            // The two pushers and the crown, outside the scale; the one pressed lights up.
            for (int control = 0; control < 3; control++) {
                boolean on = animated && lit[control] >= 0 && lit[control] < 380;
                double a = Math.toRadians(60 + control * 30);
                float inner = radius + dp(30);
                float outer = inner + (control == 1 ? dp(12) : dp(9)) - (on ? dp(3) : 0);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(control == 1 ? dp(9) : dp(7));
                paint.setColor(on ? PulseUi.BRASS : PulseUi.OUTLINE);
                canvas.drawLine(cx + (float) Math.sin(a) * inner, cy - (float) Math.cos(a) * inner,
                        cx + (float) Math.sin(a) * outer, cy - (float) Math.cos(a) * outer, paint);
            }
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PulseUi.SURFACE_HIGH);
        canvas.drawCircle(cx, cy, radius, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1.2f));
        paint.setColor(PulseUi.OUTLINE);
        canvas.drawCircle(cx, cy, radius, paint);

        boolean gauge = kind.equals("watch_battery");
        paint.setStrokeCap(Paint.Cap.ROUND);
        text.setTypeface(PulseUi.REGULAR);
        text.setTextSize(dp(12));
        text.setColor(PulseUi.SLATE);
        Paint.FontMetrics metrics = text.getFontMetrics();
        float middle = -(metrics.ascent + metrics.descent) / 2f;
        if (gauge) {
            for (int value = 0; value <= 100; value += 5) {
                boolean major = value % 10 == 0;
                tick(canvas, cx, cy, radius, value * 3f, major);
                if (major) label(canvas, cx, cy, radius + dp(16), value * 3f, Integer.toString(value), middle);
            }
        } else {
            for (int mark = 0; mark < 60; mark++) {
                boolean major = mark % 5 == 0;
                tick(canvas, cx, cy, radius, mark * 6f, major);
                if (major) label(canvas, cx, cy, radius + dp(16), mark * 6f, Integer.toString(mark == 0 ? 60 : mark), middle);
            }
        }

        hand(canvas, cx, cy, frame.hour * 6f, radius * 0.5f, dp(6.5f), PulseUi.BRASS);
        hand(canvas, cx, cy, frame.minute * 6f, radius * 0.82f, dp(2.2f), PulseUi.INK);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PulseUi.INK);
        canvas.drawCircle(cx, cy, dp(5), paint);
        paint.setColor(PulseUi.SURFACE_HIGH);
        canvas.drawCircle(cx, cy, dp(1.8f), paint);

        if (animated && isShown()) postInvalidateOnAnimation();
    }

    private void tick(Canvas canvas, float cx, float cy, float radius, float degrees, boolean major) {
        double a = Math.toRadians(degrees);
        float sin = (float) Math.sin(a);
        float cos = (float) Math.cos(a);
        float outer = radius - dp(5);
        float inner = outer - (major ? dp(9) : dp(4));
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(major ? dp(1.6f) : dp(1));
        paint.setColor(major ? PulseUi.INK : PulseUi.SLATE);
        canvas.drawLine(cx + sin * inner, cy - cos * inner, cx + sin * outer, cy - cos * outer, paint);
    }

    private void label(Canvas canvas, float cx, float cy, float at, float degrees, String value, float middle) {
        double a = Math.toRadians(degrees);
        canvas.drawText(value, cx + (float) Math.sin(a) * at, cy - (float) Math.cos(a) * at + middle, text);
    }

    private void hand(Canvas canvas, float cx, float cy, float degrees, float length, float width, int color) {
        double a = Math.toRadians(degrees);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(width);
        paint.setColor(color);
        float tail = dp(10);
        canvas.drawLine(cx - (float) Math.sin(a) * tail, cy + (float) Math.cos(a) * tail,
                cx + (float) Math.sin(a) * length, cy - (float) Math.cos(a) * length, paint);
    }

    private float dp(float value) {
        return value * density;
    }
}
