package io.github.ricardodacp.kronabyunofficial;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.Resources;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DecimalStyle;
import java.util.Locale;
import java.util.function.BiFunction;
import java.util.function.Supplier;

/**
 * The app's words, from {@code res/values/strings.xml} (English) and its translations, such as
 * {@code res/values-pt}. Code that has no Context at hand (records, enums, static helpers) reads them here.
 * {@link PulsoApp} installs the resources before any screen, service or receiver runs.
 */
final class Text {
    record Message(int id, Object... args) {
        String text() { return Text.get(id, args); }
    }

    private static volatile Context application;
    private static final ThreadLocal<Resources> override = new ThreadLocal<>();
    private static final java.util.Map<Locale, Resources> legacyResources = new java.util.concurrent.ConcurrentHashMap<>();
    /** Unit tests run without Android resources: they install a reader of the English XML instead. */
    private static volatile BiFunction<Integer, Integer, String> fallback;

    private Text() { }

    static void install(Context context) {
        application = context.getApplicationContext();
    }

    private static Resources resources() {
        Resources selected = override.get();
        Context context = application;
        return selected != null ? selected : context == null ? null : context.getResources();
    }

    static Locale locale() {
        Resources resources = resources();
        return resources == null ? Locale.ENGLISH : resources.getConfiguration().getLocales().get(0);
    }

    static String bidi(String value) {
        return application == null ? value : android.text.BidiFormatter.getInstance(locale()).unicodeWrap(value);
    }

    static String time(LocalTime value) {
        Locale locale = locale();
        Context context = application;
        if (context == null) return DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT).format(value);
        boolean hours24 = android.text.format.DateFormat.is24HourFormat(context);
        String pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, hours24 ? "Hm" : "hm");
        return DateTimeFormatter.ofPattern(pattern, locale).withDecimalStyle(DecimalStyle.of(locale)).format(value);
    }

    static String time(int minutes) {
        return time(LocalTime.ofSecondOfDay(Math.floorMod(minutes, 24 * 60) * 60L));
    }

    /** Looks up text from older app versions while migrating their unmarked, stored labels. */
    static <T> T inLocale(Locale locale, Supplier<T> read) {
        Context context = application;
        if (context == null || locale.equals(locale())) return read.get();
        Resources previous = override.get();
        Resources localized = legacyResources.computeIfAbsent(locale, requested -> {
            Configuration configuration = new Configuration();
            configuration.setLocale(requested);
            return context.createConfigurationContext(configuration).getResources();
        });
        override.set(localized);
        try {
            return read.get();
        } finally {
            if (previous == null) override.remove();
            else override.set(previous);
        }
    }

    static String get(int id, Object... args) {
        Resources current = resources();
        if (current != null) return args.length == 0 ? current.getString(id) : current.getString(id, args);
        String pattern = fallback().apply(id, null);
        return args.length == 0 ? pattern : String.format(java.util.Locale.ROOT, pattern, args);
    }

    /** A plural string ({@code <plurals>}), chosen by {@code count}; the count is also the first argument. */
    static String plural(int id, int count, Object... args) {
        Object[] all = new Object[args.length + 1];
        all[0] = count;
        System.arraycopy(args, 0, all, 1, args.length);
        Resources current = resources();
        if (current != null) return current.getQuantityString(id, count, all);
        return String.format(java.util.Locale.ROOT, fallback().apply(id, count), all);
    }

    private static BiFunction<Integer, Integer, String> fallback() {
        BiFunction<Integer, Integer, String> reader = fallback;
        if (reader != null) return reader;
        try {
            // Only present in unit tests (src/test): reads res/values/*.xml without Android.
            Class<?> type = Class.forName("io.github.ricardodacp.kronabyunofficial.TestText");
            @SuppressWarnings("unchecked")
            BiFunction<Integer, Integer, String> loaded =
                    (BiFunction<Integer, Integer, String>) type.getDeclaredConstructor().newInstance();
            fallback = loaded;
            return loaded;
        } catch (ReflectiveOperationException missing) {
            throw new IllegalStateException("Text.install was not called", missing);
        }
    }
}
