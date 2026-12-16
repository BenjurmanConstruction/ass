package app.easywake;

import java.util.Calendar;
import java.util.Random;
import java.util.TimeZone;

/** Off-phone checks for Market Theory. Build with the MarketData stub (see tools/rating-check). */
public class TTheory {
    static int fails, n;

    static void check(String what, boolean ok) {
        n++;
        if (!ok) {
            fails++;
            System.out.println("FAIL  " + what);
        }
    }

    static long at(int y, int mo, int d, int h, int mi) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("America/New_York"));
        c.clear();
        c.set(y, mo - 1, d, h, mi, 0);
        return c.getTimeInMillis();
    }

    /** Daily bars ending on Dec 14 2026 (a Monday), weekdays only. legs: {bars, drift}... */
    static MarketData.Series daily(long seed, double start, double noise, double... legs) {
        int n = 0;
        for (int i = 0; i < legs.length; i += 2) n += (int) legs[i];
        MarketData.Series s = new MarketData.Series();
        Random r = new Random(seed);
        s.values = new double[n]; s.open = new double[n]; s.hi = new double[n];
        s.lo = new double[n]; s.volume = new double[n]; s.times = new long[n];
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("America/New_York"));
        c.setTimeInMillis(at(2026, 12, 14, 9, 30));
        for (int k = n - 1; k >= 0; k--) {
            s.times[k] = c.getTimeInMillis();
            do c.add(Calendar.DAY_OF_MONTH, -1);
            while (c.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY
                    || c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY);
        }
        double px = start;
        int k = 0;
        for (int leg = 0; leg < legs.length; leg += 2) {
            for (int j = 0; j < (int) legs[leg]; j++, k++) {
                double o = px, cl = Math.max(0.5, px * (1 + legs[leg + 1] / 100)
                        + r.nextGaussian() * noise);
                s.open[k] = o; s.values[k] = cl;
                s.hi[k] = Math.max(o, cl) + Math.abs(r.nextGaussian()) * noise * 0.5;
                s.lo[k] = Math.min(o, cl) - Math.abs(r.nextGaussian()) * noise * 0.5;
                s.volume[k] = 1e6 * (0.7 + 0.6 * r.nextDouble());
                px = cl;
            }
        }
        s.last = s.values[n - 1]; s.prev = s.values[n - 2];
        return s;
    }

    static MarketData.Series flat(double level, int n) {
        return daily(99, level, level * 0.002, n, 0);
    }

    static Theory.In world(double drift, double vix, double vix3m) {
        Theory.In in = new Theory.In();
        in.now = at(2026, 12, 14, 17, 0);
        for (int i = 0; i < in.index.length; i++) in.index[i] = daily(10 + i, 100, 0.4, 320, drift);
        for (int i = 0; i < in.sector.length; i++) in.sector[i] = daily(30 + i, 50, 0.2, 320, drift);
        for (int i = 0; i < in.mega.length; i++) in.mega[i] = daily(50 + i, 200, 0.8, 320, drift);
        in.spy = daily(70, 400, 1.5, 320, drift);
        in.rsp = daily(71, 150, 0.6, 320, drift);
        in.hyg = daily(72, 80, 0.1, 320, drift / 4);
        in.lqd = daily(73, 110, 0.1, 320, 0);
        in.tnx = flat(4.2, 320);
        in.dxy = flat(104, 320);
        in.vix = flat(vix, 320);
        in.vix3m = flat(vix3m, 320);
        return in;
    }

    /** 5-minute SPY bars: yesterday flat at 400, then today's bars from the given closes. */
    static MarketData.Series tape(double[] pre, double[] reg) {
        int y = 78, n = y + pre.length + reg.length;
        MarketData.Series s = new MarketData.Series();
        s.values = new double[n]; s.open = new double[n]; s.hi = new double[n];
        s.lo = new double[n]; s.volume = new double[n]; s.times = new long[n];
        int k = 0;
        for (int i = 0; i < y; i++, k++) put(s, k, at(2026, 12, 11, 9, 30) + i * 300000L,
                400 + (i % 2 == 0 ? 0.2 : -0.2), 400 + (i % 2 == 0 ? -0.2 : 0.2));
        s.values[y - 1] = 400;
        for (int i = 0; i < pre.length; i++, k++) put(s, k,
                at(2026, 12, 14, 8, 0) + i * 300000L, i == 0 ? 400 : pre[i - 1], pre[i]);
        for (int i = 0; i < reg.length; i++, k++) put(s, k,
                at(2026, 12, 14, 9, 30) + i * 300000L,
                i == 0 ? (pre.length > 0 ? pre[pre.length - 1] : reg[0]) : reg[i - 1], reg[i]);
        s.last = s.values[n - 1]; s.prev = 400;
        return s;
    }

    static void put(MarketData.Series s, int k, long t, double o, double c) {
        s.times[k] = t; s.open[k] = o; s.values[k] = c;
        s.hi[k] = Math.max(o, c) + 0.05; s.lo[k] = Math.min(o, c) - 0.05; s.volume[k] = 1000;
    }

    static double[] ramp(double from, double step, int n) {
        double[] out = new double[n];
        for (int i = 0; i < n; i++) out[i] = from + step * (i + 1);
        return out;
    }

    public static void main(String[] a) {
        check("lerp", Theory.lerp(5, 10, 1, 20, 2) == 1 && Theory.lerp(15, 10, 1, 20, 2) == 1.5
                && Theory.lerp(25, 10, 1, 20, 2) == 2);
        check("New York date", Theory.ymd(at(2026, 12, 14, 23, 30)) == 20261214);

        Theory.In bull = world(0.12, 13, 15.5);
        Theory.Out ob = Theory.read(bull);
        System.out.println("      bull: " + ob.headline + "  " + ob.regimeWhy);
        check("a broad calm uptrend is bullish", ob.ok && ob.score >= 40);
        check("named a calm uptrend", ob.regime.equals(Theory.R_CALM));
        check("four index notes", ob.indexNotes.size() == 4 && ob.indexNotes.get(0).startsWith("S&P 500"));
        check("playbook and levels filled", ob.play.size() >= 2 && !ob.careful.isEmpty()
                && !ob.levels.isEmpty());
        check("leaders and laggards named", !ob.leaders.isEmpty() && !ob.laggards.isEmpty());
        check("swing comes from the VIX", Math.abs(ob.swing - 13 / 16.0) < 0.05);

        Theory.In bear = world(-0.12, 27, 29);
        Theory.Out od = Theory.read(bear);
        System.out.println("      bear: " + od.headline + "  " + od.regimeWhy);
        check("a broad downtrend with fear is bearish", od.ok && od.score <= -40);
        check("named a downtrend", od.regime.equals(Theory.R_BEAR));
        check("bear playbook warns about dip buying", od.careful.get(0).contains("dips"));
        check("high VIX asks for smaller size", join(od).contains("Smaller positions"));

        Theory.In panic = world(-0.12, 38, 31);
        check("VIX 38 is panic", Theory.read(panic).regime.equals(Theory.R_PANIC));

        Theory.In dip = world(0.12, 17, 18);
        for (int i = 0; i < dip.index.length; i++) {
            dip.index[i] = daily(10 + i, 100, 0.4, 306, 0.12, 14, -0.45);
        }
        Theory.Out op = Theory.read(dip);
        System.out.println("      dip: " + op.headline + "  " + op.regimeWhy);
        check("a drop under the 50-day in an uptrend is a pullback",
                op.regime.equals(Theory.R_PULLBACK));
        check("the pullback scores under the calm uptrend", op.score < ob.score);

        Theory.In thin = new Theory.In();
        thin.now = bull.now;
        check("nothing loaded: says so", !Theory.read(thin).ok && !Theory.read(thin).why.isEmpty());
        thin.index[0] = bull.index[0];
        check("just the S&P still reads", Theory.read(thin).ok);

        // Today's tape
        long noon = at(2026, 12, 14, 13, 0);
        Theory.Tape up = Theory.tape(tape(new double[0], ramp(400, 0.08, 42)), noon, 1.0);
        System.out.println("      tape up: " + up.kind + " " + up.score + " | " + up.why);
        check("steady climb is a trend day up", up.kind.equals("Trend day up") && up.score > 60
                && up.state == Theory.OPEN);
        check("yesterday's levels found", Math.abs(up.prevClose - 400) < 1e-9
                && up.prevHigh > 400 && up.prevLow < 400);
        Theory.Tape dn = Theory.tape(tape(new double[0], ramp(400, -0.08, 42)), noon, 1.0);
        check("steady slide is a trend day down", dn.kind.equals("Trend day down") && dn.score < -60);
        double[] chop = new double[42];
        for (int i = 0; i < 42; i++) chop[i] = 400 + ((i / 3) % 2 == 0 ? 0.3 : -0.3);
        Theory.Tape ch = Theory.tape(tape(new double[0], chop), noon, 1.0);
        System.out.println("      tape chop: " + ch.kind + " crosses " + ch.crosses);
        check("back and forth is a range day", ch.kind.startsWith("Range day"));
        double[] fade = ramp(403, -0.05, 42);
        Theory.Tape gf = Theory.tape(tape(new double[]{402.5, 403}, fade), noon, 1.0);
        System.out.println("      tape fade: " + gf.kind + " gap " + gf.gap);
        check("gap up that sells off", gf.kind.equals("Gap up being sold") && gf.gap > 0.5);
        Theory.Tape pre = Theory.tape(tape(new double[]{401, 402, 404}, new double[0]),
                at(2026, 12, 14, 8, 20), 1.0);
        check("before the open: a gap up", pre.state == Theory.PRE && pre.gap > 0.9
                && pre.kind.contains("gap up"));
        Theory.Tape early = Theory.tape(tape(new double[0], ramp(400, 0.1, 3)),
                at(2026, 12, 14, 9, 46), 1.0);
        check("first half hour", early.state == Theory.OPENING);
        Theory.Tape shut = Theory.tape(tape(new double[0], ramp(400, 0.08, 78)),
                at(2026, 12, 14, 18, 0), 1.0);
        check("after the close", shut.state == Theory.AFTER);
        check("no tape, no crash", Theory.tape(null, noon, 1).kind.isEmpty());

        bull.tape = tape(new double[0], ramp(400, 0.08, 42));
        bull.now = noon;
        Theory.Out live = Theory.read(bull);
        System.out.println("      live: " + live.headline);
        check("day type reaches the headline and playbook", live.day.equals("Trend day up")
                && join(live).contains("trend day up"));

        // Calendar: PPI is Dec 15 2026 8:30, CPI was Dec 10
        Theory.In cal = world(0.12, 13, 15.5);
        cal.now = at(2026, 12, 15, 7, 0);
        Theory.Out oc = Theory.read(cal);
        boolean cpiSeen = false;
        for (String x : oc.news) if (x.contains("CPI") && x.contains("came out")) cpiSeen = true;
        check("last week's CPI and how it was taken", cpiSeen);
        check("the Fed decision that already happened is listed", oc.news.toString().contains("Fed"));

        // Proof: nothing looks ahead
        Theory.In past = Theory.asOf(dip, 300);
        check("as-of inputs stop at that day", past.index[0].times[past.index[0].times.length - 1]
                == dip.index[0].times[300] && !past.live);
        Theory.In longer = world(0.12, 17, 18);
        for (int i = 0; i < longer.index.length; i++) {
            longer.index[i] = daily(10 + i, 100, 0.4, 306, 0.12, 14, -0.45);
        }
        check("the score on day 300 doesn't change when later days exist",
                Theory.read(Theory.asOf(dip, 300)).score
                        == Theory.read(Theory.asOf(longer, 300)).score
                        && Theory.read(past).regime.equals(Theory.R_CALM));
        Rating.Track[] t = Theory.backtest(world(0.12, 13, 15.5), 60, 5);
        check("backtest counts 60 days", t[t.length - 1].count == 60);
        check("an uptrend was scored bullish and went up", t[0].count + t[1].count >= 50
                && t[t.length - 1].upRate() > 70);
        // Three scores and five buckets
        Theory.Out three = Theory.read(world(0.12, 13, 15.5));
        check("big picture and this week are scored, today isn't while shut",
                three.scores[Theory.BIG] >= 40 && three.scores[Theory.WEEK] >= 25
                        && three.scores[Theory.TODAY] == Theory.NONE);
        check("the headline number is this week's", three.score == three.scores[Theory.WEEK]);
        check("five buckets, parts filed under them", three.buckets.length == 5
                && three.buckets[Theory.B_TREND].parts.size() == 2
                && three.buckets[Theory.B_TAPE].parts.isEmpty());
        check("buckets agree in a clean uptrend", three.agree >= 3 && three.against == 0
                && three.agreeOf >= 4);
        check("the take says so", three.take.startsWith("Trend and momentum agree: the bulls"));
        check("live tape gives a Today score", live.scores[Theory.TODAY] > 50
                && live.todayName.equals("Today") && live.take.contains("going the same way"));
        check("pullback: big picture still bullish, this week not", op.scores[Theory.BIG] >= 25
                && op.scores[Theory.WEEK] < 25 && op.scores[Theory.BIG] > op.scores[Theory.WEEK]);

        // A feed that fails can't swing the total: drop the sectors (two breadth parts)
        Theory.In noSec = world(0.12, 13, 15.5);
        java.util.Arrays.fill(noSec.sector, null);
        Theory.Out ns = Theory.read(noSec);
        System.out.println("      without sectors: " + ns.three + "   with: " + three.three);
        check("losing a whole bucket moves the scores only a little",
                Math.abs(ns.scores[Theory.BIG] - three.scores[Theory.BIG]) <= 12
                        && Math.abs(ns.scores[Theory.WEEK] - three.scores[Theory.WEEK]) <= 12);

        // Piling on breadth parts can't outvote the trend: bullish trend, awful breadth
        Theory.In split = world(0.12, 16, 18);
        for (int i = 0; i < split.sector.length; i++) {
            split.sector[i] = daily(30 + i, 50, 0.2, 320, -0.15);
        }
        double[][] badWide = new double[200][];
        for (int i = 0; i < 200; i++) {
            badWide[i] = new double[63];
            for (int k = 0; k < 63; k++) badWide[i][k] = 200 - k;
        }
        split.wide = badWide;
        Theory.Out sp = Theory.read(split);
        System.out.println("      trend up, breadth awful: " + sp.three + " breadth bucket "
                + sp.buckets[Theory.B_BREADTH].score[Theory.BIG]);
        check("three bearish breadth parts are one bucket, a quarter of the big picture",
                sp.buckets[Theory.B_BREADTH].score[Theory.BIG] <= -60
                        && sp.scores[Theory.BIG] > -10);
        check("and the breadth bucket is reported as pulling the other way",
                sp.against >= 1 || sp.agree < sp.agreeOf);

        // Washout: fear extreme and nearly nothing above its 50-day
        Theory.In wash = world(-0.12, 34, 30);
        wash.wide = badWide;
        Theory.Out wo = Theory.read(wash);
        Theory.In noRule = world(-0.12, 26, 29);
        noRule.wide = badWide;
        Theory.Out nr = Theory.read(noRule);
        System.out.println("      washout: " + wo.three + " | no rule: " + nr.three);
        check("washout is flagged", wo.extreme == 1 && nr.extreme == 0);
        check("fear and breadth stop piling onto this week's score",
                wo.buckets[Theory.B_FEAR].score[Theory.WEEK] >= -25
                        && wo.buckets[Theory.B_BREADTH].score[Theory.WEEK] >= -25
                        && wo.scores[Theory.WEEK] > nr.scores[Theory.WEEK]);
        check("but the big picture stays as bearish as it is", wo.scores[Theory.BIG] <= -40);
        check("the playbook leads with the washout", wo.play.get(0).startsWith("Washed out")
                && wo.take.contains("washed out"));
        Theory.In hot = world(0.12, 11.5, 14);
        double[][] goodWide = new double[200][];
        for (int i = 0; i < 200; i++) {
            goodWide[i] = new double[63];
            for (int k = 0; k < 63; k++) goodWide[i][k] = 100 + k;
        }
        hot.wide = goodWide;
        Theory.Out ho = Theory.read(hot);
        check("overheated is flagged and capped", ho.extreme == -1
                && ho.buckets[Theory.B_BREADTH].score[Theory.WEEK] <= 25
                && ho.careful.get(0).startsWith("Overheated"));

        // Odds
        Rating.Track[] tr = Theory.backtest(world(0.12, 13, 15.5), 80, 5, Theory.WEEK);
        String oddsText = Theory.odds(tr, three.scores[Theory.WEEK], 5);
        System.out.println("      " + oddsText);
        check("odds read as a sentence with a rate", oddsText.contains("scored like this")
                && oddsText.contains("% of the time"));
        check("no backtest, no odds", Theory.odds(null, 10, 5).isEmpty()
                && Theory.odds(tr, Theory.NONE, 5).isEmpty());
        Rating.Track[] tb = Theory.backtest(world(0.12, 13, 15.5), 60, 20, Theory.BIG);
        check("the big picture can be backtested too", tb[tb.length - 1].count == 60);
        System.out.println(fails == 0 ? "ALL PASSED (" + n + " checks)" : fails + " FAILED");
    }

    static String join(Theory.Out o) {
        return (o.play.toString() + o.careful.toString()).replace("Today: t", "today: t");
    }
}
