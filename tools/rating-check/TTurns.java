package app.easywake;

import java.util.Random;

/** Off-device checks for the price-only turn arrows, and for odd data not crashing. */
public class TTurns {
    static int fails = 0, checks = 0;

    static void ok(boolean b, String what) {
        checks++;
        if (!b) {
            fails++;
            System.out.println("FAIL: " + what);
        }
    }

    static MarketData.Series make(double[] c) {
        MarketData.Series s = new MarketData.Series();
        int n = c.length;
        s.values = c;
        s.open = new double[n];
        s.hi = new double[n];
        s.lo = new double[n];
        s.volume = new double[n];
        s.times = new long[n];
        for (int i = 0; i < n; i++) {
            s.open[i] = i == 0 ? c[0] : c[i - 1];
            s.hi[i] = Math.max(s.open[i], c[i]) + 0.05;
            s.lo[i] = Math.min(s.open[i], c[i]) - 0.05;
            s.times[i] = 1700000000L + i * 300L;
        }
        if (n >= 2) {
            s.last = c[n - 1];
            s.prev = c[n - 2];
        }
        return s;
    }

    public static void main(String[] a) {
        // Flat, then a hard sell-off, then a sharp turn up: one up arrow near the low.
        double[] c = new double[120];
        for (int i = 0; i < 120; i++) {
            if (i < 60) c[i] = 100 + 0.1 * Math.sin(i);
            else if (i < 75) c[i] = c[i - 1] - 0.6;
            else c[i] = c[i - 1] + 0.7;
        }
        int[] t = Turns.find(make(c));
        int ups = 0, first = -1;
        for (int i = 0; i < t.length; i++) {
            if (t[i] > 0) {
                ups++;
                if (first < 0) first = i;
            }
        }
        ok(ups >= 1, "sell-off then turn gives an up arrow (" + ups + ")");
        ok(first >= 75 && first <= 78, "the arrow is at the turn, got bar " + first);
        for (int i = 60; i < 75; i++) ok(t[i] == 0, "no arrow while still falling, bar " + i);

        // Mirror: every arrow flips.
        double[] m = new double[120];
        for (int i = 0; i < 120; i++) m[i] = 200 - c[i];
        int[] tm = Turns.find(make(m));
        boolean mirror = true;
        for (int i = 0; i < t.length; i++) if (t[i] != -tm[i]) mirror = false;
        ok(mirror, "mirror chart flips every arrow");

        // A steady trend never gets one.
        double[] up = new double[200];
        for (int i = 0; i < 200; i++) up[i] = 50 + i * 0.2 + 0.05 * Math.sin(i * 0.7);
        int cnt = 0;
        for (int v : Turns.find(make(up))) if (v != 0) cnt++;
        ok(cnt == 0, "steady climb has no arrows (" + cnt + ")");

        // Random walks: rare, in range, and nothing breaks on odd input.
        Random r = new Random(7);
        int total = 0, bars = 0;
        for (int k = 0; k < 200; k++) {
            int n = 60 + r.nextInt(400);
            double[] w = new double[n];
            w[0] = 100;
            for (int i = 1; i < n; i++) w[i] = Math.max(1, w[i - 1] * (1 + r.nextGaussian() * 0.004));
            MarketData.Series s = make(w);
            int[] x = Turns.find(s);
            ok(x.length == n, "length");
            for (int i = 0; i < n; i++) if (x[i] != 0) total++;
            bars += n;
            ok(Turns.record(s, x, 5).length() > 0, "record text");
        }
        ok(total * 100.0 / bars < 5, "arrows are rare: " + total + " in " + bars);
        ok(total > 0, "but they do happen");
        ok(Turns.find(null).length == 0, "null is safe");
        ok(Turns.find(make(new double[10])).length == 10, "short is safe");
        MarketData.Series bad = make(new double[80]);
        bad.hi = new double[3];
        ok(Turns.find(bad).length == 0, "mismatched arrays are safe");
        System.out.println("arrows: " + total + " in " + bars + " bars");

        // Rating and the volume read cope with a short or missing volume array.
        double[] w = new double[300];
        w[0] = 100;
        for (int i = 1; i < 300; i++) w[i] = w[i - 1] * (1 + r.nextGaussian() * 0.004);
        MarketData.Series s = make(w);
        s.volume = new double[5];
        ok(Rating.rate(s, true) != null, "rate survives short volume");
        ok(VolRead.read(s, true) != null, "volume read survives short volume");
        ok(Rating.window(s, 100, 200).values.length == 100, "window survives short volume");
        s.volume = null;
        ok(Rating.rate(s, true) != null, "rate survives no volume");
        ok(VolRead.read(s, true) != null, "volume read survives no volume");

        System.out.println(fails == 0 ? "ALL PASSED (" + checks + ")" : fails + " FAILED");
    }
}
