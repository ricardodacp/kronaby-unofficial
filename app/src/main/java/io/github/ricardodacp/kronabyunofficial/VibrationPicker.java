package io.github.ricardodacp.kronabyunofficial;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.text.InputType;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Builds a vibration three ways: simple (how many, shape, strength), a named pattern, or a rhythm drawn on a
 * grid of beats with a tempo. Shows the vibration as a waveform and plays it on the phone or the watch.
 */
final class VibrationPicker {
    private static final int[] MODES = {R.string.vibration_mode_simple, R.string.vibration_mode_patterns,
            R.string.vibration_mode_rhythm};
    private static final int[] STARTER_NAMES = {R.string.rhythm_beat, R.string.rhythm_rock, R.string.rhythm_waltz,
            R.string.rhythm_samba, R.string.rhythm_morse};
    private static final String[] STARTERS = {"n...n...n...n...", "l.l.n...l.l.n...", "l...n.n.l...n.n.", "n.tn.tn.n.tn.tn.",
            "tttt..l.l.l..ttt"};

    private final PulseUi ui;
    private final Context context;
    private final Consumer<String> onChange;
    private final LinearLayout root;
    private final LinearLayout body;
    private final Waveform waveform;
    private final TextView summary;
    private final LinearLayout tabs;

    private int mode;
    private int count = 2;
    private String shape = "n";
    private String strength = "n";
    private String pattern = "coracao";
    private String customMs = "";
    private int bpm = 120;
    private char[] cells = "n.n.l...........".toCharArray();

    VibrationPicker(PulseUi ui, String initial, Consumer<String> onChange) {
        this.ui = ui;
        this.context = ui.context;
        this.onChange = onChange;
        load(initial);
        root = ui.column();

        LinearLayout preview = ui.column();
        preview.setBackground(ui.shape(PulseUi.SURFACE, 16, android.graphics.Color.TRANSPARENT));
        preview.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(12));
        waveform = new Waveform(context);
        preview.addView(waveform, new LinearLayout.LayoutParams(-1, ui.dp(44)));
        ui.gap(preview, 8);
        summary = ui.text("", 13, PulseUi.SLATE, false);
        ui.full(preview, summary);
        ui.full(root, preview);
        ui.gap(root, 12);

        // The three ways to build a vibration are views of one value: Material segmented buttons, like «Por hora / Por app».
        tabs = ui.column();
        ui.full(root, tabs);
        body = ui.column();
        ui.full(root, body);
        ui.gap(root, 14);

        LinearLayout play = ui.pair(ui.secondary(Text.get(R.string.vibration_feel_phone), this::playOnPhone), ui.secondary(Text.get(R.string.vibration_feel_watch), this::playOnWatch));
        ui.full(root, play);
        rebuild();
    }

    View view() {
        return root;
    }

    String spec() {
        return switch (mode) {
            case 0 -> Vibration.simple(count, shape, strength);
            case 1 -> customMs.isBlank() ? pattern : customMs.trim();
            default -> Vibration.rhythm(bpm, trimmedCells());
        };
    }

    private String trimmedCells() {
        String text = new String(cells);
        int end = text.length();
        while (end > 1 && text.charAt(end - 1) == '.') end--;
        return text.substring(0, end);
    }

    private void load(String spec) {
        String value = spec == null ? "" : spec.trim().toLowerCase(Locale.ROOT);
        if (value.startsWith("s:")) {
            String[] parts = value.split(":");
            if (parts.length == 4) {
                mode = 0;
                count = Math.max(1, Math.min(9, Integer.parseInt(parts[1])));
                shape = parts[2];
                strength = parts[3];
                return;
            }
        }
        if (value.startsWith("r:")) {
            String[] parts = value.split(":");
            if (parts.length == 3) {
                mode = 2;
                bpm = Integer.parseInt(parts[1]);
                char[] loaded = new char[16];
                java.util.Arrays.fill(loaded, '.');
                for (int i = 0; i < Math.min(16, parts[2].length()); i++) loaded[i] = parts[2].charAt(i);
                cells = loaded;
                return;
            }
        }
        if (value.isEmpty() || value.matches("[1-9]")) {
            mode = 0;
            count = value.isEmpty() ? 1 : Integer.parseInt(value);
            return;
        }
        switch (value) {
            case "curta" -> { mode = 0; count = 1; shape = "t"; return; }
            case "longa" -> { mode = 0; count = 1; shape = "l"; return; }
            case "dupla" -> { mode = 0; count = 2; return; }
            case "tripla" -> { mode = 0; count = 3; return; }
            default -> { }
        }
        mode = 1;
        if (java.util.Arrays.asList(Vibration.PATTERNS).contains(Vibration.canonical(value))) pattern = Vibration.canonical(value);
        else customMs = value;
    }

    private void rebuild() {
        body.removeAllViews();
        tabs.removeAllViews();
        ui.full(tabs, ui.segmented(new String[]{Text.get(MODES[0]), Text.get(MODES[1]), Text.get(MODES[2])}, null, mode, choice -> { mode = choice; rebuild(); }));
        switch (mode) {
            case 0 -> simpleControls();
            case 1 -> patternControls();
            default -> rhythmControls();
        }
        changed();
    }

    private void changed() {
        String spec = spec();
        List<Integer> timeline = Vibration.parse(spec);
        waveform.setTimeline(timeline);
        if (timeline == null) {
            summary.setText(Text.get(R.string.vibration_pattern_invalid));
            summary.setTextColor(PulseUi.ALERT);
        } else {
            summary.setText(summary(spec));
            summary.setTextColor(PulseUi.SLATE);
            onChange.accept(spec);
        }
    }

    /** «2 buzzes, 0.5 s, 2 vibrations», or null when the spec is not a valid vibration. */
    static String summary(String spec) {
        List<Integer> timeline = Vibration.parse(spec);
        if (timeline == null) return null;
        int pulses = (timeline.size() + 1) / 2;
        return Vibration.describe(spec) + ", " + String.format(Text.locale(), "%.1f", Vibration.duration(spec) / 1000f)
                + " s, " + Text.plural(R.plurals.vibration_count, pulses);
    }

    // ------------------------------------------------------------------ simple

    private void simpleControls() {
        label(Text.get(R.string.vibration_how_many));
        LinearLayout stepper = ui.row();
        TextView number = ui.display(Integer.toString(count), 34, PulseUi.INK);
        number.setGravity(Gravity.CENTER);
        TextView minus = ui.button("−", PulseUi.ACCENT, PulseUi.SURFACE, () -> { if (count > 1) { count--; number.setText(Integer.toString(count)); changed(); } });
        TextView plus = ui.button("+", PulseUi.ACCENT, PulseUi.SURFACE, () -> { if (count < 9) { count++; number.setText(Integer.toString(count)); changed(); } });
        minus.setContentDescription(Text.get(R.string.vibration_one_less));
        plus.setContentDescription(Text.get(R.string.vibration_one_more));
        minus.setTextSize(22);
        plus.setTextSize(22);
        stepper.addView(minus, new LinearLayout.LayoutParams(ui.dp(72), ui.dp(52)));
        ui.weight(stepper, number);
        stepper.addView(plus, new LinearLayout.LayoutParams(ui.dp(72), ui.dp(52)));
        ui.full(body, stepper);

        label(Text.get(R.string.vibration_shape));
        String[] shapeValue = {shape};
        ui.full(body, row(Vibration.SHAPES, Vibration.shapeNames(), shapeValue, () -> { shape = shapeValue[0]; changed(); }));
        label(Text.get(R.string.vibration_strength));
        String[] strengthValue = {strength};
        ui.full(body, row(Vibration.STRENGTHS, Vibration.strengthNames(), strengthValue, () -> { strength = strengthValue[0]; changed(); }));
        ui.gap(body, 6);
        ui.full(body, ui.text(Text.get(R.string.vibration_strength_help),
                13, PulseUi.SLATE, false));
    }

    // ------------------------------------------------------------------ patterns

    private void patternControls() {
        ui.gap(body, 14);
        LinearLayout list = ui.group();
        for (int i = 0; i < Vibration.PATTERNS.length; i++) {
            String key = Vibration.PATTERNS[i];
            boolean chosen = customMs.isBlank() && key.equals(pattern);
            LinearLayout row = ui.row();
            row.setMinimumHeight(ui.dp(64));
            row.setPadding(ui.dp(16), ui.dp(10), ui.dp(14), ui.dp(10));
            LinearLayout words = ui.column();
            ui.full(words, ui.text(Vibration.patternName(i), 16, PulseUi.INK, chosen));
            ui.full(words, ui.text(Vibration.patternHint(i), 13, PulseUi.SLATE, false));
            ui.weight(row, words);
            Waveform small = new Waveform(context);
            small.setTimeline(Vibration.parse(key));
            small.setHighlight(chosen);
            row.addView(small, new LinearLayout.LayoutParams(ui.dp(84), ui.dp(26)));
            row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PulseUi.RIPPLE), null,
                    ui.shape(PulseUi.SURFACE, 0, android.graphics.Color.TRANSPARENT)));
            if (chosen) row.setBackgroundColor(PulseUi.BRASS_PALE);
            row.setOnClickListener(v -> { pattern = key; customMs = ""; rebuild(); });
            row.setContentDescription(Vibration.patternName(i) + (chosen ? ", " + Text.get(R.string.chosen) : ""));
            row.setFocusable(true);
            ui.full(list, row);
        }
        ui.full(body, list);
        label(Text.get(R.string.vibration_in_ms));
        EditText ms = new EditText(context);
        ms.setText(customMs);
        ms.setHint(Text.get(R.string.vibration_ms_hint));
        ms.setTextSize(15);
        ms.setHintTextColor(PulseUi.SLATE);
        ms.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        ms.setMinHeight(ui.dp(52));
        ms.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
        ms.setBackground(ui.shape(PulseUi.SURFACE, 12, PulseUi.OUTLINE));
        ms.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(android.text.Editable s) { customMs = s.toString(); changed(); }
        });
        ui.full(body, ms);
    }

    // ------------------------------------------------------------------ rhythm

    private void rhythmControls() {
        ui.gap(body, 14);
        ui.full(body, ui.text(Text.get(R.string.rhythm_grid_help),
                13, PulseUi.SLATE, false));
        ui.gap(body, 10);
        Grid grid = new Grid(context);
        grid.setOnChange(this::changed);
        LinearLayout gridCard = ui.column();
        gridCard.setBackground(ui.shape(PulseUi.SURFACE, 16, android.graphics.Color.TRANSPARENT));
        gridCard.setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        gridCard.addView(grid, new LinearLayout.LayoutParams(-1, ui.dp(112)));
        ui.full(body, gridCard);

        label(Text.get(R.string.rhythm_tempo));
        LinearLayout tempo = ui.row();
        TextView value = ui.display(bpm + " bpm", 26, PulseUi.INK);
        value.setGravity(Gravity.CENTER);
        TextView slower = ui.button(Text.get(R.string.rhythm_slower), PulseUi.ACCENT, PulseUi.SURFACE, () -> { bpm = Math.max(60, bpm - 10); value.setText(bpm + " bpm"); changed(); });
        TextView faster = ui.button(Text.get(R.string.rhythm_faster), PulseUi.ACCENT, PulseUi.SURFACE, () -> { bpm = Math.min(200, bpm + 10); value.setText(bpm + " bpm"); changed(); });
        slower.setTextSize(13);
        faster.setTextSize(13);
        ui.weight(tempo, slower);
        ui.weight(tempo, value);
        ui.weight(tempo, faster);
        ui.full(body, tempo);

        label(Text.get(R.string.rhythm_start_from));
        LinearLayout starters = ui.column();
        LinearLayout line = null;
        for (int i = 0; i < STARTERS.length + 1; i++) {
            if (i % 3 == 0) {
                line = ui.row();
                ui.full(starters, line);
                ui.gap(starters, 8);
            }
            String name = i < STARTERS.length ? Text.get(STARTER_NAMES[i]) : Text.get(R.string.rhythm_clear);
            String preset = i < STARTERS.length ? STARTERS[i] : "n...............";
            ui.weight(line, ui.chip(name, false, () -> { cells = preset.toCharArray(); rebuild(); }));
            if (i % 3 != 2) ui.space(line, 8);
        }
        ui.full(body, starters);
    }

    // ------------------------------------------------------------------ playback

    private void playOnPhone() {
        List<Integer> timeline = Vibration.parse(spec());
        if (timeline == null) return;
        long[] timings = new long[timeline.size() + 1];
        for (int i = 0; i < timeline.size(); i++) timings[i + 1] = timeline.get(i);
        VibratorManager manager = context.getSystemService(VibratorManager.class);
        Vibrator vibrator = manager == null ? null : manager.getDefaultVibrator();
        if (vibrator == null || !vibrator.hasVibrator()) { toast(Text.get(R.string.phone_no_vibrator)); return; }
        vibrator.vibrate(VibrationEffect.createWaveform(timings, -1));
    }

    private void playOnWatch() {
        WatchService service = WatchService.active();
        if (service == null || !service.ready()) { toast(Text.get(R.string.connect_watch_first)); return; }
        if (!service.extras().vibrate(spec())) toast(Text.get(R.string.vibration_refused));
    }

    private void toast(String message) {
        ui.snack(root, message);
    }

    // ------------------------------------------------------------------ helpers

    private void label(String text) {
        ui.gap(body, 16);
        ui.full(body, ui.text(text, 14, PulseUi.SLATE, true));
        ui.gap(body, 8);
    }

    private LinearLayout row(String[] values, String[] labels, String[] value, Runnable onChange) {
        LinearLayout line = ui.row();
        Runnable[] redraw = new Runnable[1];
        redraw[0] = () -> {
            line.removeAllViews();
            for (int i = 0; i < values.length; i++) {
                String option = values[i];
                ui.weight(line, ui.chip(labels[i], option.equals(value[0]), () -> { value[0] = option; onChange.run(); redraw[0].run(); }));
                if (i < values.length - 1) ui.space(line, 8);
            }
        };
        redraw[0].run();
        return line;
    }

    /** Draws an on/off timeline: each vibration a bar as long as it lasts. */
    static final class Waveform extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private List<Integer> timeline;
        private boolean highlight;

        Waveform(Context context) {
            super(context);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setTimeline(List<Integer> value) {
            timeline = value;
            invalidate();
        }

        void setHighlight(boolean on) {
            highlight = on;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float height = getHeight();
            float mid = height / 2f;
            paint.setColor(PulseUi.STEEL);
            paint.setStrokeWidth(Math.max(1f, height * 0.04f));
            canvas.drawLine(0, mid, getWidth(), mid, paint);
            if (timeline == null) return;
            int total = 0;
            for (int step : timeline) total += step;
            if (total == 0) return;
            float scale = getWidth() / (float) Math.max(total, 600);
            float x = 0;
            float radius = height * 0.18f;
            paint.setColor(highlight ? PulseUi.BRASS : PulseUi.ACCENT);
            for (int i = 0; i < timeline.size(); i++) {
                float width = timeline.get(i) * scale;
                if (i % 2 == 0) {
                    float bar = Math.max(width, height * 0.12f);
                    // Longer vibrations draw taller, so the rhythm reads at a glance.
                    float tall = height * (0.35f + 0.65f * Math.min(1f, timeline.get(i) / 600f)) / 2f;
                    canvas.drawRoundRect(x, mid - tall, x + bar, mid + tall, radius, radius, paint);
                }
                x += width;
            }
        }
    }

    /** Sixteen eighth-note cells in two rows; tapping cycles rest, tap, normal, long. */
    final class Grid extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Runnable onChange;

        Grid(Context context) {
            super(context);
            setFocusable(true);
            describe();
        }

        void setOnChange(Runnable listener) {
            onChange = listener;
        }

        private void describe() {
            setContentDescription(Text.get(R.string.rhythm_grid, new String(cells).replace('.', '-')));
        }

        @Override protected void onDraw(Canvas canvas) {
            float gap = ui.dp(6);
            float beatGap = ui.dp(12);
            float cellWidth = (getWidth() - gap * 6 - beatGap) / 8f;
            float rowHeight = (getHeight() - gap) / 2f;
            for (int i = 0; i < 16; i++) {
                int row = i / 8;
                int col = i % 8;
                float x = col * (cellWidth + gap) + (col >= 4 ? beatGap - gap : 0);
                float y = row * (rowHeight + gap);
                boolean downbeat = col % 4 == 0;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(downbeat ? PulseUi.STEEL : PulseUi.FOG);
                canvas.drawRoundRect(x, y, x + cellWidth, y + rowHeight, ui.dp(4), ui.dp(4), paint);
                char cell = cells[i];
                paint.setColor(PulseUi.ACCENT);
                float cx = x + cellWidth / 2f;
                float cy = y + rowHeight / 2f;
                switch (cell) {
                    case 't' -> canvas.drawCircle(cx, cy, cellWidth * 0.14f, paint);
                    case 'n' -> canvas.drawRoundRect(x + cellWidth * 0.2f, cy - rowHeight * 0.18f, x + cellWidth * 0.8f, cy + rowHeight * 0.18f, ui.dp(5), ui.dp(5), paint);
                    case 'l' -> {
                        paint.setColor(PulseUi.BRASS);
                        canvas.drawRoundRect(x + cellWidth * 0.08f, cy - rowHeight * 0.3f, x + cellWidth * 0.92f, cy + rowHeight * 0.3f, ui.dp(6), ui.dp(6), paint);
                    }
                    default -> { }
                }
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getAction() == MotionEvent.ACTION_DOWN) return true;
            if (event.getAction() != MotionEvent.ACTION_UP) return true;
            float gap = ui.dp(6);
            float beatGap = ui.dp(12);
            float cellWidth = (getWidth() - gap * 6 - beatGap) / 8f;
            float x = event.getX();
            int col = -1;
            for (int c = 0; c < 8; c++) {
                float left = c * (cellWidth + gap) + (c >= 4 ? beatGap - gap : 0);
                if (x >= left - gap / 2f && x <= left + cellWidth + gap / 2f) col = c;
            }
            if (col < 0) return true;
            int row = event.getY() < getHeight() / 2f ? 0 : 1;
            int index = row * 8 + col;
            cells[index] = switch (cells[index]) {
                case '.' -> 't';
                case 't' -> 'n';
                case 'n' -> 'l';
                default -> '.';
            };
            if (trimmedCells().replace(".", "").isEmpty()) cells[index] = 't';
            performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
            performClick();
            describe();
            invalidate();
            if (onChange != null) onChange.run();
            return true;
        }

        @Override public boolean performClick() {
            return super.performClick();
        }
    }
}
