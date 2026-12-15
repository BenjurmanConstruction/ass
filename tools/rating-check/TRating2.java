package app.easywake;

import java.util.Random;

/** Off-phone checks for the newer rating pieces: weights, names, plan, proof, long-term dip. */
public class TRating2 {
    static int fails, n;

    static void check(String what, boolean ok) {
        n++;
        if (!ok) {
            fails++;
            System.out.println("FAIL  " + what);
        }
    }

    /** Daily-style bars following a path of drifts: {bars, drift per bar}, ... */
    static MarketData.Series path(long seed, double noise, double... legs) {
        int n = 0;
        for (int i = 0; i < legs.length; i += 2) n += (int) legs[i];
        MarketData.Series s = new MarketData.Series();
        Random r = new Random(seed);
        s.values = new double[n]; s.open = new double[n]; s.hi = new double[n];
        s.lo = new double[n]; s.volume = new double[n]; s.times = new long[n];
        double px = 100;
        int k = 0;
        for (int leg = 0; leg < legs.length; leg += 2) {
            for (int j = 0; j < (int) legs[leg]; j++, k++) {
                double o = px, c = Math.max(1, px + legs[leg + 1] + r.nextGaussian() * noise);
                s.open[k] = o; s.values[k] = c;
                s.hi[k] = Math.max(o, c) + Math.abs(r.nextGaussian()) * noise * 0.5;
                s.lo[k] = Math.min(o, c) - Math.abs(r.nextGaussian()) * noise * 0.5;
                s.volume[k] = 100000 * (0.7 + 0.6 * r.nextDouble());
                s.times[k] = 1700000000000L + k * 86400000L;
                px = c;
            }
        }
        s.last = s.values[n - 1]; s.prev = s.values[0];
        return s;
    }

    public static void main(String[] a) {
        MarketData.Series up = path(1, 0.5, 400, 0.4);
        MarketData.Series down = path(2, 0.5, 400, -0.2);
        MarketData.Series flat = path(3, 0.6, 400, 0);
        Rating.Result ru = Rating.rate(up, false), rd = Rating.rate(down, false);
        check("uptrend rates bullish", ru.ok && ru.score >= 25);
        check("downtrend rates bearish", rd.ok && rd.score <= -25);
        check("uptrend flag", ru.trend == 1 && rd.trend == -1);
        check("pieces filled in", ru.atr > 0 && !Double.isNaN(ru.rsi) && !Double.isNaN(ru.adx)
                && ru.m20 > ru.m50 && ru.last == up.last);

        // Weights
        int normal = ru.score;
        Rating.setWeights("0,0,0,0,0,0,0,0,0,0");
        check("all weights at zero gives zero, no crash", Rating.rate(up, false).score == 0);
        Rating.setWeights("100,0,0,0,0,0,0,0,0,0");
        Rating.Result onlyMa = Rating.rate(up, false);
        check("averages alone: a clean uptrend is near +100", onlyMa.score >= 85);
        Rating.setWeights("junk,,x");
        check("bad weights text falls back to normal", Rating.rate(up, false).score == normal);
        Rating.setWeights("250,50");
        check("weights text round trip", Rating.weightsText().startsWith("250,50,100"));
        Rating.setWeights(null);
        check("null resets", Rating.rate(up, false).score == normal);

        // Strength against the market
        Rating.Result vsWeak = Rating.rate(up, false, down, "QQQ");
        Rating.Result vsSelf = Rating.rate(up, false, up, "QQQ");
        check("beating a falling market adds a reason", contains(vsWeak, "Stronger than QQQ"));
        check("rs is the gap in percent", vsWeak.rs > 0 && Math.abs(vsSelf.rs) < 1e-9);
        check("weaker than the market", contains(Rating.rate(down, false, up, "QQQ"),
                "Weaker than QQQ"));
        check("warning when they disagree", !Rating.marketWarning(ru, rd, "QQQ").isEmpty()
                && Rating.marketWarning(ru, ru, "QQQ").isEmpty()
                && !Rating.marketWarning(rd, ru, "QQQ").isEmpty());

        // Setup names
        String nu = Rating.setup(ru), nd = Rating.setup(rd);
        System.out.println("      up: " + nu + " | down: " + nd + " | flat: "
                + Rating.setup(Rating.rate(flat, false)));
        check("uptrend named as one", nu.contains("ptrend") || nu.contains("Breakout")
                || nu.contains("Extended"));
        check("downtrend named as one", nd.contains("owntrend") || nd.contains("Breakdown")
                || nd.contains("Washed"));
        MarketData.Series pull = path(4, 0.15, 300, 0.4, 3, -1.15);
        Rating.Result rp = Rating.rate(pull, false);
        System.out.println("      pullback: " + Rating.setup(rp) + " " + rp.score);
        check("pullback in an uptrend is named", Rating.setup(rp).contains("ullback"));
        MarketData.Series spike = path(5, 0.2, 300, 0.05, 6, 2.5);
        Rating.Result rs = Rating.rate(spike, false);
        System.out.println("      spike: " + Rating.setup(rs) + " stretch " + rs.stretch);
        check("a spike breaks out and is noted as stretched", rs.brokeUp && rs.stretch > 2.5
                && notes(rs, "Stretched"));
        check("empty name for no rating", Rating.setup(new Rating.Result()).isEmpty());

        // Trade plan
        double[] p = Rating.plan(ru, up.last, true);
        check("long plan: stop below, target twice as far above", p != null && p[0] < up.last
                && Math.abs((p[1] - up.last) - 2 * (up.last - p[0])) < 1e-6);
        double dist = up.last - p[0];
        check("stop is a sensible distance", dist >= 0.5 * ru.atr - 1e-9 && dist <= 4 * ru.atr + 1e-9);
        double[] ps = Rating.plan(rd, down.last, false);
        check("short plan mirrors it", ps != null && ps[0] > down.last && ps[1] < down.last);
        check("no plan without a rating", Rating.plan(new Rating.Result(), 100, true) == null);

        // History and proof: nothing may look ahead
        int[] h = Rating.history(up, false, 50);
        check("history has one slot per bar", h.length == 400 && h[349] == Rating.NONE
                && h[399] != Rating.NONE);
        MarketData.Series cut = Rating.window(up, 0, 380);
        check("past rating uses only bars up to then",
                h[379] == Rating.rate(Rating.window(up, 380 - 260, 380), false).score
                        && Rating.scoreAt(up, false, 379) == Rating.scoreAt(cut, false, 379));
        check("too early to rate", Rating.scoreAt(up, false, 30) == Rating.NONE);
        Rating.Track[] t = Rating.backtest(up, false, 5);
        Rating.Track base = t[t.length - 1];
        int total = 0;
        for (int i = 0; i < Rating.BANDS.length; i++) total += t[i].count;
        check("every bar lands in one band", total == base.count && base.count == 400 - 5 - 59);
        check("a steady uptrend was mostly up 5 bars later", base.upRate() > 80 && base.avg > 0);
        check("and was mostly rated bullish", t[0].count + t[1].count > base.count * 0.7);
        String txt = Rating.trackText(t, 5);
        check("track text has a verdict", txt.contains("Verdict"));
        check("short chart: not enough history", Rating.trackText(
                Rating.backtest(Rating.window(up, 0, 70), false, 5), 5).startsWith("Not enough"));
        check("bands", Rating.band(60) == 0 && Rating.band(59) == 1 && Rating.band(0) == 2
                && Rating.band(-25) == 3 && Rating.band(-60) == 4);

        // Long-term dip
        Rating.Dip high = Rating.dip(up);
        check("at the highs: no dip", high.ok && high.off < 5 && high.score <= 30
                && high.label.startsWith("Near its highs"));
        MarketData.Series sale = path(6, 0.4, 420, 0.35, 28, -1.4, 4, 0.9);
        Rating.Dip ds = Rating.dip(sale);
        System.out.println("      sale: " + ds.label + " " + ds.score + " off " + ds.off);
        check("a healthy uptrend on sale scores well", ds.ok && ds.off > 12 && ds.score >= 50
                && ds.label.contains("dip"));
        MarketData.Series knife = path(7, 0.4, 120, 0.2, 320, -0.22);
        Rating.Dip dk = Rating.dip(knife);
        System.out.println("      knife: " + dk.label + " " + dk.score + " off " + dk.off);
        check("a long downtrend is a falling knife, capped", dk.ok && dk.score <= 35
                && dk.label.startsWith("Falling knife"));
        check("the sale beats the knife", ds.score > dk.score);
        check("needs a year of bars", !Rating.dip(Rating.window(up, 0, 150)).ok);
        check("dip text reads", Rating.dipText(ds).contains("52-week high")
                && Rating.dipText(ds).contains("For buying here"));
        System.out.println(fails == 0 ? "ALL PASSED (" + n + " checks)" : fails + " FAILED");
    }

    static boolean contains(Rating.Result r, String part) {
        for (String x : r.up) if (x.contains(part)) return true;
        for (String x : r.down) if (x.contains(part)) return true;
        return false;
    }

    static boolean notes(Rating.Result r, String part) {
        for (String x : r.notes) if (x.contains(part)) return true;
        return false;
    }
}
