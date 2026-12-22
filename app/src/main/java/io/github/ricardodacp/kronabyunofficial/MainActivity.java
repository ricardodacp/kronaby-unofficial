package io.github.ricardodacp.kronabyunofficial;

import static io.github.ricardodacp.kronabyunofficial.PulseUi.*;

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
    private enum SettingsPage { ROOT, DIALS, DIAL_EDITOR, PADEL, AUTOMATION, MAINTENANCE, COMMANDS }

    private static final int[] TABS = {R.string.tab_home, R.string.tab_buttons, R.string.tab_alerts,
            R.string.activity_title, R.string.tab_settings};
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
    /** «Alarm if you leave the watch» on Alerts, for the action that answers a tap on the out-of-range alert. */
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
    /** Hero instruments on Home: the watch's name, the battery gauge, the Bluetooth link and today's steps. */
    private TextView heroName, heroModel, batteryValue, linkValue;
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
                toast(Text.get(R.string.there_is_no_contacts_app));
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
            if (contact == null) toast(Text.get(R.string.could_not_read_the_contact));
            else picked.accept(contact);
            return;
        }
        if (request != PICK_CONTACT || result != RESULT_OK || data == null || data.getData() == null || contactPicked == null) return;
        String[] columns = {android.provider.ContactsContract.Contacts.DISPLAY_NAME};
        try (android.database.Cursor cursor = getContentResolver().query(data.getData(), columns, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) contactPicked.accept(cursor.getString(0));
        } catch (SecurityException | IllegalArgumentException denied) {
            toast(Text.get(R.string.could_not_read_the_contact_2));
        }
        contactPicked = null;
    }

    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(AppLanguage.wrap(base));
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
    @Override protected void onStart() {
        super.onStart();
        WatchService.observe(observer);
        refreshStatus();
        // After Bluetooth's own request at first launch, so the two system dialogs never overlap.
        getWindow().getDecorView().postDelayed(this::checkProfileAccess, 800);
    }
    @Override protected void onRestart() { super.onRestart(); render(); }
    @Override protected void onStop() {
        // Test mode pauses every action, so it never outlives the screen that shows the presses.
        endTestMode();
        WatchService.removeObserver(observer);
        stopDiscovery();
        super.onStop();
    }
    @Override protected void onDestroy() {
        updateSettingsBack(false);
        tools.close();
        super.onDestroy();
    }

    // ------------------------------------------------------------------ frame

    private void render() {
        renderedSupport = supportSignature();
        status = connect = forgetPairing = events = result = battery = batteryChip = settingsWatchName = settingsConnection = null;
        heroName = heroModel = batteryValue = linkValue = null;
        leftBehind = null;
        batteryMeter = linkMeter = stepsMeter = null;
        test = null;
        watchView = null;
        if (tab != 1) endTestMode();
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
            String parent = settingsPage == SettingsPage.DIAL_EDITOR ? Text.get(R.string.dials_and_hands)
                    : settingsPage == SettingsPage.COMMANDS || settingsPage == SettingsPage.PADEL ? Text.get(R.string.maintenance) : Text.get(R.string.tab_settings);
            View backButton = settingsUi.back(this::backToSettings);
            backButton.setContentDescription(Text.get(R.string.back_to, parent));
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
        var bar = ui.new AdaptiveColumns(new int[]{5, 3, 2}, false);
        bar.setBackgroundColor(PulseUi.BG);
        bar.setPadding(ui.dp(4), ui.dp(8), ui.dp(4), ui.dp(6));
        for (int i = 0; i < TABS.length; i++) {
            int page = i;
            boolean chosen = i == tab;
            LinearLayout item = ui.column();
            item.setGravity(android.view.Gravity.TOP | android.view.Gravity.CENTER_HORIZONTAL);
            item.setMinimumHeight(ui.dp(60));
            item.setPadding(0, ui.dp(5), 0, ui.dp(5));
            View icon = settingsUi.icon(TAB_ICONS[i], chosen ? PulseUi.INK : PulseUi.DIM, android.graphics.Color.TRANSPARENT);
            LinearLayout.LayoutParams square = new LinearLayout.LayoutParams(ui.dp(28), ui.dp(26));
            square.gravity = android.view.Gravity.CENTER_HORIZONTAL;
            item.addView(icon, square);
            ui.gap(item, 4);
            TextView label = ui.mono(getString(TABS[i]), 10, chosen ? PulseUi.INK : PulseUi.DIM, true);
            label.setAllCaps(true);
            label.setLetterSpacing(0.08f);
            label.setGravity(android.view.Gravity.CENTER);
            label.setPaddingRelative(ui.dp(3), 0, ui.dp(3), 0);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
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
            item.setContentDescription(label.getText());
            item.setSelected(chosen);
            item.setFocusable(true);
            PulseUi.asButton(item);
            bar.addCell(item, width -> width >= ui.dp(48) && PulseUi.fitsText(label, width, 2));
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

    // ------------------------------------------------------------------ Home

    /**
     * The watch as the instrument the app is built around: a top line with the app's name and the link LED, the drawn
     * watch on a dot grid, its name in dot matrix, and three gauges in one module: battery, Bluetooth link, steps.
     */
    private View hero() {
        LinearLayout hero = ui.column();
        hero.setPadding(ui.dp(16), 0, ui.dp(16), ui.dp(4));

        TextView brand = ui.kicker(getString(R.string.app_name), PulseUi.INK);
        brand.setTextSize(13);
        brand.setLetterSpacing(0.24f);
        brand.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        brand.setMinHeight(ui.dp(56));
        brand.setAccessibilityHeading(true);
        brand.setContentDescription(getString(R.string.app_name));
        brand.setPaddingRelative(ui.dp(4), 0, ui.dp(8), 0);
        // The link state: an LED and a mono word in a hairline pill; it opens the connection sheet.
        status = ui.mono("", 11, PulseUi.INK, true);
        status.setAllCaps(true);
        status.setLetterSpacing(0.14f);
        status.setGravity(android.view.Gravity.CENTER_VERTICAL);
        status.setMinHeight(ui.dp(48));
        status.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PulseUi.RIPPLE),
                new android.graphics.drawable.InsetDrawable(ui.shape(android.graphics.Color.TRANSPARENT, 16, PulseUi.OUTLINE), 0, ui.dp(8), 0, ui.dp(8)), null));
        // After the background: an InsetDrawable would otherwise replace this padding with its own insets.
        status.setPaddingRelative(ui.dp(12), ui.dp(12), ui.dp(14), ui.dp(12));
        status.setCompoundDrawablePadding(ui.dp(8));
        status.setOnClickListener(v -> connectionSheet());
        status.setFocusable(true);
        PulseUi.press(status);
        ui.full(hero, heroHeader(brand, status));

        // The watch on its dot-grid substrate.
        android.widget.FrameLayout stage = new android.widget.FrameLayout(this);
        stage.setBackground(ui.dotGrid(PulseUi.BG, 16, android.graphics.Color.TRANSPARENT));
        watchView = new WatchView(this);
        watchView.setDial(watchDial());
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
        heroName.setPadding(0, ui.dp(10), 0, ui.dp(16));
        ui.full(hero, heroName);
        // The model the watch reports (Device Information), under its name; hidden until it is known.
        heroModel = ui.mono("", 12, PulseUi.DIM, false);
        heroModel.setGravity(android.view.Gravity.CENTER);
        heroModel.setAllCaps(true);
        heroModel.setLetterSpacing(0.12f);
        heroModel.setPadding(0, 0, 0, ui.dp(16));
        heroModel.setVisibility(View.GONE);
        ui.full(hero, heroModel);

        batteryMeter = new PulseUi.Meter(this, 10, WatchBattery.LOW_LEVEL);
        linkMeter = new PulseUi.Meter(this, 4, -1).rising();
        stepsMeter = new PulseUi.Meter(this, 10, -1);
        Gauge cell = new Gauge(Text.get(R.string.gauge_battery), batteryMeter);
        Gauge link = new Gauge(Text.get(R.string.gauge_link), linkMeter);
        Gauge steps = new Gauge(Text.get(R.string.gauge_steps), stepsMeter);
        batteryValue = cell.value;
        linkValue = link.value;
        batteryChip = steps.value;
        var gauges = ui.new AdaptiveColumns(new int[]{3, 2, 1}, true);
        gauges.setBackground(ui.shape(PulseUi.SURFACE, 16, android.graphics.Color.TRANSPARENT));
        gauges.setPadding(0, ui.dp(4), 0, ui.dp(4));
        gauges.addCell(cell, cell::fits);
        gauges.addCell(link, link::fits);
        gauges.addCell(steps, steps::fits);
        ui.full(hero, gauges);

        battery = ui.text("", 14, PulseUi.RED, false);
        battery.setGravity(android.view.Gravity.CENTER);
        battery.setPadding(ui.dp(8), ui.dp(12), ui.dp(8), 0);
        battery.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.full(hero, battery);
        connect = ui.primary(Text.get(R.string.connect_watch), this::connectOrDisconnect);
        LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(-1, -2);
        size.topMargin = ui.dp(12);
        hero.addView(connect, size);
        forgetPairing = ui.secondary(Text.get(R.string.open_bluetooth), () -> startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        forgetPairing.setVisibility(View.GONE);
        LinearLayout.LayoutParams under = new LinearLayout.LayoutParams(-1, -2);
        under.topMargin = ui.dp(8);
        hero.addView(forgetPairing, under);
        return hero;
    }

    private LinearLayout heroHeader(TextView brand, TextView connection) {
        LinearLayout header = new LinearLayout(this) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                int width = MeasureSpec.getSize(widthSpec);
                connection.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED));
                boolean inline = PulseUi.fitsText(connection, width, 1)
                        && PulseUi.fitsText(brand, width - connection.getMeasuredWidth(), 2);
                int orientation = inline ? HORIZONTAL : VERTICAL;
                if (orientation != getOrientation()) {
                    setOrientation(orientation);
                    var brandSize = (LayoutParams) brand.getLayoutParams();
                    brandSize.width = inline ? 0 : LayoutParams.MATCH_PARENT;
                    brandSize.weight = inline ? 1 : 0;
                    var connectionSize = (LayoutParams) connection.getLayoutParams();
                    connectionSize.gravity = inline ? Gravity.CENTER_VERTICAL : Gravity.END;
                }
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBaselineAligned(false);
        ui.weight(header, brand);
        var connectionSize = new LinearLayout.LayoutParams(-2, -2);
        connectionSize.gravity = Gravity.CENTER_VERTICAL;
        header.addView(connection, connectionSize);
        return header;
    }

    /** One gauge in the hero module: a kicker, a segmented meter and a mono reading. */
    private final class Gauge extends LinearLayout {
        private final TextView label;
        private final TextView value;

        Gauge(String title, PulseUi.Meter meter) {
            super(MainActivity.this);
            setOrientation(VERTICAL);
            setPaddingRelative(ui.dp(14), ui.dp(10), ui.dp(12), ui.dp(10));
            label = ui.kicker(title, PulseUi.DIM);
            label.setTextSize(10);
            ui.full(this, label);
            ui.gap(this, 10);
            addView(meter, new LinearLayout.LayoutParams(-1, ui.dp(14)));
            ui.gap(this, 8);
            value = ui.mono("—", 13, PulseUi.INK, true);
            ui.full(this, value);
            setFocusable(true);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        }

        boolean fits(int width) {
            int available = width - getPaddingLeft() - getPaddingRight();
            return PulseUi.fitsText(label, available, 1) && PulseUi.fitsText(value, available, 1);
        }
    }

    private static void setMeasuredText(TextView value, String reading) {
        if (reading.contentEquals(value.getText())) return;
        value.setText(reading);
        // A shorter line can fit the grid again even if its own height has not changed.
        value.requestLayout();
    }

    /** Opened from the status pill: the link to the watch, and the way out of it. */
    private void connectionSheet() {
        WatchService service = WatchService.active();
        boolean connected = service != null && service.ready();
        boolean connecting = connecting(service);
        String name = service != null ? service.watchName() : store.preferences.getString("watch_name", Text.get(R.string.your_watch));
        String state = connected ? Text.get(R.string.status_connected) + cellPhrase()
                : connecting ? Text.get(R.string.connecting_bluetooth) : service == null ? Text.get(R.string.status_disconnected) : service.status.text();
        LinearLayout body = settingsUi.sheetHeader(name, state);
        android.app.Dialog sheet = ui.sheet(body);
        if (connected || connecting) {
            ui.full(body, ui.secondary(connected ? Text.get(R.string.disconnect) : Text.get(R.string.stop_connecting), () -> {
                sheet.dismiss();
                service.disconnect();
            }));
        } else {
            ui.full(body, ui.primary(service == null ? Text.get(R.string.connect_watch) : Text.get(R.string.try_again_short), () -> {
                sheet.dismiss();
                connectOrDisconnect();
            }));
        }
        ui.gap(body, 10);
        ui.full(body, ui.secondary(Text.get(R.string.choose_another_watch), () -> {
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

        ui.section(content, Text.get(R.string.active_profile_label));
        LinearLayout card = ui.column();
        card.setBackground(ui.shape(PulseUi.SURFACE, 16, android.graphics.Color.TRANSPARENT));
        card.setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(18));
        TextView name = ui.dot(active.name, 34, PulseUi.INK);
        name.setAccessibilityHeading(true);
        name.setContentDescription(Text.get(R.string.profile_active, active.name));
        ui.full(card, name);
        ui.gap(card, 6);
        TextView count = ui.mono(gestureCount(active), 12, PulseUi.DIM, false);
        ui.full(card, count);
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
            TextView where = ui.mono(Profiles.buttonShortName(key / 16) + " · " + gesture, 11, PulseUi.DIM, false);
            where.setAllCaps(true);
            where.setLetterSpacing(0.06f);
            ui.gap(words, 3);
            ui.full(words, where);
            ui.weight(line, words);
            line.setContentDescription(Profiles.buttonName(key / 16) + ", " + gesture + ": " + entry.getValue().label());
            ui.full(card, line);
        }
        if (entries.size() > 5) {
            int more = entries.size() - 5;
            ui.full(card, ui.text(Text.plural(R.plurals.more_gestures, more), 13, PulseUi.DIM, false));
        }
        if (entries.isEmpty()) ui.full(card, ui.text(Text.get(R.string.this_profile_does_nothing_yet), 14, PulseUi.DIM, false));
        ui.gap(card, 16);
        LinearLayout actions = ui.row();
        ui.weight(actions, ui.primary(Text.get(R.string.edit_buttons), () -> { tab = 1; editing = active; render(); }));
        ui.space(actions, 8);
        TextView options = ui.secondary(Text.get(R.string.options), () -> profileSheet(active));
        options.setContentDescription(Text.get(R.string.profile_options_of, active.name));
        ui.weight(actions, options);
        ui.full(card, actions);
        ui.full(content, card);

        if (store.profiles.size() > 1) {
            ui.section(content, Text.get(R.string.action_switch_profile));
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
                TextView activate = ui.secondary(Text.get(R.string.activate), () -> activate(profile));
                activate.setContentDescription(Text.get(R.string.activate_named, profile.name));
                row.addView(activate);
                row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PulseUi.RIPPLE), null,
                        ui.shape(PulseUi.SURFACE, 0, android.graphics.Color.TRANSPARENT)));
                row.setOnClickListener(v -> profileSheet(profile));
                row.setContentDescription(Text.get(R.string.profile_row_description, profile.name, gestureCount(profile)));
                row.setFocusable(true);
                ui.full(others, row);
            }
            ui.full(content, others);
        }
        ui.gap(content, 12);
        ui.full(content, ui.secondary(Text.get(R.string.new_profile), this::newProfileMenu));
        ui.gap(content, 10);
        TextView note = ui.text(Text.get(R.string.you_can_also_switch_profiles), 13, PulseUi.SLATE, false);
        note.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        ui.full(content, note);

        ui.section(content, Text.get(R.string.on_the_watch));
        LinearLayout watch = ui.group();
        List<WatchSettings.Alarm> alarms = WatchSettings.readAlarms(store.preferences.getString("alarms", "[]"));
        long on = alarms.stream().filter(WatchSettings.Alarm::enabled).count();
        watchItem(watch, WatchSupport.Feature.ALARMS, Text.get(R.string.alarms_title), null, alarms.isEmpty() ? Text.get(R.string.none_m) : Text.plural(R.plurals.alarms_on, (int) on), this::alarms);
        ui.item(watch, Text.get(R.string.dials_and_hands), dialsSubtitle(), null, () -> {
            tab = 4;
            editing = null;
            openSettings(SettingsPage.DIALS);
        });
        watchGroup(watch, null);
    }

    private static String gestureCount(Profiles.Profile profile) {
        int count = profile.entries().size();
        return count == 0 ? Text.get(R.string.no_actions) : Text.plural(R.plurals.gestures_with_action, count);
    }

    private void activate(Profiles.Profile profile) {
        store.currentId = profile.id;
        save();
        render();
        toast(Text.get(R.string.profile_active, profile.name));
    }

    /** Everything about one profile: switch to it, edit its buttons, rename, copy or delete. */
    private void profileSheet(Profiles.Profile profile) {
        LinearLayout body = ui.column();
        android.app.Dialog sheet = ui.sheet(body);
        boolean active = profile.id.equals(store.currentId);
        ui.full(body, ui.kicker(active ? Text.get(R.string.active_profile_label) : Text.get(R.string.profile), PulseUi.DIM));
        ui.gap(body, 8);
        TextView heading = ui.dot(profile.name, 32, PulseUi.INK);
        heading.setAccessibilityHeading(true);
        ui.full(body, heading);
        ui.gap(body, 6);
        ui.full(body, ui.mono(gestureCount(profile), 12, PulseUi.DIM, false));
        ui.gap(body, 16);
        if (!active) {
            ui.full(body, ui.primary(Text.get(R.string.activate_this_profile), () -> { sheet.dismiss(); activate(profile); }));
            ui.gap(body, 12);
        }
        LinearLayout group = ui.group();
        ui.item(group, Text.get(R.string.edit_buttons), Text.get(R.string.what_each_gesture_does_in), null, () -> {
            sheet.dismiss();
            tab = 1;
            editing = profile;
            render();
        });
        ui.item(group, Text.get(R.string.rename), null, profile.name, () -> {
            sheet.dismiss();
            editName(Text.get(R.string.rename), profile.name, value -> { profile.name = value; save(); render(); });
        });
        ui.item(group, Text.get(R.string.duplicate), Text.get(R.string.makes_a_copy_to_adapt), null, () -> {
            sheet.dismiss();
            editName(Text.get(R.string.duplicate_profile), Text.get(R.string.copy_name, profile.name), value -> {
                store.profiles.add(profile.copy(value));
                save();
                render();
            });
        });
        ui.full(body, group);
        if (store.profiles.size() > 1) {
            ui.gap(body, 12);
            ui.full(body, ui.button(Text.get(R.string.delete_profile), PulseUi.RED, android.graphics.Color.TRANSPARENT, () -> new AlertDialog.Builder(this)
                    .setTitle(Text.get(R.string.profile_delete_title, profile.name))
                    .setMessage(Text.get(active ? R.string.profile_delete_active : R.string.profile_delete_detail))
                    .setNegativeButton(Text.get(R.string.cancel), null)
                    .setPositiveButton(Text.get(R.string.delete_profile_confirm), (d, w) -> {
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

    // ------------------------------------------------------------------ Buttons

    private void buttons() {
        Profiles.Profile profile = editing != null && store.profiles.contains(editing) ? editing : store.active();
        editing = profile;
        title(Text.get(R.string.tab_buttons), Text.get(R.string.tap_a_button_on_the));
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
            ui.weight(inactive, ui.text(Text.get(R.string.this_profile_is_not_active), 14, PulseUi.SLATE, false));
            inactive.addView(ui.secondary(Text.get(R.string.activate), () -> { store.currentId = profile.id; save(); render(); }));
            ui.full(content, inactive);
        }

        LinearLayout stage = ui.column();
        stage.setBackground(ui.dotGrid(PulseUi.BG, 16, PulseUi.HAIRLINE));
        stage.setPadding(0, ui.dp(8), 0, ui.dp(12));
        WatchView picture = new WatchView(this);
        picture.setDial(watchDial());
        picture.setInteractive(button -> { selectedButton = button; render(); }, true);
        picture.select(selectedButton);
        List<Integer> assigned = new ArrayList<>();
        StringBuilder spoken = new StringBuilder(Text.get(R.string.watch_and_button, Profiles.buttonName(selectedButton)));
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
        picture.setContentDescription(marks.length == 0 ? spoken + ", " + Text.get(R.string.no_actions_lower) : spoken.toString());
        watchView = picture;
        stage.addView(picture, new LinearLayout.LayoutParams(-1, WatchView.stageHeight(marks.length, getResources().getDisplayMetrics().density)));
        LinearLayout segments = ui.segmented(new String[]{Profiles.buttonShortName(0), Profiles.buttonShortName(1), Profiles.buttonShortName(2)}, Profiles.buttonNames(), selectedButton,
                button -> { selectedButton = button; render(); });
        segments.setPadding(ui.dp(12), 0, ui.dp(12), 0);
        ui.full(stage, segments);
        ui.gap(content, 14);
        ui.full(content, stage);

        ui.section(content, Profiles.buttonName(selectedButton));
        LinearLayout gestures = ui.group();
        for (int gesture : Profiles.GESTURES) {
            if (gesture == 11 && selectedButton != 1) continue;
            gestureRow(gestures, profile, selectedButton, gesture);
        }
        ui.full(content, gestures);
        if (selectedButton == 1) {
            ui.gap(content, 8);
            ui.full(content, ui.text(Text.get(R.string.on_the_crown_the_long), 13, PulseUi.SLATE, false));
        }

        // Test mode: presses only show here, so a new layout can be tried without running anything.
        ui.section(content, Text.get(R.string.test_gestures));
        LinearLayout trial = ui.group();
        WatchService running = WatchService.active();
        test = ui.toggle(trial, Text.get(R.string.test_mode), Text.get(R.string.test_mode_detail),
                running != null && running.testMode, this::toggleTest);
        ui.full(content, trial);
        ui.gap(content, 10);
        events = ui.mono("", 14, PulseUi.INK, false);
        events.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        events.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.full(content, events);
        ui.gap(content, 4);
        result = ui.text("", 13, PulseUi.SLATE, false);
        result.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        result.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.full(content, result);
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
        ui.full(words, ui.text(action == null ? Text.get(R.string.gesture_free) : action.label(), 16, action == null ? PulseUi.DIM : PulseUi.INK, action != null));
        ui.weight(row, words);
        if (action != null && !padelOnly(profile)) {
            // Swapping is its own control on the row; tapping the row still opens the action's settings.
            TextView swap = ui.button(Text.get(R.string.swap), PulseUi.INK, android.graphics.Color.TRANSPARENT, () -> editAction(profile, button, gesture, true));
            swap.setContentDescription(Text.get(R.string.swap_action_of, Profiles.gestureName(gesture).toLowerCase(Text.locale())));
            row.addView(swap, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, ui.dp(48)));
        }
        row.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(PulseUi.RIPPLE), null, ui.shape(PulseUi.SURFACE, 0, android.graphics.Color.TRANSPARENT)));
        row.setContentDescription(Text.get(R.string.labeled_detail, Profiles.gestureName(gesture),
                action == null ? Text.get(R.string.gesture_free) : action.label()));
        row.setFocusable(true);
        row.setOnClickListener(v -> editAction(profile, button, gesture));
        ui.full(group, row);
    }

    /** A Padel profile only offers padel commands, and only while the padel integration is on. */
    private boolean padelOnly(Profiles.Profile profile) {
        return profile.isPadel() && PadelFeature.enabled(store.preferences);
    }

    private void editAction(Profiles.Profile profile, int button, int gesture) {
        editAction(profile, button, gesture, false);
    }

    private void editAction(Profiles.Profile profile, int button, int gesture, boolean swap) {
        List<String> names = new ArrayList<>();
        for (Profiles.Profile item : store.profiles) names.add(item.name);
        String where = Text.get(button == 1 ? R.string.gesture_on_crown : button == 0 ? R.string.gesture_on_top : R.string.gesture_on_bottom, Profiles.gestureName(gesture));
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
        sheet.onButton(button);
        if (padelOnly(profile)) sheet.padelOnly();
        if (swap) sheet.showCatalogue(); else sheet.show();
    }

    /** Asked once per launch, so a declined request does not come back on every return to the app. */
    private static boolean profileAccessChecked;

    /**
     * Gestures restored from a backup or another install never went through the action sheet, so their permissions were
     * never asked for. At launch, asks for what the profiles' actions need, like assigning them would.
     */
    private void checkProfileAccess() {
        if (profileAccessChecked || isFinishing() || isDestroyed()) return;
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) return;
        profileAccessChecked = true;
        java.util.Set<String> types = new java.util.HashSet<>();
        boolean message = false;
        for (Profiles.Profile profile : store.profiles) {
            for (var entry : profile.entries()) {
                Profiles.Action action = entry.getValue();
                List<Profiles.Action> steps = "macro".equals(action.type()) ? Macro.read(action.value()).steps() : List.of(action);
                for (Profiles.Action step : steps) {
                    types.add(step.type());
                    message |= "decline_call".equals(step.type()) && step.value() != null && !step.value().isBlank();
                }
            }
        }
        java.util.Set<String> missing = new java.util.LinkedHashSet<>();
        if (types.contains("decline_call")) missing.addAll(List.of(CallControl.permissions(message)));
        if (types.contains("torch")) missing.add(Manifest.permission.CAMERA);
        missing.removeIf(permission -> checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED);
        if (!missing.isEmpty()) requestPermissions(missing.toArray(new String[0]), 32);
        if (types.contains("camera") && !cameraShutterEnabled() && CameraShutter.hasPixelCamera(getPackageManager())) {
            cameraShutterPrompt();
        }
    }

    /** Whether the photo service is on in Accessibility; read from the setting, since the service may not be bound yet. */
    private boolean cameraShutterEnabled() {
        if (CameraShutter.active() != null) return true;
        String enabled = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        String component = new android.content.ComponentName(this, CameraShutter.class).flattenToString();
        if (enabled == null) return false;
        for (String service : enabled.split(":")) if (service.equalsIgnoreCase(component)) return true;
        return false;
    }

    /** The service's name as Accessibility lists it, in the phone's language, which can differ from the app's. */
    private String cameraShutterName() {
        android.content.res.Configuration system = new android.content.res.Configuration(getResources().getConfiguration());
        // The app's own language (Settings → Language) overrides every context of this process; the phone's is apart.
        system.setLocales(Build.VERSION.SDK_INT >= 33 ? getSystemService(android.app.LocaleManager.class).getSystemLocales()
                : android.content.res.Resources.getSystem().getConfiguration().getLocales());
        @SuppressWarnings("deprecation")
        android.content.res.Resources phone = new android.content.res.Resources(getAssets(), getResources().getDisplayMetrics(), system);
        return phone.getString(R.string.camera_shutter_label);
    }

    /** Explains the photo service and opens Accessibility, or the app's info for Android's restricted settings. */
    private void cameraShutterPrompt() {
        new AlertDialog.Builder(this)
                .setTitle(Text.get(R.string.camera_access_title))
                .setMessage(Text.get(R.string.camera_access_detail, cameraShutterName()))
                .setPositiveButton(Text.get(R.string.open_accessibility),
                        (dialog, which) -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNeutralButton(Text.get(R.string.app_info), (dialog, which) -> startActivity(
                        new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", getPackageName(), null))))
                .setNegativeButton(Text.get(R.string.not_now), null)
                .show();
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
            toast(Text.get(R.string.give_kronaby_notification_access_to));
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
        }
        askPermissionsFor(type);
    }

    private void askPermissionsFor(String type) {
        if (type.equals("torch") && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, 31);
        }
        if (type.equals("camera") && !cameraShutterEnabled() && CameraShutter.hasPixelCamera(getPackageManager())) {
            cameraShutterPrompt();
        }
        if (type.equals("dnd") && !getSystemService(android.app.NotificationManager.class).isNotificationPolicyAccessGranted()) {
            startActivity(new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        }
    }

    private void newProfileMenu() {
        LinearLayout body = settingsUi.sheetHeader(Text.get(R.string.new_profile), null);
        android.app.Dialog sheet = ui.sheet(body);
        LinearLayout group = ui.group();
        ui.item(group, Text.get(R.string.empty_profile), Text.get(R.string.starts_with_no_actions_you), null, () -> { sheet.dismiss(); newProfile(); });
        if (PadelFeature.enabled(store.preferences)) {
            ui.item(group, Text.get(R.string.padel_profile), Text.get(R.string.scores_points_in_marcador_padel), null, () -> { sheet.dismiss(); newPadel(); });
        }
        ui.item(group, Text.get(R.string.copy_of_the_active_profile), Text.get(R.string.profile_starts_from, store.active().name), null, () -> {
            sheet.dismiss();
            editName(Text.get(R.string.duplicate_profile), Text.get(R.string.copy_name, store.active().name), name -> {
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
        title(Text.get(R.string.tab_alerts), Text.get(R.string.put_apps_calls_and_contacts));
        new AlertsScreen(this, ui, store.preferences, alertHost).build(content);

        ui.section(content, Text.get(R.string.quiet));
        LinearLayout silence = ui.group();
        QuietHours.Settings quiet = QuietHours.read(store.preferences);
        ui.item(silence, Text.get(R.string.quiet_hours), quiet.enabled() ? Text.get(R.string.quiet_only_through, QuietHours.exceptions(quiet))
                        : Text.get(R.string.the_watch_does_not_vibrate),
                quiet.enabled() ? QuietHours.span(quiet.start(), quiet.end()) : Text.get(R.string.off), this::quietHours);
        ui.toggle(silence, Text.get(R.string.follow_the_phone_s_do), Text.get(R.string.with_do_not_disturb_on),
                flag("notify_follow_dnd"), value -> setFlag("notify_follow_dnd", value));
        watchItem(silence, WatchSupport.Feature.VIBRATION, Text.get(R.string.repeat_until_read), Text.get(R.string.vibrates_again_while_the_notification),
                flag("notify_repeat_on") ? Text.get(R.string.every_minutes, store.preferences.getInt("notify_repeat_minutes", 5)) : Text.get(R.string.off),
                this::repeatUntilRead);
        ui.toggle(silence, Text.get(R.string.stronger_vibration), Text.get(R.string.longer_pulses_for_notifications_and),
                flag("strong_vibration"), value -> setFlag("strong_vibration", value));
        watchGroup(silence, null);

        ui.section(content, Text.get(R.string.watch_and_phone));
        LinearLayout distance = ui.group();
        WatchService linkedService = WatchService.active();
        watchToggle(distance, WatchSupport.Feature.OUT_OF_RANGE, Text.get(R.string.vibrate_when_the_phone_is),
                WatchSupport.known(store.preferences, selectedWatchAddress()) ? Text.get(R.string.the_watch_itself_vibrates_twice)
                        : Text.get(R.string.the_watch_itself_vibrates_twice_2),
                flag("out_of_range_vibrate"), value -> setFlag("out_of_range_vibrate", value));
        leftBehind = ui.toggle(distance, Text.get(R.string.left_behind_alarm), Text.get(R.string.the_phone_rings_if_the),
                flag("left_behind_alarm"), value -> setFlag("left_behind_alarm", value));
        watchItem(distance, WatchSupport.Feature.VIBRATION, Text.get(R.string.find_watch), Text.get(R.string.vibrates_until_you_press_a),
                linkedService != null && linkedService.findingWatch() ? Text.get(R.string.vibrating) : null, this::findWatch);
        watchGroup(distance, null);

        ui.section(content, Text.get(R.string.on_the_watch));
        LinearLayout watch = ui.group();
        List<WatchSettings.Alarm> alarms = WatchSettings.readAlarms(store.preferences.getString("alarms", "[]"));
        long on = alarms.stream().filter(WatchSettings.Alarm::enabled).count();
        watchItem(watch, WatchSupport.Feature.ALARMS, Text.get(R.string.alarms_title), Text.get(R.string.up_to_8_weekly_alarms), alarms.isEmpty() ? Text.get(R.string.none_m) : Text.plural(R.plurals.alarms_on, (int) on), this::alarms);
        watchToggle(watch, WatchSupport.Feature.ALARMS, Text.get(R.string.copy_the_phone_alarm), Text.get(R.string.copy_phone_alarm_detail, PhoneAlarm.describe(PhoneAlarm.next(this))),
                flag("phone_alarm_mirror"), value -> setFlag("phone_alarm_mirror", value));
        watchToggle(watch, WatchSupport.Feature.ALARMS, Text.get(R.string.stop_and_snooze_on_both), Text.get(R.string.stopping_or_snoozing_on_the),
                flag("phone_alarm_link"), value -> {
                    setFlag("phone_alarm_link", value);
                    if (value && !PhoneNotifications.connected()) {
                        toast(Text.get(R.string.give_kronaby_notification_access_to_2));
                        startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
                    }
                });
        watchItem(watch, WatchSupport.Feature.GET_MOVING, Text.get(R.string.get_moving), Text.get(R.string.vibrates_after_an_hour_still),
                store.preferences.getBoolean("moving_on", false) ? clock(store.preferences.getInt("moving_start", 8) * 60) + "–"
                        + clock(store.preferences.getInt("moving_end", 19) * 60) : Text.get(R.string.off), this::getMoving);
        String goalWatch = selectedWatchAddress();
        String goalNote = missing(WatchSupport.Feature.STEP_GOAL);
        ui.item(watch, Text.get(R.string.step_goal), goalNote == null ? Text.get(R.string.the_watch_s_daily_goal) : goalNote,
                goalWatch.isEmpty() ? null : thousands(stepHistory.goal(goalWatch)), this::stepGoal);
        watchGroup(watch, null);
        ui.gap(content, 10);
        TextView note = ui.text(Text.get(R.string.the_watch_does_not_let), 13, PulseUi.SLATE, false);
        note.setPadding(ui.dp(4), 0, ui.dp(4), 0);
        ui.full(content, note);

        ui.section(content, Text.get(R.string.reminders));
        LinearLayout reminders = ui.group();
        for (Reminders.Kind kind : Reminders.Kind.values()) {
            String title = switch (kind) {
                case WATER -> Text.get(R.string.drink_water);
                case MOVE -> Text.get(R.string.move);
                case CHIME -> Text.get(R.string.hourly_chime);
            };
            String detail = switch (kind) {
                case WATER -> Text.get(R.string.two_vibrations_every_so_often);
                case MOVE -> Text.get(R.string.one_long_vibration_if_you);
                case CHIME -> Text.get(R.string.one_vibration_on_every_full);
            };
            String value = !Reminders.on(store.preferences, kind) ? Text.get(R.string.off) : kind == Reminders.Kind.CHIME
                    ? clock(Reminders.from(store.preferences, kind)) + "–" + clock(Reminders.to(store.preferences, kind))
                    : Text.get(R.string.every_minutes, Reminders.every(store.preferences, kind));
            watchItem(reminders, WatchSupport.Feature.VIBRATION, title, detail, value, () -> reminderSheet(kind, title), true);
        }
        watchItem(reminders, WatchSupport.Feature.VIBRATION, Text.get(R.string.phone_battery_low), Text.get(R.string.three_vibrations_when_it_drops),
                flag("phone_battery_on") ? store.preferences.getInt("phone_battery_level", 15) + " %" : Text.get(R.string.off), this::phoneBatterySheet, true);
        watchGroup(reminders, WatchSupport.Feature.VIBRATION);
        ui.gap(content, 10);
        TextView quietNote = ui.text(Text.get(R.string.reminders_stay_silent_during_quiet), 13, PulseUi.SLATE, false);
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
            notice(reason + ".", Text.get(R.string.turn_alarm_on), () -> {
                leftBehind.setChecked(true);
                toast(Text.get(R.string.alarm_if_you_leave_the));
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
        if (service == null) return Text.get(R.string.connect_watch_first);
        askPermissionsFor(action);
        service.perform(action, -1, 0);
        service.notifyObservers();
        return service.lastAction.isEmpty() ? Text.get(R.string.sent) : service.lastAction;
    }

    private void findWatch() {
        WatchService service = WatchService.active();
        if (service == null || !service.ready()) { toast(Text.get(R.string.connect_watch_first)); return; }
        if (service.findingWatch()) {
            service.stopFindingWatch();
            toast(Text.get(R.string.stopped_dot));
        } else {
            service.findWatch();
            toast(Text.get(R.string.the_watch_vibrates_until_you));
        }
    }

    private void repeatUntilRead() {
        boolean[] on = {flag("notify_repeat_on")};
        String[] every = {Integer.toString(store.preferences.getInt("notify_repeat_minutes", 5))};
        String[] times = {Integer.toString(store.preferences.getInt("notify_repeat_times", 3))};
        settingsUi.edit(Text.get(R.string.repeat_until_read), Text.get(R.string.repeat_until_read_sheet), Text.get(R.string.save_short), body -> {
            LinearLayout group = ui.group();
            ui.toggle(group, Text.get(R.string.on_label), null, on[0], value -> on[0] = value);
            ui.full(body, group);
            ui.section(body, Text.get(R.string.how_often));
            ui.full(body, chipRow(new String[]{"2", "5", "10", "15", "30"}, new String[]{"2 min", "5 min", "10 min", "15 min", "30 min"}, every));
            ui.section(body, Text.get(R.string.how_many_times_at_most));
            ui.full(body, chipRow(new String[]{"1", "2", "3", "5", "10"}, new String[]{"1", "2", "3", "5", "10"}, times));
            exactAlarmsHint(body);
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
        settingsUi.edit(title, Text.get(chime ? R.string.reminder_chime_sheet
                : kind == Reminders.Kind.MOVE ? R.string.reminder_move_sheet : R.string.reminder_water_sheet), Text.get(R.string.save_short), body -> {
            LinearLayout group = ui.group();
            ui.toggle(group, Text.get(R.string.on_label), null, on[0], value -> on[0] = value);
            timeRow(group, Text.get(R.string.time_from), from, true);
            timeRow(group, Text.get(R.string.time_until_2), to, true);
            ui.full(body, group);
            if (!chime) {
                ui.section(body, Text.get(R.string.how_often));
                ui.full(body, chipRow(new String[]{"30", "45", "60", "90", "120"}, new String[]{"30 min", "45 min", "1 h", "1 h 30", "2 h"}, every));
            }
            exactAlarmsHint(body);
            return () -> {
                if (from[0] >= to[0]) { ui.snack(body, Text.get(R.string.the_end_time_has_to)); return false; }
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

    /** In the sheet of a reminder: a way to allow exact alarms, while Android does not let the app set them. */
    private void exactAlarmsHint(LinearLayout body) {
        android.app.AlarmManager alarmManager = getSystemService(android.app.AlarmManager.class);
        if (alarmManager == null || alarmManager.canScheduleExactAlarms()) return;
        ui.gap(body, 12);
        ui.full(body, ui.text(Text.get(R.string.for_reminders_to_come_on), 13, PulseUi.SLATE, false));
        ui.gap(body, 8);
        ui.full(body, ui.secondary(Text.get(R.string.allow_exact_alarms), () -> startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                android.net.Uri.fromParts("package", getPackageName(), null)))));
    }

    private void phoneBatterySheet() {
        boolean[] on = {flag("phone_battery_on")};
        String[] level = {Integer.toString(store.preferences.getInt("phone_battery_level", 15))};
        settingsUi.edit(Text.get(R.string.phone_battery_low), Text.get(R.string.the_watch_vibrates_three_times),
                Text.get(R.string.save_short), body -> {
            LinearLayout group = ui.group();
            ui.toggle(group, Text.get(R.string.on_label), null, on[0], value -> on[0] = value);
            ui.full(body, group);
            ui.section(body, Text.get(R.string.level));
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
        openSettings(settingsPage == SettingsPage.DIAL_EDITOR ? SettingsPage.DIALS
                : settingsPage == SettingsPage.COMMANDS || settingsPage == SettingsPage.PADEL ? SettingsPage.MAINTENANCE : SettingsPage.ROOT);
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
                title(Text.get(R.string.dial_contents), null);
                ui.gap(content, 16);
                LinearLayout editor = ui.column();
                ui.full(content, editor);
                if (dialSettings == null) dialSettings = new DialSettingsScreen(settingsUi, store.preferences, this::connectOrDisconnect);
                dialSettings.mount(editor);
            }
            case PADEL -> padelSettings();
            case AUTOMATION -> automation();
            case MAINTENANCE -> maintenanceSettings();
            case COMMANDS -> watchCommands();
        }
    }

    private void settingsHome() {
        title(Text.get(R.string.tab_settings), null);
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
        connect = ui.secondary(Text.get(R.string.connect_watch), this::connectOrDisconnect);
        ui.full(card, connect);
        ui.full(content, card);
        officialAppWarning();

        ui.section(content, Text.get(R.string.watch_default_name));
        LinearLayout watch = ui.group();
        settingsUi.category(watch, SettingsUi.Icon.WATCH, Text.get(R.string.dials_and_hands), dialsSubtitle(),
                () -> openSettings(SettingsPage.DIALS));
        settingsUi.category(watch, SettingsUi.Icon.VIBRATION, Text.get(R.string.vibration), Text.get(R.string.try_patterns), this::vibrationTest);
        ui.full(content, watch);

        ui.section(content, Text.get(R.string.integrations));
        LinearLayout integrations = ui.group();
        settingsUi.category(integrations, SettingsUi.Icon.AUTOMATION, Text.get(R.string.automation), Text.get(R.string.tasker_macrodroid_and_other_apps),
                () -> openSettings(SettingsPage.AUTOMATION));
        ui.full(content, integrations);

        ui.section(content, Text.get(R.string.support));
        LinearLayout support = ui.group();
        settingsUi.category(support, SettingsUi.Icon.WRENCH, Text.get(R.string.maintenance), Text.get(R.string.padel_and_commands),
                () -> openSettings(SettingsPage.MAINTENANCE));
        List<AppLanguage.Choice> languages = AppLanguage.choices(this);
        int selectedLanguage = AppLanguage.index(AppLanguage.current(this), languages);
        settingsUi.category(support, SettingsUi.Icon.APPS, Text.get(R.string.language_title),
                languages.get(selectedLanguage).name(), () -> chooseLanguage(languages, selectedLanguage));
        settingsUi.category(support, SettingsUi.Icon.WRENCH, Text.get(R.string.data_backup), Text.get(R.string.database_on_the_phone_and),
                this::dataBackupInfo);
        ui.full(content, support);
        ui.gap(content, 20);
        TextView about = ui.mono(Text.get(R.string.about_line, getString(R.string.app_name), appVersion),
                11, PulseUi.DIM, false);
        about.setAllCaps(true);
        about.setLetterSpacing(0.12f);
        about.setGravity(android.view.Gravity.CENTER);
        ui.full(content, about);
    }

    /** The switch for the padel integration, with a link to the scorer app it needs. */
    private void padelFeatureToggle() {
        LinearLayout group = ui.group();
        ui.toggle(group, Text.get(R.string.padel_feature), Text.get(R.string.padel_feature_detail),
                PadelFeature.enabled(store.preferences), on -> {
                    store.setPadelEnabled(on);
                    editing = null;
                    if (WatchService.active() != null) WatchService.active().settingsChanged();
                    GesturesWidget.refresh(this);
                    render();
                });
        ui.item(group, Text.get(R.string.padel_repository), PadelFeature.REPOSITORY.replace("https://", ""), null, () -> {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(PadelFeature.REPOSITORY)));
            } catch (android.content.ActivityNotFoundException missing) {
                toast(Text.get(R.string.no_browser));
            }
        });
        if (PadelFeature.enabled(store.preferences)) {
            settingsUi.category(group, SettingsUi.Icon.PADEL, "Padel", Text.get(R.string.scorer_crown_and_feedback_on),
                    () -> openSettings(SettingsPage.PADEL));
        }
        ui.full(content, group);
    }

    private void chooseLanguage(List<AppLanguage.Choice> languages, int selected) {
        settingsUi.pick(getString(R.string.language_title), languages.stream().map(AppLanguage.Choice::name).collect(java.util.stream.Collectors.toList()), selected,
                choice -> AppLanguage.choose(this, languages.get(choice).tag()));
    }

    private void dataBackupInfo() {
        PulsoDatabase database = PulsoDatabase.get(this);
        new AlertDialog.Builder(this).setTitle(Text.get(R.string.data_backup))
                .setMessage(Text.get(R.string.data_backup_detail, Text.plural(R.plurals.backup_settings_count, database.settingsCount()),
                        Text.plural(R.plurals.backup_step_days, database.stepDays())))
                .setPositiveButton(Text.get(R.string.ok), null).show();
    }

    private void dialSettingsPage() {
        title(Text.get(R.string.dials_and_hands), null);
        ui.section(content, Text.get(R.string.dials));
        LinearLayout display = ui.group();
        watchItem(display, WatchSupport.Feature.DIALS, Text.get(R.string.dial_contents), Text.get(R.string.time_world_time_date_and), null,
                () -> openSettings(SettingsPage.DIAL_EDITOR));
        watchItem(display, WatchSupport.Feature.TIME_SYNC, Text.get(R.string.sync_the_time), Text.get(R.string.sets_the_time_and_date), null, this::syncTime);
        watchItem(display, WatchSupport.Feature.CALIBRATION, Text.get(R.string.calibrate_hands), Text.get(R.string.aligns_each_hand_with_12), null, this::calibrate);
        watchGroup(display, null);

        ui.section(content, Text.get(R.string.temporary_displays));
        LinearLayout tools = ui.group();
        watchItem(tools, WatchSupport.Feature.HANDS, Text.get(R.string.timer_on_the_hands), Text.get(R.string.countdown_of_up_to_one), null, this::dialTimer, true);
        watchItem(tools, WatchSupport.Feature.HANDS, Text.get(R.string.kind_hands), Text.get(R.string.choose_a_position_for_each), null, this::pointHands, true);
        watchItem(tools, WatchSupport.Feature.HANDS, Text.get(R.string.show_value), Text.get(R.string.uses_the_0_to_100), null, this::showManualDial, true);
        watchItem(tools, WatchSupport.Feature.HANDS, Text.get(R.string.back_to_the_time), Text.get(R.string.ends_the_temporary_display), null, () -> withWatch(WatchExtras::restoreClock), true);
        watchGroup(tools, WatchSupport.Feature.HANDS);
    }

    private void padelSettings() {
        title("Padel", null);
        ui.section(content, Text.get(R.string.scorer));
        LinearLayout setup = ui.group();
        ui.item(setup, Text.get(R.string.padel_connect), Text.get(R.string.sets_the_watch_up_in), null, this::padelSetup);
        ui.full(content, setup);
        ui.section(content, Text.get(R.string.on_the_watch));
        LinearLayout padel = ui.group();
        watchToggle(padel, WatchSupport.Feature.VIBRATION, Text.get(R.string.vibrate_on_scoring), Text.get(R.string.confirms_each_point_and_undo), store.preferences.getBoolean("padel_vibrate", false),
                value -> store.preferences.edit().putBoolean("padel_vibrate", value).apply());
        watchToggle(padel, WatchSupport.Feature.HANDS, Text.get(R.string.padel_score_on_hands), Text.get(R.string.shows_the_score_for_6), store.preferences.getBoolean("padel_hands_v2", false),
                value -> store.preferences.edit().putBoolean("padel_hands_v2", value).apply());
        watchGroup(padel, null);
        ui.gap(content, 10);
        ui.full(content, ui.text(Text.get(R.string.when_the_single_press_on),
                13, PulseUi.SLATE, false));
    }

    private void maintenanceSettings() {
        title(Text.get(R.string.maintenance), null);
        ui.section(content, "Padel");
        padelFeatureToggle();

        ui.section(content, getString(R.string.commands_section));
        LinearLayout protocol = ui.group();
        WatchService service = WatchService.active();
        String firmware = service == null ? null : service.firmware();
        ui.item(protocol, getString(R.string.commands_title), getString(R.string.commands_entry_detail), firmware,
                () -> openSettings(SettingsPage.COMMANDS));
        ui.full(content, protocol);

        ui.section(content, getString(R.string.diagnostic_section));
        LinearLayout report = ui.group();
        ui.item(report, getString(R.string.diagnostic_title), getString(R.string.diagnostic_detail), null,
                this::shareDiagnosticReport);
        ui.full(content, report);
    }

    /** Reads the log off the main thread, then opens the share sheet with the report as text. */
    private void shareDiagnosticReport() {
        String version = appVersion;
        new Thread(() -> {
            String report = DiagnosticReport.build(getApplicationContext(), version);
            runOnUiThread(() -> {
                if (isFinishing()) return;
                Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(Intent.EXTRA_SUBJECT, getString(R.string.diagnostic_subject))
                        .putExtra(Intent.EXTRA_TEXT, report);
                startActivity(Intent.createChooser(share, getString(R.string.diagnostic_title)));
            });
        }, "diagnostic-report").start();
    }

    /**
     * Every command the connected watch lists, with what it does and whether the app uses it. Safe ones can be read:
     * a read only reports a value and never changes the watch.
     */
    private void watchCommands() {
        title(getString(R.string.commands_title), null);
        WatchService service = WatchService.active();
        java.util.Map<String, Long> commands = service == null ? java.util.Map.of() : service.watchCommands();
        ui.gap(content, 10);
        if (commands.isEmpty()) {
            ui.full(content, ui.text(getString(R.string.commands_not_connected), 14, PulseUi.DIM, false));
            return;
        }
        int used = 0;
        for (String name : commands.keySet()) if (WatchProtocol.describe(name).use() == WatchProtocol.Use.APP) used++;
        String firmware = service.firmware();
        String summary = Text.plural(R.plurals.commands_summary, commands.size(), used)
                + (firmware == null ? "" : "\n" + getString(R.string.commands_firmware, firmware));
        ui.full(content, ui.text(summary, 14, PulseUi.DIM, false));
        for (WatchProtocol.Use use : WatchProtocol.Use.values()) {
            LinearLayout group = null;
            for (java.util.Map.Entry<String, Long> command : commands.entrySet()) {
                WatchProtocol.Command known = WatchProtocol.describe(command.getKey());
                if (known.use() != use) continue;
                if (group == null) {
                    ui.section(content, getString(use.label));
                    group = ui.group();
                }
                boolean readable = WatchProtocol.readable(known.name());
                String detail = getString(known.description());
                ui.item(group, known.name(), detail, readable ? getString(R.string.commands_read) : "#" + command.getValue(),
                        readable ? () -> readWatchCommand(known.name(), detail) : null);
            }
            if (group != null) ui.full(content, group);
        }
        ui.gap(content, 12);
        ui.full(content, ui.text(getString(R.string.commands_sources), 12, PulseUi.DIM, false));
    }

    private void readWatchCommand(String command, String detail) {
        WatchService service = WatchService.active();
        LinearLayout body = settingsUi.sheetHeader(command, detail);
        TextView reply = ui.mono(getString(R.string.commands_reading), 13, PulseUi.INK, false);
        reply.setTextIsSelectable(true);
        reply.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.full(body, reply);
        ui.gap(body, 16);
        android.app.Dialog sheet = ui.sheet(body);
        ui.full(body, ui.secondary(getString(R.string.close), sheet::dismiss));
        sheet.show();
        if (service == null || !service.readWatch(command, text -> runOnUiThread(() ->
                reply.setText(text == null ? getString(R.string.commands_no_reply) : text)))) {
            reply.setText(getString(R.string.commands_not_connected));
        }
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
        TextView flag = ui.kicker(Text.get(R.string.attention), PulseUi.RED);
        flag.setCompoundDrawablesRelativeWithIntrinsicBounds(ui.led(PulseUi.Led.FAULT, 7), null, null, null);
        flag.setCompoundDrawablePadding(ui.dp(8));
        ui.full(card, flag);
        ui.gap(card, 10);
        ui.full(card, ui.text(Text.get(R.string.the_official_kronaby_app_is), 16, PulseUi.INK, true));
        ui.gap(card, 4);
        ui.full(card, ui.text(Text.get(R.string.official_app_detail), 14, PulseUi.DIM, false));
        ui.gap(card, 12);
        ui.full(card, ui.secondary(Text.get(R.string.open_the_official_app_s), () -> startActivity(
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
            settingsWatchName.setText(service == null ? store.preferences.getString("watch_name", Text.get(R.string.your_watch)) : service.watchName());
            settingsConnection.setText(connected ? Text.get(R.string.status_connected) + cellPhrase()
                    : connecting ? Text.get(R.string.connecting_bluetooth) : Text.get(R.string.status_disconnected));
        }
        if (status != null) {
            boolean fault = service != null && !connected && !connecting && service.status.id() != WatchLink.DISCONNECTED;
            setMeasuredText(status, Text.get(connected ? R.string.status_connected : connecting ? R.string.status_connecting
                    : fault ? R.string.no_connection : R.string.status_disconnected));
            status.setContentDescription(Text.get(R.string.watch_status_description, status.getText().toString().toLowerCase(Text.locale())));
            PulseUi.Led led = connected ? PulseUi.Led.ON : connecting ? PulseUi.Led.BLINK : fault ? PulseUi.Led.FAULT : PulseUi.Led.OFF;
            status.setCompoundDrawablesRelativeWithIntrinsicBounds(ui.led(led, 8), null, null, null);
        }
        if (heroName != null) {
            String address = selectedWatchAddress();
            String model = address.isEmpty() ? null : store.preferences.getString("watch_model_" + address, null);
            // The family the model reference names («Kronaby Nord»); otherwise the name the watch advertises.
            String family = WatchModels.name(model);
            String name = family != null ? family
                    : service != null ? service.watchName() : store.preferences.getString("watch_name", Text.get(R.string.brand_name));
            heroName.setTypeface(PulseUi.dotTypeface(name));
            heroName.setText(name);
            heroModel.setText(model == null ? "" : Text.get(R.string.watch_model, Text.bidi(model)));
            heroModel.setContentDescription(model == null ? null : Text.get(R.string.watch_model_description, Text.bidi(model)));
            heroModel.setVisibility(model == null ? View.GONE : View.VISIBLE);
            if (watchView != null) watchView.setDial(WatchModels.dial(model));
            // With the model below, the name keeps less space under it.
            heroName.setPadding(0, ui.dp(10), 0, ui.dp(model == null ? 16 : 4));
        }
        if (batteryMeter != null) {
            // The watch reports its cell once per connection; the last report stays after the link drops.
            WatchBattery.Reading cell = watchBattery();
            boolean low = cell != null && cell.state().needsChange();
            batteryMeter.setLevel(cell == null ? -1 : cell.state().level);
            setMeasuredText(batteryValue, cell == null ? connected ? Text.get(R.string.not_read) : "—" : cell.state().label());
            batteryValue.setTextColor(low ? PulseUi.RED : PulseUi.INK);
            ((View) batteryValue.getParent()).setContentDescription(cell == null ? Text.get(R.string.cell_unread)
                    : Text.get(low ? R.string.cell_description_low : R.string.cell_description,
                            cell.state().label().toLowerCase(Text.locale()), readingAge(cell.at())));
            linkMeter.setLevel(connected ? 100 : connecting ? 50 : 0);
            setMeasuredText(linkValue, Text.get(connected ? R.string.ble_active
                    : connecting ? R.string.connecting : R.string.status_disconnected));
            ((View) linkValue.getParent()).setContentDescription(Text.get(R.string.bluetooth_link_description, linkValue.getText()));
        }
        if (batteryChip != null) {
            // Today's steps, against the daily goal.
            String address = selectedWatchAddress();
            Integer today = address.isEmpty() ? null : stepHistory.steps(address, java.time.LocalDate.now());
            int goal = address.isEmpty() ? 0 : stepHistory.goal(address);
            setMeasuredText(batteryChip, today == null ? "—" : thousands(today));
            if (stepsMeter != null) stepsMeter.setLevel(today == null || goal <= 0 ? -1 : (int) Math.min(100, today * 100L / goal));
            ((View) batteryChip.getParent()).setContentDescription(today == null ? Text.get(R.string.steps_today_unread)
                    : goal > 0 ? Text.plural(R.plurals.steps_today_of_goal, today, thousands(today), thousands(goal))
                            : Text.plural(R.plurals.steps_today_count, today, thousands(today)));
        }
        if (connect != null) {
            connect.setText(service == null ? Text.get(R.string.connect_watch) : connected || connecting ? Text.get(R.string.disconnect) : Text.get(R.string.try_again_short));
            connect.setVisibility(tab == 0 && connected ? View.GONE : View.VISIBLE);
        }
        if (forgetPairing != null) {
            boolean stale = service != null && !connected && !connecting && service.status.id() == WatchLink.STALE_BOND;
            forgetPairing.setVisibility(stale ? View.VISIBLE : View.GONE);
        }
        if (battery != null) {
            if (tab == 0) {
                // The brand already names the watch; this line only carries what changes.
                // The chip carries connection and battery; this line only explains a failed link.
                String line = service == null || connected || connecting || service.status.id() == WatchLink.DISCONNECTED ? "" : service.status.text();
                // A failed link is the one hero signal in red; everything else on the hero stays ink.
                battery.setText(line);
                battery.setVisibility(line.isEmpty() ? View.GONE : View.VISIBLE);
            } else {
                battery.setText(service == null ? Text.get(R.string.no_watch_connected) : service.watchName() + "\n" + service.status.text()
                        + (connected ? cellPhrase() : ""));
            }
        }
        if (events != null) events.setText(service == null ? Text.get(R.string.connect_watch_first)
                : connected ? (!service.hasGesture() ? Text.get(R.string.press_a_button) : service.lastEvent()) : service.status.text());
        if (result != null) {
            String action = service == null ? "" : service.lastAction;
            result.setText(action);
            result.setVisibility(action.isEmpty() ? View.GONE : View.VISIBLE);
        }
        // toggleTest ignores a state the service already has, so syncing the switch here sends nothing back.
        if (test != null && service != null && test.isChecked() != service.testMode) test.setChecked(service.testMode);
        if (watchView != null && tab == 0) {
            WatchBattery.Reading cell = watchBattery();
            watchView.setLevel(cell == null ? -1 : cell.state().level);
            watchView.setContentDescription(cell == null ? Text.get(R.string.watch_view_description)
                    : Text.get(R.string.watch_view_description_cell, cell.state().label().toLowerCase(Text.locale())));
        }
        if (watchView != null && service != null && service.lastButtonAt > flashedAt) {
            flashedAt = service.lastButtonAt;
            if (android.os.SystemClock.uptimeMillis() - flashedAt < 2000) watchView.flash(service.lastButton);
        }
    }

    private boolean connecting(WatchService service) {
        return service != null && (service.status.id() == WatchLink.CONNECTING
                || service.status.id() == WatchLink.DISCOVERING || service.status.id() == WatchLink.PAIRING);
    }

    /** The Buttons tab's test switch: shows presses without running their actions, only while connected. */
    private void toggleTest(boolean on) {
        WatchService service = WatchService.active();
        if (service != null && service.ready()) {
            if (service.testMode != on) service.testMode(on);
            return;
        }
        if (!on) return;
        toast(Text.get(R.string.connect_watch_first));
        if (test != null) test.setChecked(false);
    }

    /** Leaves test mode, so actions run again once the presses are no longer on screen. */
    private void endTestMode() {
        WatchService service = WatchService.active();
        if (service != null && service.testMode) service.testMode(false);
    }

    private void save() {
        store.save();
        if (WatchService.active() != null) WatchService.active().settingsChanged();
        GesturesWidget.refresh(this);
    }

    private void newProfile() {
        editName(Text.get(R.string.new_profile), "", name -> {
            editing = new Profiles.Profile(name);
            store.profiles.add(editing);
            save();
            tab = 1;
            render();
        });
    }

    private void newPadel() {
        new AlertDialog.Builder(this).setTitle(Text.get(R.string.command_number_on_the_scorer))
                .setItems(new String[]{Text.get(R.string.padel_command_n, 1), Text.get(R.string.padel_command_n, 2), Text.get(R.string.padel_command_n, 3), Text.get(R.string.padel_command_n, 4)}, (dialog, which) -> {
                    editing = Profiles.padel(which + 1);
                    store.profiles.add(editing);
                    store.currentId = editing.id;
                    save();
                    tab = 1;
                    render();
                }).setNegativeButton(Text.get(R.string.cancel), null).show();
    }

    private void editName(String title, String value, Consumer<String> apply) {
        LinearLayout form = form();
        EditText input = field(form, Text.get(R.string.profile_name), value, InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle(title).setView(form).setNegativeButton(Text.get(R.string.cancel), null).setPositiveButton(Text.get(R.string.save), null).create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = input.getText().toString().strip();
            if (name.isEmpty() || name.length() > 60) { input.setError(Text.get(R.string.enter_a_name_of_1)); return; }
            dialog.dismiss();
            apply.accept(name);
        }));
        dialog.show();
    }

    /**
     * «Connect watch» with no connection; «Disconnect» while linked or linking; «Try again» while waiting for the
     * watch or after a drop, which tries the same watch again now. It never forgets the watch: only «Disconnect» and
     * «Choose another watch» stop the automatic reconnection.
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
            if (!ok) toast(Text.get(R.string.without_contacts_access_the_app));
            if (contactsGranted != null) contactsGranted.run();
            contactsGranted = null;
            if (ok && WatchService.active() != null) WatchService.active().settingsChanged();
            return;
        }
        if (code == 51) {
            if (HealthExport.allowed(this)) exportHealth(); else toast(Text.get(R.string.no_health_connect_permission_to));
            return;
        }
        if (code == 41 && WatchService.active() != null) WatchService.active().remoteDials().reload();
        if (code != BLUETOOTH_REQUEST) return;
        if (results.length == 2 && results[0] == PackageManager.PERMISSION_GRANTED && results[1] == PackageManager.PERMISSION_GRANTED) chooseWatch();
        else toast(Text.get(R.string.the_app_needs_nearby_devices));
    }

    @SuppressLint("MissingPermission")
    private void chooseWatch() {
        stopDiscovery();
        LinearLayout form = settingsUi.sheetHeader(Text.get(R.string.choose_watch), null);
        TextView progress = ui.text(Text.get(R.string.searching), 14, MUTED, false);
        progress.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        ui.full(form, progress);
        LinearLayout listing = ui.column();
        ui.full(form, listing);
        android.app.Dialog chooser = ui.sheet(form);
        chooser.setOnDismissListener(ignored -> stopDiscovery());
        discovery = new WatchDiscovery(this, (devices, message) -> {
            if (!chooser.isShowing()) return;
            progress.setText(message + (devices.isEmpty() ? "\n" + Text.get(R.string.scan_keep_near) : ""));
            listing.removeAllViews();
            for (WatchDiscovery.Device item : devices) {
                addBinding(listing, item.name(), item.bonded() ? Text.get(R.string.paired) : Text.get(R.string.found_over_bluetooth), () -> {
                    chooser.dismiss();
                    String address = item.device().getAddress();
                    store.preferences.edit().putString("watch_address", address).putString("watch_name", item.name()).apply();
                    beginConnection(address, item.device(), item.name());
                });
            }
        });
        String previousAddress = store.preferences.getString("watch_address", "");
        if (!previousAddress.isEmpty()) ui.full(form, ui.primary(Text.get(R.string.reconnect_to_the_last_watch), () -> {
            chooser.dismiss();
            beginConnection(previousAddress, null, store.preferences.getString("watch_name", Text.get(R.string.brand_name)));
        }));
        ui.gap(form, 10);
        ui.full(form, ui.secondary(Text.get(R.string.help_with_pairing), () -> {
            chooser.dismiss();
            pairingHelp();
        }));
        ui.gap(form, 10);
        ui.full(form, ui.secondary(Text.get(R.string.cancel), chooser::dismiss));
        chooser.show();
        try { discovery.start(); }
        catch (IllegalStateException | SecurityException error) { progress.setText(Text.get(R.string.could_not_start_the_bluetooth)); }
    }

    private void beginConnection(String address, BluetoothDevice device, String name) {
        store.preferences.edit().putBoolean(ReconnectReceiver.AUTO, true).apply();
        try { WatchService.start(this, address, device, name, true); }
        catch (IllegalStateException | SecurityException error) { toast(Text.get(R.string.could_not_start_the_connection)); return; }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 32);
        }
    }

    private void stopDiscovery() { if (discovery != null) { discovery.close(); discovery = null; } }

    private void withWatch(java.util.function.Predicate<WatchExtras> operation) {
        WatchService service = WatchService.active();
        if (service == null || !service.ready()) { toast(Text.get(R.string.connect_watch_first)); return; }
        toast(operation.test(service.extras()) ? Text.get(R.string.command_sent_to_the_watch) : Text.get(R.string.command_unavailable_on_this_watch));
    }

    private void syncTime() { withWatch(WatchExtras::syncTime); }

    private void pairingHelp() {
        LinearLayout body = settingsUi.sheetHeader(Text.get(R.string.pairing_help_title), Text.get(R.string.pairing_help));
        android.app.Dialog sheet = ui.sheet(body);
        ui.full(body, ui.secondary(Text.get(R.string.open_bluetooth), () -> {
            sheet.dismiss();
            startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
        }));
        sheet.show();
    }

    private void calibrate() {
        LinearLayout body = settingsUi.sheetHeader(Text.get(R.string.calibrate_hands),
                Text.get(R.string.align_each_hand_with_12));
        TextView progress = ui.text("", 14, PulseUi.SLATE, false);
        progress.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        progress.setVisibility(View.GONE);
        ui.full(body, progress);
        android.app.Dialog sheet = ui.sheet(body);
        TextView start = ui.primary(Text.get(R.string.start), () -> {
            WatchService service = WatchService.active();
            if (service == null || !service.ready()) {
                progress.setVisibility(View.VISIBLE);
                progress.setText(Text.get(R.string.connect_watch_first));
                return;
            }
            WatchExtras extras = service.extras();
            progress.setVisibility(View.VISIBLE);
            progress.setText(Text.get(R.string.preparing_the_watch));
            if (!extras.beginCalibration(success -> {
                if (!sheet.isShowing() || isFinishing() || isDestroyed()) {
                    if (success) extras.endCalibration();
                    return;
                }
                if (success) {
                    sheet.dismiss();
                    new HandCalibration(settingsUi, extras, WatchModels.faceHours(watchDial(),
                            WatchSettings.readFaces(store.preferences.getString("dial_faces", null)))).show();
                } else {
                    progress.setText(Text.get(R.string.dials_not_confirmed));
                    sheet.findViewById(android.R.id.button1).setEnabled(true);
                }
            })) {
                progress.setText(Text.get(R.string.calibration_unavailable_now_end_the));
            } else {
                sheet.findViewById(android.R.id.button1).setEnabled(false);
            }
        });
        start.setId(android.R.id.button1);
        ui.gap(body, 8);
        ui.full(body, start);
        ui.gap(body, 8);
        ui.full(body, ui.secondary(Text.get(R.string.cancel), sheet::dismiss));
        sheet.show();
    }

    private boolean sendDialAction(java.util.function.Predicate<WatchExtras> action, TextView feedback) {
        WatchService service = WatchService.active();
        if (service != null && service.ready() && action.test(service.extras())) return true;
        feedback.setText(service == null || !service.ready() ? Text.get(R.string.connect_watch_first)
                : Text.get(R.string.the_watch_is_busy_or));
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
        settingsUi.edit(Text.get(R.string.show_value), Text.get(R.string.the_value_shows_on_the), Text.get(R.string.show), body -> {
            EditText input = settingsField(body, Text.get(R.string.value_from_0_to_100), "50");
            TextView feedback = dialFeedback(body);
            return () -> {
                int value = settingsNumber(input, 0, 100);
                return value >= 0 && sendDialAction(extra -> extra.showValue(value, 0, 100, 8), feedback);
            };
        });
    }

    private void dialTimer() {
        settingsUi.edit(Text.get(R.string.channel_timer), Text.get(R.string.the_count_starts_at_12), Text.get(R.string.start), body -> {
            EditText duration = settingsField(body, Text.get(R.string.duration_in_seconds), "60");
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
        return alarms.isEmpty() ? Text.get(R.string.alarms_summary_empty) : Text.get(R.string.alarms_summary, on, alarms.size());
    }

    private void alarms() {
        List<WatchSettings.Alarm> alarms = WatchSettings.readAlarms(store.preferences.getString("alarms", "[]"));
        // A list to manage is a sheet, not a dialog: rows to edit, one way to add, one action to send.
        LinearLayout body = settingsUi.sheetHeader(Text.get(R.string.alarms_title),
                Text.get(R.string.sending_replaces_the_watch_s));
        android.app.Dialog sheet = ui.sheet(body);
        sheet.setOnDismissListener(ignored -> render());
        LinearLayout list = ui.group();
        for (int i = 0; i < alarms.size(); i++) {
            int index = i;
            WatchSettings.Alarm alarm = alarms.get(i);
            ui.item(list, alarm.time(), alarm.daysText(), alarm.enabled() ? null : Text.get(R.string.off), () -> { sheet.dismiss(); editAlarm(alarms, index); });
        }
        if (alarms.size() < WatchSettings.MAX_ALARMS) {
            ui.item(list, Text.get(R.string.add_alarm), alarms.isEmpty() ? Text.get(R.string.you_have_no_alarms_yet) : null, null, () -> { sheet.dismiss(); editAlarm(alarms, -1); });
        }
        ui.full(body, list);
        ui.gap(body, 16);
        Runnable send = () -> {
            WatchService service = WatchService.active();
            if (service == null || !service.ready()) { toast(Text.get(R.string.connect_watch_first)); return; }
            if (!service.writeAlarms(alarms, ok -> toast(ok ? Text.get(R.string.alarms_saved_on_the_watch) : Text.get(R.string.the_watch_did_not_confirm_2)))) {
                toast(Text.get(R.string.alarms_unavailable_on_this_watch));
            }
        };
        ui.full(body, ui.primary(Text.get(R.string.send_to_watch), () -> {
            // With nothing switched on, sending replaces the watch's list with an empty one: say so first.
            if (alarms.stream().noneMatch(WatchSettings.Alarm::enabled)) {
                new AlertDialog.Builder(this).setTitle(Text.get(R.string.delete_the_watch_s_alarms))
                        .setMessage(alarms.isEmpty() ? Text.get(R.string.you_have_no_alarms_sending)
                                : Text.get(R.string.no_alarm_is_on_sending))
                        .setNegativeButton(Text.get(R.string.cancel), null)
                        .setPositiveButton(Text.get(R.string.delete), (d, w) -> send.run()).show();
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
        sheet[0] = settingsUi.edit(alarm == null ? Text.get(R.string.new_alarm) : Text.get(R.string.edit_alarm), null, Text.get(R.string.save), body -> {
            LinearLayout group = ui.group();
            timeRow(group, Text.get(R.string.alarm_time), time, false);
            ui.toggle(group, Text.get(R.string.on_label), Text.get(R.string.only_alarms_that_are_on), on[0], value -> on[0] = value);
            ui.full(body, group);
            ui.section(body, Text.get(R.string.days));
            LinearLayout days = ui.column();
            Runnable[] redraw = new Runnable[1];
            redraw[0] = () -> {
                days.removeAllViews();
                LinearLayout week = ui.row();
                for (int day = 0; day < 7; day++) {
                    int bit = WatchSettings.dayBit(day);
                    boolean chosen = (mask[0] & bit) != 0;
                    TextView letter = ui.chip(WatchSettings.dayName(day).substring(0, 1), chosen, () -> {
                        mask[0] ^= bit;
                        redraw[0].run();
                    });
                    letter.setPadding(0, 0, 0, 0);
                    letter.setMinHeight(ui.dp(48));
                    letter.setContentDescription(WatchSettings.dayName(day) + (chosen ? ", " + Text.get(R.string.chosen) : ""));
                    ui.weight(week, letter);
                    if (day < 6) ui.space(week, 6);
                }
                ui.full(days, week);
                ui.gap(days, 10);
                LinearLayout presets = ui.row();
                int[] masks = {WatchSettings.WORKDAYS, WatchSettings.WEEKEND, WatchSettings.ALL_DAYS};
                String[] names = {Text.get(R.string.days_workdays), Text.get(R.string.days_weekend), Text.get(R.string.days_all_short)};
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
                ui.full(body, ui.button(Text.get(R.string.remove_alarm), PulseUi.ALERT, PulseUi.SURFACE, () -> {
                    alarms.remove(index);
                    saveAlarms(alarms);
                    sheet[0].dismiss();
                }));
                ui.gap(body, 12);
            }
            return () -> {
                if (mask[0] == 0) { ui.snack(body, Text.get(R.string.choose_at_least_one_day)); return false; }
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
        settingsUi.edit(Text.get(R.string.get_moving),
                Text.get(R.string.the_watch_vibrates_after_an), Text.get(R.string.send_to_watch), body -> {
            LinearLayout group = ui.group();
            List<View> hours = new ArrayList<>();
            ui.toggle(group, Text.get(R.string.reminder_on), null, on[0], value -> {
                on[0] = value;
                for (View row : hours) dim(row, !value);
            });
            hours.add(timeRow(group, Text.get(R.string.time_from), from, true));
            hours.add(timeRow(group, Text.get(R.string.time_until_2), to, true));
            for (View row : hours) dim(row, !on[0]);
            ui.full(body, group);
            return () -> {
                if (on[0] && from[0] >= to[0]) { ui.snack(body, Text.get(R.string.the_end_time_has_to)); return false; }
                WatchService service = WatchService.active();
                if (service == null || !service.ready()) { ui.snack(body, Text.get(R.string.connect_watch_first)); return false; }
                boolean enabled = on[0];
                int start = from[0] / 60;
                int end = to[0] / 60;
                if (!service.extras().setGetMoving(enabled, start, end, ok -> {
                    if (ok) store.preferences.edit().putBoolean("moving_on", enabled).putInt("moving_start", start).putInt("moving_end", end).apply();
                    toast(ok ? Text.get(R.string.reminder_saved_on_the_watch) : Text.get(R.string.the_watch_did_not_confirm_3));
                    if (!isFinishing()) render();
                })) { ui.snack(body, Text.get(R.string.reminder_unavailable_on_this_watch)); return false; }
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
        settingsUi.edit(Text.get(R.string.quiet_hours), Text.get(R.string.quiet_sheet_detail), Text.get(R.string.save_short), body -> {
            LinearLayout group = ui.group();
            List<View> dimmed = new ArrayList<>();
            ui.toggle(group, Text.get(R.string.quiet_hours_on), null, on[0], value -> {
                on[0] = value;
                for (View row : dimmed) dim(row, !value);
            });
            dimmed.add(timeRow(group, Text.get(R.string.tab_home), from, false));
            dimmed.add(timeRow(group, Text.get(R.string.time_end), to, false));
            ui.full(body, group);

            ui.section(body, Text.get(R.string.exceptions));
            LinearLayout people = ui.group();
            android.widget.Switch[] star = new android.widget.Switch[1];
            star[0] = ui.toggle(people, Text.get(R.string.quiet_favorites), Text.get(R.string.starred_contacts_on_android), favorites[0], value -> {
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
                    LinearLayout row = ui.item(chosen, name, contact.name().isEmpty() ? null : number, Text.get(R.string.remove_contact), () -> {
                        contacts.remove(contact);
                        list[0].run();
                        ui.snack(body, Text.get(R.string.quiet_removed, name));
                    });
                    row.setContentDescription(Text.get(R.string.quiet_remove_description, name));
                }
            };
            list[0].run();
            dimmed.add(chosen);
            dimmed.add(ui.item(people, Text.get(R.string.add_contact), Text.get(R.string.pick_in_the_contacts_app), null, () -> {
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
                    ui.snack(body, Text.get(R.string.there_is_no_contacts_app));
                }
            }));
            ui.full(body, people);
            ui.gap(body, 8);
            TextView note = ui.text(Text.get(R.string.quiet_note), 13, PulseUi.SLATE, false);
            note.setPadding(ui.dp(4), 0, ui.dp(4), 0);
            ui.full(body, note);
            for (View row : dimmed) dim(row, !on[0]);
            return () -> {
                if (on[0] && from[0] == to[0]) { ui.snack(body, Text.get(R.string.choose_different_start_and_end)); return false; }
                QuietHours.Settings settings = new QuietHours.Settings(on[0], from[0], to[0], favorites[0], contacts);
                android.content.SharedPreferences.Editor editor = store.preferences.edit();
                QuietHours.write(editor, settings);
                editor.apply();
                WatchService service = WatchService.active();
                if (service != null) {
                    service.settingsChanged();
                    service.clearWatchQuietHours();
                }
                toast(settings.enabled() ? Text.get(R.string.quiet_saved, QuietHours.span(settings.start(), settings.end()))
                        : Text.get(R.string.quiet_off));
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
                // «Until 24:00» is the end of the day; the clock calls it 00:00.
                if (wholeHours && hour == 0 && title.equals(Text.get(R.string.time_until))) minutes[0] = 24 * 60;
                shown[0].setText(clock(minutes[0]));
                shown[0].getRootView().announceForAccessibility(title + " " + clock(minutes[0]));
            }, current / 60, current % 60, true);
            picker.setTitle(wholeHours ? Text.get(R.string.whole_hours, title) : title);
            picker.show();
        });
        shown[0] = (TextView) row.getChildAt(row.getChildCount() - 1);
        shown[0].setTextColor(PulseUi.ACCENT);
        shown[0].setTextSize(16);
        shown[0].setTypeface(PulseUi.MEDIUM);
        return row;
    }

    private static String clock(int minutes) {
        return Text.time(minutes);
    }

    /** Rows that do nothing while their switch is off look and act disabled. */
    private static void dim(View row, boolean off) {
        row.setAlpha(off ? 0.38f : 1f);
        row.setEnabled(!off);
        row.setClickable(!off);
    }

    private static String thousands(long value) {
        return java.text.NumberFormat.getIntegerInstance(Text.locale()).format(value);
    }

    private void exportHealth() {
        String watch = selectedWatchAddress();
        if (watch.isEmpty()) { toast(Text.get(R.string.connect_a_watch_first)); return; }
        if (!HealthExport.allowed(this)) {
            requestPermissions(new String[]{HealthExport.PERMISSION}, 51);
            return;
        }
        HealthExport.export(this, watch, stepHistory, this::toast);
    }

    private WatchBattery.Reading watchBattery() {
        return WatchBattery.read(store.preferences, selectedWatchAddress());
    }

    /** « · battery normal», for lines that already say the watch is linked; empty before the first reading. */
    private String cellPhrase() {
        WatchBattery.Reading cell = watchBattery();
        return cell == null ? "" : " · " + Text.get(R.string.cell_phrase, cell.state().label().toLowerCase(Text.locale()));
    }

    /** «just now», «5 minutes ago», «2 days ago». */
    static String readingAge(long at) {
        long minutes = Math.max(0, (System.currentTimeMillis() - at) / 60_000L);
        if (minutes < 1) return Text.get(R.string.just_now);
        if (minutes < 60) return Text.plural(R.plurals.minutes_ago, (int) minutes);
        long hours = minutes / 60;
        if (hours < 24) return Text.plural(R.plurals.hours_ago, (int) hours);
        return Text.plural(R.plurals.days_ago, (int) (hours / 24));
    }

    private String selectedWatchAddress() {
        return store.preferences.getString("watch_address", "");
    }

    /** The dial layout of the selected watch, from the model reference it reported. */
    private WatchModels.Dial watchDial() {
        return WatchModels.current(store.preferences);
    }

    /** What «Dials and hands» covers: the model's dials when it has sub-dials, otherwise what the page holds. */
    private String dialsSubtitle() {
        String summary = WatchModels.dialsSummary(watchDial());
        return summary != null ? summary : Text.get(R.string.content_time_and_calibration);
    }

    private void stepGoal() {
        String watch = selectedWatchAddress();
        if (watch.isEmpty()) { toast(Text.get(R.string.connect_watch_first)); return; }
        int goal = stepHistory.goal(watch);
        Integer today = stepHistory.steps(watch, java.time.LocalDate.now());
        String[] values = {"5000", "7000", "8000", "10000", "12000", "outro"};
        String[] labels = {thousands(5000), thousands(7000), thousands(8000), thousands(10000), thousands(12000), Text.get(R.string.other_value)};
        String[] choice = {java.util.Arrays.asList(values).contains(Integer.toString(goal)) ? Integer.toString(goal) : "outro"};
        settingsUi.edit(Text.get(R.string.step_goal),
                today == null ? Text.get(R.string.steps_per_day_counts_for)
                        : Text.get(R.string.steps_goal_today, thousands(today)), Text.get(R.string.save), body -> {
            EditText custom = new EditText(this);
            custom.setText(choice[0].equals("outro") ? Integer.toString(goal) : "");
            custom.setHint(Text.get(R.string.steps_range_hint));
            custom.setInputType(InputType.TYPE_CLASS_NUMBER);
            custom.setTextSize(16);
            custom.setTextColor(PulseUi.INK);
            custom.setHintTextColor(PulseUi.SLATE);
            custom.setMinHeight(ui.dp(52));
            custom.setPadding(ui.dp(16), ui.dp(10), ui.dp(16), ui.dp(10));
            custom.setBackground(ui.shape(PulseUi.SURFACE, 16, PulseUi.OUTLINE));
            custom.setContentDescription(Text.get(R.string.other_value_500_to_30));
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
                if (value < 500 || value > 30000) { ui.snack(body, Text.get(R.string.use_a_number_between_500)); return false; }
                stepHistory.setGoal(watch, value);
                refreshStatus();
                WatchService service = WatchService.active();
                if (service == null || !service.isConnectedTo(watch) || !service.sendWatchCommand("steps_target", value,
                        ok -> toast(ok ? Text.get(R.string.goal_updated_on_the_watch) : Text.get(R.string.goal_saved_in_the_app)))) {
                    toast(Text.get(R.string.goal_saved_in_the_app_2));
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
        TextView heading = ui.display(Text.get(R.string.padel_connect), 26, PulseUi.INK);
        heading.setAccessibilityHeading(true);
        ui.full(body, heading);
        ui.gap(body, 6);
        boolean installed = PadelLink.installed(this);
        ui.full(body, ui.text(installed ? Text.get(R.string.the_watch_becomes_one_of)
                : Text.get(R.string.marcador_padel_is_not_installed), 14, installed ? PulseUi.SLATE : PulseUi.ALERT, false));

        String[][] steps = {
                {Text.get(R.string.in_marcador_padel_open_defini),
                        Text.get(R.string.skip_the_gadgetbridge_steps_kronaby)},
                {Text.get(R.string.when_the_scorer_says_espera),
                        Text.get(R.string.you_can_also_press_the)},
                {Text.get(R.string.then_when_it_asks_for),
                        Text.get(R.string.choose_a_minha_equipa_and)},
                {Text.get(R.string.in_defini_es_resultado_no),
                        Text.get(R.string.that_is_how_kronaby_learns)}};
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

        ui.section(body, Text.get(R.string.send_to_the_scorer));
        LinearLayout send = ui.group();
        String[][] signals = {{"ponto", Text.get(R.string.padel_point_us), Text.get(R.string.like_the_top_button)}, {"adversario", Text.get(R.string.padel_point_them), Text.get(R.string.like_the_bottom_button)},
                {"desfazer", Text.get(R.string.undo), Text.get(R.string.like_the_long_press_at)}};
        for (String[] signal : signals) {
            ui.item(send, signal[1], signal[2], null, () -> {
                if (!PadelLink.send(this, signal[0], 1)) toast(Text.get(R.string.install_marcador_padel_first));
                else toast(Text.get(R.string.sent_value, signal[1]));
            });
        }
        ui.full(body, send);

        ui.section(body, Text.get(R.string.last_score_received));
        WatchService service = WatchService.active();
        PadelScore score = service == null ? null : service.lastPadelScore();
        LinearLayout status = ui.group();
        LinearLayout line = ui.column();
        line.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        ui.full(line, ui.text(score == null ? Text.get(R.string.none_yet_score_a_point) : score.summary(), 15,
                score == null ? PulseUi.SLATE : PulseUi.INK, false));
        ui.full(status, line);
        ui.full(body, status);
        ui.gap(body, 16);
        ui.full(body, ui.primary(Text.get(R.string.open_marcador_padel), () -> {
            Intent open = getPackageManager().getLaunchIntentForPackage(PadelLink.PACKAGE);
            if (open == null) { toast(Text.get(R.string.marcador_padel_is_not_installed_2)); return; }
            sheet.dismiss();
            startActivity(open);
        }));
        sheet.show();
    }

    private void testMarker() {
        WatchService service = WatchService.active();
        if (service != null && service.ready()) {
            service.perform(new Profiles.Action("padel", "resultado 1", Text.get(R.string.scorer)), 1, 1);
        }
        tools.run("http", "http://127.0.0.1:8080/resultado", 0, 1, message -> {
            if (!isFinishing() && message != null) new AlertDialog.Builder(this).setTitle(Text.get(R.string.kind_padel)).setMessage(message)
                    .setPositiveButton(Text.get(R.string.close), null).show();
        });
    }

    private void vibrationTest() {
        LinearLayout body = ui.column();
        TextView heading = ui.display(Text.get(R.string.vibrations), 26, PulseUi.INK);
        heading.setAccessibilityHeading(true);
        ui.full(body, heading);
        ui.gap(body, 4);
        ui.full(body, ui.text(Text.get(R.string.try_them_here_to_use), 14, PulseUi.SLATE, false));
        ui.gap(body, 14);
        ui.full(body, new VibrationPicker(ui, store.preferences.getString("last_pattern", "s:2:n:n"),
                spec -> store.preferences.edit().putString("last_pattern", spec).apply()).view());
        ui.sheet(body).show();
    }

    private void pointHands() {
        settingsUi.edit(Text.get(R.string.kind_hands), Text.get(R.string.positions_go_from_0_to), Text.get(R.string.point), body -> {
            EditText hour = settingsField(body, Text.get(R.string.hour_hand), "15");
            EditText minute = settingsField(body, Text.get(R.string.minute_hand), "45");
            EditText seconds = settingsField(body, Text.get(R.string.duration_in_seconds), "10");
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
        title(Text.get(R.string.automation), null);
        ui.section(content, Text.get(R.string.access));
        LinearLayout access = ui.group();
        ui.toggle(access, Text.get(R.string.accept_commands), Text.get(R.string.lets_other_apps_control_kronaby),
                store.preferences.getBoolean("automation_on", false),
                enabled -> store.preferences.edit().putBoolean("automation_on", enabled).apply());
        ui.full(content, access);

        String current = store.preferences.getString("automation_token", "");
        if (current.isEmpty()) {
            current = newToken();
            store.preferences.edit().putString("automation_token", current).apply();
        }
        String token = current;
        ui.section(content, Text.get(R.string.access_token));
        LinearLayout key = ui.card(PulseUi.SURFACE);
        TextView tokenView = ui.text(token, 15, INK, true);
        tokenView.setTextIsSelectable(true);
        ui.full(key, tokenView);
        ui.gap(key, 8);
        settingsUi.buttons(key, Text.get(R.string.new_token), () -> settingsUi.edit(Text.get(R.string.generate_a_new_token),
                Text.get(R.string.existing_automations_stop_working_until), Text.get(R.string.generate), body -> () -> {
                    store.preferences.edit().putString("automation_token", newToken()).apply();
                    render();
                    return true;
                }), Text.get(R.string.copy_token), () -> {
                    android.content.ClipboardManager clipboard = getSystemService(android.content.ClipboardManager.class);
                    android.content.ClipData clip = android.content.ClipData.newPlainText(Text.get(R.string.kronaby_token), token);
                    android.os.PersistableBundle metadata = new android.os.PersistableBundle();
                    metadata.putBoolean("android.content.extra.IS_SENSITIVE", true);
                    clip.getDescription().setExtras(metadata);
                    clipboard.setPrimaryClip(clip);
                    if (Build.VERSION.SDK_INT < 33) toast(Text.get(R.string.token_copied));
                });
        ui.full(content, key);

        ui.section(content, Text.get(R.string.commands));
        LinearLayout commands = ui.group();
        ui.item(commands, Text.get(R.string.setup_for_tasker_and_macrodroid), Text.get(R.string.package_android_actions_and_parameters), null, this::automationHelp);
        ui.full(content, commands);
    }

    private void automationHelp() {
        LinearLayout body = settingsUi.sheetHeader(Text.get(R.string.set_up_automations),
                Text.get(R.string.automation_help_detail, getPackageName()));
        TextView commands = ui.text(AutomationReceiver.VIBRATE + "\n" + Text.get(R.string.automation_help_vibrate) + "\n\n"
                + AutomationReceiver.SHOW + "\nhour, minute (0–59), seconds\n\n"
                + AutomationReceiver.PROFILE + "\n" + Text.get(R.string.automation_help_profile) + "\n\n"
                + (PadelFeature.enabled(store.preferences) ? AutomationReceiver.PADEL + "\ncommand, slot\n\n" : "")
                + AutomationReceiver.TOOL + "\ntype (stopwatch, timer, dice, tally, watch_battery), value\n\n"
                + Text.get(R.string.automation_help_tasker),
                14, PulseUi.INK, false);
        commands.setTextIsSelectable(true);
        ui.full(body, commands);
        ui.gap(body, 12);
        android.app.Dialog sheet = ui.sheet(body);
        ui.full(body, ui.secondary(Text.get(R.string.close), sheet::dismiss));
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
        input.setError(Text.get(R.string.number_between, min, max));
        return -1;
    }

    private int integer(EditText input, int min, int max) {
        String text = input.getText().toString().strip();
        try {
            int parsed = Integer.parseInt(text);
            if (parsed >= min && parsed <= max) return parsed;
        } catch (NumberFormatException ignored) { }
        toast(Text.get(R.string.number_between, min, max));
        return -1;
    }

    private int minutes(EditText input) {
        String text = input.getText().toString().strip();
        if (text.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) return Integer.parseInt(text.substring(0, 2)) * 60 + Integer.parseInt(text.substring(3));
        toast(Text.get(R.string.use_hh_mm_for_example));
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
