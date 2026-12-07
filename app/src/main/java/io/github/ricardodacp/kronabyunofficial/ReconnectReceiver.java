package io.github.ricardodacp.kronabyunofficial;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Reconnects to the last watch after the app is updated or the phone restarts, unless the user chose
 * "Desligar". Android stops the connection service on both, and does not start it again by itself.
 * Other ends of the process (a backup, low memory) are covered by the service's START_STICKY.
 */
public final class ReconnectReceiver extends BroadcastReceiver {
    static final String AUTO = "auto_connect";

    @Override public void onReceive(Context context, Intent intent) {
        String action = intent == null ? null : intent.getAction();
        if (!Intent.ACTION_MY_PACKAGE_REPLACED.equals(action) && !Intent.ACTION_BOOT_COMPLETED.equals(action)) return;
        // Android forgets the reminder alarms on a restart and an update.
        Reminders.schedule(context);
        WatchService.resume(context);
    }
}
