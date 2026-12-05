package pt.ricardo.pulsowatch;

import android.os.Handler;
import android.os.Looper;
import java.time.LocalDate;
import java.time.ZoneId;

final class WatchActivity {
    private static final long SYNC_INTERVAL = 30 * 60_000L;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final WatchLink link;
    private final StepHistory history;
    private final Runnable changed;
    private final Runnable periodic = () -> sync(false);
    private String watch;
    private int generation;
    private boolean syncing;
    private String status = "";

    WatchActivity(WatchLink link, StepHistory history, Runnable changed) {
        this.link = link;
        this.history = history;
        this.changed = changed;
    }

    void connected(String watch) {
        disconnected();
        this.watch = watch;
        if (canSync()) main.postDelayed(() -> sync(true), 5000);
    }

    void disconnected() {
        main.removeCallbacksAndMessages(null);
        generation++;
        watch = null;
        syncing = false;
        status = "";
    }

    boolean canSync() {
        return watch != null && link.ready() && link.supports("steps_day");
    }

    boolean syncing() { return syncing; }
    String status() { return status; }

    void event(Object payload) {
        if (watch == null) return;
        LocalDate today = LocalDate.now();
        Integer count = StepHistory.decode(payload, today);
        if (count != null && history.save(watch, today, count, true)) changed.run();
    }

    void sync(boolean includeHistory) {
        if (!canSync() || syncing) return;
        main.removeCallbacksAndMessages(null);
        syncing = true;
        status = "A ler os passos do relógio…";
        changed.run();
        ZoneId zone = ZoneId.systemDefault();
        read(++generation, zone, LocalDate.now(zone), 0,
                includeHistory ? StepHistory.WATCH_HISTORY_DAYS : 0, 0);
    }

    private void read(int request, ZoneId zone, LocalDate today, int offset, int lastOffset, int received) {
        LocalDate date = today.minusDays(offset);
        link.query("steps_day", offset, payload -> {
            if (request != generation || watch == null) return;
            if (!zone.equals(ZoneId.systemDefault()) || !today.equals(LocalDate.now(zone))) {
                finish("A data mudou. A tentar novamente.");
                main.post(periodic);
                return;
            }
            Integer count = StepHistory.decode(payload, date);
            if (count != null) history.save(watch, date, count, offset == 0);
            else android.util.Log.i("ChronabyService", "Passos de há " + offset + " dias não aceites: " + payload);
            int total = received + (count == null ? 0 : 1);
            if (offset < lastOffset) {
                main.post(() -> {
                    if (request == generation) read(request, zone, today, offset + 1, lastOffset, total);
                });
            } else {
                finish(total == 0 ? "O relógio não devolveu passos válidos."
                        : total <= lastOffset ? "Alguns dias não estavam disponíveis no relógio."
                        : "Sincronizado às " + java.time.LocalTime.now().format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")));
            }
        });
    }

    private void finish(String message) {
        syncing = false;
        status = message;
        main.removeCallbacks(periodic);
        main.postDelayed(periodic, SYNC_INTERVAL);
        changed.run();
    }
}
