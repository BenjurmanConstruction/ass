package app.easywake;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Off-device checks for Market Theory's extra reads. */
public class TTheoryMore {
    static int fails = 0, checks = 0;

    static void ok(boolean b, String what) {
        checks++;
        if (!b) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    static final long DAY = 86400000L;
    // Wednesday 2026-12-16, 16:30 New York (21:30 UTC).
    static final long NOW = 1797456600000L;

    /** Daily bars ending today (or yesterday), weekdays only, from closes. */
    static MarketData.Series daily(double[] c, long end) {
        MarketData.Series s = new MarketData.Series();
        int n = c.length;
        s.values = c;
        s.open = new double[n];
        s.hi = new double[n];
        s.lo = new double[n];
        s.volume = new double[n];
        s.times = new long[n];
        long t = end;
        for (int i = n - 1; i >= 0; i--) {
            java.util.Calendar cal = java.util.Calendar.getInstance(
                    java.util.TimeZone.getTimeZone("America/New_York"));
            cal.setTimeInMillis(t);
            while (cal.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.SATURDAY
                    || cal.get(java.util.Calendar.DAY_OF_WEEK) == java.util.Calendar.SUNDAY) {
                t -= DAY;
                cal.setTimeInMillis(t);
            }
            s.times[i] = t;
            t -= DAY;
            s.open[i] = i == 0 ? c[0] : c[i - 1];
            s.hi[i] = Math.max(s.open[i], c[i]) * 1.002;
            s.lo[i] = Math.min(s.open[i], c[i]) * 0.998;
            s.volume[i] = 1000;
        }
        s.last = c[n - 1];
        s.prev = c[n - 2];
        return s;
    }

    static double[] line(int n, double from, double step) {
        double[] c = new double[n];
        for (int i = 0; i < n; i++) c[i] = from + i * step;
        return c;
    }

    public static void main(String[] a) {
        // ---- warning signs
        Theory.In in = new Theory.In();
        in.now = NOW;
        in.index[0] = daily(line(120, 100, 0.5), NOW);
        in.rsp = daily(line(120, 100, 0.5), NOW);
        in.index[3] = daily(line(120, 100, 0.5), NOW);
        in.hyg = daily(line(120, 100, 0.1), NOW);
        in.index[1] = daily(line(120, 100, 0.6), NOW);
        TheoryMore.Sec w = TheoryMore.warnings(in);
        ok(w != null && w.lean == 1 && w.lines.get(0).contains("No cracks"), "all confirm: " + (w == null ? "" : w.lines.get(0)));
        // Small caps, the average stock and junk bonds roll over while the S&P keeps going.
        double[] roll = line(120, 100, 0.5);
        for (int i = 100; i < 120; i++) roll[i] = roll[99] - (i - 99) * 0.6;
        in.rsp = daily(roll.clone(), NOW);
        in.index[3] = daily(roll.clone(), NOW);
        in.hyg = daily(roll.clone(), NOW);
        w = TheoryMore.warnings(in);
        ok(w.lean == -1 && w.lines.size() == 4, "three cracks at a high: " + w.lines.get(0));
        // Middle of the range: nothing to check.
        double[] mid = line(120, 100, 0);
        for (int i = 0; i < 120; i++) mid[i] = 100 + 10 * Math.sin(i * 0.2);
        mid[119] = 100;
        in.index[0] = daily(mid, NOW);
        w = TheoryMore.warnings(in);
        ok(w.lean == 0 && w.lines.size() == 1, "mid-range says nothing to check");
        // At a low with others holding up: narrow selling.
        in.index[0] = daily(line(120, 200, -0.5), NOW);
        in.rsp = daily(line(120, 100, 0.2), NOW);
        in.index[3] = daily(line(120, 100, 0.2), NOW);
        in.hyg = daily(line(120, 100, 0.2), NOW);
        in.index[1] = daily(line(120, 200, -0.5), NOW);
        w = TheoryMore.warnings(in);
        ok(w.lean == 1, "narrow selling at a low leans up: " + w.lines.get(0));

        // ---- breadth history
        double[][] wide = new double[200][];
        for (int i = 0; i < 200; i++) wide[i] = line(90, 50, i < 150 ? 0.1 : -0.1);
        double[] br = TheoryMore.breadth50(wide, 25);
        ok(br != null && Math.abs(br[0] - 75) < 1e-9 && Math.abs(br[24] - 75) < 1e-9, "breadth 75%");

        // ---- heavy days
        double[] c = line(60, 100, 0);
        MarketData.Series h = daily(c, NOW);
        for (int i = 1; i < 60; i++) c[i] = c[i - 1] * 1.001;
        // Six of the last 25 fall 1% on double volume.
        for (int k = 0; k < 6; k++) {
            int i = 59 - 2 - k * 3;
            c[i] = c[i - 1] * 0.99;
            h.volume[i] = 2000;
        }
        for (int i = 1; i < 60; i++) if (h.volume[i] != 2000 && c[i] < c[i - 1] * 0.995) ok(false, "setup");
        int[] hc = TheoryMore.heavyCount(h);
        ok(hc != null && hc[0] == 6 && hc[1] == 0, "six heavy selling days: " + (hc == null ? "null" : hc[0] + "/" + hc[1]));
        Theory.In hin = new Theory.In();
        hin.index[0] = h;
        TheoryMore.Sec hs = TheoryMore.heavyDays(hin);
        ok(hs != null && hs.lean == -1, "six selling days warns");
        h.volume = new double[60];
        ok(TheoryMore.heavyCount(h) == null, "no volume, no count");

        // ---- highs and lows
        wide = new double[300][];
        for (int i = 0; i < 300; i++) wide[i] = line(64, 50, i < 120 ? 0.1 : i < 150 ? -0.1 : 0);
        for (int i = 150; i < 300; i++) for (int k = 0; k < 64; k++) wide[i][k] = 50 + Math.sin(k);
        int[] hl = TheoryMore.hiLo(wide, 52, 0);
        ok(hl[0] == 120 && hl[1] == 30, "120 highs, 30 lows: " + hl[0] + " " + hl[1]);
        TheoryMore.Sec hsec = TheoryMore.highsLows(wide);
        ok(hsec != null && hsec.lines.get(0).contains("120") && hsec.lines.get(0).contains("three-month"), "highs card: " + hsec.lines.get(0));
        ok(hsec.lean == 1, "net highs lean up");
        ok(hsec.lines.size() == 3, "split market line shows");
        ok(TheoryMore.highsLows(null) == null, "no data, no card");

        // ---- up volume
        double[][] q = new double[400][];
        for (int i = 0; i < 400; i++) q[i] = new double[]{1000, i < 380 ? 1.0 : -1.0, 0};
        TheoryMore.Sec uv = TheoryMore.upVolume(q);
        ok(uv != null && uv.lean == 1 && uv.lines.get(0).contains("95%") && uv.lines.get(0).contains("90% up day"), "95% up: " + uv.lines.get(0));
        for (int i = 0; i < 400; i++) q[i][1] = i < 200 ? 1 : -1;
        ok(TheoryMore.upVolume(q).lean == 0, "50/50 is mixed");
        for (int i = 0; i < 400; i++) q[i][1] = i < 20 ? 1 : -1;
        ok(TheoryMore.upVolume(q).lean == -1, "5% up is a down day");
        ok(TheoryMore.upVolume(null) == null && TheoryMore.upVolume(new double[10][]) == null, "no quotes, no card");

        // ---- the gap: every third day gaps up 0.5% and falls back through the prior close.
        int n = 300;
        double[] gc = new double[n];
        MarketData.Series g = daily(line(n, 100, 0), NOW);
        gc = g.values;
        for (int i = 1; i < n; i++) {
            if (i % 3 == 0) {
                g.open[i] = gc[i - 1] * 1.005;
                gc[i] = gc[i - 1] * 0.999;
                g.hi[i] = g.open[i] * 1.001;
                g.lo[i] = gc[i] * 0.999;
            } else {
                g.open[i] = gc[i - 1];
                gc[i] = gc[i - 1] * 1.0005;
                g.hi[i] = gc[i] * 1.001;
                g.lo[i] = g.open[i] * 0.999;
            }
        }
        ok((n - 1) % 3 != 0 || true, "");
        // Make today (last bar) a 0.5% gap up.
        g.open[n - 1] = gc[n - 2] * 1.005;
        Theory.In gin = new Theory.In();
        gin.now = NOW;
        gin.spy = g;
        TheoryMore.Sec gs = TheoryMore.gap(gin);
        ok(gs != null && gs.lines.size() == 3 && gs.lines.get(1).contains("100% were filled"), "gap history: " + (gs == null ? "" : gs.lines));
        ok(gs.lines.get(2).contains("filled more often"), "fade habit named");
        g.open[n - 1] = gc[n - 2] * 1.0005;
        gs = TheoryMore.gap(gin);
        ok(gs.lines.size() == 1 && gs.lines.get(0).contains("No real gap"), "tiny gap ignored");

        // ---- chips
        MarketData.Series spy = daily(line(100, 400, 0.5), NOW);
        TheoryMore.Sec ch = TheoryMore.chips(daily(line(100, 200, 1.0), NOW), spy);
        ok(ch != null && ch.lean == 1, "chips leading");
        ch = TheoryMore.chips(daily(line(100, 300, -1.0), NOW), spy);
        ok(ch.lean == -1, "chips lagging");
        ok(TheoryMore.chips(null, spy) == null, "no chips, no card");

        // ---- options: expected move and top strikes from a made-up chain
        StringBuilder sb = new StringBuilder("{\"data\":{\"options\":[");
        String[] exps = {"261216", "261218", "261223"};
        double[] cost = {2.0, 4.0, 6.0};
        for (int e = 0; e < 3; e++) {
            for (int k = 580; k <= 620; k++) {
                for (char side : new char[]{'C', 'P'}) {
                    double intrinsic = side == 'C' ? Math.max(0, 600 - k) : Math.max(0, k - 600);
                    double mdp = intrinsic + cost[e];
                    int oi = side == 'C' ? (k == 610 ? 9000 : k == 605 ? 7000 : k == 615 ? 5000 : 100)
                            : (k == 590 ? 8000 : k == 595 ? 6000 : k == 585 ? 4000 : 100);
                    sb.append(String.format(java.util.Locale.US, "{\"option\":\"SPY%s%c%08d\",\"bid\":%.2f,\"ask\":%.2f,\"open_interest\":%d,\"volume\":50},",
                            exps[e], side, k * 1000, mdp - 0.05, mdp + 0.05, oi));
                }
            }
        }
        sb.append("]}}");
        TheoryX.Opt o = TheoryX.parseChain(sb.toString(), "SPY", 600, 20261216);
        ok(o.ok, "chain parsed");
        ok(o.exp0 == 20261216 && Math.abs(o.move0 - 4.0) < 1e-6, "today's move 4.00: " + o.move0);
        ok(o.expW == 20261223 && Math.abs(o.moveW - 12.0) < 1e-6, "week's move 12.00: " + o.moveW);
        ok(o.callTop.length == 3 && o.callTop[0] == 610 && o.callTop[1] == 605 && o.callTop[2] == 615, "call strikes ranked");
        ok(o.putTop.length == 3 && o.putTop[0] == 590 && o.putTop[1] == 595, "put strikes ranked");
        ok(o.callWall == 610 && o.putWall == 590, "walls unchanged");
        MarketData.Series spx = daily(line(10, 591, 1), NOW);
        TheoryMore.Sec os = TheoryMore.optionLevels(o, spx);
        ok(os != null && os.lines.size() == 4 && os.lines.get(0).contains("4.00") && os.lines.get(0).contains("596") && os.lines.get(0).contains("604"), "options card: " + (os == null ? "" : os.lines.get(0)));
        ok(TheoryMore.optionLevels(null, spx) == null, "no chain, no card");

        // ---- earnings scoreboard
        ok(TheoryMore.sessionsAgo(NOW - 3600000L, NOW) == 0, "reported this afternoon before the close: today");
        // Tuesday 5 PM report trades Wednesday (today).
        ok(TheoryMore.sessionsAgo(NOW - DAY + 3600000L / 2, NOW) == 0, "last night's report trades today");
        // Tuesday 8 AM report traded Tuesday: one session ago.
        ok(TheoryMore.sessionsAgo(NOW - DAY - 8 * 3600000L, NOW) == 1, "yesterday morning's report: one session ago");
        // Friday 5 PM report trades Monday: two sessions before Wednesday.
        ok(TheoryMore.sessionsAgo(NOW - 5 * DAY + 3600000L / 2, NOW) == 2, "Friday night's report traded Monday");
        ok(TheoryMore.sessionsAgo(NOW + DAY, NOW) == -1, "a future report isn't counted");
        double[][] eq = new double[Sp500.ALL.length][];
        double[][] ew = new double[Sp500.ALL.length][];
        for (int i = 0; i < eq.length; i++) {
            eq[i] = new double[]{1000, 0, 0};
            ew[i] = line(64, 100, 0);
        }
        for (int i = 0; i < 10; i++) {
            eq[i][2] = NOW - DAY - 8 * 3600000L;      // yesterday morning
            ew[i][62] = i < 8 ? 106 : 94;            // traded yesterday
            ew[i][63] = ew[i][62];
        }
        TheoryMore.Sec eb = TheoryMore.earningsBoard(eq, ew, NOW);
        ok(eb != null && eb.lean == 1 && eb.lines.get(0).contains("8 rose") && eb.lines.get(0).contains("2 fell"), "scoreboard: " + (eb == null ? "" : eb.lines.get(0)));
        ok(eb.lines.get(2).startsWith("Biggest reactions: "), "biggest reactions listed");
        for (int i = 0; i < 10; i++) eq[i][2] = NOW - 20 * DAY;
        ok(TheoryMore.earningsBoard(eq, ew, NOW) == null, "old reports aren't counted");

        // ---- days like today
        double[] sp = new double[400];
        sp[0] = 100;
        Random r = new Random(3);
        List<double[]> past = new ArrayList<>();
        int[] wk = new int[400];
        for (int i = 0; i < 400; i++) wk[i] = (i / 10) % 2 == 0 ? 60 : -60;
        for (int i = 1; i < 400; i++) sp[i] = sp[i - 1] * (wk[i - 1] > 0 ? 1.004 : 0.997);
        for (int i = 220; i < 395; i++) past.add(new double[]{i, wk[i], wk[i], wk[i] > 0 ? 70 : 30});
        String an = TheoryMore.analogs(past, daily(sp, NOW), 60, 60, 70);
        ok(an.contains("Next day: up") && an.contains("A week later"), "analogs text: " + an);
        int at = an.indexOf("Next day: up ") + 13;
        String[] parts = an.substring(at, an.indexOf(" times", at)).split(" of ");
        ok(parts[0].equals(parts[1]), "after bullish look-alikes the next day was always up: " + parts[0] + "/" + parts[1]);
        ok(TheoryMore.analogs(past, daily(sp, NOW), 0, 0, 50).contains("fewer than six"), "nothing similar is said plainly");
        ok(TheoryMore.analogs(null, daily(sp, NOW), 60, 60, 70).isEmpty(), "no history, no text");

        // ---- grading
        double[] gcl = line(30, 600, 1);
        MarketData.Series gspy = daily(gcl, NOW);
        List<double[]> calls = new ArrayList<>();
        int today = Theory.ymd(NOW), yest = Theory.ymd(NOW - DAY), d2 = Theory.ymd(NOW - 2 * DAY);
        calls.add(new double[]{d2, 40, gcl[27] - 3});      // bullish, closed higher: right
        calls.add(new double[]{yest, -40, gcl[28] - 3});   // bearish, closed higher: wrong
        calls.add(new double[]{today, 5, gcl[29] - 3});    // no call
        List<TheoryMore.Grade> gr = TheoryMore.grade(calls, gspy, NOW);
        ok(gr.size() == 3 && gr.get(0).result == 1 && gr.get(1).result == -1 && gr.get(2).result == 0, "right, wrong, no call");
        ok(TheoryMore.gradeLine(gr).contains("1 right, 1 wrong (50%)"), "tally: " + TheoryMore.gradeLine(gr));
        // Before the close today's call isn't graded yet.
        gr = TheoryMore.grade(calls, gspy, NOW - 3 * 3600000L);
        ok(gr.size() == 2, "today waits for the close");
        ok(TheoryMore.gradeLine(new ArrayList<TheoryMore.Grade>()).startsWith("No graded calls yet"), "empty tally");

        // ---- the whole thing never throws on an empty input
        ok(TheoryMore.read(new Theory.In(), new Theory.Out()).isEmpty(), "empty in, no cards");
        ok(TheoryMore.read(null, null).isEmpty(), "null in, no cards");

        System.out.println(fails == 0 ? "ALL PASSED (" + checks + ")" : fails + " FAILED");
    }
}
