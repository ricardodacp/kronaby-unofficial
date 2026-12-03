package pt.ricardo.pulsowatch;

import android.app.Application;

/** Opens the database before any screen, service or receiver reads the settings. */
public final class PulsoApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        PulsoDatabase.get(this).attach(this);
    }
}
