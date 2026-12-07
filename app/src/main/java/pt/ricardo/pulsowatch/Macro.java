package pt.ricardo.pulsowatch;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Several actions on one gesture, one after another with a pause between them. Stored as JSON in the action's value. */
record Macro(int pauseMs, List<Profiles.Action> steps) {
    static final int MAX_STEPS = 8;
    static final int DEFAULT_PAUSE_MS = 1_000;

    Macro {
        pauseMs = Math.max(0, Math.min(30_000, pauseMs));
        steps = List.copyOf(steps);
    }

    static Macro read(String json) {
        List<Profiles.Action> steps = new ArrayList<>();
        int pause = DEFAULT_PAUSE_MS;
        try {
            JSONObject root = new JSONObject(json == null || json.isBlank() ? "{}" : json);
            pause = root.optInt("pause", DEFAULT_PAUSE_MS);
            JSONArray list = root.optJSONArray("steps");
            for (int i = 0; list != null && i < list.length() && steps.size() < MAX_STEPS; i++) {
                JSONObject step = list.optJSONObject(i);
                if (step == null || step.optString("type").isEmpty() || "macro".equals(step.optString("type"))) continue;
                steps.add(new Profiles.Action(step.optString("type"), step.optString("value"), step.optString("label")));
            }
        } catch (JSONException malformed) {
            return new Macro(DEFAULT_PAUSE_MS, List.of());
        }
        return new Macro(pause, steps);
    }

    String write() {
        try {
            JSONArray list = new JSONArray();
            for (Profiles.Action step : steps) {
                list.put(new JSONObject().put("type", step.type()).put("value", step.value() == null ? "" : step.value())
                        .put("label", step.label() == null ? "" : step.label()));
            }
            return new JSONObject().put("pause", pauseMs).put("steps", list).toString();
        } catch (JSONException error) {
            throw new IllegalStateException(error);
        }
    }

    String describe() {
        if (steps.isEmpty()) return Text.get(R.string.macro_empty);
        StringBuilder text = new StringBuilder("Macro: ");
        for (int i = 0; i < steps.size(); i++) {
            if (i > 0) text.append(" → ");
            text.append(ActionCatalog.name(steps.get(i).type()));
        }
        return text.toString();
    }
}
