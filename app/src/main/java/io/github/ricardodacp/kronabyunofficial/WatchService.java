package io.github.ricardodacp.kronabyunofficial;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.util.Log;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

public final class WatchService extends Service implements WatchLink.Listener {
    private static final String CHANNEL = "watch_connection";
    private static final String TAG = "ChronabyService";
    private static final String STOP = "io.github.ricardodacp.kronabyunofficial.STOP";
    private static final String CANCEL_TIMER = "io.github.ricardodacp.kronabyunofficial.CANCEL_TIMER";
    /** A channel of its own, so the connection notice can be hidden while the timer still shows. */
    // Channel ids are kept from the first versions: a new id would drop the person's settings for the channel.
    private static final String TIMER_CHANNEL = "temporizador";
    private static final String BATTERY_CHANNEL = "pilha_relogio";
    private static final int BATTERY_NOTIFICATION = 64;
    private static final int TIMER_NOTIFICATION = 62;
    /** Loud, like an alarm: the watch stayed behind. */
    private static final String LEFT_BEHIND_CHANNEL = "relogio_esquecido";
    private static final int LEFT_BEHIND_NOTIFICATION = 65;
    /** Loud too: the timer ended and the watch was not there to vibrate. */
    private static final String TIMER_MISSED_CHANNEL = "timer_missed";
    private static final int TIMER_MISSED_NOTIFICATION = 66;
    private static final long LEFT_BEHIND_MS = 120_000L;
    /** After the phone's alarm was stopped on the phone, the watch's copy gets its vibration back at the latest then. */
    private static final long ALARM_MUTE_MS = 150_000L;
    private static final long FIND_WATCH_MS = 120_000L;
    /** A ringing call buzzes again this often (at least), for at most this long or this many times. */
    private static final long CALL_REPEAT_MS = 3_000L;
    private static final long CALL_REPEAT_FOR_MS = 90_000L;
    private static final int CALL_REPEAT_TIMES = 30;
    private static final List<Runnable> observers = new ArrayList<>();
    private static WatchService active;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Profiles.GestureDispatch gestures = new Profiles.GestureDispatch();
    private WatchLink link;
    private WatchExtras extras;
    private WatchActivity activity;
    private StepHistory steps;
    private CrownPadel crown;
    private WatchTools tools;
    private RemoteDials remoteDials;
    private ActionRunner runner;
    private ProfileStore store;
    private List<AlertRules.Alert> alerts = List.of();
    private QuietHours.Settings quiet = QuietHours.Settings.OFF;
    private volatile List<String> favorites = List.of();
    private android.database.ContentObserver contactsObserver;
    private String address;
    private BluetoothDevice discovered;
    private String name;
    private final ReconnectPolicy reconnects = new ReconnectPolicy();
    private boolean closing;
    private boolean disconnectFinished;
    private final Runnable disconnectTimeout = this::finishDisconnect;
    private final Runnable callRepeat = this::repeatCall;
    /** The ringing call the watch buzzes for, while it rings; null otherwise. */
    private PhoneNotifications.Packet ringingCall;
    private AlertRules.Alert ringingCallAlert;
    private long ringingCallSince;
    private int ringingCallBuzzes;
    private final Runnable reconnect = () -> {
        if (closing || address == null || ready()) return;
        if (reconnects.waitInBackground()) link.connectInBackground(address, discovered);
        else connectSelected(false);
    };
    boolean testMode;
    Text.Message status = new Text.Message(R.string.svc_preparing);
    private int lastGesture = -1;
    private java.util.Locale messageLocale;

    String lastEvent() {
        return lastGesture < 0 ? Text.get(R.string.svc_no_gesture)
                : Text.get(R.string.labeled_detail, Profiles.buttonName(lastButton), Profiles.gestureName(lastGesture));
    }

    boolean hasGesture() { return lastGesture >= 0; }
    String lastAction = "";
    int lastButton = -1;
    long lastButtonAt;
    /** The watch's own alert slots as last read, or null. */
    private int[] alertSlots;
    private boolean outOfRangeCapable;
    private boolean watchAlarmRinging;
    private boolean alarmMuted;
    private final Runnable unmuteAlarm = () -> setAlarmMuted(false);
    private boolean linked;
    private PowerManager.WakeLock leftBehindWake;
    private final Runnable leftBehind = this::leftBehindAlarm;
    private boolean findingWatch;
    private long ignoreButtonsUntil;
    private final Runnable findPulse = this::findPulse;
    private final Runnable findTimeout = this::stopFindingWatch;
    private long morseUntil;
    /** A followed notification and the alert it plays again. */
    private record Unread(PhoneNotifications.Packet packet, AlertRules.Alert alert) { }
    private final UnreadReminders<Unread> unread = new UnreadReminders<>();
    private boolean phoneBatteryWarned;
    private String ringingNumber;
    private long lastStepRiseAt;
    private int lastStepCount = -1;

    static WatchService active() { return active; }
    static void observe(Runnable listener) { observers.add(listener); }
    static void removeObserver(Runnable listener) { observers.remove(listener); }
    static void notifyObservers() { for (Runnable listener : new ArrayList<>(observers)) listener.run(); }

    /** {@code mayPair}: the person asked to connect, so Android may be asked to pair; automatic starts never pair. */
    static void start(Context context, String address, BluetoothDevice device, String name, boolean mayPair) {
        Intent request = new Intent(context, WatchService.class).putExtra("address", address).putExtra("name", name)
                .putExtra("device", device).putExtra("pair", mayPair);
        context.startForegroundService(request);
    }

    /**
     * The last watch, to connect again without the person asking: null after «Desligar», with no saved watch
     * or without Bluetooth permission. Automatic starts never pair.
     */
    static Intent resumeRequest(Context context) {
        SharedPreferences preferences = context.getSharedPreferences("pulso", Context.MODE_PRIVATE);
        String address = preferences.getString("watch_address", "");
        if (!preferences.getBoolean(ReconnectReceiver.AUTO, true) || address.isEmpty()
                || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
            return null;
        }
        return new Intent(context, WatchService.class).putExtra("address", address)
                .putExtra("name", preferences.getString("watch_name", "Kronaby")).putExtra("pair", false);
    }

    /**
     * Connects again to the last watch when the service is not running: Android ends the process for a backup,
     * an update, a restart or low memory. Returns false when there is nothing to resume or Android refuses.
     */
    static boolean resume(Context context) {
        if (active != null) return false;
        Intent request = resumeRequest(context);
        if (request == null) return false;
        try {
            context.startForegroundService(request);
            return true;
        } catch (IllegalStateException | SecurityException refused) {
            Log.i(TAG, "Android did not let the app reconnect in the background.");
            return false;
        }
    }

    @Override protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(AppLanguage.wrap(base));
    }

    @Override public void onCreate() {
        super.onCreate();
        messageLocale = Text.locale();
        store = new ProfileStore(this);
        runner = new ActionRunner(this);
        link = new WatchLink(this, this);
        extras = new WatchExtras(this, link);
        steps = new StepHistory(this);
        activity = new WatchActivity(link, steps, WatchService::notifyObservers);
        crown = new CrownPadel(link, store.preferences);
        remoteDials = new RemoteDials(this, store.preferences, link, extras);
        extras.setRemoteAngles(remoteDials::currentAngles);
        tools = new WatchTools(extras, store.preferences,
                getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Chronaby:timer"));
        localizeNotificationChannels();
        leftBehindWake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Chronaby:left_behind");
        leftBehindWake.setReferenceCounted(false);
        tools.setTimerListener(new WatchTools.TimerListener() {
            @Override public void started(int seconds) {
                getSystemService(NotificationManager.class).cancel(TIMER_MISSED_NOTIFICATION);
                showTimer(seconds);
            }
            @Override public void stopped() { getSystemService(NotificationManager.class).cancel(TIMER_NOTIFICATION); }
            @Override public void missed(int seconds) { timerMissed(seconds); }
        });
        configureNotifications();
        listen(aclConnected, new android.content.IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED));
        listen(bluetoothState, new android.content.IntentFilter(android.bluetooth.BluetoothAdapter.ACTION_STATE_CHANGED));
        PhoneNotifications.setPadelListener(packet -> main.post(() -> padelScore(packet)));
        PhoneNotifications.setAlarmEndedListener(() -> main.post(this::phoneAlarmEnded));
        PhoneNotifications.setRemovedListener(key -> main.post(() -> {
            stopFollowing(key);
            if (ringingCall != null && key.equals(ringingCall.key())) {
                Log.i(TAG, "Call: repeat ended (notification removed)");
                stopCallRepeat();
            }
        }));
        listen(nextAlarm, new android.content.IntentFilter(android.app.AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED));
        listen(phoneBattery, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        listen(phoneState, new android.content.IntentFilter(android.telephony.TelephonyManager.ACTION_PHONE_STATE_CHANGED));
        Reminders.schedule(this);
        active = this;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && CANCEL_TIMER.equals(intent.getAction())) {
            String result = tools.cancelRunningTimer();
            if (result == null) getSystemService(NotificationManager.class).cancel(TIMER_NOTIFICATION);
            else lastAction = getString(R.string.timer_result, result);
            notifyObservers();
            return START_STICKY;
        }
        if (intent != null && STOP.equals(intent.getAction())) {
            disconnect();
            return START_NOT_STICKY;
        }
        // START_STICKY: Android restarts the service with no request after ending the process (a backup, low memory).
        boolean restarted = intent == null;
        if (restarted) {
            intent = resumeRequest(this);
            if (intent != null) Log.i(TAG, "Android restarted the service: reconnecting to the last watch.");
        }
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                || intent == null || intent.getStringExtra("address") == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        if (closing) return START_NOT_STICKY;
        String next = intent.getStringExtra("address");
        name = intent.getStringExtra("name");
        try { startForeground(61, notification()); }
        catch (IllegalStateException refused) {
            Log.i(TAG, "Android did not let the service return to the foreground.");
            stopSelf();
            return START_NOT_STICKY;
        }
        if (next.equals(address) && !closing && ready()) return START_STICKY;
        main.removeCallbacks(reconnect);
        address = next;
        discovered = android.os.Build.VERSION.SDK_INT >= 33 ? intent.getParcelableExtra("device", BluetoothDevice.class)
                : intent.getParcelableExtra("device");
        reconnects.reset();
        closing = false;
        status = new Text.Message(WatchLink.CONNECTING);
        connectSelected(intent.getBooleanExtra("pair", false));
        notifyObservers();
        return START_STICKY;
    }

    /**
     * «Tentar de novo»: the same watch, straight away, without forgetting it. A direct attempt first; if the watch
     * does not answer, the usual retries take over and end in Android's background wait.
     */
    void retryNow() {
        if (closing || address == null || ready()) return;
        main.removeCallbacks(reconnect);
        reconnects.reset();
        status = new Text.Message(WatchLink.CONNECTING);
        connectSelected(false);
        notifyObservers();
    }

    /**
     * Android links the watch by itself when it comes back in range (it is also a Bluetooth keyboard). While the app
     * is between attempts, that link is the signal to try again now instead of at the end of the wait.
     */
    private final android.content.BroadcastReceiver aclConnected = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            BluetoothDevice device = android.os.Build.VERSION.SDK_INT >= 33
                    ? intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice.class)
                    : intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (device == null || address == null || !address.equalsIgnoreCase(device.getAddress())) return;
            if (closing || ready() || !main.hasCallbacks(reconnect)
                    || !reconnects.backInRange(android.os.SystemClock.uptimeMillis())) return;
            Log.i(TAG, "The watch is back in range; connecting now.");
            main.removeCallbacks(reconnect);
            main.post(reconnect);
        }
    };

    /**
     * Turning Bluetooth off (airplane mode included) drops the link or the background wait for the watch in silence,
     * so it is ended here and tried again as soon as Bluetooth is back.
     */
    private final android.content.BroadcastReceiver bluetoothState = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            int state = intent.getIntExtra(android.bluetooth.BluetoothAdapter.EXTRA_STATE, -1);
            if (closing) return;
            if (state == android.bluetooth.BluetoothAdapter.STATE_OFF) {
                // The link went with Bluetooth, not because the watch stayed behind.
                cancelLeftBehind();
                link.bluetoothOff();
            } else if (state == android.bluetooth.BluetoothAdapter.STATE_ON && WatchLink.resumesWithBluetooth(status.id())) {
                Log.i(TAG, "Bluetooth is back on; connecting now.");
                retryNow();
            }
        }
    };

    /**
     * Only for broadcasts Android protects, which no other app can send. They need an exported receiver: the
     * Bluetooth and telephony processes do not run as the system, and Android drops theirs otherwise.
     */
    private void listen(android.content.BroadcastReceiver receiver, android.content.IntentFilter filter) {
        if (android.os.Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED);
        else registerReceiver(receiver, filter);
    }

    private final android.content.BroadcastReceiver nextAlarm = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { mirrorPhoneAlarm(); }
    };

    /** Three pulses when the phone's battery falls to the chosen level while not charging; once per discharge. */
    private final android.content.BroadcastReceiver phoneBattery = new android.content.BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            int level = intent.getIntExtra(android.os.BatteryManager.EXTRA_LEVEL, -1);
            int scale = intent.getIntExtra(android.os.BatteryManager.EXTRA_SCALE, 100);
            boolean charging = intent.getIntExtra(android.os.BatteryManager.EXTRA_PLUGGED, 0) != 0;
            if (level < 0 || scale <= 0) return;
            int percent = level * 100 / scale;
            int threshold = store.preferences.getInt("phone_battery_level", 15);
            if (charging || percent > threshold + 5) phoneBatteryWarned = false;
            if (charging || percent > threshold || phoneBatteryWarned || !store.preferences.getBoolean("phone_battery_on", false)) return;
            phoneBatteryWarned = true;
            if (ready() && !quietNow()) {
                extras.vibrate(3);
                lastAction = getString(R.string.phone_battery_at, percent);
                notifyObservers();
            }
        }
    };

    /** Keeps the ringing caller's number in memory for «Recusar chamada» with a message; needs the call log permission. */
    private final android.content.BroadcastReceiver phoneState = new android.content.BroadcastReceiver() {
        @Override @SuppressWarnings("deprecation") public void onReceive(Context context, Intent intent) {
            String state = intent.getStringExtra(android.telephony.TelephonyManager.EXTRA_STATE);
            if (android.telephony.TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
                String number = intent.getStringExtra(android.telephony.TelephonyManager.EXTRA_INCOMING_NUMBER);
                if (number != null && !number.isBlank()) ringingNumber = number;
            } else {
                ringingNumber = null;
            }
        }
    };

    private void connectSelected(boolean mayPair) {
        if (discovered == null) link.connect(address, mayPair); else link.connect(discovered, mayPair);
    }

    private void localizeNotificationChannels() {
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(CHANNEL, getString(R.string.channel_connection), NotificationManager.IMPORTANCE_LOW));
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(TIMER_CHANNEL, getString(R.string.channel_timer), NotificationManager.IMPORTANCE_LOW));
        getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel(BATTERY_CHANNEL, getString(R.string.channel_cell), NotificationManager.IMPORTANCE_DEFAULT));
        createAlarmChannel(LEFT_BEHIND_CHANNEL, R.string.channel_left_behind);
        createAlarmChannel(TIMER_MISSED_CHANNEL, R.string.channel_timer_missed);
    }

    /** A channel that sounds like the phone's alarm. */
    private void createAlarmChannel(String id, int name) {
        NotificationChannel channel = new NotificationChannel(id, getString(name), NotificationManager.IMPORTANCE_HIGH);
        channel.setSound(android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM),
                new android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).build());
        channel.enableVibration(true);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    @Override public void onConfigurationChanged(android.content.res.Configuration config) {
        super.onConfigurationChanged(config);
        java.util.Locale locale = Text.locale();
        if (locale.equals(messageLocale)) return;
        messageLocale = locale;
        localizeNotificationChannels();
        // The last action's diagnostic was produced at execution time in the previous language.
        lastAction = padelPending == null ? "" : padelPendingAction.label() + "…";
        GesturesWidget.refresh(this);
        if (!closing && address != null) getSystemService(NotificationManager.class).notify(61, notification());
        notifyObservers();
    }

    private Notification notification() {
        PendingIntent open = PendingIntent.getActivity(this, 1, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop = PendingIntent.getService(this, 2, new Intent(this, WatchService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat_watch)
                .setContentTitle(name == null || name.equalsIgnoreCase(getString(R.string.brand_name))
                        ? getString(R.string.app_name) : getString(R.string.app_name) + " · " + name)
                .setContentText(status.text()).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
                .addAction(new Notification.Action.Builder(null, getString(R.string.disconnect), stop).build()).build();
    }

    /** The running timer, counting down by itself in the notification shade. */
    private void showTimer(int seconds) {
        long end = System.currentTimeMillis() + seconds * 1000L;
        PendingIntent open = PendingIntent.getActivity(this, 3, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        PendingIntent cancel = PendingIntent.getService(this, 4, new Intent(this, WatchService.class).setAction(CANCEL_TIMER),
                PendingIntent.FLAG_IMMUTABLE);
        Notification timer = new Notification.Builder(this, TIMER_CHANNEL).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(getString(R.string.timer_title, WatchTools.formatDuration(seconds)))
                .setContentText(getString(R.string.timer_counting_on_watch))
                .setWhen(end).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
                .setCategory(Notification.CATEGORY_STOPWATCH).setOngoing(true).setOnlyAlertOnce(true)
                .setTimeoutAfter(seconds * 1000L + 15_000L).setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, getString(R.string.cancel), cancel).build()).build();
        getSystemService(NotificationManager.class).notify(TIMER_NOTIFICATION, timer);
    }

    /** The timer ended with the watch away: the phone rings instead. */
    private void timerMissed(int seconds) {
        if (closing) return;
        Log.i(TAG, "Timer ended without the watch; telling on the phone.");
        PendingIntent open = PendingIntent.getActivity(this, 7, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification missed = new Notification.Builder(this, TIMER_MISSED_CHANNEL).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(getString(R.string.timer_title, WatchTools.formatDuration(seconds)))
                .setContentText(getString(R.string.timer_missed))
                .setCategory(Notification.CATEGORY_ALARM).setAutoCancel(true).setContentIntent(open).build();
        getSystemService(NotificationManager.class).notify(TIMER_MISSED_NOTIFICATION, missed);
    }

    /** The watch reports its cell (22 normal, 6 low, 5 critical) in the «error» event right after connecting. */
    private void cellReported(Object payload) {
        WatchBattery.State state = WatchBattery.fromErrorCode(payload);
        if (state == null || address == null) return;
        if (WatchBattery.save(store.preferences, address, state, System.currentTimeMillis())) warnLowBattery(state);
        notifyObservers();
    }

    private void warnLowBattery(WatchBattery.State state) {
        PendingIntent open = PendingIntent.getActivity(this, 5, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification warning = new Notification.Builder(this, BATTERY_CHANNEL).setSmallIcon(R.drawable.ic_stat_watch)
                .setContentTitle(getString(state == WatchBattery.State.CRITICAL ? R.string.cell_critical_title : R.string.cell_low_title))
                .setContentText(getString(R.string.cell_change, watchName()))
                .setStyle(new Notification.BigTextStyle().bigText(getString(
                        state == WatchBattery.State.CRITICAL ? R.string.cell_critical_detail : R.string.cell_low_detail, watchName())))
                .setAutoCancel(true).setContentIntent(open).build();
        getSystemService(NotificationManager.class).notify(BATTERY_NOTIFICATION, warning);
    }

    /** The last cell reading of the selected watch, kept between connections; null before the first one. */
    WatchBattery.Reading battery() { return WatchBattery.read(store.preferences, address); }

    boolean ready() { return !closing && link.ready(); }
    boolean isConnectedTo(String watch) { return ready() && watch.equals(address); }
    boolean supports(String command) { return ready() && link.supports(command); }
    String watchName() { return name == null ? Text.get(R.string.watch_default_name) : name; }
    WatchExtras extras() { return extras; }
    WatchActivity activity() { return activity; }
    RemoteDials remoteDials() { return remoteDials; }
    boolean sendWatchCommand(String command, Object payload, Consumer<Boolean> result) {
        if (!supports(command)) return false;
        link.send(command, payload, result);
        return true;
    }

    /** The connected watch's commands and their ids; empty while not connected. */
    java.util.Map<String, Long> watchCommands() {
        return ready() ? link.commandIds() : java.util.Map.of();
    }

    /**
     * Reads one command that {@link WatchProtocol#READABLE} allows and gives its reply as text, with numbered fields
     * named from the watch's own list when it has one (build info, diagnostics, settings). Null when nothing came.
     */
    boolean readWatch(String command, Consumer<String> result) {
        if (!supports(command) || !WatchProtocol.readable(command)) return false;
        String labelsCommand = WatchProtocol.LABELS.get(command);
        Consumer<java.util.Map<Long, String>> read = labels -> queryEither(command, reply -> {
            Log.i(TAG, "Read " + command + ": " + reply);
            result.accept(reply == null ? null : WatchProtocol.format(reply, labels));
        });
        if (labelsCommand != null && supports(labelsCommand)) {
            readLabels(labelsCommand, 0, new java.util.LinkedHashMap<>(), read);
        } else {
            read.accept(java.util.Map.of());
        }
        return true;
    }

    /** A watch's name list can span pages, like map_cmd: reads page after page until one adds nothing. */
    private void readLabels(String command, int page, java.util.Map<Long, String> names,
                            Consumer<java.util.Map<Long, String>> done) {
        link.query(command, page, reply -> {
            java.util.Map<Long, String> added = WatchProtocol.labels(reply);
            int before = names.size();
            names.putAll(added);
            if (ready() && names.size() > before && page < 8) readLabels(command, page + 1, names, done);
            else done.accept(names);
        });
    }

    /** Most commands answer a read with no arguments; paged ones (map_*, dice) want a page number. */
    private void queryEither(String command, Consumer<Object> reply) {
        link.query(command, List.of(), first -> {
            if (first != null || !ready()) reply.accept(first);
            else link.query(command, 0, reply);
        });
    }

    /** The model the watch reports in Bluetooth's Device Information (for example «A1000-1610»), or null. */
    String model() {
        return address == null ? null : store.preferences.getString("watch_model_" + address, null);
    }

    /** Keeps the watch's model from the Device Information service, read once per connection. */
    private void readModel() {
        String watch = address;
        link.readDeviceInfo(WatchLink.MODEL_NUMBER, model -> {
            Log.i(TAG, "Model: " + model);
            if (model == null || !isConnectedTo(watch) || model.equals(model())) return;
            store.preferences.edit().putString("watch_model_" + watch, model).apply();
            notifyObservers();
        });
    }

    /** The firmware version the watch reported at its last connection, or null. */
    String firmware() {
        return address == null ? null : store.preferences.getString("firmware_" + address, null);
    }

    /** Keeps the watch's firmware version, from its build info ({@code status_buildinfo}, field fw_version). */
    private void readFirmware() {
        if (!supports("status_buildinfo") || !supports("map_buildinfo")) return;
        String watch = address;
        queryEither("map_buildinfo", names -> {
            java.util.Map<Long, String> labels = WatchProtocol.labels(names);
            if (!isConnectedTo(watch)) return;
            queryEither("status_buildinfo", reply -> {
                if (!isConnectedTo(watch) || reply == null) return;
                Log.i(TAG, "Build info: " + WatchProtocol.format(reply, labels).replace('\n', ' '));
                String version = WatchProtocol.field(reply, labels, "fw_version");
                if (version != null && !version.equals(firmware())) {
                    store.preferences.edit().putString("firmware_" + watch, version).apply();
                    notifyObservers();
                }
            });
        });
    }

    void settingsChanged() {
        store = new ProfileStore(this);
        gestures.reset();
        configureNotifications();
        Reminders.schedule(this);
        if (ready()) {
            crown.request(suppressCrown(), null);
            writeAlertSlots();
            applyVibrationStrength(false);
            mirrorPhoneAlarm();
        }
    }

    /**
     * The watch's own Timer on a crown press runs alongside the app and fights it for the hands, so the crown is
     * freed whenever the active profile gives the crown press an action of its own (other than that Timer).
     */
    private boolean suppressCrown() {
        return CrownPadel.usesCrown(store.active());
    }

    void testMode(boolean enabled) {
        testMode = enabled;
        gestures.reset();
        lastAction = getString(enabled ? R.string.test_mode_on : R.string.test_mode_off);
        notifyObservers();
    }

    /** The user ended the connection: stay disconnected after updates and restarts too. */
    void disconnect() {
        if (closing) return;
        prepareDisconnect();
        main.postDelayed(disconnectTimeout, 6000L);
        crown.request(false, this::finishDisconnect);
    }

    private void prepareDisconnect() {
        store.preferences.edit().putBoolean(ReconnectReceiver.AUTO, false).apply();
        closing = true;
        main.removeCallbacks(reconnect);
    }

    private void finishDisconnect() {
        if (disconnectFinished) return;
        disconnectFinished = true;
        main.removeCallbacks(disconnectTimeout);
        activity.disconnected();
        extras.close();
        link.close();
        stopForeground(STOP_FOREGROUND_REMOVE);
        stopSelf();
    }

    @Override public void onState(Text.Message message, boolean ready) {
        if (closing) return;
        Log.i(TAG, (ready ? "Ready: " : "State: ") + message.text());
        status = message;
        gestures.reset();
        if (ready) {
            linked = true;
            cancelLeftBehind();
            reconnects.reset();
            main.removeCallbacks(reconnect);
            extras.onWatchReady(address);
            recordSupport(null);
            activity.connected(address);
            crown.connected(address, suppressCrown());
            main.postDelayed(() -> {
                if (!ready()) return;
                extras.readCapabilities(ignored -> { });
                // A watch that restarted starts again from 12:00, so every connection sets the phone's time.
                extras.syncTime();
                restoreStepCounting();
                clearWatchQuietHours();
                configureWatchAlerts();
                applyVibrationStrength(false);
                mirrorPhoneAlarm();
                remoteDials.start();
                readFirmware();
                readModel();
            }, 900);
            // After a fresh pairing the watch stays in setup mode and drops the link after five minutes. A watch
            // that is set up already reads 1 and rejects another 1 (INVALID_ARGUMENT), so only a watch in setup gets it.
            // The side buttons only send gestures in trigger mode [0, 0]; the official app can leave them as music or
            // camera controls. The watch reports the mode, so only a watch in another mode gets it.
            if (link.supports("triggers")) link.query("triggers", List.of(), mode -> {
                if (!ready() || List.of(0L, 0L).equals(WatchProtocol.numbers(mode))) return;
                Log.i(TAG, "Side buttons in mode " + mode + "; switching them to gestures.");
                link.send("triggers", List.of(0, 0));
            });
            if (link.supports("onboarding_done")) link.query("onboarding_done", List.of(), done -> {
                if (ready() && !(done instanceof Number value && value.intValue() == 1)) link.send("onboarding_done", 1);
            });
        } else {
            extras.onWatchUnavailable();
            activity.disconnected();
            crown.unavailable();
            alertSlots = null;
            watchAlarmRinging = false;
            remoteDials.stop();
            stopFindingWatch();
            stopCallRepeat();
            if (linked && message.id() != R.string.link_bluetooth_off && WatchLink.retryable(message.id())) startLeftBehind();
            linked = false;
            if (WatchLink.retryable(message.id())) {
                long delay = reconnects.afterDrop();
                main.removeCallbacks(reconnect);
                main.postDelayed(reconnect, delay);
            }
        }
        getSystemService(NotificationManager.class).notify(61, notification());
        notifyObservers();
    }

    /**
     * A watch that restarted comes back with its step counter off and a step goal of 0. Both are put back: the
     * counter is turned on and the goal kept in the app is written whenever the watch holds a different one.
     */
    private void restoreStepCounting() {
        if (!ready() || !link.supports("steps_target") || address == null) return;
        String watch = address;
        int goal = steps.goal(watch);
        link.query("steps_target", java.util.List.of(), current -> {
            if (!isConnectedTo(watch)) return;
            if (!(current instanceof Number value) || value.intValue() != goal) link.send("steps_target", goal);
        });
        enableStepCounter(watch);
    }

    /**
     * {@code config_base} is [time resolution in minutes, step counter on, two unknown fields]. Only the counter
     * field is turned on; the rest is written back as read.
     */
    private void enableStepCounter(String watch) {
        if (!link.supports("config_base")) return;
        link.query("config_base", java.util.List.of(), current -> {
            if (!isConnectedTo(watch) || !(current instanceof List<?> values) || values.size() < 2
                    || !(values.get(1) instanceof Number on) || on.intValue() != 0) return;
            List<Object> enabled = new ArrayList<>(values);
            enabled.set(1, 1L);
            link.send("config_base", enabled);
        });
    }

    @Override public void onButton(int button, int gesture) {
        if (closing || button < 0 || button > 2) return;
        // A press means the call was noticed; its action (Recusar chamada, for one) still runs.
        if (gesture != 12 && ringingCall != null) {
            Log.i(TAG, "Call: repeat silenced by a button");
            stopCallRepeat();
        }
        if (findingWatch) {
            // The press that answers «Find watch» only stops it; so do the rest of that press.
            stopFindingWatch();
            ignoreButtonsUntil = android.os.SystemClock.uptimeMillis() + 3_000;
            lastAction = getString(R.string.watch_found);
            notifyObservers();
            return;
        }
        if (android.os.SystemClock.uptimeMillis() < ignoreButtonsUntil) return;
        // A release may complete a deferred action, but the latest visible gesture stays meaningful.
        if (gesture != 12) {
            lastGesture = gesture;
            lastButton = button;
            lastButtonAt = android.os.SystemClock.uptimeMillis();
        }
        if (!testMode && !extras.isCalibrating()) {
            if (tools.inMode()) {
                // While a function holds the buttons (timer being set, stopwatch, counter, dice), presses go to it;
                // only that function's own gesture still runs as an action.
                String owner = tools.modeType();
                String result = tools.press(button, gesture);
                if (result != null) {
                    gestures.reset();
                    if (!result.isEmpty()) lastAction = ActionCatalog.name(owner) + ": " + result;
                } else {
                    Profiles.Action action = gestures.accept(store.active(), button, gesture);
                    if (action != null && action.type().equals(owner)) perform(action, button, gesture);
                }
                notifyObservers();
                return;
            }
            Profiles.Action action = gestures.accept(store.active(), button, gesture);
            if (action != null) perform(action, button, gesture);
        }
        notifyObservers();
    }

    /** Runs an action from a gesture, an automation or the app; the result goes to the Controls screen. */
    void perform(Profiles.Action action, int button, int gesture) {
        if ("watch_battery".equals(action.type())) {
            lastAction = getString(extras.showBattery(8) ? R.string.battery_showing : R.string.battery_refused);
            return;
        }
        if ("profile".equals(action.type())) {
            lastAction = switchProfile(action.value());
            return;
        }
        if ("padel".equals(action.type())) {
            if (PadelFeature.enabled(store.preferences)) padel(action);
            else lastAction = action.label() + ": " + getString(R.string.padel_disabled);
            return;
        }
        String own = switch (action.type()) {
            case "alarm_stop" -> PhoneAlarm.dismiss();
            case "alarm_snooze" -> PhoneAlarm.snooze();
            case "morse_time" -> morseTime(action.value());
            case "decline_call" -> CallControl.decline(this, action.value(), ringingNumber);
            case "find_watch" -> getString(findWatch() ? R.string.find_watch_running : R.string.connect_watch_first);
            // The press also reaches the phone, but the watch has already handled it.
            case ActionCatalog.WATCH_TIMER -> getString(R.string.watch_timer_result);
            case "macro" -> macro(action.value(), button, gesture);
            default -> null;
        };
        if (own != null) {
            lastAction = action.label() + ": " + own;
            return;
        }
        try {
            // From a watch button the functions with more presses open their mode; automations act at once.
            String toolResult = button >= 0 ? tools.fromWatch(action.type(), action.value()) : tools.run(action.type(), action.value());
            if (toolResult != null) {
                lastAction = action.label() + ": " + toolResult;
                return;
            }
        } catch (IllegalArgumentException invalid) {
            lastAction = action.label() + ": " + invalid.getMessage();
            return;
        }
        lastAction = action.label() + "…";
        PowerManager.WakeLock wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Chronaby:gesture");
        wake.acquire(35000);
        Consumer<String> result = message -> {
            if (wake.isHeld()) wake.release();
            if (closing) return;
            lastAction = action.label() + ": " + message;
            notifyObservers();
        };
        try {
            runner.run(action.type(), action.value(), button, gesture, result);
        } catch (RuntimeException error) {
            result.accept(getString(R.string.action_failed));
        }
    }

    /** Switches to the named profile, or to the next one when the name is empty; pulses tell which one. */
    String switchProfile(String name) {
        String wanted = name == null ? "" : name.trim();
        int index = -1;
        List<Profiles.Profile> profiles = store.profiles;
        if (wanted.isEmpty()) {
            index = (profiles.indexOf(store.active()) + 1) % profiles.size();
        } else {
            for (int i = 0; i < profiles.size(); i++) {
                if (profiles.get(i).name.equalsIgnoreCase(wanted)) index = i;
            }
        }
        if (index < 0) return getString(R.string.profile_missing, wanted);
        Profiles.Profile next = profiles.get(index);
        store.currentId = next.id;
        store.save();
        gestures.reset();
        if (ready()) crown.request(suppressCrown(), null);
        extras.vibrate(Math.min(index + 1, 9));
        GesturesWidget.refresh(this);
        notifyObservers();
        return getString(R.string.profile_active, next.name);
    }

    private static final long PADEL_CONFIRM_MS = 1800;
    private PadelScore padelScore;
    private long padelScoreAt;
    private boolean padelFeedSeen;
    private String padelPending;
    private Profiles.Action padelPendingAction;
    private final Runnable padelTimeout = this::padelUnconfirmed;

    /**
     * Sends a point to the scorer app and waits for its score notification to confirm it: one pulse for us,
     * two for them, a long one for undo, three long ones when the scorer did not react.
     */
    private void padel(Profiles.Action action) {
        String command;
        int slot;
        try {
            String[] config = PadelScore.config(action.value());
            command = config[0];
            slot = Integer.parseInt(config[1]);
        } catch (IllegalArgumentException invalid) {
            lastAction = action.label() + ": " + invalid.getMessage();
            return;
        }
        if (command.equals("resultado")) {
            showPadelScore(true);
            lastAction = action.label() + ": " + (padelScore == null ? getString(R.string.padel_no_score_yet) : padelScore.summary());
            return;
        }
        if (!PadelLink.send(this, command, slot)) {
            extras.vibrate("forte");
            lastAction = action.label() + ": " + getString(R.string.padel_install_scorer);
            return;
        }
        padelPending = command;
        padelPendingAction = action;
        lastAction = action.label() + "…";
        main.removeCallbacks(padelTimeout);
        main.postDelayed(padelTimeout, PADEL_CONFIRM_MS);
    }

    /** A score notification from the scorer: confirms a pending point, or just keeps the latest score. */
    private void padelScore(PhoneNotifications.Packet packet) {
        if (!PadelFeature.enabled(store.preferences)) return;
        PadelScore score = PadelLink.score(packet);
        if (score == null) return;
        padelFeedSeen = true;
        padelScore = score;
        padelScoreAt = android.os.SystemClock.elapsedRealtime();
        if (padelPending == null || !ready()) return;
        main.removeCallbacks(padelTimeout);
        if (padelVibrates()) {
            switch (padelPending) {
                case "ponto" -> extras.vibrate(1);
                case "adversario" -> extras.vibrate(2);
                default -> extras.vibrate("longa");
            }
        }
        showPadelScore(false);
        lastAction = padelPendingAction.label() + ": " + score.summary();
        padelPending = null;
        notifyObservers();
    }

    private void padelUnconfirmed() {
        if (padelPending == null || closing) return;
        String command = padelPending;
        padelPending = null;
        if (padelFeedSeen) {
            // The scorer usually answers within a few hundred milliseconds: it is closed or not on the match screen.
            if (padelVibrates()) extras.vibrate("forte");
            lastAction = padelPendingAction.label() + ": " + getString(R.string.padel_not_confirmed);
        } else {
            if (padelVibrates()) {
                switch (command) {
                    case "ponto" -> extras.vibrate(1);
                    case "adversario" -> extras.vibrate(2);
                    default -> extras.vibrate("longa");
                }
            }
            lastAction = padelPendingAction.label() + ": " + getString(R.string.padel_sent_enable_result);
        }
        notifyObservers();
    }

    private void showPadelScore(boolean asked) {
        if (padelScore == null) {
            if (asked) extras.vibrate("forte");
            return;
        }
        if (!asked && (padelScore.blank() || !store.preferences.getBoolean("padel_hands_v2", false))) return;
        int[] marks = padelScore.handMarks();
        extras.showHands(marks[0], marks[1], asked ? 8 : 6);
    }

    /** Off by default: during a match the watch is only a remote and stays still. */
    private boolean padelVibrates() {
        return store.preferences.getBoolean("padel_vibrate", false);
    }

    PadelScore lastPadelScore() {
        return padelScore;
    }

    @Override public void onEvent(String command, Object payload) {
        if (!closing && "steps_now".equals(command)) {
            activity.event(payload);
            stepsMoved(payload);
        }
        if ("error".equals(command)) {
            String error = WatchProtocol.errorName(payload);
            Log.i(TAG, "Watch error " + payload + (error == null ? "" : " (" + error + ")"));
            cellReported(payload);
        }
        if ("alarm".equals(command) && payload instanceof Number code) watchAlarm(code.intValue());
        if ("stillness".equals(command) && payload instanceof Number state) watchStillness(state.intValue());
    }

    /**
     * The watch's own Get moving reminder reports its state: 2 when it buzzes (still too long), 1 when the person
     * moved after it and 0 when the period ends. The watch already vibrated, so the phone only records it as the last
     * action, shown under the test switch on the Buttons tab.
     */
    private void watchStillness(int state) {
        if (state == 2) lastAction = Text.get(R.string.stillness_reminded);
        else if (state == 1) lastAction = Text.get(R.string.stillness_moved);
        else return;
        notifyObservers();
    }

    // ------------------------------------------------------------------ the watch's own alerts

    /**
     * Gives each of the watch's own alerts a vibration slot when it has none, and sets the out-of-range alert as
     * chosen. Only what differs from the watch is written.
     */
    void configureWatchAlerts() {
        if (!ready() || !link.supports("alert_assign")) return;
        String watch = address;
        extras.readCapabilities(capabilities -> {
            if (!isConnectedTo(watch)) return;
            outOfRangeCapable = WatchExtras.capabilityFlag(capabilities, WatchAlertSlots.OUT_OF_RANGE_CAPABILITY);
            if (capabilities != null) recordSupport(outOfRangeCapable);
            link.query("alert_assign", List.of(), reply -> {
                if (!isConnectedTo(watch)) return;
                int[] current = WatchAlertSlots.parse(reply);
                if (current == null) {
                    Log.w(TAG, "Unexpected alert_assign reply; nothing written.");
                    return;
                }
                Log.i(TAG, "Watch alert vibrations: " + java.util.Arrays.toString(current)
                        + (outOfRangeCapable ? ", with out-of-range alert" : ", without out-of-range alert"));
                alertSlots = current;
                writeAlertSlots();
            });
        });
    }

    /**
     * Keeps what this watch lacks for the settings screens. {@code outOfRange}: the «cap» answer, or null before it
     * comes.
     */
    private void recordSupport(Boolean outOfRange) {
        if (!ready() || address == null) return;
        java.util.Set<WatchSupport.Feature> missing = WatchSupport.missing(link::supports, outOfRange,
                WatchSupport.read(store.preferences, address));
        if (WatchSupport.write(store.preferences, address, missing)) {
            Log.i(TAG, "Not supported by this watch: " + (missing.isEmpty() ? "nothing" : WatchSupport.signature(missing)));
            notifyObservers();
        }
    }

    private void writeAlertSlots() {
        if (alertSlots == null || !ready()) return;
        boolean outOfRange = outOfRangeCapable && store.preferences.getBoolean("out_of_range_vibrate", false);
        int[] next = WatchAlertSlots.wanted(alertSlots, store.preferences.getBoolean("moving_on", false), outOfRange, alarmMuted);
        if (java.util.Arrays.equals(next, alertSlots)) return;
        int[] written = next;
        link.send("alert_assign", WatchAlertSlots.payload(next), ok -> {
            if (ok) alertSlots = written;
            Log.i(TAG, ok ? "Watch alert vibrations updated." : "The watch did not accept alert_assign.");
        });
    }

    /** Writes the slot vibrations (normal or stronger) when the choice differs from what this watch last got. */
    void applyVibrationStrength(boolean force) {
        if (!ready() || !link.supports("vibrator_config") || address == null) return;
        boolean stronger = store.preferences.getBoolean("strong_vibration", false);
        String key = "vibrator_config_" + address;
        String wanted = stronger ? "forte" : "normal";
        // Never written before: the watch keeps what the official app set, unless the person asks for stronger.
        if (!force && wanted.equals(store.preferences.getString(key, "normal"))) return;
        for (List<Integer> slot : WatchAlertSlots.vibrations(stronger)) link.send("vibrator_config", slot);
        store.preferences.edit().putString(key, wanted).apply();
    }

    // ------------------------------------------------------------------ alarms

    /** The app's alarms plus, when chosen, the phone's next alarm, written as the watch's list. */
    boolean writeAlarms(List<WatchSettings.Alarm> own, Consumer<Boolean> onWrite) {
        int[] mirror = store.preferences.getBoolean("phone_alarm_mirror", false) ? PhoneAlarm.next(this) : null;
        List<Integer> payload = PhoneAlarm.payload(own, mirror);
        String watch = address;
        return extras.setAlarmsPayload(payload, ok -> {
            if (ok && watch != null) store.preferences.edit().putString("alarm_mirror_" + watch, describeMirror(mirror)).apply();
            if (onWrite != null) onWrite.accept(ok);
        });
    }

    private static String describeMirror(int[] mirror) {
        return mirror == null ? "" : mirror[0] + ":" + mirror[1] + ":" + mirror[2];
    }

    /** Copies the phone's next alarm to the watch when it changed since the last copy (or the copy was switched off). */
    void mirrorPhoneAlarm() {
        if (!ready() || address == null || !link.supports("alarm") || watchAlarmRinging) return;
        boolean on = store.preferences.getBoolean("phone_alarm_mirror", false);
        String key = "alarm_mirror_" + address;
        if (!on && !store.preferences.contains(key)) return;
        String wanted = on ? describeMirror(PhoneAlarm.next(this)) : "";
        if (wanted.equals(store.preferences.getString(key, null))) {
            if (!on) store.preferences.edit().remove(key).apply();
            return;
        }
        String watch = address;
        writeAlarms(WatchSettings.readAlarms(store.preferences.getString("alarms", "[]")), ok -> {
            if (ok && !store.preferences.getBoolean("phone_alarm_mirror", false)) store.preferences.edit().remove("alarm_mirror_" + watch).apply();
        });
    }

    /** The watch's alarm: 0 rings, 3 snoozed, 4 stopped, 5 finished. Snooze and stop go to the phone's alarm too. */
    private void watchAlarm(int code) {
        boolean linkedAlarm = store.preferences.getBoolean("phone_alarm_link", false);
        switch (code) {
            case 0 -> watchAlarmRinging = true;
            case 3, 4 -> {
                watchAlarmRinging = false;
                if (linkedAlarm) {
                    lastAction = getString(R.string.alarm_result, code == 3 ? PhoneAlarm.snooze() : PhoneAlarm.dismiss());
                    notifyObservers();
                }
            }
            case 5 -> {
                watchAlarmRinging = false;
                setAlarmMuted(false);
                mirrorPhoneAlarm();
            }
            default -> { }
        }
    }

    /**
     * The phone's alarm was stopped or snoozed on the phone while the watch rings its copy. Nothing ends the watch's
     * ringing, so the alarm loses its vibration slot (the rest rings silently) and the running buzz is stopped; the
     * slot comes back when the watch finishes, after 150 s at most, or on the next connection.
     */
    private void phoneAlarmEnded() {
        if (!watchAlarmRinging || !ready() || !store.preferences.getBoolean("phone_alarm_link", false)) return;
        setAlarmMuted(true);
        extras.stopVibration();
        main.removeCallbacks(unmuteAlarm);
        main.postDelayed(unmuteAlarm, ALARM_MUTE_MS);
    }

    private void setAlarmMuted(boolean muted) {
        if (!muted) main.removeCallbacks(unmuteAlarm);
        if (alarmMuted == muted) return;
        alarmMuted = muted;
        writeAlertSlots();
    }

    // ------------------------------------------------------------------ left behind, find watch

    private void startLeftBehind() {
        if (!store.preferences.getBoolean("left_behind_alarm", false)) return;
        main.removeCallbacks(leftBehind);
        leftBehindWake.acquire(LEFT_BEHIND_MS + 30_000L);
        main.postDelayed(leftBehind, LEFT_BEHIND_MS);
    }

    private void cancelLeftBehind() {
        main.removeCallbacks(leftBehind);
        if (leftBehindWake != null && leftBehindWake.isHeld()) leftBehindWake.release();
        getSystemService(NotificationManager.class).cancel(LEFT_BEHIND_NOTIFICATION);
    }

    /** Two minutes after the link was lost the watch is still away: an alarm on the phone, not in the quiet hours. */
    private void leftBehindAlarm() {
        if (leftBehindWake.isHeld()) leftBehindWake.release();
        if (closing || ready() || quietNow()) return;
        PendingIntent open = PendingIntent.getActivity(this, 6, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        Notification alarm = new Notification.Builder(this, LEFT_BEHIND_CHANNEL).setSmallIcon(R.drawable.ic_stat_watch)
                .setContentTitle(getString(R.string.left_behind_title))
                .setContentText(getString(R.string.left_behind_text, watchName()))
                .setCategory(Notification.CATEGORY_ALARM).setAutoCancel(true).setContentIntent(open).build();
        getSystemService(NotificationManager.class).notify(LEFT_BEHIND_NOTIFICATION, alarm);
    }

    /** Three long buzzes every few seconds for up to two minutes, until a button is pressed or it is stopped. */
    boolean findWatch() {
        if (!ready()) return false;
        findingWatch = true;
        main.removeCallbacks(findPulse);
        main.removeCallbacks(findTimeout);
        findPulse();
        main.postDelayed(findTimeout, FIND_WATCH_MS);
        notifyObservers();
        return true;
    }

    boolean findingWatch() { return findingWatch; }

    void stopFindingWatch() {
        if (!findingWatch) return;
        findingWatch = false;
        main.removeCallbacks(findPulse);
        main.removeCallbacks(findTimeout);
        extras.stopVibration();
        notifyObservers();
    }

    private void findPulse() {
        if (!findingWatch || !ready()) return;
        extras.vibrate(List.of(700, 300, 700, 300, 700));
        main.postDelayed(findPulse, 4_500);
    }

    // ------------------------------------------------------------------ morse, macro

    private String morseTime(String config) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now < morseUntil) {
            morseUntil = 0;
            extras.stopVibration();
            return getString(R.string.stopped);
        }
        int dot = Morse.DEFAULT_DOT_MS;
        try {
            if (config != null && !config.isBlank()) dot = Integer.parseInt(config.trim());
        } catch (NumberFormatException ignored) { }
        java.time.LocalTime time = java.time.LocalTime.now();
        List<Integer> timeline = Morse.time(time, dot);
        if (!extras.vibrate(timeline)) return getString(R.string.vibration_unavailable);
        morseUntil = now + Morse.duration(timeline);
        return getString(R.string.morse_time, String.format(java.util.Locale.ROOT, "%02d:%02d", time.getHour(), time.getMinute()));
    }

    /** Runs a macro's steps one after another, with its pause between them; macros cannot hold macros. */
    private String macro(String config, int button, int gesture) {
        Macro macro = Macro.read(config);
        if (macro.steps().isEmpty()) return getString(R.string.macro_no_steps);
        // The pauses only count while the phone is awake, and a gesture usually finds it asleep in a pocket.
        long pauses = (macro.steps().size() - 1L) * macro.pauseMs();
        if (pauses > 0) {
            getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Chronaby:macro").acquire(pauses + 2_000L);
        }
        for (int i = 0; i < macro.steps().size(); i++) {
            Profiles.Action step = macro.steps().get(i);
            if ("macro".equals(step.type())) continue;
            main.postDelayed(() -> {
                if (!closing) {
                    perform(step, button, gesture);
                    notifyObservers();
                }
            }, (long) i * macro.pauseMs());
        }
        return getResources().getQuantityString(R.plurals.macro_steps, macro.steps().size(), macro.steps().size());
    }

    // ------------------------------------------------------------------ reminders

    /** The app's quiet hours or the phone's Do Not Disturb: reminders and phone alerts keep still. */
    private boolean quietNow() {
        java.time.LocalTime now = java.time.LocalTime.now();
        if (quiet.enabled() && quiet.active(now.getHour() * 60 + now.getMinute())) return true;
        NotificationManager notifications = getSystemService(NotificationManager.class);
        return notifications != null && notifications.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL;
    }

    private void stepsMoved(Object payload) {
        Object first = payload instanceof List<?> values && !values.isEmpty() ? values.get(0) : payload;
        if (!(first instanceof Number count)) return;
        if (lastStepCount >= 0 && count.intValue() > lastStepCount) lastStepRiseAt = System.currentTimeMillis();
        lastStepCount = count.intValue();
    }

    /** One reminder is due: water, move (left out after recent steps) or the hourly chime. */
    void reminder(Reminders.Kind kind) {
        if (!ready() || quietNow()) return;
        if (kind == Reminders.Kind.MOVE
                && System.currentTimeMillis() - lastStepRiseAt < Reminders.every(store.preferences, kind) * 60_000L) return;
        extras.vibrate(kind.vibration);
        lastAction = switch (kind) {
            case WATER -> getString(R.string.reminder_water_done);
            case MOVE -> getString(R.string.reminder_move_done);
            case CHIME -> getString(R.string.chime_at, java.time.LocalTime.now().getHour());
        };
        notifyObservers();
    }

    private void configureNotifications() {
        SharedPreferences prefs = store.preferences;
        List<AlertRules.Alert> alerts = new ArrayList<>();
        if (prefs.getBoolean("notification_rules_on", false)) {
            for (AlertRules.Alert alert : AlertRules.read(prefs.getString("alert_rules", "[]"))) {
                if (alert.enabled()) alerts.add(alert);
            }
        }
        this.alerts = List.copyOf(alerts);
        quiet = QuietHours.read(prefs);
        watchFavorites(AlertRules.usesFavorites(alerts) || (!alerts.isEmpty() && quiet.usesFavorites()));
        if (alerts.isEmpty()) PhoneNotifications.setListener(null);
        else PhoneNotifications.setListener(
                source -> !getPackageName().equals(source) && this.alerts.stream()
                        .anyMatch(alert -> alert.triggers().stream().anyMatch(trigger -> trigger.source().equals(source))),
                packet -> main.post(() -> watchNotification(packet)));
    }

    /**
     * The hours of silence live in the app, which lets chosen contacts through. Older versions wrote them to the
     * watch, whose «dnd» would swallow those exceptions too, so every connection turns the watch's own off.
     */
    void clearWatchQuietHours() {
        if (ready() && link.supports("dnd")) extras.setWatchQuietHours(false, 0, 0, 0, 0);
    }

    /** Keeps the starred contacts in memory while an alert uses them, and follows changes in Contacts. */
    private void watchFavorites(boolean needed) {
        if (!needed || !FavoriteContacts.allowed(this)) {
            if (contactsObserver != null) getContentResolver().unregisterContentObserver(contactsObserver);
            contactsObserver = null;
            favorites = List.of();
            return;
        }
        if (contactsObserver == null) {
            contactsObserver = new android.database.ContentObserver(main) {
                @Override public void onChange(boolean selfChange) { loadFavorites(); }
            };
            getContentResolver().registerContentObserver(android.provider.ContactsContract.Contacts.CONTENT_URI, true, contactsObserver);
        }
        loadFavorites();
    }

    private void loadFavorites() {
        new Thread(() -> favorites = FavoriteContacts.read(this), "Chronaby-favorites").start();
    }

    private void watchNotification(PhoneNotifications.Packet packet) {
        if (!allowedNow(packet)) return;
        AlertRules.Alert alert = AlertRules.best(alerts, packet, favorites);
        if (alert == null) return;
        showAlert(alert);
        if (packet.call()) startCallRepeat(packet, alert);
        else if (packet.key() != null && store.preferences.getBoolean("notify_repeat_on", false)) follow(packet, alert);
    }

    /**
     * A ringing call buzzes again every few seconds (the vibration only; the hands stay as the first alert left
     * them), until it is answered, declined or missed, a watch button is pressed, or 90 s pass.
     */
    private void startCallRepeat(PhoneNotifications.Packet packet, AlertRules.Alert alert) {
        if (packet.key() == null) return;
        stopCallRepeat();
        ringingCall = packet;
        ringingCallAlert = alert;
        ringingCallSince = android.os.SystemClock.uptimeMillis();
        ringingCallBuzzes = 1;
        Log.i(TAG, "Call ringing: vibration 1");
        main.postDelayed(callRepeat, callRepeatInterval(alertVibration(alert)));
    }

    private void repeatCall() {
        PhoneNotifications.Packet call = ringingCall;
        AlertRules.Alert alert = ringingCallAlert;
        if (call == null || alert == null) return;
        boolean expired = ringingCallBuzzes >= CALL_REPEAT_TIMES
                || android.os.SystemClock.uptimeMillis() - ringingCallSince >= CALL_REPEAT_FOR_MS;
        boolean ringing = !expired && PhoneNotifications.callRinging(call.key());
        if (!ringing || !allowedNow(call)) {
            Log.i(TAG, "Call: repeat ended (" + (expired ? "limit" : !ringing ? "no longer ringing" : "silence") + ")");
            stopCallRepeat();
            return;
        }
        String spec = alertVibration(alert);
        extras.vibrate(spec);
        ringingCallBuzzes++;
        Log.i(TAG, "Call: vibration " + ringingCallBuzzes);
        main.postDelayed(callRepeat, callRepeatInterval(spec));
    }

    private void stopCallRepeat() {
        main.removeCallbacks(callRepeat);
        ringingCall = null;
        ringingCallAlert = null;
    }

    /** Leaves a pause of at least a second after the pattern, and repeats no faster than every 3 s. */
    static long callRepeatInterval(String spec) {
        return Math.max(CALL_REPEAT_MS, Math.max(0, Vibration.duration(spec)) + 1_000L);
    }

    private boolean allowedNow(PhoneNotifications.Packet packet) {
        if (!ready()) return false;
        java.time.LocalTime now = java.time.LocalTime.now();
        if (!quiet.allows(packet, now.getHour() * 60 + now.getMinute(), favorites)) return false;
        if (store.preferences.getBoolean("notify_follow_dnd", false)) {
            NotificationManager notifications = getSystemService(NotificationManager.class);
            if (notifications != null && notifications.getCurrentInterruptionFilter() > NotificationManager.INTERRUPTION_FILTER_ALL) return false;
        }
        return true;
    }

    /** «Lembrar até leres»: the alert again every few minutes while the notification is still on the phone. */
    private void follow(PhoneNotifications.Packet packet, AlertRules.Alert alert) {
        int every = Math.max(1, Math.min(30, store.preferences.getInt("notify_repeat_minutes", 5)));
        int times = Math.max(1, Math.min(10, store.preferences.getInt("notify_repeat_times", 3)));
        unread.follow(packet.key(), new Unread(packet, alert), android.os.SystemClock.elapsedRealtime(), every * 60_000L, times);
        UnreadReminders.setAlarm(this, unread.nextDue());
    }

    /** The alarm for the next unread notification went off. */
    void remindUnread() {
        for (UnreadReminders.Due<Unread> due : unread.take(android.os.SystemClock.elapsedRealtime())) {
            if (!PhoneNotifications.stillShown(due.key())) unread.stop(due.key());
            else if (allowedNow(due.what().packet())) showAlert(due.what().alert());
        }
        UnreadReminders.setAlarm(this, unread.nextDue());
    }

    private void stopFollowing(String key) {
        if (unread.stop(key)) UnreadReminders.setAlarm(this, unread.nextDue());
    }

    /** Vibrates and, when the alert has a position, points both hands at that hour for a few seconds. */
    void showAlert(AlertRules.Alert alert) {
        extras.vibrate(alertVibration(alert));
        if (alert.position() > 0) {
            int mark = AlertRules.mark(alert.position());
            extras.showHands(mark, mark, alert.seconds());
        }
    }

    private String alertVibration(AlertRules.Alert alert) {
        String spec = alert.vibration().isEmpty() ? "1" : alert.vibration();
        // Stronger vibrations: the same number of pulses, each longer.
        if (store.preferences.getBoolean("strong_vibration", false) && spec.matches("[1-9]")) spec = Vibration.strongPulses(Integer.parseInt(spec));
        return spec;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        closing = true;
        main.removeCallbacksAndMessages(null);
        UnreadReminders.setAlarm(this, -1);
        PhoneNotifications.setListener(null);
        PhoneNotifications.setPadelListener(null);
        unregisterReceiver(aclConnected);
        unregisterReceiver(bluetoothState);
        unregisterReceiver(nextAlarm);
        unregisterReceiver(phoneBattery);
        unregisterReceiver(phoneState);
        PhoneNotifications.setAlarmEndedListener(null);
        PhoneNotifications.setRemovedListener(null);
        if (leftBehindWake != null && leftBehindWake.isHeld()) leftBehindWake.release();
        if (contactsObserver != null) getContentResolver().unregisterContentObserver(contactsObserver);
        activity.disconnected();
        extras.close();
        link.close();
        runner.close();
        remoteDials.stop();
        tools.close();
        // The timer ends with the service, so its countdown must not go on in the notification shade.
        getSystemService(NotificationManager.class).cancel(TIMER_NOTIFICATION);
        if (active == this) active = null;
        notifyObservers();
        super.onDestroy();
    }
}
