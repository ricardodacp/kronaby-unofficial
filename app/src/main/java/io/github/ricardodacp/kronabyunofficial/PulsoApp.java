package io.github.ricardodacp.kronabyunofficial;

import android.app.Application;

/** Installs the app's words and opens the database before any screen, service or receiver runs. */
public final class PulsoApp extends Application {
    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(AppLanguage.wrap(base));
    }

    @Override public void onCreate() {
        super.onCreate();
        Text.install(this);
        // The short-lived process that restarts the app after a language change needs nothing else.
        if (getProcessName().endsWith(":restart")) return;
        PulsoDatabase.get(this).attach(this);
    }
}
