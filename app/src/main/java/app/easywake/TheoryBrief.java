package app.easywake;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

/**
 * The morning brief: a notification with Market Theory's read 20 minutes before the stock
 * market opens, on weekdays. An alarm wakes the app, a background job does the downloading.
 */
final class TheoryBrief {
    private static final String CHANNEL = "theory";
    private static final int CODE = 820000, JOB = 820001;

    private TheoryBrief() {
    }

    static boolean on(Context c) {
        return Prefs.getInt(c, "theoryMorn", 1) == 1 && Tree.owned(c, "m_rating");
    }

    private static PendingIntent pending(Context c) {
        Intent i = new Intent(c, TheoryReceiver.class).setAction("app.easywake.THEORY");
        return PendingIntent.getBroadcast(c, CODE, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Sets (or clears) the next morning's alarm. Safe to call any time. */
    static void schedule(Context c) {
        try {
            Context app = c.getApplicationContext();
            AlarmManager am = app.getSystemService(AlarmManager.class);
            if (am == null) return;
            PendingIntent pi = pending(app);
            am.cancel(pi);
            if (!on(app)) return;
            long at = TheoryX.nextBrief(System.currentTimeMillis());
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            } catch (SecurityException e) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
            }
        } catch (Exception ignored) {
        }
    }

    /** The alarm came due: hand the downloading to a job, and set tomorrow's alarm. */
    static void fire(Context c) {
        try {
            if (on(c) && Prefs.getInt(c, "netOff", 0) != 1) {
                JobScheduler js = c.getSystemService(JobScheduler.class);
                if (js != null) {
                    js.schedule(new JobInfo.Builder(JOB, new ComponentName(c, TheoryJob.class))
                            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                            .setOverrideDeadline(10 * 60000L).build());
                }
            }
        } catch (Exception ignored) {
        }
        schedule(c);
    }

    /** Reads the market and shows the notification. Runs on the job's own thread. */
    static void run(Context c) {
        Theory.Out out = TheoryData.get(c, 5 * 60000L);
        if (!out.ok) return;
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        nm.createNotificationChannel(new NotificationChannel(CHANNEL, "Market Theory",
                NotificationManager.IMPORTANCE_DEFAULT));
        StringBuilder text = new StringBuilder(out.take).append(' ').append(out.regime)
                .append(". ").append(out.day).append(". ");
        for (String x : out.play) {
            if (x.startsWith("Today") || x.startsWith("Before the open")) text.append(x).append(' ');
        }
        if (!out.play.isEmpty()) text.append(out.play.get(0));
        for (String x : out.news) {
            if (x.startsWith("Today") && x.contains("still to come")) {
                text.append("\n").append(x);
            }
        }
        if (out.mood.ok) {
            text.append("\nCrowd mood ").append(out.mood.value).append(" of 100: ")
                    .append(out.mood.label.toLowerCase(java.util.Locale.US)).append('.');
        }
        PendingIntent open = PendingIntent.getActivity(c, CODE + 2,
                new Intent(c, TheoryActivity.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification n = new Notification.Builder(c, CHANNEL)
                .setSmallIcon(R.drawable.ic_alarm)
                .setContentTitle("Market Theory: " + out.three)
                .setContentText(text.toString())
                .setStyle(new Notification.BigTextStyle().bigText(text.toString()))
                .setAutoCancel(true)
                .setContentIntent(open)
                .build();
        nm.notify(CODE + 3, n);
    }
}
