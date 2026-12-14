package app.easywake;

import android.content.Context;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/** Downloads what Market Theory reads, keeps the newest reading, and logs one score a day. */
final class TheoryData {
    private static final String HIST = "theoryHist", LAST = "theoryLast";
    private static volatile Theory.In lastIn;
    private static volatile Theory.Out lastOut;
    private static volatile long lastAt;

    private TheoryData() {
    }

    private interface Put {
        void put(MarketData.Series s);
    }

    private static void daily(ExecutorService pool, final String symbol, final Put into) {
        pool.execute(new Runnable() {
            @Override
            public void run() {
                into.put(MarketData.fetchInterval(symbol, "1d", "2y"));
            }
        });
    }

    /** Downloads everything (about 30 small requests, six at a time). Call off the main thread. */
    static Theory.In fetch() {
        final Theory.In in = new Theory.In();
        in.now = System.currentTimeMillis();
        ExecutorService pool = Executors.newFixedThreadPool(6);
        for (int i = 0; i < Theory.INDEX.length; i++) {
            final int k = i;
            daily(pool, Theory.INDEX[i], new Put() {
                @Override
                public void put(MarketData.Series s) {
                    in.index[k] = s;
                }
            });
        }
        for (int i = 0; i < Theory.SECTOR.length; i++) {
            final int k = i;
            daily(pool, Theory.SECTOR[i], new Put() {
                @Override
                public void put(MarketData.Series s) {
                    in.sector[k] = s;
                }
            });
        }
        for (int i = 0; i < Theory.MEGA.length; i++) {
            final int k = i;
            daily(pool, Theory.MEGA[i], new Put() {
                @Override
                public void put(MarketData.Series s) {
                    in.mega[k] = s;
                }
            });
        }
        String[] one = {"^VIX", "^VIX3M", "SPY", "RSP", "HYG", "LQD", "^TNX", "DX-Y.NYB"};
        for (int i = 0; i < one.length; i++) {
            final int k = i;
            daily(pool, one[i], new Put() {
                @Override
                public void put(MarketData.Series s) {
                    if (k == 0) in.vix = s;
                    else if (k == 1) in.vix3m = s;
                    else if (k == 2) in.spy = s;
                    else if (k == 3) in.rsp = s;
                    else if (k == 4) in.hyg = s;
                    else if (k == 5) in.lqd = s;
                    else if (k == 6) in.tnx = s;
                    else in.dxy = s;
                }
            });
        }
        pool.execute(new Runnable() {
            @Override
            public void run() {
                in.tape = MarketData.fetchBars("SPY", 1, true);
            }
        });
        pool.shutdown();
        try {
            pool.awaitTermination(90, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        in.now = System.currentTimeMillis();
        return in;
    }

    /**
     * The newest reading: the one in memory if it's younger than maxAgeMs, otherwise a fresh
     * download. Call off the main thread. A reading that failed isn't kept.
     */
    static synchronized Theory.Out get(Context c, long maxAgeMs) {
        long now = System.currentTimeMillis();
        if (lastOut != null && now - lastAt < maxAgeMs) return lastOut;
        RateTools.init(c);
        Theory.In in = fetch();
        Theory.Out out = Theory.read(in);
        if (out.ok) {
            lastIn = in;
            lastOut = out;
            lastAt = now;
            remember(c, out, now);
        }
        return out;
    }

    /** What the newest reading was built from (for the track record), or null. */
    static Theory.In inputs() {
        return lastIn;
    }

    static long age() {
        return lastOut == null ? Long.MAX_VALUE : System.currentTimeMillis() - lastAt;
    }

    /** One line per trading day, newest last: "20261214\tscore\tregime". Keeps 120 days. */
    private static void remember(Context c, Theory.Out out, long now) {
        String firstPlay = out.play.isEmpty() ? "" : out.play.get(0);
        for (String x : out.play) {
            if (x.startsWith("Today") || x.startsWith("Before the open")) firstPlay = x;
        }
        Prefs.putString(c, LAST, now + "\t" + out.score + "\t" + out.regime + "\t" + out.day
                + "\t" + firstPlay.replace('\t', ' ').replace('\n', ' '));
        Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("America/New_York"));
        cal.setTimeInMillis(now);
        int dow = cal.get(Calendar.DAY_OF_WEEK);
        if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) return;
        String day = String.valueOf(Theory.ymd(now));
        List<String[]> hist = history(c);
        if (!hist.isEmpty() && hist.get(hist.size() - 1)[0].equals(day)) {
            hist.remove(hist.size() - 1);
        }
        hist.add(new String[]{day, String.valueOf(out.score), out.regime});
        StringBuilder sb = new StringBuilder();
        for (int i = Math.max(0, hist.size() - 120); i < hist.size(); i++) {
            String[] h = hist.get(i);
            sb.append(h[0]).append('\t').append(h[1]).append('\t').append(h[2]).append('\n');
        }
        Prefs.putString(c, HIST, sb.toString());
    }

    static List<String[]> history(Context c) {
        List<String[]> out = new ArrayList<>();
        String raw = Prefs.getString(c, HIST);
        if (raw == null) return out;
        for (String line : raw.split("\n")) {
            String[] f = line.split("\t");
            if (f.length >= 3) out.add(f);
        }
        return out;
    }

    /** The saved summary for the front page: {time ms, score, regime, day, first play}, or null. */
    static String[] saved(Context c) {
        String raw = Prefs.getString(c, LAST);
        if (raw == null) return null;
        String[] f = raw.split("\t", -1);
        return f.length >= 5 ? f : null;
    }
}
