package io.github.ricardodacp.kronabyunofficial;

import android.app.Activity;
import android.app.Dialog;
import android.content.ComponentName;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Notification and call alerts. Each alert is an hour on the dial with its vibration, shared by any number of
 * apps, calls or specific people. Seen by hour or by app; both open the same hour editor.
 */
final class AlertsScreen {
    interface Host {
        void pickContact(Consumer<String> onName);
        void refresh();
        void askContacts(Runnable granted);
    }

    private static final String KEY = "alert_rules";
    private static final String VIEW = "alerts_view";
    private static String[][] suggestions() {
        return new String[][]{
                {AlertRules.CALLS, Text.get(R.string.calls)}, {"com.whatsapp", "WhatsApp"},
                {"com.google.android.calendar", Text.get(R.string.app_calendar)}, {"com.google.android.gm", "Gmail"},
                {"com.google.android.apps.messaging", Text.get(R.string.app_messages)}};
    }

    private final Activity activity;
    private final PulseUi ui;
    private final SharedPreferences preferences;
    private final Host host;
    private final PackageManager packages;
    private final Map<String, Drawable> icons = new LinkedHashMap<>();
    private final SettingsUi settings;

    AlertsScreen(Activity activity, PulseUi ui, SharedPreferences preferences, Host host) {
        this.activity = activity;
        this.ui = ui;
        this.preferences = preferences;
        this.host = host;
        this.packages = activity.getPackageManager();
        this.settings = new SettingsUi(ui);
        migrate();
    }

    private void migrate() {
        if (preferences.contains(KEY)) return;
        List<AlertRules.Alert> named = new ArrayList<>();
        for (AlertRules.Alert alert : AlertRules.migrate(preferences.getString("notification_rules", "[]"))) {
            List<AlertRules.Trigger> triggers = new ArrayList<>();
            for (AlertRules.Trigger trigger : alert.triggers()) {
                triggers.add(new AlertRules.Trigger(trigger.source(), appName(trigger.source()), trigger.person(), trigger.text()));
            }
            named.add(alert.withTriggers(triggers));
        }
        preferences.edit().putString(KEY, AlertRules.write(named)).apply();
    }

    List<AlertRules.Alert> alerts() {
        return AlertRules.read(preferences.getString(KEY, "[]"));
    }

    private void store(List<AlertRules.Alert> alerts) {
        preferences.edit().putString(KEY, AlertRules.write(alerts)).apply();
        WatchService service = WatchService.active();
        if (service != null) service.settingsChanged();
    }

    // ------------------------------------------------------------------ list

    void build(LinearLayout content) {
        List<AlertRules.Alert> alerts = alerts();
        if (!listenerAllowed()) {
            ui.gap(content, 16);
            LinearLayout card = ui.card(PulseUi.SURFACE);
            TextView flag = ui.kicker(Text.get(R.string.attention), PulseUi.RED);
            flag.setCompoundDrawablesRelativeWithIntrinsicBounds(ui.led(PulseUi.Led.FAULT, 7), null, null, null);
            flag.setCompoundDrawablePadding(ui.dp(8));
            ui.full(card, flag);
            ui.gap(card, 10);
            ui.full(card, ui.text(Text.get(R.string.alerts_no_access), 16, PulseUi.INK, true));
            ui.gap(card, 4);
            ui.full(card, ui.text(Text.get(R.string.alerts_no_access_detail), 14, PulseUi.DIM, false));
            ui.gap(card, 12);
            ui.full(card, ui.secondary(Text.get(R.string.grant_access), () -> activity.startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))));
            ui.full(content, card);
        }

        ui.section(content, Text.get(R.string.alerts_section));
        LinearLayout master = ui.group();
        ui.toggle(master, Text.get(R.string.tile_label), Text.get(R.string.alerts_master_detail),
                preferences.getBoolean("notification_rules_on", false), on -> {
                    preferences.edit().putBoolean("notification_rules_on", on).apply();
                    WatchService service = WatchService.active();
                    if (service != null) service.settingsChanged();
                });
        ui.full(content, master);

        if (alerts.isEmpty()) {
            ui.section(content, Text.get(R.string.alerts_start_with));
            LinearLayout suggestions = ui.group();
            int position = 1;
            for (String[] suggestion : suggestions()) {
                if (!suggestion[0].equals(AlertRules.CALLS) && !installed(suggestion[0])) continue;
                int hour = position++;
                hourRow(suggestions, hour, List.of(new AlertRules.Trigger(suggestion[0], suggestion[1], "", "")),
                        Text.get(R.string.tap_to_set_up), true,
                        () -> edit(AlertRules.Alert.single(suggestion[0], suggestion[1], "", "", hour, "s:2:n:n"), true));
                if (position > 4) break;
            }
            ui.full(content, suggestions);
        } else {
            boolean byApp = "app".equals(preferences.getString(VIEW, "hour"));
            ui.gap(content, 20);
            LinearLayout tabs = ui.segmented(new String[]{Text.get(R.string.alerts_by_hour), Text.get(R.string.alerts_by_app)}, null, byApp ? 1 : 0, choice -> {
                preferences.edit().putString(VIEW, choice == 1 ? "app" : "hour").apply();
                host.refresh();
            });
            ui.full(content, tabs);
            ui.gap(content, 12);
            LinearLayout list = ui.group();
            if (byApp) appList(list, alerts);
            else hourList(list, alerts);
            ui.full(content, list);
        }
        ui.gap(content, 12);
        ui.full(content, ui.primary(Text.get(R.string.alert_new), this::startNew));
        if (!alerts.isEmpty()) {
            ui.gap(content, 10);
            TextView note = ui.text(Text.get(R.string.alerts_one_alert_per_app),
                    13, PulseUi.DIM, false);
            note.setPadding(ui.dp(4), 0, ui.dp(4), 0);
            ui.full(content, note);
        }
    }

    private void hourList(LinearLayout list, List<AlertRules.Alert> alerts) {
        List<AlertRules.Alert> sorted = new ArrayList<>(alerts);
        sorted.sort(Comparator.comparingInt(alert -> alert.position() == 0 ? 13 : alert.position()));
        for (AlertRules.Alert alert : sorted) {
            hourRow(list, alert.position(), alert.triggers(), detail(alert), alert.enabled(), () -> edit(alert, false));
        }
    }

    private void appList(LinearLayout list, List<AlertRules.Alert> alerts) {
        List<Object[]> rows = new ArrayList<>();
        for (AlertRules.Alert alert : alerts) for (AlertRules.Trigger trigger : alert.triggers()) rows.add(new Object[]{trigger, alert});
        rows.sort(Comparator.comparing(row -> AlertRules.fold(((AlertRules.Trigger) row[0]).title())));
        for (Object[] row : rows) {
            AlertRules.Trigger trigger = (AlertRules.Trigger) row[0];
            AlertRules.Alert alert = (AlertRules.Alert) row[1];
            LinearLayout line = ui.row();
            line.setMinimumHeight(ui.dp(64));
            line.setPadding(ui.dp(16), ui.dp(10), ui.dp(14), ui.dp(10));
            line.addView(icon(trigger.source()), new LinearLayout.LayoutParams(ui.dp(32), ui.dp(32)));
            ui.space(line, 14);
            LinearLayout words = ui.column();
            ui.full(words, ui.text(trigger.title(), 16, alert.enabled() ? PulseUi.INK : PulseUi.DIM, false));
            ui.full(words, ui.text(alert.enabled() ? (alert.position() == 0 ? Text.get(R.string.alert_no_hands) : AlertRules.At(alert.position()))
                    + ", " + vibration(alert) : Text.get(R.string.off), 13, PulseUi.DIM, false));
            ui.weight(line, words);
            DialPicker dial = new DialPicker(activity, true);
            dial.setPosition(alert.position());
            dial.setAlpha(alert.enabled() ? 1f : 0.4f);
            line.addView(dial, new LinearLayout.LayoutParams(ui.dp(36), ui.dp(36)));
            clickable(line, trigger.title(), () -> edit(alert, false));
            ui.full(list, line);
        }
    }

    private void hourRow(LinearLayout list, int position, List<AlertRules.Trigger> triggers, String detail, boolean enabled, Runnable click) {
        LinearLayout row = ui.row();
        row.setMinimumHeight(ui.dp(84));
        row.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
        DialPicker dial = new DialPicker(activity, true);
        dial.setPosition(position);
        dial.setAlpha(enabled ? 1f : 0.4f);
        row.addView(dial, new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)));
        ui.space(row, 14);
        LinearLayout words = ui.column();
        ui.full(words, ui.display(position == 0 ? Text.get(R.string.alert_no_hands) : Text.get(R.string.alert_hour_short, position), 22, enabled ? PulseUi.INK : PulseUi.DIM));
        LinearLayout strip = ui.row();
        int shown = 0;
        for (AlertRules.Trigger trigger : triggers) {
            if (shown == 6) break;
            strip.addView(icon(trigger.source()), new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)));
            ui.space(strip, 6);
            shown++;
        }
        if (triggers.size() > shown) strip.addView(ui.text("+" + (triggers.size() - shown), 13, PulseUi.DIM, true));
        if (triggers.size() == 1) strip.addView(ui.text(triggers.get(0).title(), 14, PulseUi.INK, false));
        ui.gap(words, 4);
        ui.full(words, strip);
        ui.gap(words, 4);
        ui.full(words, ui.text(enabled ? detail : Text.get(R.string.off), 13, PulseUi.DIM, false));
        ui.weight(row, words);
        StringBuilder names = new StringBuilder();
        for (AlertRules.Trigger trigger : triggers) names.append(names.length() == 0 ? "" : ", ").append(trigger.title());
        clickable(row, (position == 0 ? Text.get(R.string.alert_no_hands) : Text.plural(R.plurals.hours, position)) + ": " + names + ". " + detail, click);
        ui.full(list, row);
    }

    private static String detail(AlertRules.Alert alert) {
        int count = alert.triggers().size();
        String text = vibration(alert);
        return count == 1 ? Character.toUpperCase(text.charAt(0)) + text.substring(1) : alert.sources() + ", " + text;
    }

    private static String vibration(AlertRules.Alert alert) {
        return Text.get(R.string.alert_vibration_detail, Vibration.describe(alert.vibration()).toLowerCase(Text.locale()));
    }

    // ------------------------------------------------------------------ alert editor

    private void startNew() {
        AlertRules.Alert fresh = new AlertRules.Alert(null, List.of(), firstFree(alerts(), null), "s:2:n:n", 8, true);
        edit(fresh, fresh, true);
    }

    private void edit(AlertRules.Alert original, boolean isNew) {
        edit(original, original, isNew);
    }

    /**
     * Full-screen editor for one alert, in the order the owner thinks of it: what sets it off, where the hands
     * point, how it vibrates.
     *
     * @param saved the alert as stored, or the blank new one; leaving with anything else asks first
     * @param start what the form opens with, which differs from {@code saved} after «Juntar a esse alerta»
     */
    private void edit(AlertRules.Alert saved, AlertRules.Alert start, boolean isNew) {
        List<AlertRules.Alert> all = alerts();
        int[] position = {start.position()};
        int[] lastHour = {start.position() == 0 ? firstFree(all, saved.id()) : start.position()};
        String[] seconds = {Integer.toString(start.seconds())};
        String[] vibration = {start.vibration().isEmpty() ? "1" : start.vibration()};
        List<AlertRules.Trigger> triggers = new ArrayList<>(start.triggers());
        boolean[] enabled = {start.enabled()};
        String baseline = key(saved);
        java.util.function.Supplier<AlertRules.Alert> current = () ->
                new AlertRules.Alert(saved.id(), triggers, position[0], vibration[0], Integer.parseInt(seconds[0]), enabled[0]);

        SettingsUi.FullScreen[] screen = new SettingsUi.FullScreen[1];
        Runnable close = () -> {
            if (key(current.get()).equals(baseline)) screen[0].dialog.dismiss();
            else settings.confirmDiscard(Text.get(isNew ? R.string.alert_discard_new : R.string.discard_changes), screen[0].dialog::dismiss);
        };
        TextView error = ui.text(Text.get(R.string.alert_need_source), 14, PulseUi.ALERT, false);
        Runnable save = () -> {
            if (triggers.isEmpty()) {
                error.setVisibility(View.VISIBLE);
                error.announceForAccessibility(error.getText());
                screen[0].scroll.smoothScrollTo(0, 0);
                return;
            }
            if (!preferences.getBoolean("notification_rules_on", false)) preferences.edit().putBoolean("notification_rules_on", true).apply();
            store(AlertRules.put(alerts(), current.get()));
            screen[0].dialog.dismiss();
            host.refresh();
        };
        screen[0] = settings.fullScreen(isNew ? Text.get(R.string.alert_new) : Text.get(R.string.alert_edit), Text.get(R.string.save), close, save);
        LinearLayout body = screen[0].body;

        // What sets it off: the one required choice, first.
        ui.section(body, Text.get(R.string.alert_triggers));
        LinearLayout sources = ui.column();
        ui.full(body, sources);
        error.setVisibility(View.GONE);
        error.setPadding(ui.dp(4), ui.dp(10), ui.dp(4), 0);
        error.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.full(body, error);
        Runnable[] drawSources = new Runnable[1];
        java.util.function.Consumer<List<AlertRules.Trigger>> addSources = added -> {
            for (AlertRules.Trigger trigger : added) {
                if (triggers.stream().noneMatch(trigger::sameAs)) triggers.add(trigger);
            }
            drawSources[0].run();
            if (added.stream().anyMatch(AlertRules.Trigger::favorites) && !FavoriteContacts.allowed(activity)) {
                host.askContacts(drawSources[0]);
            }
        };
        drawSources[0] = () -> {
            sources.removeAllViews();
            if (!triggers.isEmpty()) error.setVisibility(View.GONE);
            if (triggers.isEmpty()) {
                TextView empty = ui.text(Text.get(R.string.alert_no_triggers), 14, PulseUi.DIM, false);
                empty.setPadding(ui.dp(4), 0, ui.dp(4), ui.dp(4));
                ui.full(sources, empty);
                return;
            }
            LinearLayout list = ui.group();
            for (int i = 0; i < triggers.size(); i++) {
                int index = i;
                AlertRules.Trigger trigger = triggers.get(i);
                AlertRules.Alert owner = AlertRules.owner(all, trigger, saved.id());
                LinearLayout line = ui.row();
                line.setMinimumHeight(ui.dp(60));
                line.setPadding(ui.dp(14), ui.dp(8), ui.dp(8), ui.dp(8));
                line.addView(icon(trigger.source()), new LinearLayout.LayoutParams(ui.dp(30), ui.dp(30)));
                ui.space(line, 12);
                LinearLayout words = ui.column();
                ui.full(words, ui.text(trigger.title(), 16, PulseUi.INK, false));
                String note = owner != null ? Text.get(R.string.alert_moves_here, owner.where())
                        : trigger.favorites() ? favoritesNote()
                        : trigger.person().isEmpty() && trigger.text().isEmpty()
                        ? Text.get(trigger.calls() ? R.string.filter_all_calls_tap : R.string.filter_all_notifications_tap)
                        : Text.get(R.string.alert_rule_only);
                ui.full(words, ui.text(note, 13, owner != null ? PulseUi.ACCENT : PulseUi.DIM, false));
                ui.weight(line, words);
                TextView remove = ui.button(Text.get(R.string.remove), PulseUi.ALERT, PulseUi.SURFACE, () -> {
                    triggers.remove(index);
                    drawSources[0].run();
                });
                remove.setContentDescription(Text.get(R.string.alert_remove_trigger, trigger.title()));
                remove.setTextSize(13);
                line.addView(remove);
                clickable(line, trigger.title() + ", " + note, () -> {
                    if (trigger.favorites()) {
                        if (!FavoriteContacts.allowed(activity)) host.askContacts(drawSources[0]);
                        else ui.snack(body, Text.get(R.string.alert_star_contacts));
                        return;
                    }
                    editTrigger(trigger, changed -> {
                        triggers.set(index, changed);
                        drawSources[0].run();
                    });
                });
                ui.full(list, line);
            }
            ui.full(sources, list);
        };
        drawSources[0].run();
        ui.gap(body, 10);
        ui.full(body, ui.secondary(Text.get(R.string.alert_add_sources), () -> chooseSources(triggers, false, addSources)));
        ui.gap(body, 2);
        // A narrower rule is the advanced case: a text button, a step quieter than «Juntar».
        ui.full(body, ui.button(Text.get(R.string.alert_person_or_word), PulseUi.ACCENT, android.graphics.Color.TRANSPARENT,
                () -> chooseSources(List.of(), true, added -> editTrigger(added.get(0), rule -> {
                    triggers.add(rule);
                    drawSources[0].run();
                }))));

        // The hands.
        ui.section(body, Text.get(R.string.hands));
        Map<Integer, AlertRules.Alert> takenBy = new LinkedHashMap<>();
        for (AlertRules.Alert alert : all) {
            if (!alert.id().equals(saved.id()) && alert.position() > 0) takenBy.putIfAbsent(alert.position(), alert);
        }
        LinearLayout handsSwitch = ui.group();
        ui.full(body, handsSwitch);
        LinearLayout hands = ui.column();
        ui.gap(body, 8);
        ui.full(body, hands);

        LinearLayout dialStage = ui.column();
        dialStage.setGravity(Gravity.CENTER_HORIZONTAL);
        dialStage.setBackground(ui.dotGrid(PulseUi.BG, 16, PulseUi.HAIRLINE));
        dialStage.setPadding(ui.dp(14), ui.dp(16), ui.dp(14), ui.dp(14));
        DialPicker dial = new DialPicker(activity, false);
        dial.setTaken(takenBy.keySet());
        dialStage.addView(dial, new LinearLayout.LayoutParams(ui.dp(220), ui.dp(220)));
        if (!takenBy.isEmpty()) {
            ui.gap(dialStage, 4);
            LinearLayout legend = ui.row();
            legend.setGravity(Gravity.CENTER);
            View ring = new View(activity);
            android.graphics.drawable.GradientDrawable mark = new android.graphics.drawable.GradientDrawable();
            mark.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            mark.setStroke(ui.dp(1) + 1, PulseUi.OUTLINE, ui.dpf(1.5f), ui.dpf(2.5f));
            ring.setBackground(mark);
            ring.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            legend.addView(ring, new LinearLayout.LayoutParams(ui.dp(14), ui.dp(14)));
            ui.space(legend, 8);
            legend.addView(ui.text(Text.get(R.string.alert_hour_taken_legend), 13, PulseUi.DIM, false));
            ui.full(dialStage, legend);
        }
        ui.gap(dialStage, 10);
        TextView hourLabel = ui.dot("", 30, PulseUi.INK);
        hourLabel.setGravity(Gravity.CENTER);
        hourLabel.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.full(dialStage, hourLabel);
        TextView caption = ui.text("", 14, PulseUi.DIM, false);
        caption.setGravity(Gravity.CENTER);
        ui.gap(dialStage, 2);
        ui.full(dialStage, caption);
        TextView join = ui.button("", PulseUi.INK, PulseUi.SURFACE, () -> {
            AlertRules.Alert other = takenBy.get(position[0]);
            if (other == null) return;
            List<AlertRules.Trigger> merged = new ArrayList<>(other.triggers());
            for (AlertRules.Trigger trigger : triggers) if (merged.stream().noneMatch(trigger::sameAs)) merged.add(trigger);
            screen[0].dialog.dismiss();
            edit(other, other.withTriggers(merged), false);
        });
        join.setTextColor(PulseUi.INK);
        LinearLayout.LayoutParams joinSize = new LinearLayout.LayoutParams(-2, -2);
        joinSize.topMargin = ui.dp(10);
        dialStage.addView(join, joinSize);
        ui.gap(dialStage, 12);
        Runnable[] show = new Runnable[1];
        TextView previous = ui.secondary(Text.get(R.string.previous), () -> {
            position[0] = position[0] <= 1 ? 12 : position[0] - 1;
            show[0].run();
        });
        previous.setContentDescription(Text.get(R.string.hour_previous));
        TextView next = ui.secondary(Text.get(R.string.next), () -> {
            position[0] = position[0] >= 12 ? 1 : position[0] + 1;
            show[0].run();
        });
        next.setContentDescription(Text.get(R.string.hour_next));
        ui.full(dialStage, ui.pair(previous, next));
        ui.full(hands, dialStage);

        ui.gap(hands, 16);
        TextView stayLabel = ui.text(Text.get(R.string.alert_stay), 14, PulseUi.DIM, true);
        stayLabel.setPadding(ui.dp(4), 0, 0, 0);
        ui.full(hands, stayLabel);
        ui.gap(hands, 8);
        LinearLayout stay = ui.row();
        ui.full(hands, stay);
        Runnable[] drawStay = new Runnable[1];
        drawStay[0] = () -> {
            stay.removeAllViews();
            for (int i = 0; i < AlertRules.DURATIONS.length; i++) {
                String value = Integer.toString(AlertRules.DURATIONS[i]);
                TextView chip = ui.chip(value + " s", value.equals(seconds[0]), () -> { seconds[0] = value; drawStay[0].run(); });
                chip.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(8));
                chip.setContentDescription(Text.get(R.string.seconds_value, value));
                ui.weight(stay, chip);
                if (i < AlertRules.DURATIONS.length - 1) ui.space(stay, 8);
            }
        };
        drawStay[0].run();

        show[0] = () -> {
            dial.setPosition(position[0]);
            hourLabel.setText(AlertRules.At(position[0]));
            AlertRules.Alert other = takenBy.get(position[0]);
            if (other == null) {
                caption.setText(Text.get(R.string.alert_tap_other_hour));
                join.setVisibility(View.GONE);
            } else {
                caption.setText(Text.get(R.string.alert_hour_has, other.sources()));
                join.setText(triggers.isEmpty() ? Text.get(R.string.alert_open_that) : Text.get(R.string.alert_join_that));
                join.setVisibility(View.VISIBLE);
            }
        };
        dial.setOnChange(hour -> { position[0] = hour; show[0].run(); });
        ui.toggle(handsSwitch, Text.get(R.string.alert_point_hands), Text.get(R.string.alert_point_hands_detail), position[0] > 0, on -> {
            if (on) position[0] = lastHour[0];
            else { lastHour[0] = position[0]; position[0] = 0; }
            hands.setVisibility(on ? View.VISIBLE : View.GONE);
            if (on) show[0].run();
        });
        hands.setVisibility(position[0] > 0 ? View.VISIBLE : View.GONE);
        if (position[0] > 0) show[0].run();

        // The vibration: the chosen one at a glance; every way to build one sits behind «Personalizar».
        ui.section(body, Text.get(R.string.vibration));
        LinearLayout card = ui.column();
        card.setPadding(ui.dp(18), ui.dp(14), ui.dp(16), ui.dp(14));
        VibrationPicker.Waveform wave = new VibrationPicker.Waveform(activity);
        card.addView(wave, new LinearLayout.LayoutParams(-1, ui.dp(40)));
        ui.gap(card, 10);
        LinearLayout cardRow = ui.row();
        LinearLayout cardWords = ui.column();
        TextView vibrationName = ui.text("", 16, PulseUi.INK, false);
        TextView vibrationDetail = ui.text("", 13, PulseUi.DIM, false);
        ui.full(cardWords, vibrationName);
        ui.full(cardWords, vibrationDetail);
        ui.weight(cardRow, cardWords);
        TextView customise = ui.text(Text.get(R.string.customise), 14, PulseUi.ACCENT, true);
        customise.setPadding(ui.dp(12), 0, 0, 0);
        cardRow.addView(customise);
        ui.full(card, cardRow);
        Runnable drawVibration = () -> {
            wave.setTimeline(Vibration.parse(vibration[0]));
            vibrationName.setText(Vibration.describe(vibration[0]));
            String summary = VibrationPicker.summary(vibration[0]);
            vibrationDetail.setText(summary == null ? "" : summary.substring(summary.indexOf(", ") + 2));
            card.setContentDescription(Text.get(R.string.vibration_card_description, summary));
        };
        drawVibration.run();
        card.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PulseUi.RIPPLE),
                ui.shape(PulseUi.SURFACE, 16, android.graphics.Color.TRANSPARENT), null));
        card.setOnClickListener(v -> customiseVibration(vibration[0], spec -> { vibration[0] = spec; drawVibration.run(); }));
        card.setFocusable(true);
        ui.full(body, card);

        if (!isNew) {
            ui.section(body, Text.get(R.string.alert_this));
            LinearLayout state = ui.group();
            ui.toggle(state, Text.get(R.string.alert_on), Text.get(R.string.alert_on_detail), enabled[0], on -> enabled[0] = on);
            ui.full(body, state);
            ui.gap(body, 8);
            ui.full(body, ui.button(Text.get(R.string.alert_delete), PulseUi.ALERT, android.graphics.Color.TRANSPARENT,
                    () -> new android.app.AlertDialog.Builder(activity).setTitle(Text.get(R.string.alert_delete_title))
                            .setMessage(Text.get(R.string.alert_delete_detail))
                            .setNegativeButton(Text.get(R.string.cancel), null)
                            .setPositiveButton(Text.get(R.string.delete), (d, w) -> {
                                List<AlertRules.Alert> alerts = alerts();
                                alerts.removeIf(alert -> alert.id().equals(saved.id()));
                                store(alerts);
                                screen[0].dialog.dismiss();
                                host.refresh();
                            }).show()));
        }

        // Trying it needs no apps: only the hands, how long they stay and the vibration.
        screen[0].bottom.setVisibility(View.VISIBLE);
        ui.full(screen[0].bottom, ui.secondary(Text.get(R.string.try_on_watch), () -> {
            WatchService service = WatchService.active();
            if (service == null || !service.ready()) { ui.snack(body, Text.get(R.string.connect_watch_first)); return; }
            service.showAlert(current.get());
            ui.snack(body, position[0] == 0 ? Text.get(R.string.alert_vibrating) : Text.get(R.string.alert_vibrating_pointing, AlertRules.at(position[0])));
        }));

        screen[0].dialog.show();
        if (isNew && triggers.isEmpty()) chooseSources(triggers, false, addSources);
    }

    /** Every way to build a vibration, in a sheet of its own over the editor. */
    private void customiseVibration(String spec, Consumer<String> chosen) {
        LinearLayout body = settings.sheetHeader(Text.get(R.string.vibration), Text.get(R.string.vibration_sheet_detail));
        String[] value = {spec};
        ui.full(body, new VibrationPicker(ui, spec, changed -> value[0] = changed).view());
        ui.gap(body, 16);
        Dialog sheet = ui.sheet(body);
        settings.buttons(body, Text.get(R.string.cancel), sheet::dismiss, Text.get(R.string.done), () -> {
            sheet.dismiss();
            chosen.accept(value[0]);
        });
        sheet.show();
    }

    /** The first hour from 1 that no other alert uses, or 1. */
    private static int firstFree(List<AlertRules.Alert> alerts, String except) {
        Set<Integer> used = new HashSet<>();
        for (AlertRules.Alert alert : alerts) if (!alert.id().equals(except)) used.add(alert.position());
        for (int hour = 1; hour <= 12; hour++) if (!used.contains(hour)) return hour;
        return 1;
    }

    /** Everything the editor changes, to tell whether leaving would lose anything. */
    private static String key(AlertRules.Alert alert) {
        StringBuilder text = new StringBuilder().append(alert.position()).append('|').append(alert.seconds()).append('|')
                .append(alert.vibration().isEmpty() ? "1" : alert.vibration()).append('|').append(alert.enabled());
        for (AlertRules.Trigger trigger : alert.triggers()) {
            text.append('|').append(trigger.source()).append('/').append(trigger.person()).append('/').append(trigger.text());
        }
        return text.toString();
    }

    private String favoritesNote() {
        int count = FavoriteContacts.count(activity);
        if (count < 0) return Text.get(R.string.contacts_need_access);
        if (count == 0) return Text.get(R.string.contacts_no_starred);
        return Text.plural(R.plurals.contacts_starred, count);
    }

    /** Edits who and what within one source. */
    private void editTrigger(AlertRules.Trigger trigger, Consumer<AlertRules.Trigger> saved) {
        LinearLayout body = ui.column();
        Dialog sheet = ui.sheet(body);
        LinearLayout top = ui.row();
        top.addView(icon(trigger.source()), new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40)));
        ui.space(top, 14);
        TextView name = ui.display(trigger.sourceName(), 26, PulseUi.INK);
        name.setAccessibilityHeading(true);
        ui.weight(top, name);
        ui.full(body, top);
        ui.gap(body, 12);
        ui.full(body, ui.text(trigger.calls() ? Text.get(R.string.filter_all_calls)
                : Text.get(R.string.filter_all_notifications_help),
                14, PulseUi.DIM, false));
        ui.section(body, Text.get(R.string.filter_from));
        EditText person = input(trigger.person(), Text.get(R.string.filter_name_or_number));
        ui.full(body, person);
        ui.gap(body, 6);
        ui.full(body, ui.button(Text.get(R.string.pick_from_contacts), PulseUi.ACCENT, PulseUi.SURFACE, () -> host.pickContact(person::setText)));
        ui.section(body, Text.get(R.string.filter_with_text));
        EditText text = input(trigger.text(), Text.get(R.string.filter_word_hint));
        ui.full(body, text);
        ui.gap(body, 18);
        ui.full(body, ui.primary(Text.get(R.string.done), () -> {
            sheet.dismiss();
            saved.accept(new AlertRules.Trigger(trigger.source(), trigger.sourceName(), person.getText().toString(), text.getText().toString()));
        }));
        sheet.show();
    }

    // ------------------------------------------------------------------ app picker

    /** Calls and the installed apps; several can be ticked, or one tapped when {@code single}. */
    private void chooseSources(List<AlertRules.Trigger> present, boolean single, Consumer<List<AlertRules.Trigger>> chosen) {
        LinearLayout body = ui.column();
        Dialog sheet = ui.sheet(body);
        TextView heading = ui.display(Text.get(single ? R.string.pick_app_title : R.string.add_to_alert_title), 26, PulseUi.INK);
        heading.setAccessibilityHeading(true);
        ui.full(body, heading);
        ui.gap(body, 12);
        EditText search = input("", Text.get(R.string.search_app));
        ui.full(body, search);
        ui.gap(body, 10);
        Map<String, String> ticked = new LinkedHashMap<>();
        TextView confirm = ui.primary(Text.get(R.string.add), () -> {
            if (ticked.isEmpty()) return;
            List<AlertRules.Trigger> added = new ArrayList<>();
            ticked.forEach((key, label) -> added.add(new AlertRules.Trigger(key, label, "", "")));
            sheet.dismiss();
            chosen.accept(added);
        });
        Runnable count = () -> {
            confirm.setText(ticked.isEmpty() ? Text.get(R.string.pick_one_or_more) : Text.get(R.string.add_count, ticked.size()));
            confirm.setAlpha(ticked.isEmpty() ? 0.5f : 1f);
        };
        if (!single) {
            count.run();
            ui.full(body, confirm);
            ui.gap(body, 10);
        }
        LinearLayout list = ui.group();
        ui.full(body, list);

        Set<String> already = new HashSet<>();
        for (AlertRules.Trigger trigger : present) if (trigger.person().isEmpty() && trigger.text().isEmpty()) already.add(trigger.source());
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = packages.queryIntentActivities(launcher, 0);
        apps.sort(new ResolveInfo.DisplayNameComparator(packages));
        List<String[]> entries = new ArrayList<>();
        entries.add(new String[]{AlertRules.CALLS, Text.get(R.string.calls)});
        entries.add(new String[]{AlertRules.FAVORITE_CALLS, Text.get(R.string.calls_favorites)});
        Set<String> seen = new HashSet<>();
        for (ResolveInfo app : apps) {
            String key = app.activityInfo.packageName;
            if (key.equals(activity.getPackageName()) || !seen.add(key)) continue;
            entries.add(new String[]{key, app.loadLabel(packages).toString()});
        }
        List<AlertRules.Alert> all = alerts();
        Runnable[] fill = new Runnable[1];
        fill[0] = () -> {
            list.removeAllViews();
            String query = AlertRules.fold(search.getText().toString());
            int shown = 0;
            for (String[] entry : entries) {
                boolean calls = entry[0].equals(AlertRules.CALLS) || entry[0].equals(AlertRules.FAVORITE_CALLS);
                if (!query.isEmpty() && !AlertRules.fold(entry[1] + (calls ? " " + Text.get(R.string.search_phone_word) : "")).contains(query)) continue;
                if (++shown > 80 && query.isEmpty()) break;
                boolean here = !single && already.contains(entry[0]);
                AlertRules.Alert owner = single ? null : AlertRules.owner(all, new AlertRules.Trigger(entry[0], entry[1], "", ""), null);
                LinearLayout row = ui.row();
                row.setMinimumHeight(ui.dp(58));
                row.setPadding(ui.dp(14), ui.dp(8), ui.dp(10), ui.dp(8));
                row.addView(icon(entry[0]), new LinearLayout.LayoutParams(ui.dp(32), ui.dp(32)));
                ui.space(row, 14);
                LinearLayout words = ui.column();
                ui.full(words, ui.text(entry[1], 16, PulseUi.INK, false));
                String detail = here ? Text.get(R.string.alert_already_here) : owner != null ? Text.get(R.string.alert_is_where, owner.where())
                        : entry[0].equals(AlertRules.FAVORITE_CALLS) ? Text.get(R.string.calls_favorites_detail)
                        : calls ? Text.get(R.string.calls_detail) : null;
                if (detail != null) ui.full(words, ui.text(detail, 13, PulseUi.DIM, false));
                ui.weight(row, words);
                if (single) {
                    clickable(row, entry[1], () -> {
                        sheet.dismiss();
                        chosen.accept(List.of(new AlertRules.Trigger(entry[0], entry[1], "", "")));
                    });
                } else {
                    CheckBox box = new CheckBox(activity);
                    box.setChecked(here || ticked.containsKey(entry[0]));
                    box.setEnabled(!here);
                    box.setButtonTintList(android.content.res.ColorStateList.valueOf(PulseUi.BRASS));
                    box.setContentDescription(entry[1]);
                    box.setOnCheckedChangeListener((b, on) -> {
                        if (on) ticked.put(entry[0], entry[1]); else ticked.remove(entry[0]);
                        count.run();
                    });
                    row.addView(box);
                    if (!here) row.setOnClickListener(v -> box.toggle());
                }
                ui.full(list, row);
            }
        };
        fill[0].run();
        search.addTextChangedListener(new Watcher(ignored -> fill[0].run()));
        sheet.show();
    }

    // ------------------------------------------------------------------ helpers

    private void clickable(LinearLayout row, String description, Runnable click) {
        row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PulseUi.RIPPLE), null,
                ui.shape(PulseUi.SURFACE, 0, android.graphics.Color.TRANSPARENT)));
        row.setOnClickListener(v -> click.run());
        row.setFocusable(true);
        row.setContentDescription(description);
    }

    private ImageView icon(String source) {
        ImageView image = new ImageView(activity);
        image.setImageDrawable(iconFor(source));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return image;
    }

    private Drawable iconFor(String source) {
        Drawable icon = icons.get(source);
        if (icon == null) {
            try {
                if (AlertRules.CALLS.equals(source) || AlertRules.FAVORITE_CALLS.equals(source)) {
                    ResolveInfo phone = packages.resolveActivity(new Intent(Intent.ACTION_DIAL), 0);
                    icon = phone != null ? phone.loadIcon(packages) : activity.getDrawable(android.R.drawable.sym_action_call);
                } else {
                    icon = packages.getApplicationIcon(source);
                }
            } catch (PackageManager.NameNotFoundException missing) {
                icon = activity.getDrawable(android.R.drawable.sym_def_app_icon);
            }
            icons.put(source, icon);
        }
        // A drawable can only sit in one view; give each view its own copy.
        return icon == null || icon.getConstantState() == null ? icon : icon.getConstantState().newDrawable().mutate();
    }

    private String appName(String source) {
        if (AlertRules.CALLS.equals(source)) return Text.get(R.string.calls);
        try {
            return packages.getApplicationLabel(packages.getApplicationInfo(source, 0)).toString();
        } catch (PackageManager.NameNotFoundException missing) {
            return source;
        }
    }

    private boolean installed(String source) {
        try {
            packages.getApplicationInfo(source, 0);
            return true;
        } catch (PackageManager.NameNotFoundException missing) {
            return false;
        }
    }

    private boolean listenerAllowed() {
        String enabled = Settings.Secure.getString(activity.getContentResolver(), "enabled_notification_listeners");
        return enabled != null && enabled.contains(new ComponentName(activity, PhoneNotifications.class).flattenToString());
    }

    private EditText input(String value, String hint) {
        EditText input = new EditText(activity);
        input.setText(value);
        input.setHint(hint);
        input.setTextSize(15);
        input.setTextColor(PulseUi.INK);
        input.setHintTextColor(PulseUi.DIM);
        input.setMinHeight(ui.dp(52));
        input.setPadding(ui.dp(14), ui.dp(10), ui.dp(14), ui.dp(10));
        input.setBackground(ui.shape(PulseUi.SURFACE, 12, PulseUi.OUTLINE));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setContentDescription(hint);
        return input;
    }

    private static final class Watcher implements android.text.TextWatcher {
        private final Consumer<String> change;
        Watcher(Consumer<String> change) { this.change = change; }
        @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
        @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
        @Override public void afterTextChanged(android.text.Editable s) { change.accept(s.toString()); }
    }
}
