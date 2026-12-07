package io.github.ricardodacp.kronabyunofficial;

import static org.junit.Assert.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class WatchProtocolTest {
    /** The command list a Nord (firmware 20180515.01, device name Garbo) gave on 2026-12-07. */
    private static final List<String> SEKEL = List.of("map_cmd", "alarm", "alert", "alert_assign", "ancs_activity",
            "ancs_filter", "ancs_misuse", "auto_edst", "button", "button_lock", "call", "cap", "comp_btn", "comp_def",
            "complications", "config_base", "config_debug", "conn_int_change", "crash", "datetime", "daylight",
            "debug_apperror", "debug_hardfault", "debug_watchdog", "dfu_ready", "diag_event", "dice", "disp_img", "dnd",
            "dump_uart", "error", "factory_reset", "fastmode", "forget_device", "gmt_watch_tz", "id_apperror", "id_error",
            "id_forced_hardfault", "id_hardfault", "map_buildinfo", "map_diag", "map_diag_event", "map_error",
            "map_settings", "measure", "newyear", "onboarding_done", "periodic", "postmortem", "recalibrate",
            "recalibrate_move", "remote_data", "remote_data_config", "rssi", "settings", "status_buildinfo",
            "status_buildinfo_bl", "status_crash", "status_diag", "stepper_delay", "stepper_exec_predef", "stepper_goto",
            "steps_day", "steps_hour", "steps_now", "steps_target", "stillness", "stopwatch", "test", "test_coil",
            "test_fcte", "timer", "timezone", "timezone2", "timezone3", "triggers", "upgrade_occurred", "vbat", "vbat_sim",
            "vibrator_config", "vibrator_end", "vibrator_start", "weekly_sync");

    @Test public void everyCommandOfARealWatchHasAnEntry() {
        for (String name : SEKEL) {
            WatchProtocol.Command command = WatchProtocol.describe(name);
            assertEquals(name, command.name());
            assertFalse(name, Text.get(command.description()).isEmpty());
        }
        assertEquals(R.string.cmd_unknown, WatchProtocol.describe("something_new").description());
    }

    @Test public void readsNeverTouchCommandsThatChangeOrBreakTheWatch() {
        for (String risky : List.of("forget_device", "factory_reset", "crash", "dfu_ready", "test", "vbat_sim",
                "debug_hardfault", "id_forced_hardfault", "onboarding_done", "triggers", "recalibrate")) {
            assertFalse(risky, WatchProtocol.readable(risky));
        }
        assertTrue(WatchProtocol.readable("status_buildinfo"));
    }

    @Test public void namesErrorCodes() {
        assertEquals("INVALID_ARGUMENT", WatchProtocol.errorName(2L));
        assertEquals("BATTERY_OK", WatchProtocol.errorName(22L));
        assertNull(WatchProtocol.errorName(99L));
        assertNull(WatchProtocol.errorName("2"));
    }

    @Test public void labelsBuildInfoWithTheWatchsOwnNames() {
        // map_buildinfo and status_buildinfo as the Nord answered them.
        Map<Object, Object> names = new LinkedHashMap<>(Map.of(83L, "build_date", 87L, "fw_version", 85L, "device_name"));
        Map<Object, Object> reply = new LinkedHashMap<>();
        reply.put(87L, "20180515.01");
        reply.put(85L, "Garbo");
        Map<Long, String> labels = WatchProtocol.labels(names);
        assertEquals("20180515.01", WatchProtocol.field(reply, labels, "fw_version"));
        assertEquals("fw_version (87): \"20180515.01\"\ndevice_name (85): \"Garbo\"", WatchProtocol.format(reply, labels));
        assertEquals(labels, WatchProtocol.labels(Map.of("build_date", 83L, "fw_version", 87L, "device_name", 85L)));
        assertEquals("[1, nil, {2: [3]}]", WatchProtocol.format(java.util.Arrays.asList(1L, null, Map.of(2L, List.of(3L))), Map.of()));
    }

    @Test public void modelReferencesNameTheirFamily() {
        assertEquals("Kronaby Nord", WatchModels.name("A1000-1610"));
        assertEquals("Kronaby Nord", WatchModels.name(" a10001610 "));
        assertEquals("Kronaby Apex", WatchModels.name("A1000-0729"));
        assertEquals("Kronaby Sekel", WatchModels.name("A1000-3122"));
        assertEquals("Kronaby Carat", WatchModels.name("A1000-0717"));
        assertNull(WatchModels.name("A1000-1609"));
        assertNull(WatchModels.name("B1000-1610"));
        assertNull(WatchModels.name(null));
    }

    @Test public void portugueseVibrationKeysSavedBeforeStillWork() {
        assertEquals(Vibration.parse("heart"), Vibration.parse("coracao"));
        assertEquals(Vibration.parse("short"), Vibration.parse("curta"));
        assertEquals("heart", Vibration.canonical("Coração"));
        assertEquals("Heartbeat", Vibration.describe("coracao"));
        assertTrue(WatchTools.isShow("mostrar"));
        assertTrue(WatchTools.isShow("show"));
    }

    @Test public void triggerModeRepliesCompareAsNumbers() {
        assertEquals(List.of(0L, 0L), WatchProtocol.numbers(List.of(0, 0)));
        assertEquals(List.of(1L, 1L), WatchProtocol.numbers(List.of((byte) 1, 1L)));
        assertNull(WatchProtocol.numbers(null));
        assertNull(WatchProtocol.numbers(List.of("0", 0)));
    }
}
