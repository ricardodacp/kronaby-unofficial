package pt.ricardo.pulsowatch;

import android.app.Activity;
import android.app.LocaleManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Build;
import android.os.LocaleList;
import android.os.Process;

import java.util.Locale;

/**
 * The app's own language, chosen in Settings. Android 13 and later keep it as the per-app language (the same as
 * Android Settings › Apps › Kronaby › Language); Android 12 has no such setting, so the app keeps the choice and
 * applies it to its own contexts. Empty means the phone's language.
 */
final class AppLanguage {
    /** Language tags offered, in the picker's order; "" follows the phone. */
    static final String[] TAGS = {"", "en", "pt-PT"};
    private static final String FILE = "app_language";
    private static final String KEY = "tag";

    private AppLanguage() { }

    static String[] names() {
        return new String[]{Text.get(R.string.language_system), "English", "Português"};
    }

    /** The chosen tag, or "" when the app follows the phone. */
    static String current(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            LocaleList locales = context.getSystemService(LocaleManager.class).getApplicationLocales();
            if (locales.isEmpty()) return "";
            String language = locales.get(0).getLanguage();
            return language.equals("pt") ? "pt-PT" : language.equals("en") ? "en" : locales.get(0).toLanguageTag();
        }
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString(KEY, "");
    }

    static int index(Context context) {
        String tag = current(context);
        for (int i = 0; i < TAGS.length; i++) if (TAGS[i].equals(tag)) return i;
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

    /**
     * Saves the choice and restarts the app, because many texts are read once when the app starts. The watch link
     * restarts with it and reconnects by itself.
     */
    static void choose(Activity activity, ProfileStore profiles, String tag) {
        if (tag.equals(current(activity))) return;
        // The screen's own copy of the profiles: it is the one saved again while the screen closes.
        profiles.clearGeneratedLabels();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            activity.getSystemService(LocaleManager.class).setApplicationLocales(
                    tag.isEmpty() ? LocaleList.getEmptyLocaleList() : LocaleList.forLanguageTags(tag));
        } else {
            activity.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString(KEY, tag).commit();
        }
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
