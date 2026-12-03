package pt.ricardo.pulsowatch;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.app.KeyguardManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.MediaStore;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Takes a photo with the phone's own Pixel Camera: opens it and presses its shutter.
 *
 * Pixel Camera only shoots by itself when Google Assistant opens it (it checks
 * isVoiceInteractionRoot), so an app cannot ask it to. An accessibility service can open
 * it from the background and press the shutter like a finger would.
 */
public final class CameraShutter extends AccessibilityService {
    static final String PIXEL_CAMERA = "com.google.android.GoogleCamera";
    private static final String SHUTTER_ID = PIXEL_CAMERA + ":id/shutter_button";
    private static final String SETTINGS_ID = PIXEL_CAMERA + ":id/options_entry_button";
    private static final String PANEL_ID = PIXEL_CAMERA + ":id/pinned_panel";
    private static final String OPTIONS_ID = PIXEL_CAMERA + ":id/options_menu_internal_list";
    private static final Pattern TIMER_SECONDS = Pattern.compile("(?<!\\p{Nd})(3|5|10)(?!\\p{Nd})");
    private static final long GIVE_UP_MS = 6000;
    private static final long POLL_MS = 150;
    private static final long SHUTTER_SETTLE_MS = 700;
    private static final long NATIVE_COUNTDOWN_MS = 5000;

    private enum Step { OPEN_SETTINGS, SELECT_TIMER, PRESS_SHUTTER }

    private static volatile CameraShutter active;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Runnable preparePhoto = this::preparePhoto;
    private Step step;
    private long readyAt;
    private long busyUntil;

    static CameraShutter active() {
        return active;
    }

    static boolean hasPixelCamera(PackageManager packages) {
        try {
            packages.getPackageInfo(PIXEL_CAMERA, 0);
            return true;
        } catch (PackageManager.NameNotFoundException ex) {
            return false;
        }
    }

    @Override protected void onServiceConnected() {
        active = this;
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }

    @Override public void onInterrupt() { }

    @Override public boolean onUnbind(Intent intent) {
        if (active == this) active = null;
        cancelPendingPhoto();
        return super.onUnbind(intent);
    }

    @Override public void onDestroy() {
        if (active == this) active = null;
        cancelPendingPhoto();
        super.onDestroy();
    }

    /** Opens Pixel Camera in photo mode and starts its built-in five-second timer. */
    String takePhoto() {
        if (SystemClock.uptimeMillis() < busyUntil) return "Já há uma foto em preparação";

        KeyguardManager keyguard = getSystemService(KeyguardManager.class);
        boolean locked = keyguard != null && keyguard.isKeyguardLocked();
        Intent open = new Intent(locked ? MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA_SECURE
                : MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                .setPackage(PIXEL_CAMERA)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(open);
        cancelPendingPhoto();
        long now = SystemClock.uptimeMillis();
        readyAt = now + SHUTTER_SETTLE_MS;
        busyUntil = now + GIVE_UP_MS;
        step = Step.OPEN_SETTINGS;
        main.postDelayed(preparePhoto, POLL_MS);
        return "A preparar o temporizador de 5 segundos da Pixel Camera";
    }

    private void cancelPendingPhoto() {
        main.removeCallbacks(preparePhoto);
        busyUntil = 0;
    }

    private void preparePhoto() {
        long now = SystemClock.uptimeMillis();
        if (now >= busyUntil) return;
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null && PIXEL_CAMERA.contentEquals(root.getPackageName())) {
            AccessibilityNodeInfo panel = findVisible(root, PANEL_ID);
            switch (step) {
                case OPEN_SETTINGS -> {
                    if (panel != null || click(findVisible(root, SETTINGS_ID))) step = Step.SELECT_TIMER;
                }
                case SELECT_TIMER -> {
                    AccessibilityNodeInfo timer = panel == null ? null : findFiveSecondTimer(panel);
                    if (timer != null) {
                        if (!timer.isSelected()) {
                            click(timer);
                        } else if (performGlobalAction(GLOBAL_ACTION_BACK)) {
                            step = Step.PRESS_SHUTTER;
                        }
                    }
                }
                case PRESS_SHUTTER -> {
                    if (panel == null && now >= readyAt && press(findShutter(root))) {
                        busyUntil = SystemClock.uptimeMillis() + NATIVE_COUNTDOWN_MS;
                        return;
                    }
                }
            }
        }
        main.postDelayed(preparePhoto, POLL_MS);
    }

    private static AccessibilityNodeInfo findFiveSecondTimer(AccessibilityNodeInfo panel) {
        AccessibilityNodeInfo options = findVisible(panel, OPTIONS_ID);
        if (options == null) return null;
        // The labels are localized and have no IDs. Match the three durations in the same row.
        for (int i = 0; i < options.getChildCount(); i++) {
            AccessibilityNodeInfo row = options.getChild(i);
            if (row == null) continue;
            boolean hasThree = false;
            boolean hasTen = false;
            AccessibilityNodeInfo five = null;
            for (int j = 0; j < row.getChildCount(); j++) {
                AccessibilityNodeInfo item = row.getChild(j);
                if (item == null || item.getChildCount() != 1) continue;
                AccessibilityNodeInfo button = item.getChild(0);
                if (button == null || !button.isClickable() || !button.isVisibleToUser()) continue;
                CharSequence label = button.getContentDescription();
                if (label == null) continue;
                Matcher duration = TIMER_SECONDS.matcher(label);
                if (!duration.find()) continue;
                switch (duration.group()) {
                    case "3" -> hasThree = true;
                    case "5" -> five = button;
                    case "10" -> hasTen = true;
                }
            }
            if (hasThree && hasTen && five != null) return five;
        }
        return null;
    }

    private static boolean click(AccessibilityNodeInfo button) {
        return button != null && button.isEnabled() && button.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    private boolean press(AccessibilityNodeInfo shutter) {
        if (shutter == null || !shutter.isEnabled()) return false;
        if (click(shutter)) return true;
        Rect bounds = new Rect();
        shutter.getBoundsInScreen(bounds);
        if (bounds.isEmpty()) return false;
        Path tap = new Path();
        tap.moveTo(bounds.exactCenterX(), bounds.exactCenterY());
        return dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(tap, 0, 60)).build(), null, null);
    }

    private static AccessibilityNodeInfo findVisible(AccessibilityNodeInfo root, String id) {
        for (AccessibilityNodeInfo node : root.findAccessibilityNodeInfosByViewId(id)) {
            if (node.isVisibleToUser()) return node;
        }
        return null;
    }

    private static AccessibilityNodeInfo findShutter(AccessibilityNodeInfo root) {
        AccessibilityNodeInfo button = findVisible(root, SHUTTER_ID);
        if (button == null || button.isClickable()) return button;
        // Newer versions draw the shutter in Compose, as a clickable child of this view.
        for (int i = 0; i < button.getChildCount(); i++) {
            AccessibilityNodeInfo child = button.getChild(i);
            if (child != null && child.isVisibleToUser() && child.isClickable()) return child;
        }
        return button;
    }
}
