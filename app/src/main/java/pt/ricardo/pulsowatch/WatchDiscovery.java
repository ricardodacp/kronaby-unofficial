package pt.ricardo.pulsowatch;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.bluetooth.le.BluetoothLeScanner;
import android.bluetooth.le.ScanCallback;
import android.bluetooth.le.ScanResult;
import android.bluetooth.le.ScanSettings;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelUuid;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;

@SuppressLint("MissingPermission")
final class WatchDiscovery {
    private static final ParcelUuid WATCH_SERVICE = ParcelUuid.fromString("6e406d41-b5a3-f393-e0a9-e6414d494e41");
    record Device(String name, BluetoothDevice device, boolean bonded) {}

    private final BluetoothAdapter adapter;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final BiConsumer<List<Device>, String> onUpdate;
    private final LinkedHashMap<String, Device> found = new LinkedHashMap<>();
    private BluetoothLeScanner scanner;
    private final Runnable timeout = () -> { close(); report("Pesquisa concluída"); };
    private final ScanCallback callback = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult result) { main.post(() -> accept(result)); }
        @Override public void onScanFailed(int code) { main.post(() -> { close(); report("Pesquisa indisponível (" + code + ")"); }); }
    };

    WatchDiscovery(Context context, BiConsumer<List<Device>, String> onUpdate) {
        BluetoothManager manager = context.getSystemService(BluetoothManager.class);
        adapter = manager == null ? null : manager.getAdapter();
        this.onUpdate = onUpdate;
    }

    void start() {
        if (adapter == null || !adapter.isEnabled()) { report("Liga o Bluetooth para procurar o relógio."); return; }
        for (BluetoothDevice device : adapter.getBondedDevices()) {
            String name = device.getName();
            // Some bonded watches leave the advertised name or service empty.
            if (device.getType() != BluetoothDevice.DEVICE_TYPE_CLASSIC && looksLikeWatch(name)) add(device, name, true);
        }
        scanner = adapter.getBluetoothLeScanner();
        if (scanner == null) { report("Bluetooth LE indisponível."); return; }
        scanner.startScan(List.of(), new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), callback);
        main.postDelayed(timeout, 30000);
        report("A procurar durante 30 segundos…");
    }

    private void accept(ScanResult result) {
        if (scanner == null) return;
        var record = result.getScanRecord();
        if (record == null) return;
        List<ParcelUuid> services = record.getServiceUuids();
        String name = record.getDeviceName();
        if (name == null) name = result.getDevice().getName();
        if (result.isConnectable() && ((services != null && services.contains(WATCH_SERVICE)) || looksLikeWatch(name))) {
            if (add(result.getDevice(), name, result.getDevice().getBondState() == BluetoothDevice.BOND_BONDED)) {
                report("A procurar relógios…");
            }
        }
    }

    private boolean looksLikeWatch(String name) {
        String normalized = name == null ? "" : name.toLowerCase(Locale.ROOT);
        return normalized.contains("kronaby") || normalized.equals("nord") || normalized.startsWith("nord ")
                || normalized.startsWith("jaguar ") || normalized.startsWith("festina ") || normalized.startsWith("lotus ");
    }

    private boolean add(BluetoothDevice device, String name, boolean bonded) {
        String address = device.getAddress();
        Device next = new Device(name == null || name.isBlank() ? "Relógio Kronaby compatível" : name, device, bonded);
        return !next.equals(found.put(address, next));
    }

    private void report(String status) { onUpdate.accept(new ArrayList<>(found.values()), status); }

    void close() {
        main.removeCallbacks(timeout);
        if (scanner != null) {
            try { scanner.stopScan(callback); } catch (IllegalStateException | SecurityException ignored) { }
            scanner = null;
        }
    }
}
