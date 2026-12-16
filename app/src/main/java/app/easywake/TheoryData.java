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
    // Slow-moving sources are kept longer than prices.
    private static long optAt, slowAt;
    private static String chain;
    private static TheoryX.Fred[] fred;
    private static java.util.List<TheoryX.Fc> forecasts;
    private static long[] earn;
    private static TheoryX.Fred curve, junk, fedRate;

    private TheoryData() {
    }

    private interface Put {
        void put(MarketData.Series s);
    }

    private static void daily(ExecutorService pool, final String symbol, final Put into) {
        pool.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    into.put(MarketData.fetchInterval(symbol, "1d", "2y"));
                } catch (Throwable t) {
                    // Left out.
                }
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
        pool.execute(new Runnable() {
            @Override
            public void run() {
                in.es = MarketData.fetchBars("ES=F", 1, true);
            }
        });
        pool.execute(new Runnable() {
            @Override
            public void run() {
                in.nq = MarketData.fetchBars("NQ=F", 1, true);
            }
        });
        final long now = in.now;
        // Oil, gold, copper, Bitcoin, and the overseas indexes.
        String[] more = {"CL=F", "GC=F", "HG=F", "BTC-USD", "TLT"};
        for (int i = 0; i < more.length; i++) {
            final int k = i;
            daily(pool, more[i], new Put() {
                @Override
                public void put(MarketData.Series s) {
                    if (k == 0) in.oil = s;
                    else if (k == 1) in.gold = s;
                    else if (k == 2) in.copper = s;
                    else if (k == 3) in.btc = s;
                    else in.tlt = s;
                }
            });
        }
        in.global = new MarketData.Series[TheoryX.GLOBAL.length];
        for (int i = 0; i < TheoryX.GLOBAL.length; i++) {
            final int k = i;
            pool.execute(new Runnable() {
                @Override
                public void run() {
                    in.global[k] = MarketData.fetchInterval(TheoryX.GLOBAL[k], "1d", "1mo");
                }
            });
        }
        // The fed funds future for the month after the next meeting.
        in.fedMeet = TheoryX.nextFed(now);
        if (in.fedMeet > 0) {
            final String contract = TheoryX.fedContract(in.fedMeet);
            pool.execute(new Runnable() {
                @Override
                public void run() {
                    in.fedFut = MarketData.fetchInterval(contract, "1d", "1mo");
                }
            });
        }
        // Breadth right now: only worth 26 requests while New York is trading.
        java.util.Calendar ny = java.util.Calendar.getInstance(
                java.util.TimeZone.getTimeZone("America/New_York"));
        int nyMin = ny.get(java.util.Calendar.HOUR_OF_DAY) * 60 + ny.get(java.util.Calendar.MINUTE);
        int dow = ny.get(java.util.Calendar.DAY_OF_WEEK);
        final boolean open = dow != java.util.Calendar.SATURDAY
                && dow != java.util.Calendar.SUNDAY && nyMin >= 590 && nyMin < 965;
        // The SPY options chain (a few megabytes), every 30 minutes.
        if (chain == null || now - optAt > 30 * 60000L) {
            optAt = now;
            pool.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        chain = MarketData.httpBig("https://cdn.cboe.com/api/global/"
                                + "delayed_quotes/options/SPY.json", 12000000);
                    } catch (Throwable e) {
                        chain = null;
                    }
                }
            });
        }
        // The economy's numbers, report forecasts and earnings dates, every 4 hours.
        if (fred == null || now - slowAt > 4 * 3600000L) {
            slowAt = now;
            final TheoryX.Fred[] fr = new TheoryX.Fred[TheoryX.FRED.length];
            fred = fr;
            java.util.Calendar c = java.util.Calendar.getInstance();
            c.add(java.util.Calendar.MONTH, -30);
            final String since = new java.text.SimpleDateFormat("yyyy-MM-dd",
                    java.util.Locale.US).format(c.getTime());
            for (int i = 0; i < fr.length; i++) {
                final int k = i;
                pool.execute(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            fr[k] = TheoryX.parseFred(TheoryX.FRED[k], MarketData.http(
                                    "https://fred.stlouisfed.org/graph/fredgraph.csv?id="
                                            + TheoryX.FRED[k] + "&cosd=" + since));
                        } catch (Throwable e) {
                            fr[k] = null;
                        }
                    }
                });
            }
            pool.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        forecasts = TheoryX.parseForecasts(MarketData.http(
                                "https://nfs.faireconomy.media/ff_calendar_thisweek.json"));
                    } catch (Throwable e) {
                        forecasts = null;
                    }
                }
            });
            pool.execute(new Runnable() {
                @Override
                public void run() {
                    earn = MarketData.earnings(Theory.MEGA);
                }
            });
            // The yield curve, junk-bond spread and fed funds rate (daily series).
            final String[] ids = {"T10Y2Y", "BAMLH0A0HYM2", "DFF"};
            java.util.Calendar c2 = java.util.Calendar.getInstance();
            c2.add(java.util.Calendar.MONTH, -4);
            final String from = new java.text.SimpleDateFormat("yyyy-MM-dd",
                    java.util.Locale.US).format(c2.getTime());
            for (int i = 0; i < ids.length; i++) {
                final int k = i;
                pool.execute(new Runnable() {
                    @Override
                    public void run() {
                        TheoryX.Fred f = null;
                        try {
                            f = TheoryX.parseFred(ids[k], MarketData.http(
                                    "https://fred.stlouisfed.org/graph/fredgraph.csv?id="
                                            + ids[k] + "&cosd=" + from));
                        } catch (Throwable e) {
                            // Left out.
                        }
                        if (k == 0) curve = f;
                        else if (k == 1) junk = f;
                        else fedRate = f;
                    }
                });
            }
        }
        pool.shutdown();
        try {
            pool.awaitTermination(90, TimeUnit.SECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        in.now = System.currentTimeMillis();
        // Breadth across the whole S&P 500 (shared with the heat map), every 15 minutes.
        in.wide = HeatData.closes(15 * 60000L, false, null);
        in.fred = fred;
        in.curve = curve;
        in.junk = junk;
        in.fedRate = fedRate;
        if (open && !MarketData.netOff) in.intra = HeatData.session();
        in.forecasts = forecasts;
        in.earn = earn;
        boolean any = false;
        if (fred != null) for (TheoryX.Fred f : fred) any |= f != null && f.v.length > 0;
        // Nothing came back: try again next time instead of waiting four hours.
        if (!any && forecasts == null && earn == null) slowAt = 0;
        try {
            String body = chain;
            if (body != null && in.spy != null && in.spy.ok()) {
                in.opt = TheoryX.parseChain(body, "SPY", in.spy.last, Theory.ymd(in.now));
                if (!in.opt.ok) chain = null;
            }
        } catch (Throwable e) {
            in.opt = null;
        }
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
        Theory.setTuning(Prefs.getString(c, "theoryW"));
        Theory.In in;
        Theory.Out out;
        try {
            in = fetch();
            out = Theory.read(in);
        } catch (Throwable t) {
            out = new Theory.Out();
            out.why = "The market couldn't be loaded this time. Try again in a minute.";
            return out;
        }
        if (out.ok) {
            lastIn = in;
            lastOut = out;
            lastAt = now;
            remember(c, out, now);
        }
        return out;
    }

    private static Rating.Track[][] records;
    private static int recordsDay;
    private static final Object RECORDS = new Object();

    /**
     * The track records behind the odds, worked out once a day (a couple of hundred past
     * days are rebuilt, which takes a few seconds). Call off the main thread. Null if there
     * is no reading yet.
     */
    static Rating.Track[][] records() {
        Theory.In in = lastIn;
        if (in == null) return null;
        synchronized (RECORDS) {
            int day = Theory.ymd(in.now);
            if (records == null || recordsDay != day) {
                try {
                    records = Theory.records(in, 250);
                } catch (Throwable t) {
                    return null;
                }
                recordsDay = day;
            }
            return records;
        }
    }

    /** Clears the saved track records, after the weights change. */
    static void forgetRecords() {
        synchronized (RECORDS) {
            records = null;
        }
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
                + "\t" + firstPlay.replace('\t', ' ').replace('\n', ' ') + "\t"
                + out.three.replace('\t', ' ') + "\t" + out.take.replace('\t', ' ') + "\t"
                + (out.mood.ok ? "Crowd mood " + out.mood.value + " of 100: "
                + out.mood.label.toLowerCase(java.util.Locale.US) : ""));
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
