package app.easywake;

import android.content.Context;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Downloads three months of daily closes (and company values) for the whole S&P 500. */
final class HeatData {
    interface Progress {
        void at(int done, int total);
    }

    private static volatile double[][] closes;
    private static volatile long at;
    private static volatile double[] caps;

    private HeatData() {
    }

    static int loaded(double[][] c) {
        int n = 0;
        if (c != null) for (double[] x : c) if (x != null && x.length >= 2) n++;
        return n;
    }

    /**
     * One array of closes per Sp500.ALL ticker (null where it didn't load). Kept in memory
     * for maxAgeMs. 26 requests of 20 tickers; if that feed gives nothing and slowOk is set,
     * falls back to one request per ticker (about 500, so only when someone is waiting for
     * the heat map). Call off the main thread.
     */
    static synchronized double[][] closes(long maxAgeMs, boolean slowOk, final Progress p) {
        long now = System.currentTimeMillis();
        if (closes != null && now - at < maxAgeMs && loaded(closes) > 50) return closes;
        final String[] all = Sp500.ALL;
        final double[][] fresh = new double[all.length][];
        final AtomicInteger done = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(6);
        for (int from = 0; from < all.length; from += 20) {
            final int start = from;
            pool.execute(new Runnable() {
                @Override
                public void run() {
                    String[] part = java.util.Arrays.copyOfRange(all, start,
                            Math.min(all.length, start + 20));
                    double[][] got = MarketData.spark(part);
                    System.arraycopy(got, 0, fresh, start, got.length);
                    if (p != null) p.at(done.addAndGet(part.length), all.length);
                }
            });
        }
        finish(pool, 60);
        if (loaded(fresh) < 50 && slowOk && !MarketData.netOff) {
            done.set(0);
            ExecutorService slow = Executors.newFixedThreadPool(8);
            for (int i = 0; i < all.length; i++) {
                final int k = i;
                slow.execute(new Runnable() {
                    @Override
                    public void run() {
                        MarketData.Series s = MarketData.fetchInterval(all[k], "1d", "3mo");
                        if (s != null && s.ok()) fresh[k] = s.values;
                        if (p != null) p.at(done.incrementAndGet(), all.length);
                    }
                });
            }
            finish(slow, 240);
        }
        if (loaded(fresh) > 50 || closes == null) {
            closes = fresh;
            at = now;
        }
        return closes;
    }

    private static volatile double[][] session;
    private static volatile long sessionAt;

    /**
     * Today's 5-minute closes for every ticker (null where it didn't load), kept 5 minutes.
     * 26 requests; used only while the stock market is open. Call off the main thread.
     */
    static synchronized double[][] session() {
        long now = System.currentTimeMillis();
        if (session != null && now - sessionAt < 5 * 60000L) return session;
        final String[] all = Sp500.ALL;
        final double[][] fresh = new double[all.length][];
        ExecutorService pool = Executors.newFixedThreadPool(6);
        for (int from = 0; from < all.length; from += 20) {
            final int start = from;
            pool.execute(new Runnable() {
                @Override
                public void run() {
                    String[] part = java.util.Arrays.copyOfRange(all, start,
                            Math.min(all.length, start + 20));
                    double[][] got = MarketData.spark(part, "1d", "5m");
                    System.arraycopy(got, 0, fresh, start, got.length);
                }
            });
        }
        finish(pool, 60);
        session = fresh;
        sessionAt = now;
        return fresh;
    }

    private static void finish(ExecutorService pool, int seconds) {
        pool.shutdown();
        try {
            pool.awaitTermination(seconds, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Each company's market value, in the order of Sp500.ALL, or null if it can't be had.
     * Saved for a week: values drift slowly and it takes eleven requests to refresh.
     */
    static synchronized double[] caps(Context c) {
        if (caps != null) return caps;
        String raw = Prefs.getString(c, "heatCaps");
        long now = System.currentTimeMillis();
        if (raw != null && raw.contains("|")) {
            try {
                String[] f = raw.substring(raw.indexOf('|') + 1).split(",");
                long when = Long.parseLong(raw.substring(0, raw.indexOf('|')));
                if (f.length == Sp500.ALL.length && now - when < 7 * 86400000L) {
                    double[] v = new double[f.length];
                    for (int i = 0; i < f.length; i++) v[i] = Double.parseDouble(f[i]);
                    caps = v;
                    return v;
                }
            } catch (Exception e) {
                // Damaged: fetch again.
            }
        }
        double[] v = new double[Sp500.ALL.length];
        int got = 0;
        for (int from = 0; from < v.length; from += 50) {
            String[] part = java.util.Arrays.copyOfRange(Sp500.ALL, from,
                    Math.min(v.length, from + 50));
            double[] one = MarketData.caps(part);
            if (one == null) {
                if (from == 0) return null;
                continue;
            }
            for (int i = 0; i < one.length; i++) {
                v[from + i] = one[i];
                if (one[i] > 0) got++;
            }
        }
        if (got < v.length / 2) return null;
        StringBuilder sb = new StringBuilder().append(now).append('|');
        for (int i = 0; i < v.length; i++) sb.append(i == 0 ? "" : ",").append((long) v[i]);
        Prefs.putString(c, "heatCaps", sb.toString());
        caps = v;
        return v;
    }
}
