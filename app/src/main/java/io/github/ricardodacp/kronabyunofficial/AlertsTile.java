package io.github.ricardodacp.kronabyunofficial;

import android.content.Context;
import android.content.SharedPreferences;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

/** Quick Settings tile «Watch alerts»: turns the forwarding of phone notifications to the watch on or off. */
public final class AlertsTile extends TileService {
    @Override public void onStartListening() {
        show();
    }

    @Override public void onClick() {
        SharedPreferences prefs = getSharedPreferences(PulsoDatabase.SETTINGS_FILE, Context.MODE_PRIVATE);
        prefs.edit().putBoolean("notification_rules_on", !prefs.getBoolean("notification_rules_on", false)).apply();
        WatchService service = WatchService.active();
        if (service != null) service.settingsChanged();
        show();
    }

    private void show() {
        Tile tile = getQsTile();
        if (tile == null) return;
        boolean on = getSharedPreferences(PulsoDatabase.SETTINGS_FILE, Context.MODE_PRIVATE).getBoolean("notification_rules_on", false);
        tile.setState(on ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        WatchService service = WatchService.active();
        tile.setSubtitle(service != null && service.ready() ? service.watchName() : Text.get(R.string.tile_watch_off));
        tile.updateTile();
    }
}
