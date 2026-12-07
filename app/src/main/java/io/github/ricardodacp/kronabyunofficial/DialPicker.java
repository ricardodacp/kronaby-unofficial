package io.github.ricardodacp.kronabyunofficial;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityEvent;

import java.util.Set;
import java.util.function.IntConsumer;

/**
 * A dial for choosing where the hands point for an alert. Tap or drag to an hour to choose it.
 * Hours used by other alerts carry a dotted ring. Small and without numbers, it marks alerts in a list.
 */
final class DialPicker extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final boolean compact;
    private int position;
    private Set<Integer> taken = Set.of();
    private IntConsumer onChange;

    DialPicker(Context context, boolean compact) {
        super(context);
        this.compact = compact;
        text.setTypeface(PulseUi.MONO);
        text.setTextAlign(Paint.Align.CENTER);
        text.setColor(PulseUi.INK);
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
        if (position == 0) { setContentDescription(Text.get(R.string.dial_hands_still)); return; }
        String text = Text.plural(R.plurals.dial_hands_point, position);
        if (taken.contains(position)) text += ", " + Text.get(R.string.dial_hour_taken);
        setContentDescription(text);
    }

    void setOnChange(IntConsumer listener) {
        onChange = listener;
        setClickable(listener != null);
    }

    /**
     * A dial control in the app's instrument style: a hairline case on the module tone, a ground-coloured dial with
     * a dot at every hour and mono numerals. The chosen hour inverts to an ink disc; an hour another alert uses gets a
     * dotted ring. The hand is a single ink baton.
     */
    @Override protected void onDraw(Canvas canvas) {
        float r = Math.min(getWidth(), getHeight()) / 2f - (compact ? 1 : dp(6));
        float cx = getWidth() / 2f;
        float cy = getHeight() / 2f;

        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PulseUi.SURFACE);
        canvas.drawCircle(cx, cy, r, paint);
        paint.setColor(PulseUi.BG);
        canvas.drawCircle(cx, cy, r * 0.88f, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(compact ? Math.max(1f, dp(1)) : dp(1.5f));
        paint.setColor(PulseUi.INK);
        canvas.drawCircle(cx, cy, r - paint.getStrokeWidth() / 2f, paint);
        paint.setStrokeWidth(dp(1));
        paint.setColor(PulseUi.alpha(PulseUi.INK, 0.3f));
        canvas.drawCircle(cx, cy, r * 0.88f, paint);
        paint.setStyle(Paint.Style.FILL);

        float numberRadius = r * 0.62f;
        float dotRadius = r * 0.78f;
        text.setTextSize(r * 0.17f);
        Paint.FontMetrics metrics = text.getFontMetrics();
        float middle = -(metrics.ascent + metrics.descent) / 2f;
        for (int hour = 1; hour <= 12; hour++) {
            double a = Math.toRadians(hour * 30);
            float sin = (float) Math.sin(a);
            float cos = (float) Math.cos(a);
            boolean chosen = hour == position;
            float x = cx + sin * numberRadius;
            float y = cy - cos * numberRadius;
            if (!compact) {
                boolean used = taken.contains(hour) && !chosen;
                if (chosen) {
                    paint.setColor(PulseUi.INK);
                    canvas.drawCircle(x, y, r * 0.14f, paint);
                } else if (used) {
                    // An hour another alert already uses: a dotted ring round a dimmed numeral, explained by the legend.
                    paint.setColor(PulseUi.OUTLINE);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeCap(Paint.Cap.ROUND);
                    paint.setStrokeWidth(dp(1.6f));
                    paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{0.1f, dp(4)}, 0));
                    canvas.drawCircle(x, y, r * 0.13f, paint);
                    paint.setPathEffect(null);
                    paint.setStyle(Paint.Style.FILL);
                }
                text.setColor(chosen ? PulseUi.ON_INK : used ? PulseUi.DIM : PulseUi.INK);
                text.setTypeface(chosen ? PulseUi.MONO_MEDIUM : PulseUi.MONO);
                canvas.drawText(Integer.toString(hour), x, y + middle, text);
            }
            paint.setColor(hour % 3 == 0 || compact ? PulseUi.INK : PulseUi.alpha(PulseUi.INK, 0.45f));
            canvas.drawCircle(cx + sin * dotRadius, cy - cos * dotRadius, r * (compact ? 0.05f : 0.02f), paint);
        }

        if (position > 0) {
            canvas.save();
            canvas.translate(cx, cy);
            canvas.rotate(position * 30f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(PulseUi.INK);
            paint.setStrokeWidth(r * (compact ? 0.09f : 0.035f));
            canvas.drawLine(0, 0, 0, -r * (compact ? 0.62f : 0.42f), paint);
            canvas.restore();
        } else if (!compact) {
            text.setTextSize(r * 0.09f);
            text.setColor(PulseUi.DIM);
            text.setTypeface(PulseUi.MONO_MEDIUM);
            text.setLetterSpacing(0.14f);
            canvas.drawText(Text.get(R.string.dial_still_label), cx, cy + r * 0.3f, text);
            text.setLetterSpacing(0f);
        }
        paint.setColor(PulseUi.INK);
        canvas.drawCircle(cx, cy, r * (compact ? 0.11f : 0.045f), paint);
        if (!compact) {
            paint.setColor(PulseUi.BG);
            canvas.drawCircle(cx, cy, r * 0.016f, paint);
        }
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
