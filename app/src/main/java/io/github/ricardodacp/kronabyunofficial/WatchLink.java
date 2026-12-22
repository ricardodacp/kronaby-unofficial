package io.github.ricardodacp.kronabyunofficial;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;
import android.bluetooth.BluetoothGattCharacteristic;
import android.bluetooth.BluetoothGattDescriptor;
import android.bluetooth.BluetoothGattService;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.bluetooth.BluetoothStatusCodes;
import android.content.Context;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

@SuppressLint("MissingPermission")
@SuppressWarnings("deprecation") // Android 12 callbacks and writes.
final class WatchLink {
    interface Listener {
        void onState(Text.Message status, boolean ready);
        void onButton(int button, int gesture);
        void onEvent(String command, Object payload);
    }

    static final int CONNECTING = R.string.link_connecting;
    static final int PAIRING = R.string.link_pairing;
    static final int DISCOVERING = R.string.link_discovering;
    static final int WAITING = R.string.link_waiting;

    private static final String TAG = "ChronabyLink";
    static final int DISCONNECTED = R.string.link_disconnected;
    private static final int PERMISSION_ERROR = R.string.link_permission;
    private static final int INVALID_ADDRESS = R.string.link_invalid_address;
    private static final int PAIRING_FAILED = R.string.link_pairing_failed;
    private static final int PAIRING_UNFINISHED = R.string.link_pairing_unfinished;
    private static final UUID SERVICE = UUID.fromString("6e406d41-b5a3-f393-e0a9-e6414d494e41");
    private static final UUID COMMAND = UUID.fromString("6e401980-b5a3-f393-e0a9-e6414d494e41");
    private static final UUID EVENTS = UUID.fromString("6e401981-b5a3-f393-e0a9-e6414d494e41");
    private static final UUID CCC = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");
    /** Bluetooth's standard Device Information service; the watch lists its model there. */
    static final UUID DEVICE_INFORMATION = UUID.fromString("0000180a-0000-1000-8000-00805f9b34fb");
    static final UUID MODEL_NUMBER = UUID.fromString("00002a24-0000-1000-8000-00805f9b34fb");
    static final UUID MANUFACTURER = UUID.fromString("00002a29-0000-1000-8000-00805f9b34fb");

    private static final int CONNECT_TIMEOUT_MS = 30_000;
    private static final int MTU_WAIT_MS = 5_000;
    private static final int GATT_TIMEOUT_MS = 30_000;
    private static final int MAX_PENDING = 64;
    private static final int MAX_BOOT_EVENTS = 16;
    private static final int MAX_DISCOVERY_PAGES = 16;
    private static final int MAX_QUERY_ATTEMPTS = 3;
    /** Fast connection interval while setting up; the watch's slow interval saves its battery afterwards. */
    private static final int FAST_SETUP_MS = 20_000;

    private enum Stage { OFFLINE, PAIRING, LINKING, MTU, SERVICES, CCC, IDLE, WRITING, READING }

    private final Context context;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Operation> pending = new ArrayDeque<>();
    private final ArrayDeque<byte[]> bootEvents = new ArrayDeque<>();
    private final BluetoothGattCallback callback = new GattCallbacks();
    private final android.content.SharedPreferences commandCache;
    private final Runnable relaxPriority = this::relaxPriority;

    private Stage stage = Stage.OFFLINE;
    private BluetoothGatt gatt;
    private BluetoothDevice pairingDevice;
    private BluetoothGattCharacteristic commandCharacteristic;
    private BluetoothGattCharacteristic eventCharacteristic;
    private Operation current;
    private Runnable timeout;
    private volatile CommandMap commands;

    WatchLink(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        commandCache = this.context.getSharedPreferences("watch_commands", Context.MODE_PRIVATE);
    }

    /**
     * Connects to a watch. Only a connection the person started may ask Android to pair: an automatic one (after a
     * restart, an update or a dropped link) that finds the watch unpaired stops instead, so two phones never fight
     * over a watch that has just been moved from one to the other.
     */
    void connect(String address, boolean mayPair) {
        main.post(() -> startConnect(address, null, mayPair, false));
    }

    void connect(BluetoothDevice device, boolean mayPair) {
        main.post(() -> startConnect(null, device, mayPair, false));
    }

    /**
     * Leaves Android waiting for a paired watch with no time limit (autoConnect). It links when the watch is back
     * in range, even while the phone sleeps. Never pairs.
     */
    void connectInBackground(String address, BluetoothDevice device) {
        main.post(() -> startConnect(device == null ? address : null, device, false, true));
    }

    static final int NOT_PAIRED = R.string.link_not_paired;

    void close() {
        main.post(() -> stop(DISCONNECTED));
    }

    boolean ready() {
        return commands != null;
    }

    boolean supports(String command) {
        CommandMap snapshot = commands;
        return snapshot != null && snapshot.idFor(command) != null;
    }

    /** The watch's commands and their ids, in the watch's order; empty while not connected. */
    Map<String, Long> commandIds() {
        CommandMap snapshot = commands;
        return snapshot == null ? Map.of() : java.util.Collections.unmodifiableMap(new LinkedHashMap<>(snapshot.byName));
    }

    void send(String command, Object payload) {
        send(command, payload, null);
    }

    /** Reports whether GATT acknowledged the write. */
    void send(String command, Object payload, Consumer<Boolean> onWrite) {
        enqueueCommand(command, payload, false, (success, ignored) -> {
            if (onWrite != null) {
                onWrite.accept(success);
            }
        });
    }

    /**
     * Reads a text from the Device Information service (model number, manufacturer), queued with the commands.
     * Gives null when the watch does not offer it.
     */
    void readDeviceInfo(UUID characteristic, Consumer<String> onReply) {
        main.post(() -> {
            BluetoothGattService service = gatt == null || commands == null ? null : gatt.getService(DEVICE_INFORMATION);
            BluetoothGattCharacteristic target = service == null ? null : service.getCharacteristic(characteristic);
            if (target == null || (target.getProperties() & BluetoothGattCharacteristic.PROPERTY_READ) == 0
                    || pending.size() >= MAX_PENDING) {
                onReply.accept(null);
                return;
            }
            Operation operation = new Operation(null,
                    bytes -> new String(bytes, java.nio.charset.StandardCharsets.UTF_8).replace("\u0000", "").trim(),
                    (ok, value) -> onReply.accept(ok && value instanceof String text && !text.isEmpty() ? text : null));
            operation.target = target;
            operation.label = "device information " + characteristic;
            enqueue(operation);
        });
    }

    void query(String command, Object arg, Consumer<Object> onReply) {
        enqueueCommand(command, arg, true, (success, value) -> onReply.accept(success ? value : null));
    }

    private void enqueueCommand(String command, Object payload, boolean read,
                                BiConsumer<Boolean, Object> completion) {
        main.post(() -> {
            Long id = commands == null ? null : commands.idFor(command);
            if (id == null || pending.size() >= MAX_PENDING) {
                completion.accept(false, null);
                return;
            }
            byte[] packet;
            try {
                packet = read
                        ? MessagePack.encode(java.util.Arrays.asList(id, payload))
                        : MessagePack.encode(java.util.Collections.singletonMap(id, payload));
            } catch (IllegalArgumentException malformed) {
                Log.w(TAG, "The request holds a value the watch does not take.");
                completion.accept(false, null);
                return;
            }
            Log.d(TAG, (read ? "Read " : "Send ") + command + ": " + payload);
            Function<byte[], Object> decoder = read ? reply -> replyValue(command, id, reply) : null;
            Operation operation = new Operation(packet, decoder, completion);
            operation.label = command;
            enqueue(operation);
        });
    }

    private void startConnect(String address, BluetoothDevice discovered, boolean mayPair, boolean background) {
        stop(null);
        if (mayPair) staleBond.reset();
        if (discovered == null && (address == null || !BluetoothAdapter.checkBluetoothAddress(address))) {
            stop(INVALID_ADDRESS);
            return;
        }
        try {
            BluetoothManager manager = context.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                stop(R.string.link_bluetooth_off);
                return;
            }
            BluetoothDevice device = discovered == null ? adapter.getRemoteDevice(address) : discovered;
            savedBond = device.getBondState() == BluetoothDevice.BOND_BONDED;
            if (savedBond) connectGatt(device, background);
            else if (mayPair) startPairing(device);
            else stop(NOT_PAIRED);
        } catch (SecurityException denied) {
            stop(PERMISSION_ERROR);
        } catch (IllegalArgumentException | IllegalStateException unavailable) {
            stop(R.string.link_failed);
        }
    }

    private void startPairing(BluetoothDevice device) {
        stage = Stage.PAIRING;
        pairingDevice = device;
        listener.onState(new Text.Message(PAIRING), false);
        if (device.getBondState() != BluetoothDevice.BOND_BONDING && !device.createBond()) {
            stop(PAIRING_FAILED);
            return;
        }
        awaitPairing(device, android.os.SystemClock.elapsedRealtime() + 60000L, false);
    }

    private void awaitPairing(BluetoothDevice device, long deadline, boolean started) {
        if (stage != Stage.PAIRING || pairingDevice != device) return;
        try {
            int state = device.getBondState();
            if (state == BluetoothDevice.BOND_BONDED) {
                pairingDevice = null;
                connectGatt(device, false);
            } else if (android.os.SystemClock.elapsedRealtime() >= deadline
                    || (started && state == BluetoothDevice.BOND_NONE)) {
                stop(PAIRING_UNFINISHED);
            } else {
                boolean bonding = started || state == BluetoothDevice.BOND_BONDING;
                main.postDelayed(() -> awaitPairing(device, deadline, bonding), 300);
            }
        } catch (SecurityException denied) {
            stop(PERMISSION_ERROR);
        } catch (IllegalStateException unavailable) {
            stop(R.string.link_failed);
        }
    }

    /**
     * Shown when a watch this Android keeps as paired will not link. After the watch is released to another phone,
     * the saved pairing no longer works, and Android does not let an app delete it; the person has to tap Forget.
     */
    static final int STALE_BOND = R.string.link_stale_bond;

    /** A watch that is out of range or asleep stops advertising; a timeout alone does not prove a stale pairing. */
    static final int NO_ANSWER = R.string.link_no_answer;

    /**
     * Whether an attempt that ended with {@code status} may be retried without the person. Any lost or failed link
     * is retried (a write refused because the link has just dropped included); only the ends that need the person
     * stop: a pairing to make or forget, a missing permission, an invalid address. States of an attempt still under
     * way are not ends.
     */
    static boolean retryable(int status) {
        return status != 0 && !java.util.Set.of(CONNECTING, PAIRING, DISCOVERING, WAITING, NOT_PAIRED, STALE_BOND,
                PERMISSION_ERROR, INVALID_ADDRESS, PAIRING_FAILED, PAIRING_UNFINISHED).contains(status);
    }

    /**
     * Whether to connect again when Bluetooth is turned back on, from the status shown at that moment. An attempt
     * already under way is left alone (Android can announce the same change twice), and so are the ends that need
     * the person.
     */
    static boolean resumesWithBluetooth(int status) {
        return status == WAITING || retryable(status);
    }

    /**
     * Bluetooth was turned off. Android forgets the app's link and its background wait without a callback (seen on a
     * Pixel: the app went on saying «connected» over a link that no longer existed), so they end here.
     */
    void bluetoothOff() {
        main.post(() -> {
            if (stage != Stage.OFFLINE) stop(R.string.link_bluetooth_off);
        });
    }

    /** Whether the current attempt uses a pairing Android had saved before, rather than one made just now. */
    private boolean savedBond;
    private final StaleBondDetector staleBond = new StaleBondDetector();

    private void connectGatt(BluetoothDevice device, boolean background) {
        stage = Stage.LINKING;
        listener.onState(new Text.Message(background ? WAITING : CONNECTING), false);
        gatt = device.connectGatt(context, background, callback, BluetoothDevice.TRANSPORT_LE,
                BluetoothDevice.PHY_LE_1M_MASK, main);
        if (gatt == null) stop(R.string.link_failed);
        else if (!background) armTimeout(CONNECT_TIMEOUT_MS, () -> {
            staleBond.reset();
            stop(NO_ANSWER);
        });
    }

    private void beginMtu() {
        cancelTimeout();
        stage = Stage.MTU;
        try {
            // The watch asks for a 500 ms interval; discovery over it takes tens of seconds.
            gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH);
            main.removeCallbacks(relaxPriority);
            main.postDelayed(relaxPriority, FAST_SETUP_MS);
            if (gatt.requestMtu(517)) {
                // A shared Android link can already have an MTU and send no new callback.
                armTimeout(MTU_WAIT_MS, this::discoverServices);
            } else {
                discoverServices();
            }
        } catch (SecurityException denied) {
            stop(PERMISSION_ERROR);
        }
    }

    private void discoverServices() {
        cancelTimeout();
        stage = Stage.SERVICES;
        startGatt(() -> gatt.discoverServices(), R.string.link_services_failed);
    }

    private void subscribe(BluetoothGatt source) {
        cancelTimeout();
        BluetoothGattService service = source.getService(SERVICE);
        commandCharacteristic = service == null ? null : service.getCharacteristic(COMMAND);
        eventCharacteristic = service == null ? null : service.getCharacteristic(EVENTS);
        int commandProperties = BluetoothGattCharacteristic.PROPERTY_WRITE
                | BluetoothGattCharacteristic.PROPERTY_READ;
        if (commandCharacteristic == null || eventCharacteristic == null
                || (commandCharacteristic.getProperties() & commandProperties) != commandProperties) {
            stop(R.string.link_no_service);
            return;
        }

        BluetoothGattDescriptor descriptor = eventCharacteristic.getDescriptor(CCC);
        int eventProperties = eventCharacteristic.getProperties();
        byte[] subscription;
        if ((eventProperties & BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0) {
            subscription = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE;
        } else if ((eventProperties & BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0) {
            subscription = BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
        } else {
            stop(R.string.link_no_events);
            return;
        }
        if (descriptor == null) {
            stop(R.string.link_no_subscription);
            return;
        }
        stage = Stage.CCC;
        startGatt(() -> source.setCharacteristicNotification(eventCharacteristic, true)
                        && writeSubscription(source, descriptor, subscription),
                R.string.link_events_failed);
    }

    private static boolean writeSubscription(BluetoothGatt source, BluetoothGattDescriptor descriptor,
                                             byte[] value) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return source.writeDescriptor(descriptor, value) == BluetoothStatusCodes.SUCCESS;
        }
        return descriptor.setValue(value) && source.writeDescriptor(descriptor);
    }

    /** Keeps the fast connection interval for a while, e.g. while a long vibration plays. */
    void boost(long millis) {
        main.post(() -> {
            if (gatt == null || commands == null) return;
            long until = SystemClock.uptimeMillis() + millis;
            // Asking again while already fast makes the link renegotiate, which stalls writes for a couple of
            // seconds; an active boost is only extended.
            if (!boosted) {
                try {
                    gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH);
                } catch (SecurityException denied) {
                    return;
                }
                boosted = true;
            } else if (until <= boostUntil) {
                return;
            }
            boostUntil = Math.max(boostUntil, until);
            main.removeCallbacks(relaxPriority);
            main.postAtTime(relaxPriority, boostUntil);
        });
    }

    private boolean boosted;
    private long boostUntil;
    private long lastReboost;
    /** Intervals up to this (in 1.25 ms units, 50 ms) count as fast; the Nord's own is about 397 (496 ms). */
    private static final long FAST_INTERVAL_UNITS = 40;
    /** Asking again sooner than this would keep the link renegotiating, which stalls writes. */
    private static final long REBOOST_GAP_MS = 5_000;

    /**
     * A few seconds after the fast interval is granted, the Nord asks for its own ~500 ms interval again (with a
     * slave latency of 4) and reports it with {@code conn_int_change}. Until then the app believed the link was
     * fast, and a write during a boost could take three seconds. While a boost is still wanted, ask again.
     */
    private void watchRelaxed(Object payload) {
        if (!boosted || gatt == null || !(payload instanceof List<?> fields) || fields.isEmpty()
                || !(fields.get(0) instanceof Long interval) || interval <= FAST_INTERVAL_UNITS) return;
        long now = SystemClock.uptimeMillis();
        if (boostUntil - now < 2_000 || now - lastReboost < REBOOST_GAP_MS) return;
        lastReboost = now;
        try {
            gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH);
            Log.d(TAG, "Fast interval asked for again after the watch relaxed it");
        } catch (SecurityException denied) {
            Log.w(TAG, "Bluetooth permission removed during the connection.");
        }
    }

    private void relaxPriority() {
        boosted = false;
        boostUntil = 0;
        if (gatt == null) return;
        try {
            gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_BALANCED);
        } catch (SecurityException denied) {
            Log.w(TAG, "Bluetooth permission removed during the connection.");
        }
    }

    /** Uses the command list saved for this watch, then checks its first page; a mismatch reruns discovery. */
    private void startDiscovery(BluetoothGatt source) {
        String key = cacheKey(source);
        CommandMap cached = key == null ? null : CommandMap.fromJson(commandCache.getString(key, null));
        if (cached == null) {
            listener.onState(new Text.Message(DISCOVERING), false);
            discoverPage(source, new CommandMap(), 0);
            return;
        }
        becomeReady(cached);
        enqueue(new Operation(MessagePack.encodeDiscoveryPage(0), packet -> cached.matchesPage(packet), (ok, matches) -> {
            if (gatt != source || !ok || Boolean.TRUE.equals(matches)) return;
            Log.i(TAG, "Command list changed; discovering again.");
            commandCache.edit().remove(key).apply();
            commands = null;
            listener.onState(new Text.Message(DISCOVERING), false);
            discoverPage(source, new CommandMap(), 0);
        }));
    }

    private void becomeReady(CommandMap discovered) {
        commands = discovered;
        staleBond.reset();
        listener.onState(new Text.Message(R.string.link_connected), true);
        while (!bootEvents.isEmpty()) {
            receive(bootEvents.removeFirst(), false);
        }
    }

    private static String cacheKey(BluetoothGatt source) {
        try {
            return source.getDevice().getAddress();
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    private void discoverPage(BluetoothGatt source, CommandMap discovery, int page) {
        if (page >= MAX_DISCOVERY_PAGES) {
            stop(R.string.link_commands_incomplete);
            return;
        }
        enqueue(new Operation(MessagePack.encodeDiscoveryPage(page), discovery::addPage, (ok, added) -> {
            if (gatt != source) return;
            if (!ok) {
                stop(R.string.link_commands_failed);
            } else if (Boolean.TRUE.equals(added)) {
                discoverPage(source, discovery, page + 1);
            } else if (discovery.byName.isEmpty()) {
                stop(R.string.link_no_commands);
            } else {
                String key = cacheKey(source);
                if (key != null) commandCache.edit().putString(key, discovery.toJson()).apply();
                becomeReady(discovery);
            }
        }));
    }

    private void enqueue(Operation operation) {
        pending.addLast(operation);
        drain();
    }

    private void drain() {
        if (stage == Stage.IDLE && !pending.isEmpty()) {
            current = pending.removeFirst();
            writeCurrent();
        }
    }

    private void writeCurrent() {
        if (current.target != null) {
            // A plain read of another characteristic: nothing to write first.
            current.attempts++;
            readCurrent();
            return;
        }
        stage = Stage.WRITING;
        current.attempts++;
        startGatt(() -> {
            int writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                return gatt.writeCharacteristic(commandCharacteristic, current.packet, writeType)
                        == BluetoothStatusCodes.SUCCESS;
            }
            commandCharacteristic.setWriteType(writeType);
            return commandCharacteristic.setValue(current.packet)
                    && gatt.writeCharacteristic(commandCharacteristic);
        }, R.string.link_write_failed);
    }

    private void readCurrent() {
        stage = Stage.READING;
        // Android assembles a long attribute read before delivering the characteristic callback.
        BluetoothGattCharacteristic source = current.target != null ? current.target : commandCharacteristic;
        startGatt(() -> gatt.readCharacteristic(source),
                R.string.link_read_failed);
    }

    private void startGatt(BooleanSupplier operation, int error) {
        cancelTimeout();
        try {
            if (operation.getAsBoolean()) {
                armTimeout(GATT_TIMEOUT_MS, () -> stop(R.string.link_timeout));
            } else {
                stop(error);
            }
        } catch (SecurityException denied) {
            stop(PERMISSION_ERROR);
        } catch (IllegalStateException unavailable) {
            stop(error);
        }
    }

    private void retryOrFinish() {
        if (current.decoder != null && current.attempts < MAX_QUERY_ATTEMPTS) {
            writeCurrent();
        } else {
            finish(false, null);
        }
    }

    private void finish(boolean success, Object value) {
        cancelTimeout();
        Operation done = current;
        current = null;
        stage = Stage.IDLE;
        done.completion.accept(success, value);
        drain();
    }

    private void readReply(BluetoothGatt source, BluetoothGattCharacteristic characteristic,
                           byte[] value, int status) {
        UUID expected = current == null || current.target == null ? COMMAND : current.target.getUuid();
        if (source != gatt || stage != Stage.READING || !expected.equals(characteristic.getUuid())) {
            return;
        }
        if (status != BluetoothGatt.GATT_SUCCESS) {
            Log.w(TAG, "GATT read: " + status);
            retryOrFinish();
            return;
        }
        Object result;
        try {
            result = current.decoder.apply(value);
        } catch (IllegalArgumentException malformed) {
            retryOrFinish();
            return;
        }
        if (current.label != null) Log.d(TAG, "Reply " + current.label + ": " + result);
        finish(true, result);
    }

    private void notification(BluetoothGatt source, BluetoothGattCharacteristic characteristic,
                              byte[] value) {
        if (source != gatt || !EVENTS.equals(characteristic.getUuid()) || value == null
                || value.length == 0 || value.length > 512) {
            return;
        }
        if (commands == null) {
            if (bootEvents.size() == MAX_BOOT_EVENTS) {
                bootEvents.removeFirst();
            }
            bootEvents.addLast(value.clone());
            return;
        }
        receive(value, true);
    }

    private void receive(byte[] value, boolean allowButton) {
        Map<?, ?> events;
        try {
            events = requireMap(MessagePack.decode(value));
        } catch (IllegalArgumentException malformed) {
            return;
        }
        for (Map.Entry<?, ?> event : events.entrySet()) {
            if (!(event.getKey() instanceof Long id)) continue;
            String name = commands.nameFor(id);
            if (name == null) continue;
            Object payload = event.getValue();
            Log.d(TAG, "Event " + name + ": " + payload);
            if ("conn_int_change".equals(name)) watchRelaxed(payload);
            if ("button".equals(name)) {
                if (allowButton && payload instanceof List<?> fields && fields.size() == 2
                        && fields.get(0) instanceof Long button && fields.get(1) instanceof Long gesture
                        && button >= 0 && button <= Integer.MAX_VALUE
                        && gesture >= 0 && gesture <= Integer.MAX_VALUE) {
                    listener.onButton(button.intValue(), gesture.intValue());
                }
            } else {
                listener.onEvent(name, payload);
            }
        }
    }

    static Object replyValue(String command, long id, byte[] packet) {
        // Some Apex firmware understates the number of fields in its cap value.
        Object value = "cap".equals(command) ? MessagePack.decodeFirst(packet) : MessagePack.decode(packet);
        Map<?, ?> reply = requireMap(value);
        if (reply.size() != 1 || !reply.containsKey(id)) {
            throw new IllegalArgumentException("Reply for another command");
        }
        return reply.get(id);
    }

    private static Map<?, ?> requireMap(Object value) {
        if (value instanceof Map<?, ?> map) {
            return map;
        }
        throw new IllegalArgumentException("Expected a MessagePack map");
    }

    private void armTimeout(long duration, Runnable action) {
        timeout = action;
        main.postDelayed(action, duration);
    }

    private void cancelTimeout() {
        if (timeout != null) {
            main.removeCallbacks(timeout);
            timeout = null;
        }
    }

    private void stop(int reason, Object... args) {
        stop(new Text.Message(reason, args));
    }

    private void stop(Text.Message status) {
        pairingDevice = null;
        main.removeCallbacks(relaxPriority);
        boosted = false;
        boostUntil = 0;
        cancelTimeout();
        BluetoothGatt old = gatt;
        gatt = null;
        commands = null;
        stage = Stage.OFFLINE;
        commandCharacteristic = null;
        eventCharacteristic = null;
        bootEvents.clear();
        List<Operation> abandoned = new ArrayList<>(pending.size() + 1);
        if (current != null) {
            abandoned.add(current);
            current = null;
        }
        abandoned.addAll(pending);
        pending.clear();
        if (old != null) {
            try {
                old.close();
            } catch (SecurityException denied) {
                Log.w(TAG, "Bluetooth permission removed during the connection.");
            }
        }
        if (status != null) {
            listener.onState(status, false);
        }
        for (Operation operation : abandoned) {
            operation.completion.accept(false, null);
        }
    }

    private final class GattCallbacks extends BluetoothGattCallback {
        @Override
        public void onConnectionStateChange(BluetoothGatt source, int status, int newState) {
            if (source != gatt) return;
            if (status != BluetoothGatt.GATT_SUCCESS) {
                if (savedBond && staleBond.failed(status, stage == Stage.LINKING)) stop(STALE_BOND);
                else stop(R.string.link_interrupted, status);
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                stop(DISCONNECTED);
            } else if (newState == BluetoothProfile.STATE_CONNECTED && stage == Stage.LINKING) {
                beginMtu();
            }
        }

        @Override
        public void onMtuChanged(BluetoothGatt source, int mtu, int status) {
            if (source == gatt && stage == Stage.MTU) {
                discoverServices();
            }
        }

        @Override
        public void onServicesDiscovered(BluetoothGatt source, int status) {
            if (source != gatt || stage != Stage.SERVICES) return;
            if (status == BluetoothGatt.GATT_SUCCESS) {
                subscribe(source);
            } else {
                stop(R.string.link_services_status, status);
            }
        }

        @Override
        public void onDescriptorWrite(BluetoothGatt source, BluetoothGattDescriptor descriptor, int status) {
            if (source != gatt || stage != Stage.CCC || !CCC.equals(descriptor.getUuid())
                    || !EVENTS.equals(descriptor.getCharacteristic().getUuid())) {
                return;
            }
            if (status != BluetoothGatt.GATT_SUCCESS) {
                stop(R.string.link_subscription_refused, status);
                return;
            }
            cancelTimeout();
            stage = Stage.IDLE;
            startDiscovery(source);
        }

        @Override
        public void onCharacteristicWrite(BluetoothGatt source, BluetoothGattCharacteristic characteristic,
                                          int status) {
            if (source != gatt || stage != Stage.WRITING || !COMMAND.equals(characteristic.getUuid())) {
                return;
            }
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.w(TAG, "GATT write: " + status);
                retryOrFinish();
                return;
            }
            if (current.label != null) Log.d(TAG, "Written " + current.label);
            if (current.decoder != null) {
                readCurrent();
            } else {
                finish(true, null);
            }
        }

        @Override
        public void onCharacteristicRead(BluetoothGatt source, BluetoothGattCharacteristic characteristic,
                                         byte[] value, int status) {
            readReply(source, characteristic, value, status);
        }

        @Override
        public void onCharacteristicRead(BluetoothGatt source, BluetoothGattCharacteristic characteristic,
                                         int status) {
            readReply(source, characteristic, characteristic.getValue(), status);
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt source, BluetoothGattCharacteristic characteristic,
                                            byte[] value) {
            notification(source, characteristic, value);
        }

        @Override
        public void onCharacteristicChanged(BluetoothGatt source, BluetoothGattCharacteristic characteristic) {
            notification(source, characteristic, characteristic.getValue());
        }
    }

    private static final class Operation {
        final byte[] packet;
        final Function<byte[], Object> decoder;
        final BiConsumer<Boolean, Object> completion;
        /** The command's name, for the log; null for discovery pages. */
        String label;
        /** Set for a plain read of a characteristic other than the command one (Device Information). */
        BluetoothGattCharacteristic target;
        int attempts;

        Operation(byte[] packet, Function<byte[], Object> decoder,
                  BiConsumer<Boolean, Object> completion) {
            this.packet = packet;
            this.decoder = decoder;
            this.completion = completion;
        }
    }

    static final class CommandMap {
        private final Map<String, Long> byName = new LinkedHashMap<>();
        private final Map<Long, String> byId = new LinkedHashMap<>();

        Long idFor(String name) {
            return byName.get(name);
        }

        String nameFor(long id) {
            return byId.get(id);
        }

        String toJson() {
            org.json.JSONObject json = new org.json.JSONObject();
            try {
                for (Map.Entry<String, Long> entry : byName.entrySet()) json.put(entry.getKey(), entry.getValue());
            } catch (org.json.JSONException error) {
                throw new IllegalStateException(error);
            }
            return json.toString();
        }

        static CommandMap fromJson(String text) {
            if (text == null || text.isEmpty()) return null;
            try {
                org.json.JSONObject json = new org.json.JSONObject(text);
                CommandMap map = new CommandMap();
                for (java.util.Iterator<String> names = json.keys(); names.hasNext(); ) {
                    String name = names.next();
                    long id = json.getLong(name);
                    if (map.byId.containsKey(id)) return null;
                    map.byName.put(name, id);
                    map.byId.put(id, name);
                }
                return map.byName.isEmpty() ? null : map;
            } catch (org.json.JSONException corrupted) {
                return null;
            }
        }

        /** True when every command of a discovery page has the same identifier as in this map. */
        boolean matchesPage(byte[] packet) {
            Map<?, ?> reply = requireMap(MessagePack.decode(packet));
            // Another app on the same link can answer in between: that is a wrong reply, not a changed watch.
            if (reply.size() != 1 || !(reply.get(0L) instanceof Map<?, ?> page) || page.isEmpty()) {
                throw new IllegalArgumentException("Reply for another request");
            }
            for (Map.Entry<?, ?> entry : page.entrySet()) {
                if (!(entry.getKey() instanceof Long id) || !(entry.getValue() instanceof String name)
                        || !id.equals(byName.get(name))) return false;
            }
            return true;
        }

        boolean addPage(byte[] packet) {
            Map<?, ?> reply = requireMap(MessagePack.decode(packet));
            if (reply.isEmpty()) return false;
            if (reply.size() != 1 || !reply.containsKey(0L)) {
                throw new IllegalArgumentException("Reply for another command page");
            }
            if (reply.get(0L) == null) return false;
            Map<?, ?> page = requireMap(reply.get(0L));
            Map<Long, String> additions = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : page.entrySet()) {
                if (!(entry.getKey() instanceof Long id) || id < 0
                        || !(entry.getValue() instanceof String name) || name.trim().isEmpty()) {
                    throw new IllegalArgumentException("Invalid command");
                }
                String existingName = byId.get(id);
                Long existingId = byName.get(name);
                if (existingName != null && !existingName.equals(name)
                        || existingId != null && !existingId.equals(id)
                        || additions.containsValue(name)) {
                    throw new IllegalArgumentException("Command repeated with a different id or name");
                }
                if (existingName == null) {
                    additions.put(id, name);
                }
            }
            additions.forEach((id, name) -> {
                byId.put(id, name);
                byName.put(name, id);
            });
            return !additions.isEmpty();
        }
    }
}
