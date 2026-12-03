package pt.ricardo.pulsowatch;

import android.app.AlertDialog;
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
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.function.IntConsumer;

final class ActivityDashboard {
    private static final Locale PORTUGUESE = Locale.forLanguageTag("pt-PT");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM", PORTUGUESE);
    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", PORTUGUESE);
    private final PulseUi ui;
    private final StepHistory history;
    private final Runnable editGoal;
    private final Runnable connect;
    private final NumberFormat number = NumberFormat.getIntegerInstance(PORTUGUESE);
    private StepHistory.Period period = StepHistory.Period.WEEK;
    private LocalDate date = LocalDate.now();
    private Object lastState;

    ActivityDashboard(PulseUi ui, StepHistory history, Runnable editGoal, Runnable connect) {
        this.ui = ui;
        this.history = history;
        this.editGoal = editGoal;
        this.connect = connect;
    }

    void reset() { lastState = null; }

    void render(LinearLayout parent, String watch, WatchService service) {
        LocalDate today = LocalDate.now();
        boolean ready = service != null && service.ready();
        WatchActivity activity = ready ? service.activity() : null;
        int goal = history.goal(watch);
        Integer steps = history.steps(watch, today);
        List<StepHistory.Day> days = StepHistory.days(period, date, day -> history.steps(watch, day));
        boolean canSync = activity != null && activity.canSync();
        boolean syncing = canSync && activity.syncing();
        String status = canSync ? activity.status() : ready ? "Este relógio não permite ler os passos." : "Liga o relógio para atualizar os passos.";
        var state = java.util.Arrays.asList(watch, today, date, period, goal, steps, days, ready, canSync, syncing, status);
        if (state.equals(lastState)) return;
        lastState = state;
        parent.removeAllViews();

        ui.gap(parent, 18);
        TextView title = ui.display("Atividade", 34, PulseUi.INK);
        title.setAccessibilityHeading(true);
        ui.full(parent, title);
        ui.gap(parent, 12);
        // A successful sync is a fact about today's steps, so it lives in their card; problems stay below it.
        boolean synced = status.startsWith("Sincronizado");
        todayCard(parent, steps, goal, synced ? status : null);
        ui.gap(parent, 10);
        if (!status.isEmpty() && !synced) ui.full(parent, ui.text(status, 13, PulseUi.SLATE, false));
        LinearLayout actions = ui.row();
        if (canSync) {
            TextView sync = ui.secondary(syncing ? "A sincronizar…" : "Sincronizar", () -> activity.sync(true));
            sync.setEnabled(!syncing);
            ui.weight(actions, sync);
            ui.space(actions, 8);
        } else if (!ready) {
            ui.weight(actions, ui.secondary("Ligar relógio", connect));
            ui.space(actions, 8);
        }
        ui.weight(actions, ui.secondary("Editar meta", editGoal));
        ui.gap(parent, 8);
        ui.full(parent, actions);
        ui.gap(parent, 20);

        LinearLayout filters = ui.segmented(new String[]{"Dia", "Semana", "Mês"}, null, period.ordinal(), choice -> {
            period = StepHistory.Period.values()[choice];
            render(parent, watch, WatchService.active());
        });
        ui.full(parent, filters);
        ui.gap(parent, 10);
        historyCard(parent, watch, days, goal, today);
    }

    private void todayCard(LinearLayout parent, Integer steps, int goal, String synced) {
        LinearLayout card = ui.card(PulseUi.NAVY);
        LinearLayout line = ui.row();
        LinearLayout text = ui.column();
        ui.full(text, ui.text("Passos de hoje", 15, PulseUi.ON_NAVY_MUTED, true));
        ui.full(text, ui.numeral(steps == null ? "—" : number.format(steps), 43, PulseUi.ON_NAVY));
        ui.full(text, ui.text("Meta de " + number.format(goal) + " passos", 13, PulseUi.ON_NAVY_MUTED, false));
        ui.weight(line, text);
        double progress = steps == null ? 0 : (double) steps / goal;
        LinearLayout ring = new LinearLayout(ui.context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF arc = new RectF();
            { setWillNotDraw(false); }

            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float inset = ui.dp(8);
                arc.set(inset, inset, getWidth() - inset, getHeight() - inset);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(ui.dp(7));
                paint.setStrokeCap(Paint.Cap.ROUND);
                paint.setColor(PulseUi.NAVY_SOFT);
                canvas.drawOval(arc, paint);
                if (progress > 0) {
                    paint.setColor(progress >= 1 ? PulseUi.SIGNAL : PulseUi.PRIMARY);
                    canvas.drawArc(arc, -90, (float) Math.min(progress * 360, 360), false, paint);
                }
            }
        };
        ring.setGravity(Gravity.CENTER);
        ring.addView(ui.text(steps == null ? "—" : progress >= 10 ? "999+%" : number.format(Math.round(progress * 100)) + "%", 17, PulseUi.ON_NAVY, true));
        line.addView(ring, new LinearLayout.LayoutParams(ui.dp(84), ui.dp(84)));
        ui.full(card, line);
        if (steps != null) {
            ui.gap(card, 9);
            ui.full(card, ui.text(steps >= goal ? "Meta atingida" : "Faltam " + number.format(goal - steps) + " passos",
                    14, steps >= goal ? PulseUi.SIGNAL : PulseUi.ON_NAVY, true));
        }
        if (synced != null) {
            ui.gap(card, 4);
            ui.full(card, ui.text(synced, 13, PulseUi.ON_NAVY_MUTED, false));
        }
        ui.full(parent, card);
    }

    private void historyCard(LinearLayout parent, String watch, List<StepHistory.Day> days, int goal, LocalDate today) {
        LinearLayout card = ui.card(PulseUi.SURFACE);
        LinearLayout header = ui.row();
        View back = arrow(false, "Período anterior", () -> changePeriod(parent, watch, -1));
        View next = arrow(true, "Período seguinte", () -> changePeriod(parent, watch, 1));
        next.setEnabled(period.start(date).isBefore(period.start(today)));
        next.setAlpha(next.isEnabled() ? 1f : .38f);
        header.addView(back, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        String label = switch (period) {
            case DAY -> date.equals(today) ? "Hoje, " + DATE.format(date) : DATE.format(date);
            case WEEK -> DATE.format(days.get(0).date()) + " – " + DATE.format(days.get(6).date());
            case MONTH -> MONTH.format(date);
        };
        TextView range = ui.text(label, 15, PulseUi.INK, true);
        range.setGravity(Gravity.CENTER);
        range.setAccessibilityHeading(true);
        ui.weight(header, range);
        header.addView(next, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        ui.full(card, header);
        StepHistory.Summary summary = StepHistory.summarize(days, goal);
        ui.gap(card, 6);
        if (period == StepHistory.Period.DAY) {
            Integer steps = days.get(0).steps();
            ui.full(card, ui.numeral(steps == null ? "—" : number.format(steps) + " passos", 29, PulseUi.INK));
            android.widget.ProgressBar bar = new android.widget.ProgressBar(ui.context, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(goal);
            bar.setProgress(steps == null ? 0 : Math.min(steps, goal));
            bar.setVisibility(steps == null ? View.GONE : View.VISIBLE);
            ui.full(card, bar);
            ui.full(card, ui.text(detail(steps, goal), 14, PulseUi.SLATE, false));
        } else {
            ui.full(card, ui.numeral(summary.recorded() == 0 ? "—" : number.format(summary.total()) + " passos", 30, PulseUi.INK));
            if (summary.recorded() > 0) {
                ui.full(card, ui.text(number.format(summary.average()) + " por dia registado · Meta atual em "
                        + summary.met() + "/" + summary.recorded() + " dias", 13, PulseUi.SLATE, false));
            }
            ui.gap(card, 9);
            BarChart chart = new BarChart(days, goal);
            card.addView(chart, new LinearLayout.LayoutParams(-1, ui.dp(144)));
            ui.full(card, ui.text("Linha tracejada · Meta diária  |  Traço cinzento · Sem dados", 12, PulseUi.SLATE, false));
            ui.gap(card, 7);
            ui.full(card, ui.secondary("Ver valores por dia", () -> showDays(days, goal)));
        }
        ui.full(parent, card);
    }

    private void showDays(List<StepHistory.Day> days, int goal) {
        String[] values = days.stream().map(day -> DATE.format(day.date()) + " · " + detail(day.steps(), goal)).toArray(String[]::new);
        new AlertDialog.Builder(ui.context).setTitle("Passos por dia").setItems(values, (dialog, index) -> showDay(days.get(index), goal))
                .setPositiveButton("Fechar", null).show();
    }

    private void showDay(StepHistory.Day day, int goal) {
        new AlertDialog.Builder(ui.context).setTitle(DATE.format(day.date())).setMessage(detail(day.steps(), goal))
                .setPositiveButton("Fechar", null).show();
    }

    private String detail(Integer steps, int goal) {
        if (steps == null) return "Sem registo";
        return number.format(steps) + " passos · " + (steps >= goal ? "Meta atingida" : "Faltam " + number.format(goal - steps));
    }

    /** A round tonal icon button for stepping through periods. */
    private View arrow(boolean forward, String label, Runnable action) {
        View button = new SettingsUi(ui).icon(forward ? SettingsUi.Icon.NEXT : SettingsUi.Icon.BACK, PulseUi.INK, PulseUi.SURFACE_HIGH);
        button.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PulseUi.RIPPLE),
                ui.shape(PulseUi.SURFACE_HIGH, 24, android.graphics.Color.TRANSPARENT), null));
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

        @Override protected void onDraw(Canvas canvas) {
            float base = getHeight() - ui.dp(23);
            float top = ui.dp(9);
            float width = getWidth() / (float) days.size();
            float goalY = base - (base - top) * ((float) goal / scale);
            paint.setColor(PulseUi.BRASS);
            paint.setStrokeWidth(ui.dp(1));
            paint.setPathEffect(new android.graphics.DashPathEffect(new float[]{ui.dp(4), ui.dp(3)}, 0));
            canvas.drawLine(0, goalY, getWidth(), goalY, paint);
            paint.setPathEffect(null);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(ui.dp(11));
            for (int i = 0; i < days.size(); i++) {
                StepHistory.Day day = days.get(i);
                float x = width * (i + .5f);
                float half = Math.min(ui.dp(12), width * .32f);
                Integer count = day.steps();
                paint.setColor(count == null ? PulseUi.STEEL : count >= goal ? PulseUi.SIGNAL : PulseUi.NAVY_SOFT);
                float height = count == null ? ui.dp(2) : Math.max(ui.dp(4), (base - top) * ((float) count / scale));
                column.set(x - half, base - height, x + half, base);
                canvas.drawRoundRect(column, ui.dp(3), ui.dp(3), paint);
                if (days.size() == 7 || i % 5 == 0 && i < days.size() - 3 || i == days.size() - 1) {
                    paint.setColor(PulseUi.SLATE);
                    canvas.drawText(Integer.toString(day.date().getDayOfMonth()), x, getHeight() - ui.dp(5), paint);
                }
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_UP) {
                selected = Math.min(days.size() - 1, Math.max(0, (int) (event.getX() * days.size() / getWidth())));
            }
            return super.onTouchEvent(event);
        }

        @Override public boolean performClick() {
            super.performClick();
            showDay(days.get(selected), goal);
            return true;
        }
    }
}
