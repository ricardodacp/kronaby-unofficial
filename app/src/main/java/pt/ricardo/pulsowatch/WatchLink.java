package pt.ricardo.pulsowatch;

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
        void onState(String status, boolean ready);
        void onButton(int button, int gesture);
        void onEvent(String command, Object payload);
    }

    static final String CONNECTING = "A ligar ao relógio…";
    static final String PAIRING = "A aguardar o emparelhamento do Android…";
    static final String DISCOVERING = "A descobrir os comandos do relógio…";
    static final String WAITING = "À espera do relógio. Volta a ligar quando estiver perto";

    private static final String TAG = "ChronabyLink";
    private static final String DISCONNECTED = "Relógio desligado";
    private static final String PERMISSION_ERROR = "A app precisa de permissão de Bluetooth";
    private static final String INVALID_ADDRESS = "Seleciona um relógio Bluetooth válido";
    private static final String PAIRING_FAILED = "Coloca o relógio perto do telemóvel e prime a coroa para emparelhar";
    private static final String PAIRING_UNFINISHED = "Emparelhamento por concluir. Prime a coroa e tenta novamente";
    private static final UUID SERVICE = UUID.fromString("6e406d41-b5a3-f393-e0a9-e6414d494e41");
    private static final UUID COMMAND = UUID.fromString("6e401980-b5a3-f393-e0a9-e6414d494e41");
    private static final UUID EVENTS = UUID.fromString("6e401981-b5a3-f393-e0a9-e6414d494e41");
    private static final UUID CCC = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb");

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

    static final String NOT_PAIRED = "O relógio não está emparelhado com este telemóvel. Toca em Ligar relógio e prime a coroa";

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
                Log.w(TAG, "O pedido contém um valor que o relógio não recebe.");
                completion.accept(false, null);
                return;
            }
            Function<byte[], Object> decoder = read ? reply -> replyValue(command, id, reply) : null;
            enqueue(new Operation(packet, decoder, completion));
        });
    }

    private void startConnect(String address, BluetoothDevice discovered, boolean mayPair, boolean background) {
        stop(null);
        if (discovered == null && (address == null || !BluetoothAdapter.checkBluetoothAddress(address))) {
            stop(INVALID_ADDRESS);
            return;
        }
        try {
            BluetoothManager manager = context.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter = manager == null ? null : manager.getAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                stop("Ativa o Bluetooth para ligar ao relógio");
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
            stop("Não foi possível ligar ao relógio");
        }
    }

    private void startPairing(BluetoothDevice device) {
        stage = Stage.PAIRING;
        pairingDevice = device;
        listener.onState(PAIRING, false);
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
            stop("Não foi possível ligar ao relógio");
        }
    }

    /**
     * Shown when a watch this Android keeps as paired will not link. After the watch is released to another phone,
     * the saved pairing no longer works, and Android does not let an app delete it; the person has to tap Forget.
     */
    static final String STALE_BOND = "Este Android ainda guarda o emparelhamento antigo. Em Bluetooth, escolhe Esquecer no Kronaby e liga outra vez";

    /** A watch that is out of range or asleep stops advertising; a timeout alone does not prove a stale pairing. */
    static final String NO_ANSWER = "O relógio não respondeu. Prime a coroa para o acordar";

    /**
     * Whether an attempt that ended with {@code status} may be retried without the person. Any lost or failed link
     * is retried (a write refused because the link has just dropped included); only the ends that need the person
     * stop: a pairing to make or forget, a missing permission, an invalid address. States of an attempt still under
     * way are not ends.
     */
    static boolean retryable(String status) {
        return status != null && !java.util.Set.of(CONNECTING, PAIRING, DISCOVERING, WAITING, NOT_PAIRED, STALE_BOND,
                PERMISSION_ERROR, INVALID_ADDRESS, PAIRING_FAILED, PAIRING_UNFINISHED).contains(status);
    }

    /** Whether the current attempt uses a pairing Android had saved before, rather than one made just now. */
    private boolean savedBond;

    private void connectGatt(BluetoothDevice device, boolean background) {
        stage = Stage.LINKING;
        listener.onState(background ? WAITING : CONNECTING, false);
        gatt = device.connectGatt(context, background, callback, BluetoothDevice.TRANSPORT_LE,
                BluetoothDevice.PHY_LE_1M_MASK, main);
        if (gatt == null) stop("Não foi possível ligar ao relógio");
        else if (!background) armTimeout(CONNECT_TIMEOUT_MS, () -> stop(NO_ANSWER));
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
        startGatt(() -> gatt.discoverServices(), "Não foi possível procurar os serviços");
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
            stop("O dispositivo não disponibiliza o serviço de relógio compatível");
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
            stop("O relógio não disponibiliza eventos por Bluetooth");
            return;
        }
        if (descriptor == null) {
            stop("O relógio não disponibiliza a inscrição nos eventos");
            return;
        }
        stage = Stage.CCC;
        startGatt(() -> source.setCharacteristicNotification(eventCharacteristic, true)
                        && writeSubscription(source, descriptor, subscription),
                "Não foi possível ativar os eventos do relógio");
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

    private void relaxPriority() {
        boosted = false;
        boostUntil = 0;
        if (gatt == null) return;
        try {
            gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_BALANCED);
        } catch (SecurityException denied) {
            Log.w(TAG, "Permissão Bluetooth removida durante a ligação.");
        }
    }

    /** Uses the command list saved for this watch, then checks its first page; a mismatch reruns discovery. */
    private void startDiscovery(BluetoothGatt source) {
        String key = cacheKey(source);
        CommandMap cached = key == null ? null : CommandMap.fromJson(commandCache.getString(key, null));
        if (cached == null) {
            listener.onState(DISCOVERING, false);
            discoverPage(source, new CommandMap(), 0);
            return;
        }
        becomeReady(cached);
        enqueue(new Operation(MessagePack.encodeDiscoveryPage(0), packet -> cached.matchesPage(packet), (ok, matches) -> {
            if (gatt != source || !ok || Boolean.TRUE.equals(matches)) return;
            Log.i(TAG, "Lista de comandos mudou; a descobrir de novo.");
            commandCache.edit().remove(key).apply();
            commands = null;
            listener.onState(DISCOVERING, false);
            discoverPage(source, new CommandMap(), 0);
        }));
    }

    private void becomeReady(CommandMap discovered) {
        commands = discovered;
        listener.onState("Relógio ligado", true);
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
            stop("A lista de comandos do relógio está incompleta");
            return;
        }
        enqueue(new Operation(MessagePack.encodeDiscoveryPage(page), discovery::addPage, (ok, added) -> {
            if (gatt != source) return;
            if (!ok) {
                stop("Não foi possível ler os comandos do relógio");
            } else if (Boolean.TRUE.equals(added)) {
                discoverPage(source, discovery, page + 1);
            } else if (discovery.byName.isEmpty()) {
                stop("O relógio não forneceu comandos");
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
        }, "Não foi possível escrever no relógio");
    }

    private void readCurrent() {
        stage = Stage.READING;
        // Android assembles a long attribute read before delivering the characteristic callback.
        startGatt(() -> gatt.readCharacteristic(commandCharacteristic),
                "Não foi possível ler a resposta do relógio");
    }

    private void startGatt(BooleanSupplier operation, String error) {
        cancelTimeout();
        try {
            if (operation.getAsBoolean()) {
                armTimeout(GATT_TIMEOUT_MS, () -> stop("O relógio demorou demasiado a responder"));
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
        if (source != gatt || stage != Stage.READING || !COMMAND.equals(characteristic.getUuid())) {
            return;
        }
        if (status != BluetoothGatt.GATT_SUCCESS) {
            Log.w(TAG, "Leitura GATT: " + status);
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
            throw new IllegalArgumentException("Resposta para outro comando");
        }
        return reply.get(id);
    }

    private static Map<?, ?> requireMap(Object value) {
        if (value instanceof Map<?, ?> map) {
            return map;
        }
        throw new IllegalArgumentException("Esperava-se um mapa MessagePack");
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

    private void stop(String status) {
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
                Log.w(TAG, "Permissão Bluetooth removida durante a ligação.");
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
                // A saved pairing that the watch has forgotten fails to establish the link (0x3E), or on authentication.
                boolean stale = savedBond && (status == 5 || status == 137 || (stage == Stage.LINKING && status == 62));
                stop(stale ? STALE_BOND : "Ligação Bluetooth interrompida (" + status + ")");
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
                stop("Não foi possível ler os serviços Bluetooth (" + status + ")");
            }
        }

        @Override
        public void onDescriptorWrite(BluetoothGatt source, BluetoothGattDescriptor descriptor, int status) {
            if (source != gatt || stage != Stage.CCC || !CCC.equals(descriptor.getUuid())
                    || !EVENTS.equals(descriptor.getCharacteristic().getUuid())) {
                return;
            }
            if (status != BluetoothGatt.GATT_SUCCESS) {
                stop("O relógio recusou a inscrição nos eventos (" + status + ")");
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
                Log.w(TAG, "Escrita GATT: " + status);
                retryOrFinish();
            } else if (current.decoder != null) {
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
                throw new IllegalArgumentException("Resposta para outro pedido");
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
                throw new IllegalArgumentException("Resposta para outra página de comandos");
            }
            if (reply.get(0L) == null) return false;
            Map<?, ?> page = requireMap(reply.get(0L));
            Map<Long, String> additions = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : page.entrySet()) {
                if (!(entry.getKey() instanceof Long id) || id < 0
                        || !(entry.getValue() instanceof String name) || name.trim().isEmpty()) {
                    throw new IllegalArgumentException("Comando inválido");
                }
                String existingName = byId.get(id);
                Long existingId = byName.get(name);
                if (existingName != null && !existingName.equals(name)
                        || existingId != null && !existingId.equals(id)
                        || additions.containsValue(name)) {
                    throw new IllegalArgumentException("Comando repetido com identificador ou nome diferente");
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
