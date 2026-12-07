package pt.ricardo.pulsowatch;

import android.content.SharedPreferences;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class DialSettingsScreen {
    private final SettingsUi settings;
    private final PulseUi ui;
    private final SharedPreferences preferences;
    private final Runnable connect;
    private final List<String> cities = WatchSettings.cityNames();
    private LinearLayout content;
    private WatchExtras watch;
    private List<WatchSettings.Face> faces = List.of();
    /** The watch takes hands from the phone (cap field 4), so dials can show phone content. */
    private boolean remote;
    private List<Integer> modes = new ArrayList<>();
    private boolean connected;
    private boolean loading;
    private boolean saving;
    private int city;
    private int generation;
    private boolean shown;
    private String message = "";
    private int messageColor = PulseUi.SLATE;

    DialSettingsScreen(SettingsUi settings, SharedPreferences preferences, Runnable connect) {
        this.settings = settings;
        this.ui = settings.ui;
        this.preferences = preferences;
        this.connect = connect;
    }

    void mount(LinearLayout parent) {
        content = parent;
        draw();
    }

    void refresh(WatchService service) {
        boolean ready = service != null && service.ready();
        WatchExtras extras = ready ? service.extras() : null;
        if (shown && connected == ready && watch == extras) return;
        shown = true;
        connected = ready;
        watch = extras;
        load();
    }

    private void load() {
        int request = ++generation;
        faces = List.of();
        saving = false;
        message = "";
        loading = watch != null && watch.supportsDials();
        draw();
        if (loading && !watch.readCapabilities(value -> {
            if (request != generation) return;
            loading = false;
            faces = WatchSettings.faces(value);
            remote = WatchSettings.remoteHands(value) && watch.supportsCommand("remote_data");
            if (!faces.isEmpty()) resetChoices();
            draw();
        })) {
            loading = false;
            draw();
        }
    }

    private void resetChoices() {
        JSONArray saved = savedModes();
        modes = new ArrayList<>();
        for (int i = 0; i < faces.size(); i++) {
            List<Integer> choices = options(i);
            int mode = saved.optInt(i, WatchSettings.MODE_TIME);
            modes.add(choices.contains(mode) ? mode : choices.get(0));
        }
        String zone = preferences.getString("dial_zone", "America/New_York");
        city = 0;
        for (int i = 0; i < WatchSettings.CITY_ZONES.length; i++) {
            if (WatchSettings.CITY_ZONES[i].equals(zone)) city = i;
        }
    }

    private List<Integer> options(int face) {
        List<Integer> available = new ArrayList<>(WatchSettings.modesFor(faces.get(face), face));
        if (!watch.supportsCommand("timezone")) available.removeIf(mode -> mode == WatchSettings.MODE_WORLD);
        if (available.isEmpty()) available.add(WatchSettings.MODE_TIME);
        if (remote) for (RemoteDials.Content content : RemoteDials.contentsFor(faces.get(face), face)) available.add(content.code);
        return available;
    }

    private static String name(int mode) {
        RemoteDials.Content content = RemoteDials.Content.of(mode);
        return content != null ? content.label() : WatchSettings.modeName(mode);
    }

    private boolean usesWeather() {
        for (int mode : modes) {
            RemoteDials.Content content = RemoteDials.Content.of(mode);
            if (content != null && content.weather) return true;
        }
        return false;
    }

    private JSONArray savedModes() {
        try {
            return new JSONArray(preferences.getString("dial_modes", "[]"));
        } catch (JSONException malformed) {
            return new JSONArray();
        }
    }

    private void draw() {
        if (content == null) return;
        content.removeAllViews();
        if (loading) {
            LinearLayout card = ui.card(PulseUi.SURFACE);
            LinearLayout line = ui.row();
            ProgressBar indicator = new ProgressBar(ui.context);
            indicator.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(PulseUi.BRASS));
            indicator.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            line.addView(indicator, new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)));
            ui.space(line, 12);
            TextView detail = ui.text(Text.get(R.string.dials_reading), 15, PulseUi.INK, false);
            detail.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            ui.weight(line, detail);
            ui.full(card, line);
            ui.full(content, card);
            return;
        }
        if (faces.isEmpty()) {
            emptyState();
            return;
        }
        LinearLayout rows = ui.group();
        for (int i = 0; i < faces.size(); i++) {
            int face = i;
            String name = WatchSettings.faceName(i);
            ui.item(rows, name, null, name(modes.get(i)), saving ? null : () -> {
                List<Integer> choices = options(face);
                int request = generation;
                List<String> labels = choices.stream().map(DialSettingsScreen::name).collect(java.util.stream.Collectors.toList());
                settings.pick(name, labels, choices.indexOf(modes.get(face)), selected -> {
                    if (request != generation) return;
                    modes.set(face, choices.get(selected));
                    message = "";
                    draw();
                });
            });
        }
        if (modes.contains(WatchSettings.MODE_WORLD)) {
            ui.item(rows, Text.get(R.string.world_city), Text.get(R.string.world_city_detail), cities.get(city),
                    saving ? null : () -> {
                        int request = generation;
                        settings.pick(Text.get(R.string.world_city), cities, city, selected -> {
                            if (request != generation) return;
                            city = selected;
                            message = "";
                            draw();
                        });
                    });
        }
        if (usesWeather()) {
            boolean located = preferences.getBoolean("weather_use_location", false);
            ui.item(rows, Text.get(R.string.weather_place), Text.get(R.string.weather_place_detail),
                    located ? Text.get(R.string.weather_phone_location) : RemoteDials.cityName(preferences.getInt("weather_city", 0)), saving ? null : this::pickPlace);
        }
        ui.full(content, rows);
        ui.gap(content, 12);
        if (remote) {
            ui.full(content, ui.text(Text.get(R.string.dials_phone_contents_help), 13, PulseUi.SLATE, false));
            ui.gap(content, 12);
        }
        if (!message.isEmpty()) {
            TextView status = ui.text(message, 14, messageColor, false);
            status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            ui.full(content, status);
            ui.gap(content, 8);
        }
        TextView apply = ui.primary(Text.get(saving ? R.string.dials_applying : R.string.dials_apply), this::apply);
        apply.setEnabled(!saving);
        ui.full(content, apply);
        if (modes.contains(WatchSettings.MODE_WORLD)) {
            ui.gap(content, 10);
            ui.full(content, ui.text(Text.get(R.string.dials_dst_help), 13, PulseUi.SLATE, false));
        }
    }

    private void pickPlace() {
        List<String> places = new ArrayList<>();
        places.add(Text.get(R.string.weather_phone_location));
        for (int i = 0; i < RemoteDials.cityCount(); i++) places.add(RemoteDials.cityName(i));
        int current = preferences.getBoolean("weather_use_location", false) ? 0 : preferences.getInt("weather_city", 0) + 1;
        int request = generation;
        settings.pick(Text.get(R.string.weather_place), places, current, selected -> {
            if (request != generation) return;
            if (selected == 0) {
                preferences.edit().putBoolean("weather_use_location", true).apply();
                askPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION);
            } else {
                preferences.edit().putBoolean("weather_use_location", false).putInt("weather_city", selected - 1).apply();
            }
            draw();
        });
    }

    private void askPermission(String permission) {
        if (ui.context instanceof android.app.Activity activity
                && activity.checkSelfPermission(permission) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{permission}, 41);
        }
    }

    private void emptyState() {
        LinearLayout card = ui.card(PulseUi.SURFACE);
        if (!connected) {
            JSONArray saved = savedModes();
            for (int i = 0; i < saved.length(); i++) {
                ui.full(card, ui.text(WatchSettings.faceName(i) + " · " + name(saved.optInt(i)),
                        15, PulseUi.INK, true));
                ui.gap(card, 6);
            }
            ui.full(card, ui.text(Text.get(R.string.dials_connect_to_edit), 15, PulseUi.SLATE, false));
            ui.gap(card, 10);
            ui.full(card, ui.secondary(Text.get(R.string.connect_watch), connect));
        } else if (watch.supportsDials()) {
            ui.full(card, ui.text(Text.get(R.string.dials_no_reply), 15, PulseUi.SLATE, false));
            ui.gap(card, 10);
            ui.full(card, ui.secondary(Text.get(R.string.try_again), this::load));
        } else {
            ui.full(card, ui.text(Text.get(R.string.dials_unavailable), 15, PulseUi.SLATE, false));
        }
        ui.full(content, card);
    }

    private void apply() {
        int request = generation;
        List<Integer> selected = List.copyOf(modes);
        // Phone contents go to the watch as its remote mode for that dial.
        List<Integer> watchModes = new ArrayList<>();
        for (int i = 0; i < selected.size(); i++) {
            watchModes.add(RemoteDials.Content.of(selected.get(i)) != null ? RemoteDials.watchMode(i) : selected.get(i));
        }
        if (selected.contains(RemoteDials.Content.NEXT_EVENT.code)) askPermission(android.Manifest.permission.READ_CALENDAR);
        String zone = WatchSettings.CITY_ZONES[city];
        List<Integer> offset = selected.contains(WatchSettings.MODE_WORLD)
                ? WatchSettings.timezonePayload(ZoneId.of(zone), ZoneId.systemDefault(), Instant.now()) : null;
        saving = true;
        message = "";
        draw();
        if (!watch.applyDials(watchModes, offset, written -> {
            if (request != generation) return;
            saving = false;
            if (written) {
                preferences.edit().putString("dial_modes", new JSONArray(selected).toString()).putString("dial_zone", zone).apply();
                WatchService service = WatchService.active();
                if (service != null) service.remoteDials().reload();
            }
            result(written, Text.get(written ? R.string.dials_updated : R.string.dials_not_confirmed));
        })) {
            saving = false;
            result(false, Text.get(R.string.dials_busy));
        }
    }

    private void result(boolean success, String label) {
        message = label;
        messageColor = success ? PulseUi.SIGNAL : PulseUi.ALERT;
        draw();
    }
}
