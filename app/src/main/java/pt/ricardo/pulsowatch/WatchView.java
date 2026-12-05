package pt.ricardo.pulsowatch;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.CornerPathEffect;
import android.graphics.DashPathEffect;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.time.LocalTime;
import java.util.function.IntConsumer;

/**
 * The owner's watch as a technical drawing: a hairline case and strap on a flat module tone, a dot-matrix 0–100 scale
 * on the bezel that doubles as the battery gauge, a black dial with dot indices and dot-matrix numerals at the
 * quarters, and ink hands. Everything is drawn in the scheme's ink; red appears only when a gesture arrives from the
 * real watch or the battery runs low. The pushers and crown can be selected, and flash when the watch sends a gesture.
 */
final class WatchView extends View {
    static final int TOP = 0;
    static final int CROWN = 1;
    static final int BOTTOM = 2;
    private static final float[] CONTROL_ANGLES = {60, 90, 120};
    private static final String[] LABELS = {"Botão de cima", "Coroa", "Botão de baixo"};
    private static final long FLASH_MS = 640;
    /** At or below this level the battery gauge turns red. */
    static final int LOW_BATTERY = WatchBattery.LOW_LEVEL;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final float density;
    private final Runnable tick = this::tick;

    private boolean interactive;
    private boolean labels;
    private int selected = -1;
    /** Battery of the watch, 0–100, lit along the bezel scale; -1 leaves the scale unlit. */
    private int level = -1;
    private int flashing = -1;
    private long flashAt;
    private IntConsumer onSelect;
    /** Gestures of the selected control that have an action, with the action's icon; empty when it is free. */
    private int[] gestures = new int[0];
    private SettingsUi.Icon[] icons = new SettingsUi.Icon[0];
    private IntConsumer onAction;
    private final float[] bubbleY = new float[12];
    private float bubbleX, bubbleRadius;
    private int pendingHit = -1;
    private float cx, cy, radius;

    WatchView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        text.setTypeface(PulseUi.MONO);
        text.setColor(PulseUi.INK);
        text.setTextAlign(Paint.Align.LEFT);
        setContentDescription("Ilustração do relógio");
    }

    /** Makes the pushers and crown tappable; labels are drawn to their right. */
    void setInteractive(IntConsumer listener, boolean showLabels) {
        interactive = listener != null;
        onSelect = listener;
        labels = showLabels;
        setClickable(interactive);
        invalidate();
    }

    void select(int button) {
        selected = button;
        if (button >= 0) setContentDescription("Relógio, " + LABELS[button] + " selecionado");
        invalidate();
    }

    /**
     * The actions of the selected control, drawn as callouts beside the watch; a tap on one reports its gesture.
     * With no actions a single empty callout reports gesture 1.
     */
    void setActions(int[] gestures, SettingsUi.Icon[] icons, IntConsumer tapped) {
        this.gestures = gestures;
        this.icons = icons;
        onAction = tapped;
        invalidate();
    }

    /** Height the stage needs so every callout stays a comfortable size. */
    static int stageHeight(int actions, float density) {
        return (int) (Math.max(250, actions * 56 + 20) * density);
    }

    /** Shows a level on the 0–100 bezel scale, the way the watch shows battery on its own hands. */
    void setLevel(int value) {
        int next = value < 0 ? -1 : Math.min(100, value);
        if (next == level) return;
        level = next;
        invalidate();
    }

    /** Briefly lights a control in red, e.g. when a gesture arrives from the real watch. */
    void flash(int button) {
        if (button < 0 || button > 2) return;
        flashing = button;
        flashAt = SystemClock.uptimeMillis();
        postInvalidateOnAnimation();
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        tick();
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(tick);
        super.onDetachedFromWindow();
    }

    private void tick() {
        invalidate();
        long now = System.currentTimeMillis();
        postDelayed(tick, 60_000 - now % 60_000 + 50);
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        float height = getHeight();
        if (labels) {
            // Watch on the left, callouts on the right: room for the fork, the gesture mark and a 52dp bubble.
            radius = Math.min((width - dp(12 + 52 + 60 + 22)) / 2.2f, Math.min(height, dp(250)) / 2.75f);
            cx = radius + dp(12);
        } else {
            radius = Math.min(width / 2.5f, height / 2.75f);
            cx = width / 2f;
        }
        cy = height / 2f;

        drawStrap(canvas, height);
        drawLugs(canvas);
        for (int i = 0; i < 3; i++) drawControl(canvas, i);
        drawCase(canvas);
        drawBezel(canvas);
        drawDial(canvas);
        drawHands(canvas);
        if (labels) drawCallouts(canvas, width, height);

        if (flashing >= 0 && SystemClock.uptimeMillis() - flashAt < FLASH_MS) postInvalidateOnAnimation();
        else flashing = -1;
    }

    /** Structural lines of the drawing: ink at reduced strength, so the dial and hands lead. */
    private int edge() { return PulseUi.alpha(PulseUi.INK, PulseUi.night ? 0.5f : 0.6f); }

    private void outline(float width, int color) {
        paint.setShader(null);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(width);
        paint.setColor(color);
    }

    private void fill(int color) {
        paint.setShader(null);
        paint.setPathEffect(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
    }

    // ------------------------------------------------------------------ strap

    private void drawStrap(Canvas canvas, float height) {
        float half = radius * 0.5f;
        float left = cx - half;
        float right = cx + half;
        float solid = radius * 1.5f;
        for (int end = -1; end <= 1; end += 2) {
            float near = cy + end * radius * 0.7f;
            float far = end < 0 ? 0 : height;
            float edgeAt = cy + end * solid;
            // The strap body near the case, in the module tone.
            fill(PulseUi.SURFACE);
            canvas.drawRect(left, Math.min(near, edgeAt), right, Math.max(near, edgeAt), paint);
            // Solid edges by the case, then a dotted continuation, like a drawing that trails off.
            outline(dp(1.2f), edge());
            canvas.drawLine(left, near, left, edgeAt, paint);
            canvas.drawLine(right, near, right, edgeAt, paint);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setPathEffect(new DashPathEffect(new float[]{0.1f, dp(5)}, 0));
            paint.setStrokeWidth(dp(1.6f));
            canvas.drawLine(left, edgeAt, left, far, paint);
            canvas.drawLine(right, edgeAt, right, far, paint);
            paint.setPathEffect(null);
            paint.setStrokeCap(Paint.Cap.BUTT);
            // A seam across the strap near the lugs.
            outline(dp(1), PulseUi.alpha(PulseUi.INK, 0.25f));
            float seam = cy + end * radius * 1.28f;
            canvas.drawLine(left + radius * 0.08f, seam, right - radius * 0.08f, seam, paint);
        }
        // Holes along the lower strap: the dot motif in the hardware itself.
        fill(PulseUi.BG);
        outline(dp(1), edge());
        for (int i = 0; i < 4; i++) {
            float y = cy + radius * (1.62f + i * 0.2f);
            if (y > height - dp(6)) break;
            canvas.drawCircle(cx, y, radius * 0.035f, paint);
        }
    }

    // ------------------------------------------------------------------ case

    private void drawLugs(Canvas canvas) {
        float inner = radius * 0.5f;
        float outer = radius * 0.64f;
        for (int side = -1; side <= 1; side += 2) {
            for (int end = -1; end <= 1; end += 2) {
                float x0 = side < 0 ? cx - outer : cx + inner;
                float x1 = side < 0 ? cx - inner : cx + outer;
                float y0 = cy + end * radius * 0.62f;
                float y1 = cy + end * radius * 1.17f;
                rect.set(x0, Math.min(y0, y1), x1, Math.max(y0, y1));
                fill(PulseUi.SURFACE);
                canvas.drawRoundRect(rect, radius * 0.04f, radius * 0.04f, paint);
                outline(dp(1.2f), edge());
                canvas.drawRoundRect(rect, radius * 0.04f, radius * 0.04f, paint);
            }
        }
    }

    private void drawControl(Canvas canvas, int button) {
        boolean crown = button == CROWN;
        boolean lit = button == selected;
        boolean live = button == flashing;
        float stemLength = radius * (crown ? 0.08f : 0.07f);
        float stemThickness = radius * (crown ? 0.12f : 0.09f);
        float capLength = radius * (crown ? 0.15f : 0.1f);
        float capThickness = radius * (crown ? 0.24f : 0.15f);
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(CONTROL_ANGLES[button] - 90);
        float start = radius * 0.95f;
        int body = live ? PulseUi.RED : lit ? PulseUi.INK : PulseUi.SURFACE;
        fill(body);
        canvas.drawRect(start, -stemThickness / 2f, start + stemLength + capLength * 0.3f, stemThickness / 2f, paint);
        rect.set(start + stemLength, -capThickness / 2f, start + stemLength + capLength, capThickness / 2f);
        canvas.drawRoundRect(rect, capThickness * 0.18f, capThickness * 0.18f, paint);
        if (!lit && !live) {
            outline(dp(1.2f), edge());
            canvas.drawRoundRect(rect, capThickness * 0.18f, capThickness * 0.18f, paint);
        }
        if (crown) {
            // Knurling: short ticks across the crown.
            outline(Math.max(1f, radius * 0.012f), lit || live ? PulseUi.alpha(PulseUi.BG, 0.6f) : PulseUi.alpha(PulseUi.INK, 0.35f));
            for (int i = 1; i < 6; i++) {
                float x = rect.left + rect.width() * i / 6f;
                canvas.drawLine(x, rect.top + rect.height() * 0.2f, x, rect.bottom - rect.height() * 0.2f, paint);
            }
        }
        if (live) {
            // A red pulse in three hard steps, like an LED ring, not a soft glow.
            float progress = (SystemClock.uptimeMillis() - flashAt) / (float) FLASH_MS;
            int step = Math.min(2, (int) (progress * 3));
            outline(dp(1.5f), PulseUi.alpha(PulseUi.RED, 1f - step * 0.3f));
            canvas.drawCircle(rect.centerX(), 0, capThickness * (0.9f + step * 0.45f), paint);
        }
        canvas.restore();
    }

    private void drawCase(Canvas canvas) {
        fill(PulseUi.SURFACE);
        canvas.drawCircle(cx, cy, radius, paint);
        outline(dp(1.5f), PulseUi.INK);
        canvas.drawCircle(cx, cy, radius - dp(0.75f), paint);
        outline(dp(1), PulseUi.alpha(PulseUi.INK, 0.2f));
        canvas.drawCircle(cx, cy, radius * 0.93f, paint);
    }

    /**
     * The 0–100 scale over 300°, 0 at twelve and 100 at ten, set as dots between mono figures. With a battery
     * level, the dots up to it light in ink (red when low), so the bezel is the battery gauge.
     */
    private void drawBezel(Canvas canvas) {
        float outer = radius * 0.93f;
        float inner = radius * 0.79f;
        float middle = (outer + inner) / 2f;
        boolean low = level >= 0 && level <= LOW_BATTERY;
        int litColor = low ? PulseUi.RED : PulseUi.INK;
        text.setTypeface(PulseUi.MONO);
        text.setTextSize(radius * 0.068f);
        text.setTextAlign(Paint.Align.CENTER);
        for (int step = 0; step <= 40; step++) {
            float value = step * 2.5f;
            float degrees = value * 3f;
            boolean lit = level >= 0 && value <= level && level > 0;
            if (step % 4 == 0) {
                text.setColor(lit ? litColor : PulseUi.DIM);
                drawRadialText(canvas, Integer.toString((int) value), degrees, middle - radius * 0.02f);
                continue;
            }
            float a = (float) Math.toRadians(degrees);
            fill(lit ? litColor : PulseUi.alpha(PulseUi.INK, 0.3f));
            float r = lit ? radius * 0.017f : radius * 0.011f;
            canvas.drawCircle(cx + (float) Math.sin(a) * middle, cy - (float) Math.cos(a) * middle, r, paint);
        }
        // The two marks in the gap between 100 and 0.
        fill(PulseUi.alpha(PulseUi.INK, 0.3f));
        for (int extra : new int[]{315, 345}) {
            float a = (float) Math.toRadians(extra);
            canvas.drawCircle(cx + (float) Math.sin(a) * middle, cy - (float) Math.cos(a) * middle, radius * 0.008f, paint);
        }
        text.setTextAlign(Paint.Align.LEFT);
    }

    private void drawRadialText(Canvas canvas, String value, float degrees, float at) {
        canvas.save();
        canvas.translate(cx, cy);
        boolean lower = degrees > 90 && degrees < 270;
        canvas.rotate(lower ? degrees + 180 : degrees);
        float baseline = lower ? at + text.getTextSize() * 0.36f : -at + text.getTextSize() * 0.36f;
        canvas.drawText(value, 0, baseline, text);
        canvas.restore();
    }

    // ------------------------------------------------------------------ dial

    private void drawDial(Canvas canvas) {
        float dial = radius * 0.79f;
        fill(PulseUi.BG);
        canvas.drawCircle(cx, cy, dial, paint);
        outline(dp(1), PulseUi.alpha(PulseUi.INK, 0.35f));
        canvas.drawCircle(cx, cy, dial, paint);

        float track = dial * 0.9f;
        for (int minute = 0; minute < 60; minute++) {
            float a = (float) Math.toRadians(minute * 6);
            float x = cx + (float) Math.sin(a) * track;
            float y = cy - (float) Math.cos(a) * track;
            boolean hour = minute % 5 == 0;
            fill(hour ? PulseUi.INK : PulseUi.alpha(PulseUi.INK, 0.28f));
            canvas.drawCircle(x, y, hour ? radius * 0.019f : radius * 0.009f, paint);
        }

        // Dot-matrix numerals at the quarters only.
        text.setTypeface(PulseUi.DOT);
        text.setColor(PulseUi.INK);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(radius * 0.2f);
        float numberRadius = dial * 0.66f;
        Paint.FontMetrics metrics = text.getFontMetrics();
        float middle = -(metrics.ascent + metrics.descent) / 2f;
        for (int hour = 3; hour <= 12; hour += 3) {
            float a = (float) Math.toRadians(hour * 30);
            float x = cx + (float) Math.sin(a) * numberRadius;
            float y = cy - (float) Math.cos(a) * numberRadius + middle;
            canvas.drawText(Integer.toString(hour), x, y, text);
        }
        text.setTextAlign(Paint.Align.LEFT);
    }

    private void drawHands(Canvas canvas) {
        LocalTime now = LocalTime.now();
        float dial = radius * 0.79f;
        float minuteAngle = now.getMinute() * 6f + now.getSecond() * 0.1f;
        float hourAngle = (now.getHour() % 12) * 30f + now.getMinute() * 0.5f;

        // Hour hand: a solid ink baton.
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(hourAngle);
        outline(radius * 0.04f, PulseUi.INK);
        paint.setStrokeCap(Paint.Cap.ROUND);
        canvas.drawLine(0, -radius * 0.04f, 0, -dial * 0.52f, paint);
        paint.setStrokeCap(Paint.Cap.BUTT);
        canvas.restore();

        // Minute hand: an open outline, so the two hands read apart at a glance.
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(minuteAngle);
        float length = dial * 0.84f;
        float w = radius * 0.042f;
        path.reset();
        path.moveTo(-w / 2f, -radius * 0.05f);
        path.lineTo(-w / 2f, -length * 0.9f);
        path.lineTo(0, -length);
        path.lineTo(w / 2f, -length * 0.9f);
        path.lineTo(w / 2f, -radius * 0.05f);
        path.close();
        fill(PulseUi.BG);
        canvas.drawPath(path, paint);
        outline(dp(1.4f), PulseUi.INK);
        paint.setStrokeJoin(Paint.Join.ROUND);
        canvas.drawPath(path, paint);
        canvas.restore();

        // Centre: an ink pin with a ground-coloured core.
        fill(PulseUi.INK);
        canvas.drawCircle(cx, cy, radius * 0.05f, paint);
        fill(PulseUi.BG);
        canvas.drawCircle(cx, cy, radius * 0.017f, paint);
    }

    // ------------------------------------------------------------------ labels and touch

    /**
     * The selected control's actions as round callouts, joined to it by one hairline that forks once per action,
     * each branch carrying the press pattern of its gesture.
     */
    private void drawCallouts(Canvas canvas, float width, float height) {
        int control = Math.max(selected, TOP);
        int count = Math.max(1, gestures.length);
        float pitch = Math.min(dp(62), (height - dp(16)) / count);
        bubbleRadius = Math.min(dp(26), (pitch - dp(8)) / 2f);
        bubbleX = width - dp(12) - bubbleRadius;
        double angle = Math.toRadians(CONTROL_ANGLES[control] - 90);
        // Start just past the end of the pusher or crown, so the line reads as coming out of it.
        float reach = radius * (control == CROWN ? 1.2f : 1.15f) + dp(4);
        float tipX = cx + (float) Math.cos(angle) * reach;
        float tipY = cy + (float) Math.sin(angle) * reach;
        float spineX = cx + radius * 1.32f + dp(10);
        // The callouts gather around the control's own height, kept inside the stage.
        float half = pitch * (count - 1) / 2f;
        float middle = Math.max(half + pitch / 2f, Math.min(height - half - pitch / 2f, tipY));
        for (int i = 0; i < count; i++) bubbleY[i] = middle - half + pitch * i;

        fill(PulseUi.INK);
        canvas.drawCircle(tipX, tipY, dp(3), paint);
        outline(dp(1), edge());
        paint.setPathEffect(new CornerPathEffect(dp(12)));
        for (int i = 0; i < count; i++) {
            path.reset();
            path.moveTo(tipX, tipY);
            path.lineTo(spineX, tipY);
            path.lineTo(spineX, bubbleY[i]);
            path.lineTo(bubbleX - bubbleRadius, bubbleY[i]);
            canvas.drawPath(path, paint);
        }
        paint.setPathEffect(null);

        Paint icon = new Paint(Paint.ANTI_ALIAS_FLAG);
        icon.setStyle(Paint.Style.STROKE);
        icon.setStrokeCap(Paint.Cap.ROUND);
        icon.setStrokeJoin(Paint.Join.ROUND);
        icon.setColor(PulseUi.INK);
        Path glyph = new Path();
        for (int i = 0; i < count; i++) {
            float y = bubbleY[i];
            if (gestures.length == 0) {
                fill(PulseUi.BG);
                canvas.drawCircle(bubbleX, y, bubbleRadius, paint);
                outline(dp(1.2f), PulseUi.OUTLINE);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setPathEffect(new DashPathEffect(new float[]{0.1f, dp(4)}, 0));
                canvas.drawCircle(bubbleX, y, bubbleRadius - dp(1), paint);
                paint.setPathEffect(null);
                paint.setStrokeCap(Paint.Cap.BUTT);
                text.setTypeface(PulseUi.MONO_MEDIUM);
                text.setTextSize(dp(10));
                text.setLetterSpacing(0.12f);
                text.setColor(PulseUi.DIM);
                text.setTextAlign(Paint.Align.CENTER);
                canvas.drawText("LIVRE", bubbleX, y + dp(3.5f), text);
                text.setLetterSpacing(0f);
                text.setTextAlign(Paint.Align.LEFT);
                break;
            }
            // The press pattern sits on the branch, cut out of the line like the ×2 of a fork.
            float markWidth = markWidth(gestures[i], dp(2.6f), dp(2.5f));
            float markRight = bubbleX - bubbleRadius - dp(8);
            float markLeft = markRight - markWidth;
            fill(PulseUi.BG);
            canvas.drawRect(markLeft - dp(4), y - dp(5), markRight + dp(4), y + dp(5), paint);
            fill(PulseUi.INK);
            drawMark(canvas, paint, gestures[i], markLeft, y, dp(2.6f), dp(2.5f));
            // Bubble on the module tone with a hairline edge.
            fill(PulseUi.SURFACE);
            canvas.drawCircle(bubbleX, y, bubbleRadius, paint);
            outline(dp(1), PulseUi.OUTLINE);
            canvas.drawCircle(bubbleX, y, bubbleRadius - dp(0.5f), paint);
            float size = bubbleRadius * 0.95f;
            canvas.save();
            canvas.translate(bubbleX - size / 2f, y - size / 2f);
            canvas.scale(size / 24f, size / 24f);
            icon.setStrokeWidth(1.5f);
            SettingsUi.glyph(canvas, icons[i], icon, glyph);
            canvas.restore();
        }
        fill(PulseUi.INK);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!interactive) return super.onTouchEvent(event);
        if (event.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (event.getAction() != MotionEvent.ACTION_UP) return true;
        if (labels && onAction != null) {
            int count = Math.max(1, gestures.length);
            for (int i = 0; i < count; i++) {
                if (Math.hypot(event.getX() - bubbleX, event.getY() - bubbleY[i]) < Math.max(bubbleRadius, dp(24)) + dp(4)) {
                    playSoundEffect(android.view.SoundEffectConstants.CLICK);
                    onAction.accept(gestures.length == 0 ? 1 : gestures[i]);
                    return true;
                }
            }
        }
        int hit = hitTest(event.getX(), event.getY());
        if (hit >= 0) {
            pendingHit = hit;
            performClick();
        }
        return true;
    }

    /** A touch picks the control under the finger; a click from TalkBack or a keyboard keeps the current one. */
    @Override public boolean performClick() {
        boolean handled = super.performClick();
        int button = pendingHit >= 0 ? pendingHit : Math.max(selected, TOP);
        pendingHit = -1;
        if (onSelect != null) {
            onSelect.accept(button);
            return true;
        }
        return handled;
    }

    private int hitTest(float x, float y) {
        int best = -1;
        float bestDistance = dp(40);
        for (int i = 0; i < 3; i++) {
            double angle = Math.toRadians(CONTROL_ANGLES[i] - 90);
            float px = cx + (float) Math.cos(angle) * radius * 1.12f;
            float py = cy + (float) Math.sin(angle) * radius * 1.12f;
            float distance = (float) Math.hypot(x - px, y - py);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i;
            }
        }
        return best;
    }

    private void line(Canvas canvas, float angle, float from, float to) {
        float sin = (float) Math.sin(angle);
        float cos = (float) Math.cos(angle);
        canvas.drawLine(cx + sin * from, cy - cos * from, cx + sin * to, cy - cos * to, paint);
    }

    private float dp(float value) {
        return value * density;
    }

    /** Draws the press pattern of a gesture: dots for taps, a bar for holding. */
    static final class GestureMark extends View {
        private final Paint mark = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int gesture;
        private final float unit;

        GestureMark(Context context, int gesture, int color) {
            super(context);
            this.gesture = gesture;
            unit = context.getResources().getDisplayMetrics().density;
            mark.setColor(color);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            drawMark(canvas, mark, gesture, 2 * unit, getHeight() / 2f, 3.2f * unit, 3 * unit);
        }
    }

    // 1 tap, 3–5 several taps, 2 hold, 6–8 taps then hold, 11 very long hold.
    private static int taps(int gesture) {
        return switch (gesture) {
            case 1, 6 -> 1;
            case 3, 7 -> 2;
            case 4, 8 -> 3;
            case 5 -> 4;
            default -> 0;
        };
    }

    private static boolean holds(int gesture) {
        return gesture == 2 || gesture == 6 || gesture == 7 || gesture == 8 || gesture == 11;
    }

    private static float holdLength(int gesture, float dot) {
        return dot * (gesture == 11 ? 9.4f : 5f);
    }

    static float markWidth(int gesture, float dot, float gap) {
        int taps = taps(gesture);
        float width = taps * (dot * 2 + gap);
        return holds(gesture) ? width + holdLength(gesture, dot) : width - gap;
    }

    /** Draws the press pattern of a gesture from {@code left}, centred on {@code y}: dots for taps, a bar for holding. */
    static void drawMark(Canvas canvas, Paint paint, int gesture, float left, float y, float dot, float gap) {
        float x = left;
        for (int i = 0; i < taps(gesture); i++) {
            canvas.drawCircle(x + dot, y, dot, paint);
            x += dot * 2 + gap;
        }
        if (holds(gesture)) canvas.drawRoundRect(x, y - dot, x + holdLength(gesture, dot), y + dot, dot, dot, paint);
    }
}
