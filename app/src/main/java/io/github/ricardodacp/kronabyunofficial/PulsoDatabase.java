package io.github.ricardodacp.kronabyunofficial;

import android.content.ContentValues;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.time.LocalDate;
import java.util.Map;
import java.util.Set;

import org.json.JSONArray;

/**
 * The app's SQLite database: every setting and the step history live here.
 * It is the only file Android copies to the user's Google Drive backup, so a reinstall
 * or a new phone gets the same settings and activity back.
 */
final class PulsoDatabase extends SQLiteOpenHelper {
    static final String NAME = "pulso.db";
    /** The SharedPreferences file that the screens and the service read; this database mirrors it. */
    static final String SETTINGS_FILE = "pulso";
    private static final String LEGACY_STEPS_FILE = "step_history";
    private static PulsoDatabase instance;

    private SharedPreferences mirrored;
    // Held strongly: SharedPreferences keeps its listeners in a weak map.
    private final SharedPreferences.OnSharedPreferenceChangeListener mirror = (preferences, key) -> {
        if (key == null) copyAll(preferences); else copyKey(preferences, key);
    };

    static synchronized PulsoDatabase get(Context context) {
        if (instance == null) instance = new PulsoDatabase(context.getApplicationContext());
        return instance;
    }

    private PulsoDatabase(Context context) {
        super(context, NAME, null, 2);
        // One file on disk, so the Drive backup always holds a complete database.
        setWriteAheadLoggingEnabled(false);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE settings (key TEXT PRIMARY KEY, type TEXT NOT NULL, value TEXT, updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE steps (watch TEXT NOT NULL, day TEXT NOT NULL, steps INTEGER NOT NULL, updated_at INTEGER NOT NULL, watch_steps INTEGER, PRIMARY KEY (watch, day))");
        db.execSQL("CREATE TABLE step_goals (watch TEXT PRIMARY KEY, goal INTEGER NOT NULL, updated_at INTEGER NOT NULL)");
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // The watch's own count for the day, apart from the total kept here; empty on older rows.
        if (oldVersion < 2) db.execSQL("ALTER TABLE steps ADD COLUMN watch_steps INTEGER");
    }

    /**
     * Called once per process before any screen reads the settings. A database restored from
     * Drive refills empty preferences; otherwise the preferences seed the database.
     */
    @android.annotation.SuppressLint("ApplySharedPref")
    void attach(Context context) {
        SharedPreferences preferences = context.getSharedPreferences(SETTINGS_FILE, Context.MODE_PRIVATE);
        if (preferences.getAll().isEmpty() && settingsCount() > 0) restoreInto(preferences);
        else copyAll(preferences);
        importLegacySteps(context);
        if (mirrored != null) mirrored.unregisterOnSharedPreferenceChangeListener(mirror);
        mirrored = preferences;
        preferences.registerOnSharedPreferenceChangeListener(mirror);
    }

    // --- Settings -------------------------------------------------------------------------

    int settingsCount() {
        return count("settings");
    }

    private void copyAll(SharedPreferences preferences) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("settings", null, null);
            for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) write(db, entry.getKey(), entry.getValue());
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private void copyKey(SharedPreferences preferences, String key) {
        SQLiteDatabase db = getWritableDatabase();
        Object value = preferences.getAll().get(key);
        if (value == null) db.delete("settings", "key = ?", new String[]{key});
        else write(db, key, value);
    }

    private static void write(SQLiteDatabase db, String key, Object value) {
        String type;
        String text;
        if (value instanceof Boolean) { type = "boolean"; text = value.toString(); }
        else if (value instanceof Integer) { type = "int"; text = value.toString(); }
        else if (value instanceof Long) { type = "long"; text = value.toString(); }
        else if (value instanceof Float) { type = "float"; text = value.toString(); }
        else if (value instanceof Set<?> set) { type = "set"; text = new JSONArray(set).toString(); }
        else { type = "string"; text = String.valueOf(value); }
        ContentValues row = new ContentValues();
        row.put("key", key);
        row.put("type", type);
        row.put("value", text);
        row.put("updated_at", System.currentTimeMillis());
        db.insertWithOnConflict("settings", null, row, SQLiteDatabase.CONFLICT_REPLACE);
    }

    @android.annotation.SuppressLint("ApplySharedPref")
    private void restoreInto(SharedPreferences preferences) {
        SharedPreferences.Editor editor = preferences.edit();
        try (Cursor rows = getReadableDatabase().query("settings", new String[]{"key", "type", "value"}, null, null, null, null, null)) {
            while (rows.moveToNext()) {
                String key = rows.getString(0);
                String value = rows.getString(2);
                try {
                    switch (rows.getString(1)) {
                        case "boolean" -> editor.putBoolean(key, Boolean.parseBoolean(value));
                        case "int" -> editor.putInt(key, Integer.parseInt(value));
                        case "long" -> editor.putLong(key, Long.parseLong(value));
                        case "float" -> editor.putFloat(key, Float.parseFloat(value));
                        case "set" -> {
                            JSONArray array = new JSONArray(value);
                            java.util.HashSet<String> set = new java.util.HashSet<>();
                            for (int i = 0; i < array.length(); i++) set.add(array.getString(i));
                            editor.putStringSet(key, set);
                        }
                        default -> editor.putString(key, value);
                    }
                } catch (RuntimeException | org.json.JSONException ignored) {
                    // A damaged row is skipped; the app falls back to that setting's default.
                }
            }
        }
        // Synchronous: the first screen reads these values right after.
        editor.commit();
    }

    // --- Step history ---------------------------------------------------------------------

    Integer steps(String watch, LocalDate day) {
        try (Cursor row = getReadableDatabase().query("steps", new String[]{"steps"}, "watch = ? AND day = ?",
                new String[]{watch, day.toString()}, null, null, null)) {
            return row.moveToFirst() ? row.getInt(0) : null;
        }
    }

    /** The watch's last count for the day; null when none was kept apart from the total. */
    Integer watchSteps(String watch, LocalDate day) {
        try (Cursor row = getReadableDatabase().query("steps", new String[]{"watch_steps"}, "watch = ? AND day = ?",
                new String[]{watch, day.toString()}, null, null, null)) {
            return row.moveToFirst() && !row.isNull(0) ? row.getInt(0) : null;
        }
    }

    void saveSteps(String watch, LocalDate day, int steps) {
        saveSteps(watch, day, steps, null);
    }

    void saveSteps(String watch, LocalDate day, int steps, Integer watchSteps) {
        ContentValues row = new ContentValues();
        row.put("watch", watch);
        row.put("day", day.toString());
        row.put("steps", steps);
        if (watchSteps == null) row.putNull("watch_steps"); else row.put("watch_steps", watchSteps);
        row.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("steps", null, row, SQLiteDatabase.CONFLICT_REPLACE);
    }

    Integer goal(String watch) {
        try (Cursor row = getReadableDatabase().query("step_goals", new String[]{"goal"}, "watch = ?",
                new String[]{watch}, null, null, null)) {
            return row.moveToFirst() ? row.getInt(0) : null;
        }
    }

    void saveGoal(String watch, int goal) {
        ContentValues row = new ContentValues();
        row.put("watch", watch);
        row.put("goal", goal);
        row.put("updated_at", System.currentTimeMillis());
        getWritableDatabase().insertWithOnConflict("step_goals", null, row, SQLiteDatabase.CONFLICT_REPLACE);
    }

    int stepDays() {
        return count("steps");
    }

    /** Moves the history kept in SharedPreferences by older versions into the database, once. */
    @android.annotation.SuppressLint("ApplySharedPref")
    private void importLegacySteps(Context context) {
        SharedPreferences legacy = context.getSharedPreferences(LEGACY_STEPS_FILE, Context.MODE_PRIVATE);
        Map<String, ?> all = legacy.getAll();
        if (all.isEmpty()) return;
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        try {
            for (Map.Entry<String, ?> entry : all.entrySet()) {
                if (!(entry.getValue() instanceof Integer value)) continue;
                LegacyKey key = LegacyKey.parse(entry.getKey());
                if (key == null) continue;
                if (key.goal()) {
                    if (goal(key.watch()) == null) saveGoal(key.watch(), value);
                } else if (value >= 0 && steps(key.watch(), key.day()) == null) {
                    saveSteps(key.watch(), key.day(), value);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        legacy.edit().clear().commit();
    }

    /** Old keys were "<watch address>.goal" or "<watch address>.<yyyy-mm-dd>"; the address has no dots. */
    record LegacyKey(String watch, LocalDate day, boolean goal) {
        static LegacyKey parse(String key) {
            int dot = key.lastIndexOf('.');
            if (dot <= 0) return null;
            String watch = key.substring(0, dot);
            String tail = key.substring(dot + 1);
            if (tail.equals("goal")) return new LegacyKey(watch, null, true);
            try {
                return new LegacyKey(watch, LocalDate.parse(tail), false);
            } catch (java.time.format.DateTimeParseException error) {
                return null;
            }
        }
    }

    private int count(String table) {
        try (Cursor row = getReadableDatabase().rawQuery("SELECT COUNT(*) FROM " + table, null)) {
            return row.moveToFirst() ? row.getInt(0) : 0;
        }
    }
}
