package io.github.ricardodacp.kronabyunofficial;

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

    record Kind(String key, int group, int nameId, int descriptionId, Setting setting,
                String[] values, int[] labelIds, int hintId) {
        Kind(String key, int group, int nameId, int descriptionId, Setting setting) {
            this(key, group, nameId, descriptionId, setting, null, null, 0);
        }
        String name() { return Text.get(nameId); }
        String description() { return Text.get(descriptionId); }
        String hint() { return hintId == 0 ? "" : Text.get(hintId); }

        String[] labels() {
            return labelIds == null ? null : java.util.Arrays.stream(labelIds).mapToObj(Text::get).toArray(String[]::new);
        }
    }

    /**
     * The watch's own Timer on the crown press: the app leaves the press to the firmware, which sets and runs the
     * timer by itself, with no round trip to the phone. Only the crown's single press can hold it.
     */
    static final String WATCH_TIMER = "watch_timer";

    private static final int[] GROUPS = {R.string.catalog_padel, R.string.group_phone, R.string.group_watch, R.string.group_profiles, R.string.group_links};

    static final List<Kind> KINDS = List.of(
            new Kind("padel", R.string.catalog_padel, R.string.kind_padel, R.string.kind_padel_desc, Setting.PADEL),
            new Kind("media", R.string.group_phone, R.string.kind_media, R.string.kind_media_desc, Setting.CHOICE,
                    new String[]{"toggle", "next", "previous"}, new int[]{R.string.media_play_pause, R.string.media_next, R.string.media_previous}, 0),
            new Kind("ring", R.string.group_phone, R.string.action_find_phone, R.string.kind_ring_desc, Setting.NONE),
            new Kind("dnd", R.string.group_phone, R.string.kind_dnd, R.string.kind_dnd_desc, Setting.NONE),
            new Kind("torch", R.string.group_phone, R.string.kind_torch, R.string.kind_torch_desc, Setting.NONE),
            new Kind("alarm_stop", R.string.group_phone, R.string.kind_alarm_stop, R.string.kind_alarm_stop_desc, Setting.NONE),
            new Kind("alarm_snooze", R.string.group_phone, R.string.kind_alarm_snooze, R.string.kind_alarm_snooze_desc, Setting.NONE),
            new Kind("decline_call", R.string.group_phone, R.string.kind_decline_call, R.string.kind_decline_call_desc, Setting.TEXT, null, null,
                    R.string.kind_decline_call_hint),
            new Kind("camera", R.string.group_phone, R.string.kind_camera, R.string.kind_camera_desc, Setting.NONE),
            new Kind("watch_vibrate", R.string.group_watch, R.string.kind_vibrate, R.string.kind_vibrate_desc, Setting.VIBRATION),
            new Kind("watch_hands", R.string.group_watch, R.string.kind_hands, R.string.kind_hands_desc, Setting.HANDS),
            new Kind("watch_battery", R.string.group_watch, R.string.content_battery, R.string.kind_battery_desc, Setting.NONE),
            new Kind("morse_time", R.string.group_watch, R.string.kind_morse, R.string.kind_morse_desc, Setting.CHOICE,
                    new String[]{"150", "100", "220"}, new int[]{R.string.strength_normal, R.string.speed_fast, R.string.speed_slow}, 0),
            new Kind("stopwatch", R.string.group_watch, R.string.kind_stopwatch, R.string.kind_stopwatch_desc, Setting.NONE),
            new Kind("timer", R.string.group_watch, R.string.channel_timer, R.string.kind_timer_desc, Setting.NONE),
            new Kind(WATCH_TIMER, R.string.group_watch, R.string.kind_watch_timer, R.string.kind_watch_timer_desc, Setting.NONE),
            new Kind("dice", R.string.group_watch, R.string.kind_dice, R.string.kind_dice_desc, Setting.CHOICE,
                    new String[]{"6", "2", "4", "8", "10", "12"}, new int[]{R.string.dice_6, R.string.dice_coin, R.string.dice_4, R.string.dice_8, R.string.dice_10, R.string.dice_12}, 0),
            new Kind("tally", R.string.group_watch, R.string.demo_tally, R.string.kind_tally_desc, Setting.CHOICE,
                    new String[]{"+1", "-1", "+10", "0", "show"}, new int[]{R.string.tally_add1, R.string.tally_sub1, R.string.tally_add10, R.string.tally_reset, R.string.tally_show}, 0),
            new Kind("profile", R.string.group_profiles, R.string.action_switch_profile, R.string.kind_profile_desc, Setting.PROFILE),
            new Kind("macro", R.string.group_profiles, R.string.catalog_macro, R.string.kind_macro_desc, Setting.MACRO),
            new Kind("http", R.string.group_links, R.string.kind_http, R.string.kind_http_desc, Setting.TEXT, null, null,
                    R.string.kind_http_hint),
            new Kind("home", R.string.group_links, R.string.catalog_home_assistant, R.string.kind_home_desc, Setting.TEXT, null, null,
                    R.string.kind_home_hint),
            new Kind("mqtt", R.string.group_links, R.string.catalog_mqtt, R.string.kind_mqtt_desc, Setting.TEXT, null, null,
                    R.string.kind_mqtt_hint),
            new Kind("ifttt", R.string.group_links, R.string.catalog_ifttt, R.string.kind_ifttt_desc, Setting.TEXT, null, null,
                    R.string.kind_ifttt_hint),
            new Kind("intent", R.string.group_links, R.string.kind_intent, R.string.kind_intent_desc, Setting.TEXT, null, null,
                    R.string.kind_intent_hint),
            new Kind("slide", R.string.group_links, R.string.kind_slide, R.string.kind_slide_desc, Setting.TEXT, null, null,
                    R.string.kind_slide_hint));

    /** Whether an action can go on a gesture: the watch's own Timer only fits the crown's single press. */
    static boolean fits(String key, int button, int gesture) {
        return !WATCH_TIMER.equals(key) || button == 1 && gesture == 1;
    }

    private ActionCatalog() { }

    /** Section titles for the presses a function takes while it holds the watch buttons. */
    private static final java.util.Map<String, Integer> MODE_TITLES = java.util.Map.of(
            "timer", R.string.mode_timer_title,
            "stopwatch", R.string.mode_stopwatch_title,
            "tally", R.string.mode_tally_title,
            "dice", R.string.mode_dice_title);

    /** Each row: gesture, which control and press, what it does. */
    private static final java.util.Map<String, int[][]> MODE_PRESSES = java.util.Map.of(
            "timer", new int[][]{
                    {1, R.string.press_top, R.string.timer_add1},
                    {3, R.string.press_top_double, R.string.timer_add5},
                    {1, R.string.press_bottom, R.string.timer_sub1},
                    {3, R.string.press_bottom_double, R.string.timer_sub5},
                    {1, R.string.press_crown, R.string.timer_start_press},
                    {2, R.string.press_crown_long, R.string.timer_leave}},
            "stopwatch", new int[][]{
                    {1, R.string.press_top, R.string.stopwatch_pause_resume},
                    {1, R.string.press_bottom, R.string.stopwatch_zero},
                    {1, R.string.press_crown, R.string.stopwatch_show_again},
                    {2, R.string.press_crown_long, R.string.stopwatch_leave}},
            "tally", new int[][]{
                    {1, R.string.press_top, R.string.tally_adds1},
                    {3, R.string.press_top_double, R.string.tally_adds10},
                    {1, R.string.press_bottom, R.string.tally_takes1},
                    {3, R.string.press_bottom_double, R.string.tally_takes10},
                    {2, R.string.press_bottom_long, R.string.tally_resets},
                    {2, R.string.press_crown_long, R.string.tool_leaves}},
            "dice", new int[][]{
                    {1, R.string.press_any, R.string.dice_again},
                    {2, R.string.press_crown_long, R.string.tool_leaves}});

    private static final java.util.Map<String, java.util.function.Supplier<String>> MODE_NOTES = java.util.Map.of(
            "timer", () -> Text.get(R.string.mode_timer_note, WatchTools.ADJUST_SECONDS),
            "stopwatch", () -> Text.get(R.string.mode_stopwatch_note, WatchTools.PAUSED_SECONDS),
            "tally", () -> Text.get(R.string.mode_tally_note, WatchTools.ADJUST_SECONDS),
            "dice", () -> Text.get(R.string.mode_dice_note, WatchTools.ADJUST_SECONDS));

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
            case "timer", WATCH_TIMER -> SettingsUi.Icon.TIMER;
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
            case WATCH_TIMER -> Text.get(R.string.brief_watch_timer);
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
                for (int i = 0; i < kind.values().length; i++) if (kind.values()[i].equals(value)) yield kind.name() + ", " + Text.get(kind.labelIds()[i]).toLowerCase(Text.locale());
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
            case VIBRATION -> Text.get(R.string.kind_vibrate) + ", " + Vibration.describe(value).toLowerCase(Text.locale());
            case PROFILE -> value.isEmpty() ? Text.get(R.string.profile_next_action) : Text.get(R.string.profile_activate, value);
            case MACRO -> Macro.read(value).describe();
            case NUMBER -> value.isEmpty() ? kind.name() : kind.name() + ", " + WatchTools.formatDuration(Math.max(0, WatchTools.duration(value)));
            default -> kind.name();
        };
    }

    static String shortDescription(Profiles.Action action) {
        Kind kind = kind(action.type());
        if (kind == null) return action.type();
        if (kind.setting() == Setting.PADEL) return describe(action);
        if (kind.setting() == Setting.CHOICE) {
            for (int i = 0; i < kind.values().length; i++) {
                if (kind.values()[i].equals(action.value())) return Text.get(kind.labelIds()[i]);
            }
        }
        return kind.name();
    }

    /** Legacy profiles stored their automatic English and Portuguese labels as plain text. */
    static Profiles.Action relabel(Profiles.Action stored) {
        String label = stored.customLabel();
        if (label.isBlank()) return Profiles.Action.automatic(stored.type(), stored.value());
        Kind kind = kind(stored.type());
        if (kind == null) return stored;
        for (var locale : List.of(java.util.Locale.ENGLISH, java.util.Locale.forLanguageTag("pt-PT"))) {
            Profiles.Action migrated = Text.inLocale(locale, () -> {
                if (label.equals(shortDescription(stored))) return Profiles.Action.builtIn(stored.type(), stored.value());
                if (label.equals(describe(stored)) || label.equals(kind.name())
                        || kind.labelIds() != null && java.util.Arrays.asList(kind.labels()).contains(label)
                        || kind.setting() == Setting.PADEL && PadelScore.commandNames().contains(label)) {
                    return Profiles.Action.automatic(stored.type(), stored.value());
                }
                return stored;
            });
            if (migrated != stored) return migrated;
        }
        return stored;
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
        /** The watch button, so the list only offers what fits that gesture; -1 when unknown. */
        private int button = -1;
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

        Sheet onButton(int button) {
            this.button = button;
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
            boolean padel = PadelFeature.enabled(ui.context);
            for (int group : GROUPS) {
                if (group == R.string.catalog_padel && !padel) continue;
                ui.section(body, Text.get(group));
                LinearLayout list = ui.group();
                for (Kind kind : KINDS) {
                    if (kind.group() != group || !fits(kind.key(), button, gesture)) continue;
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
            String kept = same ? existing.customLabel() : "";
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
                Profiles.Action action = new Profiles.Action(kind.key(), config, name);
                dialog.dismiss();
                result.save(action);
            };
            java.util.function.Function<Profiles.Action, String> tester = result.tester();
            // The padel scorer and the watch's own Timer have nothing the phone could run as a test.
            if (tester != null && !kind.key().equals("padel") && !kind.key().equals(WATCH_TIMER)) {
                TextView tested = ui.text("", 13, PulseUi.SLATE, false);
                tested.setVisibility(View.GONE);
                tested.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
                ui.full(body, ui.secondary(Text.get(R.string.try_it), () -> {
                    String config = value[0].trim();
                    String problem = problem(kind.key(), config, profiles);
                    tested.setText(problem != null ? problem
                            : tester.apply(Profiles.Action.automatic(kind.key(), config)));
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
            ui.section(body, Text.get(MODE_TITLES.get(key)));
            LinearLayout list = ui.group();
            for (int[] row : MODE_PRESSES.get(key)) {
                LinearLayout line = ui.row();
                line.setMinimumHeight(ui.dp(60));
                line.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(8));
                WatchView.GestureMark mark = new WatchView.GestureMark(ui.context, row[0], PulseUi.BRASS);
                line.addView(mark, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(24)));
                LinearLayout words = ui.column();
                ui.full(words, ui.text(Text.get(row[1]), 13, PulseUi.SLATE, false));
                ui.full(words, ui.text(Text.get(row[2]), 16, PulseUi.INK, false));
                ui.weight(line, words);
                line.setContentDescription(Text.get(R.string.labeled_detail, Text.get(row[1]), Text.get(row[2])));
                line.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
                ui.full(list, line);
            }
            ui.full(body, list);
            ui.gap(body, 8);
            ui.full(body, ui.text(MODE_NOTES.get(key).get(), 13, PulseUi.SLATE, false));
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
