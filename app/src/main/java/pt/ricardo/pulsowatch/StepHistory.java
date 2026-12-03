package pt.ricardo.pulsowatch;

import android.content.Context;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

final class StepHistory {
    static final int DEFAULT_GOAL = 7000;
    static final int WATCH_HISTORY_DAYS = 7;

    enum Period {
        DAY, WEEK, MONTH;

        LocalDate start(LocalDate day) {
            return switch (this) {
                case DAY -> day;
                case WEEK -> day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
                case MONTH -> day.withDayOfMonth(1);
            };
        }

        LocalDate end(LocalDate day) {
            return switch (this) {
                case DAY -> day;
                case WEEK -> start(day).plusDays(6);
                case MONTH -> day.withDayOfMonth(day.lengthOfMonth());
            };
        }

        LocalDate shift(LocalDate day, int amount) {
            return switch (this) {
                case DAY -> day.plusDays(amount);
                case WEEK -> day.plusWeeks(amount);
                case MONTH -> day.plusMonths(amount);
            };
        }
    }

    record Day(LocalDate date, Integer steps) { }

    record Summary(long total, int recorded, int met) {
        long average() { return recorded == 0 ? 0 : Math.round((double) total / recorded); }
    }

    private final PulsoDatabase database;

    StepHistory(Context context) {
        database = PulsoDatabase.get(context);
    }

    int goal(String watch) {
        Integer goal = database.goal(watch);
        return goal == null ? DEFAULT_GOAL : goal;
    }

    void setGoal(String watch, int goal) {
        database.saveGoal(watch, goal);
    }

    Integer steps(String watch, LocalDate date) {
        return database.steps(watch, date);
    }

    boolean save(String watch, LocalDate date, int count) {
        Integer old = steps(watch, date);
        if (old != null && old == count) return false;
        database.saveSteps(watch, date, count);
        return true;
    }

    static Integer decode(Object payload, LocalDate expected) {
        if (!(payload instanceof List<?> values) || (values.size() != 2 && values.size() != 4)) return null;
        for (Object value : values) {
            if (!(value instanceof Long field) || field < 0 || field > Integer.MAX_VALUE) return null;
        }
        if (!values.get(values.size() - 1).equals((long) expected.getDayOfMonth())) return null;
        return ((Long) values.get(0)).intValue();
    }

    static List<Day> days(Period period, LocalDate date, Function<LocalDate, Integer> lookup) {
        List<Day> days = new ArrayList<>();
        LocalDate end = period.end(date);
        for (LocalDate day = period.start(date); !day.isAfter(end); day = day.plusDays(1)) {
            days.add(new Day(day, lookup.apply(day)));
        }
        return days;
    }

    static Summary summarize(List<Day> days, int goal) {
        long total = 0;
        int recorded = 0;
        int met = 0;
        for (Day day : days) {
            if (day.steps() != null) {
                total += day.steps();
                recorded++;
                if (day.steps() >= goal) met++;
            }
        }
        return new Summary(total, recorded, met);
    }
}
