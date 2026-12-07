package io.github.ricardodacp.kronabyunofficial;

import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

final class HandCalibration {
    private record Hand(int face, int index, String title) { }

    private final PulseUi ui;
    private final SettingsUi settings;
    private final WatchExtras extras;
    private final List<Hand> hands = new ArrayList<>();
    private Dialog dialog;
    private TextView next;
    private TextView exit;
    private TextView instruction;
    private TextView step;
    private TextView status;
    private Wheel wheel;
    private int selected;
    private int pending;
    private boolean writing;
    private boolean closed;

    /** {@code hours}: each dial's hour position on the watch, or -1 (see {@link WatchModels#faceHours}). */
    HandCalibration(SettingsUi settings, WatchExtras extras, int[] hours) {
        this.settings = settings;
        this.ui = settings.ui;
        this.extras = extras;
        List<Integer> faces = extras.calibrationHands();
        for (int face = 0; face < faces.size(); face++) {
            int hour = face < hours.length ? hours[face] : -1;
            if (faces.get(face) == 2) hands.add(new Hand(face, 1, title(face, hour, Text.get(R.string.calibration_minute_hand))));
            hands.add(new Hand(face, 0, title(face, hour, Text.get(faces.get(face) == 2 ? R.string.calibration_hour_hand : R.string.calibration_hand))));
        }
    }

    private static String title(int face, int hour, String hand) {
        String dial = face == 0 || hour >= 0 ? WatchSettings.faceName(face, hour) : Text.get(R.string.calibration_dial, face);
        return dial + " · " + hand;
    }

    void show() {
        LinearLayout form = settings.sheetHeader(Text.get(R.string.calibrate_hands), null);
        step = ui.text("", 13, PulseUi.SLATE, true);
        step.setGravity(Gravity.CENTER);
        ui.full(form, step);
        instruction = ui.text("", 15, PulseUi.INK, true);
        instruction.setGravity(Gravity.CENTER);
        ui.full(form, instruction);
        TextView hint = ui.text(Text.get(R.string.calibration_hint), 14, PulseUi.SLATE, false);
        hint.setGravity(Gravity.CENTER);
        ui.full(form, hint);
        ui.gap(form, 10);
        wheel = new Wheel();
        ui.full(form, wheel);
        LinearLayout fine = ui.row();
        ui.weight(fine, ui.secondary(Text.get(R.string.calibration_back), () -> adjust(-1)));
        ui.space(fine, 8);
        ui.weight(fine, ui.secondary(Text.get(R.string.calibration_forward), () -> adjust(1)));
        ui.full(form, fine);
        status = ui.text("", 13, PulseUi.SLATE, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.full(form, status);
        dialog = ui.sheet(form);
        LinearLayout actions = ui.row();
        exit = ui.secondary(Text.get(R.string.leave), dialog::dismiss);
        ui.weight(actions, exit);
        ui.space(actions, 8);
        next = ui.primary(Text.get(R.string.next), () -> {
            if (extras.calibrationHands().isEmpty()) {
                failed();
                return;
            }
            if (selected == hands.size() - 1) dialog.dismiss();
            else {
                selected++;
                wheel.reset();
                update();
            }
        });
        ui.weight(actions, next);
        ui.gap(form, 8);
        ui.full(form, actions);
        dialog.setOnDismissListener(ignored -> {
            closed = true;
            extras.endCalibration();
        });
        update();
        dialog.show();
    }

    private void update() {
        step.setText(Text.get(R.string.n_of_m, selected + 1, hands.size()));
        instruction.setText(hands.get(selected).title());
        next.setText(Text.get(selected == hands.size() - 1 ? R.string.finish : R.string.next));
        next.setEnabled(!writing && pending == 0);
        exit.setEnabled(!writing && pending == 0);
    }

    private void adjust(int steps) {
        if (steps == 0 || closed) return;
        pending += steps;
        flush();
    }

    private void flush() {
        if (writing || pending == 0 || closed) return;
        Hand hand = hands.get(selected);
        int step = Math.abs(pending) >= 10 ? Integer.signum(pending) * 10 : Integer.signum(pending);
        pending -= step;
        writing = true;
        status.setText(Text.get(R.string.calibration_adjusting));
        update();
        if (!extras.moveCalibrationHand(hand.face(), hand.index(), step, success -> {
            if (closed) return;
            writing = false;
            if (!success) {
                failed();
            } else if (pending != 0) {
                flush();
            } else {
                status.setText("");
                update();
            }
        })) failed();
    }

    private void failed() {
        pending = 0;
        writing = false;
        status.setText(Text.get(R.string.calibration_failed));
        update();
    }

    static double deltaDegrees(double before, double after) {
        return ((after - before + 540) % 360) - 180;
    }

    private final class Wheel extends View {
        private static final double DEGREES_PER_STEP = 6.0;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int pointer = MotionEvent.INVALID_POINTER_ID;
        private double angle;
        private double rotation;
        private double remainder;
        private boolean trackingAngle;

        Wheel() {
            super(ui.context);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void reset() {
            rotation = remainder = 0;
            invalidate();
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            setMeasuredDimension(MeasureSpec.getSize(widthSpec), Math.min(ui.dp(232), MeasureSpec.getSize(widthSpec)));
        }

        @Override protected void onDraw(Canvas canvas) {
            float x = getWidth() / 2f, y = getHeight() / 2f;
            float radius = Math.min(x, y) - ui.dp(10);
            if (radius <= 0) return;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(PulseUi.NAVY);
            canvas.drawCircle(x, y, radius, paint);
            canvas.save();
            canvas.rotate((float) rotation, x, y);
            for (int mark = 0; mark < 60; mark++) {
                paint.setColor(mark % 5 == 0 ? PulseUi.PRIMARY : PulseUi.ON_NAVY_MUTED);
                paint.setStrokeWidth(ui.dp(mark % 5 == 0 ? 2 : 1));
                canvas.drawLine(x, y - radius * .92f, x, y - radius * (mark % 5 == 0 ? .73f : .83f), paint);
                canvas.rotate(6, x, y);
            }
            paint.setColor(PulseUi.PRIMARY);
            canvas.drawCircle(x, y - radius * .61f, ui.dp(4), paint);
            canvas.restore();
            paint.setColor(PulseUi.NAVY_SOFT);
            canvas.drawCircle(x, y, radius * .5f, paint);
            paint.setColor(PulseUi.ON_NAVY);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(ui.dp(25));
            canvas.drawText("↶   ↷", x, y - (paint.ascent() + paint.descent()) / 2, paint);
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                double radius = Math.min(getWidth(), getHeight()) / 2.0;
                double touch = Math.hypot(event.getX() - getWidth() / 2.0, event.getY() - getHeight() / 2.0);
                if (touch < radius * .44 || touch > radius) return false;
                pointer = event.getPointerId(0);
                angle = angle(event, 0);
                trackingAngle = true;
                getParent().requestDisallowInterceptTouchEvent(true);
                return true;
            }
            if (pointer == MotionEvent.INVALID_POINTER_ID) return false;
            int index = event.findPointerIndex(pointer);
            if (action == MotionEvent.ACTION_MOVE && index >= 0) {
                double distance = Math.hypot(event.getX(index) - getWidth() / 2.0, event.getY(index) - getHeight() / 2.0);
                if (distance < Math.min(getWidth(), getHeight()) * .18) {
                    trackingAngle = false;
                    return true;
                }
                double next = angle(event, index);
                if (trackingAngle) {
                    double change = deltaDegrees(angle, next);
                    rotation = (rotation + change) % 360;
                    remainder += change;
                    int steps = (int) (remainder / DEGREES_PER_STEP);
                    remainder -= steps * DEGREES_PER_STEP;
                    adjust(steps);
                    invalidate();
                }
                angle = next;
                trackingAngle = true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL
                    || action == MotionEvent.ACTION_POINTER_UP && event.getPointerId(event.getActionIndex()) == pointer) {
                pointer = MotionEvent.INVALID_POINTER_ID;
                getParent().requestDisallowInterceptTouchEvent(false);
            }
            return true;
        }

        private double angle(MotionEvent event, int index) {
            return Math.toDegrees(Math.atan2(event.getY(index) - getHeight() / 2.0, event.getX(index) - getWidth() / 2.0));
        }
    }
}
