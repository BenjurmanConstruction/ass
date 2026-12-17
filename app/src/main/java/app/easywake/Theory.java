package app.easywake;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Market Theory: reads the big indexes, volatility, breadth, risk appetite, rates and the
 * dollar, today's tape and the economic calendar, and boils them down to one score
 * (-100 bearish to +100 bullish), a name for the kind of market and the kind of day, and how
 * that kind of day is usually traded. Pure Java so it can be checked off the phone
 * (tools/theory-check). Everything here is a rule of thumb, not advice.
 */
final class Theory {
    static final String[] INDEX = {"^GSPC", "^IXIC", "^DJI", "^RUT"};
    static final String[] INDEX_NAME = {"S&P 500", "Nasdaq", "Dow", "Russell 2000"};
    static final String[] SECTOR = {"XLK", "XLC", "XLY", "XLF", "XLI", "XLB", "XLE", "XLV",
            "XLP", "XLU", "XLRE"};
    static final String[] SECTOR_NAME = {"Tech", "Communications", "Consumer spending",
            "Banks and finance", "Industrials", "Materials", "Energy", "Health care",
            "Staples", "Utilities", "Real estate"};
    static final String[] MEGA = {"NVDA", "AAPL", "MSFT", "AMZN", "GOOGL", "META", "TSLA"};

    /** Everything the theory reads. Any series may be null or empty: its part is skipped. */
    static final class In {
        /** Daily bars, about a year or more. */
        MarketData.Series[] index = new MarketData.Series[INDEX.length];
        MarketData.Series[] sector = new MarketData.Series[SECTOR.length];
        MarketData.Series[] mega = new MarketData.Series[MEGA.length];
        MarketData.Series vix, vix3m, spy, rsp, hyg, lqd, tnx, dxy, tlt;
        /** SPY 5-minute bars over the last few days, pre-market and after-hours included. */
        MarketData.Series tape;
        /** S&P and Nasdaq futures, 5-minute bars, for the move since the 4 PM close. */
        MarketData.Series es, nq;
        /** Daily closes of TheoryX.WIDE, about three months each. */
        double[][] wide;
        TheoryX.Opt opt;
        TheoryX.Fred[] fred;
        java.util.List<TheoryX.Fc> forecasts;
        /** When each of MEGA reports earnings next (epoch ms, 0 unknown). */
        long[] earn;
        /** Daily bars: crude oil, gold, copper, Bitcoin, and TheoryX.GLOBAL's indexes. */
        MarketData.Series oil, gold, copper, btc;
        MarketData.Series[] global;
        /** FRED: 10-year minus 2-year, junk-bond spread, effective fed funds rate. */
        TheoryX.Fred curve, junk, fedRate;
        /** The fed funds future for the month after the next meeting, and that meeting. */
        MarketData.Series fedFut;
        long fedMeet;
        /** Today's 5-minute closes for each S&P 500 stock (only while the market is open). */
        double[][] intra;
        /** Per S&P 500 stock: {today's volume, today's percent change, last earnings time ms}. */
        double[][] quote;
        /** Chip stocks (SMH), daily bars. */
        MarketData.Series smh;
        long now;
        /** False when replaying the past: the calendar and today's tape are left out. */
        boolean live = true;
    }

    // Which part is which, for the weights.
    static final int K_TREND = 0, K_BREADTH = 1, K_FEAR = 2, K_APPETITE = 3, K_RATES = 4,
            K_TAPE = 5, K_NEWS = 6, K_FUTURES = 7, K_SEASON = 8, K_WIDE = 9, K_MACRO = 10,
            K_ROTATION = 11, K_CREDIT = 12, K_CROSS = 13, K_GLOBAL = 14, K_INTRA = 15,
            K_FED = 16, K_SWING = 17;
    static final String[] K_NAME = {"Trend of the indexes", "Sector breadth", "Fear (the VIX)",
            "Risk appetite", "Rates and the dollar", "Today's tape", "Reaction to reports",
            "Overnight futures", "Calendar habits", "Breadth across the S&P 500",
            "The economy's numbers", "Sector rotation", "Bonds and credit",
            "Oil, metals and Bitcoin", "Overseas markets", "Breadth right now",
            "Fed expectations", "Short-term trend of the indexes"};
    /** Each part's normal share of the score. */
    static final double[] BASE = {30, 14, 20, 15, 5, 10, 5, 8, 3, 12, 6, 6, 6, 5, 5, 8, 3, 30};

    // ------------------------------------------------------------------ how the scores are built
    //
    // Three scores, because one number can't say "strong uptrend having a bad day":
    //   BIG   the big picture, weeks to months
    //   WEEK  this week, the next few days
    //   TODAY the session that's on (or the next open, from futures and overseas)
    // Every part sits in one of five buckets. Parts are averaged inside their bucket first,
    // then the buckets are combined with fixed shares, so five different measures of
    // breadth can't outvote the trend, and a feed that fails to load can't swing the total.

    static final int BIG = 0, WEEK = 1, TODAY = 2;
    static final String[] H_NAME = {"Big picture", "This week", "Today"};
    static final int B_TREND = 0, B_BREADTH = 1, B_FEAR = 2, B_MACRO = 3, B_TAPE = 4;
    static final String[] B_NAME = {"Trend", "Breadth", "Fear, credit and risk appetite",
            "Economy, news and calendar", "The tape"};
    /** Each bucket's share of each score (rows BIG, WEEK, TODAY). */
    static final double[][] SHARE = {
            {40, 25, 25, 10, 0},
            {35, 25, 25, 15, 0},
            {0, 25, 10, 10, 55}};
    /** Which bucket each part (by key) belongs to. */
    static final int[] BUCKET = {B_TREND, B_BREADTH, B_FEAR, B_FEAR, B_MACRO, B_TAPE, B_MACRO,
            B_TAPE, B_MACRO, B_BREADTH, B_MACRO, B_BREADTH, B_FEAR, B_FEAR, B_TAPE, B_BREADTH,
            B_MACRO, B_TREND};
    /** How much each part (by key) says about each horizon: {BIG, WEEK, TODAY}. */
    static final double[][] SAYS = {
            {1, 0.25, 0},     // long trend of the indexes
            {1, 0.5, 0},      // sector breadth
            {0.6, 1, 0.5},    // the VIX
            {0.7, 1, 0},      // risk appetite
            {0.4, 1, 0},      // rates and the dollar
            {0, 0, 1},        // today's tape
            {0, 1, 0.3},      // reaction to reports
            {0, 0, 1},        // overnight futures
            {0, 0.3, 1},      // calendar habits
            {0.7, 1, 0.3},    // breadth across the S&P 500
            {1, 0.3, 0},      // the economy's numbers
            {1, 0.5, 0},      // sector rotation
            {1, 0.3, 0},      // bonds and credit
            {0.6, 0.6, 0},    // oil, metals and Bitcoin
            {0, 0, 1},        // overseas markets
            {0, 0, 1},        // breadth right now
            {0, 1, 0},        // Fed expectations
            {0.25, 1, 0}};    // short-term trend of the indexes

    static final int NONE = Integer.MIN_VALUE;

    /** One bucket's reading for each horizon (NONE where it has nothing to say). */
    static final class Bucket {
        String name = "";
        final int[] score = {NONE, NONE, NONE};
        final List<Part> parts = new ArrayList<>();
    }
    /** Multipliers on BASE: 1 is normal. Set from saved tuning with setTuning(). */
    static final double[] MULT = {1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1, 1};

    static void setTuning(String raw) {
        java.util.Arrays.fill(MULT, 1);
        if (raw == null || raw.isEmpty()) return;
        String[] f = raw.split(",");
        for (int i = 0; i < MULT.length && i < f.length; i++) {
            try {
                MULT[i] = Math.max(0.25, Math.min(2, Double.parseDouble(f[i].trim())));
            } catch (Exception e) {
                MULT[i] = 1;
            }
        }
    }

    static String tuningText(double[] m) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < m.length; i++) sb.append(i == 0 ? "" : ",").append(f("%.2f", m[i]));
        return sb.toString();
    }

    static final class Part {
        String name = "";
        int key;
        int score;
        double weight;
        /** A raw figure some rules need (breadth: percent of stocks over their 50-day). */
        double extra = Double.NaN;
        final List<String> lines = new ArrayList<>();
    }

    static final class Out {
        boolean ok;
        String why = "";
        /** The headline number: the This-week score. */
        int score;
        /** The three scores, by horizon (NONE if one can't be read). */
        final int[] scores = {NONE, NONE, NONE};
        /** "Today", or "Next open" when it's read from futures and overseas alone. */
        String todayName = "Today";
        final Bucket[] buckets = new Bucket[B_NAME.length];
        /** How many buckets lean the same way as this week's score, out of how many. */
        int agree, agreeOf, against;
        /** +1 fear and breadth are washed out together, -1 everything is overheated. */
        int extreme;
        /** The crowd-mood meter (0 fear to 100 greed); never part of the scores. */
        TheoryX.Mood mood = new TheoryX.Mood();
        /** One sentence putting the three scores together. */
        String take = "";
        /** The three scores on one line. */
        String three = "";
        String label = "", regime = "", regimeWhy = "", day = "", dayWhy = "", headline = "";
        /** The S&P's usual daily swing implied by the VIX, in percent (NaN if no VIX). */
        double swing = Double.NaN;
        final List<Part> parts = new ArrayList<>();
        final List<String> indexNotes = new ArrayList<>();
        final List<String> play = new ArrayList<>();
        final List<String> careful = new ArrayList<>();
        final List<String> levels = new ArrayList<>();
        final List<String> news = new ArrayList<>();
        String leaders = "", laggards = "";
        /** True in the week of monthly options expiration. */
        boolean opex;
        /** S&P stocks at three-month highs and lows: counts, and the strongest / weakest
         * eight as indexes into Sp500.ALL with their one-month change. */
        int highs, lows;
        int[] leadIdx = new int[0], lagIdx = new int[0];
        double[] leadPct = new double[0], lagPct = new double[0];
        /** Extra reads, each its own card (TheoryMore). None of them moves the scores. */
        final List<TheoryMore.Sec> more = new ArrayList<>();
        /** Which outside sources didn't load, in plain words. */
        final List<String> missing = new ArrayList<>();
    }

    private Theory() {
    }

    // ------------------------------------------------------------------ small sums

    private static boolean has(MarketData.Series s, int bars) {
        return s != null && s.ok() && s.values.length >= bars;
    }

    private static double clamp(double v) {
        return v < -1 ? -1 : v > 1 ? 1 : v;
    }

    /** Percent change over the last n bars. */
    static double pct(MarketData.Series s, int n) {
        double[] c = s.values;
        return (c[c.length - 1] / c[c.length - 1 - n] - 1) * 100;
    }

    private static double last(MarketData.Series s) {
        return s.values[s.values.length - 1];
    }

    private static double sma(MarketData.Series s, int n) {
        return FullChart.sma(s.values, n)[s.values.length - 1];
    }

    /** y at x on straight lines through the points (x0,y0, x1,y1, ...), flat past the ends. */
    static double lerp(double x, double... pts) {
        if (x <= pts[0]) return pts[1];
        for (int i = 2; i < pts.length; i += 2) {
            if (x <= pts[i]) {
                double f = (x - pts[i - 2]) / (pts[i] - pts[i - 2]);
                return pts[i - 1] + f * (pts[i + 1] - pts[i - 1]);
            }
        }
        return pts[pts.length - 1];
    }

    private static Calendar ny(long t) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("America/New_York"));
        c.setTimeInMillis(t);
        return c;
    }

    static int ymd(long t) {
        return Econ.ymd(ny(t));
    }

    private static int minute(long t) {
        Calendar c = ny(t);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    private static String px(double v) {
        return FullChart.price(v);
    }

    private static String f(String fmt, Object... a) {
        return String.format(Locale.US, fmt, a);
    }

    // ------------------------------------------------------------------ the parts

    /**
     * Where the four indexes sit on their daily charts: {the long trend (the 200-day, the
     * 50 over the 200, distance from the high), the short-term trend (the daily setup
     * rating)}. Null if no index loaded.
     */
    private static Part[] trend(In in, Out out) {
        Part p = new Part(), q = new Part();
        p.name = "Long trend of the indexes";
        p.key = K_TREND;
        q.name = "Short-term trend of the indexes";
        q.key = K_SWING;
        double sum = 0, swing = 0, wsum = 0;
        int n = 0, bull = 0, bear = 0, over200 = 0;
        for (int i = 0; i < INDEX.length; i++) {
            MarketData.Series s = in.index[i];
            if (!has(s, 210)) continue;
            Rating.Result r = Rating.rate(s, false);
            if (!r.ok) continue;
            double px = last(s), m50 = sma(s, 50), m200 = sma(s, 200);
            double hi = 0;
            for (int k = Math.max(0, s.hi.length - 252); k < s.hi.length; k++) {
                hi = Math.max(hi, s.hi[k]);
            }
            double off = (hi - px) / hi * 100;
            double lt = (px > m200 ? 35 : -35) + (m50 > m200 ? 35 : -35)
                    + clamp((7.5 - off) / 7.5) * 30;
            double w = i == 0 ? 1.5 : 1;
            sum += lt * w;
            swing += r.score * w;
            wsum += w;
            n++;
            if (px > m200) over200++;
            if (r.score >= 25) bull++;
            else if (r.score <= -25) bear++;
            out.indexNotes.add(f("%s  %s\n%s %s  \u00b7  %s\n%.1f%% off its 52-week high, %s "
                            + "its 50-day (%s) and %s its 200-day (%s)", INDEX_NAME[i], px(px),
                    Rating.label(r.score), Rating.signed(r.score), Rating.setup(r),
                    off, px > m50 ? "above" : "below", px(m50),
                    px > m200 ? "above" : "below", px(m200)));
        }
        if (n == 0) return null;
        p.score = (int) Math.round(sum / wsum);
        q.score = (int) Math.round(swing / wsum);
        p.lines.add(over200 + " of " + n + " indexes are above their 200-day average");
        q.lines.add(bull + " of " + n + " indexes rate bullish on the daily chart, " + bear
                + " bearish");
        if (bull > 0 && bear > 0) {
            q.lines.add("The indexes disagree with each other, which usually means a "
                    + "pickier, choppier market");
        }
        return new Part[]{p, q};
    }

    /** How many parts of the market are joining in. */
    private static Part breadth(In in, Out out) {
        Part p = new Part();
        p.name = "Sector breadth (how much of the market is joining in)";
        p.key = K_BREADTH;
        double sum = 0, w = 0;
        int n = 0, over50 = 0, over200 = 0;
        double[] perf = new double[SECTOR.length];
        boolean[] got = new boolean[SECTOR.length];
        for (int i = 0; i < SECTOR.length; i++) {
            MarketData.Series s = in.sector[i];
            if (!has(s, 210)) continue;
            n++;
            got[i] = true;
            perf[i] = pct(s, 20);
            if (last(s) > sma(s, 50)) over50++;
            if (last(s) > sma(s, 200)) over200++;
        }
        if (n >= 6) {
            p.extra = 100.0 * over50 / n;
            sum += (2.0 * over50 / n - 1) * 100 * 0.45 + (2.0 * over200 / n - 1) * 100 * 0.2;
            w += 0.65;
            p.lines.add(over50 + " of " + n + " sectors are above their 50-day average, "
                    + over200 + " above their 200-day");
            StringBuilder top = new StringBuilder(), bot = new StringBuilder();
            boolean[] used = new boolean[SECTOR.length];
            for (int pick = 0; pick < 3; pick++) {
                int hi = -1, lo = -1;
                for (int i = 0; i < SECTOR.length; i++) {
                    if (!got[i] || used[i]) continue;
                    if (hi < 0 || perf[i] > perf[hi]) hi = i;
                }
                if (hi >= 0) {
                    used[hi] = true;
                    top.append(pick == 0 ? "" : ", ").append(SECTOR_NAME[hi])
                            .append(f(" %+.1f%%", perf[hi]));
                }
                for (int i = 0; i < SECTOR.length; i++) {
                    if (!got[i] || used[i]) continue;
                    if (lo < 0 || perf[i] < perf[lo]) lo = i;
                }
                if (lo >= 0) {
                    used[lo] = true;
                    bot.append(pick == 0 ? "" : ", ").append(SECTOR_NAME[lo])
                            .append(f(" %+.1f%%", perf[lo]));
                }
            }
            out.leaders = top.toString();
            out.laggards = bot.toString();
        }
        if (has(in.rsp, 21) && has(in.spy, 21)) {
            double rel = pct(in.rsp, 20) - pct(in.spy, 20);
            sum += clamp(rel / 2.5) * 100 * 0.15;
            w += 0.15;
            if (rel <= -1.5) {
                p.lines.add(f("The average stock is lagging the S&P by %.1f%% this month: a "
                        + "few giants are carrying the index", -rel));
            } else if (rel >= 1.5) {
                p.lines.add(f("The average stock is beating the S&P by %.1f%% this month: "
                        + "the move is broad", rel));
            }
        }
        int megaN = 0, megaBull = 0, megaBear = 0;
        for (MarketData.Series s : in.mega) {
            if (!has(s, 210)) continue;
            Rating.Result r = Rating.rate(s, false);
            if (!r.ok) continue;
            megaN++;
            if (r.score >= 25) megaBull++;
            else if (r.score <= -25) megaBear++;
        }
        if (megaN >= 4) {
            sum += (megaBull - megaBear) * 100.0 / megaN * 0.2;
            w += 0.2;
            p.lines.add(megaBull + " of the " + megaN + " biggest stocks rate bullish, "
                    + megaBear + " bearish");
        }
        if (w == 0) return null;
        p.score = (int) Math.round(sum / w);
        return p;
    }

    /** The VIX: how big a swing traders are paying to insure against. */
    private static Part fear(In in, Out out) {
        if (!has(in.vix, 25)) return null;
        Part p = new Part();
        p.name = "Fear (the VIX)";
        p.key = K_FEAR;
        double v = last(in.vix), avg = sma(in.vix, 20);
        out.swing = v / 16;
        double level = lerp(v, 12, 85, 15, 60, 18, 20, 21, -15, 25, -50, 30, -80, 40, -100);
        double change = clamp(-(v / avg - 1) / 0.25) * 100;
        double sum = level * 0.6 + change * 0.2, w = 0.8;
        p.lines.add(f("VIX %.1f (%s). That prices in S&P swings of about %.1f%% a day", v,
                v < 15 ? "calm" : v < 20 ? "normal" : v < 25 ? "nervous" : v < 30 ? "fearful"
                        : "panic", out.swing));
        if (v > avg * 1.15) p.lines.add(f("Fear is rising: %.0f%% over its 20-day average",
                (v / avg - 1) * 100));
        else if (v < avg * 0.87) p.lines.add("Fear is draining away from its 20-day average");
        if (has(in.vix3m, 1)) {
            double ratio = v / last(in.vix3m);
            sum += lerp(ratio, 0.82, 60, 0.92, 20, 1.0, -50, 1.1, -100) * 0.2;
            w += 0.2;
            if (ratio >= 1) {
                p.lines.add("Short-term fear is higher than three-month fear. That only "
                        + "happens under real stress");
            }
        }
        p.score = (int) Math.round(sum / w);
        return p;
    }

    /** Whether money is reaching for risk or hiding. */
    private static Part appetite(In in) {
        Part p = new Part();
        p.name = "Risk appetite";
        p.key = K_APPETITE;
        double sum = 0;
        int n = 0;
        if (has(in.hyg, 21) && has(in.lqd, 21)) {
            double rel = pct(in.hyg, 20) - pct(in.lqd, 20);
            sum += clamp(rel / 1.5) * 100;
            n++;
            if (rel <= -1) p.lines.add("Junk bonds are lagging safe bonds: lenders are "
                    + "getting nervous");
            else if (rel >= 1) p.lines.add("Junk bonds are beating safe bonds: lenders are "
                    + "relaxed");
        }
        if (has(in.sector[2], 21) && has(in.sector[8], 21)) {
            double rel = pct(in.sector[2], 20) - pct(in.sector[8], 20);
            sum += clamp(rel / 4) * 100;
            n++;
            if (rel >= 2) p.lines.add("Shoppers' stocks are beating staples: offense is "
                    + "leading");
            else if (rel <= -2) p.lines.add("Staples are beating shoppers' stocks: defense "
                    + "is leading");
        }
        if (has(in.index[3], 21) && has(in.index[0], 21)) {
            double rel = pct(in.index[3], 20) - pct(in.index[0], 20);
            sum += clamp(rel / 4) * 100;
            n++;
            if (rel >= 2) p.lines.add("Small companies are beating the S&P: risk is being "
                    + "bought");
            else if (rel <= -2) p.lines.add("Small companies are lagging the S&P");
        }
        if (n == 0) return null;
        p.score = (int) Math.round(sum / n);
        if (p.lines.isEmpty()) p.lines.add("No strong lean between risky and safe assets");
        return p;
    }

    /** Fast moves in rates or the dollar are a headwind for stocks. */
    private static Part rates(In in) {
        Part p = new Part();
        p.name = "Rates and the dollar";
        p.key = K_RATES;
        double sum = 0;
        int n = 0;
        if (has(in.tnx, 6)) {
            double[] c = in.tnx.values;
            double bps = (c[c.length - 1] - c[c.length - 6]) * 100;
            sum += -clamp(bps / 25) * 100;
            n++;
            p.lines.add(f("10-year yield %.2f%%, %s %.0f hundredths of a point this week%s",
                    c[c.length - 1], bps >= 0 ? "up" : "down", Math.abs(bps),
                    bps >= 15 ? ": a fast rise, which leans on stocks, tech most" : ""));
        }
        if (has(in.dxy, 6)) {
            double ch = pct(in.dxy, 5);
            sum += -clamp(ch / 2) * 100;
            n++;
            if (Math.abs(ch) >= 1) {
                p.lines.add(f("The dollar is %s %.1f%% this week", ch > 0 ? "up" : "down",
                        Math.abs(ch)));
            }
        }
        if (n == 0) return null;
        p.score = (int) Math.round(sum / n);
        return p;
    }

    // ------------------------------------------------------------------ today's tape

    static final int CLOSED = 0, PRE = 1, OPENING = 2, OPEN = 3, AFTER = 4;

    /** What SPY is doing in the session that's on (or the last one). */
    static final class Tape {
        int state = CLOSED;
        double prevClose = Double.NaN, prevHigh = Double.NaN, prevLow = Double.NaN;
        double open = Double.NaN, last = Double.NaN, vwap = Double.NaN, hi = Double.NaN,
                lo = Double.NaN, orHi = Double.NaN, orLo = Double.NaN, gap = Double.NaN,
                change = Double.NaN, above = Double.NaN;
        int crosses, minutes;
        String kind = "", why = "";
        int score;
        boolean scored;
    }

    /** dailyAtrPct: SPY's usual daily range in percent, for judging how big today is. */
    static Tape tape(MarketData.Series s, long now, double dailyAtrPct) {
        Tape t = new Tape();
        if (s == null || !s.ok() || s.hi.length != s.values.length || s.values.length < 30) {
            return t;
        }
        int n = s.values.length;
        int today = ymd(now), lastDay = ymd(s.times[n - 1]);
        // The session to read: today's if it has bars, otherwise the newest one.
        int day = lastDay;
        int first = n, firstReg = -1, lastReg = -1;
        for (int i = n - 1; i >= 0 && ymd(s.times[i]) == day; i--) first = i;
        for (int i = first; i < n; i++) {
            int m = minute(s.times[i]);
            if (m >= 570 && m < 960) {
                if (firstReg < 0) firstReg = i;
                lastReg = i;
            }
        }
        // Yesterday's regular session.
        int pe = -1;
        for (int i = first - 1; i >= 0; i--) {
            int m = minute(s.times[i]);
            if (m >= 570 && m < 960) {
                pe = i;
                break;
            }
        }
        if (pe >= 0) {
            int pd = ymd(s.times[pe]);
            t.prevClose = s.values[pe];
            t.prevHigh = -Double.MAX_VALUE;
            t.prevLow = Double.MAX_VALUE;
            for (int i = pe; i >= 0 && ymd(s.times[i]) == pd; i--) {
                int m = minute(s.times[i]);
                if (m < 570 || m >= 960) continue;
                t.prevHigh = Math.max(t.prevHigh, s.hi[i]);
                t.prevLow = Math.min(t.prevLow, s.lo[i]);
            }
        }
        t.last = s.values[n - 1];
        if (firstReg < 0) {
            // Nothing from regular hours yet on the newest day.
            if (day == today && minute(now) < 570 && !Double.isNaN(t.prevClose)) {
                t.state = PRE;
                t.gap = (t.last / t.prevClose - 1) * 100;
                t.kind = Math.abs(t.gap) < 0.25 ? "Flat before the open"
                        : f("Pointing to a %.1f%% gap %s", Math.abs(t.gap),
                        t.gap > 0 ? "up" : "down");
                t.why = "Pre-market prices are thin and can change by the open.";
                t.score = (int) Math.round(clamp(t.gap / 1.0) * 60);
                t.scored = true;
            }
            return t;
        }
        t.open = s.open[firstReg];
        if (!Double.isNaN(t.prevClose)) t.gap = (t.open / t.prevClose - 1) * 100;
        double pv = 0, vol = 0;
        t.hi = -Double.MAX_VALUE;
        t.lo = Double.MAX_VALUE;
        t.orHi = -Double.MAX_VALUE;
        t.orLo = Double.MAX_VALUE;
        int aboveN = 0, count = 0, side = 0;
        for (int i = firstReg; i <= lastReg; i++) {
            int m = minute(s.times[i]);
            if (m < 570 || m >= 960) continue;
            double typical = (s.hi[i] + s.lo[i] + s.values[i]) / 3;
            double v = Math.max(1, s.volume[i]);
            pv += typical * v;
            vol += v;
            double vw = pv / vol;
            t.hi = Math.max(t.hi, s.hi[i]);
            t.lo = Math.min(t.lo, s.lo[i]);
            if (m < 600) {
                t.orHi = Math.max(t.orHi, s.hi[i]);
                t.orLo = Math.min(t.orLo, s.lo[i]);
            }
            count++;
            int sd = s.values[i] > vw ? 1 : -1;
            if (sd > 0) aboveN++;
            if (side != 0 && sd != side) t.crosses++;
            side = sd;
        }
        t.vwap = pv / vol;
        t.above = count == 0 ? 0.5 : (double) aboveN / count;
        double px = s.values[lastReg];
        t.last = px;
        t.minutes = minute(s.times[lastReg]) - 570 + 5;
        if (!Double.isNaN(t.prevClose)) t.change = (px / t.prevClose - 1) * 100;
        boolean live = day == today && minute(now) >= 570 && minute(now) < 960;
        t.state = !live ? (day == today ? AFTER : CLOSED) : t.minutes < 30 ? OPENING : OPEN;

        double atr = dailyAtrPct > 0 ? dailyAtrPct : 1;
        double fromOpen = (px / t.open - 1) * 100;
        double range = (t.hi - t.lo) / px * 100;
        boolean bigGap = !Double.isNaN(t.gap) && Math.abs(t.gap) >= 0.4;
        if (t.state == OPENING) {
            t.kind = "The opening half hour";
            t.why = "The first 30 minutes set the opening range. Its high and low are the "
                    + "lines to watch for the rest of the day.";
        } else if (bigGap && t.gap > 0 && px < t.open && px < t.vwap && px > t.prevClose) {
            t.kind = "Gap up being sold";
            t.why = f("Opened %.1f%% higher but has traded down from the open and sits "
                    + "under VWAP. Yesterday's close (%s) hasn't been reached yet.", t.gap,
                    px(t.prevClose));
        } else if (bigGap && t.gap < 0 && px > t.open && px > t.vwap && px < t.prevClose) {
            t.kind = "Gap down being bought";
            t.why = f("Opened %.1f%% lower but has traded up from the open and sits over "
                    + "VWAP. Yesterday's close (%s) hasn't been reached yet.", -t.gap,
                    px(t.prevClose));
        } else if (px > t.orHi && t.above >= 0.75 && px > t.vwap && fromOpen >= 0.5 * atr) {
            t.kind = "Trend day up";
            t.why = f("Above the opening range, above VWAP for %.0f%% of the day and up "
                    + "%.1f%% from the open.", t.above * 100, fromOpen);
        } else if (px < t.orLo && t.above <= 0.25 && px < t.vwap && fromOpen <= -0.5 * atr) {
            t.kind = "Trend day down";
            t.why = f("Below the opening range, under VWAP for %.0f%% of the day and down "
                    + "%.1f%% from the open.", (1 - t.above) * 100, -fromOpen);
        } else if (t.crosses >= 4 || (px <= t.orHi && px >= t.orLo && t.minutes >= 90)) {
            t.kind = "Range day (chop)";
            t.why = f("Price has crossed VWAP %d times and is %s the opening range. "
                    + "Today's range is %.1f%% against a usual %.1f%%.", t.crosses,
                    px <= t.orHi && px >= t.orLo ? "still inside" : "back near", range, atr);
        } else if (px > t.vwap) {
            t.kind = "Leaning up";
            t.why = "Over VWAP, but not a clean trend day so far.";
        } else {
            t.kind = "Leaning down";
            t.why = "Under VWAP, but not a clean trend day so far.";
        }
        double sc = (px > t.vwap ? 35 : -35);
        if (!Double.isNaN(t.change)) sc += clamp(t.change / atr) * 35;
        if (t.state != OPENING) sc += px > t.orHi ? 30 : px < t.orLo ? -30 : 0;
        t.score = (int) Math.round(Math.max(-100, Math.min(100, sc)));
        t.scored = true;
        return t;
    }

    // ------------------------------------------------------------------ the calendar

    /** Scheduled reports around now, and how the S&P took the ones already out. */
    private static Part news(In in, Out out) {
        int today = ymd(in.now);
        MarketData.Series spx = in.index[0];
        double sum = 0;
        int n = 0;
        for (Econ.Ev e : Econ.between(Econ.addDays(today, -7), Econ.addDays(today, 2))) {
            if (e.level() < 2) continue;
            long at = Econ.at(e);
            String when = e.day == today ? "Today" : Econ.dayLong(e.day);
            if (at > in.now) {
                out.news.add(when + ", " + clockNy(e) + " New York: " + e.name() + " ("
                        + e.impact().toLowerCase(Locale.US) + " impact, still to come)");
                continue;
            }
            // Out already: how did the S&P close that day (or trade so far)?
            String took = "";
            if (has(spx, 3) && e.type != Econ.WATCH) {
                int k = -1;
                for (int i = spx.values.length - 1; i >= 1; i--) {
                    if (ymd(spx.times[i]) == e.day) {
                        k = i;
                        break;
                    }
                }
                if (k > 0) {
                    double mv = (spx.values[k] / spx.values[k - 1] - 1) * 100;
                    took = f(": the S&P %s %.1f%% that day, so the market took it %s",
                            mv >= 0 ? "rose" : "fell", Math.abs(mv),
                            mv >= 0.5 ? "well" : mv <= -0.5 ? "badly" : "in stride");
                    int age = Math.max(0, spx.values.length - 1 - k);
                    sum += clamp(mv / 1.2) * 100 * (age <= 1 ? 1 : 0.5);
                    n++;
                }
            }
            out.news.add(when + ": " + e.name() + " came out" + took);
        }
        if (n == 0) return null;
        Part p = new Part();
        p.name = "Reaction to the latest reports";
        p.key = K_NEWS;
        p.score = (int) Math.round(Math.max(-100, Math.min(100, sum / n)));
        p.lines.add("How the S&P traded on the days of the last " + n + " big report"
                + (n == 1 ? "" : "s") + ". The app sees the reaction, not the numbers "
                + "themselves");
        return p;
    }

    private static String clockNy(Econ.Ev e) {
        int m = e.etMinutes();
        int h = m / 60 % 12 == 0 ? 12 : m / 60 % 12;
        return f("%d:%02d %s", h, m % 60, m >= 720 ? "PM" : "AM");
    }

    /** The biggest report still to come today, or null. */
    private static Econ.Ev pending(In in) {
        Econ.Ev best = null;
        for (Econ.Ev e : Econ.on(ymd(in.now))) {
            if (Econ.at(e) > in.now && (best == null || e.level() > best.level())) best = e;
        }
        return best;
    }

    // ------------------------------------------------------------------ the verdict

    static Out read(In in) {
        try {
            return read0(in);
        } catch (Throwable t) {
            // One bad feed must never take the app down.
            Out out = new Out();
            out.why = "The market couldn't be read this time (" + t.getClass().getSimpleName()
                    + "). Try again in a minute.";
            return out;
        }
    }

    private static Out read0(In in) {
        Out out = new Out();
        Part[] both = trend(in, out);
        if (both == null) {
            out.why = "The index prices didn't load. Check the internet and try again.";
            return out;
        }
        Part trend = both[0];
        out.parts.add(trend);
        out.parts.add(both[1]);
        Part b = breadth(in, out);
        if (b != null) out.parts.add(b);
        Part fear = fear(in, out);
        if (fear != null) out.parts.add(fear);
        Part ap = appetite(in);
        if (ap != null) out.parts.add(ap);
        Part rt = rates(in);
        if (rt != null) out.parts.add(rt);

        Tape tape = null;
        Econ.Ev wait = null;
        if (in.live) {
            double atrPct = 1;
            if (has(in.spy, 20)) {
                atrPct = Rating.atr(in.spy.hi, in.spy.lo, in.spy.values) / last(in.spy) * 100;
            }
            tape = tape(in.tape, in.now, atrPct);
            if (tape.scored) {
                Part tp = new Part();
                tp.name = tape.state == PRE ? "Before the open" : tape.state == OPEN
                        || tape.state == OPENING ? "Today's tape (SPY)" : "The last session (SPY)";
                tp.key = K_TAPE;
                tp.weight = tape.state == OPEN ? 1 : 0.6;
                tp.score = tape.score;
                tp.lines.add(tape.kind + (Double.isNaN(tape.change) ? ""
                        : f(", %+.1f%% on the day", tape.change)));
                out.parts.add(tp);
            }
            Part nw = news(in, out);
            if (nw != null) out.parts.add(nw);
            wait = pending(in);
            Part fu = TheoryX.futures(in);
            if (fu != null) out.parts.add(fu);
            Part wd = TheoryX.wide(in.wide);
            if (wd != null) out.parts.add(wd);
            else out.missing.add("breadth across the S&P 500");
            Part mc = TheoryX.macro(in.fred, in.forecasts, in.now, out);
            if (mc != null) out.parts.add(mc);
            else out.missing.add("the economy's numbers");
            if (in.forecasts == null || in.forecasts.isEmpty()) {
                out.missing.add("report forecasts");
            }
            TheoryX.upcoming(in.forecasts, in.now, out);
            TheoryX.earnings(in.earn, in.now, out);
            if (in.earn == null) out.missing.add("earnings dates");
            if (in.opt == null || !in.opt.ok) out.missing.add("options positioning");
            Part cr = TheoryX.credit(in.curve, in.junk);
            if (cr != null) out.parts.add(cr);
            else out.missing.add("bonds and credit");
            Part gl = TheoryX.overseas(in);
            if (gl != null) out.parts.add(gl);
            Part ib = TheoryX.intraBreadth(in.intra);
            if (ib != null) out.parts.add(ib);
            Part fd = TheoryX.fed(in.fedFut, in.fedRate, in.fedMeet, in.now, out);
            if (fd != null) out.parts.add(fd);
            else out.missing.add("Fed expectations");
            TheoryX.leaders(in.wide, out);
            out.more.addAll(TheoryMore.read(in, out));
            if (in.quote == null) out.missing.add("today's volume and earnings by stock");
        }
        Part sn = TheoryX.season(in, out);
        if (sn != null) out.parts.add(sn);
        Part ro = TheoryX.rotation(in);
        if (ro != null) out.parts.add(ro);
        Part cx = TheoryX.cross(in);
        if (cx != null) out.parts.add(cx);
        else if (in.live) out.missing.add("oil, metals and Bitcoin");

        combine(in, out, fear);
        regime(in, out, trend.score, b == null ? 0 : b.score);
        dayType(out, tape, wait);
        playbook(in, out, tape, wait);
        if (in.live && in.opt != null && has(in.spy, 1)) {
            TheoryX.options(in.opt, tape != null && !Double.isNaN(tape.last) ? tape.last
                    : last(in.spy), out);
        }
        if (out.extreme > 0) {
            out.play.add(0, "Washed out: fear is extreme and almost nothing is above its "
                    + "50-day average. Sharp bounces usually start from readings like this. "
                    + "Shorts are late here, and long-term buyers start scaling in.");
        } else if (out.extreme < 0) {
            out.careful.add(0, "Overheated: fear is very low and almost everything is above "
                    + "its 50-day average. Pullbacks usually start from readings like this, "
                    + "so it's a poor spot to chase.");
        }
        StringBuilder head = new StringBuilder();
        for (int h = 0; h < 3; h++) {
            if (out.scores[h] == NONE) continue;
            head.append(head.length() == 0 ? "" : "  \u00b7  ").append(h == TODAY
                    ? out.todayName : H_NAME[h]).append(' ')
                    .append(Rating.label(out.scores[h]).toLowerCase(Locale.US)).append(' ')
                    .append(Rating.signed(out.scores[h]));
        }
        if (in.live) {
            try {
                out.mood = TheoryX.mood(in, true);
            } catch (Throwable t) {
                out.mood = new TheoryX.Mood();
            }
        }
        out.three = head.toString();
        out.headline = head + ". " + out.regime + ". " + out.day + ".";
        out.ok = true;
        return out;
    }

    /**
     * Turns the parts into bucket scores and the three horizon scores, applies the washout
     * and overheated rules to the This-week score, counts how many buckets agree, and writes
     * the one-sentence take.
     */
    private static void combine(In in, Out out, Part fear) {
        for (int b = 0; b < out.buckets.length; b++) {
            out.buckets[b] = new Bucket();
            out.buckets[b].name = B_NAME[b];
        }
        double[][] sum = new double[B_NAME.length][3], wt = new double[B_NAME.length][3];
        double over50 = Double.NaN;
        for (Part p : out.parts) {
            // weight starts as an optional scale (the tape counts less when shut).
            double scale = p.weight > 0 ? p.weight : 1;
            p.weight = scale * BASE[p.key] * MULT[p.key];
            int b = BUCKET[p.key];
            out.buckets[b].parts.add(p);
            for (int h = 0; h < 3; h++) {
                double w = p.weight * SAYS[p.key][h];
                sum[b][h] += p.score * w;
                wt[b][h] += w;
            }
            if (p.key == K_WIDE && !Double.isNaN(p.extra)) over50 = p.extra;
            else if (p.key == K_BREADTH && Double.isNaN(over50)) over50 = p.extra;
        }
        // Extremes: when fear and breadth are stretched together the crowd is usually
        // wrong-footed, so they stop adding to the This-week score in that direction.
        double vix = has(in.vix, 1) ? last(in.vix) : Double.NaN;
        boolean stress = has(in.vix, 1) && has(in.vix3m, 1) && vix / last(in.vix3m) >= 1;
        if (!Double.isNaN(vix) && !Double.isNaN(over50)) {
            if ((vix >= 28 || stress) && over50 <= 20) out.extreme = 1;
            else if (vix <= 12.5 && over50 >= 88) out.extreme = -1;
        }
        for (int b = 0; b < B_NAME.length; b++) {
            for (int h = 0; h < 3; h++) {
                if (wt[b][h] <= 0) continue;
                double v = sum[b][h] / wt[b][h];
                if (h == WEEK && (b == B_FEAR || b == B_BREADTH)) {
                    if (out.extreme > 0) v = Math.max(v, -25);
                    if (out.extreme < 0) v = Math.min(v, 25);
                }
                out.buckets[b].score[h] = (int) Math.round(v);
            }
        }
        // Today only exists if something is actually reading the tape or the next open.
        boolean tapeOn = out.buckets[B_TAPE].score[TODAY] != NONE;
        for (int h = 0; h < 3; h++) {
            if (h == TODAY && !tapeOn) continue;
            double s = 0, w = 0;
            for (int b = 0; b < B_NAME.length; b++) {
                if (out.buckets[b].score[h] == NONE || SHARE[h][b] <= 0) continue;
                s += out.buckets[b].score[h] * SHARE[h][b];
                w += SHARE[h][b];
            }
            if (w > 0) out.scores[h] = (int) Math.round(s / w);
        }
        boolean session = false;
        for (Part p : out.parts) session |= p.key == K_TAPE && p.name.startsWith("Today");
        out.todayName = session ? "Today" : "Next open";
        out.score = out.scores[WEEK] == NONE ? 0 : out.scores[WEEK];
        out.label = Rating.label(out.score);
        int side = out.score >= 10 ? 1 : out.score <= -10 ? -1 : 0;
        for (int b = 0; b < B_TAPE; b++) {
            int v = out.buckets[b].score[WEEK];
            if (v == NONE) continue;
            out.agreeOf++;
            int sd = v >= 10 ? 1 : v <= -10 ? -1 : 0;
            if (sd == side) out.agree++;
            else if (sd == -side && side != 0) out.against++;
        }
        out.take = take(out);
    }

    private static String take(Out out) {
        int big = out.scores[BIG], week = out.scores[WEEK], today = out.scores[TODAY];
        int b = big == NONE ? 0 : big >= 25 ? 1 : big <= -25 ? -1 : 0;
        int w = week == NONE ? 0 : week >= 25 ? 1 : week <= -25 ? -1 : 0;
        String s;
        if (b > 0) {
            s = w > 0 ? "Trend and momentum agree: the bulls have it."
                    : w < 0 ? "An uptrend under pressure: a pullback inside a bull market. "
                    + "Dips are for buying once they stop falling, not for shorting."
                    : "A bullish backdrop that's drifting this week.";
        } else if (b < 0) {
            s = w < 0 ? "Trend and momentum agree: the bears have it."
                    : w > 0 ? "A rally inside a downtrend: tradeable, but don't trust it yet."
                    : "A bearish backdrop that's pausing this week.";
        } else {
            s = w > 0 ? "No big trend, but this week leans up: trade it as a swing, not a "
                    + "new bull run." : w < 0 ? "No big trend, and this week leans down."
                    : "No trend on any time frame: range rules, smaller trades.";
        }
        if (today != NONE && week != NONE) {
            int t = today >= 25 ? 1 : today <= -25 ? -1 : 0;
            int lean = w != 0 ? w : b;
            if (t != 0 && lean != 0) {
                s += t == lean ? " " + out.todayName + " is going the same way."
                        : " " + out.todayName + " is going against it.";
            }
        }
        if (out.extreme > 0) s += " Fear and breadth are washed out together.";
        if (out.extreme < 0) s += " Everything is overheated together.";
        return s;
    }

    static final String R_CALM = "Calm uptrend", R_NERVOUS = "Uptrend with nerves",
            R_PULLBACK = "Pullback inside an uptrend", R_CORRECTION = "Correction",
            R_BEAR = "Downtrend", R_RALLY = "Rally inside a downtrend",
            R_RECOVER = "Recovery attempt", R_PANIC = "Panic selling",
            R_RANGE = "Sideways range";

    private static void regime(In in, Out out, int trendScore, int breadthScore) {
        MarketData.Series s = in.index[0];
        if (!has(s, 210)) s = in.spy;
        if (!has(s, 210)) {
            out.regime = trendScore >= 25 ? R_CALM : trendScore <= -25 ? R_BEAR : R_RANGE;
            return;
        }
        double px = last(s), m50 = sma(s, 50), m200 = sma(s, 200);
        double hi = 0;
        for (int k = Math.max(0, s.hi.length - 252); k < s.hi.length; k++) {
            hi = Math.max(hi, s.hi[k]);
        }
        double off = (hi - px) / hi * 100;
        double vix = has(in.vix, 1) ? last(in.vix) : 18;
        boolean stress = has(in.vix, 1) && has(in.vix3m, 1) && vix / last(in.vix3m) >= 1;
        Rating.Result r = Rating.rate(s, false);
        boolean flat = r.ok && !Double.isNaN(r.adx) && r.adx < 18 && Math.abs(r.score) < 25
                && Math.abs(px / m50 - 1) < 0.03;
        String where = f("The S&P is %.1f%% off its high, %s its 50-day and %s its 200-day, "
                        + "VIX %.0f.", off, px > m50 ? "above" : "below",
                px > m200 ? "above" : "below", vix);
        if (vix >= 30 || (stress && off >= 8)) {
            out.regime = R_PANIC;
        } else if (px > m200 && m50 > m200) {
            if (px > m50) out.regime = flat ? R_RANGE : vix >= 20 ? R_NERVOUS : R_CALM;
            else out.regime = off >= 10 ? R_CORRECTION : R_PULLBACK;
        } else if (px > m200) {
            out.regime = R_RECOVER;
        } else if (m50 > m200) {
            out.regime = off >= 10 ? R_CORRECTION : R_PULLBACK;
        } else {
            out.regime = px > m50 ? R_RALLY : R_BEAR;
        }
        out.regimeWhy = where + (breadthScore <= -25 && trendScore >= 25
                ? " The indexes look better than the average stock does." : "");
    }

    private static void dayType(Out out, Tape t, Econ.Ev wait) {
        if (t == null || t.kind.isEmpty()) {
            out.day = "Market closed";
            out.dayWhy = "No session is on. This is the read going into the next open.";
        } else if (t.state == AFTER || t.state == CLOSED) {
            out.day = "Market closed (last session: " + t.kind.toLowerCase(Locale.US) + ")";
            out.dayWhy = t.why;
        } else {
            out.day = t.kind;
            out.dayWhy = t.why;
        }
        if (wait != null) {
            out.dayWhy += " Still to come today at " + clockNy(wait) + " New York: "
                    + wait.shortName() + ".";
        }
    }

    private static void playbook(In in, Out out, Tape t, Econ.Ev wait) {
        List<String> p = out.play, c = out.careful;
        String rg = out.regime;
        // The kind of market.
        if (rg.equals(R_CALM)) {
            p.add("Buying dips is what has been working: pullbacks to VWAP or the 9 and 20 "
                    + "averages in strong stocks, in the direction of the trend.");
            p.add("Winners can be held longer than usual. Trends persist in calm markets.");
            c.add("Shorting strength. Weak-looking spots tend to get bought.");
        } else if (rg.equals(R_NERVOUS)) {
            p.add("The trend is still up, so longs on pullbacks are the higher-odds side, "
                    + "but take profits quicker: swings are bigger than the trend suggests.");
            c.add("Full-size positions. Bigger daily swings stop out normal-size stops.");
        } else if (rg.equals(R_PULLBACK)) {
            p.add("Wait for the dip to stop falling first: a higher low on the 15 or 30 "
                    + "minute chart, or a reclaim of VWAP, before buying.");
            p.add("For long-term buys this is the kind of market the dip check is for. "
                    + "Buying in pieces beats guessing the exact low.");
            c.add("Buying the first red candle. Pullbacks often take a second leg down.");
        } else if (rg.equals(R_CORRECTION)) {
            p.add("Bounces are sharp but often fail at the 20 and 50-day averages. Quick "
                    + "trades both ways work better than holding.");
            p.add("Long-term money: this is where quality goes on sale. Scale in slowly "
                    + "and check each name's long trend first.");
            c.add("Assuming the low is in. Wait for the S&P to get back over its 50-day.");
        } else if (rg.equals(R_BEAR)) {
            p.add("The higher-odds side is short, or out. Rallies into the 20-day average "
                    + "or VWAP tend to get sold.");
            p.add("If buying, keep it small and quick, and only the strongest stocks.");
            c.add("Buying dips the way you would in an uptrend. In downtrends, dips keep "
                    + "dipping.");
        } else if (rg.equals(R_RALLY)) {
            p.add("Counter-trend rallies can be fast and tradeable on the long side, but "
                    + "the 50 and 200-day averages overhead are where they usually stall.");
            c.add("Trusting it too soon. It isn't an uptrend again until the S&P holds "
                    + "above its 200-day.");
        } else if (rg.equals(R_RECOVER)) {
            p.add("The market is trying to turn. Leaders show up first: the stocks making "
                    + "new highs while the index is still repairing are the ones to watch.");
            c.add("Going all in. Recoveries often retest before they stick.");
        } else if (rg.equals(R_PANIC)) {
            p.add("Size down hard, or wait. Moves are huge both ways and stops get run.");
            p.add("Panics end with a washout day and a sharp reversal. The safer entry is "
                    + "after the VIX starts falling, not while it's still rising.");
            c.add("Catching the falling knife with full size, and holding shorts into a "
                    + "snap-back rally.");
        } else {
            p.add("Range rules: buy near the bottom of the range, sell near the top, and "
                    + "take profits fast. Breakouts fail more often than they work.");
            c.add("Chasing moves in the middle of the range.");
        }
        // The kind of day.
        if (t != null && (t.state == OPEN || t.state == OPENING || t.state == PRE)) {
            String k = t.kind;
            if (k.equals("Trend day up")) {
                p.add("Today: trend day up. Buy pullbacks to VWAP or the 9 average on the "
                        + "5 minute chart and trail the stop. Don't fade it: trend days "
                        + "often close near their high.");
            } else if (k.equals("Trend day down")) {
                p.add("Today: trend day down. Bounces to VWAP are sell spots, and trend "
                        + "days often close near their low. Longs are fighting the tape.");
            } else if (k.startsWith("Range day")) {
                p.add("Today: chop. Fade the edges of the opening range back toward VWAP, "
                        + "take profits quickly, or sit it out. Fewer trades is the edge.");
                c.add("Breakout trades today, until price leaves the opening range and "
                        + "holds.");
            } else if (k.equals("Gap up being sold")) {
                p.add("Today: the gap up is fading. The usual target is yesterday's close "
                        + "(the gap fill). Longs wait for VWAP to be reclaimed.");
            } else if (k.equals("Gap down being bought")) {
                p.add("Today: the gap down is being bought. The usual target is "
                        + "yesterday's close (the gap fill). Shorts wait for VWAP to fail.");
            } else if (t.state == OPENING) {
                p.add("Today: let the first 30 minutes finish. Then trade the break of the "
                        + "opening range in the direction of the bigger trend.");
            } else if (t.state == PRE) {
                p.add("Before the open: " + t.kind.toLowerCase(Locale.US) + ". Big gaps "
                        + "either run (gap and go) or fill. The first 15 to 30 minutes "
                        + "tell you which.");
            } else {
                p.add("Today: " + k.toLowerCase(Locale.US) + ", no clean trend. VWAP is "
                        + "the line: longs above it, shorts below it.");
            }
        }
        // The calendar.
        if (wait != null) {
            c.add(wait.shortName() + " at " + clockNy(wait) + " New York. Markets usually "
                    + "go quiet before it and whip both ways in the first minutes after. "
                    + "The second move is often the real one.");
        }
        // Fear sets the size.
        if (!Double.isNaN(out.swing)) {
            if (out.swing >= 1.5) {
                p.add(f("Size: the VIX implies swings of about %.1f%% a day in the S&P. "
                        + "Smaller positions and wider stops than normal.", out.swing));
            } else if (out.swing <= 0.9) {
                p.add(f("Size: swings are small (about %.1f%% a day), so normal size, but "
                        + "targets need to be modest too.", out.swing));
            }
        }
        if (!out.leaders.isEmpty()) {
            p.add("Where money is going this month: " + out.leaders + ". Leaving: "
                    + out.laggards + ". Longs work best in the leaders.");
        }
        // Levels.
        if (t != null && !Double.isNaN(t.prevClose)) {
            out.levels.add("SPY yesterday: high " + px(t.prevHigh) + ", low " + px(t.prevLow)
                    + ", close " + px(t.prevClose));
            if (!Double.isNaN(t.vwap)) {
                out.levels.add("SPY " + (t.state == OPEN || t.state == OPENING ? "today"
                        : "last session") + ": VWAP " + px(t.vwap) + ", opening range "
                        + px(t.orLo) + " to " + px(t.orHi) + ", high " + px(t.hi) + ", low "
                        + px(t.lo));
            }
        }
        if (has(in.spy, 210)) {
            out.levels.add("SPY averages: 20-day " + px(sma(in.spy, 20)) + ", 50-day "
                    + px(sma(in.spy, 50)) + ", 200-day " + px(sma(in.spy, 200)));
        }
    }

    // ------------------------------------------------------------------ proof

    /** The bars of s up to and including time t (at least 60 of them), or null. */
    private static MarketData.Series upTo(MarketData.Series s, long t) {
        if (s == null || !s.ok() || s.hi.length != s.values.length) return null;
        int lo = 0, hi = s.times.length;
        while (lo < hi) {
            int mid = (lo + hi) / 2;
            if (s.times[mid] <= t) lo = mid + 1;
            else hi = mid;
        }
        if (lo < 30) return null;
        return Rating.window(s, Math.max(0, lo - 262), lo);
    }

    /** The inputs as they stood at the close of the S&P's bar k (no tape, no calendar). */
    static In asOf(In in, int k) {
        long t = in.index[0].times[k] + 12 * 3600000L;
        In o = new In();
        o.live = false;
        o.now = t;
        for (int i = 0; i < INDEX.length; i++) o.index[i] = upTo(in.index[i], t);
        for (int i = 0; i < SECTOR.length; i++) o.sector[i] = upTo(in.sector[i], t);
        for (int i = 0; i < MEGA.length; i++) o.mega[i] = upTo(in.mega[i], t);
        o.vix = upTo(in.vix, t);
        o.vix3m = upTo(in.vix3m, t);
        o.spy = upTo(in.spy, t);
        o.rsp = upTo(in.rsp, t);
        o.hyg = upTo(in.hyg, t);
        o.lqd = upTo(in.lqd, t);
        o.tnx = upTo(in.tnx, t);
        o.dxy = upTo(in.dxy, t);
        o.oil = upTo(in.oil, t);
        o.gold = upTo(in.gold, t);
        o.copper = upTo(in.copper, t);
        o.btc = upTo(in.btc, t);
        o.tlt = upTo(in.tlt, t);
        o.smh = upTo(in.smh, t);
        return o;
    }

    /**
     * What happened after days that scored like today, from a backtest's bands: how often
     * the S&P was higher ahead days later and by how much, against any day. "" if the
     * backtest is empty.
     */
    static String odds(Rating.Track[] t, int score, int ahead) {
        if (t == null || t.length == 0 || score == NONE) return "";
        return oddsFor(t, Rating.band(score), ahead);
    }

    /** The same for a band picked by the caller (the mood meter has its own bands). */
    static String oddsFor(Rating.Track[] t, int band, int ahead) {
        if (t == null || t.length == 0 || band < 0 || band >= t.length - 1) return "";
        Rating.Track all = t[t.length - 1], mine = t[band];
        if (all.count < 40) return "";
        String span = ahead == 1 ? "the next day" : ahead + " trading days later";
        if (mine.count < 8) {
            return "Only " + mine.count + " of the last " + all.count + " days scored like "
                    + "this, too few to give odds. On any day the S&P was higher " + span
                    + f(" %.0f%% of the time.", all.upRate());
        }
        return f("On the %d days out of the last %d that scored like this, the S&P was "
                        + "higher %s %.0f%% of the time, average %+.1f%%. On any day: %.0f%%, "
                        + "%+.1f%%.", mine.count, all.count, span, mine.upRate(), mine.avg,
                all.upRate(), all.avg);
    }

    /**
     * The track records in one pass over the last days trading days: {this week's score
     * against 5 days ahead, the big picture against 20 days ahead, the crowd mood (its
     * price-based ingredients, bands from extreme fear to extreme greed) against 20 days}.
     */
    static Rating.Track[][] records(In in, int days) {
        return records(in, days, null);
    }

    /** keep, if given, gets one row per past day: {bar index, week score, big score, mood}. */
    static Rating.Track[][] records(In in, int days, List<double[]> keep) {
        int[] ahead = {5, 20, 20}, hz = {WEEK, BIG, -1};
        Rating.Track[][] t = new Rating.Track[3][Rating.BANDS.length + 1];
        double[][] sum = new double[3][Rating.BANDS.length + 1];
        for (int j = 0; j < 3; j++) {
            for (int i = 0; i < t[j].length; i++) {
                t[j][i] = new Rating.Track();
                t[j][i].name = i >= Rating.BANDS.length ? "Any day (baseline)"
                        : j == 2 ? TheoryX.MOOD[i] : Rating.BANDS[i];
            }
        }
        MarketData.Series s = in.index[0];
        if (!has(s, 260)) return t;
        int n = s.values.length;
        for (int k = Math.max(215, n - 5 - days); k < n - 5; k++) {
            In past = asOf(in, k);
            Out o = read(past);
            if (!o.ok) continue;
            TheoryX.Mood md = TheoryX.mood(past, false);
            if (keep != null && o.scores[WEEK] != NONE) {
                keep.add(new double[]{k, o.scores[WEEK], o.scores[BIG], md.core});
            }
            for (int j = 0; j < 3; j++) {
                if (k + ahead[j] >= n) continue;
                if (j < 2 ? o.scores[hz[j]] == NONE : md.core < 0) continue;
                double move = (s.values[k + ahead[j]] / s.values[k] - 1) * 100;
                // The mood's bands run fear to greed; the baseline is always the last slot.
                int band = j < 2 ? Rating.band(o.scores[hz[j]]) : TheoryX.moodBand(md.core);
                for (int b : new int[]{band, Rating.BANDS.length}) {
                    t[j][b].count++;
                    if (move > 0) t[j][b].up++;
                    sum[j][b] += move;
                }
            }
        }
        for (int j = 0; j < 3; j++) {
            for (int i = 0; i < t[j].length; i++) {
                t[j][i].avg = t[j][i].count == 0 ? 0 : sum[j][i] / t[j][i].count;
            }
        }
        return t;
    }

    /** What tuning found: new multipliers and a sentence per part. */
    static final class Tuning {
        double[] mult = new double[BASE.length];
        final List<String> lines = new ArrayList<>();
        int days;
    }

    /**
     * Lets the track record set the weights. For each of the last days trading days every
     * part is rebuilt from that day's data and lined up against the S&P's move over the next
     * ahead days. A part that has pointed the right way (positive correlation) gets more
     * say, one that has pointed the wrong way gets less, within a quarter to double its
     * normal share. Parts that can't be rebuilt for the past stay as they are. A couple of
     * hundred days is a small sample, so the change is held to half of what the numbers ask.
     */
    static Tuning tune(In in, int days, int ahead) {
        Tuning t = new Tuning();
        java.util.Arrays.fill(t.mult, 1);
        MarketData.Series s = in.index[0];
        if (!has(s, 260)) return t;
        int n = s.values.length, from = Math.max(215, n - ahead - days);
        int rows = Math.max(0, n - ahead - from);
        double[][] x = new double[BASE.length][rows];
        boolean[][] got = new boolean[BASE.length][rows];
        double[] y = new double[rows];
        for (int k = from; k < n - ahead; k++) {
            Out o = read(asOf(in, k));
            int r = k - from;
            y[r] = (s.values[k + ahead] / s.values[k] - 1) * 100;
            if (!o.ok) continue;
            for (Part p : o.parts) {
                x[p.key][r] = p.score;
                got[p.key][r] = true;
            }
        }
        t.days = rows;
        for (int key = 0; key < BASE.length; key++) {
            double sx = 0, sy = 0, sxx = 0, syy = 0, sxy = 0;
            int c = 0;
            for (int r = 0; r < rows; r++) {
                if (!got[key][r]) continue;
                c++;
                sx += x[key][r];
                sy += y[r];
                sxx += x[key][r] * x[key][r];
                syy += y[r] * y[r];
                sxy += x[key][r] * y[r];
            }
            if (c < 100) continue;
            double vx = sxx - sx * sx / c, vy = syy - sy * sy / c;
            if (vx <= 1e-9 || vy <= 1e-9) continue;
            double corr = (sxy - sx * sy / c) / Math.sqrt(vx * vy);
            t.mult[key] = Math.max(0.25, Math.min(2, 1 + 0.5 * 4 * corr));
            t.lines.add(f("%s: %s (link to what happened next %+.2f), weight x%.2f",
                    K_NAME[key], corr >= 0.08 ? "has pointed the right way" : corr <= -0.08
                            ? "has pointed the wrong way" : "no clear link", corr,
                    t.mult[key]));
        }
        return t;
    }

    /**
     * The score on each of the last days trading days, rebuilt from only what was known at
     * that day's close, against the S&P's move over the next ahead days. Same bands and
     * text as the setup rating's track record.
     */
    static Rating.Track[] backtest(In in, int days, int ahead) {
        return backtest(in, days, ahead, WEEK);
    }

    /** The same for one of the three scores (BIG or WEEK; TODAY can't be rebuilt). */
    static Rating.Track[] backtest(In in, int days, int ahead, int horizon) {
        Rating.Track[] t = new Rating.Track[Rating.BANDS.length + 1];
        for (int i = 0; i < t.length; i++) {
            t[i] = new Rating.Track();
            t[i].name = i < Rating.BANDS.length ? Rating.BANDS[i] : "Any day (baseline)";
        }
        MarketData.Series s = in.index[0];
        if (!has(s, 260)) return t;
        int n = s.values.length;
        double[] sum = new double[t.length];
        for (int k = Math.max(215, n - ahead - days); k < n - ahead; k++) {
            Out o = read(asOf(in, k));
            if (!o.ok) continue;
            double move = (s.values[k + ahead] / s.values[k] - 1) * 100;
            if (o.scores[horizon] == NONE) continue;
            for (int b : new int[]{Rating.band(o.scores[horizon]), Rating.BANDS.length}) {
                t[b].count++;
                if (move > 0) t[b].up++;
                sum[b] += move;
            }
        }
        for (int i = 0; i < t.length; i++) t[i].avg = t[i].count == 0 ? 0 : sum[i] / t[i].count;
        return t;
    }
}
