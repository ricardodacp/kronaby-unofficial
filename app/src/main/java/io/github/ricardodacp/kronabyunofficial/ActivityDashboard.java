package io.github.ricardodacp.kronabyunofficial;

import android.app.AlertDialog;
import android.icu.text.DateIntervalFormat;
import android.icu.util.DateInterval;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.AbsoluteSizeSpan;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DecimalStyle;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

final class ActivityDashboard {
    private final DateTimeFormatter dayFormat;
    private final DateTimeFormatter monthFormat;
    private final DateIntervalFormat rangeFormat;
    private final NumberFormat number;
    private final NumberFormat percent;
    private final PulseUi ui;
    private final StepHistory history;
    private final Runnable editGoal;
    private final Runnable connect;
    private StepHistory.Period period = StepHistory.Period.WEEK;
    private LocalDate date = LocalDate.now();
    private Object lastState;

    ActivityDashboard(PulseUi ui, StepHistory history, Runnable editGoal, Runnable connect) {
        this.ui = ui;
        this.history = history;
        this.editGoal = editGoal;
        this.connect = connect;
        Locale locale = ui.context.getResources().getConfiguration().getLocales().get(0);
        number = NumberFormat.getIntegerInstance(locale);
        percent = NumberFormat.getPercentInstance(locale);
        dayFormat = dateFormat(locale, "MMMd");
        monthFormat = dateFormat(locale, "yMMMM");
        rangeFormat = DateIntervalFormat.getInstance("MMMd", locale);
        rangeFormat.setTimeZone(android.icu.util.TimeZone.getTimeZone("UTC"));
    }

    private static DateTimeFormatter dateFormat(Locale locale, String skeleton) {
        String pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, skeleton);
        return DateTimeFormatter.ofPattern(pattern, locale).withDecimalStyle(DecimalStyle.of(locale));
    }

    private String range(LocalDate start, LocalDate end) {
        long first = start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        long last = end.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        return rangeFormat.format(new DateInterval(first, last), new StringBuffer(), new java.text.FieldPosition(0)).toString();
    }

    void reset() { lastState = null; }

    private Runnable healthExport;

    /** Shows «Enviar para o Health Connect» under the history, where the phone has it. */
    void onHealthExport(Runnable export) { healthExport = export; }

    void render(LinearLayout parent, String watch, WatchService service) {
        LocalDate today = LocalDate.now();
        boolean ready = service != null && service.ready();
        WatchActivity activity = ready ? service.activity() : null;
        int goal = history.goal(watch);
        Integer steps = history.steps(watch, today);
        List<StepHistory.Day> days = StepHistory.days(period, date, day -> history.steps(watch, day));
        boolean canSync = activity != null && activity.canSync();
        boolean syncing = canSync && activity.syncing();
        String status = canSync ? activity.status() : Text.get(ready ? R.string.steps_unreadable : R.string.steps_connect);
        var state = java.util.Arrays.asList(watch, today, date, period, goal, steps, days, ready, canSync, syncing, status);
        if (state.equals(lastState)) return;
        lastState = state;
        parent.removeAllViews();

        ui.gap(parent, 18);
        ui.gap(parent, 10);
        TextView title = ui.dot(Text.get(R.string.activity_title), 38, PulseUi.INK);
        title.setAccessibilityHeading(true);
        title.setPaddingRelative(ui.dp(2), 0, 0, 0);
        ui.full(parent, title);
        ui.gap(parent, 18);
        // A successful sync is a fact about today's steps, so it lives in their card; problems stay below it.
        boolean synced = canSync && activity.synced();
        todayCard(parent, steps, goal, synced ? status : null);
        ui.gap(parent, 10);
        if (!status.isEmpty() && !synced) ui.full(parent, ui.text(status, 13, PulseUi.DIM, false));
        LinearLayout actions = ui.row();
        if (canSync) {
            TextView sync = ui.secondary(Text.get(syncing ? R.string.syncing : R.string.sync), () -> activity.sync(true));
            sync.setEnabled(!syncing);
            ui.weight(actions, sync);
            ui.space(actions, 8);
        } else if (!ready) {
            ui.weight(actions, ui.secondary(Text.get(R.string.connect_watch), connect));
            ui.space(actions, 8);
        }
        ui.weight(actions, ui.secondary(Text.get(R.string.edit_goal), editGoal));
        ui.gap(parent, 8);
        ui.full(parent, actions);
        ui.gap(parent, 20);

        LinearLayout filters = ui.segmented(new String[]{Text.get(R.string.period_day), Text.get(R.string.period_week), Text.get(R.string.period_month)}, null, period.ordinal(), choice -> {
            period = StepHistory.Period.values()[choice];
            render(parent, watch, WatchService.active());
        });
        ui.full(parent, filters);
        ui.gap(parent, 10);
        historyCard(parent, watch, days, goal, today);
        if (healthExport != null) {
            ui.gap(parent, 12);
            ui.full(parent, ui.secondary(Text.get(R.string.health_send), healthExport));
            ui.gap(parent, 6);
            ui.full(parent, ui.text(Text.get(R.string.health_send_help), 13, PulseUi.DIM, false));
        }
    }

    /**
     * Today's steps as an instrument: the count in dot matrix beside a dial of 40 ticks that light toward the goal,
     * like the minute track of a watch.
     */
    private void todayCard(LinearLayout parent, Integer steps, int goal, String synced) {
        LinearLayout card = ui.card(PulseUi.SURFACE);
        LinearLayout line = ui.row();
        LinearLayout text = ui.column();
        ui.full(text, ui.kicker(Text.get(R.string.steps_today), PulseUi.DIM));
        ui.gap(text, 10);
        TextView count = ui.numeral(steps == null ? "—" : number.format(steps), 46, PulseUi.INK);
        ui.full(text, count);
        ui.gap(text, 8);
        ui.full(text, ui.mono(Text.get(R.string.goal_value, number.format(goal)), 12, PulseUi.DIM, false));
        ui.weight(line, text);
        double progress = steps == null ? 0 : (double) steps / goal;
        LinearLayout ring = new LinearLayout(ui.context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            { setWillNotDraw(false); }

            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float cx = getWidth() / 2f, cy = getHeight() / 2f;
                float outer = Math.min(cx, cy) - ui.dp(2);
                float inner = outer - ui.dp(9);
                int lit = (int) Math.round(Math.min(1, progress) * 40);
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setStrokeWidth(ui.dp(2));
                for (int i = 0; i < 40; i++) {
                    double a = Math.toRadians(i * 9);
                    float sin = (float) Math.sin(a), cos = (float) Math.cos(a);
                    paint.setColor(i < lit ? PulseUi.INK : PulseUi.SURFACE_HIGH);
                    float from = i % 10 == 0 ? inner - ui.dp(3) : inner;
                    canvas.drawLine(cx + sin * from, cy - cos * from, cx + sin * outer, cy - cos * outer, paint);
                }
            }
        };
        ring.setGravity(Gravity.CENTER);
        TextView percentage = ui.mono(steps == null ? "—" : progress >= 10
                ? Text.get(R.string.steps_percent_over, percent.format(9.99)) : percent.format(progress), 15, PulseUi.INK, true);
        ring.addView(percentage);
        line.addView(ring, new LinearLayout.LayoutParams(ui.dp(92), ui.dp(92)));
        ui.full(card, line);
        if (steps != null) {
            ui.gap(card, 14);
            card.addView(ui.rule(), new LinearLayout.LayoutParams(-1, ui.dp(1)));
            ui.gap(card, 12);
            TextView state = ui.text(steps >= goal ? Text.get(R.string.goal_reached) : Text.plural(R.plurals.steps_to_go, goal - steps, number.format(goal - steps)), 14, PulseUi.INK, true);
            if (steps >= goal) {
                state.setCompoundDrawablesRelativeWithIntrinsicBounds(ui.check(PulseUi.INK, 18), null, null, null);
                state.setCompoundDrawablePadding(ui.dp(6));
            }
            ui.full(card, state);
        }
        if (synced != null) {
            ui.gap(card, 4);
            ui.full(card, ui.mono(synced, 12, PulseUi.DIM, false));
        }
        ui.full(parent, card);
    }

    private void historyCard(LinearLayout parent, String watch, List<StepHistory.Day> days, int goal, LocalDate today) {
        LinearLayout card = ui.card(PulseUi.SURFACE);
        LinearLayout header = ui.row();
        View back = arrow(false, Text.get(R.string.period_previous), () -> changePeriod(parent, watch, -1));
        View next = arrow(true, Text.get(R.string.period_next), () -> changePeriod(parent, watch, 1));
        next.setEnabled(period.start(date).isBefore(period.start(today)));
        next.setAlpha(next.isEnabled() ? 1f : .38f);
        header.addView(back, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        String label = switch (period) {
            case DAY -> date.equals(today) ? Text.get(R.string.today_date, dayFormat.format(date)) : dayFormat.format(date);
            case WEEK -> range(days.get(0).date(), days.get(6).date());
            case MONTH -> monthFormat.format(date);
        };
        TextView range = ui.mono(label, 13, PulseUi.INK, true);
        range.setAllCaps(true);
        range.setLetterSpacing(0.08f);
        range.setGravity(Gravity.CENTER);
        range.setAccessibilityHeading(true);
        ui.weight(header, range);
        header.addView(next, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        ui.full(card, header);
        StepHistory.Summary summary = StepHistory.summarize(days, goal);
        ui.gap(card, 6);
        if (period == StepHistory.Period.DAY) {
            Integer steps = days.get(0).steps();
            figure(card, steps == null ? null : steps.longValue());
            PulseUi.Meter bar = new PulseUi.Meter(ui.context, 20, -1);
            bar.setLevel(steps == null ? -1 : (int) Math.min(100, steps * 100L / Math.max(1, goal)));
            bar.setVisibility(steps == null ? View.GONE : View.VISIBLE);
            LinearLayout.LayoutParams barSize = new LinearLayout.LayoutParams(-1, ui.dp(10));
            barSize.topMargin = ui.dp(12);
            barSize.bottomMargin = ui.dp(10);
            card.addView(bar, barSize);
            ui.full(card, ui.text(detail(steps, goal), 14, PulseUi.DIM, false));
        } else {
            figure(card, summary.recorded() == 0 ? null : summary.total());
            if (summary.recorded() > 0) {
                ui.gap(card, 6);
                ui.full(card, ui.text(Text.get(R.string.steps_period_summary, number.format(summary.average()),
                        summary.met() + "/" + summary.recorded()), 13, PulseUi.DIM, false));
            }
            ui.gap(card, 9);
            BarChart chart = new BarChart(days, goal);
            card.addView(chart, new LinearLayout.LayoutParams(-1, ui.dp(144)));
            ui.full(card, ui.mono(Text.get(R.string.steps_chart_legend), 11, PulseUi.DIM, false));
            ui.gap(card, 7);
            ui.full(card, ui.secondary(Text.get(R.string.steps_show_days), () -> showDays(days, goal)));
        }
        ui.full(parent, card);
    }

    /** The localized count can place its unit before or after the readout. */
    private void figure(LinearLayout card, Long steps) {
        if (steps == null) {
            ui.full(card, ui.numeral("—", 32, PulseUi.INK));
            return;
        }
        String digits = number.format(steps);
        String label = stepCount(steps);
        TextView view = ui.mono("", 12, PulseUi.DIM, false);
        SpannableString styled = new SpannableString(label);
        int start = label.indexOf(digits);
        if (start >= 0) {
            int end = start + digits.length();
            int size = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 32, view.getResources().getDisplayMetrics()));
            styled.setSpan(new TypefaceSpan(PulseUi.dotTypeface(digits)), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            styled.setSpan(new AbsoluteSizeSpan(size), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            styled.setSpan(new android.text.style.ForegroundColorSpan(PulseUi.INK), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        view.setText(styled);
        ui.full(card, view);
    }

    private String stepCount(long steps) {
        return Text.plural(R.plurals.steps_value, (int) Math.min(Integer.MAX_VALUE, steps), number.format(steps));
    }

    private void showDays(List<StepHistory.Day> days, int goal) {
        String[] values = days.stream().map(day -> dayFormat.format(day.date()) + " · " + detail(day.steps(), goal)).toArray(String[]::new);
        new AlertDialog.Builder(ui.context).setTitle(Text.get(R.string.steps_per_day)).setItems(values, (dialog, index) -> showDay(days.get(index), goal))
                .setPositiveButton(Text.get(R.string.close), null).show();
    }

    private void showDay(StepHistory.Day day, int goal) {
        new AlertDialog.Builder(ui.context).setTitle(dayFormat.format(day.date())).setMessage(detail(day.steps(), goal))
                .setPositiveButton(Text.get(R.string.close), null).show();
    }

    private String detail(Integer steps, int goal) {
        if (steps == null) return Text.get(R.string.steps_no_record);
        return stepCount(steps) + " · "
                + (steps >= goal ? Text.get(R.string.goal_reached) : Text.get(R.string.steps_missing, number.format(goal - steps)));
    }

    /** A round hairline icon button for stepping through periods. */
    private View arrow(boolean forward, String label, Runnable action) {
        View button = new SettingsUi(ui).icon(forward ? SettingsUi.Icon.NEXT : SettingsUi.Icon.BACK, PulseUi.INK, android.graphics.Color.TRANSPARENT);
        button.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PulseUi.RIPPLE),
                ui.shape(android.graphics.Color.TRANSPARENT, 24, PulseUi.OUTLINE), null));
        PulseUi.press(button);
        button.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        button.setContentDescription(label);
        button.setFocusable(true);
        button.setClickable(true);
        button.setOnClickListener(v -> action.run());
        return button;
    }

    private void changePeriod(LinearLayout parent, String watch, int direction) {
        date = period.start(period.shift(period.start(date), direction));
        render(parent, watch, WatchService.active());
    }

    private final class BarChart extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF column = new RectF();
        private final List<StepHistory.Day> days;
        private final int goal;
        private final int scale;
        private int selected;

        BarChart(List<StepHistory.Day> days, int goal) {
            super(ui.context);
            this.days = days;
            this.goal = goal;
            this.scale = Math.max(goal, days.stream().filter(day -> day.steps() != null).mapToInt(StepHistory.Day::steps).max().orElse(0));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            setClickable(true);
        }

        /** Columns built from stacked cells, like a segmented gauge; days at the goal are full ink, others dimmed. */
        @Override protected void onDraw(Canvas canvas) {
            float base = getHeight() - ui.dp(23);
            float top = ui.dp(9);
            float width = getWidth() / (float) days.size();
            float cell = ui.dp(3);
            float gap = ui.dp(2);
            float goalY = base - (base - top) * ((float) goal / scale);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(PulseUi.DIM);
            paint.setStrokeWidth(ui.dpf(1.5f));
            paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{0.1f, ui.dp(4)}, 0));
            canvas.drawLine(ui.dp(2), goalY, getWidth() - ui.dp(2), goalY, paint);
            paint.setPathEffect(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(ui.dp(10));
            paint.setTypeface(PulseUi.MONO);
            for (int i = 0; i < days.size(); i++) {
                StepHistory.Day day = days.get(i);
                float x = width * (dayIndex(i) + .5f);
                float half = Math.max(ui.dpf(1.5f), Math.min(ui.dp(10), width * .3f));
                Integer count = day.steps();
                if (count == null) {
                    paint.setColor(PulseUi.FAINT);
                    canvas.drawCircle(x, base - ui.dp(2), ui.dpf(1.5f), paint);
                } else {
                    paint.setColor(count >= goal ? PulseUi.INK : PulseUi.alpha(PulseUi.INK, 0.45f));
                    float height = Math.max(cell, (base - top) * ((float) count / scale));
                    int cells = Math.max(1, Math.round((height + gap) / (cell + gap)));
                    for (int c = 0; c < cells; c++) {
                        float bottom = base - c * (cell + gap);
                        column.set(x - half, bottom - cell, x + half, bottom);
                        canvas.drawRoundRect(column, ui.dp(1), ui.dp(1), paint);
                    }
                }
                if (days.size() == 7 || i % 5 == 0 && i < days.size() - 3 || i == days.size() - 1) {
                    paint.setColor(PulseUi.DIM);
                    canvas.drawText(number.format(day.date().getDayOfMonth()), x, getHeight() - ui.dp(5), paint);
                }
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                int column = Math.min(days.size() - 1, Math.max(0, (int) (event.getX() * days.size() / getWidth())));
                selected = dayIndex(column);
            }
            return super.onTouchEvent(event);
        }

        private int dayIndex(int position) {
            return getLayoutDirection() == LAYOUT_DIRECTION_RTL ? days.size() - 1 - position : position;
        }

        @Override public boolean performClick() {
            super.performClick();
            showDay(days.get(selected), goal);
            return true;
        }
    }
}
