package pt.ricardo.pulsowatch;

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
                        Profiles.Action stored = new Profiles.Action(item.optString("type"), item.optString("value"), item.optString("label"));
                        Profiles.Action action = ActionCatalog.relabel(stored);
                        relabelled |= action != stored;
                        profile.set(item.optInt("button", -1), item.optInt("gesture"), action);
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
            profiles.add(Profiles.padel(1));
            profiles.add(Profiles.everyday());
        }
        currentId = preferences.getString("active", profiles.get(0).id);
        currentId = active().id;
        if (firstRun || upgraded) save();
    }

    Profiles.Profile active() {
        for (Profiles.Profile profile : profiles) if (profile.id.equals(currentId)) return profile;
        return profiles.get(0);
    }

    /**
     * Clears the labels the app wrote itself, so they are written again in the next language; names the person
     * typed stay. Saved at once: the app restarts right after.
     */
    void clearGeneratedLabels() {
        for (Profiles.Profile profile : profiles) {
            for (var entry : new java.util.ArrayList<>(profile.entries())) {
                Profiles.Action action = entry.getValue();
                if (ActionCatalog.generatedLabel(action)) {
                    profile.set(entry.getKey() / 16, entry.getKey() % 16, new Profiles.Action(action.type(), action.value(), ""));
                }
            }
        }
        write(true);
    }

    void save() {
        write(false);
    }

    private void write(boolean now) {
        JSONArray array = new JSONArray();
        try {
            for (Profiles.Profile profile : profiles) {
                JSONArray actions = new JSONArray();
                for (var entry : profile.entries()) {
                    Profiles.Action action = entry.getValue();
                    actions.put(new JSONObject().put("button", entry.getKey() / 16).put("gesture", entry.getKey() % 16)
                            .put("type", action.type()).put("value", action.value()).put("label", action.label()));
                }
                array.put(new JSONObject().put("id", profile.id).put("name", profile.name).put("actions", actions));
            }
        } catch (JSONException error) {
            throw new IllegalStateException("Could not save the profiles", error);
        }
        android.content.SharedPreferences.Editor editor = preferences.edit().putString("profiles", array.toString()).putString("active", active().id);
        if (now) editor.commit();
        else editor.apply();
    }
}
