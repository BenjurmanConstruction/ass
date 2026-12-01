package app.easywake;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import java.util.Calendar;

/**
 * Week ahead heads-ups: one on Sunday at 6 PM listing the week's market movers, and one
 * an hour before each big report. Only one is ever waiting; when it fires, the next
 * one is set.
 */
final class WeekAlerts {
    private static final String CHANNEL = "week";
    private static final int CODE = 810000;

    private WeekAlerts() {}

    static boolean sundayOn(Context c) {
        return Prefs.getInt(c, "weekSun", 1) == 1;
    }

    static boolean reportsOn(Context c) {
        return Prefs.getInt(c, "weekMorn", 1) == 1;
    }

    private static PendingIntent pending(Context c, long[] next) {
        Intent i = new Intent(c, WeekReceiver.class).setAction("app.easywake.WEEK");
        if (next != null) {
            i.putExtra("when", next[0]).putExtra("kind", (int) next[1])
                    .putExtra("release", next[2]);
        }
        return PendingIntent.getBroadcast(c, CODE, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Sets the next heads-up, replacing any that was waiting. Safe to call any time. */
    static void schedule(Context c) {
        try {
            Context app = c.getApplicationContext();
            AlarmManager am = app.getSystemService(AlarmManager.class);
            if (am == null) return;
            am.cancel(pending(app, null));
            if (!Tree.owned(app, "m_econ")) return;
            long[] next = Econ.nextAlert(System.currentTimeMillis(), sundayOn(app),
                    reportsOn(app));
            if (next == null) return;
            PendingIntent pi = pending(app, next);
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next[0], pi);
            } catch (SecurityException e) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next[0], pi);
            }
        } catch (Exception ignored) {
        }
    }

    /** Shows the heads-up that has come due, then sets the next one. */
    static void fire(Context c, long when, int kind, long release) {
        try {
            long late = System.currentTimeMillis() - when;
            // If the phone was off and this arrives hours late, it is no longer useful.
            boolean fresh = when > 0 && late < (kind == 1 ? 2 : 12) * Econ.HOUR;
            if (fresh && Tree.owned(c, "m_econ")) {
                String[] msg = kind == 1 ? Econ.reminder(release)
                        : Econ.sunday(Calendar.getInstance());
                if (msg != null) show(c, kind, msg[0], msg[1]);
            }
        } catch (Exception ignored) {
        }
        schedule(c);
    }

    private static void show(Context c, int kind, String title, String text) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        NotificationChannel ch = new NotificationChannel(CHANNEL, "Week ahead",
                NotificationManager.IMPORTANCE_DEFAULT);
        nm.createNotificationChannel(ch);
        PendingIntent open = PendingIntent.getActivity(c, CODE + 1,
                new Intent(c, WeekActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_alarm)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(open)
                .build();
        nm.notify(CODE + kind, n);
    }
}
