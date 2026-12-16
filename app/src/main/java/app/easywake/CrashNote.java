package app.easywake;

import android.content.Context;

import java.io.PrintWriter;
import java.io.StringWriter;

/**
 * Remembers why the app last crashed, so it can be shown on the next launch and passed on
 * for fixing. Nothing leaves the phone: the note is only saved here.
 */
final class CrashNote {
    private static final String KEY = "lastCrash";

    private CrashNote() {
    }

    /** Call once at start-up. Saves the cause of any crash, then lets Android handle it. */
    static void install(final Context app) {
        final Thread.UncaughtExceptionHandler before = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    StringWriter sw = new StringWriter();
                    e.printStackTrace(new PrintWriter(sw));
                    String trace = sw.toString();
                    if (trace.length() > 3500) trace = trace.substring(0, 3500);
                    String when = new java.text.SimpleDateFormat("MMM d, h:mm a",
                            java.util.Locale.US).format(new java.util.Date());
                    // commit, not apply: the process is about to die.
                    app.getSharedPreferences("easywake", Context.MODE_PRIVATE).edit()
                            .putString(KEY, when + "\n" + trace).commit();
                    Prefs.putString(app, KEY, when + "\n" + trace);
                } catch (Throwable ignored) {
                }
                if (before != null) before.uncaughtException(t, e);
            }
        });
    }

    /** The saved note, or null if the app hasn't crashed since it was last cleared. */
    static String read(Context c) {
        String s = Prefs.getString(c, KEY);
        if (s == null || s.isEmpty()) {
            s = c.getSharedPreferences("easywake", Context.MODE_PRIVATE).getString(KEY, null);
        }
        return s == null || s.isEmpty() ? null : s;
    }

    static void clear(Context c) {
        Prefs.putString(c, KEY, "");
        c.getSharedPreferences("easywake", Context.MODE_PRIVATE).edit().remove(KEY).commit();
    }
}
