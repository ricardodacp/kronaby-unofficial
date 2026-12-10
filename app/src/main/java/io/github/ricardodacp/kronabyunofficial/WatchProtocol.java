package io.github.ricardodacp.kronabyunofficial;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every command a Kronaby can list in its {@code map_cmd} reply, what it does and how this app uses it. Sources: the
 * commands seen on a Nord and an Apex, github.com/victorcrimea/kronaby (protocol reference) and
 * github.com/jonassjoh/kronaby (BLE observations). Command ids differ between firmwares, so the app only ever uses
 * the names; the ids come from each watch at connection time.
 */
final class WatchProtocol {
    /** How the app uses a command. */
    enum Use {
        /** The app sends it or listens to it. */
        APP(R.string.protocol_use_app),
        /** Only read, from the Watch commands screen. */
        READ(R.string.protocol_use_read),
        /** Not used: unknown, for the factory, for debugging or too risky. */
        NONE(R.string.protocol_use_none);

        final int label;

        Use(int label) { this.label = label; }
    }

    record Command(String name, int description, Use use) { }

    private static final Map<String, Command> KNOWN = new LinkedHashMap<>();

    private static void add(String name, int description, Use use) {
        KNOWN.put(name, new Command(name, description, use));
    }

    static {
        add("map_cmd", R.string.cmd_map_cmd, Use.APP);
        add("onboarding_done", R.string.cmd_onboarding_done, Use.APP);
        add("config_base", R.string.cmd_config_base, Use.APP);
        add("status_buildinfo", R.string.cmd_status_buildinfo, Use.APP);
        add("status_buildinfo_bl", R.string.cmd_status_buildinfo_bl, Use.READ);
        add("status_crash", R.string.cmd_status_crash, Use.READ);
        add("status_diag", R.string.cmd_status_diag, Use.READ);
        add("cap", R.string.cmd_cap, Use.APP);
        add("fastmode", R.string.cmd_fastmode, Use.NONE);
        add("id_apperror", R.string.cmd_debug_only, Use.NONE);
        add("id_error", R.string.cmd_debug_only, Use.NONE);
        add("id_hardfault", R.string.cmd_debug_only, Use.NONE);
        add("id_forced_hardfault", R.string.cmd_debug_only, Use.NONE);
        add("crash", R.string.cmd_crash, Use.NONE);
        add("map_error", R.string.cmd_map_error, Use.READ);
        add("map_buildinfo", R.string.cmd_map_buildinfo, Use.APP);
        add("map_diag", R.string.cmd_map_diag, Use.READ);
        add("map_settings", R.string.cmd_map_settings, Use.READ);
        add("map_diag_event", R.string.cmd_map_diag_event, Use.READ);
        add("error", R.string.cmd_error, Use.APP);
        add("datetime", R.string.cmd_datetime, Use.APP);
        add("weekly_sync", R.string.cmd_unknown, Use.NONE);
        add("periodic", R.string.cmd_unknown, Use.NONE);
        add("forget_device", R.string.cmd_forget_device, Use.NONE);
        add("conn_int_change", R.string.cmd_conn_int_change, Use.APP);
        add("rssi", R.string.cmd_rssi, Use.READ);
        add("postmortem", R.string.cmd_debug_only, Use.NONE);
        add("dump_uart", R.string.cmd_debug_only, Use.NONE);
        add("settings", R.string.cmd_settings, Use.READ);
        add("diag_event", R.string.cmd_diag_event, Use.NONE);
        add("vbat", R.string.cmd_vbat, Use.READ);
        add("vbat_sim", R.string.cmd_vbat_sim, Use.NONE);
        add("upgrade_occurred", R.string.cmd_unknown, Use.NONE);
        add("button", R.string.cmd_button, Use.APP);
        add("button_lock", R.string.cmd_unknown, Use.NONE);
        add("triggers", R.string.cmd_triggers, Use.APP);
        add("btn_trigger", R.string.cmd_unknown, Use.NONE);
        add("btn_feature", R.string.cmd_unknown, Use.NONE);
        add("dnd", R.string.cmd_dnd, Use.APP);
        add("daylight", R.string.cmd_unknown, Use.NONE);
        add("auto_edst", R.string.cmd_unknown, Use.NONE);
        add("dfu_ready", R.string.cmd_dfu_ready, Use.NONE);
        add("config_debug", R.string.cmd_debug_only, Use.NONE);
        add("debug_hardfault", R.string.cmd_debug_only, Use.NONE);
        add("debug_apperror", R.string.cmd_debug_only, Use.NONE);
        add("debug_watchdog", R.string.cmd_debug_only, Use.NONE);
        add("debug_disconnect", R.string.cmd_debug_only, Use.NONE);
        add("debug_rssi", R.string.cmd_debug_only, Use.NONE);
        add("test", R.string.cmd_factory_test, Use.NONE);
        add("test_coil", R.string.cmd_factory_test, Use.NONE);
        add("test_fcte", R.string.cmd_factory_test, Use.NONE);
        add("factory_reset", R.string.cmd_factory_reset, Use.NONE);
        add("alarm", R.string.cmd_alarm, Use.APP);
        add("alert_assign", R.string.cmd_alert_assign, Use.APP);
        add("alert", R.string.cmd_alert, Use.NONE);
        add("ancs_filter", R.string.cmd_ancs, Use.NONE);
        add("ancs_misuse", R.string.cmd_ancs, Use.NONE);
        add("ancs_activity", R.string.cmd_ancs, Use.NONE);
        add("call", R.string.cmd_call, Use.NONE);
        add("comp_def", R.string.cmd_comp_def, Use.APP);
        add("comp_btn", R.string.cmd_comp_btn, Use.APP);
        add("complications", R.string.cmd_complications, Use.READ);
        add("timezone", R.string.cmd_timezone, Use.APP);
        add("timezone2", R.string.cmd_timezone_extra, Use.NONE);
        add("timezone3", R.string.cmd_timezone_extra, Use.NONE);
        add("gmt_watch_tz", R.string.cmd_unknown, Use.NONE);
        add("remote_data", R.string.cmd_remote_data, Use.APP);
        add("remote_data_config", R.string.cmd_unknown, Use.NONE);
        add("stopwatch", R.string.cmd_stopwatch, Use.READ);
        add("timer", R.string.cmd_timer, Use.READ);
        add("newyear", R.string.cmd_unknown, Use.NONE);
        add("dice", R.string.cmd_dice, Use.READ);
        add("disp_img", R.string.cmd_unknown, Use.NONE);
        add("measure", R.string.cmd_unknown, Use.NONE);
        add("stepper_goto", R.string.cmd_stepper_goto, Use.NONE);
        add("stepper_delay", R.string.cmd_unknown, Use.NONE);
        add("stepper_exec_predef", R.string.cmd_unknown, Use.NONE);
        add("recalibrate", R.string.cmd_recalibrate, Use.APP);
        add("recalibrate_move", R.string.cmd_recalibrate_move, Use.APP);
        add("recalibrate_hand", R.string.cmd_recalibrate_hand, Use.APP);
        add("steps_target", R.string.cmd_steps_target, Use.APP);
        add("stillness", R.string.cmd_stillness, Use.APP);
        add("steps_now", R.string.cmd_steps_now, Use.APP);
        add("steps_day", R.string.cmd_steps_day, Use.APP);
        add("steps_hour", R.string.cmd_steps_hour, Use.NONE);
        add("vibrator_start", R.string.cmd_vibrator_start, Use.APP);
        add("vibrator_end", R.string.cmd_vibrator_end, Use.APP);
        add("vibrator_config", R.string.cmd_vibrator_config, Use.APP);
    }

    /**
     * Commands the Watch commands screen may read. A read is the paged GET ([id, args]), which only reports a value;
     * nothing here changes the watch. Commands that reset, crash, test or unpair the watch are never read.
     */
    static final Set<String> READABLE = Set.of("status_buildinfo", "status_buildinfo_bl", "status_diag", "status_crash",
            "cap", "config_base", "settings", "alert_assign", "steps_target", "stillness", "dnd", "alarm", "dice", "rssi",
            "vbat", "map_buildinfo", "map_diag", "map_settings", "map_error", "map_diag_event", "timezone", "comp_def",
            "complications", "steps_now", "timer", "stopwatch");

    /** The watch's own name list that labels the numbered fields of a reply. */
    static final Map<String, String> LABELS = Map.of(
            "status_buildinfo", "map_buildinfo",
            "status_buildinfo_bl", "map_buildinfo",
            "status_diag", "map_diag",
            "status_crash", "map_error",
            "settings", "map_settings");

    /** Error codes of the watch's «error» event (victorcrimea/kronaby). 5, 6 and 22 report the coin cell. */
    private static final String[] ERRORS = {"NO_ERROR", "WRONG_NUMBER_OF_ARGS", "INVALID_ARGUMENT",
            "FAULTY_MSGPACK_FORMAT", "TEMPORARILY_OUT_OF_MEM_TRY_AGAIN", "BATTERY_CRITICAL", "BATTERY_WARNING",
            "BUFFER_TOO_SMALL", "STACK_OVERFLOW", "VIBRATOR_TEMP_OUT_OF_RANGE", "UNKNOWN_TESTCASE", "ON_STARTUP",
            "ANCS_FILTER_OVERFLOW", "DISPLAY_PARTIAL_LINE_RECEIVED", "DISPLAY_TOO_MUCH_DATA",
            "DISPLAY_FEED_NOT_STARTED", "DISPLAY_TRANSFER_ONGOING", "CALIBRATION_TIMEOUT",
            "CALIBRATION_INVALID_STATE", "POSTMORTEM_FLASH_FAILED", "INTERNAL", "POSTMORTEM_INVALID_STATE",
            "BATTERY_OK", "UNHANDLED_COMMAND"};

    private WatchProtocol() { }

    static Command describe(String name) {
        Command known = KNOWN.get(name);
        return known != null ? known : new Command(name, R.string.cmd_unknown, Use.NONE);
    }

    static boolean readable(String name) {
        return READABLE.contains(name);
    }

    /** The name of an «error» event code, or null when the code is not documented. */
    static String errorName(Object payload) {
        if (!(payload instanceof Number code) || code.longValue() < 0 || code.longValue() >= ERRORS.length) return null;
        return ERRORS[code.intValue()];
    }

    /**
     * The field names of a {@code map_*} reply: {id: name} or {name: id}. Empty when the reply is something else.
     */
    static Map<Long, String> labels(Object reply) {
        Map<Long, String> names = new LinkedHashMap<>();
        if (!(reply instanceof Map<?, ?> map)) return names;
        for (Map.Entry<?, ?> entry : map.entrySet()) {
            if (entry.getKey() instanceof Long id && entry.getValue() instanceof String name) names.put(id, name);
            else if (entry.getKey() instanceof String name && entry.getValue() instanceof Long id) names.put(id, name);
        }
        return names;
    }

    /** A text field of a status reply by its name in {@code labels}, e.g. fw_version of status_buildinfo. */
    static String field(Object reply, Map<Long, String> labels, String name) {
        if (!(reply instanceof Map<?, ?> map)) return null;
        for (Map.Entry<Long, String> label : labels.entrySet()) {
            if (!label.getValue().equals(name)) continue;
            Object value = map.get(label.getKey());
            if (value instanceof String text) return text.trim();
            if (value instanceof byte[] bytes && printable(bytes)) return new String(bytes, StandardCharsets.UTF_8).trim();
        }
        Object direct = map.get(name);
        return direct instanceof String text ? text.trim() : null;
    }

    /** A MessagePack value as readable text, with numbered map keys replaced by {@code labels} when known. */
    static String format(Object value, Map<Long, String> labels) {
        StringBuilder out = new StringBuilder();
        format(out, value, labels, 0);
        return out.toString();
    }

    private static void format(StringBuilder out, Object value, Map<Long, String> labels, int depth) {
        if (depth > 8) {
            out.append('…');
        } else if (value == null) {
            out.append("nil");
        } else if (value instanceof String text) {
            out.append('"').append(text).append('"');
        } else if (value instanceof byte[] bytes) {
            out.append(printable(bytes) ? '"' + new String(bytes, StandardCharsets.UTF_8) + '"' : hex(bytes));
        } else if (value instanceof List<?> list) {
            out.append('[');
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) out.append(", ");
                format(out, list.get(i), labels, depth + 1);
            }
            out.append(']');
        } else if (value instanceof Map<?, ?> map) {
            if (depth == 0 && !map.isEmpty()) {
                // One field per line at the top: status replies have dozens of them.
                List<String> lines = new ArrayList<>(map.size());
                for (Map.Entry<?, ?> entry : map.entrySet()) {
                    StringBuilder line = new StringBuilder();
                    key(line, entry.getKey(), labels);
                    line.append(": ");
                    format(line, entry.getValue(), labels, depth + 1);
                    lines.add(line.toString());
                }
                out.append(String.join("\n", lines));
                return;
            }
            out.append('{');
            boolean first = true;
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                if (!first) out.append(", ");
                first = false;
                key(out, entry.getKey(), labels);
                out.append(": ");
                format(out, entry.getValue(), labels, depth + 1);
            }
            out.append('}');
        } else {
            out.append(value);
        }
    }

    private static void key(StringBuilder out, Object key, Map<Long, String> labels) {
        String name = key instanceof Long id && labels != null ? labels.get(id) : null;
        if (name != null) out.append(name).append(" (").append(key).append(')');
        else format(out, key, null, 1);
    }

    private static boolean printable(byte[] bytes) {
        if (bytes.length == 0) return false;
        for (byte b : bytes) if (b < 0x20 || b > 0x7e) return false;
        return true;
    }

    static String hex(byte[] bytes) {
        StringBuilder out = new StringBuilder(bytes.length * 3);
        for (byte b : bytes) {
            if (out.length() > 0) out.append(' ');
            out.append(String.format(java.util.Locale.ROOT, "%02x", b & 0xff));
        }
        return out.toString();
    }

    /** A reply list as longs, so [0, 0] compares the same whatever integer type MessagePack decoded. */
    static List<Long> numbers(Object reply) {
        if (!(reply instanceof List<?> list)) return null;
        List<Long> values = new java.util.ArrayList<>(list.size());
        for (Object item : list) {
            if (!(item instanceof Number number)) return null;
            values.add(number.longValue());
        }
        return values;
    }
}
