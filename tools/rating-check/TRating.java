package app.easywake;

import java.util.List;
import java.util.Random;

/**
 * Off-phone checks for the setup rating and the support / resistance finder. Compile
 * with Rating.java, Levels.java, FullChart.java and a MarketData stub that has Series,
 * intraday() and BAR_LABELS.
 */
public class TRating {
    static int fails;

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
        if (!ok) fails++;
    }

    /** One trading day of 1-minute bars per 390; drift is the push per bar. */
    static MarketData.Series make(int n, double drift, double noise, long seed, boolean volume) {
        MarketData.Series s = new MarketData.Series();
        Random r = new Random(seed);
        s.values = new double[n]; s.open = new double[n]; s.hi = new double[n];
        s.lo = new double[n]; s.volume = new double[n]; s.times = new long[n];
        s.gmtOffset = -5 * 3600; s.sesStart = 570; s.sesEnd = 960;
        double px = 100;
        long day0 = 1764000000L / 86400 * 86400;
        for (int i = 0; i < n; i++) {
            double o = px, c = px + drift + r.nextGaussian() * noise;
            s.open[i] = o; s.values[i] = c;
            s.hi[i] = Math.max(o, c) + Math.abs(r.nextGaussian()) * noise * 0.5;
            s.lo[i] = Math.min(o, c) - Math.abs(r.nextGaussian()) * noise * 0.5;
            s.volume[i] = volume ? 100000 * (0.7 + 0.6 * r.nextDouble()) : 0;
            int day = i / 390, minute = 570 + i % 390;
            s.times[i] = ((day0 + day * 86400L) + minute * 60L + 5 * 3600) * 1000L;
            px = c;
        }
        s.last = s.values[n - 1]; s.prev = s.values[0];
        return s;
    }

    /** The same chart upside down around 200. */
    static MarketData.Series flip(MarketData.Series a) {
        MarketData.Series s = new MarketData.Series();
        int n = a.values.length;
        s.values = new double[n]; s.open = new double[n]; s.hi = new double[n]; s.lo = new double[n];
        s.volume = a.volume.clone(); s.times = a.times.clone();
        s.gmtOffset = a.gmtOffset; s.sesStart = a.sesStart; s.sesEnd = a.sesEnd;
        for (int i = 0; i < n; i++) {
            s.values[i] = 200 - a.values[i]; s.open[i] = 200 - a.open[i];
            s.hi[i] = 200 - a.lo[i]; s.lo[i] = 200 - a.hi[i];
        }
        s.last = s.values[n - 1]; s.prev = s.values[0];
        return s;
    }

    static void show(String name, Rating.Result r) {
        System.out.println("      " + name + ": " + (r.ok ? Rating.label(r.score) + " "
                + Rating.signed(r.score) : r.why));
        for (String x : r.up) System.out.println("        + " + x);
        for (String x : r.down) System.out.println("        - " + x);
        for (String x : r.notes) System.out.println("        . " + x);
    }

    public static void main(String[] a) {
        MarketData.Series up = make(600, 0.03, 0.05, 1, true);
        // Give the last few bars a volume surge so the volume reason shows.
        for (int i = up.volume.length - 5; i < up.volume.length; i++) up.volume[i] *= 2;
        Rating.Result ru = Rating.rate(up, true);
        show("steady climb", ru);
        check("a steady climb on heavy volume rates strong bullish", ru.ok && ru.score >= 60);
        Rating.Result rd = Rating.rate(flip(up), true);
        show("the same chart upside down", rd);
        check("the same chart upside down gets exactly the opposite score", rd.score == -ru.score);

        int same = 0;
        double total = 0;
        int extreme = 0;
        for (int seed = 10; seed < 210; seed++) {
            MarketData.Series flat = make(500, 0, 0.08, seed, true);
            Rating.Result r1 = Rating.rate(flat, true), r2 = Rating.rate(flip(flat), true);
            if (r1.score == -r2.score) same++;
            total += r1.score;
            if (Math.abs(r1.score) > 100) extreme++;
        }
        check("200 random charts: flipping always flips the score (" + same + ")", same == 200);
        check("200 random driftless charts average out near zero (" + Math.round(total / 200) + ")",
                Math.abs(total / 200) < 12);
        check("scores never leave -100..100", extreme == 0);

        check("too few bars gets no score", !Rating.rate(make(40, 0.03, 0.05, 2, true), true).ok);
        MarketData.Series daily = make(300, 0.03, 0.05, 3, false);
        Rating.Result rdly = Rating.rate(daily, false);
        show("daily climb, no volume data", rdly);
        check("works without volume or VWAP", rdly.ok && rdly.score >= 60);
        boolean noVwapReason = true;
        for (String x : rdly.up) noVwapReason &= !x.contains("VWAP") && !x.contains("Volume");
        check("and doesn't mention them", noVwapReason);
        MarketData.Series hot = make(300, 0.12, 0.02, 4, true);
        Rating.Result rh = Rating.rate(hot, true);
        check("a runaway climb is flagged as stretched", rh.notes.toString().contains("stretched"));
        check("labels", Rating.label(81).equals("Strong bullish") && Rating.label(30).equals("Bullish")
                && Rating.label(0).equals("Neutral") && Rating.label(-30).equals("Bearish")
                && Rating.label(-70).equals("Strong bearish"));
        check("signs", Rating.signed(45).equals("+45") && Rating.signed(0).equals("0")
                && Rating.signed(-7).equals("−7"));

        Rating.Result[] mix = new Rating.Result[Rating.TF.length];
        for (int i = 0; i < mix.length; i++) {
            mix[i] = new Rating.Result();
            mix[i].ok = true;
            mix[i].score = i < Rating.SHORT_COUNT ? 60 : -60;
        }
        check("bounce in a downtrend is named", Rating.overall(mix)
                .equals("Short-term bounce inside a bigger downtrend"));
        for (Rating.Result r : mix) r.score = -r.score;
        check("pullback in an uptrend is named", Rating.overall(mix)
                .equals("Pullback inside a bigger uptrend"));
        for (Rating.Result r : mix) r.score = 70;
        check("all up is named", Rating.overall(mix).equals("Bullish across the board")
                && Rating.overallScore(mix) == 70);
        check("nothing loaded yet", Rating.overall(new Rating.Result[Rating.TF.length])
                .equals("No rating yet"));

        // ---- levels: a chart that bounces between a floor near 100 and a ceiling near 110
        MarketData.Series box = make(400, 0, 0.05, 5, true);
        for (int i = 0; i < 400; i++) {
            double mid = 105 + 5 * Math.sin(i / 14.0);
            double jig = (box.values[i] - 100) * 0.3;
            box.values[i] = mid + jig; box.open[i] = mid + jig; box.hi[i] = mid + jig + 0.15;
            box.lo[i] = mid + jig - 0.15;
        }
        box.last = box.values[399];
        List<Levels.Level> lv = Levels.find(box, 6);
        boolean floor = false, ceiling = false, sorted = true, twice = true;
        for (int i = 0; i < lv.size(); i++) {
            Levels.Level l = lv.get(i);
            System.out.printf("      level %.2f touched %d times%n", l.price, l.touches);
            if (Math.abs(l.price - 100) < 1.2 && l.touches >= 3) floor = true;
            if (Math.abs(l.price - 110) < 1.2 && l.touches >= 3) ceiling = true;
            if (i > 0 && l.price < lv.get(i - 1).price) sorted = false;
            twice &= l.touches >= 2;
        }
        check("finds the floor near 100", floor);
        check("finds the ceiling near 110", ceiling);
        check("levels come back lowest first, each touched at least twice", sorted && twice && lv.size() <= 6);
        check("too few bars gives no levels", Levels.find(make(20, 0, 0.05, 6, true), 6).isEmpty());
        check("tagging names the timeframe", Levels.tag(lv, 3).get(0).tf.equals("Daily"));

        System.out.println(fails == 0 ? "\nALL PASSED" : "\n" + fails + " FAILED");
        if (fails > 0) System.exit(1);
    }
}
