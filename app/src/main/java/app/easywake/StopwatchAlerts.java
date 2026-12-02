package app.easywake;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

/**
 * Tells you when a countdown finishes or a focus phase changes while the Stopwatch screen is
 * shut. One alarm is kept for whichever comes next.
 */
final class StopwatchAlerts {
    private StopwatchAlerts() {}

    static final String KEY = "stopwatch", CHANNEL = "stopwatch";
    private static final int CODE = 7300;

    private static PendingIntent pending(Context c, long when, String title, String text) {
        Intent i = new Intent(c, StopwatchReceiver.class).setAction("app.easywake.STOPWATCH");
        i.putExtra("when", when).putExtra("title", title).putExtra("text", text);
        return PendingIntent.getBroadcast(c, CODE, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Sets the alarm for the next thing due, replacing any that was waiting. */
    static void schedule(Context c) {
        try {
            Context app = c.getApplicationContext();
            AlarmManager am = app.getSystemService(AlarmManager.class);
            if (am == null) return;
            am.cancel(pending(app, 0, null, null));
            Watches.All all = Watches.All.load(Prefs.getString(app, KEY));
            String[] text = new String[2];
            long[] next = all.nextAlert(System.currentTimeMillis(), text);
            if (next == null) return;
            PendingIntent pi = pending(app, next[0], text[0], text[1]);
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next[0], pi);
            } catch (SecurityException e) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next[0], pi);
            }
        } catch (Exception ignored) {
        }
    }

    /** The alarm went off. */
    static void fire(Context c, long when, String title, String text) {
        try {
            // With the screen open it beeps for itself and keeps its own books.
            if (!StopwatchActivity.visible) {
                long now = System.currentTimeMillis();
                if (title != null && when > 0 && now - when < 10 * 60000L) show(c, title, text);
                Watches.All all = Watches.All.load(Prefs.getString(c, KEY));
                boolean changed = false;
                if (all.timer.done(now) && !all.timer.rang) {
                    all.timer.rang = true;
                    all.timer.w.pause(now);
                    changed = true;
                }
                for (Watches.Countdown k : all.kitchen) {
                    if (k.done(now) && !k.rang) {
                        k.rang = true;
                        k.w.pause(now);
                        changed = true;
                    }
                }
                if (changed) Prefs.putString(c, KEY, all.save());
            }
        } catch (Exception ignored) {
        }
        schedule(c);
    }

    private static void show(Context c, String title, String text) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Stopwatch and timers",
                NotificationManager.IMPORTANCE_HIGH);
        ch.enableVibration(true);
        nm.createNotificationChannel(ch);
        PendingIntent open = PendingIntent.getActivity(c, CODE + 1,
                new Intent(c, StopwatchActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_alarm)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .setContentIntent(open)
                .build();
        nm.notify(CODE + (int) (System.currentTimeMillis() / 1000 % 50), n);
    }
}
