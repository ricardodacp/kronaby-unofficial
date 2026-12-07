package pt.ricardo.pulsowatch;

import android.content.Context;
import android.content.res.Resources;

import java.util.function.BiFunction;

/**
 * The app's words, from {@code res/values/strings.xml} (English) and its translations, such as
 * {@code res/values-pt}. Code that has no Context at hand (records, enums, static helpers) reads them here.
 * {@link PulsoApp} installs the resources before any screen, service or receiver runs.
 */
final class Text {
    private static volatile Resources resources;
    /** Unit tests run without Android resources: they install a reader of the English XML instead. */
    private static volatile BiFunction<Integer, Integer, String> fallback;

    private Text() { }

    static void install(Context context) {
        resources = context.getApplicationContext().getResources();
    }

    static String get(int id, Object... args) {
        Resources current = resources;
        if (current != null) return args.length == 0 ? current.getString(id) : current.getString(id, args);
        String pattern = fallback().apply(id, null);
        return args.length == 0 ? pattern : String.format(java.util.Locale.ROOT, pattern, args);
    }

    /** A plural string ({@code <plurals>}), chosen by {@code count}; the count is also the first argument. */
    static String plural(int id, int count, Object... args) {
        Object[] all = new Object[args.length + 1];
        all[0] = count;
        System.arraycopy(args, 0, all, 1, args.length);
        Resources current = resources;
        if (current != null) return current.getQuantityString(id, count, all);
        return String.format(java.util.Locale.ROOT, fallback().apply(id, count), all);
    }

    private static BiFunction<Integer, Integer, String> fallback() {
        BiFunction<Integer, Integer, String> reader = fallback;
        if (reader != null) return reader;
        try {
            // Only present in unit tests (src/test): reads res/values/*.xml without Android.
            Class<?> type = Class.forName("pt.ricardo.pulsowatch.TestText");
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
