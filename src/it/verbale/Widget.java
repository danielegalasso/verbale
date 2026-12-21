package it.verbale;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.view.View;
import android.widget.RemoteViews;

/** Widget per la schermata Home. Non si aggiorna a tempo: solo quando la registrazione parte o finisce. */
public class Widget extends AppWidgetProvider {
    @Override public void onUpdate(Context c, AppWidgetManager m, int[] ids) { update(c); }

    static void update(Context c) {
        update(c, WidgetSmall.class, R.layout.widget_small);
        update(c, Widget.class, R.layout.widget);
        update(c, WidgetWide.class, R.layout.widget_wide);
    }

    private static void update(Context c, Class<?> size, int layout) {
        boolean recording = RecordService.current != null;
        RemoteViews v = new RemoteViews(c.getPackageName(), layout);
        v.setImageViewResource(R.id.widget_button, recording ? R.drawable.widget_stop : R.drawable.widget_record);
        if (layout != R.layout.widget_small) {   // nell'1×1 c'è solo il pulsante
            v.setViewVisibility(R.id.widget_label, recording ? View.GONE : View.VISIBLE);
            v.setViewVisibility(R.id.widget_time, recording ? View.VISIBLE : View.GONE);
            v.setChronometer(R.id.widget_time, RecordService.startedAt, null, recording);
        }
        v.setContentDescription(R.id.widget_root, recording ? "Ferma e trascrivi" : "Registra");
        Intent tap = new Intent(c, ToggleActivity.class)
                .setAction(recording ? ToggleActivity.STOP : ToggleActivity.START)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        v.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(c, 0, tap,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
        AppWidgetManager.getInstance(c).updateAppWidget(new ComponentName(c, size), v);
    }
}
