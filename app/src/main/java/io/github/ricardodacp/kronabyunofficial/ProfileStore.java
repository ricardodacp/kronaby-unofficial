package io.github.ricardodacp.kronabyunofficial;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class ProfileStore {
    final SharedPreferences preferences;
    final List<Profiles.Profile> profiles = new ArrayList<>();
    /** Padel profiles kept aside, and saved, while the padel integration is off. */
    private final List<Profiles.Profile> hiddenPadel = new ArrayList<>();
    String currentId;

    ProfileStore(Context context) {
        preferences = context.getSharedPreferences("pulso", Context.MODE_PRIVATE);
        boolean relabelled = false;
        try {
            JSONArray array = new JSONArray(preferences.getString("profiles", "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject row = array.optJSONObject(i);
                if (row == null) continue;
                String id = row.optString("id");
                String name = row.optString("name");
                if (id.isEmpty() || name.isEmpty()) continue;
                Profiles.Profile profile = new Profiles.Profile(id, name);
                JSONArray actions = row.optJSONArray("actions");
                for (int j = 0; actions != null && j < actions.length(); j++) {
                    JSONObject item = actions.optJSONObject(j);
                    if (item != null && !item.optString("type").isEmpty()) {
                        relabelled |= !item.has("labelMode");
                        profile.set(item.optInt("button", -1), item.optInt("gesture"), Profiles.Action.fromJson(item));
                    }
                }
                profiles.add(profile);
            }
        } catch (JSONException ignored) {
            // A corrupted payload falls back to the default profiles.
        }
        boolean upgraded = relabelled;
        for (Profiles.Profile profile : profiles) upgraded |= Profiles.upgradePadel(profile);
        boolean firstRun = profiles.isEmpty();
        if (firstRun) {
            profiles.add(new Profiles.Profile(Text.get(R.string.profile_default)));
            profiles.add(Profiles.everyday());
        }
        if (!PadelFeature.enabled(preferences)) hidePadel();
        boolean filled = profiles.isEmpty();
        if (filled) profiles.add(new Profiles.Profile(Text.get(R.string.profile_default)));
        currentId = preferences.getString("active", profiles.get(0).id);
        currentId = active().id;
        if (firstRun || upgraded || filled) save();
    }

    private void hidePadel() {
        for (Profiles.Profile profile : List.copyOf(profiles)) {
            if (profile.hasPadel()) {
                profiles.remove(profile);
                hiddenPadel.add(profile);
            }
        }
    }

    /**
     * Turns the padel integration on or off. On brings back the hidden Padel profiles, or creates one for command 1
     * if there is none; off sets them aside and, when the active profile was one of them, activates the first other.
     */
    void setPadelEnabled(boolean on) {
        preferences.edit().putBoolean(PadelFeature.KEY, on).apply();
        if (on) {
            boolean any = !hiddenPadel.isEmpty();
            for (Profiles.Profile profile : profiles) any |= profile.hasPadel();
            if (!any) hiddenPadel.add(Profiles.padel(1));
            profiles.addAll(0, hiddenPadel);
            hiddenPadel.clear();
        } else {
            hidePadel();
            if (profiles.isEmpty()) profiles.add(new Profiles.Profile(Text.get(R.string.profile_default)));
        }
        currentId = active().id;
        save();
    }

    Profiles.Profile active() {
        for (Profiles.Profile profile : profiles) if (profile.id.equals(currentId)) return profile;
        return profiles.get(0);
    }

    void save() {
        JSONArray array = new JSONArray();
        try {
            List<Profiles.Profile> all = new ArrayList<>(profiles);
            all.addAll(hiddenPadel);
            for (Profiles.Profile profile : all) {
                JSONArray actions = new JSONArray();
                for (var entry : profile.entries()) {
                    Profiles.Action action = entry.getValue();
                    actions.put(action.toJson().put("button", entry.getKey() / 16).put("gesture", entry.getKey() % 16));
                }
                array.put(new JSONObject().put("id", profile.id).put("name", profile.name).put("actions", actions));
            }
        } catch (JSONException error) {
            throw new IllegalStateException("Could not save the profiles", error);
        }
        preferences.edit().putString("profiles", array.toString()).putString("active", active().id).apply();
    }
}
