package io.github.ricardodacp.kronabyunofficial;

import android.Manifest;
import android.app.AlarmManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.location.Location;
import android.location.LocationManager;
import android.os.BatteryManager;
import android.os.Handler;
import android.os.Looper;
import android.provider.CalendarContract;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Dials whose hands the phone sets: weather, sun, progress of the day or year, the moon, the next alarm or event and
 * the phone's battery. The watch shows them in its «remote» modes (3 main, 10 and 36 the small dials) and keeps the
 * last position; the app works the values out every minute and writes only when a hand has to move.
 */
final class RemoteDials {
    static final int MODE_REMOTE_MAIN = 3;
    private static final int[] REMOTE_MODES = {MODE_REMOTE_MAIN, 10, 36};
    private static final long TICK_MS = 60_000L;
    private static final long WEATHER_MS = 30 * 60_000L;
    private static final String TAG = "ChronabyDials";

    /** What a dial can show from the phone. Codes from 100 up, next to the watch's own modes in «dial_modes». */
    enum Content {
        TEMPERATURE(100, R.string.content_temperature, Kind.TEMPERATURE, true),
        RAIN(101, R.string.content_rain, Kind.GAUGE, true),
        SUN(102, R.string.content_sun, Kind.TIME, true),
        UV(103, R.string.content_uv, Kind.UV, true),
        DAY(104, R.string.content_day, Kind.GAUGE, false),
        YEAR(105, R.string.content_year, Kind.GAUGE, false),
        MOON(106, R.string.content_moon, Kind.GAUGE, false),
        NEXT_ALARM(107, R.string.content_next_alarm, Kind.TIME, false),
        NEXT_EVENT(108, R.string.content_next_event, Kind.TIME, false),
        BATTERY(109, R.string.content_battery, Kind.GAUGE, false);

        final int code;
        private final int label;
        final Kind kind;
        final boolean weather;

        String label() { return Text.get(label); }

        Content(int code, int label, Kind kind, boolean weather) {
            this.code = code;
            this.label = label;
            this.kind = kind;
            this.weather = weather;
        }

        static Content of(int code) {
            for (Content content : values()) if (content.code == code) return content;
            return null;
        }
    }

    enum Kind { GAUGE, TIME, TEMPERATURE, UV }

    private static final int SCALE_12 = 1;
    private static final int SCALE_24 = 1 << 1;
    private static final int SCALE_100 = 1 << 3;

    /** The contents this dial's printed scale can carry. Face 0, the main dial, takes all of them. */
    static List<Content> contentsFor(WatchSettings.Face face, int index) {
        List<Content> contents = new ArrayList<>();
        for (Content content : Content.values()) if (fits(content, face, index)) contents.add(content);
        return contents;
    }

    static boolean fits(Content content, WatchSettings.Face face, int index) {
        if (index == 0) return true;
        int scales = face.scales();
        return switch (content.kind) {
            case GAUGE, TEMPERATURE -> (scales & SCALE_100) != 0;
            case TIME, UV -> (scales & (SCALE_12 | SCALE_24)) != 0;
        };
    }

    /** The watch mode that shows a dial's remote hands. */
    static int watchMode(int face) {
        return REMOTE_MODES[Math.max(0, Math.min(2, face))];
    }

    // ------------------------------------------------------------------ angles

    /** Both hands of one dial for a value; null leaves the hands at 12 (no data). */
    static int[] angles(Content content, Double value, LocalTime time, WatchSettings.Face face, int index) {
        boolean main = index == 0;
        boolean day24 = !main && (face.scales() & SCALE_24) != 0 && (face.scales() & SCALE_12) == 0;
        return switch (content.kind) {
            case GAUGE -> {
                int angle = value == null ? 0 : (int) Math.round(Math.max(0, Math.min(100, value)) * 3);
                yield new int[]{angle, angle};
            }
            case TEMPERATURE -> {
                // Main dial: one minute mark per degree. A 0–100 dial: its printed numbers are degrees.
                double degrees = value == null ? 0 : value;
                int angle = main ? (int) Math.round(Math.max(-59, Math.min(59, degrees)) * 6)
                        : (int) Math.round(Math.max(-100, Math.min(100, degrees)) * 3);
                angle = Math.floorMod(angle, 360);
                yield new int[]{angle, angle};
            }
            case UV -> {
                int uv = value == null ? 0 : (int) Math.round(Math.max(0, value));
                int angle = day24 ? Math.min(uv, 23) * 15 : Math.min(uv, 11) * 30;
                yield new int[]{angle, angle};
            }
            case TIME -> {
                if (time == null) yield new int[]{0, 0};
                int hour = day24 ? (time.getHour() * 15 + time.getMinute() / 4)
                        : (time.getHour() % 12) * 30 + time.getMinute() / 2;
                yield main ? new int[]{hour, time.getMinute() * 6} : new int[]{hour, hour};
            }
        };
    }

    static double dayProgress(LocalDateTime now) {
        return (now.toLocalTime().toSecondOfDay() / 86_400.0) * 100;
    }

    static double yearProgress(LocalDateTime now) {
        LocalDate date = now.toLocalDate();
        double days = date.lengthOfYear();
        return ((date.getDayOfYear() - 1) + now.toLocalTime().toSecondOfDay() / 86_400.0) / days * 100;
    }

    /** Place in the moon's cycle, 0 new, 50 full, from the mean synodic month (within about half a day). */
    static double moonPhase(Instant now) {
        double days = Duration.between(Instant.parse("2000-01-06T18:14:00Z"), now).toMillis() / 86_400_000.0;
        double cycle = days / 29.530588853;
        return (cycle - Math.floor(cycle)) * 100;
    }

    // ------------------------------------------------------------------ live

    private final Context context;
    private final SharedPreferences prefs;
    private final WatchLink link;
    private final WatchExtras extras;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private List<WatchSettings.Face> faces = List.of();
    private final Content[] contents = new Content[3];
    private List<Integer> written;
    private boolean running;
    private Weather weather;
    private long weatherAt;
    private boolean fetching;

    RemoteDials(Context context, SharedPreferences prefs, WatchLink link, WatchExtras extras) {
        this.context = context;
        this.prefs = prefs;
        this.link = link;
        this.extras = extras;
    }

    /** On a connection: read the dials and start, if any shows phone content. */
    void start() {
        running = true;
        written = null;
        reload();
    }

    void stop() {
        running = false;
        main.removeCallbacks(tick);
    }

    /** After the dial choices changed: read them again and write at once. */
    void reload() {
        if (!running) return;
        extras.readCapabilities(capabilities -> {
            if (!running) return;
            faces = WatchSettings.faces(capabilities);
            boolean remote = WatchSettings.remoteHands(capabilities);
            JSONArray saved;
            try {
                saved = new JSONArray(prefs.getString("dial_modes", "[]"));
            } catch (JSONException malformed) {
                saved = new JSONArray();
            }
            boolean any = false;
            for (int i = 0; i < 3; i++) {
                contents[i] = remote && i < faces.size() ? Content.of(saved.optInt(i, -1)) : null;
                any |= contents[i] != null;
            }
            written = null;
            main.removeCallbacks(tick);
            if (any) tick();
        });
    }

    boolean showsMain() {
        return contents[0] != null;
    }

    /** The current angles of every phone-driven dial, for the watch's «remote_data»: pairs up to the last such dial. */
    List<Integer> currentAngles() {
        int last = -1;
        for (int i = 0; i < 3; i++) if (contents[i] != null) last = i;
        if (last < 0) return null;
        List<Integer> angles = new ArrayList<>();
        ZonedDateTime now = ZonedDateTime.now();
        for (int i = 0; i <= last; i++) {
            int[] pair = contents[i] == null || i >= faces.size() ? new int[]{0, 0}
                    : angles(contents[i], value(contents[i], now), time(contents[i], now), faces.get(i), i);
            angles.add(pair[0]);
            angles.add(pair[1]);
        }
        return angles;
    }

    private void tick() {
        main.removeCallbacks(tick);
        if (!running) return;
        main.postDelayed(tick, TICK_MS);
        if (needsWeather() && System.currentTimeMillis() - weatherAt > WEATHER_MS) fetchWeather();
        // A temporary display or a calibration owns the hands; the next minute catches up.
        if (!link.ready() || extras.isCalibrating() || extras.temporaryDisplay()) return;
        List<Integer> angles = currentAngles();
        if (angles == null || angles.equals(written)) return;
        link.send("remote_data", angles, ok -> {
            if (ok) written = angles;
        });
    }

    private boolean needsWeather() {
        for (Content content : contents) if (content != null && content.weather) return true;
        return false;
    }

    private Double value(Content content, ZonedDateTime now) {
        return switch (content) {
            case DAY -> dayProgress(now.toLocalDateTime());
            case YEAR -> yearProgress(now.toLocalDateTime());
            case MOON -> moonPhase(now.toInstant());
            case BATTERY -> {
                BatteryManager battery = context.getSystemService(BatteryManager.class);
                int percent = battery == null ? -1 : battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
                yield percent >= 0 && percent <= 100 ? (double) percent : null;
            }
            case TEMPERATURE -> weather == null ? null : weather.temperature;
            case RAIN -> weather == null ? null : weather.rain;
            case UV -> weather == null ? null : weather.uv;
            default -> null;
        };
    }

    private LocalTime time(Content content, ZonedDateTime now) {
        return switch (content) {
            case NEXT_ALARM -> {
                AlarmManager alarms = context.getSystemService(AlarmManager.class);
                AlarmManager.AlarmClockInfo info = alarms == null ? null : alarms.getNextAlarmClock();
                yield info == null || info.getTriggerTime() - now.toInstant().toEpochMilli() > 86_400_000L ? null
                        : Instant.ofEpochMilli(info.getTriggerTime()).atZone(ZoneId.systemDefault()).toLocalTime();
            }
            case NEXT_EVENT -> nextEvent(now);
            case SUN -> weather == null ? null : weather.nextSunEvent(now.toLocalDateTime());
            default -> null;
        };
    }

    /** The start of the next timed event within a day that is visible and not declined; start times only are read. */
    private LocalTime nextEvent(ZonedDateTime now) {
        if (context.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) return null;
        long from = now.toInstant().toEpochMilli();
        String[] columns = {CalendarContract.Instances.BEGIN, CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.SELF_ATTENDEE_STATUS, CalendarContract.Instances.VISIBLE};
        try (Cursor rows = CalendarContract.Instances.query(context.getContentResolver(), columns, from, from + 86_400_000L)) {
            long best = Long.MAX_VALUE;
            while (rows != null && rows.moveToNext()) {
                long begin = rows.getLong(0);
                if (begin < from || rows.getInt(1) != 0 || rows.getInt(3) == 0
                        || rows.getInt(2) == CalendarContract.Attendees.ATTENDEE_STATUS_DECLINED) continue;
                best = Math.min(best, begin);
            }
            return best == Long.MAX_VALUE ? null : Instant.ofEpochMilli(best).atZone(ZoneId.systemDefault()).toLocalTime();
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    // ------------------------------------------------------------------ weather

    /** Cities for the weather when the phone's location is not allowed. */
    private static final double[][] CITY_COORDINATES = {{38.72, -9.14}, {41.15, -8.61}, {40.21, -8.43}, {41.55, -8.42},
            {37.02, -7.93}, {38.57, -7.91}, {32.65, -16.91}, {37.74, -25.67}, {40.42, -3.70}, {51.51, -0.13}, {48.86, 2.35}};
    private static final int[] CITY_NAMES = {R.string.city_lisbon, R.string.city_porto, R.string.city_coimbra,
            R.string.city_braga, R.string.city_faro, R.string.city_evora, R.string.city_funchal, R.string.city_ponta_delgada,
            R.string.city_madrid, R.string.city_london, R.string.city_paris};

    static int cityCount() { return CITY_NAMES.length; }

    /** A weather city by index, clamped to the list. */
    static String cityName(int index) { return Text.get(CITY_NAMES[Math.max(0, Math.min(CITY_NAMES.length - 1, index))]); }

    /** The latest forecast: current temperature and UV, rain chance for the next hour, today's and tomorrow's sun. */
    record Weather(Double temperature, Double rain, Double uv, List<LocalDateTime> sunEvents) {
        LocalTime nextSunEvent(LocalDateTime now) {
            for (LocalDateTime event : sunEvents) if (event.isAfter(now)) return event.toLocalTime();
            return null;
        }

        static Weather parse(String body, LocalDateTime now) throws JSONException {
            JSONObject root = new JSONObject(body);
            JSONObject current = root.optJSONObject("current");
            Double temperature = current == null || current.isNull("temperature_2m") ? null : current.getDouble("temperature_2m");
            Double uv = current == null || current.isNull("uv_index") ? null : current.getDouble("uv_index");
            Double rain = null;
            JSONObject hourly = root.optJSONObject("hourly");
            if (hourly != null) {
                JSONArray times = hourly.optJSONArray("time");
                JSONArray chances = hourly.optJSONArray("precipitation_probability");
                LocalDateTime hour = now.withMinute(0).withSecond(0).withNano(0);
                for (int i = 0; times != null && chances != null && i < times.length(); i++) {
                    LocalDateTime at = LocalDateTime.parse(times.getString(i));
                    if (!at.isBefore(hour) && !chances.isNull(i)) {
                        rain = chances.getDouble(i);
                        break;
                    }
                }
            }
            List<LocalDateTime> sun = new ArrayList<>();
            JSONObject daily = root.optJSONObject("daily");
            if (daily != null) {
                for (String field : new String[]{"sunrise", "sunset"}) {
                    JSONArray list = daily.optJSONArray(field);
                    for (int i = 0; list != null && i < list.length(); i++) sun.add(LocalDateTime.parse(list.getString(i)));
                }
            }
            sun.sort(null);
            return new Weather(temperature, rain, uv, List.copyOf(sun));
        }
    }

    /** Where the weather is for: the phone's last known coarse location when allowed, otherwise the chosen city. */
    double[] place() {
        if (prefs.getBoolean("weather_use_location", false)
                && context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            LocationManager locations = context.getSystemService(LocationManager.class);
            Location best = null;
            if (locations != null) {
                for (String provider : locations.getProviders(true)) {
                    try {
                        Location known = locations.getLastKnownLocation(provider);
                        if (known != null && (best == null || known.getTime() > best.getTime())) best = known;
                    } catch (SecurityException ignored) { }
                }
            }
            if (best != null) return new double[]{best.getLatitude(), best.getLongitude()};
        }
        double[] city = CITY_COORDINATES[Math.max(0, Math.min(CITY_COORDINATES.length - 1, prefs.getInt("weather_city", 0)))];
        return city.clone();
    }

    private void fetchWeather() {
        if (fetching) return;
        fetching = true;
        double[] place = place();
        new Thread(() -> {
            Weather next = null;
            try {
                next = Weather.parse(download(forecastUrl(place[0], place[1])), LocalDateTime.now());
            } catch (IOException | JSONException | RuntimeException failed) {
                Log.i(TAG, "No weather forecast: " + failed.getClass().getSimpleName());
            }
            Weather result = next;
            main.post(() -> {
                fetching = false;
                if (result == null) return;
                weather = result;
                weatherAt = System.currentTimeMillis();
                if (running) tick();
            });
        }, "Chronaby-weather").start();
    }

    /** Open-Meteo, no key; the place goes rounded to about a kilometre. */
    static String forecastUrl(double latitude, double longitude) {
        return String.format(Locale.ROOT, "https://api.open-meteo.com/v1/forecast?latitude=%.2f&longitude=%.2f"
                + "&current=temperature_2m,uv_index&hourly=precipitation_probability&daily=sunrise,sunset"
                + "&timezone=auto&forecast_days=2", latitude, longitude);
    }

    private static String download(String address) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setConnectTimeout(10_000);
        connection.setReadTimeout(10_000);
        try (InputStream in = connection.getInputStream()) {
            if (connection.getResponseCode() != 200) throw new IOException("HTTP " + connection.getResponseCode());
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            for (int read; (read = in.read(buffer)) > 0 && body.size() < 256 * 1024; ) body.write(buffer, 0, read);
            return body.toString(StandardCharsets.UTF_8.name());
        } finally {
            connection.disconnect();
        }
    }
}
