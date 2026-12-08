package io.github.ricardodacp.kronabyunofficial;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * The padel integration talks to Marcador Padel, a separate scorer app. It stays hidden until it is turned on in
 * Settings: the Padel profile, the padel actions, the Padel settings and the scorer's broadcasts and notifications.
 */
final class PadelFeature {
    static final String KEY = "padel_enabled";
    static final String REPOSITORY = "https://github.com/ricardodacp/padel-scoreboard";

    private PadelFeature() { }

    static boolean enabled(SharedPreferences preferences) {
        return preferences.getBoolean(KEY, false);
    }

    static boolean enabled(Context context) {
        return enabled(context.getSharedPreferences("pulso", Context.MODE_PRIVATE));
    }
}
