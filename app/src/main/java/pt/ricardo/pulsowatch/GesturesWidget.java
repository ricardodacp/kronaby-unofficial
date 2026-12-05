package pt.ricardo.pulsowatch;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import java.util.Map;

/** Home-screen cheat sheet: the active profile and what each gesture does, so the buttons need no memorising. */
public final class GesturesWidget extends AppWidgetProvider {
    @Override public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        render(context, manager, ids);
    }

    /** Redraws every placed widget, e.g. after the profile or its gestures changed. */
    static void refresh(Context context) {
        AppWidgetManager manager = AppWidgetManager.getInstance(context);
        int[] ids = manager.getAppWidgetIds(new ComponentName(context, GesturesWidget.class));
        if (ids.length > 0) render(context, manager, ids);
    }

    private static void render(Context context, AppWidgetManager manager, int[] ids) {
        ProfileStore store = new ProfileStore(context);
        Profiles.Profile profile = store.active();
        StringBuilder lines = new StringBuilder();
        for (Map.Entry<Integer, Profiles.Action> entry : profile.entries()) {
            int button = entry.getKey() / 16;
            int gesture = entry.getKey() % 16;
            if (button < 0 || button >= Profiles.BUTTONS.length) continue;
            if (lines.length() > 0) lines.append('\n');
            lines.append(Profiles.BUTTONS[button]).append(" · ")
                    .append(Profiles.gestureName(gesture).toLowerCase(java.util.Locale.ROOT)).append(": ")
                    .append(entry.getValue().label() == null || entry.getValue().label().isEmpty()
                            ? ActionCatalog.name(entry.getValue().type()) : entry.getValue().label());
        }
        RemoteViews views = new RemoteViews(context.getPackageName(), R.layout.widget_gestures);
        views.setTextViewText(R.id.widget_profile, profile.name);
        views.setTextViewText(R.id.widget_gestures, lines.length() == 0 ? "Sem gestos neste perfil" : lines);
        PendingIntent open = PendingIntent.getActivity(context, 9, new Intent(context, MainActivity.class), PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, open);
        manager.updateAppWidget(ids, views);
    }
}
