package pt.ricardo.pulsowatch;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;

import java.util.Set;
import java.util.function.IntConsumer;

/**
 * The white dial of the watch, used to choose where the hands point for an alert. Tap an hour to choose it.
 * Hours used by other alerts carry a small brass dot. Small and without numbers, it marks alerts in a list.
 */
final class DialPicker extends View {
    private static final int COPPER = 0xFFEC8A52;
    private static final int INK = 0xFF1E1F22;
    /** Dashed ring of an hour another alert uses; a dial grey, since the dial stays white in both themes. */
    private static final int TAKEN = 0xFF6F7A84;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean compact;
    private int position;
    private Set<Integer> taken = Set.of();
    private IntConsumer onChange;

    DialPicker(Context context, boolean compact) {
        super(context);
        this.compact = compact;
        text.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(INK);
        if (compact) setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        else setFocusable(true);
    }

    void setPosition(int hour) {
        position = hour;
        describe();
        invalidate();
    }

    void setTaken(Set<Integer> hours) {
        taken = hours;
        describe();
        invalidate();
    }

    private void describe() {
        if (position == 0) { setContentDescription("Ponteiros não se mexem"); return; }
        String text = "Ponteiros apontam " + (position == 1 ? "para a 1 hora" : "para as " + position + " horas");
        if (taken.contains(position)) text += ", hora que já tem outro alerta";
        setContentDescription(text);
    }

    void setOnChange(IntConsumer listener) {
        onChange = listener;
        setClickable(listener != null);
    }

    @Override protected void onDraw(Canvas canvas) {
        float r = Math.min(getWidth(), getHeight()) / 2f - (compact ? 1 : dp(6));
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;

        paint.setShader(null);
        paint.setColor(0xFFC3C9CE);
        if (!compact) paint.setShadowLayer(dp(6), 0, dp(3), 0x33000000);
        canvas.drawCircle(cx, cy, r, paint);
        paint.clearShadowLayer();
        paint.setColor(0xFFE6E9EC);
        canvas.drawCircle(cx, cy, r * 0.94f, paint);
        paint.setColor(0xFF000000);
        paint.setShader(new RadialGradient(cx - r * 0.2f, cy - r * 0.3f, r * 1.2f, 0xFFFFFFFF, 0xFFEDEFF1, Shader.TileMode.CLAMP));
        canvas.drawCircle(cx, cy, r * 0.86f, paint);
        paint.setShader(null);

        float numberRadius = r * 0.64f;
        float dotRadius = r * 0.79f;
        text.setTextSize(r * 0.2f);
        Paint.FontMetrics metrics = text.getFontMetrics();
        float middle = -(metrics.ascent + metrics.descent) / 2f;
        for (int hour = 1; hour <= 12; hour++) {
            double a = Math.toRadians(hour * 30);
            float sin = (float) Math.sin(a);
            float cos = (float) Math.cos(a);
            boolean chosen = hour == position;
            if (!compact) {
                if (chosen) {
                    paint.setColor(PulseUi.BRASS_PALE);
                    canvas.drawCircle(cx + sin * numberRadius, cy - cos * numberRadius, r * 0.15f, paint);
                    paint.setColor(PulseUi.BRASS);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(1.5f));
                    canvas.drawCircle(cx + sin * numberRadius, cy - cos * numberRadius, r * 0.15f, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
                boolean used = taken.contains(hour) && !chosen;
                if (used) {
                    // An hour another alert already uses: a ring round a faded numeral, explained by the legend under the dial.
                    paint.setColor(TAKEN);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(dp(1.5f));
                    paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{dp(3), dp(2.5f)}, 0));
                    canvas.drawCircle(cx + sin * numberRadius, cy - cos * numberRadius, r * 0.13f, paint);
                    paint.setPathEffect(null);
                    paint.setStyle(Paint.Style.FILL);
                }
                text.setColor(chosen ? INK : used ? 0xFF8A949C : 0xFF3C4148);
                text.setTypeface(Typeface.create("sans-serif", chosen ? Typeface.BOLD : Typeface.NORMAL));
                canvas.drawText(Integer.toString(hour), cx + sin * numberRadius, cy - cos * numberRadius + middle, text);
            }
            paint.setColor(INK);
            canvas.drawCircle(cx + sin * dotRadius, cy - cos * dotRadius, r * (compact ? 0.05f : 0.022f), paint);
        }

        if (position > 0) {
            float angle = position * 30f;
            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(angle);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setShadowLayer(dp(1.5f), dp(0.8f), dp(1.5f), 0x40000000);
            paint.setColor(0xFFA9B0B6);
            paint.setStrokeWidth(r * (compact ? 0.08f : 0.035f));
            canvas.drawLine(0, 0, 0, -r * (compact ? 0.74f : 0.46f), paint);
            paint.setColor(COPPER);
            paint.setStrokeWidth(r * (compact ? 0.1f : 0.045f));
            canvas.drawLine(0, 0, 0, -r * (compact ? 0.48f : 0.34f), paint);
            paint.clearShadowLayer();
            canvas.restore();
        } else if (!compact) {
            text.setTextSize(r * 0.11f);
            text.setColor(0xFF5A6774);
            text.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            canvas.drawText("Não mexer", cx, cy + r * 0.3f, text);
        }
        paint.setColor(0xFF9AA2A9);
        canvas.drawCircle(cx, cy, r * (compact ? 0.1f : 0.05f), paint);
    }

    @Override public boolean onTouchEvent(MotionEvent event) {
        if (onChange == null) return super.onTouchEvent(event);
        // The hour changes on a tap, or on a drag the scrolling page did not claim: a swipe that starts on the
        // dial to scroll the editor is taken by the ScrollView, which sends CANCEL, and leaves the hour alone.
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                downX = event.getX();
                downY = event.getY();
                dragging = false;
            }
            case MotionEvent.ACTION_MOVE -> {
                int slop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();
                if (!dragging && Math.hypot(event.getX() - downX, event.getY() - downY) > slop) dragging = true;
                if (dragging) pick(event);
            }
            case MotionEvent.ACTION_UP -> {
                pick(event);
                performClick();
            }
            default -> { }
        }
        return true;
    }

    private float downX, downY;
    private boolean dragging;

    private void pick(MotionEvent event) {
        float dx = event.getX() - getWidth() / 2f;
        float dy = event.getY() - getHeight() / 2f;
        if (Math.hypot(dx, dy) < Math.min(getWidth(), getHeight()) * 0.12f) return;
        double degrees = (Math.toDegrees(Math.atan2(dx, -dy)) + 360) % 360;
        int hour = (int) Math.round(degrees / 30.0) % 12;
        if (hour == 0) hour = 12;
        if (hour == position) return;
        setPosition(hour);
        performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
        sendAccessibilityEvent(AccessibilityEvent.TYPE_VIEW_SELECTED);
        onChange.accept(hour);
    }

    @Override public boolean performClick() {
        return super.performClick();
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
