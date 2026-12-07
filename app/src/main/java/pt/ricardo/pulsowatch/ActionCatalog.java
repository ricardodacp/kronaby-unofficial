package pt.ricardo.pulsowatch;

import android.app.Dialog;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** Every action a gesture can run, grouped for the picker, with guided settings instead of free text. */
final class ActionCatalog {
    enum Setting { NONE, TEXT, CHOICE, NUMBER, PADEL, VIBRATION, PROFILE, HANDS, MACRO }

    record Kind(String key, String group, String name, String description, Setting setting,
                String[] values, String[] labels, String hint) {
        Kind(String key, String group, String name, String description, Setting setting) {
            this(key, group, name, description, setting, null, null, null);
        }
    }

    static final String[] GROUPS = {"Padel", Text.get(R.string.group_phone), Text.get(R.string.group_watch), Text.get(R.string.group_profiles), Text.get(R.string.group_links)};

    static final List<Kind> KINDS = List.of(
            new Kind("padel", "Padel", Text.get(R.string.kind_padel), Text.get(R.string.kind_padel_desc), Setting.PADEL),
            new Kind("media", Text.get(R.string.group_phone), Text.get(R.string.kind_media), Text.get(R.string.kind_media_desc), Setting.CHOICE,
                    new String[]{"toggle", "next", "previous"}, new String[]{Text.get(R.string.media_play_pause), Text.get(R.string.media_next), Text.get(R.string.media_previous)}, null),
            new Kind("ring", Text.get(R.string.group_phone), Text.get(R.string.action_find_phone), Text.get(R.string.kind_ring_desc), Setting.NONE),
            new Kind("dnd", Text.get(R.string.group_phone), Text.get(R.string.kind_dnd), Text.get(R.string.kind_dnd_desc), Setting.NONE),
            new Kind("torch", Text.get(R.string.group_phone), Text.get(R.string.kind_torch), Text.get(R.string.kind_torch_desc), Setting.NONE),
            new Kind("alarm_stop", Text.get(R.string.group_phone), Text.get(R.string.kind_alarm_stop), Text.get(R.string.kind_alarm_stop_desc), Setting.NONE),
            new Kind("alarm_snooze", Text.get(R.string.group_phone), Text.get(R.string.kind_alarm_snooze), Text.get(R.string.kind_alarm_snooze_desc), Setting.NONE),
            new Kind("decline_call", Text.get(R.string.group_phone), Text.get(R.string.kind_decline_call), Text.get(R.string.kind_decline_call_desc), Setting.TEXT, null, null,
                    Text.get(R.string.kind_decline_call_hint)),
            new Kind("camera", Text.get(R.string.group_phone), Text.get(R.string.kind_camera), Text.get(R.string.kind_camera_desc), Setting.NONE),
            new Kind("watch_vibrate", Text.get(R.string.group_watch), Text.get(R.string.kind_vibrate), Text.get(R.string.kind_vibrate_desc), Setting.VIBRATION),
            new Kind("watch_hands", Text.get(R.string.group_watch), Text.get(R.string.kind_hands), Text.get(R.string.kind_hands_desc), Setting.HANDS),
            new Kind("watch_battery", Text.get(R.string.group_watch), Text.get(R.string.content_battery), Text.get(R.string.kind_battery_desc), Setting.NONE),
            new Kind("morse_time", Text.get(R.string.group_watch), Text.get(R.string.kind_morse), Text.get(R.string.kind_morse_desc), Setting.CHOICE,
                    new String[]{"150", "100", "220"}, new String[]{Text.get(R.string.strength_normal), Text.get(R.string.speed_fast), Text.get(R.string.speed_slow)}, null),
            new Kind("stopwatch", Text.get(R.string.group_watch), Text.get(R.string.kind_stopwatch), Text.get(R.string.kind_stopwatch_desc), Setting.NONE),
            new Kind("timer", Text.get(R.string.group_watch), Text.get(R.string.channel_timer), Text.get(R.string.kind_timer_desc), Setting.NONE),
            new Kind("dice", Text.get(R.string.group_watch), Text.get(R.string.kind_dice), Text.get(R.string.kind_dice_desc), Setting.CHOICE,
                    new String[]{"6", "2", "4", "8", "10", "12"}, new String[]{Text.get(R.string.dice_6), Text.get(R.string.dice_coin), Text.get(R.string.dice_4), Text.get(R.string.dice_8), Text.get(R.string.dice_10), Text.get(R.string.dice_12)}, null),
            new Kind("tally", Text.get(R.string.group_watch), Text.get(R.string.demo_tally), Text.get(R.string.kind_tally_desc), Setting.CHOICE,
                    new String[]{"+1", "-1", "+10", "0", "show"}, new String[]{Text.get(R.string.tally_add1), Text.get(R.string.tally_sub1), Text.get(R.string.tally_add10), Text.get(R.string.tally_reset), Text.get(R.string.tally_show)}, null),
            new Kind("profile", Text.get(R.string.group_profiles), Text.get(R.string.action_switch_profile), Text.get(R.string.kind_profile_desc), Setting.PROFILE),
            new Kind("macro", Text.get(R.string.group_profiles), "Macro", Text.get(R.string.kind_macro_desc), Setting.MACRO),
            new Kind("http", Text.get(R.string.group_links), Text.get(R.string.kind_http), Text.get(R.string.kind_http_desc), Setting.TEXT, null, null,
                    Text.get(R.string.kind_http_hint)),
            new Kind("home", Text.get(R.string.group_links), "Home Assistant", Text.get(R.string.kind_home_desc), Setting.TEXT, null, null,
                    Text.get(R.string.kind_home_hint)),
            new Kind("mqtt", Text.get(R.string.group_links), "MQTT", Text.get(R.string.kind_mqtt_desc), Setting.TEXT, null, null,
                    Text.get(R.string.kind_mqtt_hint)),
            new Kind("ifttt", Text.get(R.string.group_links), "IFTTT", Text.get(R.string.kind_ifttt_desc), Setting.TEXT, null, null,
                    Text.get(R.string.kind_ifttt_hint)),
            new Kind("intent", Text.get(R.string.group_links), Text.get(R.string.kind_intent), Text.get(R.string.kind_intent_desc), Setting.TEXT, null, null,
                    Text.get(R.string.kind_intent_hint)),
            new Kind("slide", Text.get(R.string.group_links), Text.get(R.string.kind_slide), Text.get(R.string.kind_slide_desc), Setting.TEXT, null, null,
                    Text.get(R.string.kind_slide_hint)));

    private ActionCatalog() { }

    /** Section titles for the presses a function takes while it holds the watch buttons. */
    static final java.util.Map<String, String> MODE_TITLES = java.util.Map.of(
            "timer", Text.get(R.string.mode_timer_title),
            "stopwatch", Text.get(R.string.mode_stopwatch_title),
            "tally", Text.get(R.string.mode_tally_title),
            "dice", Text.get(R.string.mode_dice_title));

    /** Each row: gesture, which control and press, what it does. */
    static final java.util.Map<String, String[][]> MODE_PRESSES = java.util.Map.of(
            "timer", new String[][]{
                    {"1", Text.get(R.string.press_top), Text.get(R.string.timer_add1)},
                    {"3", Text.get(R.string.press_top_double), Text.get(R.string.timer_add5)},
                    {"1", Text.get(R.string.press_bottom), Text.get(R.string.timer_sub1)},
                    {"3", Text.get(R.string.press_bottom_double), Text.get(R.string.timer_sub5)},
                    {"1", Text.get(R.string.press_crown), Text.get(R.string.timer_start_press)},
                    {"2", Text.get(R.string.press_crown_long), Text.get(R.string.timer_leave)}},
            "stopwatch", new String[][]{
                    {"1", Text.get(R.string.press_top), Text.get(R.string.stopwatch_pause_resume)},
                    {"1", Text.get(R.string.press_bottom), Text.get(R.string.stopwatch_zero)},
                    {"1", Text.get(R.string.press_crown), Text.get(R.string.stopwatch_show_again)},
                    {"2", Text.get(R.string.press_crown_long), Text.get(R.string.stopwatch_leave)}},
            "tally", new String[][]{
                    {"1", Text.get(R.string.press_top), Text.get(R.string.tally_adds1)},
                    {"3", Text.get(R.string.press_top_double), Text.get(R.string.tally_adds10)},
                    {"1", Text.get(R.string.press_bottom), Text.get(R.string.tally_takes1)},
                    {"3", Text.get(R.string.press_bottom_double), Text.get(R.string.tally_takes10)},
                    {"2", Text.get(R.string.press_bottom_long), Text.get(R.string.tally_resets)},
                    {"2", Text.get(R.string.press_crown_long), Text.get(R.string.tool_leaves)}},
            "dice", new String[][]{
                    {"1", Text.get(R.string.press_any), Text.get(R.string.dice_again)},
                    {"2", Text.get(R.string.press_crown_long), Text.get(R.string.tool_leaves)}});

    static final java.util.Map<String, String> MODE_NOTES = java.util.Map.of(
            "timer", Text.get(R.string.mode_timer_note, WatchTools.ADJUST_SECONDS),
            "stopwatch", Text.get(R.string.mode_stopwatch_note, WatchTools.PAUSED_SECONDS),
            "tally", Text.get(R.string.mode_tally_note, WatchTools.ADJUST_SECONDS),
            "dice", Text.get(R.string.mode_dice_note, WatchTools.ADJUST_SECONDS));

    /** The picker's icon and its 3–5 word line for each action; the full description waits for the next step. */
    /** The icon of one configured action: like {@link #icon(String)}, but music says which way it skips. */
    static SettingsUi.Icon icon(Profiles.Action action) {
        if (action.type().equals("media")) {
            if ("next".equals(action.value())) return SettingsUi.Icon.SKIP_NEXT;
            if ("previous".equals(action.value())) return SettingsUi.Icon.SKIP_PREVIOUS;
        }
        return icon(action.type());
    }

    static SettingsUi.Icon icon(String key) {
        return switch (key) {
            case "padel" -> SettingsUi.Icon.PADEL;
            case "media" -> SettingsUi.Icon.MUSIC;
            case "ring" -> SettingsUi.Icon.PHONE_RING;
            case "dnd" -> SettingsUi.Icon.DND;
            case "torch" -> SettingsUi.Icon.TORCH;
            case "camera" -> SettingsUi.Icon.CAMERA;
            case "alarm_stop" -> SettingsUi.Icon.BELL;
            case "alarm_snooze" -> SettingsUi.Icon.TIMER;
            case "decline_call" -> SettingsUi.Icon.PHONE_RING;
            case "morse_time" -> SettingsUi.Icon.VIBRATION;
            case "macro" -> SettingsUi.Icon.AUTOMATION;
            case "watch_vibrate" -> SettingsUi.Icon.VIBRATION;
            case "watch_hands" -> SettingsUi.Icon.HANDS;
            case "watch_battery" -> SettingsUi.Icon.BATTERY;
            case "stopwatch" -> SettingsUi.Icon.STOPWATCH;
            case "timer" -> SettingsUi.Icon.TIMER;
            case "dice" -> SettingsUi.Icon.DICE;
            case "tally" -> SettingsUi.Icon.TALLY;
            case "profile" -> SettingsUi.Icon.SWAP;
            case "http" -> SettingsUi.Icon.GLOBE;
            case "home" -> SettingsUi.Icon.HOME;
            case "mqtt" -> SettingsUi.Icon.BROADCAST;
            case "ifttt" -> SettingsUi.Icon.LINK;
            case "intent" -> SettingsUi.Icon.APPS;
            case "slide" -> SettingsUi.Icon.SLIDES;
            default -> SettingsUi.Icon.AUTOMATION;
        };
    }

    static String brief(String key) {
        return switch (key) {
            case "padel" -> Text.get(R.string.brief_padel);
            case "media" -> Text.get(R.string.brief_media);
            case "ring" -> Text.get(R.string.brief_ring);
            case "dnd" -> Text.get(R.string.brief_dnd);
            case "torch" -> Text.get(R.string.brief_torch);
            case "camera" -> Text.get(R.string.brief_camera);
            case "alarm_stop" -> Text.get(R.string.brief_alarm_stop);
            case "alarm_snooze" -> Text.get(R.string.brief_alarm_snooze);
            case "decline_call" -> Text.get(R.string.brief_decline_call);
            case "morse_time" -> Text.get(R.string.brief_morse);
            case "macro" -> Text.get(R.string.brief_macro);
            case "watch_vibrate" -> Text.get(R.string.brief_vibrate);
            case "watch_hands" -> Text.get(R.string.brief_hands);
            case "watch_battery" -> Text.get(R.string.brief_battery);
            case "stopwatch" -> Text.get(R.string.brief_stopwatch);
            case "timer" -> Text.get(R.string.brief_timer);
            case "dice" -> Text.get(R.string.brief_dice);
            case "tally" -> Text.get(R.string.brief_tally);
            case "profile" -> Text.get(R.string.brief_profile);
            case "http" -> Text.get(R.string.brief_http);
            case "home" -> Text.get(R.string.brief_home);
            case "mqtt" -> Text.get(R.string.brief_mqtt);
            case "ifttt" -> Text.get(R.string.brief_ifttt);
            case "intent" -> Text.get(R.string.brief_intent);
            case "slide" -> Text.get(R.string.brief_slide);
            default -> "";
        };
    }

    /** The action's name for messages, e.g. «Temporizador». */
    static String name(String key) {
        Kind kind = key == null ? null : kind(key);
        return kind == null ? String.valueOf(key) : kind.name();
    }

    static Kind kind(String key) {
        for (Kind kind : KINDS) if (kind.key().equals(key)) return kind;
        return null;
    }

    /** Short description of what an assigned action will do, for the gesture list. */
    static String describe(Profiles.Action action) {
        Kind kind = kind(action.type());
        if (kind == null) return action.type();
        String value = action.value() == null ? "" : action.value().trim();
        if (kind.key().equals("tally") && WatchTools.isShow(value)) value = "show";
        return switch (kind.setting()) {
            case CHOICE -> {
                for (int i = 0; i < kind.values().length; i++) if (kind.values()[i].equals(value)) yield kind.name() + ", " + kind.labels()[i].toLowerCase(java.util.Locale.getDefault());
                yield kind.name();
            }
            case PADEL -> {
                try {
                    String command = PadelScore.config(value)[0];
                    for (int i = 0; i < PadelScore.COMMANDS.length; i++) if (PadelScore.COMMANDS[i].equals(command)) yield PadelScore.commandName(i);
                } catch (IllegalArgumentException invalid) {
                    // Described by the action's name below.
                }
                yield kind.name();
            }
            case VIBRATION -> Text.get(R.string.kind_vibrate) + ", " + Vibration.describe(value).toLowerCase(java.util.Locale.getDefault());
            case PROFILE -> value.isEmpty() ? Text.get(R.string.profile_next_action) : Text.get(R.string.profile_activate, value);
            case MACRO -> Macro.read(value).describe();
            case NUMBER -> value.isEmpty() ? kind.name() : kind.name() + ", " + WatchTools.formatDuration(Math.max(0, WatchTools.duration(value)));
            default -> kind.name();
        };
    }

    /**
     * Whether a label is one the app wrote itself: the description, or the short name of one of the action's choices
     * (as in the built-in profiles: «Faixa seguinte», «Ponto para nós»). Only other labels were typed by the person
     * and survive a change of the action's setting.
     */
    static boolean generatedLabel(Profiles.Action action) {
        String label = action.label() == null ? "" : action.label().trim();
        Kind kind = kind(action.type());
        if (label.isEmpty() || kind == null) return true;
        if (label.equals(describe(new Profiles.Action(action.type(), action.value(), ""))) || label.equals(kind.name())
                || label.startsWith(kind.name() + ",")) return true;
        return shortName(kind, label);
    }

    /**
     * Repairs a built-in short name (a choice or padel command name) that no longer matches the action's setting:
     * the editor used to keep it as if the person had typed it. Any other label is left alone.
     */
    static Profiles.Action relabel(Profiles.Action action) {
        Kind kind = kind(action.type());
        String label = action.label() == null ? "" : action.label().trim();
        // An empty label is a generated one cleared by a language change: it is written again in the new language.
        if (kind != null && label.isEmpty()) return new Profiles.Action(action.type(), action.value(), describe(action));
        if (kind == null || !shortName(kind, label)) return action;
        String value = action.value() == null ? "" : action.value().trim();
        String described = describe(new Profiles.Action(action.type(), action.value(), ""));
        if (kind.setting() == Setting.CHOICE) {
            for (int i = 0; i < kind.values().length; i++) {
                if (kind.values()[i].equals(value) && kind.labels()[i].equals(label)) return action;
            }
        } else if (described.equals(label)) {
            return action;
        }
        return new Profiles.Action(action.type(), action.value(), described);
    }

    private static boolean shortName(Kind kind, String label) {
        if (kind.labels() != null && java.util.Arrays.asList(kind.labels()).contains(label)) return true;
        return kind.setting() == Setting.PADEL && PadelScore.commandNames().contains(label);
    }

    /** Checks a setting before saving; null when it is fine. */
    static String problem(String key, String config, List<String> profiles) {
        try {
            return switch (key) {
                case "watch_vibrate" -> Vibration.valid(config) ? null : Text.get(R.string.problem_vibration);
                case "watch_hands" -> WatchTools.handsConfig(config) == null ? Text.get(R.string.problem_hands) : null;
                case "timer" -> config.isEmpty() || WatchTools.duration(config) >= 5 && WatchTools.duration(config) <= 3600 ? null : Text.get(R.string.problem_timer);
                case "padel" -> { PadelScore.config(config); yield null; }
                case "profile" -> config.isEmpty() || profiles.stream().anyMatch(p -> p.equalsIgnoreCase(config)) ? null : Text.get(R.string.problem_profile);
                case "http", "home", "mqtt", "ifttt", "intent", "slide" -> config.isEmpty() ? Text.get(R.string.problem_config) : null;
                case "macro" -> Macro.read(config).steps().isEmpty() ? Text.get(R.string.problem_macro) : null;
                default -> null;
            };
        } catch (IllegalArgumentException error) {
            return error.getMessage();
        }
    }

    /** What the sheet reports back. */
    interface Result {
        void save(Profiles.Action action);
        void remove();
        /** Runs the action once as configured, without saving it; null when the sheet offers no test. */
        default java.util.function.Function<Profiles.Action, String> tester() { return null; }
    }

    /** The picker sheet for one gesture of one button. */
    static final class Sheet {
        private final PulseUi ui;
        private final String title;
        private final int gesture;
        private final Profiles.Action current;
        private final List<String> profiles;
        /** In a padel profile the gesture only takes padel commands, so the list of actions is skipped. */
        private boolean padelOnly;
        private final Result result;
        private final LinearLayout body;
        private final Dialog dialog;
        private final SettingsUi pickerUi;

        Sheet(PulseUi ui, String title, int gesture, Profiles.Action current, List<String> profiles, Result result) {
            this.ui = ui;
            this.title = title;
            this.gesture = gesture;
            this.current = current;
            this.profiles = profiles;
            this.result = result;
            body = ui.column();
            dialog = ui.sheet(body);
            pickerUi = new SettingsUi(ui);
        }

        Sheet padelOnly() {
            padelOnly = true;
            return this;
        }

        void show() {
            if (padelOnly) configure(kind("padel"), current);
            else if (current != null && kind(current.type()) != null) configure(kind(current.type()), current);
            else catalogue();
            dialog.show();
        }

        /** Opens straight on the list of actions, to swap the gesture's action for another or free it. */
        void showCatalogue() {
            if (padelOnly) {
                show();
                return;
            }
            catalogue();
            dialog.show();
        }

        private void header(String subtitle) {
            header(subtitle, null);
        }

        private void header(String subtitle, String description) {
            body.removeAllViews();
            android.view.Window window = dialog.getWindow();
            if (window != null) window.setLayout(android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            LinearLayout top = ui.row();
            WatchView.GestureMark mark = new WatchView.GestureMark(ui.context, gesture, PulseUi.BRASS);
            top.addView(mark, new LinearLayout.LayoutParams(ui.dp(52), ui.dp(24)));
            LinearLayout words = ui.column();
            ui.full(words, ui.text(title, 13, PulseUi.SLATE, false));
            TextView heading = ui.display(subtitle, 24, PulseUi.INK);
            heading.setAccessibilityHeading(true);
            ui.full(words, heading);
            if (description != null) {
                TextView detail = ui.text(description, 14, PulseUi.SLATE, false);
                detail.setPadding(0, ui.dp(4), 0, 0);
                ui.full(words, detail);
            }
            ui.weight(top, words);
            top.setGravity(android.view.Gravity.TOP);
            mark.setLayoutParams(markPosition());
            ui.full(body, top);
        }

        private void catalogue() {
            header(current == null ? Text.get(R.string.pick_action) : Text.get(R.string.swap_action));
            for (String group : GROUPS) {
                ui.section(body, group);
                LinearLayout list = ui.group();
                for (Kind kind : KINDS) {
                    if (!kind.group().equals(group)) continue;
                    boolean chosen = current != null && current.type().equals(kind.key());
                    pickerUi.iconItem(list, icon(kind.key()), kind.name(), brief(kind.key()), chosen, () -> configure(kind, current));
                }
                ui.full(body, list);
            }
            ui.gap(body, 18);
            if (current != null) {
                ui.full(body, removeButton());
                ui.gap(body, 8);
            }
            ui.full(body, ui.secondary(Text.get(R.string.cancel), dialog::dismiss));
        }

        private void configure(Kind kind, Profiles.Action existing) {
            header(kind.name(), kind.description());
            String initial = existing != null && existing.type().equals(kind.key()) ? existing.value() : defaultValue(kind);
            String[] value = {initial == null ? "" : initial};
            TextView error = ui.text("", 13, PulseUi.ALERT, false);
            error.setVisibility(View.GONE);

            switch (kind.setting()) {
                case CHOICE -> choices(kind.values(), kind.labels(), value);
                case NUMBER -> numberChoices(kind, value);
                case PADEL -> padel(value);
                case VIBRATION -> vibration(value);
                case PROFILE -> profile(value);
                case HANDS -> hands(value);
                case MACRO -> macro(value);
                case TEXT -> text(kind, value);
                case NONE -> { }
            }

            if (HandsDemo.shows(kind.key())) {
                ui.section(body, Text.get(R.string.on_the_watch));
                LinearLayout stage = ui.group();
                stage.setPadding(ui.dp(8), ui.dp(4), ui.dp(8), ui.dp(12));
                stage.addView(new HandsDemo(ui.context, kind.key(), () -> value[0]));
                ui.full(body, stage);
            }
            if (MODE_PRESSES.containsKey(kind.key())) modePresses(kind.key());

            boolean same = existing != null && existing.type().equals(kind.key());
            // A name typed in older versions survives; otherwise the action describes itself.
            String kept = same && !generatedLabel(existing) ? existing.label() : "";
            ui.gap(body, 8);
            ui.full(body, error);
            ui.gap(body, 16);

            Runnable save = () -> {
                if (padelOnly && value[0].trim().startsWith(FREE)) {
                    dialog.dismiss();
                    if (current != null) result.remove();
                    return;
                }
                String config = value[0].trim();
                String problem = problem(kind.key(), config, profiles);
                if (problem != null) {
                    error.setText(problem);
                    error.setVisibility(View.VISIBLE);
                    return;
                }
                String name = kept.strip();
                if (name.length() > 80) name = name.substring(0, 80);
                Profiles.Action action = new Profiles.Action(kind.key(), config, name.isEmpty() ? describe(new Profiles.Action(kind.key(), config, "")) : name);
                dialog.dismiss();
                result.save(action);
            };
            java.util.function.Function<Profiles.Action, String> tester = result.tester();
            if (tester != null && !kind.key().equals("padel")) {
                TextView tested = ui.text("", 13, PulseUi.SLATE, false);
                tested.setVisibility(View.GONE);
                tested.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                ui.full(body, ui.secondary(Text.get(R.string.try_it), () -> {
                    String config = value[0].trim();
                    String problem = problem(kind.key(), config, profiles);
                    tested.setText(problem != null ? problem
                            : tester.apply(new Profiles.Action(kind.key(), config, describe(new Profiles.Action(kind.key(), config, "")))));
                    tested.setVisibility(View.VISIBLE);
                }));
                ui.gap(body, 6);
                ui.full(body, tested);
                ui.gap(body, 10);
            }
            LinearLayout actions = ui.row();
            ui.weight(actions, ui.secondary(Text.get(R.string.cancel), dialog::dismiss));
            ui.space(actions, 8);
            ui.weight(actions, ui.primary(Text.get(R.string.save), save));
            ui.full(body, actions);
        }

        /** What each press does while the function holds the watch buttons. */
        private void modePresses(String key) {
            ui.section(body, MODE_TITLES.get(key));
            LinearLayout list = ui.group();
            for (String[] row : MODE_PRESSES.get(key)) {
                LinearLayout line = ui.row();
                line.setMinimumHeight(ui.dp(60));
                line.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(8));
                WatchView.GestureMark mark = new WatchView.GestureMark(ui.context, Integer.parseInt(row[0]), PulseUi.BRASS);
                line.addView(mark, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(24)));
                LinearLayout words = ui.column();
                ui.full(words, ui.text(row[1], 13, PulseUi.SLATE, false));
                ui.full(words, ui.text(row[2], 16, PulseUi.INK, false));
                ui.weight(line, words);
                line.setContentDescription(row[1] + ": " + row[2]);
                line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
                ui.full(list, line);
            }
            ui.full(body, list);
            ui.gap(body, 8);
            ui.full(body, ui.text(MODE_NOTES.get(key), 13, PulseUi.SLATE, false));
        }

        private LinearLayout.LayoutParams markPosition() {
            LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(ui.dp(52), ui.dp(24));
            position.topMargin = ui.dp(26);
            return position;
        }

        private TextView removeButton() {
            return ui.button(Text.get(R.string.free_gesture), PulseUi.ALERT, PulseUi.FOG, () -> {
                dialog.dismiss();
                result.remove();
            });
        }

        private String defaultValue(Kind kind) {
            return switch (kind.setting()) {
                case CHOICE -> kind.values()[0];
                case NUMBER -> "60";
                case PADEL -> "ponto 1";
                case HANDS -> "15 45 8";
                default -> "";
            };
        }

        /** A wrapping set of chips; the chosen one is brass. */
        private void choices(String[] values, String[] labels, String[] value) {
            choices(values, labels, value, null);
        }

        private void choices(String[] values, String[] labels, String[] value, Runnable onChange) {
            ui.gap(body, 14);
            LinearLayout wrap = ui.column();
            Runnable[] redraw = new Runnable[1];
            redraw[0] = () -> {
                wrap.removeAllViews();
                LinearLayout line = null;
                for (int i = 0; i < values.length; i++) {
                    if (i % 2 == 0) {
                        line = ui.row();
                        ui.full(wrap, line);
                        ui.gap(wrap, 8);
                    }
                    String option = values[i];
                    TextView chip = ui.chip(labels[i], option.equals(value[0]), () -> {
                        value[0] = option;
                        if (onChange != null) onChange.run();
                        redraw[0].run();
                    });
                    ui.weight(line, chip);
                    if (i % 2 == 0) ui.space(line, 8);
                }
                if (values.length % 2 == 1 && line != null) ui.weight(line, new View(ui.context));
            };
            redraw[0].run();
            ui.full(body, wrap);
        }

        private void numberChoices(Kind kind, String[] value) {
            choices(kind.values(), kind.labels(), value);
            EditText custom = input(java.util.Arrays.asList(kind.values()).contains(value[0]) ? "" : value[0], kind.hint());
            custom.addTextChangedListener(new SimpleWatcher(text -> { if (!text.isBlank()) value[0] = text; }));
            ui.full(body, custom);
        }

        private void padel(String[] value) {
            String[] parts;
            try { parts = PadelScore.config(value[0]); } catch (IllegalArgumentException e) { parts = new String[]{"ponto", "1"}; }
            String[] command = {parts[0]};
            String[] slot = {parts[1]};
            ui.section(body, Text.get(R.string.what_it_does));
            LinearLayout commands = ui.column();
            ui.full(body, commands);
            Runnable update = () -> value[0] = command[0] + " " + slot[0];
            Runnable[] redraw = new Runnable[1];
            redraw[0] = () -> {
                commands.removeAllViews();
                LinearLayout group = ui.group();
                for (int i = 0; i < PadelScore.COMMANDS.length; i++) {
                    String option = PadelScore.COMMANDS[i];
                    boolean chosen = option.equals(command[0]);
                    LinearLayout row = ui.item(group, PadelScore.commandName(i), padelHint(option), null, () -> {
                        command[0] = option;
                        update.run();
                        redraw[0].run();
                    });
                    if (chosen) {
                        android.widget.ImageView tick = new android.widget.ImageView(ui.context);
                        tick.setImageDrawable(ui.check(PulseUi.PRIMARY, 24));
                        tick.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                        row.addView(tick, new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)));
                        row.setContentDescription(row.getContentDescription() + ", " + Text.get(R.string.chosen));
                    }
                    row.setSelected(chosen);
                }
                if (padelOnly && current != null) {
                    // In a padel profile this list is the whole choice, so freeing the gesture lives here too.
                    boolean chosen = FREE.equals(command[0]);
                    LinearLayout row = ui.item(group, Text.get(R.string.nothing), Text.get(R.string.free_gesture_detail), null, () -> {
                        command[0] = FREE;
                        update.run();
                        redraw[0].run();
                    });
                    if (chosen) {
                        android.widget.ImageView tick = new android.widget.ImageView(ui.context);
                        tick.setImageDrawable(ui.check(PulseUi.PRIMARY, 24));
                        tick.setImportantForAccessibility(android.view.View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                        row.addView(tick, new LinearLayout.LayoutParams(ui.dp(24), ui.dp(24)));
                        row.setContentDescription(row.getContentDescription() + ", " + Text.get(R.string.chosen));
                    }
                    row.setSelected(chosen);
                }
                ui.full(commands, group);
            };
            redraw[0].run();
            ui.section(body, Text.get(R.string.padel_slot_title));
            ui.full(body, ui.text(Text.get(R.string.padel_slot_help), 13, PulseUi.SLATE, false));
            String[] slots = {"1", "2", "3", "4"};
            choices(slots, new String[]{Text.get(R.string.padel_command_n, 1), Text.get(R.string.padel_command_n, 2), Text.get(R.string.padel_command_n, 3), Text.get(R.string.padel_command_n, 4)}, slot, update);
        }

        /** The padel list's «Nothing» choice: saving it frees the gesture. */
        private static final String FREE = "free";

        private static String padelHint(String command) {
            return switch (command) {
                case "ponto" -> Text.get(R.string.padel_hint_point);
                case "adversario" -> Text.get(R.string.padel_hint_opponent);
                case "desfazer" -> Text.get(R.string.padel_hint_undo);
                default -> Text.get(R.string.padel_hint_score);
            };
        }

        private void vibration(String[] value) {
            ui.section(body, Text.get(R.string.vibration));
            ui.full(body, new VibrationPicker(ui, value[0], spec -> value[0] = spec).view());
        }

        private void profile(String[] value) {
            ui.section(body, Text.get(R.string.profile));
            List<String> values = new ArrayList<>();
            List<String> labels = new ArrayList<>();
            values.add("");
            labels.add(Text.get(R.string.profile_next));
            for (String name : profiles) { values.add(name); labels.add(name); }
            choices(values.toArray(new String[0]), labels.toArray(new String[0]), value);
        }

        /** The macro's steps, each picked with this same sheet, and the pause between them. */
        private void macro(String[] value) {
            Macro start = Macro.read(value[0]);
            List<Profiles.Action> steps = new ArrayList<>(start.steps());
            String[] pause = {Integer.toString(start.pauseMs())};
            ui.section(body, Text.get(R.string.steps));
            LinearLayout list = ui.column();
            ui.full(body, list);
            Runnable store = () -> value[0] = new Macro(Integer.parseInt(pause[0]), steps).write();
            Runnable[] redraw = new Runnable[1];
            redraw[0] = () -> {
                list.removeAllViews();
                LinearLayout group = ui.group();
                for (int i = 0; i < steps.size(); i++) {
                    int index = i;
                    Profiles.Action step = steps.get(i);
                    ui.item(group, (i + 1) + ". " + describe(step), Text.get(R.string.tap_to_remove), null, () -> {
                        steps.remove(index);
                        store.run();
                        redraw[0].run();
                    });
                }
                if (steps.size() < Macro.MAX_STEPS) {
                    ui.item(group, Text.get(R.string.add_step), steps.isEmpty() ? Text.get(R.string.no_steps_yet) : null, null, () ->
                            new Sheet(ui, Text.get(R.string.step_n, steps.size() + 1), gesture, null, profiles, new Result() {
                                @Override public void save(Profiles.Action action) {
                                    if ("macro".equals(action.type())) return;
                                    steps.add(action);
                                    store.run();
                                    redraw[0].run();
                                }

                                @Override public void remove() { }
                            }).showCatalogue());
                }
                ui.full(list, group);
            };
            redraw[0].run();
            ui.section(body, Text.get(R.string.pause_between_steps));
            choices(new String[]{"0", "1000", "3000", "5000"}, new String[]{Text.get(R.string.none_f), Text.get(R.string.one_second), Text.get(R.string.three_seconds), Text.get(R.string.five_seconds)}, pause, store);
            store.run();
        }

        private void hands(String[] value) {
            int[] marks = WatchTools.handsConfig(value[0]);
            if (marks == null) marks = new int[]{15, 45, 8};
            ui.section(body, Text.get(R.string.positions));
            ui.full(body, ui.text(Text.get(R.string.positions_help), 13, PulseUi.SLATE, false));
            ui.gap(body, 8);
            EditText hour = input(Integer.toString(marks[0]), Text.get(R.string.hour_hand_hint));
            EditText minute = input(Integer.toString(marks[1]), Text.get(R.string.minute_hand_hint));
            EditText seconds = input(Integer.toString(marks[2]), Text.get(R.string.seconds_hint));
            for (EditText field : new EditText[]{hour, minute, seconds}) field.setInputType(InputType.TYPE_CLASS_NUMBER);
            ui.full(body, hour);
            ui.gap(body, 6);
            ui.full(body, minute);
            ui.gap(body, 6);
            ui.full(body, seconds);
            Runnable update = () -> value[0] = hour.getText() + " " + minute.getText() + " " + seconds.getText();
            for (EditText field : new EditText[]{hour, minute, seconds}) field.addTextChangedListener(new SimpleWatcher(t -> update.run()));
        }

        private void text(Kind kind, String[] value) {
            ui.section(body, Text.get(R.string.setting_title));
            ui.full(body, ui.text(kind.hint(), 13, PulseUi.SLATE, false));
            ui.gap(body, 8);
            EditText input = input(value[0], "");
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
            input.setMinLines(3);
            input.setGravity(Gravity.TOP | Gravity.START);
            input.addTextChangedListener(new SimpleWatcher(text -> value[0] = text));
            ui.full(body, input);
        }

        private EditText input(String value, String hint) {
            EditText input = new EditText(ui.context);
            input.setText(value);
            input.setHint(hint);
            input.setTextSize(15);
            input.setTextColor(PulseUi.INK);
            input.setHintTextColor(PulseUi.SLATE);
            input.setMinHeight(ui.dp(52));
            input.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
            input.setBackground(ui.shape(PulseUi.SURFACE, 12, PulseUi.OUTLINE));
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            input.setContentDescription(hint);
            return input;
        }
    }

    private static final class SimpleWatcher implements android.text.TextWatcher {
        private final Consumer<String> change;
        SimpleWatcher(Consumer<String> change) { this.change = change; }
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
        @Override public void afterTextChanged(android.text.Editable s) { change.accept(s.toString()); }
    }
}
