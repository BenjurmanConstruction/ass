package app.easywake;

import java.util.Map;

/** Checks the stop loss / target rules and ticket sums. Run: see tools/paper-check/run.sh */
public class TGuards {
    static int bad, n;

    static void ok(boolean c, String what) {
        n++;
        if (!c) {
            bad++;
            System.out.println("FAIL " + what);
        }
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    public static void main(String[] a) {
        double nan = Double.NaN;
        Guards.Guard g = new Guards.Guard();
        g.stop = 95;
        g.target = 110;
        g.since = 1000;
        long[] t = {500, 900, 1500, 2000};
        double[] o = {100, 100, 100, 101}, h = {120, 101, 102, 104}, l = {80, 99, 98, 100},
                c = {100, 100, 101, 103};
        ok(Guards.check(g, t, o, h, l, c, 103) == null, "bars before it was set don't count");
        l[2] = 94;
        Guards.Fill f = Guards.check(g, t, o, h, l, c, 103);
        ok(f != null && f.stop && near(f.price, 95), "stop fills at the stop");
        o[2] = 90;
        f = Guards.check(g, t, o, h, l, c, 103);
        ok(f != null && f.stop && near(f.price, 90), "gap down fills at the open");
        o[2] = 100; l[2] = 98; h[3] = 111;
        f = Guards.check(g, t, o, h, l, c, 103);
        ok(f != null && !f.stop && near(f.price, 110), "target fills at the target");
        o[3] = 115; h[3] = 116;
        f = Guards.check(g, t, o, h, l, c, 103);
        ok(f != null && !f.stop && near(f.price, 115), "gap up fills at the open");
        o[3] = 101; h[3] = 111; l[3] = 94;
        f = Guards.check(g, t, o, h, l, c, 103);
        ok(f != null && f.stop, "both in one bar: the stop");
        h[3] = 104; l[3] = 100;
        f = Guards.check(g, t, o, h, l, c, 94.5);
        ok(f != null && f.stop && near(f.price, 94.5), "newest price under the stop sells there");
        f = Guards.check(g, t, new double[0], new double[0], new double[0], c, 112);
        ok(f != null && !f.stop && near(f.price, 112), "line data: newest price over the target");
        ok(Guards.check(g, t, new double[0], new double[0], new double[0], c, 103) == null,
                "line data, nothing hit");
        Guards.Guard only = new Guards.Guard();
        only.target = 102;
        only.since = 1000;
        f = Guards.check(only, t, o, h, l, c, 103);
        ok(f != null && !f.stop && near(f.price, 102), "target alone");
        ok(Guards.check(new Guards.Guard(), t, o, h, l, c, 1) == null, "empty guard never fills");

        ok(Guards.problem(nan, nan, 100) == null, "no stop or target is fine");
        ok(Guards.problem(95, 110, 100) == null, "stop below, target above is fine");
        ok(Guards.problem(100, nan, 100) != null, "stop at the price refused");
        ok(Guards.problem(105, nan, 100) != null, "stop above refused");
        ok(Guards.problem(nan, 99, 100) != null, "target below refused");

        ok(near(Guards.shares(10, 0, 50), 10), "typed shares");
        ok(near(Guards.shares(10, 5000, 50), 10), "typed shares win over dollars");
        ok(near(Guards.shares(-1, 1000, 30), 33), "dollars to whole shares");
        ok(near(Guards.shares(-1, 600, 200), 3), "exact dollars");
        ok(near(Guards.shares(0, 50, 200), 0.25), "under one share: a fraction");
        ok(near(Guards.shares(-1, -1, 200), 0), "nothing typed");

        Map<String, Guards.Guard> all = Guards.parse(null);
        ok(all.isEmpty(), "nothing saved");
        all.put("NVDA", g);
        all.put("MU", only);
        all.put("X", new Guards.Guard());
        Map<String, Guards.Guard> back = Guards.parse(Guards.format(all));
        ok(back.size() == 2 && near(back.get("NVDA").stop, 95)
                && near(back.get("NVDA").target, 110) && back.get("NVDA").since == 1000
                && Double.isNaN(back.get("MU").stop) && near(back.get("MU").target, 102),
                "save and load");
        ok(Guards.parse("junk\nNVDA\tx\ty\tz\n").isEmpty(), "damaged text ignored");
        System.out.println(bad == 0 ? "ALL PASSED (" + n + " checks)" : bad + " FAILED");
    }
}
