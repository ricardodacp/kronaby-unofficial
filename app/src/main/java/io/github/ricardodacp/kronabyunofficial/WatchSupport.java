package io.github.ricardodacp.kronabyunofficial;

import android.content.SharedPreferences;

import java.util.EnumSet;
import java.util.Set;
import java.util.function.Predicate;

/**
 * What the selected watch cannot do, worked out from the commands it lists and, for the out-of-range alert, from its
 * «cap» reply. Kept per watch between connections, so a feature the watch lacks shows as unavailable, with the
 * reason, even while it is away. Nothing is known about a watch before its first connection: then every feature is
 * offered.
 */
final class WatchSupport {
    enum Feature {
        OUT_OF_RANGE(R.string.missing_out_of_range, R.string.missing_out_of_range_named),
        VIBRATION(R.string.missing_vibration, R.string.missing_vibration_named),
        ALARMS(R.string.missing_alarms, R.string.missing_alarms_named),
        GET_MOVING(R.string.missing_get_moving, R.string.missing_get_moving_named),
        STEP_GOAL(R.string.missing_step_goal, R.string.missing_step_goal_named),
        DIALS(R.string.missing_dials, R.string.missing_dials_named),
        HANDS(R.string.missing_hands, R.string.missing_hands_named),
        TIME_SYNC(R.string.missing_time_sync, R.string.missing_time_sync_named),
        CALIBRATION(R.string.missing_calibration, R.string.missing_calibration_named),
        TRANSFER(R.string.missing_transfer, R.string.missing_transfer_named),
        TRIGGERS(R.string.missing_triggers, R.string.missing_triggers_named),
        ONBOARDING(R.string.missing_onboarding, R.string.missing_onboarding_named);

        /** Shown in place of the feature's own description: about «this watch», and with the watch's name. */
        private final int reason;
        private final int named;

        Feature(int reason, int named) {
            this.reason = reason;
            this.named = named;
        }

        String reason() { return Text.get(reason); }

        /**
         * The reason with the watch's own name in place of «this watch», when the name says more than the brand
         * every Kronaby advertises.
         */
        String reason(String watchName) {
            String name = watchName == null ? "" : watchName.trim();
            if (name.isEmpty() || name.equalsIgnoreCase("Kronaby") || name.equalsIgnoreCase(Text.get(R.string.watch_default_name))) {
                return reason();
            }
            return Text.get(named, name);
        }
    }

    private WatchSupport() { }

    /**
     * The features the watch lacks. {@code outOfRange} is the «cap» answer (field 27), or null while it is unknown:
     * then the out-of-range alert keeps what {@code before} says, unless the watch has no «alert_assign» at all.
     */
    static Set<Feature> missing(Predicate<String> supports, Boolean outOfRange, Set<Feature> before) {
        Set<Feature> missing = EnumSet.noneOf(Feature.class);
        boolean hybrid = !supports.test("show_view");
        if (!supports.test("alert_assign") || Boolean.FALSE.equals(outOfRange)
                || (outOfRange == null && before.contains(Feature.OUT_OF_RANGE))) missing.add(Feature.OUT_OF_RANGE);
        if (!supports.test("vibrator_start")) missing.add(Feature.VIBRATION);
        if (!supports.test("alarm")) missing.add(Feature.ALARMS);
        if (!supports.test("stillness")) missing.add(Feature.GET_MOVING);
        if (!supports.test("steps_target")) missing.add(Feature.STEP_GOAL);
        if (!hybrid || !supports.test("comp_def") || !supports.test("cap")) missing.add(Feature.DIALS);
        if (!hybrid || !supports.test("comp_def") || !supports.test("remote_data")) missing.add(Feature.HANDS);
        if (!supports.test("datetime")) missing.add(Feature.TIME_SYNC);
        if (!hybrid || !supports.test("cap") || !supports.test("recalibrate")
                || !(supports.test("recalibrate_hand") || supports.test("recalibrate_move"))) missing.add(Feature.CALIBRATION);
        if (!supports.test("forget_device")) missing.add(Feature.TRANSFER);
        if (!supports.test("triggers")) missing.add(Feature.TRIGGERS);
        if (!supports.test("onboarding_done")) missing.add(Feature.ONBOARDING);
        return missing;
    }

    private static String key(String watch) { return "watch_missing_" + watch; }

    /** True once the watch has connected at least once with this version. */
    static boolean known(SharedPreferences preferences, String watch) {
        return watch != null && !watch.isEmpty() && preferences.contains(key(watch));
    }

    static Set<Feature> read(SharedPreferences preferences, String watch) {
        Set<Feature> missing = EnumSet.noneOf(Feature.class);
        if (!known(preferences, watch)) return missing;
        for (String name : preferences.getString(key(watch), "").split(",")) {
            for (Feature feature : Feature.values()) if (feature.name().equals(name)) missing.add(feature);
        }
        return missing;
    }

    /** Saves what the watch lacks; reports whether that changed. */
    static boolean write(SharedPreferences preferences, String watch, Set<Feature> missing) {
        if (watch == null || watch.isEmpty()) return false;
        String value = signature(missing);
        if (known(preferences, watch) && value.equals(preferences.getString(key(watch), ""))) return false;
        preferences.edit().putString(key(watch), value).apply();
        return true;
    }

    static String signature(Set<Feature> missing) {
        StringBuilder value = new StringBuilder();
        for (Feature feature : missing) value.append(value.length() == 0 ? "" : ",").append(feature.name());
        return value.toString();
    }
}
