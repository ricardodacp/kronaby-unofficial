package io.github.ricardodacp.kronabyunofficial;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;
import android.os.Process;
import org.xmlpull.v1.XmlPullParser;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The app's own language, chosen in Settings. Android 13 and later keep it as the per-app language (the same as
 * Android Settings › Apps › Kronaby › Language); Android 12 has no such setting, so the app keeps the choice and
 * applies it to its own contexts. Empty means the phone's language.
 */
final class AppLanguage {
    record Choice(String tag, String name) { }
    private static final String FILE = "app_language";
    private static final String KEY = "tag";

    private AppLanguage() { }

    static List<Choice> choices(Context context) {
        List<Choice> choices = new ArrayList<>();
        choices.add(new Choice("", context.getString(R.string.language_system)));
        try (var parser = context.getResources().getXml(R.xml.locales_config)) {
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                if (parser.getEventType() != XmlPullParser.START_TAG || !parser.getName().equals("locale")) continue;
                String tag = parser.getAttributeValue("http://schemas.android.com/apk/res/android", "name");
                Locale locale = Locale.forLanguageTag(tag);
                String name = locale.getDisplayName(locale);
                int first = name.offsetByCodePoints(0, 1);
                choices.add(new Choice(tag, name.substring(0, first).toUpperCase(locale) + name.substring(first)));
            }
        } catch (IOException | org.xmlpull.v1.XmlPullParserException error) {
            throw new IllegalStateException("Invalid language configuration", error);
        }
        return choices;
    }

    /** The chosen tag, or "" when the app follows the phone. */
    static String current(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LocaleList locales = context.getSystemService(LocaleManager.class).getApplicationLocales();
            if (locales.isEmpty()) return "";
            return locales.get(0).toLanguageTag();
        }
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, "");
    }

    static int index(String tag, List<Choice> choices) {
        for (int i = 0; i < choices.size(); i++) if (choices.get(i).tag().equalsIgnoreCase(tag)) return i;
        // Android may still have the older, regionless Portuguese tag saved.
        Locale locale = Locale.forLanguageTag(tag);
        List<Choice> matches = choices.stream().skip(1)
                .filter(choice -> Locale.forLanguageTag(choice.tag()).getLanguage().equals(locale.getLanguage())).collect(java.util.stream.Collectors.toList());
        if (matches.size() == 1) return choices.indexOf(matches.get(0));
        return 0;
    }

    /** Android 12: a context in the chosen language. Later versions do this themselves. */
    static Context wrap(Context base) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) return base;
        String tag = base.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, "");
        if (tag.isEmpty()) return base;
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocales(new LocaleList(Locale.forLanguageTag(tag)));
        return base.createConfigurationContext(config);
    }

    static void choose(Activity activity, String tag) {
        if (tag.equals(current(activity))) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.getSystemService(LocaleManager.class).setApplicationLocales(
                    tag.isEmpty() ? LocaleList.getEmptyLocaleList() : LocaleList.forLanguageTags(tag));
            return;
        }
        // Android 12 needs a fresh process for the service and app-wide resources to pick up the wrapped context.
        activity.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, tag).commit();
        Intent restart = new Intent(activity, Restart.class).putExtra(Restart.PID, Process.myPid());
        activity.startActivity(restart.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        activity.finishAffinity();
    }

    /**
     * Runs in its own process (":restart"): ends the app's process, so every text is read again in the new
     * language, and opens the app again.
     */
    public static final class Restart extends Activity {
        static final String PID = "pid";

        @Override protected void onCreate(android.os.Bundle state) {
            super.onCreate(state);
            int pid = getIntent().getIntExtra(PID, -1);
            if (pid > 0) Process.killProcess(pid);
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
            Runtime.getRuntime().exit(0);
        }
    }
}
