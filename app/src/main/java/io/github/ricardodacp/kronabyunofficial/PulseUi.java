package io.github.ricardodacp.kronabyunofficial;

import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.StateListAnimator;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.Layout;
import android.text.StaticLayout;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.text.BreakIterator;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntPredicate;

/**
 * Design tokens and the components every screen is built from: the "Instrument" system.
 * Monochrome ink on a black (or off-white) ground, one signal red, three typefaces, hairlines instead of shadows.
 * DESIGN.md is the written reference; these values are the normative source.
 */
final class PulseUi {
    // ------------------------------------------------------------------ colour roles

    /** The ground behind everything: true black at night, off-white by day. */
    static int BG;
    /** Modules, groups and sheets: one flat step above the ground. */
    static int SURFACE;
    /** Inside a module: tracks, unlit segments, pressed fills, tonal buttons. */
    static int SURFACE_HIGH;
    /** Primary text, icons, and every active state (inverted controls). */
    static int INK;
    /** Secondary text, trailing values, inactive labels; keeps AA contrast on BG and SURFACE. */
    static int DIM;
    /** Decorative and disabled marks only: never carries text. */
    static int FAINT;
    /** Thin structural lines and dividers. */
    static int HAIRLINE;
    /** Boundaries of outlined controls; at least 3:1 against the ground. */
    static int OUTLINE;
    /** The one signal colour: errors, low battery, destructive actions, a live gesture. Never chrome. */
    static int RED, ON_RED;
    /** Text and icons drawn on an INK fill. */
    static int ON_INK;
    static int RIPPLE;
    static boolean night;

    // Legacy role names, kept so every screen follows the scheme. Read them as roles, never as hues.
    //   FOG/PAPER/TINT = BG        SURFACE/WHITE/NAVY = SURFACE      NAVY_SOFT/BRASS_PALE/LIME/PALE = SURFACE_HIGH
    //   INK/ON_NAVY = INK          SLATE/MUTED/ON_NAVY_MUTED = DIM   STEEL/LINE = FAINT
    //   PRIMARY/BRASS/ACCENT/GREEN/SIGNAL = INK (active states invert)  ON_PRIMARY = ON_INK  ALERT = RED
    static int NAVY, NAVY_SOFT, BRASS, BRASS_PALE, STEEL, FOG, SLATE, ON_NAVY, ON_NAVY_MUTED, SIGNAL, ALERT;
    static int ACCENT, PRIMARY, ON_PRIMARY;
    static int PAPER, WHITE, MUTED, GREEN, LINE, LIME, TINT, PALE;

    static void scheme(Context context) {
        night = (context.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        if (night) {
            BG = 0xFF000000;
            SURFACE = 0xFF141414;
            SURFACE_HIGH = 0xFF262626;
            INK = 0xFFF2F2F2;
            DIM = 0xFF9C9C9C;
            FAINT = 0xFF3A3A3A;
            HAIRLINE = 0xFF262626;
            OUTLINE = 0xFF5E5E5E;
            // Nothing red lifted a touch so red text keeps 4.5:1 on black and on the module tone.
            RED = 0xFFF03A41;
            RIPPLE = 0x24FFFFFF;
        } else {
            BG = 0xFFF2F2F2;
            SURFACE = 0xFFFFFFFF;
            SURFACE_HIGH = 0xFFE4E4E4;
            INK = 0xFF0A0A0A;
            DIM = 0xFF5C5C5C;
            FAINT = 0xFFCFCFCF;
            HAIRLINE = 0xFFE2E2E2;
            OUTLINE = 0xFF8A8A8A;
            RED = 0xFFD71921;
            RIPPLE = 0x1A000000;
        }
        ON_RED = 0xFFFFFFFF;
        ON_INK = BG;

        FOG = PAPER = TINT = BG;
        WHITE = NAVY = SURFACE;
        NAVY_SOFT = BRASS_PALE = LIME = PALE = SURFACE_HIGH;
        ON_NAVY = INK;
        SLATE = MUTED = ON_NAVY_MUTED = DIM;
        STEEL = LINE = FAINT;
        PRIMARY = BRASS = ACCENT = GREEN = SIGNAL = INK;
        ON_PRIMARY = ON_INK;
        ALERT = RED;
        fonts(context);
    }

    static int blend(int from, int to, float amount) {
        return Color.rgb(Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * amount),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * amount),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * amount));
    }

    static int alpha(int color, float amount) {
        return (color & 0x00FFFFFF) | (Math.round(amount * 255) << 24);
    }

    // ------------------------------------------------------------------ type

    /** Space Grotesk: settings, body and everything you act on. */
    static Typeface SANS, SANS_MEDIUM;
    /** IBM Plex Mono: kickers, values, units and technical readouts. */
    static Typeface MONO, MONO_MEDIUM;
    /** Doto, round dots at a medium weight: page titles, the active profile and hero metrics only. */
    static Typeface DOT;
    // Legacy names: LIGHT is the large sans for sheet titles, NUMERAL the dot face for big figures.
    static Typeface LIGHT, REGULAR, MEDIUM, NUMERAL;

    private static void fonts(Context context) {
        if (SANS != null) return;
        android.content.res.AssetManager assets = context.getAssets();
        SANS = font(assets, "fonts/space_grotesk.ttf", "'wght' 400", Typeface.SANS_SERIF);
        SANS_MEDIUM = font(assets, "fonts/space_grotesk.ttf", "'wght' 560", Typeface.create(Typeface.SANS_SERIF, 500, false));
        MONO = font(assets, "fonts/plex_mono.ttf", null, Typeface.MONOSPACE);
        MONO_MEDIUM = font(assets, "fonts/plex_mono_medium.ttf", null, MONO);
        // Keep dot-matrix type at a medium weight so every dot stays separate and round.
        DOT = font(assets, "fonts/doto.ttf", "'wght' 560, 'ROND' 100", MONO_MEDIUM);
        LIGHT = SANS;
        REGULAR = SANS;
        MEDIUM = SANS_MEDIUM;
        NUMERAL = DOT;
    }

    private static Typeface font(android.content.res.AssetManager assets, String path, String axes, Typeface fallback) {
        try {
            Typeface.Builder builder = new Typeface.Builder(assets, path);
            if (axes != null) builder.setFontVariationSettings(axes);
            Typeface face = builder.build();
            return face != null ? face : fallback;
        } catch (RuntimeException broken) {
            return fallback;
        }
    }

    // ------------------------------------------------------------------ motion

    /** Mechanical timing: 140 ms for presses and ticks, 280 ms for things that move, never a spring. */
    static final int FAST = 140, STANDARD = 280;
    static final android.view.animation.Interpolator ENTER = new android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f);
    static final android.view.animation.Interpolator MOVE = new android.view.animation.PathInterpolator(0.4f, 0f, 0.2f, 1f);

    final Context context;
    PulseUi(Context context) {
        this.context = context;
        scheme(context);
    }
    int dp(int size) { return Math.round(size * context.getResources().getDisplayMetrics().density); }
    float dpf(float size) { return size * context.getResources().getDisplayMetrics().density; }

    LinearLayout column() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.VERTICAL);
        return view;
    }

    LinearLayout row() {
        LinearLayout view = new LinearLayout(context);
        view.setOrientation(LinearLayout.HORIZONTAL);
        view.setGravity(Gravity.CENTER_VERTICAL);
        return view;
    }

    /** Uses the same transformed label that Android draws, including the current font scale and tracking. */
    static boolean fitsText(TextView view, int width, int maxLines) {
        int available = width - view.getCompoundPaddingLeft() - view.getCompoundPaddingRight();
        if (available <= 0) return false;
        CharSequence text = view.getText();
        var transform = view.getTransformationMethod();
        if (transform != null) text = transform.getTransformation(text, view);
        if (Layout.getDesiredWidth(text, view.getPaint()) <= available && android.text.TextUtils.indexOf(text, '\n') < 0) return true;
        if (maxLines == 1) return false;

        StaticLayout layout = StaticLayout.Builder.obtain(text, 0, text.length(), view.getPaint(), available)
                .setBreakStrategy(view.getBreakStrategy())
                .setHyphenationFrequency(view.getHyphenationFrequency())
                .build();
        if (layout.getLineCount() > maxLines) return false;
        BreakIterator breaks = BreakIterator.getLineInstance(view.getTextLocale());
        breaks.setText(text.toString());
        for (int line = 0; line < layout.getLineCount(); line++) {
            if (layout.getLineWidth(line) > available || !breaks.isBoundary(layout.getLineEnd(line))) return false;
        }
        return true;
    }

    /** Reflows equal-width cells into rows as their contents grow. The last row shares its full width. */
    final class AdaptiveColumns extends LinearLayout {
        private record Cell(View view, IntPredicate fits) { }
        private final int[] columnOptions;
        private final List<Cell> cells = new ArrayList<>();
        private final int dividerSize;
        private int columns;

        AdaptiveColumns(int[] columnOptions, boolean divided) {
            super(PulseUi.this.context);
            this.columnOptions = columnOptions;
            dividerSize = divided ? dp(1) : 0;
            setOrientation(VERTICAL);
            if (divided) addDividers(this, dp(14));
        }

        void addCell(View cell, IntPredicate fits) {
            cells.add(new Cell(cell, fits));
            columns = 0;
            requestLayout();
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
            int next = columnOptions[columnOptions.length - 1];
            for (int count : columnOptions) {
                if (fitsGrid(width, count)) {
                    next = count;
                    break;
                }
            }
            if (columns != next) {
                columns = next;
                removeAllViews();
                LinearLayout line = null;
                for (int i = 0; i < cells.size(); i++) {
                    if (i % columns == 0) {
                        line = row();
                        line.setBaselineAligned(false);
                        line.setGravity(Gravity.TOP);
                        if (dividerSize > 0) addDividers(line, dp(8));
                        full(this, line);
                    }
                    View cell = cells.get(i).view();
                    if (cell.getParent() instanceof LinearLayout previous) previous.removeView(cell);
                    weight(line, cell);
                }
            }
            super.onMeasure(widthSpec, heightSpec);
        }

        private boolean fitsGrid(int width, int columns) {
            for (int row = 0; row < cells.size(); row += columns) {
                int count = Math.min(columns, cells.size() - row);
                int cellWidth = (width - (count - 1) * dividerSize) / count;
                for (int i = row; i < row + count; i++) {
                    if (!cells.get(i).fits().test(cellWidth)) return false;
                }
            }
            return true;
        }

        private void addDividers(LinearLayout layout, int inset) {
            GradientDrawable divider = new GradientDrawable();
            divider.setColor(HAIRLINE);
            divider.setSize(dividerSize, dividerSize);
            layout.setDividerDrawable(divider);
            layout.setDividerPadding(inset);
            layout.setShowDividers(SHOW_DIVIDER_MIDDLE);
        }
    }

    /** A module: a flat surface, 16 dp corners, no shadow. */
    LinearLayout card(int fill) {
        LinearLayout view = column();
        view.setBackground(shape(fill, 16, fill == BG ? HAIRLINE : Color.TRANSPARENT));
        view.setPadding(dp(18), dp(16), dp(18), dp(16));
        return view;
    }

    GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(dp(radius));
        if (stroke != Color.TRANSPARENT) background.setStroke(dp(1), stroke);
        return background;
    }

    TextView text(String value, int size, int color, boolean strong) {
        TextView text = new TextView(context);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setLineSpacing(dp(2), 1f);
        text.setTypeface(strong ? SANS_MEDIUM : SANS);
        text.setIncludeFontPadding(false);
        return text;
    }

    /** Large sans headline: sheet titles and sub-page titles, set tight. */
    TextView display(String value, int size, int color) {
        TextView text = text(value, size, color, false);
        text.setTypeface(SANS);
        text.setLetterSpacing(-0.02f);
        text.setLineSpacing(0, 1f);
        return text;
    }

    /** Dot-matrix type for the few things that deserve it: page titles, the active profile, hero metrics. */
    TextView dot(String value, int size, int color) {
        TextView text = text(value, size, color, false);
        text.setTypeface(dotTypeface(value));
        text.setLineSpacing(0, 1f);
        return text;
    }

    static Typeface dotTypeface(String value) {
        return value.codePoints().allMatch(codePoint -> switch (Character.UnicodeScript.of(codePoint)) {
            case LATIN, COMMON, INHERITED -> true;
            default -> false;
        }) ? DOT : Typeface.DEFAULT;
    }

    /** Monospaced readout: values, units, technical lines. */
    TextView mono(String value, int size, int color, boolean strong) {
        TextView text = text(value, size, color, false);
        text.setTypeface(strong ? MONO_MEDIUM : MONO);
        text.setLineSpacing(dp(2), 1f);
        return text;
    }

    /** The signature label: small mono capitals with wide tracking. Screen readers get the words in normal case. */
    TextView kicker(String value, int color) {
        TextView text = mono(value, 11, color, true);
        text.setAllCaps(true);
        text.setLetterSpacing(0.16f);
        return text;
    }

    /** Figures: dot matrix from 24 sp up, where the dots stay legible; mono below that. */
    TextView numeral(String value, int size, int color) {
        return size >= 24 ? dot(value, size, color) : mono(value, size, color, true);
    }

    TextView button(String title, int foreground, int background, Runnable click) {
        TextView button = text(title, 15, foreground, true);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(48));
        button.setPadding(dp(18), dp(10), dp(18), dp(10));
        // Surface-coloured buttons are outlined: transparent, with a hairline in the outline tone.
        boolean outlined = background == SURFACE;
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE), shape(outlined ? Color.TRANSPARENT : background, 24,
                outlined ? OUTLINE : Color.TRANSPARENT), null));
        button.setOnClickListener(v -> {
            v.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
            click.run();
        });
        button.setFocusable(true);
        asButton(button);
        press(button);
        return button;
    }

    /** The one main action on a screen: inverted, ink fill with ground-coloured text. */
    TextView primary(String title, Runnable click) { return button(title, ON_INK, INK, click); }

    /** Quiet outlined button for secondary actions. */
    TextView secondary(String title, Runnable click) { return button(title, INK, SURFACE, click); }

    /** A destructive confirmation: the only filled red control. */
    TextView danger(String title, Runnable click) { return button(title, ON_RED, RED, click); }

    /** A pill that can be selected, used for profiles and choices: the chosen one inverts. */
    TextView chip(String title, boolean selected, Runnable click) {
        TextView chip = text(title, 14, selected ? ON_INK : DIM, selected);
        chip.setGravity(Gravity.CENTER);
        chip.setMinHeight(dp(40));
        chip.setPadding(dp(16), dp(8), dp(16), dp(8));
        GradientDrawable fill = shape(selected ? INK : Color.TRANSPARENT, 20, selected ? Color.TRANSPARENT : OUTLINE);
        chip.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE), fill, null));
        chip.setOnClickListener(v -> {
            if (!selected) v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            click.run();
        });
        chip.setSelected(selected);
        asButton(chip);
        press(chip);
        return chip;
    }

    /**
     * A segmented selector like a dial's detent: one hairline track, the chosen segment an inverted pill.
     * Labels are mono capitals; descriptions are what a screen reader says.
     */
    LinearLayout segmented(String[] labels, String[] descriptions, int selected, java.util.function.IntConsumer pick) {
        LinearLayout bar = row();
        GradientDrawable track = shape(Color.TRANSPARENT, 24, OUTLINE);
        // 2 dp inset keeps a 44 dp track inside the 48 dp touch targets of its segments.
        bar.setBackground(new android.graphics.drawable.InsetDrawable(track, 0, dp(2), 0, dp(2)));
        bar.setPadding(dp(4), 0, dp(4), 0);
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            boolean chosen = i == selected;
            TextView segment = mono(labels[i], 12, chosen ? ON_INK : DIM, true);
            segment.setAllCaps(true);
            segment.setLetterSpacing(0.1f);
            segment.setGravity(Gravity.CENTER);
            segment.setMinHeight(dp(48));
            GradientDrawable fill = shape(chosen ? INK : Color.TRANSPARENT, 20, Color.TRANSPARENT);
            segment.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),
                    new android.graphics.drawable.InsetDrawable(fill, 0, dp(6), 0, dp(6)), null));
            segment.setPadding(dp(8), dp(10), dp(8), dp(10));
            segment.setOnClickListener(v -> {
                if (chosen) return;
                v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                pick.accept(index);
            });
            segment.setSelected(chosen);
            segment.setContentDescription(descriptions != null ? descriptions[i] : labels[i]);
            asButton(segment);
            bar.addView(segment, new LinearLayout.LayoutParams(0, -2, 1));
        }
        return bar;
    }

    /** A drawn check mark, the same stroke as the other icons. */
    Drawable check(int color, int size) {
        int px = dp(size);
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Path path = new android.graphics.Path();
            {
                paint.setColor(color);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
                paint.setStrokeWidth(px / 24f * 1.8f);
            }
            @Override public int getIntrinsicWidth() { return px; }
            @Override public int getIntrinsicHeight() { return px; }
            @Override public void draw(Canvas canvas) {
                android.graphics.Rect b = getBounds();
                float u = b.width() / 24f;
                path.reset();
                path.moveTo(b.left + 5 * u, b.top + 12.5f * u);
                path.lineTo(b.left + 10 * u, b.top + 17.5f * u);
                path.lineTo(b.left + 19 * u, b.top + 7 * u);
                canvas.drawPath(path, paint);
            }
            @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
            @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        };
    }

    /** Rows on one flat module, split by a 1 dp line of the ground. */
    LinearLayout group() {
        LinearLayout group = column();
        group.setBackground(shape(SURFACE, 16, Color.TRANSPARENT));
        group.setClipToOutline(true);
        group.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        GradientDrawable divider = new GradientDrawable();
        divider.setColor(BG);
        divider.setSize(1, dp(1));
        group.setDividerDrawable(divider);
        return group;
    }

    /** A tappable row: title, optional detail below and an optional mono value on the right. */
    LinearLayout item(LinearLayout group, String title, String detail, String value, Runnable click) {
        LinearLayout row = row();
        row.setMinimumHeight(dp(detail == null ? 56 : 64));
        row.setPadding(dp(18), dp(12), dp(18), dp(12));
        LinearLayout words = column();
        full(words, text(title, 16, INK, false));
        if (detail != null && !detail.isEmpty()) below(words, text(detail, 13, DIM, false));
        weight(row, words);
        if (value != null && !value.isEmpty()) {
            TextView trailing = mono(value, 13, DIM, false);
            trailing.setGravity(Gravity.END);
            trailing.setMaxWidth(dp(150));
            trailing.setPadding(dp(10), 0, 0, 0);
            row.addView(trailing);
        }
        if (click != null) {
            row.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE), null, shape(SURFACE, 0, Color.TRANSPARENT)));
            row.setOnClickListener(v -> click.run());
            row.setFocusable(true);
            asButton(row);
        }
        row.setContentDescription(title + (detail == null ? "" : ", " + detail) + (value == null ? "" : ", " + value));
        full(group, row);
        return row;
    }

    private static final String UNAVAILABLE = "pulse-unavailable";

    /**
     * Marks a row of {@link #item} or {@link #toggle} as a feature the watch lacks: the title dims, «Not supported» in
     * mono sits under it, a toggle draws in FAINT and cannot move, and a tap runs {@code explain}. The state goes under
     * the title, not in the value column, so a toggle row keeps the width of its text. The row is the one thing a
     * screen reader stops on, read as title, state and detail.
     */
    void unavailable(LinearLayout row, Runnable explain) {
        row.setTag(UNAVAILABLE);
        String title = null, detail = null;
        if (row.getChildAt(0) instanceof LinearLayout words) {
            if (words.getChildAt(0) instanceof TextView heading) {
                heading.setTextColor(DIM);
                title = heading.getText().toString();
            }
            if (words.getChildAt(1) instanceof TextView below) detail = below.getText().toString();
            TextView state = mono(Text.get(R.string.unsupported), 13, DIM, false);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
            params.topMargin = dp(3);
            words.addView(state, 1, params);
        }
        for (int i = 0; i < row.getChildCount(); i++) {
            if (row.getChildAt(i) instanceof Switch toggle) {
                toggle.setEnabled(false);
                toggle.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            }
        }
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE), null, shape(SURFACE, 0, Color.TRANSPARENT)));
        row.setOnClickListener(v -> explain.run());
        row.setFocusable(true);
        row.setContentDescription(title + ", " + Text.get(R.string.unsupported_lower) + (detail == null ? "" : ". " + detail));
    }

    /** Moves the rows marked by {@link #unavailable} to the end of their group, after the ones that work. */
    void sinkUnavailable(LinearLayout group) {
        java.util.List<View> dead = new java.util.ArrayList<>();
        for (int i = 0; i < group.getChildCount(); i++) {
            if (UNAVAILABLE.equals(group.getChildAt(i).getTag())) dead.add(group.getChildAt(i));
        }
        for (View row : dead) {
            group.removeView(row);
            group.addView(row);
        }
    }

    Switch toggle(LinearLayout group, String title, String detail, boolean on, java.util.function.Consumer<Boolean> change) {
        LinearLayout row = row();
        row.setMinimumHeight(dp(60));
        row.setPadding(dp(18), dp(12), dp(16), dp(12));
        LinearLayout words = column();
        full(words, text(title, 16, INK, false));
        if (detail != null) below(words, text(detail, 13, DIM, false));
        weight(row, words);
        Switch toggle = new Switch(context);
        toggle.setChecked(on);
        toggle.setContentDescription(title);
        materialSwitch(toggle);
        toggle.setOnCheckedChangeListener((b, value) -> {
            b.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            change.accept(value);
        });
        row.addView(toggle);
        row.setOnClickListener(v -> toggle.toggle());
        full(group, row);
        return toggle;
    }

    /**
     * The instrument switch: on is an inverted ink track with a ground-coloured knob; off is a hairline track with a
     * dim knob. The knob keeps one size, like a physical slider.
     */
    void materialSwitch(Switch toggle) {
        android.graphics.drawable.StateListDrawable thumb = new android.graphics.drawable.StateListDrawable();
        // Disabled first: a state list takes the first match. FAINT is the system's mark for what cannot be used.
        thumb.addState(new int[]{-android.R.attr.state_enabled}, knob(FAINT, 20, 4, 6));
        thumb.addState(new int[]{android.R.attr.state_checked}, knob(ON_INK, 20, 4, 6));
        thumb.addState(new int[]{}, knob(DIM, 20, 4, 6));
        android.graphics.drawable.StateListDrawable track = new android.graphics.drawable.StateListDrawable();
        GradientDrawable on = shape(INK, 16, Color.TRANSPARENT);
        on.setSize(dp(52), dp(32));
        GradientDrawable off = shape(Color.TRANSPARENT, 16, Color.TRANSPARENT);
        off.setStroke(dp(1), OUTLINE);
        off.setSize(dp(52), dp(32));
        GradientDrawable locked = shape(Color.TRANSPARENT, 16, Color.TRANSPARENT);
        locked.setStroke(dp(1), FAINT);
        locked.setSize(dp(52), dp(32));
        track.addState(new int[]{-android.R.attr.state_enabled}, locked);
        track.addState(new int[]{android.R.attr.state_checked}, on);
        track.addState(new int[]{}, off);
        track.setEnterFadeDuration(FAST);
        toggle.setThumbDrawable(thumb);
        toggle.setTrackDrawable(track);
        toggle.setThumbTintList(null);
        toggle.setTrackTintList(null);
        toggle.setSwitchMinWidth(dp(52));
        toggle.setShowText(false);
        toggle.setText("");
    }

    private Drawable knob(int color, int size, int insetX, int insetY) {
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(color);
        dot.setSize(dp(size), dp(size));
        // A LayerDrawable, not an InsetDrawable: Switch subtracts a drawable's padding from the thumb width,
        // and an InsetDrawable reports its insets as padding, which pushed the thumb past the track's end.
        android.graphics.drawable.LayerDrawable layer = new android.graphics.drawable.LayerDrawable(new Drawable[]{dot});
        layer.setLayerInset(0, dp(insetX), dp(insetY), dp(insetX), dp(insetY));
        return layer;
    }

    /** Section label between groups: a mono kicker, like the engraving on a case back. */
    void section(LinearLayout parent, String title) {
        gap(parent, 28);
        TextView heading = kicker(title, DIM);
        heading.setPadding(dp(4), 0, 0, 0);
        heading.setAccessibilityHeading(true);
        heading.setContentDescription(title);
        full(parent, heading);
        gap(parent, 10);
    }

    // ------------------------------------------------------------------ instruments

    /** A light-emitting status dot: lit, hollow, blinking in steps, or red for a fault. */
    enum Led { ON, OFF, BLINK, FAULT }

    Drawable led(Led state, int sizeDp) {
        int px = dp(sizeDp);
        float stroke = dpf(1.25f);
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final long start = android.os.SystemClock.uptimeMillis();
            @Override public int getIntrinsicWidth() { return px; }
            @Override public int getIntrinsicHeight() { return px; }
            @Override public void draw(Canvas canvas) {
                android.graphics.Rect b = getBounds();
                float r = Math.min(b.width(), b.height()) / 2f;
                paint.setStyle(Paint.Style.FILL);
                switch (state) {
                    case ON -> paint.setColor(INK);
                    case FAULT -> paint.setColor(RED);
                    case BLINK -> {
                        // Stepped, not breathing: an LED switching on and off twice a second.
                        boolean lit = ((android.os.SystemClock.uptimeMillis() - start) / 500) % 2 == 0;
                        paint.setColor(lit ? INK : FAINT);
                        scheduleSelf(this::invalidateSelf, android.os.SystemClock.uptimeMillis() + 500);
                    }
                    case OFF -> {
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(stroke);
                        paint.setColor(DIM);
                        r -= stroke / 2f;
                    }
                }
                canvas.drawCircle(b.exactCenterX(), b.exactCenterY(), r, paint);
            }
            @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
            @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        };
    }

    /**
     * A segmented meter, like the cells of a battery gauge: {@code count} cells, lit up to {@code level} (0–100), red when
     * the level is at or below {@code low}. An unknown level (-1) shows every cell unlit.
     */
    static final class Meter extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int count;
        private final int low;
        private int level = -1;
        private boolean bars;

        Meter(Context context, int count, int low) {
            super(context);
            this.count = count;
            this.low = low;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        /** Draws rising bars, like a signal-strength indicator, instead of equal cells. */
        Meter rising() { bars = true; return this; }

        void setLevel(int value) {
            int next = value < 0 ? -1 : Math.max(0, Math.min(100, value));
            if (next == level) return;
            level = next;
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            float density = getResources().getDisplayMetrics().density;
            float gap = 2 * density;
            float width = (getWidth() - gap * (count - 1)) / count;
            int lit = level < 0 ? 0 : Math.round(level / 100f * count);
            if (level > 0 && lit == 0) lit = 1;
            boolean warn = level >= 0 && level <= low;
            for (int i = 0; i < count; i++) {
                float left = i * (width + gap);
                float top = bars ? getHeight() * (1 - (i + 1f) / count) : 0;
                paint.setColor(i < lit ? warn ? RED : INK : SURFACE_HIGH);
                canvas.drawRoundRect(left, top, left + width, getHeight(), density, density, paint);
            }
        }
    }

    /** A faint dot grid, 12 dp apart: the substrate behind the watch and other instruments. */
    Drawable dotGrid(int fill, int radius, int stroke) {
        GradientDrawable base = shape(fill, radius, stroke);
        float pitch = dpf(12);
        float dot = dpf(0.9f);
        int color = alpha(INK, night ? 0.11f : 0.12f);
        Drawable dots = new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            @Override public void draw(Canvas canvas) {
                android.graphics.Rect b = getBounds();
                paint.setColor(color);
                float startX = b.left + ((b.width() % pitch) + pitch) / 2f;
                float startY = b.top + ((b.height() % pitch) + pitch) / 2f;
                for (float y = startY; y < b.bottom; y += pitch) {
                    for (float x = startX; x < b.right; x += pitch) canvas.drawCircle(x, y, dot, paint);
                }
            }
            @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
            @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        };
        return new android.graphics.drawable.LayerDrawable(new Drawable[]{base, dots});
    }

    /** A vertical hairline between modules in a row. */
    View rule() {
        View line = new View(context);
        line.setBackgroundColor(HAIRLINE);
        return line;
    }

    // ------------------------------------------------------------------ sheets

    /** A dialog that rises from the bottom edge, for choosing and configuring. Solid, never frosted. */
    Dialog sheet(LinearLayout body) {
        Dialog dialog = new Dialog(context, R.style.PulseSheet);
        body.setPadding(dp(20), dp(6), dp(20), dp(24));
        ScrollView scroll = new ScrollView(context);
        scroll.addView(body);
        SheetFrame frame = new SheetFrame(context, scroll, () -> {
            // The sheet has already slid away under the finger; skip the window's own exit slide.
            Window gone = dialog.getWindow();
            if (gone != null) gone.setWindowAnimations(0);
            dialog.dismiss();
        });
        View handle = new View(context);
        handle.setBackground(shape(OUTLINE, 2, Color.TRANSPARENT));
        LinearLayout.LayoutParams handleSize = new LinearLayout.LayoutParams(dp(28), dp(3));
        handleSize.gravity = Gravity.CENTER_HORIZONTAL;
        handleSize.topMargin = dp(10);
        handleSize.bottomMargin = dp(10);
        frame.addView(handle, handleSize);
        frame.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
        GradientDrawable top = new GradientDrawable();
        // The sheet sits on the module tone with a hairline edge, so it reads against a dimmed black screen too.
        top.setColor(night ? SURFACE : BG);
        float r = dp(24);
        top.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        top.setStroke(dp(1), HAIRLINE);
        frame.setBackground(top);
        dialog.setContentView(frame);
        Window window = dialog.getWindow();
        // Edge to edge: the sheet runs behind the gesture bar and pads its content by the insets instead.
        int padBottom = body.getPaddingBottom();
        frame.setOnApplyWindowInsetsListener((v, insets) -> {
            int bottom = Math.max(insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom,
                    insets.getInsets(android.view.WindowInsets.Type.ime()).bottom);
            body.setPadding(body.getPaddingLeft(), body.getPaddingTop(), body.getPaddingRight(), padBottom + bottom);
            return android.view.WindowInsets.CONSUMED;
        });
        if (window != null) {
            window.setDecorFitsSystemWindows(false);
            // Dialog windows are fitted inside the system bars by default; let this one reach the bottom edge.
            WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.setFitInsetsTypes(0);
            attributes.setFitInsetsSides(0);
            window.setAttributes(attributes);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.setNavigationBarContrastEnforced(false);
            var bars = window.getInsetsController();
            if (bars != null) bars.setSystemBarsAppearance(night ? 0 : android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,
                    android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            window.setGravity(Gravity.BOTTOM);
            window.setWindowAnimations(android.R.style.Animation_InputMethod);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(night ? 0.7f : 0.45f);
            window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            int maxHeight = (int) (context.getResources().getDisplayMetrics().heightPixels * 0.9f);
            frame.addOnLayoutChangeListener((v, l, t, rr, b, ol, ot, or, ob) -> {
                if (v.getHeight() > maxHeight) window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, maxHeight);
            });
        }
        return dialog;
    }

    /**
     * The sheet's frame: dragging down from the handle, or from the content while it is scrolled to the top,
     * pulls the sheet with the finger; let go far enough or fast enough and it closes, otherwise it settles back.
     */
    private static final class SheetFrame extends LinearLayout {
        private final ScrollView scroll;
        private final Runnable close;
        private final int slop;
        private final float fling;
        private float startX, startY;
        private boolean dragging;
        private android.view.VelocityTracker velocity;

        SheetFrame(Context context, ScrollView scroll, Runnable close) {
            super(context);
            this.scroll = scroll;
            this.close = close;
            setOrientation(VERTICAL);
            android.view.ViewConfiguration config = android.view.ViewConfiguration.get(context);
            slop = config.getScaledTouchSlop();
            fling = 900 * context.getResources().getDisplayMetrics().density;
        }

        @Override public boolean onInterceptTouchEvent(android.view.MotionEvent event) {
            track(event);
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN -> {
                    startX = event.getRawX();
                    startY = event.getRawY();
                    dragging = false;
                }
                case android.view.MotionEvent.ACTION_MOVE -> {
                    float dy = event.getRawY() - startY;
                    float dx = event.getRawX() - startX;
                    if (!dragging && dy > slop && dy > Math.abs(dx) * 1.5f && !scroll.canScrollVertically(-1)) {
                        dragging = true;
                        startY = event.getRawY();
                        getParent().requestDisallowInterceptTouchEvent(true);
                    }
                }
                default -> { }
            }
            return dragging;
        }

        @Override public boolean onTouchEvent(android.view.MotionEvent event) {
            track(event);
            switch (event.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN -> {
                    // A touch on the handle or the frame's own padding can start a drag too.
                    startX = event.getRawX();
                    startY = event.getRawY();
                    dragging = false;
                    return true;
                }
                case android.view.MotionEvent.ACTION_MOVE -> {
                    float dy = event.getRawY() - startY;
                    if (!dragging && dy > slop) {
                        dragging = true;
                        startY = event.getRawY();
                        dy = 0;
                    }
                    if (dragging) setTranslationY(Math.max(0, dy));
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> {
                    if (dragging) settle(event.getActionMasked() == android.view.MotionEvent.ACTION_UP);
                    dragging = false;
                    if (velocity != null) {
                        velocity.recycle();
                        velocity = null;
                    }
                    return true;
                }
                default -> {
                    return true;
                }
            }
        }

        private void track(android.view.MotionEvent event) {
            if (velocity == null) velocity = android.view.VelocityTracker.obtain();
            android.view.MotionEvent copy = android.view.MotionEvent.obtain(event);
            copy.offsetLocation(0, getTranslationY());
            velocity.addMovement(copy);
            copy.recycle();
        }

        private void settle(boolean released) {
            float speed = 0;
            if (velocity != null) {
                velocity.computeCurrentVelocity(1000);
                speed = velocity.getYVelocity();
            }
            boolean away = released && (getTranslationY() > getHeight() * 0.3f || speed > fling);
            android.view.animation.Interpolator ease = new android.view.animation.DecelerateInterpolator(2f);
            if (away) {
                animate().translationY(getHeight()).setDuration(180).setInterpolator(ease).withEndAction(close).start();
            } else {
                animate().translationY(0).setDuration(220).setInterpolator(ease).start();
            }
        }
    }

    /**
     * A short confirmation in whichever window {@code anchor} sits in (a sheet or a full-screen dialog), above its
     * gesture bar. The activity's own snackbar would stay hidden under a dialog. Inverted ink, no shadow.
     */
    void snack(View anchor, String message) {
        if (!(anchor.getRootView() instanceof android.widget.FrameLayout frame)) return;
        View old = frame.findViewWithTag("pulse-snack");
        if (old != null) frame.removeView(old);
        TextView bar = text(message, 14, ON_INK, false);
        bar.setTag("pulse-snack");
        bar.setMinHeight(dp(48));
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(18), dp(12), dp(18), dp(12));
        bar.setBackground(shape(INK, 24, Color.TRANSPARENT));
        bar.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        android.widget.FrameLayout.LayoutParams size = new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        size.leftMargin = size.rightMargin = dp(12);
        android.view.WindowInsets insets = frame.getRootWindowInsets();
        int bottom = insets == null ? 0 : insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom;
        size.bottomMargin = bottom + dp(12);
        bar.setAlpha(0f);
        bar.setTranslationY(dp(6));
        frame.addView(bar, size);
        bar.animate().alpha(1f).translationY(0).setDuration(STANDARD).setInterpolator(ENTER).start();
        bar.postDelayed(() -> bar.animate().alpha(0f).setDuration(FAST).setInterpolator(MOVE)
                .withEndAction(() -> frame.removeView(bar)).start(), 3500);
    }

    /** Chips in two columns; the chosen value inverts. {@code value[0]} holds the choice. */
    LinearLayout chipGrid(String[] values, String[] labels, String[] value, Runnable onChange) {
        LinearLayout wrap = column();
        Runnable[] redraw = new Runnable[1];
        redraw[0] = () -> {
            wrap.removeAllViews();
            LinearLayout line = null;
            for (int i = 0; i < values.length; i++) {
                if (i % 2 == 0) {
                    line = row();
                    full(wrap, line);
                    gap(wrap, 8);
                }
                String option = values[i];
                TextView chip = chip(labels[i], option.equals(value[0]), () -> {
                    value[0] = option;
                    if (onChange != null) onChange.run();
                    redraw[0].run();
                });
                weight(line, chip);
                if (i % 2 == 0) space(line, 8);
            }
            if (values.length % 2 == 1 && line != null) weight(line, new View(context));
        };
        redraw[0].run();
        return wrap;
    }

    /**
     * Two buttons side by side at one height, even when a larger font wraps one label. Match-parent heights
     * collapse inside a ScrollView, so the shorter one takes the taller one's height after layout.
     */
    LinearLayout pair(TextView first, TextView second) {
        LinearLayout row = row();
        row.setGravity(Gravity.TOP);
        weight(row, first);
        space(row, 8);
        weight(row, second);
        row.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int tall = Math.max(first.getHeight(), second.getHeight());
            if (first.getHeight() == tall && second.getHeight() == tall) return;
            first.setMinHeight(tall);
            second.setMinHeight(tall);
            v.post(v::requestLayout);
        });
        return row;
    }

    void gap(LinearLayout column, int height) { column.addView(new View(context), new LinearLayout.LayoutParams(1, dp(height))); }
    void full(LinearLayout column, View child) { column.addView(child, new LinearLayout.LayoutParams(-1, -2)); }
    void weight(LinearLayout row, View child) { row.addView(child, new LinearLayout.LayoutParams(0, -2, 1)); }
    void space(LinearLayout row, int width) { row.addView(new View(context), new LinearLayout.LayoutParams(dp(width), 1)); }

    private void below(LinearLayout words, TextView detail) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(3);
        words.addView(detail, params);
    }

    /** Announced to screen readers as a button. */
    static void asButton(View view) {
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
    }

    /** Pressed like a physical key: a 0.97 scale in 140 ms, back on release. */
    static void press(View view) {
        StateListAnimator states = new StateListAnimator();
        states.addState(new int[]{android.R.attr.state_pressed}, scale(0.97f));
        states.addState(new int[]{}, scale(1f));
        view.setStateListAnimator(states);
    }

    private static ObjectAnimator scale(float to) {
        ObjectAnimator animator = ObjectAnimator.ofPropertyValuesHolder((Object) null,
                PropertyValuesHolder.ofFloat(View.SCALE_X, to), PropertyValuesHolder.ofFloat(View.SCALE_Y, to));
        animator.setDuration(FAST);
        animator.setInterpolator(MOVE);
        return animator;
    }
}
