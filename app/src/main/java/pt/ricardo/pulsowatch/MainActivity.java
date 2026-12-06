package pt.ricardo.pulsowatch;

import static pt.ricardo.pulsowatch.PulseUi.*;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class MainActivity extends Activity {
    private static final int BLUETOOTH_REQUEST = 24;
    private enum SettingsPage { ROOT, DIALS, DIAL_EDITOR, PADEL, AUTOMATION, MAINTENANCE }

    private static final String[] TABS = {"Início", "Botões", "Alertas", "Atividade", "Ajustes"};
    private static final SettingsUi.Icon[] TAB_ICONS = {SettingsUi.Icon.HOME, SettingsUi.Icon.WATCH, SettingsUi.Icon.BELL,
            SettingsUi.Icon.STEPS, SettingsUi.Icon.TOOLS};
    private final Runnable observer = this::onServiceChanged;
    private ProfileStore store;
    private PulseUi ui;
    private SettingsUi settingsUi;
    private String appVersion = "";
    private SettingsPage settingsPage = SettingsPage.ROOT;
    private DialSettingsScreen dialSettings;
    private TextView settingsConnection;
    private TextView settingsWatchName;
    private android.window.OnBackInvokedCallback settingsBack;
    private StepHistory stepHistory;
    private ActivityDashboard activityDashboard;
    private LinearLayout root;
    private LinearLayout content;
    private TextView status;
    /** «Alarme se deixares o relógio» on Alertas, for the action that answers a tap on the out-of-range alert. */
    private android.widget.Switch leftBehind;
    /** What the selected watch lacked when the screen was drawn: a change redraws it. */
    private String renderedSupport = "";
    private TextView connect;
    /** Under the connect button when a saved pairing is stale: Android only lets the person forget it. */
    private TextView forgetPairing;
    private TextView events;
    private TextView result;
    private TextView battery;
    private TextView batteryChip;
    /** Hero instruments on Início: the watch's name, the battery gauge, the Bluetooth link and today's steps. */
    private TextView heroName, batteryValue, linkValue;
    private PulseUi.Meter batteryMeter, linkMeter, stepsMeter;
    private android.widget.Switch test;
    private WatchView watchView;
    private View nav;
    private LinearLayout snack;
    private TextView snackText, snackAction;
    private WatchDiscovery discovery;
    private ActionRunner tools;
    private int tab;
    private int selectedButton;
    private long flashedAt;
    private Profiles.Profile editing;
    private Consumer<String> contactPicked;
    private Runnable contactsGranted;
    private static final int CONTACTS_REQUEST = 42;
    private static final int PICK_CONTACT = 41;
    private static final int PICK_QUIET_CONTACT = 43;
    private Consumer<QuietHours.Contact> quietContactPicked;
    private final AlertsScreen.Host alertHost = new AlertsScreen.Host() {
        @Override public void pickContact(Consumer<String> onName) {
            contactPicked = onName;
            try {
                startActivityForResult(new Intent(Intent.ACTION_PICK, android.provider.ContactsContract.Contacts.CONTENT_URI), PICK_CONTACT);
            } catch (android.content.ActivityNotFoundException missing) {
                toast("Não há uma app de contactos.");
            }
        }

        @Override public void refresh() { render(); }

        @Override public void askContacts(Runnable granted) {
            contactsGranted = granted;
            requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, CONTACTS_REQUEST);
        }
    };

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == PICK_QUIET_CONTACT) {
            Consumer<QuietHours.Contact> picked = quietContactPicked;
            quietContactPicked = null;
            if (result != RESULT_OK || data == null || data.getData() == null || picked == null) return;
            QuietHours.Contact contact = FavoriteContacts.picked(this, data.getData());
            if (contact == null) toast("Não foi possível ler o contacto.");
            else picked.accept(contact);
            return;
        }
        if (request != PICK_CONTACT || result != RESULT_OK || data == null || data.getData() == null || contactPicked == null) return;
        String[] columns = {android.provider.ContactsContract.Contacts.DISPLAY_NAME};
        try (android.database.Cursor cursor = getContentResolver().query(data.getData(), columns, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) contactPicked.accept(cursor.getString(0));
        } catch (SecurityException | IllegalArgumentException denied) {
            toast("Não foi possível ler o contacto. Escreve o nome.");
        }
        contactPicked = null;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        ui = new PulseUi(this);
        settingsUi = new SettingsUi(ui);
        try { appVersion = getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (PackageManager.NameNotFoundException ignored) { }
        store = new ProfileStore(this);
        tools = new ActionRunner(this);
        stepHistory = new StepHistory(this);
        activityDashboard = new ActivityDashboard(ui, stepHistory, this::stepGoal, this::connectOrDisconnect);
        if (HealthExport.available(this)) activityDashboard.onHealthExport(this::exportHealth);
        if (state != null) {
            tab = state.getInt("tab");
            selectedButton = state.getInt("button");
            int page = state.getInt("settingsPage", 0);
            if (page >= 0 && page < SettingsPage.values().length) settingsPage = SettingsPage.values()[page];
        }
        // Android may have ended the connection service without starting it again; opening the app resumes it.
        WatchService.resume(this);
        render();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putInt("tab", tab);
        state.putInt("button", selectedButton);
        state.putInt("settingsPage", settingsPage.ordinal());
    }
    @Override protected void onStart() { super.onStart(); WatchService.observe(observer); refreshStatus(); }
    @Override protected void onRestart() { super.onRestart(); render(); }
    @Override protected void onStop() { WatchService.removeObserver(observer); stopDiscovery(); super.onStop(); }
    @Override protected void onDestroy() {
        updateSettingsBack(false);
        tools.close();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ frame

    private void render() {
        renderedSupport = supportSignature();
        status = connect = forgetPairing = events = result = battery = batteryChip = settingsWatchName = settingsConnection = null;
        heroName = batteryValue = linkValue = null;
        leftBehind = null;
        batteryMeter = linkMeter = stepsMeter = null;
        test = null;
        watchView = null;
        boolean home = tab == 0;
        boolean detail = tab == 4 && settingsPage != SettingsPage.ROOT;
        updateSettingsBack(detail);
        root = ui.column();
        root.setBackgroundColor(PulseUi.FOG);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            var bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
            root.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });

        if (detail) {
            LinearLayout back = ui.row();
            back.setPadding(ui.dp(16), ui.dp(8), ui.dp(16), ui.dp(4));
            String parent = settingsPage == SettingsPage.DIAL_EDITOR ? "Mostradores e ponteiros" : "Ajustes";
            View backButton = settingsUi.back(this::backToSettings);
            backButton.setContentDescription("Voltar a " + parent);
            back.addView(backButton, new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
            ui.space(back, 12);
            TextView where = ui.kicker(parent, PulseUi.DIM);
            where.setContentDescription(parent);
            ui.weight(back, where);
            ui.full(root, back);
        }

        ScrollView scroller = new ScrollView(this);
        scroller.setFillViewport(true);
        scroller.setBackgroundColor(PulseUi.FOG);
        content = ui.column();
        content.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(28));
        LinearLayout page = ui.column();
        if (home) {
            page.addView(hero(), new LinearLayout.LayoutParams(-1, -2));
        }
        page.addView(content, new LinearLayout.LayoutParams(-1, -2));
        scroller.addView(page, new ScrollView.LayoutParams(-1, -2));
        root.addView(scroller, new LinearLayout.LayoutParams(-1, 0, 1));
        switch (tab) {
            case 0 -> home();
            case 1 -> buttons();
            case 2 -> alerts();
            case 3 -> activityDashboard.reset();
            default -> settings();
        }
        nav = detail ? null : navigation();
        if (nav != null) root.addView(nav, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        if (snack != null) {
            if (snack.getParent() instanceof android.view.ViewGroup parent) parent.removeView(snack);
            placeSnack();
        }
        var controller = getWindow().getInsetsController();
        if (controller != null) {
            int lightStatus = android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
            int lightNav = android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            int wanted = PulseUi.night ? 0 : lightStatus | lightNav;
            controller.setSystemBarsAppearance(wanted, lightStatus | lightNav);
        }
        root.requestApplyInsets();
        refreshStatus();
    }

    /**
     * The bottom bar: outline icons over mono capitals. Where you are is ink with a single dot beneath, the rest dim;
     * a hairline separates the bar from the page instead of a tone or a shadow.
     */
    private View navigation() {
        LinearLayout bar = ui.row();
        bar.setBackgroundColor(PulseUi.BG);
        bar.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(6));
        for (int i = 0; i < TABS.length; i++) {
            int page = i;
            boolean chosen = i == tab;
            LinearLayout item = ui.column();
            item.setGravity(android.view.Gravity.CENTER);
            item.setMinimumHeight(ui.dp(60));
            View icon = settingsUi.icon(TAB_ICONS[i], chosen ? PulseUi.INK : PulseUi.DIM, android.graphics.Color.TRANSPARENT);
            LinearLayout.LayoutParams square = new LinearLayout.LayoutParams(ui.dp(28), ui.dp(26));
            square.gravity = android.view.Gravity.CENTER_HORIZONTAL;
            item.addView(icon, square);
            ui.gap(item, 4);
            TextView label = ui.mono(TABS[i], 10, chosen ? PulseUi.INK : PulseUi.DIM, true);
            label.setAllCaps(true);
            label.setLetterSpacing(0.08f);
            label.setGravity(android.view.Gravity.CENTER);
            label.setMaxLines(1);
            label.setEllipsize(android.text.TextUtils.TruncateAt.END);
            ui.full(item, label);
            View mark = new View(this);
            mark.setBackground(ui.shape(chosen ? PulseUi.INK : android.graphics.Color.TRANSPARENT, 2, android.graphics.Color.TRANSPARENT));
            LinearLayout.LayoutParams markSize = new LinearLayout.LayoutParams(ui.dp(4), ui.dp(4));
            markSize.gravity = android.view.Gravity.CENTER_HORIZONTAL;
            markSize.topMargin = ui.dp(4);
            item.addView(mark, markSize);
            item.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PulseUi.RIPPLE), null, null));
            item.setOnClickListener(v -> {
                if (tab == page) return;
                v.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK);
                tab = page;
                editing = null;
                settingsPage = SettingsPage.ROOT;
                render();
            });
            item.setContentDescription(TABS[i]);
            item.setSelected(chosen);
            item.setFocusable(true);
            bar.addView(item, new LinearLayout.LayoutParams(0, -2, 1));
        }
        LinearLayout frame = ui.column();
        View line = ui.rule();
        frame.addView(line, new LinearLayout.LayoutParams(-1, ui.dp(1)));
        frame.addView(bar, new LinearLayout.LayoutParams(-1, -2));
        return frame;
    }

    /**
     * Page title. Top-level tabs get a dot-matrix title, like a device readout; pages one level down use the
     * large sans so longer names stay easy to read.
     */
    private void title(String text, String detail) {
        boolean top = !(tab == 4 && settingsPage != SettingsPage.ROOT);
        ui.gap(content, top ? 28 : 12);
        TextView heading = top ? ui.dot(text, 38, PulseUi.INK) : ui.display(text, 28, PulseUi.INK);
        heading.setAccessibilityHeading(true);
        heading.setPadding(ui.dp(2), 0, 0, 0);
        ui.full(content, heading);
        if (detail != null) {
            TextView words = ui.text(detail, 15, PulseUi.DIM, false);
            words.setPadding(ui.dp(4), ui.dp(10), 0, 0);
            ui.full(content, words);
        }
    }

    // ------------------------------------------------------------------ Relógio

    /**
     * The watch as the instrument the app is built around: a top line with the app's name and the link LED, the drawn
     * watch on a dot grid, its name in dot matrix, and three gauges in one module: battery, Bluetooth link, steps.
     */
    private View hero() {
        LinearLayout hero = ui.column();
        hero.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(4));

        LinearLayout top = ui.row();
        top.setMinimumHeight(ui.dp(56));
        TextView brand = ui.kicker(getString(R.string.app_name), PulseUi.INK);
        brand.setTextSize(13);
        brand.setLetterSpacing(0.24f);
        brand.setAccessibilityHeading(true);
        brand.setContentDescription(getString(R.string.app_name));
        brand.setPadding(ui.dp(4), 0, 0, 0);
        ui.weight(top, brand);
        // The link state: an LED and a mono word in a hairline pill; it opens the connection sheet.
        status = ui.mono("", 11, PulseUi.INK, true);
        status.setAllCaps(true);
        status.setLetterSpacing(0.14f);
        status.setGravity(android.view.Gravity.CENTER_VERTICAL);
        status.setMinHeight(ui.dp(48));
        status.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PulseUi.RIPPLE),
                new android.graphics.drawable.InsetDrawable(ui.shape(android.graphics.Color.TRANSPARENT, 16, PulseUi.OUTLINE), 0, ui.dp(8), 0, ui.dp(8)), null));
        // After the background: an InsetDrawable would otherwise replace this padding with its own insets.
        status.setPadding(ui.dp(12), 0, ui.dp(14), 0);
        status.setCompoundDrawablePadding(ui.dp(8));
        status.setOnClickListener(v -> connectionSheet());
        status.setFocusable(true);
        PulseUi.press(status);
        top.addView(status);
        ui.full(hero, top);

        // The watch on its dot-grid substrate.
        android.widget.FrameLayout stage = new android.widget.FrameLayout(this);
        stage.setBackground(ui.dotGrid(PulseUi.BG, 16, android.graphics.Color.TRANSPARENT));
        watchView = new WatchView(this);
        watchView.setInteractive(button -> {
            tab = 1;
            editing = null;
            selectedButton = button;
            render();
        }, false);
        stage.addView(watchView, new android.widget.FrameLayout.LayoutParams(-1, ui.dp(272)));
        ui.full(hero, stage);

        heroName = ui.dot("", 30, PulseUi.INK);
        heroName.setGravity(android.view.Gravity.CENTER);
        heroName.setMaxLines(1);
        heroName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        heroName.setPadding(0, ui.dp(10), 0, ui.dp(16));
        ui.full(hero, heroName);

        LinearLayout gauges = ui.row();
        gauges.setGravity(android.view.Gravity.TOP);
        gauges.setBackground(ui.shape(PulseUi.SURFACE, 16, android.graphics.Color.TRANSPARENT));
        gauges.setPadding(0, ui.dp(14), 0, ui.dp(14));
        batteryMeter = new PulseUi.Meter(this, 10, WatchBattery.LOW_LEVEL);
        batteryValue = gauge(gauges, "Pilha", batteryMeter);
        gauges.addView(ui.rule(), new LinearLayout.LayoutParams(ui.dp(1), -1));
        linkMeter = new PulseUi.Meter(this, 4, -1).rising();
        linkValue = gauge(gauges, "Ligação", linkMeter);
        gauges.addView(ui.rule(), new LinearLayout.LayoutParams(ui.dp(1), -1));
        stepsMeter = new PulseUi.Meter(this, 10, -1);
        batteryChip = gauge(gauges, "Passos hoje", stepsMeter);
        ui.full(hero, gauges);

        battery = ui.text("", 14, PulseUi.RED, false);
        battery.setGravity(android.view.Gravity.CENTER);
        battery.setPadding(ui.dp(8), ui.dp(12), ui.dp(8), 0);
        battery.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.full(hero, battery);
        connect = ui.primary("Ligar relógio", this::connectOrDisconnect);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2);
        size.topMargin = ui.dp(12);
        hero.addView(connect, size);
        forgetPairing = ui.secondary("Abrir Bluetooth", () -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        forgetPairing.setVisibility(View.GONE);
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(-1, -2);
        under.topMargin = ui.dp(8);
        hero.addView(forgetPairing, under);
        return hero;
    }

    /** One gauge in the hero module: a kicker, a segmented meter and a mono reading. Returns the reading. */
    private TextView gauge(LinearLayout parent, String label, PulseUi.Meter meter) {
        LinearLayout cell = ui.column();
        cell.setPadding(ui.dp(14), 0, ui.dp(12), 0);
        TextView kicker = ui.kicker(label, PulseUi.DIM);
        kicker.setTextSize(10);
        kicker.setMaxLines(1);
        kicker.setEllipsize(android.text.TextUtils.TruncateAt.END);
        ui.full(cell, kicker);
        ui.gap(cell, 10);
        cell.addView(meter, new LinearLayout.LayoutParams(-1, ui.dp(14)));
        ui.gap(cell, 8);
        TextView value = ui.mono("—", 13, PulseUi.INK, true);
        value.setMaxLines(1);
        value.setEllipsize(android.text.TextUtils.TruncateAt.END);
        ui.full(cell, value);
        cell.setFocusable(true);
        cell.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        parent.addView(cell, new LinearLayout.LayoutParams(0, -2, 1));
        return value;
    }

    /** Opened from the status pill: the link to the watch, and the way out of it. */
    private void connectionSheet() {
        WatchService service = WatchService.active();
        boolean connected = service != null && service.ready();
        boolean connecting = connecting(service);
        String name = service != null ? service.watchName() : store.preferences.getString("watch_name", "O teu relógio");
        String state = connected ? "Ligado" + cellPhrase()
                : connecting ? "A ligar por Bluetooth…" : service == null ? "Desligado" : service.status;
        LinearLayout body = settingsUi.sheetHeader(name, state);
        android.app.Dialog sheet = ui.sheet(body);
        if (connected || connecting) {
            ui.full(body, ui.secondary(connected ? "Desligar" : "Parar de ligar", () -> {
                sheet.dismiss();
                service.disconnect();
            }));
            if (connected) {
                ui.gap(body, 10);
                ui.full(body, ui.secondary("Mudar de telemóvel", () -> {
                    sheet.dismiss();
                    transferWatch();
                }));
            }
        } else {
            ui.full(body, ui.primary(service == null ? "Ligar relógio" : "Tentar de novo", () -> {
                sheet.dismiss();
                connectOrDisconnect();
            }));
        }
        ui.gap(body, 10);
        ui.full(body, ui.secondary("Escolher outro relógio", () -> {
            sheet.dismiss();
            WatchService active = WatchService.active();
            if (active != null) active.disconnect();
            askForWatch();
        }));
        sheet.show();
    }

    private void home() {
        officialAppWarning();
        Profiles.Profile active = store.active();

        ui.section(content, "Perfil ativo");
        LinearLayout card = ui.column();
        card.setBackground(ui.shape(PulseUi.SURFACE, 16, android.graphics.Color.TRANSPARENT));
        card.setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(18));
        LinearLayout nameLine = ui.row();
        nameLine.setGravity(android.view.Gravity.BOTTOM);
        TextView name = ui.dot(active.name, 34, PulseUi.INK);
        name.setAccessibilityHeading(true);
        name.setContentDescription("Perfil ativo: " + active.name);
        ui.weight(nameLine, name);
        TextView count = ui.mono(gestureCount(active), 12, PulseUi.DIM, false);
        count.setPadding(ui.dp(10), 0, 0, ui.dp(4));
        nameLine.addView(count);
        ui.full(card, nameLine);
        ui.gap(card, 12);
        View divider = ui.rule();
        card.addView(divider, new LinearLayout.LayoutParams(-1, ui.dp(1)));
        ui.gap(card, 6);
        List<java.util.Map.Entry<Integer, Profiles.Action>> entries = active.entries();
        entries.sort(java.util.Map.Entry.comparingByKey());
        int shown = 0;
        for (var entry : entries) {
            if (shown++ == 5) break;
            int key = entry.getKey();
            LinearLayout line = ui.row();
            line.setMinimumHeight(ui.dp(50));
            line.setPadding(0, ui.dp(5), 0, ui.dp(5));
            WatchView.GestureMark mark = new WatchView.GestureMark(this, key % 16, PulseUi.INK);
            line.addView(mark, new LinearLayout.LayoutParams(ui.dp(44), ui.dp(18)));
            LinearLayout words = ui.column();
            ui.full(words, ui.text(entry.getValue().label(), 15, PulseUi.INK, false));
            String gesture = Profiles.gestureName(key % 16);
            TextView where = ui.mono(new String[]{"Cima", "Coroa", "Baixo"}[key / 16] + " · " + gesture, 11, PulseUi.DIM, false);
            where.setAllCaps(true);
            where.setLetterSpacing(0.06f);
            ui.gap(words, 3);
            ui.full(words, where);
            ui.weight(line, words);
            line.setContentDescription(Profiles.BUTTONS[key / 16] + ", " + gesture + ": " + entry.getValue().label());
            ui.full(card, line);
        }
        if (entries.size() > 5) {
            int more = entries.size() - 5;
            ui.full(card, ui.text(more == 1 ? "Mais 1 gesto em Botões" : "Mais " + more + " gestos em Botões", 13, PulseUi.DIM, false));
        }
        if (entries.isEmpty()) ui.full(card, ui.text("Este perfil ainda não faz nada. Escolhe o que faz cada botão.", 14, PulseUi.DIM, false));
        ui.gap(card, 16);
        LinearLayout actions = ui.row();
        ui.weight(actions, ui.primary("Editar botões", () -> { tab = 1; editing = active; render(); }));
        ui.space(actions, 8);
        TextView options = ui.secondary("Opções", () -> profileSheet(active));
        options.setContentDescription("Opções do perfil " + active.name);
        ui.weight(actions, options);
        ui.full(card, actions);
        ui.full(content, card);

        if (store.profiles.size() > 1) {
            ui.section(content, "Mudar de perfil");
            LinearLayout others = ui.group();
            for (Profiles.Profile profile : store.profiles) {
                if (profile == active) continue;
                LinearLayout row = ui.row();
                row.setMinimumHeight(ui.dp(68));
                row.setPadding(ui.dp(16), ui.dp(10), ui.dp(12), ui.dp(10));
                LinearLayout words = ui.column();
                ui.full(words, ui.text(profile.name, 17, PulseUi.INK, false));
                ui.gap(words, 3);
                ui.full(words, ui.mono(gestureCount(profile), 12, PulseUi.DIM, false));
                ui.weight(row, words);
                TextView activate = ui.secondary("Ativar", () -> activate(profile));
                activate.setContentDescription("Ativar " + profile.name);
                row.addView(activate);
                row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PulseUi.RIPPLE), null,
                        ui.shape(PulseUi.SURFACE, 0, android.graphics.Color.TRANSPARENT)));
                row.setOnClickListener(v -> profileSheet(profile));
                row.setContentDescription(profile.name + ", " + gestureCount(profile) + ". Toca para ver as opções.");
                row.setFocusable(true);
                ui.full(others, row);
            }
            ui.full(content, others);
        }
        ui.gap(content, 12);
        ui.full(content, ui.secondary("Novo perfil", this::newProfileMenu));
        ui.gap(content, 10);
        TextView note = ui.text("Também podes mudar de perfil no relógio, com a ação «Mudar de perfil» num botão.", 13, PulseUi.SLATE, false);
        note.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        ui.full(content, note);

        ui.section(content, "No relógio");
        LinearLayout watch = ui.group();
        List<WatchSettings.Alarm> alarms = WatchSettings.readAlarms(store.preferences.getString("alarms", "[]"));
        long on = alarms.stream().filter(WatchSettings.Alarm::enabled).count();
        watchItem(watch, WatchSupport.Feature.ALARMS, "Alarmes", null, alarms.isEmpty() ? "Nenhum" : on == 1 ? "1 ligado" : on + " ligados", this::alarms);
        ui.item(watch, "Mostradores e ponteiros", "Conteúdo, hora e calibração", null, () -> {
            tab = 4;
            editing = null;
            openSettings(SettingsPage.DIALS);
        });
        watchGroup(watch, null);
    }

    private static String gestureCount(Profiles.Profile profile) {
        int count = profile.entries().size();
        return count == 0 ? "Sem ações" : count == 1 ? "1 gesto com ação" : count + " gestos com ação";
    }

    private void activate(Profiles.Profile profile) {
        store.currentId = profile.id;
        save();
        render();
        toast("Perfil ativo: " + profile.name);
    }

    /** Everything about one profile: switch to it, edit its buttons, rename, copy or delete. */
    private void profileSheet(Profiles.Profile profile) {
        LinearLayout body = ui.column();
        android.app.Dialog sheet = ui.sheet(body);
        boolean active = profile.id.equals(store.currentId);
        ui.full(body, ui.kicker(active ? "Perfil ativo" : "Perfil", PulseUi.DIM));
        ui.gap(body, 8);
        TextView heading = ui.dot(profile.name, 32, PulseUi.INK);
        heading.setAccessibilityHeading(true);
        ui.full(body, heading);
        ui.gap(body, 6);
        ui.full(body, ui.mono(gestureCount(profile), 12, PulseUi.DIM, false));
        ui.gap(body, 16);
        if (!active) {
            ui.full(body, ui.primary("Ativar este perfil", () -> { sheet.dismiss(); activate(profile); }));
            ui.gap(body, 12);
        }
        LinearLayout group = ui.group();
        ui.item(group, "Editar botões", "O que faz cada gesto neste perfil", null, () -> {
            sheet.dismiss();
            tab = 1;
            editing = profile;
            render();
        });
        ui.item(group, "Mudar o nome", null, profile.name, () -> {
            sheet.dismiss();
            editName("Mudar o nome", profile.name, value -> { profile.name = value; save(); render(); });
        });
        ui.item(group, "Duplicar", "Cria uma cópia para adaptar", null, () -> {
            sheet.dismiss();
            editName("Duplicar perfil", profile.name + " (cópia)", value -> {
                store.profiles.add(profile.copy(value));
                save();
                render();
            });
        });
        ui.full(body, group);
        if (store.profiles.size() > 1) {
            ui.gap(body, 12);
            ui.full(body, ui.button("Eliminar perfil", PulseUi.RED, android.graphics.Color.TRANSPARENT, () -> new AlertDialog.Builder(this)
                    .setTitle("Eliminar «" + profile.name + "»?")
                    .setMessage("As ações deste perfil serão apagadas." + (active ? " O primeiro dos outros perfis passa a ativo." : ""))
                    .setNegativeButton("Cancelar", null)
                    .setPositiveButton("Eliminar", (d, w) -> {
                        sheet.dismiss();
                        store.profiles.remove(profile);
                        if (editing == profile) editing = null;
                        store.currentId = store.active().id;
                        save();
                        render();
                    }).show()));
        }
        sheet.show();
    }

    // ------------------------------------------------------------------ Botões

    private void buttons() {
        Profiles.Profile profile = editing != null && store.profiles.contains(editing) ? editing : store.active();
        editing = profile;
        title("Botões", "Toca num botão do relógio para ver os gestos.");
        ui.gap(content, 14);

        android.widget.HorizontalScrollView strip = new android.widget.HorizontalScrollView(this);
        strip.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = ui.row();
        for (Profiles.Profile item : store.profiles) {
            chips.addView(ui.chip(item.name, item == profile, () -> { editing = item; render(); }), new LinearLayout.LayoutParams(-2, -2));
            ui.space(chips, 8);
        }
        strip.addView(chips);
        ui.full(content, strip);
        if (!profile.id.equals(store.currentId)) {
            ui.gap(content, 10);
            LinearLayout inactive = ui.row();
            ui.weight(inactive, ui.text("Este perfil não está ativo.", 14, PulseUi.SLATE, false));
            inactive.addView(ui.secondary("Ativar", () -> { store.currentId = profile.id; save(); render(); }));
            ui.full(content, inactive);
        }

        LinearLayout stage = ui.column();
        stage.setBackground(ui.dotGrid(PulseUi.BG, 16, PulseUi.HAIRLINE));
        stage.setPadding(0, ui.dp(8), 0, ui.dp(12));
        WatchView picture = new WatchView(this);
        picture.setInteractive(button -> { selectedButton = button; render(); }, true);
        picture.select(selectedButton);
        List<Integer> assigned = new ArrayList<>();
        StringBuilder spoken = new StringBuilder("Relógio, " + Profiles.BUTTONS[selectedButton]);
        for (int gesture : Profiles.GESTURES) {
            if (gesture == 11 && selectedButton != 1) continue;
            Profiles.Action action = profile.action(selectedButton, gesture);
            if (action == null) continue;
            assigned.add(gesture);
            spoken.append(". ").append(Profiles.gestureName(gesture)).append(": ").append(action.label());
        }
        int[] marks = new int[assigned.size()];
        SettingsUi.Icon[] glyphs = new SettingsUi.Icon[assigned.size()];
        for (int i = 0; i < marks.length; i++) {
            marks[i] = assigned.get(i);
            glyphs[i] = ActionCatalog.icon(profile.action(selectedButton, marks[i]));
        }
        int shown = selectedButton;
        picture.setActions(marks, glyphs, gesture -> editAction(profile, shown, gesture));
        picture.setContentDescription(marks.length == 0 ? spoken + ", sem ações" : spoken.toString());
        watchView = picture;
        stage.addView(picture, new LinearLayout.LayoutParams(-1, WatchView.stageHeight(marks.length, getResources().getDisplayMetrics().density)));
        LinearLayout segments = ui.segmented(new String[]{"Cima", "Coroa", "Baixo"}, Profiles.BUTTONS, selectedButton,
                button -> { selectedButton = button; render(); });
        segments.setPadding(ui.dp(12), 0, ui.dp(12), 0);
        ui.full(stage, segments);
        ui.gap(content, 14);
        ui.full(content, stage);

        ui.section(content, Profiles.BUTTONS[selectedButton]);
        LinearLayout gestures = ui.group();
        for (int gesture : Profiles.GESTURES) {
            if (gesture == 11 && selectedButton != 1) continue;
            gestureRow(gestures, profile, selectedButton, gesture);
        }
        ui.full(content, gestures);
        if (selectedButton == 1) {
            ui.gap(content, 8);
            ui.full(content, ui.text("Na coroa, a pressão longa dispara ao largar quando a pressão muito longa também tem ação.", 13, PulseUi.SLATE, false));
        }

    }

    private void gestureRow(LinearLayout group, Profiles.Profile profile, int button, int gesture) {
        Profiles.Action action = profile.action(button, gesture);
        LinearLayout row = ui.row();
        row.setMinimumHeight(ui.dp(64));
        row.setPadding(ui.dp(16), ui.dp(10), ui.dp(14), ui.dp(10));
        WatchView.GestureMark mark = new WatchView.GestureMark(this, gesture, action == null ? PulseUi.OUTLINE : PulseUi.INK);
        row.addView(mark, new LinearLayout.LayoutParams(ui.dp(56), ui.dp(24)));
        LinearLayout words = ui.column();
        TextView kind = ui.mono(Profiles.gestureName(gesture), 11, PulseUi.DIM, false);
        kind.setAllCaps(true);
        kind.setLetterSpacing(0.06f);
        ui.full(words, kind);
        ui.gap(words, 4);
        ui.full(words, ui.text(action == null ? "Livre" : action.label(), 16, action == null ? PulseUi.DIM : PulseUi.INK, action != null));
        ui.weight(row, words);
        if (action != null && !profile.isPadel()) {
            // Swapping is its own control on the row; tapping the row still opens the action's settings.
            TextView swap = ui.button("Trocar", PulseUi.INK, android.graphics.Color.TRANSPARENT, () -> editAction(profile, button, gesture, true));
            swap.setContentDescription("Trocar a ação de " + Profiles.gestureName(gesture).toLowerCase(java.util.Locale.ROOT));
            row.addView(swap, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, ui.dp(48)));
        }
        row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PulseUi.RIPPLE), null, ui.shape(PulseUi.SURFACE, 0, android.graphics.Color.TRANSPARENT)));
        row.setContentDescription(Profiles.gestureName(gesture) + ", " + (action == null ? "livre" : action.label()));
        row.setFocusable(true);
        row.setOnClickListener(v -> editAction(profile, button, gesture));
        ui.full(group, row);
    }

    private void editAction(Profiles.Profile profile, int button, int gesture) {
        editAction(profile, button, gesture, false);
    }

    private void editAction(Profiles.Profile profile, int button, int gesture, boolean swap) {
        List<String> names = new ArrayList<>();
        for (Profiles.Profile item : store.profiles) names.add(item.name);
        String where = Profiles.gestureName(gesture) + (button == 1 ? " na coroa" : button == 0 ? " no botão de cima" : " no botão de baixo");
        ActionCatalog.Sheet sheet = new ActionCatalog.Sheet(ui, where, gesture, profile.action(button, gesture), names,
                new ActionCatalog.Result() {
                    @Override public void save(Profiles.Action action) {
                        profile.set(button, gesture, action);
                        MainActivity.this.save();
                        render();
                        askPermissionsFor(action);
                    }

                    @Override public void remove() {
                        profile.set(button, gesture, null);
                        MainActivity.this.save();
                        render();
                    }

                    @Override public java.util.function.Function<Profiles.Action, String> tester() {
                        return MainActivity.this::tryAction;
                    }

                });
        if (profile.isPadel()) sheet.padelOnly();
        if (swap) sheet.showCatalogue(); else sheet.show();
    }

    private void askPermissionsFor(Profiles.Action action) {
        java.util.Set<String> types = new java.util.HashSet<>();
        types.add(action.type());
        boolean message = action.value() != null && !action.value().isBlank();
        if ("macro".equals(action.type())) {
            for (Profiles.Action step : Macro.read(action.value()).steps()) {
                types.add(step.type());
                if ("decline_call".equals(step.type()) && step.value() != null && !step.value().isBlank()) message = true;
            }
        }
        for (String type : types) askPermissionsFor(type, message);
    }

    private void askPermissionsFor(String type, boolean withMessage) {
        if (type.equals("decline_call")) {
            List<String> missing = new ArrayList<>();
            for (String permission : CallControl.permissions(withMessage)) {
                if (checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) missing.add(permission);
            }
            if (!missing.isEmpty()) requestPermissions(missing.toArray(new String[0]), 32);
        }
        if ((type.equals("alarm_stop") || type.equals("alarm_snooze")) && !PhoneNotifications.connected()) {
            toast("Dá acesso às notificações ao Kronaby para parar o alarme do telemóvel.");
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        }
        askPermissionsFor(type);
    }

    private void askPermissionsFor(String type) {
        if (type.equals("torch") && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 31);
        }
        if (type.equals("camera") && CameraShutter.active() == null
                && CameraShutter.hasPixelCamera(getPackageManager())) {
            toast("Ative «Kronaby: foto pelo relógio» para a foto ser tirada sozinha.");
            startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
        }
        if (type.equals("dnd") && !getSystemService(android.app.NotificationManager.class).isNotificationPolicyAccessGranted()) {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        }
    }

    private void newProfileMenu() {
        LinearLayout body = settingsUi.sheetHeader("Novo perfil", null);
        android.app.Dialog sheet = ui.sheet(body);
        LinearLayout group = ui.group();
        ui.item(group, "Perfil vazio", "Começa sem ações e escolhe cada gesto", null, () -> { sheet.dismiss(); newProfile(); });
        ui.item(group, "Perfil Padel", "Marca pontos no Marcador Padel", null, () -> { sheet.dismiss(); newPadel(); });
        ui.item(group, "Cópia do perfil ativo", "Parte de «" + store.active().name + "»", null, () -> {
            sheet.dismiss();
            editName("Duplicar perfil", store.active().name + " (cópia)", name -> {
                editing = store.active().copy(name);
                store.profiles.add(editing);
                save();
                render();
            });
        });
        ui.full(body, group);
        sheet.show();
    }

    // ------------------------------------------------------------------ Alertas

    private void alerts() {
        title("Alertas", "Junta apps, chamadas e contactos numa hora, com a sua vibração.");
        new AlertsScreen(this, ui, store.preferences, alertHost).build(content);

        ui.section(content, "Silêncio");
        LinearLayout silence = ui.group();
        QuietHours.Settings quiet = QuietHours.read(store.preferences);
        ui.item(silence, "Horas de silêncio", quiet.enabled() ? "Só passam: " + QuietHours.exceptions(quiet)
                        : "O relógio não vibra com notificações nem chamadas",
                quiet.enabled() ? QuietHours.span(quiet.start(), quiet.end()) : "Desligado", this::quietHours);
        ui.toggle(silence, "Seguir o Não incomodar do telemóvel", "Com o Não incomodar ligado, o relógio não vibra com notificações",
                flag("notify_follow_dnd"), value -> setFlag("notify_follow_dnd", value));
        watchItem(silence, WatchSupport.Feature.VIBRATION, "Lembrar até leres", "Volta a vibrar enquanto a notificação estiver no telemóvel",
                flag("notify_repeat_on") ? "A cada " + store.preferences.getInt("notify_repeat_minutes", 5) + " min" : "Desligado",
                this::repeatUntilRead);
        ui.toggle(silence, "Vibração mais forte", "Impulsos mais longos nas notificações e nos alertas do próprio relógio",
                flag("strong_vibration"), value -> setFlag("strong_vibration", value));
        watchGroup(silence, null);

        ui.section(content, "Relógio e telemóvel");
        LinearLayout distance = ui.group();
        WatchService linkedService = WatchService.active();
        watchToggle(distance, WatchSupport.Feature.OUT_OF_RANGE, "Vibrar quando perde o telemóvel",
                WatchSupport.known(store.preferences, selectedWatchAddress()) ? "O próprio relógio vibra duas vezes quando a ligação se perde"
                        : "O próprio relógio vibra duas vezes. Liga o relógio para confirmar que o permite",
                flag("out_of_range_vibrate"), value -> setFlag("out_of_range_vibrate", value));
        leftBehind = ui.toggle(distance, "Alarme se deixares o relógio", "O telemóvel toca se o relógio ficar longe 2 minutos; nunca nas horas de silêncio",
                flag("left_behind_alarm"), value -> setFlag("left_behind_alarm", value));
        watchItem(distance, WatchSupport.Feature.VIBRATION, "Encontrar relógio", "Vibra até premires um botão, no máximo 2 minutos",
                linkedService != null && linkedService.findingWatch() ? "A vibrar" : null, this::findWatch);
        watchGroup(distance, null);

        ui.section(content, "No relógio");
        LinearLayout watch = ui.group();
        List<WatchSettings.Alarm> alarms = WatchSettings.readAlarms(store.preferences.getString("alarms", "[]"));
        long on = alarms.stream().filter(WatchSettings.Alarm::enabled).count();
        watchItem(watch, WatchSupport.Feature.ALARMS, "Alarmes", "Até 8 alarmes semanais", alarms.isEmpty() ? "Nenhum" : on + " ligados", this::alarms);
        watchToggle(watch, WatchSupport.Feature.ALARMS, "Copiar o alarme do telemóvel", "O próximo alarme vai também para o relógio. " + PhoneAlarm.describe(PhoneAlarm.next(this)),
                flag("phone_alarm_mirror"), value -> setFlag("phone_alarm_mirror", value));
        watchToggle(watch, WatchSupport.Feature.ALARMS, "Parar e adiar nos dois", "Parar ou adiar no relógio faz o mesmo ao alarme do telemóvel, e ao contrário",
                flag("phone_alarm_link"), value -> {
                    setFlag("phone_alarm_link", value);
                    if (value && !PhoneNotifications.connected()) {
                        toast("Dá acesso às notificações ao Kronaby para ligar os dois alarmes.");
                        startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                    }
                });
        watchItem(watch, WatchSupport.Feature.GET_MOVING, "Lembrete para te mexeres", "Vibra depois de uma hora parado",
                store.preferences.getBoolean("moving_on", false) ? clock(store.preferences.getInt("moving_start", 8) * 60) + "–"
                        + clock(store.preferences.getInt("moving_end", 19) * 60) : "Desligado", this::getMoving);
        String goalWatch = selectedWatchAddress();
        String goalNote = missing(WatchSupport.Feature.STEP_GOAL);
        ui.item(watch, "Objetivo de passos", goalNote == null ? "Meta diária do relógio" : goalNote,
                goalWatch.isEmpty() ? null : thousands(stepHistory.goal(goalWatch)), this::stepGoal);
        watchGroup(watch, null);
        ui.gap(content, 10);
        TextView note = ui.text("O relógio não deixa ler estes valores. A app guarda o que enviaste por último.", 13, PulseUi.SLATE, false);
        note.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        ui.full(content, note);

        ui.section(content, "Lembretes");
        LinearLayout reminders = ui.group();
        for (Reminders.Kind kind : Reminders.Kind.values()) {
            String title = switch (kind) {
                case WATER -> "Beber água";
                case MOVE -> "Mexer";
                case CHIME -> "Badalada de hora a hora";
            };
            String detail = switch (kind) {
                case WATER -> "Duas vibrações de tempos a tempos";
                case MOVE -> "Uma vibração longa, se não andaste entretanto";
                case CHIME -> "Uma vibração a cada hora certa";
            };
            String value = !Reminders.on(store.preferences, kind) ? "Desligado" : kind == Reminders.Kind.CHIME
                    ? clock(Reminders.from(store.preferences, kind)) + "–" + clock(Reminders.to(store.preferences, kind))
                    : "A cada " + Reminders.every(store.preferences, kind) + " min";
            watchItem(reminders, WatchSupport.Feature.VIBRATION, title, detail, value, () -> reminderSheet(kind, title), true);
        }
        watchItem(reminders, WatchSupport.Feature.VIBRATION, "Bateria do telemóvel fraca", "Três vibrações quando desce a este nível sem carregar",
                flag("phone_battery_on") ? store.preferences.getInt("phone_battery_level", 15) + " %" : "Desligado", this::phoneBatterySheet, true);
        watchGroup(reminders, WatchSupport.Feature.VIBRATION);
        ui.gap(content, 10);
        TextView quietNote = ui.text("Os lembretes ficam calados nas horas de silêncio e com o Não incomodar do telemóvel.", 13, PulseUi.SLATE, false);
        quietNote.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        ui.full(content, quietNote);
    }

    /** Why the selected watch cannot do this, or null when it can or before its first connection. */
    private String missing(WatchSupport.Feature feature) {
        return WatchSupport.read(store.preferences, selectedWatchAddress()).contains(feature)
                ? feature.reason(store.preferences.getString("watch_name", null)) : null;
    }

    private String supportSignature() {
        String watch = selectedWatchAddress();
        return watch + ":" + (WatchSupport.known(store.preferences, watch)
                ? WatchSupport.signature(WatchSupport.read(store.preferences, watch)) : "?");
    }

    /**
     * A row for something the watch has to do. When it can't: «Sem suporte» in the value column and the reason in
     * place of {@code detail}, or the detail kept when {@code groupNote} says the reason is told once under the group.
     * A tap explains.
     */
    private LinearLayout watchItem(LinearLayout group, WatchSupport.Feature need, String title, String detail, String value,
                                   Runnable click, boolean groupNote) {
        String reason = missing(need);
        if (reason == null) return ui.item(group, title, detail, value, click);
        LinearLayout row = ui.item(group, title, groupNote ? detail : reason, null, null);
        ui.unavailable(row, () -> explainMissing(need));
        return row;
    }

    private LinearLayout watchItem(LinearLayout group, WatchSupport.Feature need, String title, String detail, String value,
                                   Runnable click) {
        return watchItem(group, need, title, detail, value, click, false);
    }

    /** A switch for something the watch has to do: off, drawn in FAINT and locked, with the reason, when it can't. */
    private android.widget.Switch watchToggle(LinearLayout group, WatchSupport.Feature need, String title, String detail,
                                              boolean on, java.util.function.Consumer<Boolean> change) {
        String reason = missing(need);
        android.widget.Switch toggle = ui.toggle(group, title, reason == null ? detail : reason, on && reason == null, change);
        if (reason != null) ui.unavailable((LinearLayout) toggle.getParent(), () -> explainMissing(need));
        return toggle;
    }

    /** Ends a group: rows the watch can't use go last, and a reason they all share is said once, under the group. */
    private void watchGroup(LinearLayout group, WatchSupport.Feature shared) {
        ui.sinkUnavailable(group);
        ui.full(content, group);
        String reason = shared == null ? null : missing(shared);
        if (reason == null) return;
        ui.gap(content, 10);
        TextView note = ui.text(reason + ".", 13, PulseUi.SLATE, false);
        note.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        ui.full(content, note);
    }

    /** The answer to a tap on a row the watch can't use; the out-of-range alert offers the phone's own alarm. */
    private void explainMissing(WatchSupport.Feature need) {
        String reason = missing(need);
        if (reason == null) return;
        if (need == WatchSupport.Feature.OUT_OF_RANGE && leftBehind != null && !leftBehind.isChecked()) {
            notice(reason + ".", "Ligar alarme", () -> {
                leftBehind.setChecked(true);
                toast("«Alarme se deixares o relógio» ligado.");
            });
        } else {
            toast(reason + ".");
        }
    }

    private boolean flag(String key) {
        return store.preferences.getBoolean(key, false);
    }

    private void setFlag(String key, boolean value) {
        store.preferences.edit().putBoolean(key, value).apply();
        settingsTouched();
    }

    /** The service picks up the new settings; without it, at least the reminder alarms are set. */
    private void settingsTouched() {
        WatchService service = WatchService.active();
        if (service != null) service.settingsChanged(); else Reminders.schedule(this);
    }

    /** «Experimentar» in an action's sheet: runs it once now, as an automation would; the result comes back shortly. */
    private String tryAction(Profiles.Action action) {
        WatchService service = WatchService.active();
        if (service == null) return "Liga primeiro o relógio.";
        askPermissionsFor(action);
        service.perform(action, -1, 0);
        service.notifyObservers();
        return service.lastAction.isEmpty() ? "Enviado." : service.lastAction;
    }

    private void findWatch() {
        WatchService service = WatchService.active();
        if (service == null || !service.ready()) { toast("Liga primeiro o relógio."); return; }
        if (service.findingWatch()) {
            service.stopFindingWatch();
            toast("Parado.");
        } else {
            service.findWatch();
            toast("O relógio vibra até premires um botão.");
        }
    }

    private void repeatUntilRead() {
        boolean[] on = {flag("notify_repeat_on")};
        String[] every = {Integer.toString(store.preferences.getInt("notify_repeat_minutes", 5))};
        String[] times = {Integer.toString(store.preferences.getInt("notify_repeat_times", 3))};
        settingsUi.edit("Lembrar até leres", "Enquanto a notificação estiver no telemóvel, o relógio volta a vibrar. "
                + "Ler, abrir ou dispensar a notificação acaba com os lembretes. Não vale para chamadas.", "Gravar", body -> {
            LinearLayout group = ui.group();
            ui.toggle(group, "Ligado", null, on[0], value -> on[0] = value);
            ui.full(body, group);
            ui.section(body, "De quanto em quanto tempo");
            ui.full(body, chipRow(new String[]{"2", "5", "10", "15", "30"}, new String[]{"2 min", "5 min", "10 min", "15 min", "30 min"}, every));
            ui.section(body, "Quantas vezes, no máximo");
            ui.full(body, chipRow(new String[]{"1", "2", "3", "5", "10"}, new String[]{"1", "2", "3", "5", "10"}, times));
            return () -> {
                store.preferences.edit().putBoolean("notify_repeat_on", on[0]).putInt("notify_repeat_minutes", Integer.parseInt(every[0]))
                        .putInt("notify_repeat_times", Integer.parseInt(times[0])).apply();
                settingsTouched();
                render();
                return true;
            };
        });
    }

    private void reminderSheet(Reminders.Kind kind, String title) {
        boolean chime = kind == Reminders.Kind.CHIME;
        boolean[] on = {Reminders.on(store.preferences, kind)};
        String[] every = {Integer.toString(Reminders.every(store.preferences, kind))};
        int[] from = {Reminders.from(store.preferences, kind)};
        int[] to = {Reminders.to(store.preferences, kind)};
        settingsUi.edit(title, chime ? "Uma vibração a cada hora certa, entre estas horas."
                : "O primeiro lembrete vem um intervalo depois do início." + (kind == Reminders.Kind.MOVE
                ? " Se o relógio contou passos nesse intervalo, o lembrete fica de fora." : "")
                + " As horas são as mesmas para beber água e mexer.", "Gravar", body -> {
            LinearLayout group = ui.group();
            ui.toggle(group, "Ligado", null, on[0], value -> on[0] = value);
            timeRow(group, "A partir das", from, true);
            timeRow(group, "Até às", to, true);
            ui.full(body, group);
            if (!chime) {
                ui.section(body, "De quanto em quanto tempo");
                ui.full(body, chipRow(new String[]{"30", "45", "60", "90", "120"}, new String[]{"30 min", "45 min", "1 h", "1 h 30", "2 h"}, every));
            }
            android.app.AlarmManager alarmManager = getSystemService(android.app.AlarmManager.class);
            if (alarmManager != null && !alarmManager.canScheduleExactAlarms()) {
                ui.gap(body, 12);
                ui.full(body, ui.text("Para os lembretes virem à hora certa com o telemóvel a dormir, permite «Alarmes e lembretes» ao Kronaby.", 13, PulseUi.SLATE, false));
                ui.gap(body, 8);
                ui.full(body, ui.secondary("Permitir alarmes exatos", () -> startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        android.net.Uri.fromParts("package", getPackageName(), null)))));
            }
            return () -> {
                if (from[0] >= to[0]) { ui.snack(body, "A hora final tem de ser depois da inicial."); return false; }
                android.content.SharedPreferences.Editor edit = store.preferences.edit().putBoolean(kind.key + "_on", on[0]);
                if (chime) edit.putInt("chime_from", from[0]).putInt("chime_to", to[0]);
                else edit.putInt("reminder_from", from[0]).putInt("reminder_to", to[0]).putInt(kind.key + "_every", Integer.parseInt(every[0]));
                edit.apply();
                settingsTouched();
                render();
                return true;
            };
        });
    }

    private void phoneBatterySheet() {
        boolean[] on = {flag("phone_battery_on")};
        String[] level = {Integer.toString(store.preferences.getInt("phone_battery_level", 15))};
        settingsUi.edit("Bateria do telemóvel fraca", "O relógio vibra três vezes uma vez por descarga, quando a bateria chega a este nível e o telemóvel não está a carregar.",
                "Gravar", body -> {
            LinearLayout group = ui.group();
            ui.toggle(group, "Ligado", null, on[0], value -> on[0] = value);
            ui.full(body, group);
            ui.section(body, "Nível");
            ui.full(body, chipRow(new String[]{"10", "15", "20", "30"}, new String[]{"10 %", "15 %", "20 %", "30 %"}, level));
            return () -> {
                store.preferences.edit().putBoolean("phone_battery_on", on[0]).putInt("phone_battery_level", Integer.parseInt(level[0])).apply();
                settingsTouched();
                render();
                return true;
            };
        });
    }

    /** One row of chips; the chosen value is written into {@code value[0]}. */
    private LinearLayout chipRow(String[] values, String[] labels, String[] value) {
        LinearLayout row = ui.row();
        TextView[] chips = new TextView[values.length];
        Runnable[] redraw = new Runnable[1];
        redraw[0] = () -> {
            row.removeAllViews();
            for (int i = 0; i < values.length; i++) {
                String option = values[i];
                chips[i] = ui.chip(labels[i], option.equals(value[0]), () -> {
                    value[0] = option;
                    redraw[0].run();
                });
                chips[i].setPadding(0, 0, 0, 0);
                chips[i].setMinHeight(ui.dp(44));
                ui.weight(row, chips[i]);
                if (i < values.length - 1) ui.space(row, 6);
            }
        };
        redraw[0].run();
        return row;
    }

    // ------------------------------------------------------------------ Ajustes

    private void openSettings(SettingsPage page) {
        if (settingsPage == SettingsPage.DIAL_EDITOR) dialSettings = null;
        settingsPage = page;
        render();
    }

    private void backToSettings() {
        openSettings(settingsPage == SettingsPage.DIAL_EDITOR ? SettingsPage.DIALS : SettingsPage.ROOT);
    }

    private void updateSettingsBack(boolean enabled) {
        if (android.os.Build.VERSION.SDK_INT < 33) return;
        if (enabled && settingsBack == null) {
            settingsBack = this::backToSettings;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, settingsBack);
        } else if (!enabled && settingsBack != null) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(settingsBack);
            settingsBack = null;
        }
    }

    @Override public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (Build.VERSION.SDK_INT < 33 && tab == 4 && settingsPage != SettingsPage.ROOT
                && event.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == android.view.KeyEvent.ACTION_UP && !event.isCanceled()) backToSettings();
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void settings() {
        switch (settingsPage) {
            case ROOT -> settingsHome();
            case DIALS -> dialSettingsPage();
            case DIAL_EDITOR -> {
                title("Conteúdo dos mostradores", null);
                ui.gap(content, 16);
                LinearLayout editor = ui.column();
                ui.full(content, editor);
                if (dialSettings == null) dialSettings = new DialSettingsScreen(settingsUi, store.preferences, this::connectOrDisconnect);
                dialSettings.mount(editor);
            }
            case PADEL -> padelSettings();
            case AUTOMATION -> automation();
            case MAINTENANCE -> maintenanceSettings();
        }
    }

    private void settingsHome() {
        title("Ajustes", null);
        ui.gap(content, 14);
        LinearLayout card = ui.card(PulseUi.SURFACE);
        LinearLayout line = ui.row();
        line.addView(settingsUi.icon(SettingsUi.Icon.WATCH, PulseUi.ON_INK, PulseUi.INK),
                new LinearLayout.LayoutParams(ui.dp(48), ui.dp(48)));
        ui.space(line, 14);
        LinearLayout words = ui.column();
        settingsWatchName = ui.text("", 19, PulseUi.INK, true);
        settingsConnection = ui.mono("", 12, PulseUi.DIM, false);
        settingsConnection.setAllCaps(true);
        settingsConnection.setLetterSpacing(0.08f);
        settingsConnection.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.full(words, settingsWatchName);
        ui.gap(words, 4);
        ui.full(words, settingsConnection);
        ui.weight(line, words);
        ui.full(card, line);
        ui.gap(card, 12);
        connect = ui.secondary("Ligar relógio", this::connectOrDisconnect);
        ui.full(card, connect);
        ui.full(content, card);
        officialAppWarning();

        ui.section(content, "Relógio");
        LinearLayout watch = ui.group();
        settingsUi.category(watch, SettingsUi.Icon.WATCH, "Mostradores e ponteiros", "Conteúdo, hora e calibração",
                () -> openSettings(SettingsPage.DIALS));
        settingsUi.category(watch, SettingsUi.Icon.VIBRATION, "Vibração", "Experimentar padrões", this::vibrationTest);
        ui.full(content, watch);

        ui.section(content, "Integrações");
        LinearLayout integrations = ui.group();
        settingsUi.category(integrations, SettingsUi.Icon.PADEL, "Padel", "Marcador, coroa e resposta aos pontos",
                () -> openSettings(SettingsPage.PADEL));
        settingsUi.category(integrations, SettingsUi.Icon.AUTOMATION, "Automação", "Tasker, MacroDroid e outras apps",
                () -> openSettings(SettingsPage.AUTOMATION));
        ui.full(content, integrations);

        ui.section(content, "Suporte");
        LinearLayout support = ui.group();
        settingsUi.category(support, SettingsUi.Icon.WRENCH, "Manutenção", "Gestos, emparelhamento e ligação",
                () -> openSettings(SettingsPage.MAINTENANCE));
        settingsUi.category(support, SettingsUi.Icon.WRENCH, "Dados e cópia", "Base de dados no telemóvel e Google Drive",
                this::dataBackupInfo);
        ui.full(content, support);
        ui.gap(content, 20);
        TextView about = ui.mono(getString(R.string.app_name) + " " + appVersion + " · App independente",
                11, PulseUi.DIM, false);
        about.setAllCaps(true);
        about.setLetterSpacing(0.12f);
        about.setGravity(android.view.Gravity.CENTER);
        ui.full(content, about);
    }

    private void dataBackupInfo() {
        PulsoDatabase database = PulsoDatabase.get(this);
        new AlertDialog.Builder(this).setTitle("Dados e cópia")
                .setMessage("As definições e o histórico de atividade ficam numa base de dados SQLite neste telemóvel ("
                        + database.settingsCount() + " definições, " + database.stepDays() + " dias de passos).\n\n"
                        + "O Android copia essa base de dados para o teu Google Drive, de graça, uma vez por dia quando o telemóvel"
                        + " está a carregar e ligado ao Wi‑Fi. Ao reinstalar o Kronaby ou ao mudar de telemóvel, os dados voltam.\n\n"
                        + "Confirma em Definições do Android ▸ Google ▸ Cópia de segurança que a cópia está ligada.")
                .setPositiveButton("OK", null).show();
    }

    private void dialSettingsPage() {
        title("Mostradores e ponteiros", null);
        ui.section(content, "Mostradores");
        LinearLayout display = ui.group();
        watchItem(display, WatchSupport.Feature.DIALS, "Conteúdo dos mostradores", "Horas, hora mundial, data e passos", null,
                () -> openSettings(SettingsPage.DIAL_EDITOR));
        watchItem(display, WatchSupport.Feature.TIME_SYNC, "Sincronizar as horas", "Acerta a hora e a data pelo telemóvel", null, this::syncTime);
        watchItem(display, WatchSupport.Feature.CALIBRATION, "Calibrar ponteiros", "Alinha cada ponteiro com as 12", null, this::calibrate);
        watchGroup(display, null);

        ui.section(content, "Indicações temporárias");
        LinearLayout tools = ui.group();
        watchItem(tools, WatchSupport.Feature.HANDS, "Temporizador nos ponteiros", "Contagem decrescente de até um minuto", null, this::dialTimer, true);
        watchItem(tools, WatchSupport.Feature.HANDS, "Apontar ponteiros", "Escolhe uma posição para cada ponteiro", null, this::pointHands, true);
        watchItem(tools, WatchSupport.Feature.HANDS, "Mostrar um valor", "Usa a escala de 0 a 100", null, this::showManualDial, true);
        watchItem(tools, WatchSupport.Feature.HANDS, "Voltar às horas", "Termina a indicação temporária", null, () -> withWatch(WatchExtras::restoreClock), true);
        watchGroup(tools, WatchSupport.Feature.HANDS);
    }

    private void padelSettings() {
        title("Padel", null);
        ui.section(content, "Marcador");
        LinearLayout setup = ui.group();
        ui.item(setup, "Ligar ao Marcador Padel", "Configura o relógio no marcador", null, this::padelSetup);
        ui.full(content, setup);
        ui.section(content, "No relógio");
        LinearLayout padel = ui.group();
        watchToggle(padel, WatchSupport.Feature.VIBRATION, "Vibrar ao marcar", "Confirma cada ponto e desfazer", store.preferences.getBoolean("padel_vibrate", false),
                value -> store.preferences.edit().putBoolean("padel_vibrate", value).apply());
        watchToggle(padel, WatchSupport.Feature.HANDS, "Resultado nos ponteiros", "Mostra o resultado durante 6 segundos", store.preferences.getBoolean("padel_hands_v2", false),
                value -> store.preferences.edit().putBoolean("padel_hands_v2", value).apply());
        watchGroup(padel, null);
        ui.gap(content, 10);
        ui.full(content, ui.text("Quando o toque simples na coroa tem uma ação no perfil ativo, a app desliga o Temporizador do próprio relógio nessa coroa e volta a ligá-lo quando a coroa fica livre.",
                13, PulseUi.SLATE, false));
    }

    private void maintenanceSettings() {
        title("Manutenção", null);
        ui.section(content, "Relógio");
        LinearLayout repair = ui.group();
        watchItem(repair, WatchSupport.Feature.TRANSFER, "Mudar de telemóvel", "Liberta o relógio para emparelhar noutro Android", null, this::transferWatch);
        watchItem(repair, WatchSupport.Feature.TRIGGERS, "Ativar gestos na app", "Se os botões laterais controlam música ou câmara", null, () -> confirmWatchCommand(
                "Ativar gestos", "Os botões laterais passam a enviar gestos a esta app.", "triggers", List.of(0, 0)));
        watchItem(repair, WatchSupport.Feature.ONBOARDING, "Concluir configuração do relógio", "Se os ponteiros continuam a girar após emparelhar", null, () -> confirmWatchCommand(
                "Concluir configuração", "Termina o modo de emparelhamento do relógio.", "onboarding_done", 1));
        ui.item(repair, "Esquecer a lista de comandos", "Volta a ler o relógio na próxima ligação", null, () ->
                settingsUi.edit("Esquecer a lista de comandos", "A app lê a lista do relógio quando voltares a ligar.", "Esquecer", body -> () -> {
                    getSharedPreferences("watch_commands", MODE_PRIVATE).edit().clear().apply();
                    android.content.SharedPreferences.Editor support = store.preferences.edit();
                    for (String key : store.preferences.getAll().keySet()) if (key.startsWith("watch_missing_")) support.remove(key);
                    support.apply();
                    toast("Lista esquecida. Volta a ligar o relógio.");
                    return true;
                }));
        watchGroup(repair, null);
    }

    static final String OFFICIAL_APP = "com.kronaby.watch.app";

    /** The official app keeps its own link to the watch: both apps get the buttons and write to the watch. */
    private void officialAppWarning() {
        boolean enabled;
        try {
            enabled = getPackageManager().getApplicationInfo(OFFICIAL_APP, 0).enabled;
        } catch (PackageManager.NameNotFoundException missing) {
            enabled = false;
        }
        if (!enabled) return;
        ui.gap(content, 16);
        LinearLayout card = ui.card(PulseUi.SURFACE);
        TextView flag = ui.kicker("Atenção", PulseUi.RED);
        flag.setCompoundDrawablesRelativeWithIntrinsicBounds(ui.led(PulseUi.Led.FAULT, 7), null, null, null);
        flag.setCompoundDrawablePadding(ui.dp(8));
        ui.full(card, flag);
        ui.gap(card, 10);
        ui.full(card, ui.text("A app oficial Kronaby está ativa", 16, PulseUi.INK, true));
        ui.gap(card, 4);
        ui.full(card, ui.text("As duas apps recebem os botões e a ligação fica mais lenta. A app oficial pode repor mostradores e alarmes. "
                + "Desativa-a nas definições do Android para usar só o Kronaby.", 14, PulseUi.DIM, false));
        ui.gap(card, 12);
        ui.full(card, ui.secondary("Abrir definições da app oficial", () -> startActivity(
                new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", OFFICIAL_APP, null)))));
        ui.full(content, card);
    }

    // ------------------------------------------------------------------ shared

    private void heading(LinearLayout parent, String title) {
        ui.gap(parent, 18);
        ui.full(parent, ui.kicker(title, PulseUi.DIM));
        ui.gap(parent, 8);
    }

    private void addBinding(LinearLayout parent, String title, String subtitle, Runnable click) {
        LinearLayout row = ui.row();
        row.setMinimumHeight(ui.dp(56));
        row.setPadding(0, ui.dp(6), 0, ui.dp(6));
        LinearLayout words = ui.column();
        ui.full(words, ui.text(title, 16, PulseUi.INK, false));
        ui.full(words, ui.text(subtitle, 13, PulseUi.SLATE, false));
        ui.weight(row, words);
        row.setContentDescription(title + ", " + subtitle);
        row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PulseUi.RIPPLE), null, ui.shape(PulseUi.SURFACE, 10, 0)));
        row.setOnClickListener(v -> click.run());
        row.setFocusable(true);
        ui.full(parent, row);
    }

    private void onServiceChanged() {
        String active = store.preferences.getString("active", store.currentId);
        if (!active.equals(store.currentId)) {
            store.currentId = active;
            render();
            return;
        }
        refreshStatus();
    }

    private void refreshStatus() {
        if (!supportSignature().equals(renderedSupport)) { render(); return; }
        WatchService service = WatchService.active();
        boolean connected = service != null && service.ready();
        boolean connecting = connecting(service);
        if (tab == 3) activityDashboard.render(content, selectedWatchAddress(), service);
        if (tab == 4 && settingsPage == SettingsPage.DIAL_EDITOR && dialSettings != null) dialSettings.refresh(service);
        if (settingsWatchName != null) {
            settingsWatchName.setText(service == null ? store.preferences.getString("watch_name", "O teu relógio") : service.watchName());
            settingsConnection.setText(connected ? "Ligado" + cellPhrase()
                    : connecting ? "A ligar por Bluetooth…" : "Desligado");
        }
        if (status != null) {
            boolean fault = service != null && !connected && !connecting && !"Relógio desligado".equals(service.status);
            status.setText(connected ? "Ligado" : connecting ? "A ligar" : fault ? "Sem ligação" : "Desligado");
            status.setContentDescription("Relógio " + status.getText().toString().toLowerCase(java.util.Locale.ROOT) + ". Toca para gerir a ligação.");
            PulseUi.Led led = connected ? PulseUi.Led.ON : connecting ? PulseUi.Led.BLINK : fault ? PulseUi.Led.FAULT : PulseUi.Led.OFF;
            status.setCompoundDrawablesRelativeWithIntrinsicBounds(ui.led(led, 8), null, null, null);
        }
        if (heroName != null) {
            heroName.setText(service != null ? service.watchName() : store.preferences.getString("watch_name", "Kronaby"));
        }
        if (batteryMeter != null) {
            // The watch reports its cell once per connection; the last report stays after the link drops.
            WatchBattery.Reading cell = watchBattery();
            boolean low = cell != null && cell.state().needsChange();
            batteryMeter.setLevel(cell == null ? -1 : cell.state().level);
            batteryValue.setText(cell == null ? connected ? "Por ler" : "—" : cell.state().label);
            batteryValue.setTextColor(low ? PulseUi.RED : PulseUi.INK);
            ((View) batteryValue.getParent()).setContentDescription(cell == null ? "Pilha por ler"
                    : "Pilha " + cell.state().label.toLowerCase(java.util.Locale.ROOT)
                    + (low ? ". Troca a pilha do relógio" : "") + ". Indicada pelo relógio " + readingAge(cell.at()));
            linkMeter.setLevel(connected ? 100 : connecting ? 50 : 0);
            linkValue.setText(connected ? "BLE ativo" : connecting ? "A ligar…" : "Desligado");
            ((View) linkValue.getParent()).setContentDescription("Ligação Bluetooth: " + linkValue.getText());
        }
        if (batteryChip != null) {
            // Today's steps, against the daily goal.
            String address = selectedWatchAddress();
            Integer today = address.isEmpty() ? null : stepHistory.steps(address, java.time.LocalDate.now());
            int goal = address.isEmpty() ? 0 : stepHistory.goal(address);
            batteryChip.setText(today == null ? "—" : String.format(java.util.Locale.forLanguageTag("pt-PT"), "%,d", today));
            if (stepsMeter != null) stepsMeter.setLevel(today == null || goal <= 0 ? -1 : (int) Math.min(100, today * 100L / goal));
            ((View) batteryChip.getParent()).setContentDescription(today == null ? "Passos de hoje ainda por ler"
                    : today + " passos hoje" + (goal > 0 ? " de " + goal : ""));
        }
        if (connect != null) {
            connect.setText(service == null ? "Ligar relógio" : connected || connecting ? "Desligar" : "Tentar de novo");
            connect.setVisibility(tab == 0 && connected ? View.GONE : View.VISIBLE);
        }
        if (forgetPairing != null) {
            boolean stale = service != null && !connected && !connecting && WatchLink.STALE_BOND.equals(service.status);
            forgetPairing.setVisibility(stale ? View.VISIBLE : View.GONE);
        }
        if (battery != null) {
            if (tab == 0) {
                // The brand already names the watch; this line only carries what changes.
                // The chip carries connection and battery; this line only explains a failed link.
                String line = service == null || connected || connecting || "Relógio desligado".equals(service.status) ? "" : service.status;
                // A failed link is the one hero signal in red; everything else on the hero stays ink.
                battery.setText(line);
                battery.setVisibility(line.isEmpty() ? View.GONE : View.VISIBLE);
            } else {
                battery.setText(service == null ? "Sem relógio ligado" : service.watchName() + "\n" + service.status
                        + (connected ? cellPhrase() : ""));
            }
        }
        if (events != null) events.setText(service == null ? "Toca em «Ligar relógio» e prime a coroa"
                : connected ? (service.lastEvent.startsWith("Ainda") ? "Prime um botão do relógio" : service.lastEvent) : service.status);
        if (result != null) result.setText(service == null ? "Liga o relógio para veres aqui os gestos e o que fizeram."
                : service.lastAction.isEmpty() ? service.lastEvent : service.lastEvent + "\n" + service.lastAction);
        if (test != null && service != null && test.isChecked() != service.testMode) {
            test.setOnCheckedChangeListener(null);
            test.setChecked(service.testMode);
            test.setOnCheckedChangeListener((b, value) -> toggleTest());
        }
        if (watchView != null && tab == 0) {
            WatchBattery.Reading cell = watchBattery();
            watchView.setLevel(cell == null ? -1 : cell.state().level);
            watchView.setContentDescription("Relógio" + (cell == null ? "" : ", pilha " + cell.state().label.toLowerCase(java.util.Locale.ROOT))
                    + ". Toca num botão do relógio para ver os seus gestos.");
        }
        if (watchView != null && service != null && service.lastButtonAt > flashedAt) {
            flashedAt = service.lastButtonAt;
            if (android.os.SystemClock.uptimeMillis() - flashedAt < 2000) watchView.flash(service.lastButton);
        }
    }

    private boolean connecting(WatchService service) {
        return service != null && (WatchLink.CONNECTING.equals(service.status)
                || WatchLink.DISCOVERING.equals(service.status) || WatchLink.PAIRING.equals(service.status));
    }

    private void toggleTest() {
        WatchService service = WatchService.active();
        if (service != null && service.ready()) service.testMode(!service.testMode);
        else {
            toast("Liga primeiro o relógio.");
            refreshStatusSoon();
        }
    }

    private void refreshStatusSoon() {
        if (test != null) {
            test.setOnCheckedChangeListener(null);
            test.setChecked(false);
            test.setOnCheckedChangeListener((b, value) -> toggleTest());
        }
    }

    private void save() {
        store.save();
        if (WatchService.active() != null) WatchService.active().settingsChanged();
        GesturesWidget.refresh(this);
    }

    private void newProfile() {
        editName("Novo perfil", "", name -> {
            editing = new Profiles.Profile(name);
            store.profiles.add(editing);
            save();
            tab = 1;
            render();
        });
    }

    private void newPadel() {
        new AlertDialog.Builder(this).setTitle("Número do comando no marcador")
                .setItems(new String[]{"Comando 1", "Comando 2", "Comando 3", "Comando 4"}, (dialog, which) -> {
                    editing = Profiles.padel(which + 1);
                    store.profiles.add(editing);
                    store.currentId = editing.id;
                    save();
                    tab = 1;
                    render();
                }).setNegativeButton("Cancelar", null).show();
    }

    private void editName(String title, String value, Consumer<String> apply) {
        LinearLayout form = form();
        EditText input = field(form, "Nome do perfil", value, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(form).setNegativeButton("Cancelar", null).setPositiveButton("Guardar", null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = input.getText().toString().strip();
            if (name.isEmpty() || name.length() > 60) { input.setError("Escreve um nome de 1 a 60 caracteres."); return; }
            dialog.dismiss();
            apply.accept(name);
        }));
        dialog.show();
    }

    /**
     * «Ligar relógio» with no connection; «Desligar» while linked or linking; «Tentar de novo» while waiting for the
     * watch or after a drop, which tries the same watch again now. It never forgets the watch: only «Desligar» and
     * «Escolher outro relógio» stop the automatic reconnection.
     */
    private void connectOrDisconnect() {
        WatchService active = WatchService.active();
        if (active != null) {
            if (active.ready() || connecting(active)) {
                active.disconnect();
                return;
            }
            active.retryNow();
            return;
        }
        askForWatch();
    }

    private void askForWatch() {
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_SCAN) != PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT}, BLUETOOTH_REQUEST);
        } else {
            chooseWatch();
        }
    }

    @Override public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(code, permissions, results);
        if (code == CONTACTS_REQUEST) {
            boolean ok = results.length == 1 && results[0] == PackageManager.PERMISSION_GRANTED;
            if (!ok) toast("Sem acesso aos contactos, a app não sabe quem são os favoritos.");
            if (contactsGranted != null) contactsGranted.run();
            contactsGranted = null;
            if (ok && WatchService.active() != null) WatchService.active().settingsChanged();
            return;
        }
        if (code == 51) {
            if (HealthExport.allowed(this)) exportHealth(); else toast("Sem autorização do Health Connect para escrever passos.");
            return;
        }
        if (code == 41 && WatchService.active() != null) WatchService.active().remoteDials().reload();
        if (code != BLUETOOTH_REQUEST) return;
        if (results.length == 2 && results[0] == PackageManager.PERMISSION_GRANTED && results[1] == PackageManager.PERMISSION_GRANTED) chooseWatch();
        else toast("A app precisa de acesso aos dispositivos próximos.");
    }

    @SuppressLint("MissingPermission")
    private void chooseWatch() {
        stopDiscovery();
        LinearLayout form = settingsUi.sheetHeader("Escolher relógio", null);
        TextView progress = ui.text("A procurar…", 14, MUTED, false);
        progress.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.full(form, progress);
        LinearLayout listing = ui.column();
        ui.full(form, listing);
        android.app.Dialog chooser = ui.sheet(form);
        chooser.setOnDismissListener(ignored -> stopDiscovery());
        discovery = new WatchDiscovery(this, (devices, message) -> {
            if (!chooser.isShowing()) return;
            progress.setText(message + (devices.isEmpty() ? "\nMantém o relógio perto do telemóvel. Se estiver ligado a outra app, desliga a ligação dessa app." : ""));
            listing.removeAllViews();
            for (WatchDiscovery.Device item : devices) {
                addBinding(listing, item.name(), item.bonded() ? "Emparelhado" : "Detetado por Bluetooth", () -> {
                    chooser.dismiss();
                    String address = item.device().getAddress();
                    store.preferences.edit().putString("watch_address", address).putString("watch_name", item.name()).apply();
                    beginConnection(address, item.device(), item.name());
                });
            }
        });
        String previousAddress = store.preferences.getString("watch_address", "");
        if (!previousAddress.isEmpty()) ui.full(form, ui.primary("Voltar a ligar ao último relógio", () -> {
            chooser.dismiss();
            beginConnection(previousAddress, null, store.preferences.getString("watch_name", "Kronaby"));
        }));
        ui.gap(form, 10);
        ui.full(form, ui.secondary("Ajuda com o emparelhamento", () -> {
            chooser.dismiss();
            pairingHelp();
        }));
        ui.gap(form, 10);
        ui.full(form, ui.secondary("Cancelar", chooser::dismiss));
        chooser.show();
        try { discovery.start(); }
        catch (IllegalStateException | SecurityException error) { progress.setText("Não foi possível iniciar a pesquisa Bluetooth."); }
    }

    private void beginConnection(String address, BluetoothDevice device, String name) {
        store.preferences.edit().putBoolean(ReconnectReceiver.AUTO, true).apply();
        try { WatchService.start(this, address, device, name, true); }
        catch (IllegalStateException | SecurityException error) { toast("Não foi possível iniciar a ligação."); return; }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 32);
        }
    }

    private void stopDiscovery() { if (discovery != null) { discovery.close(); discovery = null; } }

    private void withWatch(java.util.function.Predicate<WatchExtras> operation) {
        WatchService service = WatchService.active();
        if (service == null || !service.ready()) { toast("Liga primeiro o relógio."); return; }
        toast(operation.test(service.extras()) ? "Comando enviado ao relógio." : "Comando indisponível neste relógio.");
    }

    private void syncTime() { withWatch(WatchExtras::syncTime); }

    private void transferWatch() {
        WatchService service = WatchService.active();
        if (service == null || !service.ready()) {
            toast("Liga o relógio a este telemóvel para o poderes libertar.");
            return;
        }
        if (!service.supports("forget_device")) {
            toast("Este relógio não apresenta o comando para mudar de telemóvel.");
            return;
        }
        settingsUi.edit("Mudar de telemóvel",
                "O relógio vai esquecer o emparelhamento com este Android. Os perfis e o histórico ficam nesta app.",
                "Libertar relógio", body -> () -> {
                    boolean started = service.transferWatch(this::showTransferResult);
                    toast(started ? "A libertar o relógio…" : "Volta a ligar o relógio e tenta novamente.");
                    return started;
                });
    }

    private void showTransferResult(boolean acknowledged) {
        if (isFinishing() || isDestroyed()) return;
        String title = acknowledged ? "Emparelhar no outro telemóvel" : "Troca sem confirmação";
        String detail = acknowledged
                ? "Falta um passo neste Android: em Bluetooth, escolhe Esquecer no Kronaby. O Android não deixa a app fazê-lo sozinha, "
                    + "e o emparelhamento guardado deixou de valer. No outro telemóvel, esquece também o Kronaby se lá estiver, "
                    + "toca em Ligar relógio e prime a coroa."
                : "O relógio não confirmou o comando. Tenta ligar no outro telemóvel. "
                    + "Se a ligação falhar, volta a ligar neste Android para repetir a troca.";
        LinearLayout body = settingsUi.sheetHeader(title, detail);
        android.app.Dialog sheet = ui.sheet(body);
        if (acknowledged) ui.full(body, ui.secondary("Abrir Bluetooth", () -> {
            sheet.dismiss();
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        }));
        else ui.full(body, ui.secondary("Fechar", sheet::dismiss));
        sheet.show();
    }

    private void pairingHelp() {
        LinearLayout body = settingsUi.sheetHeader("Erro de emparelhamento ou PIN",
                "Se usaste o relógio noutro telemóvel, liga-o lá e escolhe Ajustes → Manutenção → Mudar de telemóvel. "
                        + "Neste Android, se o relógio já estiver guardado no Bluetooth, escolhe Esquecer. "
                        + "Depois volta ao Kronaby, prime a coroa e tenta ligar de novo.");
        android.app.Dialog sheet = ui.sheet(body);
        ui.full(body, ui.secondary("Abrir Bluetooth", () -> {
            sheet.dismiss();
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        }));
        sheet.show();
    }

    private void confirmWatchCommand(String title, String detail, String command, Object payload) {
        WatchService service = WatchService.active();
        if (service == null || !service.ready()) { toast("Liga primeiro o relógio."); return; }
        settingsUi.edit(title, detail, "Continuar", body -> () -> {
            boolean sent = service.sendWatchCommand(command, payload,
                    success -> toast(success ? "Comando enviado ao relógio." : "O relógio não confirmou o comando."));
            if (!sent) toast("Comando indisponível neste relógio.");
            return sent;
        });
    }

    private void calibrate() {
        LinearLayout body = settingsUi.sheetHeader("Calibrar ponteiros",
                "Alinha cada ponteiro com as 12 antes de passar ao seguinte.");
        TextView progress = ui.text("", 14, PulseUi.SLATE, false);
        progress.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        progress.setVisibility(View.GONE);
        ui.full(body, progress);
        android.app.Dialog sheet = ui.sheet(body);
        TextView start = ui.primary("Iniciar", () -> {
            WatchService service = WatchService.active();
            if (service == null || !service.ready()) {
                progress.setVisibility(View.VISIBLE);
                progress.setText("Liga primeiro o relógio.");
                return;
            }
            WatchExtras extras = service.extras();
            progress.setVisibility(View.VISIBLE);
            progress.setText("A preparar o relógio…");
            if (!extras.beginCalibration(success -> {
                if (!sheet.isShowing() || isFinishing() || isDestroyed()) {
                    if (success) extras.endCalibration();
                    return;
                }
                if (success) {
                    sheet.dismiss();
                    new HandCalibration(settingsUi, extras).show();
                } else {
                    progress.setText("O relógio não confirmou. Podes voltar a tentar.");
                    sheet.findViewById(android.R.id.button1).setEnabled(true);
                }
            })) {
                progress.setText("Calibração indisponível agora. Termina a indicação temporária e tenta novamente.");
            } else {
                sheet.findViewById(android.R.id.button1).setEnabled(false);
            }
        });
        start.setId(android.R.id.button1);
        ui.gap(body, 8);
        ui.full(body, start);
        ui.gap(body, 8);
        ui.full(body, ui.secondary("Cancelar", sheet::dismiss));
        sheet.show();
    }

    private boolean sendDialAction(java.util.function.Predicate<WatchExtras> action, TextView feedback) {
        WatchService service = WatchService.active();
        if (service != null && service.ready() && action.test(service.extras())) return true;
        feedback.setText(service == null || !service.ready() ? "Liga primeiro o relógio."
                : "O relógio está ocupado ou esta ação não está disponível.");
        feedback.setVisibility(View.VISIBLE);
        return false;
    }

    private TextView dialFeedback(LinearLayout body) {
        TextView feedback = ui.text("", 14, PulseUi.ALERT, false);
        feedback.setVisibility(View.GONE);
        feedback.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.full(body, feedback);
        return feedback;
    }

    private void showManualDial() {
        settingsUi.edit("Mostrar um valor", "O valor aparece no mostrador durante 8 segundos.", "Mostrar", body -> {
            EditText input = settingsField(body, "Valor de 0 a 100", "50");
            TextView feedback = dialFeedback(body);
            return () -> {
                int value = settingsNumber(input, 0, 100);
                return value >= 0 && sendDialAction(extra -> extra.showValue(value, 0, 100, 8), feedback);
            };
        });
    }

    private void dialTimer() {
        settingsUi.edit("Temporizador", "A contagem começa nas 12. No fim, os ponteiros voltam às horas.", "Iniciar", body -> {
            EditText duration = settingsField(body, "Duração em segundos", "60");
            LinearLayout presets = ui.row();
            for (int seconds : new int[]{15, 30, 60}) {
                if (seconds > 15) ui.space(presets, 6);
                ui.weight(presets, ui.secondary(seconds + " s", () -> duration.setText(Integer.toString(seconds))));
            }
            ui.full(body, presets);
            TextView feedback = dialFeedback(body);
            return () -> {
                int value = settingsNumber(duration, 5, 60);
                return value >= 0 && sendDialAction(extra -> extra.startTimer(value), feedback);
            };
        });
    }

    private String alarmSummary() {
        List<WatchSettings.Alarm> alarms = WatchSettings.readAlarms(store.preferences.getString("alarms", "[]"));
        long on = alarms.stream().filter(WatchSettings.Alarm::enabled).count();
        return alarms.isEmpty() ? "Até 8 alarmes semanais no relógio" : on + " de " + alarms.size() + " ligados";
    }

    private void alarms() {
        List<WatchSettings.Alarm> alarms = WatchSettings.readAlarms(store.preferences.getString("alarms", "[]"));
        // A list to manage is a sheet, not a dialog: rows to edit, one way to add, one action to send.
        LinearLayout body = settingsUi.sheetHeader("Alarmes",
                "Ao enviar, a lista do relógio é substituída pelos alarmes ligados. O relógio não deixa ler a lista que já tem.");
        android.app.Dialog sheet = ui.sheet(body);
        sheet.setOnDismissListener(ignored -> render());
        LinearLayout list = ui.group();
        for (int i = 0; i < alarms.size(); i++) {
            int index = i;
            WatchSettings.Alarm alarm = alarms.get(i);
            ui.item(list, alarm.time(), alarm.daysText(), alarm.enabled() ? null : "Desligado", () -> { sheet.dismiss(); editAlarm(alarms, index); });
        }
        if (alarms.size() < WatchSettings.MAX_ALARMS) {
            ui.item(list, "Adicionar alarme", alarms.isEmpty() ? "Ainda não tens alarmes" : null, null, () -> { sheet.dismiss(); editAlarm(alarms, -1); });
        }
        ui.full(body, list);
        ui.gap(body, 16);
        Runnable send = () -> {
            WatchService service = WatchService.active();
            if (service == null || !service.ready()) { toast("Liga primeiro o relógio."); return; }
            if (!service.writeAlarms(alarms, ok -> toast(ok ? "Alarmes gravados no relógio." : "O relógio não confirmou os alarmes."))) {
                toast("Alarmes indisponíveis neste relógio.");
            }
        };
        ui.full(body, ui.primary("Enviar para o relógio", () -> {
            // With nothing switched on, sending replaces the watch's list with an empty one: say so first.
            if (alarms.stream().noneMatch(WatchSettings.Alarm::enabled)) {
                new AlertDialog.Builder(this).setTitle("Apagar os alarmes do relógio?")
                        .setMessage(alarms.isEmpty() ? "Não tens alarmes. Enviar apaga todos os alarmes que o relógio tem."
                                : "Nenhum alarme está ligado. Enviar apaga todos os alarmes que o relógio tem.")
                        .setNegativeButton("Cancelar", null)
                        .setPositiveButton("Apagar", (d, w) -> send.run()).show();
            } else {
                send.run();
            }
        }));
        sheet.show();
    }

    private void editAlarm(List<WatchSettings.Alarm> alarms, int index) {
        WatchSettings.Alarm alarm = index < 0 ? null : alarms.get(index);
        int[] time = {alarm == null ? 7 * 60 : alarm.hour() * 60 + alarm.minute()};
        int[] mask = {alarm == null ? WatchSettings.WORKDAYS : alarm.days()};
        boolean[] on = {alarm == null || alarm.enabled()};
        android.app.Dialog[] sheet = new android.app.Dialog[1];
        sheet[0] = settingsUi.edit(alarm == null ? "Novo alarme" : "Editar alarme", null, "Guardar", body -> {
            LinearLayout group = ui.group();
            timeRow(group, "Hora", time, false);
            ui.toggle(group, "Ligado", "Só os alarmes ligados vão para o relógio", on[0], value -> on[0] = value);
            ui.full(body, group);
            ui.section(body, "Dias");
            LinearLayout days = ui.column();
            Runnable[] redraw = new Runnable[1];
            redraw[0] = () -> {
                days.removeAllViews();
                LinearLayout week = ui.row();
                for (int day = 0; day < 7; day++) {
                    int bit = WatchSettings.dayBit(day);
                    boolean chosen = (mask[0] & bit) != 0;
                    TextView letter = ui.chip(WatchSettings.DAY_NAMES[day].substring(0, 1), chosen, () -> {
                        mask[0] ^= bit;
                        redraw[0].run();
                    });
                    letter.setPadding(0, 0, 0, 0);
                    letter.setMinHeight(ui.dp(48));
                    letter.setContentDescription(WatchSettings.DAY_NAMES[day] + (chosen ? ", escolhido" : ""));
                    ui.weight(week, letter);
                    if (day < 6) ui.space(week, 6);
                }
                ui.full(days, week);
                ui.gap(days, 10);
                LinearLayout presets = ui.row();
                int[] masks = {WatchSettings.WORKDAYS, WatchSettings.WEEKEND, WatchSettings.ALL_DAYS};
                String[] names = {"Dias úteis", "Fim de semana", "Todos"};
                for (int p = 0; p < masks.length; p++) {
                    int preset = masks[p];
                    ui.weight(presets, ui.chip(names[p], mask[0] == preset, () -> {
                        mask[0] = preset;
                        redraw[0].run();
                    }));
                    if (p < masks.length - 1) ui.space(presets, 6);
                }
                ui.full(days, presets);
            };
            redraw[0].run();
            ui.full(body, days);
            ui.gap(body, 20);
            if (alarm != null) {
                ui.full(body, ui.button("Retirar alarme", PulseUi.ALERT, PulseUi.SURFACE, () -> {
                    alarms.remove(index);
                    saveAlarms(alarms);
                    sheet[0].dismiss();
                }));
                ui.gap(body, 12);
            }
            return () -> {
                if (mask[0] == 0) { ui.snack(body, "Escolhe pelo menos um dia."); return false; }
                WatchSettings.Alarm replacement = new WatchSettings.Alarm(time[0] / 60, time[0] % 60, mask[0], on[0]);
                if (index < 0) alarms.add(replacement); else alarms.set(index, replacement);
                saveAlarms(alarms);
                return true;
            };
        });
        // Back to the list whichever way the editor closes: saved, removed or cancelled.
        sheet[0].setOnDismissListener(ignored -> alarms());
    }

    private void saveAlarms(List<WatchSettings.Alarm> alarms) {
        store.preferences.edit().putString("alarms", WatchSettings.writeAlarms(alarms)).apply();
    }

    private void getMoving() {
        boolean[] on = {store.preferences.getBoolean("moving_on", false)};
        int[] from = {store.preferences.getInt("moving_start", 8) * 60};
        int[] to = {store.preferences.getInt("moving_end", 19) * 60};
        settingsUi.edit("Lembrete para te mexeres",
                "O relógio vibra depois de uma hora parado, só dentro deste intervalo.", "Enviar para o relógio", body -> {
            LinearLayout group = ui.group();
            List<View> hours = new ArrayList<>();
            ui.toggle(group, "Lembrete ligado", null, on[0], value -> {
                on[0] = value;
                for (View row : hours) dim(row, !value);
            });
            hours.add(timeRow(group, "A partir das", from, true));
            hours.add(timeRow(group, "Até às", to, true));
            for (View row : hours) dim(row, !on[0]);
            ui.full(body, group);
            return () -> {
                if (on[0] && from[0] >= to[0]) { ui.snack(body, "A hora final tem de ser depois da inicial."); return false; }
                WatchService service = WatchService.active();
                if (service == null || !service.ready()) { ui.snack(body, "Liga primeiro o relógio."); return false; }
                boolean enabled = on[0];
                int start = from[0] / 60;
                int end = to[0] / 60;
                if (!service.extras().setGetMoving(enabled, start, end, ok -> {
                    if (ok) store.preferences.edit().putBoolean("moving_on", enabled).putInt("moving_start", start).putInt("moving_end", end).apply();
                    toast(ok ? "Lembrete gravado no relógio." : "O relógio não confirmou o lembrete.");
                    if (!isFinishing()) render();
                })) { ui.snack(body, "Lembrete indisponível neste relógio."); return false; }
                return true;
            };
        });
    }

    /**
     * Hours of silence kept by the app, not by the watch: the watch's «dnd» cannot let anyone through, while the
     * app can drop an alert before sending it and keep the calls and messages of the chosen contacts.
     */
    private void quietHours() {
        QuietHours.Settings saved = QuietHours.read(store.preferences);
        boolean[] on = {saved.enabled()};
        int[] from = {saved.start()};
        int[] to = {saved.end()};
        boolean[] favorites = {saved.favorites()};
        List<QuietHours.Contact> contacts = new ArrayList<>(saved.contacts());
        settingsUi.edit("Horas de silêncio", "O relógio não vibra com notificações nem chamadas neste intervalo, "
                + "exceto as dos contactos que escolheres. Pode atravessar a meia-noite.", "Gravar", body -> {
            LinearLayout group = ui.group();
            List<View> dimmed = new ArrayList<>();
            ui.toggle(group, "Silêncio ligado", null, on[0], value -> {
                on[0] = value;
                for (View row : dimmed) dim(row, !value);
            });
            dimmed.add(timeRow(group, "Início", from, false));
            dimmed.add(timeRow(group, "Fim", to, false));
            ui.full(body, group);

            ui.section(body, "Exceções");
            LinearLayout people = ui.group();
            android.widget.Switch[] star = new android.widget.Switch[1];
            star[0] = ui.toggle(people, "Favoritos", "Contactos com estrela no Android", favorites[0], value -> {
                favorites[0] = value;
                if (value && !FavoriteContacts.allowed(this)) {
                    contactsGranted = () -> {
                        if (FavoriteContacts.allowed(this)) return;
                        favorites[0] = false;
                        star[0].setChecked(false);
                    };
                    requestPermissions(new String[]{Manifest.permission.READ_CONTACTS}, CONTACTS_REQUEST);
                }
            });
            dimmed.add((View) star[0].getParent());
            LinearLayout chosen = ui.column();
            ui.full(people, chosen);
            Runnable[] list = new Runnable[1];
            list[0] = () -> {
                chosen.removeAllViews();
                for (QuietHours.Contact contact : List.copyOf(contacts)) {
                    String number = contact.numbers().isEmpty() ? null : contact.numbers().get(0);
                    String name = contact.name().isEmpty() ? number : contact.name();
                    LinearLayout row = ui.item(chosen, name, contact.name().isEmpty() ? null : number, "Remover", () -> {
                        contacts.remove(contact);
                        list[0].run();
                        ui.snack(body, name + " saiu das exceções.");
                    });
                    row.setContentDescription("Remover " + name + " das exceções");
                }
            };
            list[0].run();
            dimmed.add(chosen);
            dimmed.add(ui.item(people, "Adicionar contacto", "Escolhe na app Contactos", null, () -> {
                quietContactPicked = contact -> {
                    List<QuietHours.Contact> updated = QuietHours.add(contacts, contact);
                    contacts.clear();
                    contacts.addAll(updated);
                    list[0].run();
                };
                try {
                    startActivityForResult(new Intent(Intent.ACTION_PICK, android.provider.ContactsContract.Contacts.CONTENT_URI),
                            PICK_QUIET_CONTACT);
                } catch (android.content.ActivityNotFoundException missing) {
                    quietContactPicked = null;
                    ui.snack(body, "Não há uma app de contactos.");
                }
            }));
            ui.full(body, people);
            ui.gap(body, 8);
            TextView note = ui.text("Durante o silêncio só passam as chamadas e mensagens destes contactos, nas apps que "
                    + "têm um alerta. Fora deste horário, os alertas funcionam como sempre.", 13, PulseUi.SLATE, false);
            note.setPadding(ui.dp(4), 0, ui.dp(4), 0);
            ui.full(body, note);
            for (View row : dimmed) dim(row, !on[0]);
            return () -> {
                if (on[0] && from[0] == to[0]) { ui.snack(body, "Escolhe horas diferentes para o início e o fim."); return false; }
                QuietHours.Settings settings = new QuietHours.Settings(on[0], from[0], to[0], favorites[0], contacts);
                android.content.SharedPreferences.Editor editor = store.preferences.edit();
                QuietHours.write(editor, settings);
                editor.apply();
                WatchService service = WatchService.active();
                if (service != null) {
                    service.settingsChanged();
                    service.clearWatchQuietHours();
                }
                toast(settings.enabled() ? "Horas de silêncio gravadas: " + QuietHours.span(settings.start(), settings.end()) + "."
                        : "Horas de silêncio desligadas.");
                render();
                return true;
            };
        });
    }

    /** A row with a time on the right that opens the system clock; {@code minutes[0]} holds the choice. */
    private LinearLayout timeRow(LinearLayout group, String title, int[] minutes, boolean wholeHours) {
        TextView[] shown = new TextView[1];
        LinearLayout row = ui.item(group, title, null, clock(minutes[0]), () -> {
            int current = Math.min(minutes[0], 23 * 60 + 59);
            android.app.TimePickerDialog picker = new android.app.TimePickerDialog(this, (view, hour, minute) -> {
                minutes[0] = hour * 60 + (wholeHours ? 0 : minute);
                // «Até às 24:00» is the end of the day; the clock calls it 00:00.
                if (wholeHours && hour == 0 && title.startsWith("Até")) minutes[0] = 24 * 60;
                shown[0].setText(clock(minutes[0]));
                shown[0].getRootView().announceForAccessibility(title + " " + clock(minutes[0]));
            }, current / 60, current % 60, true);
            picker.setTitle(wholeHours ? title + " (horas certas)" : title);
            picker.show();
        });
        shown[0] = (TextView) row.getChildAt(row.getChildCount() - 1);
        shown[0].setTextColor(PulseUi.ACCENT);
        shown[0].setTextSize(16);
        shown[0].setTypeface(PulseUi.MEDIUM);
        return row;
    }

    private static String clock(int minutes) {
        return String.format(java.util.Locale.ROOT, "%02d:%02d", minutes / 60, minutes % 60);
    }

    /** Rows that do nothing while their switch is off look and act disabled. */
    private static void dim(View row, boolean off) {
        row.setAlpha(off ? 0.38f : 1f);
        row.setEnabled(!off);
        row.setClickable(!off);
    }

    private static String thousands(long value) {
        return String.format(java.util.Locale.forLanguageTag("pt-PT"), "%,d", value);
    }

    private void exportHealth() {
        String watch = selectedWatchAddress();
        if (watch.isEmpty()) { toast("Liga primeiro um relógio."); return; }
        if (!HealthExport.allowed(this)) {
            requestPermissions(new String[]{HealthExport.PERMISSION}, 51);
            return;
        }
        HealthExport.export(this, watch, stepHistory, this::toast);
    }

    private WatchBattery.Reading watchBattery() {
        return WatchBattery.read(store.preferences, selectedWatchAddress());
    }

    /** « · pilha normal», for lines that already say the watch is linked; empty before the first reading. */
    private String cellPhrase() {
        WatchBattery.Reading cell = watchBattery();
        return cell == null ? "" : " · pilha " + cell.state().label.toLowerCase(java.util.Locale.ROOT);
    }

    /** In Portuguese whatever the phone's language: the rest of the app is. */
    static String readingAge(long at) {
        long minutes = Math.max(0, (System.currentTimeMillis() - at) / 60_000L);
        if (minutes < 1) return "agora mesmo";
        if (minutes < 60) return minutes == 1 ? "há 1 minuto" : "há " + minutes + " minutos";
        long hours = minutes / 60;
        if (hours < 24) return hours == 1 ? "há 1 hora" : "há " + hours + " horas";
        long days = hours / 24;
        return days == 1 ? "há 1 dia" : "há " + days + " dias";
    }

    private String selectedWatchAddress() {
        return store.preferences.getString("watch_address", "");
    }

    private void stepGoal() {
        String watch = selectedWatchAddress();
        if (watch.isEmpty()) { toast("Liga primeiro o relógio."); return; }
        int goal = stepHistory.goal(watch);
        Integer today = stepHistory.steps(watch, java.time.LocalDate.now());
        String[] values = {"5000", "7000", "8000", "10000", "12000", "outro"};
        String[] labels = {thousands(5000), thousands(7000), thousands(8000), thousands(10000), thousands(12000), "Outro valor"};
        String[] choice = {java.util.Arrays.asList(values).contains(Integer.toString(goal)) ? Integer.toString(goal) : "outro"};
        settingsUi.edit("Objetivo de passos",
                today == null ? "Passos por dia. Conta para o histórico e para o mostrador de passos."
                        : "Hoje já fizeste " + thousands(today) + " passos.", "Guardar", body -> {
            EditText custom = new EditText(this);
            custom.setText(choice[0].equals("outro") ? Integer.toString(goal) : "");
            custom.setHint("De 500 a 30 000 passos");
            custom.setInputType(InputType.TYPE_CLASS_NUMBER);
            custom.setTextSize(16);
            custom.setTextColor(PulseUi.INK);
            custom.setHintTextColor(PulseUi.SLATE);
            custom.setMinHeight(ui.dp(52));
            custom.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10));
            custom.setBackground(ui.shape(PulseUi.SURFACE, 16, PulseUi.OUTLINE));
            custom.setContentDescription("Outro valor, de 500 a 30 000 passos");
            Runnable toggle = () -> {
                boolean other = choice[0].equals("outro");
                custom.setVisibility(other ? View.VISIBLE : View.GONE);
                if (other) custom.requestFocus();
            };
            ui.full(body, ui.chipGrid(values, labels, choice, toggle));
            ui.full(body, custom);
            custom.setVisibility(choice[0].equals("outro") ? View.VISIBLE : View.GONE);
            ui.gap(body, 8);
            return () -> {
                int value;
                try {
                    value = Integer.parseInt((choice[0].equals("outro") ? custom.getText().toString() : choice[0]).replaceAll("[^0-9]", ""));
                } catch (NumberFormatException error) {
                    value = -1;
                }
                if (value < 500 || value > 30000) { ui.snack(body, "Usa um número entre 500 e 30 000."); return false; }
                stepHistory.setGoal(watch, value);
                refreshStatus();
                WatchService service = WatchService.active();
                if (service == null || !service.isConnectedTo(watch) || !service.sendWatchCommand("steps_target", value,
                        ok -> toast(ok ? "Meta atualizada no relógio." : "Meta guardada na app. O relógio não confirmou."))) {
                    toast("Meta guardada na app.");
                }
                render();
                return true;
            };
        });
    }

    /** Walks through adding this watch in the scorer's own device wizard, and shows what the scorer last said. */
    private void padelSetup() {
        LinearLayout body = ui.column();
        android.app.Dialog sheet = ui.sheet(body);
        TextView heading = ui.display("Ligar ao Marcador Padel", 26, PulseUi.INK);
        heading.setAccessibilityHeading(true);
        ui.full(body, heading);
        ui.gap(body, 6);
        boolean installed = PadelLink.installed(this);
        ui.full(body, ui.text(installed ? "O relógio passa a ser um dos dispositivos do marcador. Fazes isto uma vez."
                : "O Marcador Padel não está instalado neste telemóvel.", 14, installed ? PulseUi.SLATE : PulseUi.ALERT, false));

        String[][] steps = {
                {"No Marcador Padel, abre Definições, Dispositivos, Adicionar dispositivo e escolhe «Relógio ou pulseira».",
                        "Ignora os passos do Gadgetbridge: o Kronaby faz esse papel."},
                {"Quando o marcador disser «À espera do botão do relógio», toca aqui em «Ponto para nós».",
                        "Também podes carregar no botão de cima do relógio com o perfil Padel ativo."},
                {"Depois, quando pedir cada botão, toca pela ordem: «Ponto para nós», «Ponto para eles», «Desfazer».",
                        "Escolhe «A minha equipa» e dá-lhe um nome, por exemplo Kronaby."},
                {"Em Definições, Resultado no relógio, liga «Mostrar o resultado no relógio».",
                        "É assim que o Kronaby sabe o resultado, confirma cada ponto e o mostra nos ponteiros."}};
        for (int i = 0; i < steps.length; i++) {
            ui.gap(body, 16);
            LinearLayout row = ui.row();
            row.setGravity(android.view.Gravity.TOP);
            TextView number = ui.mono(String.format(java.util.Locale.ROOT, "%02d", i + 1), 12, PulseUi.INK, true);
            number.setGravity(android.view.Gravity.CENTER);
            number.setBackground(ui.shape(android.graphics.Color.TRANSPARENT, 14, PulseUi.OUTLINE));
            row.addView(number, new LinearLayout.LayoutParams(ui.dp(28), ui.dp(28)));
            ui.space(row, 12);
            LinearLayout words = ui.column();
            ui.full(words, ui.text(steps[i][0], 15, PulseUi.INK, false));
            ui.full(words, ui.text(steps[i][1], 13, PulseUi.SLATE, false));
            ui.weight(row, words);
            ui.full(body, row);
        }

        ui.section(body, "Enviar ao marcador");
        LinearLayout send = ui.group();
        String[][] signals = {{"ponto", "Ponto para nós", "Como o botão de cima"}, {"adversario", "Ponto para eles", "Como o botão de baixo"},
                {"desfazer", "Desfazer", "Como a pressão longa em baixo"}};
        for (String[] signal : signals) {
            ui.item(send, signal[1], signal[2], null, () -> {
                if (!PadelLink.send(this, signal[0], 1)) toast("Instala primeiro o Marcador Padel.");
                else toast("Enviado: " + signal[1]);
            });
        }
        ui.full(body, send);

        ui.section(body, "Último resultado recebido");
        WatchService service = WatchService.active();
        PadelScore score = service == null ? null : service.lastPadelScore();
        LinearLayout status = ui.group();
        LinearLayout line = ui.column();
        line.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        ui.full(line, ui.text(score == null ? "Ainda nenhum. Marca um ponto no marcador com o passo 4 ligado." : score.summary(), 15,
                score == null ? PulseUi.SLATE : PulseUi.INK, false));
        ui.full(status, line);
        ui.full(body, status);
        ui.gap(body, 16);
        ui.full(body, ui.primary("Abrir o Marcador Padel", () -> {
            Intent open = getPackageManager().getLaunchIntentForPackage(PadelLink.PACKAGE);
            if (open == null) { toast("O Marcador Padel não está instalado."); return; }
            sheet.dismiss();
            startActivity(open);
        }));
        sheet.show();
    }

    private void testMarker() {
        WatchService service = WatchService.active();
        if (service != null && service.ready()) {
            service.perform(new Profiles.Action("padel", "resultado 1", "Marcador"), 1, 1);
        }
        tools.run("http", "http://127.0.0.1:8080/resultado", 0, 1, message -> {
            if (!isFinishing() && message != null) new AlertDialog.Builder(this).setTitle("Marcador de padel").setMessage(message)
                    .setPositiveButton("Fechar", null).show();
        });
    }

    private void vibrationTest() {
        LinearLayout body = ui.column();
        TextView heading = ui.display("Vibrações", 26, PulseUi.INK);
        heading.setAccessibilityHeading(true);
        ui.full(body, heading);
        ui.gap(body, 4);
        ui.full(body, ui.text("Experimenta aqui. Para usar uma vibração, escolhe-a num alerta ou num botão.", 14, PulseUi.SLATE, false));
        ui.gap(body, 14);
        ui.full(body, new VibrationPicker(ui, store.preferences.getString("last_pattern", "s:2:n:n"),
                spec -> store.preferences.edit().putString("last_pattern", spec).apply()).view());
        ui.sheet(body).show();
    }

    private void pointHands() {
        settingsUi.edit("Apontar ponteiros", "As posições vão de 0 a 59. A marca 0 corresponde às 12.", "Apontar", body -> {
            EditText hour = settingsField(body, "Ponteiro das horas", "15");
            EditText minute = settingsField(body, "Ponteiro dos minutos", "45");
            EditText seconds = settingsField(body, "Duração em segundos", "10");
            TextView feedback = dialFeedback(body);
            return () -> {
                int h = settingsNumber(hour, 0, 59);
                int m = settingsNumber(minute, 0, 59);
                int time = settingsNumber(seconds, 1, 120);
                return h >= 0 && m >= 0 && time >= 0 && sendDialAction(extra -> extra.showHands(h, m, time), feedback);
            };
        });
    }

    private void automation() {
        title("Automação", null);
        ui.section(content, "Acesso");
        LinearLayout access = ui.group();
        ui.toggle(access, "Aceitar comandos", "Permite que outras apps controlem o Kronaby",
                store.preferences.getBoolean("automation_on", false),
                enabled -> store.preferences.edit().putBoolean("automation_on", enabled).apply());
        ui.full(content, access);

        String current = store.preferences.getString("automation_token", "");
        if (current.isEmpty()) {
            current = newToken();
            store.preferences.edit().putString("automation_token", current).apply();
        }
        String token = current;
        ui.section(content, "Token de acesso");
        LinearLayout key = ui.card(PulseUi.SURFACE);
        TextView tokenView = ui.text(token, 15, INK, true);
        tokenView.setTextIsSelectable(true);
        ui.full(key, tokenView);
        ui.gap(key, 8);
        settingsUi.buttons(key, "Novo token", () -> settingsUi.edit("Gerar novo token",
                "As automações existentes deixam de funcionar até receberem o novo token.", "Gerar", body -> () -> {
                    store.preferences.edit().putString("automation_token", newToken()).apply();
                    render();
                    return true;
                }), "Copiar token", () -> {
                    android.content.ClipboardManager clipboard = getSystemService(android.content.ClipboardManager.class);
                    android.content.ClipData clip = android.content.ClipData.newPlainText("Token Kronaby", token);
                    android.os.PersistableBundle metadata = new android.os.PersistableBundle();
                    metadata.putBoolean("android.content.extra.IS_SENSITIVE", true);
                    clip.getDescription().setExtras(metadata);
                    clipboard.setPrimaryClip(clip);
                    if (Build.VERSION.SDK_INT < 33) toast("Token copiado.");
                });
        ui.full(content, key);

        ui.section(content, "Comandos");
        LinearLayout commands = ui.group();
        ui.item(commands, "Configuração para Tasker e MacroDroid", "Pacote, ações Android e parâmetros", null, this::automationHelp);
        ui.full(content, commands);
    }

    private void automationHelp() {
        LinearLayout body = settingsUi.sheetHeader("Configurar automações",
                "Envia um broadcast para " + getPackageName() + " com o extra token.");
        TextView commands = ui.text(AutomationReceiver.VIBRATE + "\npattern (ou pulses)\n\n"
                + AutomationReceiver.SHOW + "\nhour, minute (0–59), seconds\n\n"
                + AutomationReceiver.PROFILE + "\nname (vazio para o perfil seguinte)\n\n"
                + AutomationReceiver.PADEL + "\ncommand, slot\n\n"
                + AutomationReceiver.TOOL + "\ntype (stopwatch, timer, dice, tally, watch_battery), value\n\n"
                + "Para enviar um gesto ao Tasker, usa «Mensagem Android / Tasker» nos Botões (extras button e gesture).",
                14, PulseUi.INK, false);
        commands.setTextIsSelectable(true);
        ui.full(body, commands);
        ui.gap(body, 12);
        android.app.Dialog sheet = ui.sheet(body);
        ui.full(body, ui.secondary("Fechar", sheet::dismiss));
        sheet.show();
    }

    private static String newToken() {
        byte[] bytes = new byte[12];
        new java.security.SecureRandom().nextBytes(bytes);
        StringBuilder text = new StringBuilder();
        for (byte b : bytes) text.append(String.format(java.util.Locale.ROOT, "%02x", b));
        return text.toString();
    }

    private LinearLayout form() {
        LinearLayout form = ui.column();
        form.setPadding(ui.dp(24), ui.dp(8), ui.dp(24), ui.dp(12));
        return form;
    }

    private ScrollView scroll(View view) {
        ScrollView scroll = new ScrollView(this);
        scroll.addView(view);
        return scroll;
    }

    private EditText field(LinearLayout form, String title, String value, int type) {
        EditText input = new EditText(this);
        input.setId(View.generateViewId());
        input.setInputType(type);
        input.setText(value);
        input.setTextSize(15);
        input.setMinHeight(ui.dp(48));
        TextView label = ui.text(title, 13, MUTED, true);
        label.setLabelFor(input.getId());
        ui.full(form, label);
        ui.full(form, input);
        ui.gap(form, 7);
        return input;
    }

    private EditText settingsField(LinearLayout parent, String label, String value) {
        EditText input = field(parent, label, value, InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setTextColor(PulseUi.INK);
        input.setPadding(ui.dp(14), ui.dp(8), ui.dp(14), ui.dp(8));
        android.graphics.drawable.StateListDrawable background = new android.graphics.drawable.StateListDrawable();
        background.addState(new int[]{android.R.attr.state_focused}, ui.shape(PulseUi.SURFACE, 12, PulseUi.INK));
        background.addState(new int[0], ui.shape(PulseUi.SURFACE, 12, PulseUi.OUTLINE));
        input.setBackground(background);
        return input;
    }

    private int settingsNumber(EditText input, int min, int max) {
        try {
            int value = Integer.parseInt(input.getText().toString().strip());
            if (value >= min && value <= max) return value;
        } catch (NumberFormatException ignored) { }
        input.setError("Usa um número entre " + min + " e " + max + ".");
        return -1;
    }

    private int integer(EditText input, int min, int max) {
        String text = input.getText().toString().strip();
        try {
            int parsed = Integer.parseInt(text);
            if (parsed >= min && parsed <= max) return parsed;
        } catch (NumberFormatException ignored) { }
        toast("Usa um número entre " + min + " e " + max + ".");
        return -1;
    }

    private int minutes(EditText input) {
        String text = input.getText().toString().strip();
        if (text.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) return Integer.parseInt(text.substring(0, 2)) * 60 + Integer.parseInt(text.substring(3));
        toast("Usa HH:MM, por exemplo 07:30.");
        return -1;
    }

    /** Short confirmations rise above the navigation bar, Material snackbar style, and survive a redraw. */
    private void toast(String message) {
        notice(message, null, null);
    }

    /** A snackbar; with {@code action}, an ink-on-ink text button at its end that runs {@code onAction} and closes it. */
    private void notice(String message, String action, Runnable onAction) {
        if (snack == null) {
            snack = ui.row();
            snack.setGravity(android.view.Gravity.CENTER_VERTICAL);
            snack.setMinimumHeight(ui.dp(48));
            snack.setBackground(ui.shape(PulseUi.INK, 24, android.graphics.Color.TRANSPARENT));
            snack.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            snackText = ui.text("", 14, PulseUi.ON_INK, false);
            snackText.setPadding(0, ui.dp(12), 0, ui.dp(12));
            ui.weight(snack, snackText);
            snackAction = ui.text("", 14, PulseUi.ON_INK, true);
            snackAction.setGravity(android.view.Gravity.CENTER);
            snackAction.setMinHeight(ui.dp(48));
            snackAction.setMinWidth(ui.dp(48));
            snackAction.setPadding(ui.dp(14), 0, ui.dp(14), 0);
            snackAction.setBackground(new android.graphics.drawable.RippleDrawable(
                    android.content.res.ColorStateList.valueOf(0x33808080), null, ui.shape(PulseUi.INK, 20, android.graphics.Color.TRANSPARENT)));
            PulseUi.asButton(snackAction);
            snack.addView(snackAction);
        } else if (snack.getParent() instanceof android.view.ViewGroup parent) {
            parent.removeView(snack);
        }
        boolean act = action != null && onAction != null;
        snackText.setText(message);
        snackAction.setVisibility(act ? View.VISIBLE : View.GONE);
        snackAction.setText(act ? action : "");
        snackAction.setOnClickListener(act ? v -> {
            snack.removeCallbacks(hideSnack);
            hideSnack.run();
            onAction.run();
        } : null);
        snack.setPadding(ui.dp(18), 0, act ? ui.dp(6) : ui.dp(18), 0);
        snack.removeCallbacks(hideSnack);
        snack.setAlpha(0f);
        snack.setTranslationY(ui.dp(6));
        placeSnack();
        snack.animate().alpha(1f).translationY(0).setDuration(PulseUi.STANDARD).setInterpolator(PulseUi.ENTER).start();
        snack.postDelayed(hideSnack, act ? 6000 : 3500);
    }

    private final Runnable hideSnack = () -> {
        if (snack == null) return;
        View leaving = snack;
        leaving.animate().alpha(0f).setDuration(PulseUi.FAST).setInterpolator(PulseUi.MOVE).withEndAction(() -> {
            if (leaving.getParent() instanceof android.view.ViewGroup parent) parent.removeView(leaving);
            if (snack == leaving) snack = null;
        }).start();
    };

    private void placeSnack() {
        android.widget.FrameLayout frame = findViewById(android.R.id.content);
        if (frame == null || snack == null) return;
        android.widget.FrameLayout.LayoutParams size = new android.widget.FrameLayout.LayoutParams(-1, -2, android.view.Gravity.BOTTOM);
        size.leftMargin = size.rightMargin = ui.dp(12);
        frame.addView(snack, size);
        frame.post(() -> {
            if (snack == null || root == null) return;
            int under = root.getPaddingBottom() + (nav != null ? nav.getHeight() : 0) + ui.dp(10);
            android.widget.FrameLayout.LayoutParams placed = (android.widget.FrameLayout.LayoutParams) snack.getLayoutParams();
            placed.bottomMargin = under;
            snack.setLayoutParams(placed);
        });
    }
}
