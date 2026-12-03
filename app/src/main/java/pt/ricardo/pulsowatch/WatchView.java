package pt.ricardo.pulsowatch;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;

import java.time.LocalTime;
import java.util.Random;
import java.util.function.IntConsumer;

/**
 * A front view of the owner's watch: polished steel case with a satin bezel carrying the 0–100 scale,
 * white dial with Arabic numerals, copper hour hand and open steel minute hand, a fluted crown at three,
 * pushers at two and four, and a tan leather strap with contrast stitching. The pushers and crown can be
 * selected, and flash when the real watch sends a gesture.
 */
final class WatchView extends View {
    static final int TOP = 0;
    static final int CROWN = 1;
    static final int BOTTOM = 2;
    private static final float[] CONTROL_ANGLES = {60, 90, 120};
    private static final String[] LABELS = {"Botão de cima", "Coroa", "Botão de baixo"};
    private static final long FLASH_MS = 700;

    private static final int LEATHER = 0xFFA8733F;
    private static final int LEATHER_DARK = 0xFF7E5128;
    private static final int LEATHER_LIGHT = 0xFFC08A52;
    private static final int THREAD = 0xFFEDE6DA;
    private static final int COPPER = 0xFFEC8A52;
    private static final int DIAL_INK = 0xFF1E1F22;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF rect = new RectF();
    private final float density;
    private final Runnable tick = this::tick;
    private final Typeface numerals = Typeface.create("sans-serif", Typeface.NORMAL);
    private final Typeface dialFace = Typeface.create("sans-serif", Typeface.NORMAL);

    private boolean interactive;
    private boolean labels;
    private int selected = -1;
    /** Battery of the watch, 0–100, drawn as a brass arc over the bezel scale; -1 hides it. */
    private int level = -1;
    private int flashing = -1;
    private long flashAt;
    private IntConsumer onSelect;
    private int pendingHit = -1;
    private float cx, cy, radius;

    WatchView(Context context) {
        super(context);
        density = context.getResources().getDisplayMetrics().density;
        text.setTypeface(PulseUi.MEDIUM);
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

    /** Shows a level on the 0–100 bezel scale, the way the watch shows battery on its own hands. */
    void setLevel(int value) {
        int next = value < 0 ? -1 : Math.min(100, value);
        if (next == level) return;
        level = next;
        invalidate();
    }

    /** Briefly lights a control, e.g. when a gesture arrives from the real watch. */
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
        float reach = labels ? width * 0.64f : width;
        radius = Math.min(reach / 2.5f, height / 2.75f);
        cx = labels ? radius * 1.2f + dp(10) : width / 2f;
        cy = height / 2f;

        drawStrap(canvas, height);
        drawLugs(canvas);
        for (int i = 0; i < 3; i++) drawControl(canvas, i);
        drawCase(canvas);
        drawBezel(canvas);
        drawLevel(canvas);
        drawDial(canvas);
        drawHands(canvas);
        if (labels) drawLabels(canvas);

        if (flashing >= 0 && SystemClock.uptimeMillis() - flashAt < FLASH_MS) postInvalidateOnAnimation();
        else flashing = -1;
    }

    // ------------------------------------------------------------------ strap

    private void drawStrap(Canvas canvas, float height) {
        float half = radius * 0.5f;
        float left = cx - half;
        float right = cx + half;
        for (int end = -1; end <= 1; end += 2) {
            float near = cy + end * radius * 0.7f;
            float far = end < 0 ? 0 : height;
            float top = Math.min(near, far);
            float bottom = Math.max(near, far);
            // Leather body, slightly darker towards the edges, fading out at the ends of the view.
            shade(new LinearGradient(left, 0, right, 0, new int[]{LEATHER_DARK, LEATHER, LEATHER_LIGHT, LEATHER, LEATHER_DARK},
                    new float[]{0f, 0.18f, 0.5f, 0.82f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(left, top, right, bottom, radius * 0.06f, radius * 0.06f, paint);
            grain(canvas, left, top, right, bottom, end);
            // Stitching across the strap near the lugs, and a keeper loop further out.
            float stitchY = cy + end * radius * 1.32f;
            stitch(canvas, left, right, stitchY);
            float keeperY = cy + end * radius * 1.62f;
            if (keeperY > dp(4) && keeperY < height - dp(4)) stitch(canvas, left, right, keeperY);
            // Fade into the background at the far ends.
            int background = 0x00000000;
            paint.setColor(0xFF000000);
            paint.setShader(null);
            float fadeLength = Math.min(radius * 0.5f, Math.abs(far - near) * 0.4f);
            float fadeStart = far - end * fadeLength;
            canvas.save();
            canvas.clipRect(left - 1, Math.min(fadeStart, far), right + 1, Math.max(fadeStart, far));
            Paint fade = new Paint();
            fade.setShader(new LinearGradient(0, fadeStart, 0, far, background, fadeColor(), Shader.TileMode.CLAMP));
            canvas.drawRect(left - 1, Math.min(fadeStart, far), right + 1, Math.max(fadeStart, far), fade);
            canvas.restore();
        }
    }

    /** The colour behind the view: the ground on Início, the card on the buttons stage. */
    private int fadeColor() {
        return labels ? PulseUi.SURFACE : PulseUi.FOG;
    }

    private void grain(Canvas canvas, float left, float top, float right, float bottom, int seed) {
        Random random = new Random(41 + seed);
        paint.setShader(null);
        int count = (int) ((right - left) * (bottom - top) / (dp(9) * dp(9)));
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(dp(0.8f));
        for (int i = 0; i < count; i++) {
            float x = left + random.nextFloat() * (right - left);
            float y = top + random.nextFloat() * (bottom - top);
            float length = dp(2 + random.nextFloat() * 5);
            paint.setColor(random.nextBoolean() ? 0x0CFFFFFF : 0x0A000000);
            canvas.drawLine(x, y, x + length * 0.3f, y + length, paint);
        }
    }

    private void stitch(Canvas canvas, float left, float right, float y) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(radius * 0.018f);
        float inset = radius * 0.16f;
        float loop = radius * 0.05f;
        for (int side = -1; side <= 1; side += 2) {
            float x = side < 0 ? left + inset : right - inset;
            paint.setColor(0x55000000);
            canvas.drawLine(x - side * loop * 1.2f, y + dp(1), x + side * loop * 0.2f, y + dp(1), paint);
            paint.setColor(THREAD);
            canvas.drawLine(x - side * loop * 1.2f, y - loop * 0.3f, x + side * loop * 0.2f, y + loop * 0.3f, paint);
            canvas.drawLine(x - side * loop * 1.2f, y + loop * 0.3f, x + side * loop * 0.2f, y - loop * 0.3f, paint);
        }
        paint.setStyle(Paint.Style.FILL);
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
                paint.setShadowLayer(dp(3), 0, dp(1.5f), 0x55000000);
                shade(new LinearGradient(x0, 0, x1, 0, side < 0 ? new int[]{0xFF8E979E, 0xFFDCE1E5, 0xFFB4BCC2}
                        : new int[]{0xFFB4BCC2, 0xFFDCE1E5, 0xFF8E979E}, null, Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, radius * 0.03f, radius * 0.03f, paint);
                paint.clearShadowLayer();
                // Brushed lines along the lug.
                paint.setShader(null);
                paint.setColor(0x18FFFFFF);
                paint.setStrokeWidth(dp(0.7f));
                for (float x = rect.left + dp(2); x < rect.right - dp(1); x += dp(2)) {
                    canvas.drawLine(x, rect.top + dp(2), x, rect.bottom - dp(2), paint);
                }
            }
        }
    }

    private void drawControl(Canvas canvas, int button) {
        boolean crown = button == CROWN;
        boolean lit = button == selected || button == flashing;
        float stemLength = radius * (crown ? 0.08f : 0.07f);
        float stemThickness = radius * (crown ? 0.14f : 0.1f);
        float capLength = radius * (crown ? 0.15f : 0.1f);
        float capThickness = radius * (crown ? 0.24f : 0.15f);
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(CONTROL_ANGLES[button] - 90);
        float start = radius * 0.95f;
        int dark = lit ? 0xFF8A6420 : 0xFF7F878E;
        int light = lit ? 0xFFF3D99A : 0xFFF2F4F6;
        int mid = lit ? PulseUi.BRASS : 0xFFB7BEC4;
        paint.setShadowLayer(dp(2.5f), 0, dp(1.5f), 0x50000000);
        shade(new LinearGradient(0, -stemThickness / 2f, 0, stemThickness / 2f, new int[]{dark, light, mid, dark}, new float[]{0f, 0.3f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawRect(start, -stemThickness / 2f, start + stemLength + capLength * 0.3f, stemThickness / 2f, paint);
        shade(new LinearGradient(0, -capThickness / 2f, 0, capThickness / 2f, new int[]{dark, light, mid, dark}, new float[]{0f, 0.28f, 0.72f, 1f}, Shader.TileMode.CLAMP));
        rect.set(start + stemLength, -capThickness / 2f, start + stemLength + capLength, capThickness / 2f);
        canvas.drawRoundRect(rect, capThickness * 0.12f, capThickness * 0.12f, paint);
        paint.clearShadowLayer();
        paint.setShader(null);
        if (crown) {
            paint.setColor(lit ? 0x66543B10 : 0x55545C63);
            paint.setStrokeWidth(Math.max(1f, radius * 0.012f));
            for (int i = 1; i < 7; i++) {
                float x = rect.left + rect.width() * i / 7f;
                canvas.drawLine(x, rect.top + dp(1), x, rect.bottom - dp(1), paint);
            }
        } else {
            // Flat end face of the pusher.
            paint.setColor(lit ? 0xFFD9B566 : 0xFFD7DCE0);
            canvas.drawRect(rect.right - capLength * 0.25f, rect.top + dp(1), rect.right, rect.bottom - dp(1), paint);
        }
        if (button == flashing) {
            float progress = (SystemClock.uptimeMillis() - flashAt) / (float) FLASH_MS;
            paint.setColor(Color.argb((int) (130 * (1 - Math.min(1f, progress))), 180, 134, 47));
            canvas.drawCircle(rect.centerX(), 0, capThickness * (0.7f + progress * 1.6f), paint);
        }
        canvas.restore();
    }

    private void drawCase(Canvas canvas) {
        paint.setShadowLayer(dp(8), 0, dp(4), 0x66000000);
        shade(new SweepGradient(cx, cy, new int[]{0xFFF3F5F7, 0xFFAEB5BB, 0xFFE6EAED, 0xFF9DA5AC, 0xFFF3F5F7, 0xFFC4CACF, 0xFFF3F5F7}, null));
        canvas.drawCircle(cx, cy, radius, paint);
        paint.clearShadowLayer();
        // Polished edge highlight.
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(dp(1));
        paint.setColor(0x80FFFFFF);
        canvas.drawCircle(cx, cy, radius * 0.985f, paint);
        paint.setColor(0x33000000);
        canvas.drawCircle(cx, cy, radius * 0.935f, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void drawBezel(Canvas canvas) {
        float outer = radius * 0.93f;
        float inner = radius * 0.79f;
        shade(new RadialGradient(cx, cy - radius * 0.2f, outer * 1.2f, new int[]{0xFFF1F3F4, 0xFFE2E5E8}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, outer, paint);
        paint.setShader(null);
        // 0–100 scale over 300°: 0 at twelve, 100 at ten, with marks between the numbers.
        text.setTypeface(numerals);
        text.setColor(DIAL_INK);
        text.setTextSize(radius * 0.072f);
        text.setTextAlign(Paint.Align.CENTER);
        float textRadius = (outer + inner) / 2f - radius * 0.02f;
        for (int value = 0; value <= 100; value += 5) {
            float degrees = value * 3f;
            if (value % 10 == 0) {
                drawRadialText(canvas, Integer.toString(value), degrees, textRadius);
            } else {
                paint.setColor(DIAL_INK);
                paint.setStrokeWidth(Math.max(1f, radius * 0.008f));
                float a = (float) Math.toRadians(degrees);
                line(canvas, a, textRadius - radius * 0.012f, textRadius + radius * 0.03f);
            }
        }
        for (int extra : new int[]{315, 345}) {
            float a = (float) Math.toRadians(extra);
            paint.setColor(DIAL_INK);
            paint.setStrokeWidth(Math.max(1f, radius * 0.008f));
            line(canvas, a, textRadius - radius * 0.012f, textRadius + radius * 0.03f);
        }
        text.setTextAlign(Paint.Align.LEFT);
        // Step down to the dial.
        paint.setColor(0xFFC9CED3);
        canvas.drawCircle(cx, cy, inner + dp(1), paint);
    }

    private void drawLevel(Canvas canvas) {
        if (level < 0) return;
        float outer = radius * 0.93f;
        float inner = radius * 0.79f;
        float middle = (outer + inner) / 2f;
        float width = (outer - inner) * 0.86f;
        rect.set(cx - middle, cy - middle, cx + middle, cy + middle);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStrokeWidth(width);
        // The scale runs clockwise from twelve over 300°; Canvas angles start at three.
        int low = level <= 15 ? 0xFFC2493F : PulseUi.BRASS;
        paint.setColor((low & 0x00FFFFFF) | 0x3D000000);
        canvas.drawArc(rect, -90, level * 3f, false, paint);
        // A firm edge on the outer rim, like a painted index.
        paint.setColor(low);
        paint.setStrokeWidth(Math.max(dp(2), width * 0.16f));
        float rim = outer - paint.getStrokeWidth() / 2f - dp(0.5f);
        rect.set(cx - rim, cy - rim, cx + rim, cy + rim);
        canvas.drawArc(rect, -90, level * 3f, false, paint);
        paint.setStyle(Paint.Style.FILL);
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
        shade(new RadialGradient(cx - dial * 0.2f, cy - dial * 0.3f, dial * 1.3f,
                new int[]{0xFFFFFFFF, 0xFFF9FAFA, 0xFFE9ECEE}, new float[]{0f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, dial, paint);
        paint.setShader(null);
        // Soft inner shadow under the bezel.
        shade(new RadialGradient(cx, cy, dial, new int[]{0x00000000, 0x00000000, 0x22000000}, new float[]{0f, 0.92f, 1f}, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, dial, paint);
        paint.setShader(null);

        float track = dial * 0.92f;
        for (int minute = 0; minute < 60; minute++) {
            float a = (float) Math.toRadians(minute * 6);
            float x = cx + (float) Math.sin(a) * track;
            float y = cy - (float) Math.cos(a) * track;
            if (minute % 5 == 0) {
                paint.setColor(DIAL_INK);
                canvas.drawCircle(x, y, radius * 0.017f, paint);
            } else {
                paint.setColor(0xFFE0E3E6);
                canvas.drawCircle(x, y, radius * 0.01f, paint);
            }
        }

        text.setTypeface(dialFace);
        text.setColor(DIAL_INK);
        text.setTextAlign(Paint.Align.CENTER);
        text.setTextSize(radius * 0.2f);
        float numberRadius = dial * 0.72f;
        Paint.FontMetrics metrics = text.getFontMetrics();
        float middle = -(metrics.ascent + metrics.descent) / 2f;
        for (int hour = 1; hour <= 12; hour++) {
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

        // Copper hour hand: a slim baton.
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(hourAngle);
        paint.setShadowLayer(dp(2), dp(1), dp(2), 0x40000000);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(radius * 0.035f);
        paint.setColor(COPPER);
        canvas.drawLine(0, -radius * 0.06f, 0, -dial * 0.56f, paint);
        paint.clearShadowLayer();
        paint.setStrokeWidth(radius * 0.012f);
        paint.setColor(0x55FFFFFF);
        canvas.drawLine(-radius * 0.006f, -radius * 0.08f, -radius * 0.006f, -dial * 0.54f, paint);
        canvas.restore();

        // Polished steel minute hand, open in the middle.
        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(minuteAngle);
        float length = dial * 0.86f;
        float w = radius * 0.034f;
        path.reset();
        path.moveTo(-w / 2f, 0);
        path.lineTo(-w / 2f, -length * 0.25f);
        path.lineTo(-w * 0.55f, -length * 0.9f);
        path.lineTo(0, -length);
        path.lineTo(w * 0.55f, -length * 0.9f);
        path.lineTo(w / 2f, -length * 0.25f);
        path.lineTo(w / 2f, 0);
        path.close();
        paint.setShadowLayer(dp(2.5f), dp(1.2f), dp(2.5f), 0x48000000);
        shade(new LinearGradient(-w, 0, w, 0, new int[]{0xFF9AA2A9, 0xFFF5F7F8, 0xFFB5BCC2}, null, Shader.TileMode.CLAMP));
        canvas.drawPath(path, paint);
        paint.clearShadowLayer();
        paint.setShader(null);
        paint.setColor(0xFFF4F6F7);
        rect.set(-w * 0.16f, -length * 0.86f, w * 0.16f, -length * 0.3f);
        canvas.drawRoundRect(rect, w * 0.16f, w * 0.16f, paint);
        canvas.restore();

        // Centre cap.
        paint.setShadowLayer(dp(1.5f), 0, dp(1), 0x50000000);
        shade(new RadialGradient(cx - dp(1), cy - dp(1), radius * 0.06f, new int[]{0xFFF7F8F9, 0xFF9AA2A9}, null, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, radius * 0.05f, paint);
        paint.clearShadowLayer();
        paint.setShader(null);
        paint.setColor(COPPER);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(radius * 0.01f);
        canvas.drawCircle(cx, cy, radius * 0.05f, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF7E868D);
        canvas.drawCircle(cx, cy, radius * 0.015f, paint);
    }

    // ------------------------------------------------------------------ labels and touch

    private void drawLabels(Canvas canvas) {
        text.setTextSize(dp(14));
        text.setTextAlign(Paint.Align.LEFT);
        for (int i = 0; i < 3; i++) {
            double angle = Math.toRadians(CONTROL_ANGLES[i] - 90);
            float tipX = cx + (float) Math.cos(angle) * radius * 1.24f;
            float tipY = cy + (float) Math.sin(angle) * radius * 1.24f;
            float labelY = cy + (i - 1) * radius * 0.95f;
            float labelX = cx + radius * 1.52f;
            boolean lit = i == selected;
            paint.setShader(null);
            paint.setColor(lit ? PulseUi.BRASS : PulseUi.STEEL);
            paint.setStrokeWidth(dp(lit ? 2 : 1));
            paint.setStyle(Paint.Style.STROKE);
            path.reset();
            path.moveTo(tipX, tipY);
            path.lineTo(labelX - dp(14), labelY);
            path.lineTo(labelX - dp(4), labelY);
            canvas.drawPath(path, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(tipX, tipY, dp(lit ? 4 : 3), paint);
            text.setColor(lit ? PulseUi.INK : PulseUi.SLATE);
            text.setTypeface(lit ? PulseUi.MEDIUM : PulseUi.REGULAR);
            String label = i == CROWN ? "Coroa" : i == TOP ? "Cima" : "Baixo";
            canvas.drawText(label, labelX, labelY + dp(5), text);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!interactive) return super.onTouchEvent(event);
        if (event.getAction() == MotionEvent.ACTION_DOWN) return true;
        if (event.getAction() != MotionEvent.ACTION_UP) return true;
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
            if (labels) {
                float labelY = cy + (i - 1) * radius * 0.95f;
                if (x > cx + radius * 1.3f && Math.abs(y - labelY) < radius * 0.4f) distance = 0;
            }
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

    /** Shaders are modulated by the paint's alpha, so reset it to opaque first. */
    private void shade(Shader shader) {
        paint.setColor(0xFF000000);
        paint.setShader(shader);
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
            // 1 tap, 3–5 several taps, 2 hold, 6–8 taps then hold, 11 very long hold.
            int taps = switch (gesture) {
                case 1, 6 -> 1;
                case 3, 7 -> 2;
                case 4, 8 -> 3;
                case 5 -> 4;
                default -> 0;
            };
            boolean hold = gesture == 2 || gesture == 6 || gesture == 7 || gesture == 8 || gesture == 11;
            float dot = 3.2f * unit;
            float x = 2 * unit;
            float y = getHeight() / 2f;
            for (int i = 0; i < taps; i++) {
                canvas.drawCircle(x + dot, y, dot, mark);
                x += dot * 2 + 3 * unit;
            }
            if (hold) {
                float length = gesture == 11 ? 30 * unit : 16 * unit;
                canvas.drawRoundRect(x, y - dot, x + length, y + dot, dot, dot, mark);
            }
        }
    }
}
