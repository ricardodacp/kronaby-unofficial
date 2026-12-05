package pt.ricardo.pulsowatch;

import android.content.Context;
import android.content.pm.PackageManager;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.InsertRecordsResponse;
import android.health.connect.datatypes.Metadata;
import android.health.connect.datatypes.Record;
import android.health.connect.datatypes.StepsRecord;
import android.os.Build;
import android.os.OutcomeReceiver;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Sends the watch's daily step counts to Health Connect (Android 14 and later, the platform API). Each day is one
 * record from midnight to the end of the day (to now for today) with a stable id per watch and day and the export
 * time as its version, so sending again replaces the day instead of adding to it.
 */
final class HealthExport {
    static final String PERMISSION = "android.permission.health.WRITE_STEPS";
    static final int DAYS = 7;

    private HealthExport() { }

    static boolean available(Context context) {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && context.getSystemService(HealthConnectManager.class) != null;
    }

    static boolean allowed(Context context) {
        return context.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    /** The last {@link #DAYS} days with a reading, today included. Only offered where {@link #available} holds. */
    @android.annotation.TargetApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    static void export(Context context, String watch, StepHistory history, Consumer<String> done) {
        HealthConnectManager health = context.getSystemService(HealthConnectManager.class);
        if (health == null) {
            done.accept("O Health Connect não está disponível neste telemóvel");
            return;
        }
        ZoneId zone = ZoneId.systemDefault();
        ZonedDateTime now = ZonedDateTime.now(zone);
        List<Record> records = new ArrayList<>();
        for (int back = 0; back < DAYS; back++) {
            LocalDate date = now.toLocalDate().minusDays(back);
            Integer steps = history.steps(watch, date);
            if (steps == null || steps < 0) continue;
            ZonedDateTime start = date.atStartOfDay(zone);
            ZonedDateTime end = back == 0 ? now : date.plusDays(1).atStartOfDay(zone).minusNanos(1_000_000);
            if (!end.isAfter(start)) continue;
            Metadata metadata = new Metadata.Builder()
                    .setClientRecordId("kronaby-steps-" + Integer.toHexString(watch.hashCode()) + "-" + date)
                    .setClientRecordVersion(now.toInstant().toEpochMilli()).build();
            records.add(new StepsRecord.Builder(metadata, start.toInstant(), end.toInstant(), steps)
                    .setStartZoneOffset(start.getOffset()).setEndZoneOffset(end.getOffset()).build());
        }
        if (records.isEmpty()) {
            done.accept("Ainda não há passos para enviar");
            return;
        }
        int count = records.size();
        health.insertRecords(records, context.getMainExecutor(), new OutcomeReceiver<InsertRecordsResponse, HealthConnectException>() {
            @Override public void onResult(InsertRecordsResponse response) {
                done.accept(count == 1 ? "1 dia enviado para o Health Connect" : count + " dias enviados para o Health Connect");
            }

            @Override public void onError(HealthConnectException error) {
                done.accept("O Health Connect recusou os passos");
            }
        });
    }

    /** Health Connect opens this to show why the app asks for step data; required for the permission to be offered. */
    public static final class Privacy extends android.app.Activity {
        @Override protected void onCreate(android.os.Bundle state) {
            super.onCreate(state);
            new android.app.AlertDialog.Builder(this).setTitle("Passos para o Health Connect")
                    .setMessage("O Kronaby só escreve no Health Connect: os passos diários que o relógio contou, quando tocas em "
                            + "«Enviar para o Health Connect». Não lê dados de saúde nem os envia para outro sítio.")
                    .setPositiveButton("OK", (d, w) -> finish()).setOnCancelListener(d -> finish()).show();
        }
    }
}
