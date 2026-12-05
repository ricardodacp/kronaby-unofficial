package pt.ricardo.pulsowatch;

import android.Manifest;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.util.Log;

/**
 * Reconnects to the last watch after the app is updated or the phone restarts, unless the user chose
 * "Desligar". Android stops the connection service on both, and does not start it again by itself.
 */
public final class ReconnectReceiver extends BroadcastReceiver {
    static final String AUTO = "auto_connect";

    @Override public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(action) && !Intent.ACTION_BOOT_COMPLETED.equals(action)) return;
        SharedPreferences preferences = context.getSharedPreferences("pulso", Context.MODE_PRIVATE);
        // Android forgets the reminder alarms on a restart and an update.
        Reminders.schedule(context);
        String address = preferences.getString("watch_address", "");
        if (!preferences.getBoolean(AUTO, true) || address.isEmpty()
                || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            return;
        }
        try {
            WatchService.start(context, address, null, preferences.getString("watch_name", "Kronaby"), false);
        } catch (IllegalStateException | SecurityException refused) {
            Log.i("ChronabyReconnect", "O Android não deixou voltar a ligar em segundo plano.");
        }
    }
}
