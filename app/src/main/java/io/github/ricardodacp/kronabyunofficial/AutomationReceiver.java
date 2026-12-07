package io.github.ricardodacp.kronabyunofficial;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.util.Log;

import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;

/**
 * Lets Tasker, MacroDroid or Automate control the watch with a broadcast to this package.
 * Every broadcast must carry the token shown in the app; automation is off until the user turns it on.
 */
public final class AutomationReceiver extends BroadcastReceiver {
    static final String PREFIX = "io.github.ricardodacp.kronabyunofficial.";
    static final String VIBRATE = PREFIX + "VIBRATE";
    static final String SHOW = PREFIX + "SHOW";
    static final String PROFILE = PREFIX + "PROFILE";
    static final String PADEL = PREFIX + "PADEL";
    static final String TOOL = PREFIX + "TOOL";
    private static final String TAG = "ChronabyAutomation";

    @Override public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) return;
        SharedPreferences preferences = context.getSharedPreferences("pulso", Context.MODE_PRIVATE);
        String token = preferences.getString("automation_token", "");
        if (!preferences.getBoolean("automation_on", false) || token.isEmpty()
                || !sameToken(token, text(intent.getExtras(), "token"))) {
            Log.i(TAG, "Automation request ignored: automation off or wrong token.");
            return;
        }
        if (PADEL.equals(intent.getAction()) && !PadelFeature.enabled(preferences)) {
            Log.i(TAG, "Padel request ignored: the padel integration is off.");
            return;
        }
        Profiles.Action action = action(intent.getAction(), intent.getExtras());
        WatchService service = WatchService.active();
        if (action == null || service == null || !service.ready()) {
            Log.i(TAG, action == null ? "Invalid automation request." : "Watch disconnected.");
            return;
        }
        service.perform(action, -1, 0);
        WatchService.notifyObservers();
    }

    /** Maps a broadcast to the same action a button would run. */
    static Profiles.Action action(String name, Bundle extras) {
        return switch (name) {
            case VIBRATE -> {
                String pattern = text(extras, "pattern");
                if (pattern.isEmpty()) pattern = text(extras, "pulses");
                yield Vibration.valid(pattern) ? new Profiles.Action("watch_vibrate", pattern, Text.get(R.string.automation_vibrate)) : null;
            }
            case SHOW -> {
                String seconds = text(extras, "seconds");
                String value = text(extras, "hour") + " " + text(extras, "minute") + (seconds.isEmpty() ? "" : " " + seconds);
                yield WatchTools.handsConfig(value) == null ? null : new Profiles.Action("watch_hands", value, Text.get(R.string.automation_hands));
            }
            case PROFILE -> new Profiles.Action("profile", text(extras, "name"), Text.get(R.string.automation_profile));
            case PADEL -> {
                String slot = text(extras, "slot");
                String value = text(extras, "command") + " " + (slot.isEmpty() ? "1" : slot);
                try {
                    PadelScore.config(value);
                    yield new Profiles.Action("padel", value, Text.get(R.string.automation_padel));
                } catch (IllegalArgumentException invalid) {
                    yield null;
                }
            }
            case TOOL -> {
                String type = text(extras, "type");
                yield type.matches("stopwatch|timer|dice|tally|watch_battery|find_watch|morse_time|alarm_stop|alarm_snooze")
                        ? new Profiles.Action(type, text(extras, "value"), Text.get(R.string.automation)) : null;
            }
            default -> null;
        };
    }

    private static String text(Bundle extras, String key) {
        Object value = extras == null ? null : extras.get(key);
        return value == null ? "" : value.toString().trim();
    }

    private static boolean sameToken(String expected, String given) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8));
    }
}
