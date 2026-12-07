package pt.ricardo.pulsowatch;

import android.app.Application;

/** Installs the app's words and opens the database before any screen, service or receiver runs. */
public final class PulsoApp extends Application {
    @Override public void onCreate() {
        super.onCreate();
        Text.install(this);
        PulsoDatabase.get(this).attach(this);
    }
}
