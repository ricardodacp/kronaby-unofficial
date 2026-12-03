package pt.ricardo.pulsowatch;

import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** Design tokens and the small set of components every screen is built from. */
final class PulseUi {
    // Material You: every colour comes from the wallpaper through the system tonal palettes.
    // The old names stay as roles so every screen follows the scheme:
    //   FOG = surface (the ground)          SURFACE = surface container (cards, groups, bars)
    //   NAVY = primary container            ON_NAVY / ON_NAVY_MUTED = text on it
    //   BRASS = primary (marks, switches)   BRASS_PALE = secondary container (pills, indicator)
    //   INK / SLATE = on-surface / on-surface-variant   STEEL = outline variant
    // Not final: PulseUi picks the scheme before a screen is built.
    static int NAVY, NAVY_SOFT, BRASS, BRASS_PALE, STEEL, FOG, SURFACE, INK, SLATE, ON_NAVY, ON_NAVY_MUTED, SIGNAL, ALERT;
    /** Text and icons in the accent colour on the ground, a card or a pill. */
    static int ACCENT;
    /** The one filled button per screen, and the text on it. */
    static int PRIMARY, ON_PRIMARY;
    /** A raised surface inside a card or sheet, such as a track or an outlined control's fill. */
    static int SURFACE_HIGH;
    /** Borders of outlined buttons, chips and the off switch. */
    static int OUTLINE;
    static int RIPPLE;
    static boolean night;

    // Older names still used by the settings dialogs.
    static int PAPER, WHITE, MUTED, GREEN, LINE, LIME, TINT, PALE;

    static void scheme(Context context) {
        night = (context.getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        android.content.res.Resources r = context.getResources();
        java.util.function.IntUnaryOperator a1 = tone -> r.getColor(accent1(tone), null);
        java.util.function.IntUnaryOperator a2 = tone -> r.getColor(accent2(tone), null);
        java.util.function.IntUnaryOperator n1 = tone -> r.getColor(neutral1(tone), null);
        java.util.function.IntUnaryOperator n2 = tone -> r.getColor(neutral2(tone), null);
        if (night) {
            FOG = n1.applyAsInt(900);
            SURFACE = blend(n1.applyAsInt(900), n2.applyAsInt(800), 0.55f);
            SURFACE_HIGH = n2.applyAsInt(800);
            INK = n1.applyAsInt(100);
            SLATE = n2.applyAsInt(200);
            STEEL = n2.applyAsInt(700);
            PRIMARY = a1.applyAsInt(200);
            ON_PRIMARY = a1.applyAsInt(800);
            NAVY = a1.applyAsInt(700);
            ON_NAVY = a1.applyAsInt(100);
            ON_NAVY_MUTED = blend(a1.applyAsInt(100), a1.applyAsInt(700), 0.3f);
            NAVY_SOFT = a1.applyAsInt(600);
            BRASS_PALE = a2.applyAsInt(700);
            ALERT = Color.rgb(242, 184, 181);
            SIGNAL = Color.rgb(130, 212, 168);
            RIPPLE = 0x29FFFFFF;
        } else {
            FOG = n1.applyAsInt(10);
            SURFACE = blend(n1.applyAsInt(10), n2.applyAsInt(100), 0.55f);
            SURFACE_HIGH = n2.applyAsInt(100);
            INK = n1.applyAsInt(900);
            SLATE = n2.applyAsInt(700);
            STEEL = n2.applyAsInt(200);
            PRIMARY = a1.applyAsInt(600);
            ON_PRIMARY = a1.applyAsInt(0);
            NAVY = a1.applyAsInt(100);
            ON_NAVY = a1.applyAsInt(900);
            ON_NAVY_MUTED = blend(a1.applyAsInt(900), a1.applyAsInt(100), 0.3f);
            NAVY_SOFT = a1.applyAsInt(200);
            BRASS_PALE = a2.applyAsInt(100);
            ALERT = Color.rgb(179, 38, 30);
            SIGNAL = Color.rgb(32, 110, 74);
            RIPPLE = 0x1F000000;
        }
        BRASS = PRIMARY;
        ACCENT = PRIMARY;
        OUTLINE = blend(STEEL, SLATE, 0.45f);
        PAPER = FOG;
        WHITE = SURFACE;
        MUTED = SLATE;
        GREEN = ACCENT;
        LINE = STEEL;
        LIME = BRASS_PALE;
        TINT = FOG;
        PALE = BRASS_PALE;
    }

    private static int accent1(int tone) {
        return switch (tone) {
            case 0 -> android.R.color.system_accent1_0; case 100 -> android.R.color.system_accent1_100;
            case 200 -> android.R.color.system_accent1_200; case 600 -> android.R.color.system_accent1_600;
            case 700 -> android.R.color.system_accent1_700; case 800 -> android.R.color.system_accent1_800;
            default -> android.R.color.system_accent1_900;
        };
    }

    private static int accent2(int tone) {
        return tone == 100 ? android.R.color.system_accent2_100 : android.R.color.system_accent2_700;
    }

    private static int neutral1(int tone) {
        return switch (tone) {
            case 10 -> android.R.color.system_neutral1_10; case 100 -> android.R.color.system_neutral1_100;
            default -> android.R.color.system_neutral1_900;
        };
    }

    private static int neutral2(int tone) {
        return switch (tone) {
            case 100 -> android.R.color.system_neutral2_100; case 200 -> android.R.color.system_neutral2_200;
            case 700 -> android.R.color.system_neutral2_700; default -> android.R.color.system_neutral2_800;
        };
    }

    static int blend(int from, int to, float amount) {
        return Color.rgb(Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * amount),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * amount),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * amount));
    }

    // Google Sans on Pixel phones, Roboto elsewhere: the same voice as the system's own apps.
    static final Typeface LIGHT = Typeface.create("google-sans", Typeface.NORMAL);
    static final Typeface REGULAR = Typeface.create("google-sans-text", Typeface.NORMAL);
    static final Typeface MEDIUM = Typeface.create(Typeface.create("google-sans-text", Typeface.NORMAL), 500, false);
    static final Typeface NUMERAL = Typeface.create("google-sans", Typeface.NORMAL);

    final Context context;
    PulseUi(Context context) {
        this.context = context;
        scheme(context);
    }
    int dp(int size) { return Math.round(size * context.getResources().getDisplayMetrics().density); }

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

    LinearLayout card(int fill) {
        LinearLayout view = column();
        view.setBackground(shape(fill, 28, Color.TRANSPARENT));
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
        text.setTypeface(strong ? MEDIUM : REGULAR);
        return text;
    }

    /** Large thin headline, like the indices of a dial. */
    TextView display(String value, int size, int color) {
        TextView text = text(value, size, color, false);
        text.setTypeface(LIGHT);
        text.setLineSpacing(0, 1f);
        return text;
    }

    TextView numeral(String value, int size, int color) {
        TextView text = text(value, size, color, false);
        text.setTypeface(NUMERAL);
        return text;
    }

    TextView button(String title, int foreground, int background, Runnable click) {
        TextView button = text(title, 15, foreground, true);
        button.setGravity(Gravity.CENTER);
        button.setMinHeight(dp(48));
        button.setPadding(dp(16), dp(10), dp(16), dp(10));
        // Surface-coloured buttons are Material outlined buttons: transparent, with an outline.
        boolean outlined = background == SURFACE;
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE), shape(outlined ? Color.TRANSPARENT : background, 24,
                outlined ? OUTLINE : Color.TRANSPARENT), null));
        button.setOnClickListener(v -> click.run());
        button.setFocusable(true);
        asButton(button);
        return button;
    }

    /** Filled button for the one main action on a screen. */
    TextView primary(String title, Runnable click) { return button(title, ON_PRIMARY, PRIMARY, click); }

    /** Quiet outlined button for secondary actions. */
    TextView secondary(String title, Runnable click) { return button(title, ACCENT, SURFACE, click); }

    /** A pill that can be selected, used for profiles and choices. */
    TextView chip(String title, boolean selected, Runnable click) {
        TextView chip = text(title, 14, selected ? INK : SLATE, selected);
        chip.setGravity(Gravity.CENTER);
        chip.setMinHeight(dp(40));
        chip.setPadding(dp(16), dp(8), dp(16), dp(8));
        GradientDrawable fill = shape(selected ? BRASS_PALE : Color.TRANSPARENT, 20, selected ? Color.TRANSPARENT : OUTLINE);
        chip.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE), fill, null));
        chip.setOnClickListener(v -> click.run());
        chip.setSelected(selected);
        asButton(chip);
        return chip;
    }

    /** Material 3 connected segmented buttons: one outlined bar, the chosen segment filled and ticked. */
    LinearLayout segmented(String[] labels, String[] descriptions, int selected, java.util.function.IntConsumer pick) {
        LinearLayout bar = row();
        for (int i = 0; i < labels.length; i++) {
            int index = i;
            boolean chosen = i == selected;
            TextView segment = text(labels[i], 14, chosen ? INK : SLATE, chosen);
            segment.setGravity(Gravity.CENTER);
            segment.setMinHeight(dp(48));
            segment.setMaxLines(1);
            segment.setPadding(dp(8), 0, dp(8), 0);
            if (chosen) {
                segment.setCompoundDrawablesRelativeWithIntrinsicBounds(check(INK, 18), null, null, null);
                segment.setCompoundDrawablePadding(dp(6));
            }
            float r = dp(24);
            float left = i == 0 ? r : 0;
            float right = i == labels.length - 1 ? r : 0;
            GradientDrawable fill = new GradientDrawable();
            fill.setColor(chosen ? BRASS_PALE : Color.TRANSPARENT);
            fill.setCornerRadii(new float[]{left, left, right, right, right, right, left, left});
            fill.setStroke(dp(1), OUTLINE);
            // A 4 dp inset top and bottom keeps a 40 dp bar inside a 48 dp touch target.
            segment.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),
                    new android.graphics.drawable.InsetDrawable(fill, 0, dp(4), 0, dp(4)), null));
            segment.setPadding(dp(8), 0, dp(8), 0);
            segment.setOnClickListener(v -> { if (!chosen) pick.accept(index); });
            segment.setSelected(chosen);
            segment.setContentDescription(descriptions != null ? descriptions[i] : labels[i]);
            asButton(segment);
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -2, 1);
            if (i > 0) size.leftMargin = -dp(1);
            bar.addView(segment, size);
        }
        return bar;
    }

    /** A drawn check mark, the same stroke as the other icons. */
    android.graphics.drawable.Drawable check(int color, int size) {
        int px = dp(size);
        return new android.graphics.drawable.Drawable() {
            private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
            private final android.graphics.Path path = new android.graphics.Path();
            {
                paint.setColor(color);
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
                paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
                paint.setStrokeWidth(px / 24f * 2f);
            }
            @Override public int getIntrinsicWidth() { return px; }
            @Override public int getIntrinsicHeight() { return px; }
            @Override public void draw(android.graphics.Canvas canvas) {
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

    /** Rows on one rounded surface, split by a thin gap of the ground, like the system settings. */
    LinearLayout group() {
        LinearLayout group = column();
        group.setBackground(shape(SURFACE, 24, Color.TRANSPARENT));
        group.setClipToOutline(true);
        group.setShowDividers(LinearLayout.SHOW_DIVIDER_MIDDLE);
        GradientDrawable divider = new GradientDrawable();
        divider.setColor(FOG);
        divider.setSize(1, dp(2));
        group.setDividerDrawable(divider);
        return group;
    }

    /** A tappable row: title, optional detail below and an optional value on the right. */
    LinearLayout item(LinearLayout group, String title, String detail, String value, Runnable click) {
        LinearLayout row = row();
        row.setMinimumHeight(dp(detail == null ? 56 : 64));
        row.setPadding(dp(20), dp(12), dp(20), dp(12));
        LinearLayout words = column();
        full(words, text(title, 16, INK, false));
        if (detail != null && !detail.isEmpty()) below(words, text(detail, 13, SLATE, false));
        weight(row, words);
        if (value != null && !value.isEmpty()) {
            TextView trailing = text(value, 14, SLATE, false);
            trailing.setGravity(Gravity.END);
            trailing.setMaxWidth(dp(150));
            trailing.setPadding(dp(8), 0, 0, 0);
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

    Switch toggle(LinearLayout group, String title, String detail, boolean on, java.util.function.Consumer<Boolean> change) {
        LinearLayout row = row();
        row.setMinimumHeight(dp(60));
        row.setPadding(dp(20), dp(12), dp(18), dp(12));
        LinearLayout words = column();
        full(words, text(title, 16, INK, false));
        if (detail != null) below(words, text(detail, 13, SLATE, false));
        weight(row, words);
        Switch toggle = new Switch(context);
        toggle.setChecked(on);
        toggle.setContentDescription(title);
        materialSwitch(toggle);
        toggle.setOnCheckedChangeListener((b, value) -> change.accept(value));
        row.addView(toggle);
        row.setOnClickListener(v -> toggle.toggle());
        full(group, row);
        return toggle;
    }

    /** Material 3 switch: a pill track, a small outlined thumb when off, a large filled one when on. */
    void materialSwitch(Switch toggle) {
        android.graphics.drawable.StateListDrawable thumb = new android.graphics.drawable.StateListDrawable();
        thumb.addState(new int[]{android.R.attr.state_checked}, dot(ON_PRIMARY, 24, 1, 4));
        thumb.addState(new int[]{}, dot(OUTLINE, 16, 5, 8));
        android.graphics.drawable.StateListDrawable track = new android.graphics.drawable.StateListDrawable();
        GradientDrawable on = shape(PRIMARY, 16, Color.TRANSPARENT);
        on.setSize(dp(52), dp(32));
        GradientDrawable off = shape(SURFACE_HIGH, 16, Color.TRANSPARENT);
        off.setStroke(dp(2), OUTLINE);
        off.setSize(dp(52), dp(32));
        track.addState(new int[]{android.R.attr.state_checked}, on);
        track.addState(new int[]{}, off);
        toggle.setThumbDrawable(thumb);
        toggle.setTrackDrawable(track);
        toggle.setThumbTintList(null);
        toggle.setTrackTintList(null);
        toggle.setSwitchMinWidth(dp(52));
        toggle.setShowText(false);
        toggle.setText("");
    }

    private android.graphics.drawable.Drawable dot(int color, int size, int insetX, int insetY) {
        GradientDrawable dot = new GradientDrawable();
        dot.setShape(GradientDrawable.OVAL);
        dot.setColor(color);
        dot.setSize(dp(size), dp(size));
        // A LayerDrawable, not an InsetDrawable: Switch subtracts a drawable's padding from the thumb width,
        // and an InsetDrawable reports its insets as padding, which pushed the thumb past the track's end.
        android.graphics.drawable.LayerDrawable layer = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{dot});
        layer.setLayerInset(0, dp(insetX), dp(insetY), dp(insetX), dp(insetY));
        return layer;
    }

    /** Section title between groups, in the accent colour like the system settings. */
    void section(LinearLayout parent, String title) {
        gap(parent, 26);
        TextView heading = text(title, 14, ACCENT, true);
        heading.setPadding(dp(4), 0, 0, 0);
        heading.setAccessibilityHeading(true);
        full(parent, heading);
        gap(parent, 8);
    }

    /** A dialog that rises from the bottom edge, for choosing and configuring. */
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
        handle.setBackground(shape(blend(FOG, SLATE, 0.4f), 3, Color.TRANSPARENT));
        LinearLayout.LayoutParams handleSize = new LinearLayout.LayoutParams(dp(32), dp(4));
        handleSize.gravity = Gravity.CENTER_HORIZONTAL;
        handleSize.topMargin = dp(10);
        handleSize.bottomMargin = dp(8);
        frame.addView(handle, handleSize);
        frame.addView(scroll, new LinearLayout.LayoutParams(-1, -2));
        GradientDrawable top = new GradientDrawable();
        // Surface container low: a step above the page, a step below the groups it holds.
        top.setColor(blend(FOG, SURFACE, 0.5f));
        float r = dp(28);
        top.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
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
            window.setDimAmount(0.4f);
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
     * A Material snackbar in whichever window {@code anchor} sits in (a sheet or a full-screen dialog), above its
     * gesture bar. The activity's own snackbar would stay hidden under a dialog.
     */
    void snack(View anchor, String message) {
        if (!(anchor.getRootView() instanceof android.widget.FrameLayout frame)) return;
        View old = frame.findViewWithTag("pulse-snack");
        if (old != null) frame.removeView(old);
        TextView bar = text(message, 14, FOG, false);
        bar.setTag("pulse-snack");
        bar.setMinHeight(dp(48));
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16), dp(12), dp(16), dp(12));
        bar.setBackground(shape(INK, 12, Color.TRANSPARENT));
        bar.setElevation(dp(6));
        bar.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        android.widget.FrameLayout.LayoutParams size = new android.widget.FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        size.leftMargin = size.rightMargin = dp(12);
        android.view.WindowInsets insets = frame.getRootWindowInsets();
        int bottom = insets == null ? 0 : insets.getInsets(android.view.WindowInsets.Type.navigationBars()).bottom;
        size.bottomMargin = bottom + dp(12);
        bar.setAlpha(0f);
        bar.setTranslationY(dp(12));
        frame.addView(bar, size);
        bar.animate().alpha(1f).translationY(0).setDuration(180).setInterpolator(new android.view.animation.DecelerateInterpolator(2f)).start();
        bar.postDelayed(() -> bar.animate().alpha(0f).setDuration(150).withEndAction(() -> frame.removeView(bar)).start(), 3500);
    }

    /** Chips in two columns; the chosen value is brass. {@code value[0]} holds the choice. */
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
        params.topMargin = dp(2);
        words.addView(detail, params);
    }

    private static void asButton(View view) {
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
    }
}
