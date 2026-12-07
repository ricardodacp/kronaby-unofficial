package pt.ricardo.pulsowatch;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class Profiles {
    static final int[] GESTURES = {1, 2, 3, 4, 5, 6, 7, 8, 11};
    private static final int[] BUTTONS = {R.string.button_top, R.string.button_crown, R.string.button_bottom};

    /** 0 top button, 1 crown, 2 bottom button. */
    static String buttonName(int button) {
        return Text.get(BUTTONS[button]);
    }

    /** «Top», «Crown», «Bottom», for tight spaces. */
    static String buttonShortName(int button) {
        return Text.get(switch (button) {
            case 0 -> R.string.button_top_short;
            case 1 -> R.string.button_crown;
            default -> R.string.button_bottom_short;
        });
    }

    static String[] buttonNames() {
        return new String[]{buttonName(0), buttonName(1), buttonName(2)};
    }

    record Action(String type, String value, String label) {}

    static final class Profile {
        final String id;
        String name;
        private final LinkedHashMap<Integer, Action> bindings = new LinkedHashMap<>();

        Profile(String name) { this(UUID.randomUUID().toString(), name); }
        Profile(String id, String name) { this.id = id; this.name = name; }

        Action action(int button, int gesture) { return bindings.get(key(button, gesture)); }

        void set(int button, int gesture, Action action) {
            if (button < 0 || button > 2 || !validGesture(gesture)) return;
            if (action == null) bindings.remove(key(button, gesture));
            else bindings.put(key(button, gesture), action);
        }

        /**
         * A profile for scoring padel: named «Padel», or with actions that are all padel commands.
         * Its gestures only offer the padel scorer.
         */
        boolean isPadel() {
            if (name != null && name.trim().equalsIgnoreCase("padel")) return true;
            if (bindings.isEmpty()) return false;
            for (Action action : bindings.values()) if (!"padel".equals(action.type())) return false;
            return true;
        }

        List<Map.Entry<Integer, Action>> entries() {
            return new ArrayList<>(Map.copyOf(bindings).entrySet());
        }

        Profile copy(String name) {
            Profile copy = new Profile(name);
            copy.bindings.putAll(bindings);
            return copy;
        }
    }

    static Profile padel(int slot) {
        if (slot < 1 || slot > 4) throw new IllegalArgumentException(Text.get(R.string.padel_slot_range));
        Profile profile = new Profile("Padel");
        // The values are the scorer app's own commands (its HTTP paths), so they stay in Portuguese.
        profile.set(0, 1, new Action("padel", "ponto " + slot, Text.get(R.string.padel_point_us)));
        profile.set(2, 1, new Action("padel", "adversario " + slot, Text.get(R.string.padel_point_them)));
        profile.set(2, 2, new Action("padel", "desfazer " + slot, Text.get(R.string.padel_undo)));
        profile.set(1, 1, new Action("padel", "resultado " + slot, Text.get(R.string.padel_score_on_hands)));
        profile.set(1, 11, new Action("profile", "", Text.get(R.string.action_switch_profile)));
        return profile;
    }

    static Profile everyday() {
        Profile profile = new Profile(Text.get(R.string.profile_everyday));
        profile.set(0, 1, new Action("media", "toggle", Text.get(R.string.media_play_pause)));
        profile.set(0, 3, new Action("media", "next", Text.get(R.string.media_next)));
        profile.set(2, 2, new Action("ring", "", Text.get(R.string.action_find_phone)));
        profile.set(1, 11, new Action("profile", "", Text.get(R.string.action_switch_profile)));
        return profile;
    }

    /** Converts the scorer HTTP actions of older Padel profiles into padel actions. Returns true if anything changed. */
    static boolean upgradePadel(Profile profile) {
        boolean changed = false;
        for (Map.Entry<Integer, Action> entry : profile.entries()) {
            Action action = entry.getValue();
            if (!"http".equals(action.type())) continue;
            java.util.regex.Matcher match = java.util.regex.Pattern
                    .compile("http://127\\.0\\.0\\.1:8080/c/([1-4])/(ponto|adversario|desfazer)/?")
                    .matcher(action.value().trim());
            if (!match.matches()) continue;
            profile.set(entry.getKey() / 16, entry.getKey() % 16,
                    new Action("padel", match.group(2) + " " + match.group(1), action.label()));
            changed = true;
        }
        return changed;
    }

    static boolean validGesture(int gesture) {
        for (int candidate : GESTURES) if (gesture == candidate) return true;
        return false;
    }

    static String gestureName(int gesture) {
        return switch (gesture) {
            case 1 -> Text.get(R.string.gesture_1);
            case 2 -> Text.get(R.string.gesture_2);
            case 3 -> Text.get(R.string.gesture_3);
            case 4 -> Text.get(R.string.gesture_4);
            case 5 -> Text.get(R.string.gesture_5);
            case 6 -> Text.get(R.string.gesture_6);
            case 7 -> Text.get(R.string.gesture_7);
            case 8 -> Text.get(R.string.gesture_8);
            case 11 -> Text.get(R.string.gesture_11);
            case 12 -> Text.get(R.string.gesture_12);
            default -> Text.get(R.string.gesture_other, gesture);
        };
    }

    private static int key(int button, int gesture) { return button * 16 + gesture; }

    static final class GestureDispatch {
        private String deferredProfile;
        private Action deferredCrown;
        private boolean ultraConsumed;

        Action accept(Profile profile, int button, int gesture) {
            if (button < 0 || button > 2 || profile == null) return null;
            if (button != 1) return gesture == 12 ? null : profile.action(button, gesture);
            if (gesture == 12) {
                Action deferred = profile.id.equals(deferredProfile) && !ultraConsumed ? deferredCrown : null;
                reset();
                return deferred;
            }
            if (gesture == 2) {
                reset();
                Action hold = profile.action(1, 2);
                if (hold != null && profile.action(1, 11) != null) {
                    deferredCrown = hold;
                    deferredProfile = profile.id;
                    return null;
                }
                return hold;
            }
            if (gesture == 11) {
                if (ultraConsumed) return null;
                ultraConsumed = true;
            } else {
                reset();
            }
            return profile.action(button, gesture);
        }

        void reset() {
            deferredProfile = null;
            deferredCrown = null;
            ultraConsumed = false;
        }
    }
}
