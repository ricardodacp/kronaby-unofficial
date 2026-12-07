package io.github.ricardodacp.kronabyunofficial;

import android.annotation.SuppressLint;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.window.OnBackInvokedDispatcher;

import java.util.List;
import java.util.function.IntConsumer;
import java.util.function.Supplier;

final class SettingsUi {
    enum Icon { WATCH, VIBRATION, PADEL, AUTOMATION, TOOLS, BACK, NEXT, HOME, BELL, STEPS, WRENCH, CLOSE,
        MUSIC, PHONE_RING, DND, TORCH, CAMERA, HANDS, BATTERY, STOPWATCH, TIMER, DICE, TALLY, SWAP, GLOBE, BROADCAST, LINK, APPS, SLIDES,
        SKIP_NEXT, SKIP_PREVIOUS }

    /** A Material 3 full-screen dialog: close, title and the one filled action on top, the form scrolling below. */
    static final class FullScreen {
        Dialog dialog;
        android.widget.ScrollView scroll;
        LinearLayout body;
        /** A bar fixed at the bottom, empty until something is added. */
        LinearLayout bottom;
        TextView action;
    }

    FullScreen fullScreen(String title, String actionLabel, Runnable close, Runnable action) {
        FullScreen screen = new FullScreen();
        Dialog dialog = new Dialog(ui.context, R.style.PulseSheet) {
            // Android 12 dispatches Back through the legacy method.
            @SuppressLint("GestureBackNavigation")
            @Override public void onBackPressed() { close.run(); }
        };
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            dialog.getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, close::run);
        }
        screen.dialog = dialog;
        LinearLayout frame = ui.column();
        frame.setBackgroundColor(PulseUi.FOG);

        LinearLayout bar = new LinearLayout(ui.context) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int contentWidth = MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight();
                int actionWidth = Math.max(ui.dp(48), contentWidth / 2);
                if (screen.action.getMaxWidth() != actionWidth) screen.action.setMaxWidth(actionWidth);
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBaselineAligned(false);
        bar.setMinimumHeight(ui.dp(64));
        bar.setPaddingRelative(ui.dp(4), ui.dp(8), ui.dp(16), ui.dp(8));
        View closer = icon(Icon.CLOSE, PulseUi.INK, android.graphics.Color.TRANSPARENT);
        closer.setBackground(new RippleDrawable(ColorStateList.valueOf(PulseUi.RIPPLE), null, ui.shape(PulseUi.SURFACE, 24, Color.TRANSPARENT)));
        closer.setOnClickListener(v -> close.run());
        closer.setContentDescription(Text.get(R.string.close));
        closer.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        closer.setFocusable(true);
        bar.addView(closer, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        ui.space(bar, 8);
        TextView heading = ui.display(title, 22, PulseUi.INK);
        heading.setAccessibilityHeading(true);
        ui.weight(bar, heading);
        screen.action = ui.primary(actionLabel, action);
        LinearLayout.LayoutParams actionSize = new LinearLayout.LayoutParams(-2, -2);
        actionSize.setMarginStart(ui.dp(8));
        bar.addView(screen.action, actionSize);
        frame.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        screen.body = ui.column();
        screen.body.setPadding(ui.dp(16), ui.dp(4), ui.dp(16), ui.dp(24));
        screen.scroll = new android.widget.ScrollView(ui.context);
        screen.scroll.addView(screen.body);
        // The bar takes the container tone once the form scrolls under it, as Material's top app bar does.
        // Once the form scrolls under it, the bar gets a hairline floor instead of a tone or a shadow.
        screen.scroll.setOnScrollChangeListener((v, x, y, ox, oy) -> bar.setForeground(y > 0 ? hairlineBelow() : null));
        frame.addView(screen.scroll, new LinearLayout.LayoutParams(-1, 0, 1));

        screen.bottom = ui.column();
        screen.bottom.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(12));
        screen.bottom.setBackground(hairlineAbove());
        screen.bottom.setVisibility(View.GONE);
        frame.addView(screen.bottom, new LinearLayout.LayoutParams(-1, -2));

        android.widget.FrameLayout root = new android.widget.FrameLayout(ui.context);
        root.addView(frame, new android.widget.FrameLayout.LayoutParams(-1, -1));
        dialog.setContentView(root);
        frame.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
            int ime = insets.getInsets(android.view.WindowInsets.Type.ime()).bottom;
            frame.setPadding(bars.left, bars.top, bars.right, 0);
            View last = screen.bottom.getVisibility() == View.VISIBLE ? screen.bottom : screen.scroll;
            last.setPadding(last.getPaddingLeft(), last.getPaddingTop(), last.getPaddingRight(),
                    (last == screen.bottom ? ui.dp(12) : 0) + Math.max(bars.bottom, ime));
            return android.view.WindowInsets.CONSUMED;
        });
        android.view.Window window = dialog.getWindow();
        if (window != null) {
            window.setDecorFitsSystemWindows(false);
            android.view.WindowManager.LayoutParams attributes = window.getAttributes();
            attributes.setFitInsetsTypes(0);
            attributes.setFitInsetsSides(0);
            window.setAttributes(attributes);
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(PulseUi.FOG));
            window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.MATCH_PARENT);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            window.setNavigationBarContrastEnforced(false);
            var controller = window.getInsetsController();
            int light = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            if (controller != null) controller.setSystemBarsAppearance(PulseUi.night ? 0 : light, light);
            window.setWindowAnimations(android.R.style.Animation_InputMethod);
            window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        }
        return screen;
    }

    /** Wraps an icon in a hairline circle: geometric, monochrome, no tonal fill. */
    View ring(View icon) {
        android.graphics.drawable.GradientDrawable circle = new android.graphics.drawable.GradientDrawable();
        circle.setShape(android.graphics.drawable.GradientDrawable.OVAL);
        circle.setStroke(ui.dp(1), PulseUi.OUTLINE);
        icon.setBackground(circle);
        return icon;
    }

    private android.graphics.drawable.Drawable hairlineBelow() {
        android.graphics.drawable.ShapeDrawable line = new android.graphics.drawable.ShapeDrawable();
        line.getPaint().setColor(PulseUi.HAIRLINE);
        android.graphics.drawable.LayerDrawable layer = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{line});
        layer.setLayerGravity(0, Gravity.BOTTOM | Gravity.FILL_HORIZONTAL);
        layer.setLayerHeight(0, ui.dp(1));
        return layer;
    }

    private android.graphics.drawable.Drawable hairlineAbove() {
        android.graphics.drawable.ShapeDrawable line = new android.graphics.drawable.ShapeDrawable();
        line.getPaint().setColor(PulseUi.HAIRLINE);
        android.graphics.drawable.ColorDrawable ground = new android.graphics.drawable.ColorDrawable(PulseUi.BG);
        android.graphics.drawable.LayerDrawable layer = new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{ground, line});
        layer.setLayerGravity(1, Gravity.TOP | Gravity.FILL_HORIZONTAL);
        layer.setLayerHeight(1, ui.dp(1));
        return layer;
    }

    /** Asks before throwing away unsaved changes. */
    void confirmDiscard(String title, Runnable discard) {
        new android.app.AlertDialog.Builder(ui.context).setTitle(title)
                .setNegativeButton(Text.get(R.string.keep_editing), null)
                .setPositiveButton(Text.get(R.string.discard), (d, w) -> discard.run()).show();
    }

    final PulseUi ui;

    SettingsUi(PulseUi ui) { this.ui = ui; }

    void category(LinearLayout parent, Icon icon, String name, String detail, Runnable open) {
        LinearLayout row = ui.row();
        row.setMinimumHeight(ui.dp(70));
        row.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10));
        row.addView(ring(icon(icon, PulseUi.INK, Color.TRANSPARENT)), new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));
        ui.space(row, 12);
        LinearLayout labels = ui.column();
        ui.full(labels, ui.text(name, 16, PulseUi.INK, true));
        ui.full(labels, ui.text(detail, 13, PulseUi.SLATE, false));
        ui.weight(row, labels);
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(PulseUi.RIPPLE), null, ui.shape(PulseUi.SURFACE, 0, Color.TRANSPARENT)));
        row.setOnClickListener(v -> open.run());
        row.setFocusable(true);
        row.setContentDescription(name + ", " + detail);
        ui.full(parent, row);
    }

    /** A row in a picker: a drawn icon in a tonal circle, a name, a short line and, for the current choice, a mark. */
    void iconItem(LinearLayout group, Icon glyph, String name, String detail, boolean current, Runnable open) {
        LinearLayout row = ui.row();
        row.setMinimumHeight(ui.dp(68));
        row.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10));
        View tile = icon(glyph, current ? PulseUi.ON_INK : PulseUi.INK, current ? PulseUi.INK : Color.TRANSPARENT);
        row.addView(current ? tile : ring(tile), new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
        ui.space(row, 16);
        LinearLayout labels = ui.column();
        ui.full(labels, ui.text(name, 16, PulseUi.INK, false));
        ui.full(labels, ui.text(detail, 13, PulseUi.SLATE, false));
        ui.weight(row, labels);
        if (current) {
            TextView mark = ui.kicker(Text.get(R.string.current), PulseUi.INK);
            mark.setPaddingRelative(ui.dp(8), 0, 0, 0);
            row.addView(mark);
        }
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(PulseUi.RIPPLE), null, ui.shape(PulseUi.SURFACE, 0, Color.TRANSPARENT)));
        row.setOnClickListener(v -> open.run());
        row.setFocusable(true);
        row.setContentDescription(name + ", " + detail + (current ? ", " + Text.get(R.string.current_action) : ""));
        ui.full(group, row);
    }

    View back(Runnable action) {
        View back = icon(Icon.BACK, PulseUi.INK, Color.TRANSPARENT);
        back.setMinimumWidth(ui.dp(48));
        back.setMinimumHeight(ui.dp(48));
        back.setBackground(new RippleDrawable(ColorStateList.valueOf(PulseUi.RIPPLE), ui.shape(Color.TRANSPARENT, 24, PulseUi.OUTLINE), null));
        PulseUi.press(back);
        back.setOnClickListener(v -> action.run());
        back.setContentDescription(Text.get(R.string.back_to_settings));
        back.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        back.setFocusable(true);
        return back;
    }

    View icon(Icon glyph, int foreground, int background) {
        return new View(ui.context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();
            {
                setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                setBackground(ui.shape(background, 21, Color.TRANSPARENT));
                paint.setColor(foreground);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.5f);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeJoin(Paint.Join.ROUND);
            }

            @Override protected void onDraw(Canvas c) {
                super.onDraw(c);
                float size = Math.min(ui.dp(23), Math.min(getWidth(), getHeight()));
                c.save();
                c.translate((getWidth() - size) / 2, (getHeight() - size) / 2);
                c.scale(size / 24, size / 24);
                if (getLayoutDirection() == LAYOUT_DIRECTION_RTL && (glyph == Icon.BACK || glyph == Icon.NEXT)) {
                    c.translate(24, 0);
                    c.scale(-1, 1);
                }
                glyph(c, glyph, paint, path);
                c.restore();
            }

        };
    }

    /** Draws an icon in a 24-unit square, in the paint's colour and stroke; callers scale the canvas. */
    static void glyph(Canvas c, Icon glyph, Paint paint, Path path) {
        switch (glyph) {
            case WATCH -> {
                c.drawRoundRect(5, 5, 19, 19, 5, 5, paint);
                line(c, paint, path, 9, 5, 9.5f, 2, 14.5f, 2, 15, 5);
                line(c, paint, path, 9, 19, 9.5f, 22, 14.5f, 22, 15, 19);
                line(c, paint, path, 12, 8, 12, 12, 15, 13);
            }
            case VIBRATION -> {
                c.drawRoundRect(8, 4, 16, 20, 2, 2, paint);
                line(c, paint, path, 5, 7, 3, 10, 5, 13, 3, 16);
                line(c, paint, path, 19, 7, 21, 10, 19, 13, 21, 16);
            }
            case PADEL -> {
                c.save();
                c.rotate(33, 11, 12);
                c.drawRoundRect(6, 2, 16, 14, 4, 4, paint);
                line(c, paint, path, 10, 14, 10, 21, 12, 21, 12, 14);
                c.restore();
                c.drawCircle(19, 16, 2, paint);
            }
            case AUTOMATION -> line(c, paint, path, 13, 2, 5, 13, 11, 13, 10, 22, 19, 10, 13, 10, 13, 2);
            case TOOLS -> {
                // Settings gear: a toothed ring around a hub.
                path.reset();
                for (int i = 0; i < 8; i++) {
                    double mid = Math.toRadians(i * 45 - 90);
                    for (double[] p : new double[][]{{-15, 7.2}, {-9, 9.6}, {9, 9.6}, {15, 7.2}}) {
                        double a = mid + Math.toRadians(p[0]);
                        float x = 12 + (float) (Math.cos(a) * p[1]);
                        float y = 12 + (float) (Math.sin(a) * p[1]);
                        if (i == 0 && p[0] == -15) path.moveTo(x, y); else path.lineTo(x, y);
                    }
                }
                path.close();
                c.drawPath(path, paint);
                c.drawCircle(12, 12, 3, paint);
            }
            case WRENCH -> {
                path.reset();
                path.addArc(11.3f, 4.3f, 19.7f, 12.7f, -15, 300);
                c.drawPath(path, paint);
                line(c, paint, path, 4.5f, 19.5f, 12.5f, 11.5f);
            }
            case HOME -> {
                line(c, paint, path, 3.5f, 11, 12, 3.5f, 20.5f, 11);
                line(c, paint, path, 6, 9, 6, 20, 18, 20, 18, 9);
                line(c, paint, path, 10, 20, 10, 14.5f, 14, 14.5f, 14, 20);
            }
            case BELL -> {
                path.reset();
                path.moveTo(5, 17);
                path.lineTo(6.5f, 15);
                path.lineTo(6.5f, 10.5f);
                path.cubicTo(6.5f, 7, 9, 4.5f, 12, 4.5f);
                path.cubicTo(15, 4.5f, 17.5f, 7, 17.5f, 10.5f);
                path.lineTo(17.5f, 15);
                path.lineTo(19, 17);
                path.close();
                c.drawPath(path, paint);
                line(c, paint, path, 10, 20, 14, 20);
                line(c, paint, path, 12, 2.5f, 12, 4.5f);
            }
            case STEPS -> {
                line(c, paint, path, 3, 19, 21, 19);
                line(c, paint, path, 4, 15, 9, 10, 13, 13, 20, 5);
                line(c, paint, path, 15.5f, 5, 20, 5, 20, 9.5f);
            }
            case BACK -> line(c, paint, path, 14, 5, 7, 12, 14, 19);
            case NEXT -> line(c, paint, path, 9, 6, 15, 12, 9, 18);
            case CLOSE -> {
                line(c, paint, path, 6, 6, 18, 18);
                line(c, paint, path, 18, 6, 6, 18);
            }
            case MUSIC -> {
                line(c, paint, path, 9, 18, 9, 5, 19, 3, 19, 16);
                c.drawCircle(6.5f, 18, 2.5f, paint);
                c.drawCircle(16.5f, 16, 2.5f, paint);
            }
            case SKIP_NEXT -> {
                // Play triangle running into a bar, as on media controls.
                line(c, paint, path, 6, 5.5f, 15.5f, 12, 6, 18.5f, 6, 5.5f);
                line(c, paint, path, 18.5f, 5.5f, 18.5f, 18.5f);
            }
            case SKIP_PREVIOUS -> {
                line(c, paint, path, 18, 5.5f, 8.5f, 12, 18, 18.5f, 18, 5.5f);
                line(c, paint, path, 5.5f, 5.5f, 5.5f, 18.5f);
            }
            case PHONE_RING -> {
                c.drawRoundRect(8.5f, 3, 15.5f, 21, 2, 2, paint);
                line(c, paint, path, 11, 18, 13, 18);
                c.drawArc(4, 8.5f, 11, 15.5f, 145, 70, false, paint);
                c.drawArc(1.5f, 6, 13.5f, 18, 145, 70, false, paint);
                c.drawArc(13, 8.5f, 20, 15.5f, -35, 70, false, paint);
                c.drawArc(10.5f, 6, 22.5f, 18, -35, 70, false, paint);
            }
            case DND -> {
                c.drawCircle(12, 12, 9, paint);
                line(c, paint, path, 7.5f, 12, 16.5f, 12);
            }
            case TORCH -> {
                line(c, paint, path, 6, 3, 18, 3, 16, 9, 8, 9, 6, 3);
                c.drawRoundRect(8, 9, 16, 21, 1.5f, 1.5f, paint);
                line(c, paint, path, 12, 12.5f, 12, 15);
            }
            case CAMERA -> {
                c.drawRoundRect(3, 7, 21, 19, 3, 3, paint);
                line(c, paint, path, 8.5f, 7, 10, 4.5f, 14, 4.5f, 15.5f, 7);
                c.drawCircle(12, 13, 3.5f, paint);
            }
            case HANDS -> {
                c.drawCircle(12, 12, 9, paint);
                line(c, paint, path, 12, 6.5f, 12, 12, 16, 14);
            }
            case BATTERY -> {
                c.drawRoundRect(3, 7, 18, 17, 2.5f, 2.5f, paint);
                line(c, paint, path, 20.5f, 10.5f, 20.5f, 13.5f);
                line(c, paint, path, 6.5f, 10, 6.5f, 14);
                line(c, paint, path, 9.5f, 10, 9.5f, 14);
            }
            case STOPWATCH -> {
                c.drawCircle(12, 13.5f, 7.5f, paint);
                line(c, paint, path, 10, 2.5f, 14, 2.5f);
                line(c, paint, path, 12, 2.5f, 12, 6);
                line(c, paint, path, 12, 13.5f, 12, 10);
                line(c, paint, path, 18, 7, 19.5f, 5.5f);
            }
            case TIMER -> {
                line(c, paint, path, 6, 3, 18, 3);
                line(c, paint, path, 6, 21, 18, 21);
                line(c, paint, path, 7.5f, 3, 7.5f, 6.5f, 12, 12, 7.5f, 17.5f, 7.5f, 21);
                line(c, paint, path, 16.5f, 3, 16.5f, 6.5f, 12, 12, 16.5f, 17.5f, 16.5f, 21);
            }
            case DICE -> {
                c.drawRoundRect(4, 4, 20, 20, 3.5f, 3.5f, paint);
                c.drawCircle(8.5f, 8.5f, 0.9f, paint);
                c.drawCircle(12, 12, 0.9f, paint);
                c.drawCircle(15.5f, 15.5f, 0.9f, paint);
            }
            case TALLY -> {
                for (float x = 6; x <= 18; x += 4) line(c, paint, path, x, 5, x, 19);
                line(c, paint, path, 3.5f, 16, 20.5f, 8);
            }
            case SWAP -> {
                line(c, paint, path, 4, 8, 19, 8);
                line(c, paint, path, 15.5f, 4.5f, 19, 8, 15.5f, 11.5f);
                line(c, paint, path, 20, 16, 5, 16);
                line(c, paint, path, 8.5f, 12.5f, 5, 16, 8.5f, 19.5f);
            }
            case GLOBE -> {
                c.drawCircle(12, 12, 9, paint);
                c.drawOval(8, 3, 16, 21, paint);
                line(c, paint, path, 3, 12, 21, 12);
            }
            case BROADCAST -> {
                c.drawCircle(12, 12, 1.5f, paint);
                c.drawArc(7, 7, 17, 17, -45, 90, false, paint);
                c.drawArc(7, 7, 17, 17, 135, 90, false, paint);
                c.drawArc(3, 3, 21, 21, -45, 90, false, paint);
                c.drawArc(3, 3, 21, 21, 135, 90, false, paint);
            }
            case LINK -> {
                c.save();
                c.rotate(-45, 12, 12);
                c.drawRoundRect(3, 9, 13, 15, 3, 3, paint);
                c.drawRoundRect(11, 9, 21, 15, 3, 3, paint);
                c.restore();
            }
            case APPS -> {
                c.drawRoundRect(4, 4, 10.5f, 10.5f, 2, 2, paint);
                c.drawRoundRect(13.5f, 4, 20, 10.5f, 2, 2, paint);
                c.drawRoundRect(4, 13.5f, 10.5f, 20, 2, 2, paint);
                c.drawRoundRect(13.5f, 13.5f, 20, 20, 2, 2, paint);
            }
            case SLIDES -> {
                c.drawRoundRect(3, 4, 21, 16, 2, 2, paint);
                line(c, paint, path, 12, 16, 12, 20);
                line(c, paint, path, 8, 20, 16, 20);
                line(c, paint, path, 10.5f, 7.5f, 14.5f, 10, 10.5f, 12.5f, 10.5f, 7.5f);
            }
        }
    }

    private static void line(Canvas canvas, Paint paint, Path path, float... points) {
        path.reset();
        path.moveTo(points[0], points[1]);
        for (int i = 2; i < points.length; i += 2) path.lineTo(points[i], points[i + 1]);
        canvas.drawPath(path, paint);
    }

    LinearLayout sheetHeader(String title, String detail) {
        LinearLayout body = ui.column();
        TextView heading = ui.display(title, 26, PulseUi.INK);
        heading.setAccessibilityHeading(true);
        ui.full(body, heading);
        if (detail != null) {
            ui.gap(body, 6);
            ui.full(body, ui.text(detail, 14, PulseUi.DIM, false));
        }
        ui.gap(body, 18);
        return body;
    }

    /** A sheet with a form: the caller fills the body and returns the save step; true closes the sheet. Shows it and returns it. */
    Dialog edit(String title, String detail, String action, java.util.function.Function<LinearLayout, Supplier<Boolean>> fill) {
        LinearLayout body = sheetHeader(title, detail);
        Supplier<Boolean> save = fill.apply(body);
        ui.gap(body, 10);
        Dialog dialog = ui.sheet(body);
        buttons(body, Text.get(R.string.cancel), dialog::dismiss, action, () -> {
            if (save.get()) dialog.dismiss();
        });
        body.setFocusableInTouchMode(true);
        body.requestFocus();
        dialog.show();
        return dialog;
    }

    void buttons(LinearLayout body, String secondary, Runnable cancel, String primary, Runnable submit) {
        LinearLayout actions = ui.row();
        ui.weight(actions, ui.secondary(secondary, cancel));
        ui.space(actions, 8);
        ui.weight(actions, ui.primary(primary, submit));
        ui.full(body, actions);
    }

    void pick(String title, List<String> options, int selected, IntConsumer changed) {
        LinearLayout body = sheetHeader(title, null);
        Dialog dialog = ui.sheet(body);
        LinearLayout rows = ui.group();
        for (int i = 0; i < options.size(); i++) {
            int choice = i;
            String name = options.get(i);
            android.widget.RadioButton item = new android.widget.RadioButton(ui.context);
            item.setText(name);
            item.setTextSize(16);
            item.setTextColor(PulseUi.INK);
            item.setTypeface(PulseUi.SANS);
            item.setButtonTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{PulseUi.INK, PulseUi.OUTLINE}));
            item.setMinHeight(ui.dp(52));
            item.setPadding(ui.dp(12), ui.dp(7), ui.dp(12), ui.dp(7));
            item.setCompoundDrawablePadding(ui.dp(10));
            item.setChecked(i == selected);
            item.setOnClickListener(v -> {
                dialog.dismiss();
                changed.accept(choice);
            });
            ui.full(rows, item);
        }
        ui.full(body, rows);
        ui.gap(body, 10);
        ui.full(body, ui.secondary(Text.get(R.string.close), dialog::dismiss));
        dialog.show();
    }
}
