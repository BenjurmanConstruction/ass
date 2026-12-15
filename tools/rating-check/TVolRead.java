package app.easywake;

/** Off-phone checks for the volume read. */
public class TVolRead {
    static int fails, n;

    static void check(String what, boolean ok) {
        n++;
        if (!ok) {
            fails++;
            System.out.println("FAIL  " + what);
        }
    }

    /** Daily bars: a zig-zag. Lows at bars 30 and 70, highs at 50 and 90; then drifts. */
    static MarketData.Series zig(double volAt30, double volAt50, double volAt70, double volAt90,
                                 double end) {
        int n = 110;
        MarketData.Series s = new MarketData.Series();
        s.values = new double[n]; s.open = new double[n]; s.hi = new double[n];
        s.lo = new double[n]; s.volume = new double[n]; s.times = new long[n];
        for (int i = 0; i < n; i++) {
            double c;
            if (i <= 30) c = 110 - i / 3.0;
            else if (i <= 50) c = 100 + (i - 30) * 0.5;
            else if (i <= 70) c = 110 - (i - 50) * 0.4;
            else if (i <= 90) c = 102 + (i - 70) * 0.5;
            else if (i <= 97) c = 112 - (i - 90) * 0.3;
            else c = 109.9 + (end - 109.9) * (i - 97) / 12.0;
            s.values[i] = c; s.open[i] = c; s.hi[i] = c + 0.3; s.lo[i] = c - 0.3;
            s.volume[i] = 1000;
            s.times[i] = 1700000000000L + i * 86400000L;
        }
        int[] at = {30, 50, 70, 90};
        double[] v = {volAt30, volAt50, volAt70, volAt90};
        for (int k = 0; k < 4; k++) {
            // A heavy turn is one climax bar; a light turn is quiet through all three bars.
            s.volume[at[k]] = 1000 * v[k];
            if (v[k] < 1) {
                s.volume[at[k] - 1] = 1000 * v[k];
                s.volume[at[k] + 1] = 1000 * v[k];
            }
        }
        s.last = s.values[n - 1]; s.prev = s.values[n - 2];
        return s;
    }

    static VolRead.Ev find(VolRead.Out o, int bar, int kind) {
        for (VolRead.Ev e : o.events) if (e.bar == bar && e.kind == kind) return e;
        return null;
    }

    public static void main(String[] a) {
        MarketData.Series s = zig(3, 0.5, 1, 2.2, 108);
        VolRead.Out o = VolRead.read(s, false);
        check("reads", o.ok);
        check("relative volume: a 3x bar reads about 3x", Math.abs(o.rel[30] - 3) < 0.01
                && Math.abs(o.rel[40] - 1) < 0.2);
        VolRead.Ev b30 = find(o, 30, VolRead.BOUNCE), r50 = find(o, 50, VolRead.REJECT),
                b70 = find(o, 70, VolRead.BOUNCE), r90 = find(o, 90, VolRead.REJECT);
        check("bounce at bar 30 on heavy volume", b30 != null && b30.weight() == 1
                && Math.abs(b30.price - 99.7) < 1e-9);
        check("rejection at bar 50 on light volume", r50 != null && r50.weight() == -1);
        check("bounce at bar 70 on ordinary volume", b70 != null && b70.weight() == 0);
        check("rejection at bar 90 on heavy volume", r90 != null && r90.weight() == 1);
        check("last bounce and rejection are the newest ones", o.lastBounce == b70
                && o.lastReject == r90);
        System.out.println("      " + o.lean + " up " + o.up + " down " + o.down + " notes " + o.notes);
        check("under a heavy-volume rejection leans down", o.lean < 0
                && o.down.toString().contains("sellers defended"));
        check("tags", b30.tag().startsWith("B 3.0") && r90.tag().startsWith("R 2.2"));
        check("sentences", VolRead.describe(b30, "Mon").contains("bounced at 99.70 on heavy volume")
                && VolRead.describe(r50, "Tue").contains("rejected at 110.30 on light volume"));

        VolRead.Out brk = VolRead.read(zig(1, 1, 1, 2.2, 116), false);
        check("breaking over a heavy-volume rejection leans up", brk.lean > 0
                && brk.up.toString().contains("gave way"));
        VolRead.Out fail = VolRead.read(zig(1, 1, 2.5, 1, 100), false);
        check("falling under a heavy-volume bounce leans down hard", fail.lean <= -45
                && fail.down.toString().contains("support failed"));
        VolRead.Out weak = VolRead.read(zig(1, 1, 1, 0.5, 109), false);
        check("a light-volume rejection is called likely to break", weak.notes.toString()
                .contains("more likely to break"));

        // A very heavy bar away from any turn
        MarketData.Series h = zig(1, 1, 1, 1, 108);
        h.volume[60] = 4000; h.hi[60] = h.values[60] + 0.1; h.lo[60] = h.values[60] - 1;
        VolRead.Ev hv = find(VolRead.read(h, false), 60, VolRead.HEAVY);
        check("very heavy bar noted, buyers won", hv != null && hv.closePos > 0.67
                && VolRead.describe(hv, "x").contains("buyers won"));

        // No volume at all (an index)
        MarketData.Series idx = zig(1, 1, 1, 1, 108);
        java.util.Arrays.fill(idx.volume, 0);
        check("no volume: says so", !VolRead.read(idx, false).ok
                && VolRead.read(idx, false).why.contains("No volume"));
        check("too short", !VolRead.read(Rating.window(s, 0, 20), false).ok);

        // Intraday: 5 days of 78 five-minute bars; the open is always 5x busier. A normal
        // open must not read as heavy; a doubled open must.
        int days = 5, per = 78, m = days * per;
        MarketData.Series d = new MarketData.Series();
        d.values = new double[m]; d.open = new double[m]; d.hi = new double[m];
        d.lo = new double[m]; d.volume = new double[m]; d.times = new long[m];
        d.gmtOffset = -18000;
        long base = TTheoryTimes.at(2026, 12, 7, 9, 30);
        for (int day = 0; day < days; day++) {
            for (int k = 0; k < per; k++) {
                int i = day * per + k;
                d.times[i] = base + day * 86400000L + k * 300000L;
                double c = 100 + Math.sin(i / 9.0) * 2;
                d.values[i] = c; d.open[i] = c; d.hi[i] = c + 0.2; d.lo[i] = c - 0.2;
                d.volume[i] = k == 0 ? 5000 : 1000;
            }
        }
        d.volume[4 * per] = 10000;
        d.last = d.values[m - 1];
        check("detects intraday bars", VolRead.intraday(d) && !VolRead.intraday(s));
        double[] rel = VolRead.relVol(d);
        check("a normal busy open reads as normal", Math.abs(rel[3 * per] - 1) < 0.01);
        check("a doubled open reads as 2x", Math.abs(rel[4 * per] - 2) < 0.01);
        check("day one falls back to the 20 bars before", Math.abs(rel[30] - 1) < 0.01);
        VolRead.Out vo = VolRead.read(d, true);
        boolean vwapSeen = false;
        for (VolRead.Ev e : vo.events) {
            vwapSeen |= e.kind == VolRead.VWAP_BOUNCE || e.kind == VolRead.VWAP_REJECT;
        }
        check("VWAP tests are found on intraday bars", vo.ok && vwapSeen);
        boolean none = true;
        for (VolRead.Ev e : VolRead.read(d, false).events) {
            none &= e.kind != VolRead.VWAP_BOUNCE && e.kind != VolRead.VWAP_REJECT;
        }
        check("and left out when VWAP doesn't apply", none);
        // Volume check: 5 intraday days against daily bars with 25% more volume
        MarketData.Series dd = new MarketData.Series();
        dd.values = new double[days]; dd.open = new double[days]; dd.hi = new double[days];
        dd.lo = new double[days]; dd.volume = new double[days]; dd.times = new long[days];
        dd.gmtOffset = -18000;
        for (int day = 0; day < days; day++) {
            dd.times[day] = base + day * 86400000L;
            dd.values[day] = 100; dd.open[day] = 100; dd.hi[day] = 101; dd.lo[day] = 99;
            double sum = 0;
            for (int k = 0; k < per; k++) sum += d.volume[day * per + k];
            dd.volume[day] = sum * 1.25;
        }
        dd.last = 100;
        double[] cov = VolRead.coverage(d, dd);
        check("bars cover 80% of the daily volume over the four finished days",
                Math.abs(cov[0] - 0.8) < 1e-9 && cov[1] == 4);
        check("nothing to compare", VolRead.coverage(null, dd)[1] == 0);
        d.volume[m - 1] = 50000;
        boolean lastHeavy = false, lastHeavyLive = false;
        for (VolRead.Ev e : VolRead.read(d, false).events) lastHeavy |= e.bar == m - 1;
        for (VolRead.Ev e : VolRead.read(d, false, true).events) lastHeavyLive |= e.bar == m - 1;
        check("a bar still forming isn't judged", lastHeavy && !lastHeavyLive);
        System.out.println(fails == 0 ? "ALL PASSED (" + n + " checks)" : fails + " FAILED");
    }
}

class TTheoryTimes {
    static long at(int y, int mo, int d, int h, int mi) {
        java.util.Calendar c = java.util.Calendar.getInstance(
                java.util.TimeZone.getTimeZone("America/New_York"));
        c.clear();
        c.set(y, mo - 1, d, h, mi, 0);
        return c.getTimeInMillis();
    }
}
