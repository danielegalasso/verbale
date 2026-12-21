package it.verbale;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/**
 * Notifiche e avvio dei servizi. Usa la reflection per le tre API di Android 8,
 * così il progetto si compila anche con un SDK vecchio.
 */
final class Notify {
    static Notification.Builder builder(Context c, String channel, String name, boolean alert) {
        try {
            Class<?> cls = Class.forName("android.app.NotificationChannel");
            Object ch = cls.getConstructor(String.class, CharSequence.class, int.class)
                    .newInstance(channel, name, alert ? 3 : 2);
            NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            NotificationManager.class.getMethod("createNotificationChannel", cls).invoke(m, ch);
            Notification.Builder b = new Notification.Builder(c);
            Notification.Builder.class.getMethod("setChannelId", String.class).invoke(b, channel);
            return b.setSmallIcon(R.drawable.stat);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static PendingIntent open(Context c, Intent i, int code) {
        return PendingIntent.getActivity(c, code, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void startService(Context c, Intent i) {
        try {
            Context.class.getMethod("startForegroundService", Intent.class).invoke(c, i);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
