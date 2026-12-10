package app.easywake;

import java.util.Random;

/**
 * Off-phone checks for the setup rating. Compile with Rating.java, FullChart.java and a
 * MarketData stub that has Series, intraday() and BAR_LABELS.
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

        // ----- the new indicators
        boolean has9 = false, has200 = false, hasStruct = false;
        for (String x : ru.up) {
            has9 |= x.contains("9-bar") || x.contains("9 average");
            has200 |= x.contains("200");
            hasStruct |= x.contains("Higher highs");
        }
        check("the 9 average counts", has9);
        check("the 200 average counts when there are 200 bars", has200);
        check("a climb shows higher highs and higher lows", hasStruct);
        double[] dm = Rating.adx(up.hi, up.lo, up.values);
        check("ADX sees buyers driving a climb (+DI " + Math.round(dm[1]) + " over -DI "
                + Math.round(dm[2]) + ", ADX " + Math.round(dm[0]) + ")", dm[1] > dm[2] && dm[0] > 20);
        double[] chop = Rating.adx(make(500, 0, 0.08, 77, true).hi, make(500, 0, 0.08, 77, true).lo,
                make(500, 0, 0.08, 77, true).values);
        check("ADX is low in chop (" + Math.round(chop[0]) + ")", chop[0] < 25);

        // ----- 4 hour bars from hourly ones: 7 a day become 2
        MarketData.Series hourly = make(70, 0.02, 0.05, 5, true);
        for (int i = 0; i < 70; i++) {
            hourly.times[i] = ((1764000000L / 86400 * 86400 + (i / 7) * 86400L)
                    + (570 + (i % 7) * 60) * 60L + 5 * 3600) * 1000L;
        }
        MarketData.Series four = Rating.fourHour(hourly);
        double vol = 0, vol4 = 0, hi = 0;
        for (double v : hourly.volume) vol += v;
        for (double v : four.volume) vol4 += v;
        for (int i = 0; i < 4; i++) hi = Math.max(hi, hourly.hi[i]);
        check("10 days of hourly bars make 20 four-hour bars (" + four.values.length + ")",
                four.values.length == 20);
        check("first 4h bar: opens with hour 1, closes with hour 4, has their high",
                four.open[0] == hourly.open[0] && four.values[0] == hourly.values[3]
                        && four.hi[0] == hi);
        check("second 4h bar closes with the day's last hour", four.values[1] == hourly.values[6]);
        check("no volume lost", Math.abs(vol - vol4) < 1e-6);

        // ----- one chart on its own: extended-hours bars are left out
        MarketData.Series day = make(390, 0.02, 0.05, 9, true);
        MarketData.Series ext = new MarketData.Series();
        int nn = 390 + 60;
        ext.values = new double[nn]; ext.open = new double[nn]; ext.hi = new double[nn];
        ext.lo = new double[nn]; ext.volume = new double[nn]; ext.times = new long[nn];
        ext.gmtOffset = day.gmtOffset; ext.sesStart = 570; ext.sesEnd = 960;
        for (int i = 0; i < nn; i++) {
            int src = Math.min(389, i);
            ext.values[i] = day.values[src] + (i >= 390 ? 50 : 0); ext.open[i] = day.open[src];
            ext.hi[i] = day.hi[src] + (i >= 390 ? 50 : 0); ext.lo[i] = day.lo[src];
            ext.volume[i] = day.volume[src];
            ext.times[i] = i < 390 ? day.times[i] : day.times[389] + (i - 389) * 60000L;
        }
        ext.last = ext.values[nn - 1]; ext.prev = ext.values[0];
        MarketData.Series reg = Rating.regularOnly(ext);
        check("after-hours bars are dropped before rating (" + reg.values.length + " of " + nn + ")",
                reg.values.length == 390 && reg.values[389] == day.values[389]);
        check("and the score matches the regular-hours chart",
                Rating.rate(reg, true).score == Rating.rate(day, true).score);
        check("chart buttons map to rating timeframes", Rating.tfOf("30m") == 4
                && Rating.tfOf("W") == 0 && Rating.tfOf("1h") == 3 && Rating.tfOf("M") == -1);

        // ----- highs and lows
        double h20 = 0, l20 = 1e9;
        for (int i = up.values.length - 20; i < up.values.length; i++) {
            h20 = Math.max(h20, up.hi[i]);
            l20 = Math.min(l20, up.lo[i]);
        }
        System.out.println("      " + Rating.levels(ru).replace("\n", " | "));
        check("the 20-bar high and low are reported", ru.hi20 == h20 && ru.lo20 == l20);
        check("swing high sits above swing low", ru.swingHi > ru.swingLo);

        // ----- reading from the top down
        Rating.Result[] mix = new Rating.Result[Rating.TF.length];
        for (int i = 0; i < mix.length; i++) {
            mix[i] = new Rating.Result();
            mix[i].ok = true;
            mix[i].score = 60;
        }
        int sel = 4;
        Rating.Summary m = Rating.summarize(mix, sel);
        System.out.println("      " + m.line);
        check("all up: lined up from the weekly to the 30 minute", m.score == 60 && m.breaksAt < 0
                && m.aligned == 5 && m.line.equals("Lined up bullish from the weekly down to the 30 minute"));
        mix[4].score = -60;
        m = Rating.summarize(mix, sel);
        System.out.println("      " + m.line);
        check("30m down under a bullish stack is a pullback, still positive overall",
                m.line.equals("Pullback on the 30 minute inside a bigger uptrend") && m.score == 12
                        && m.breaksAt == 4);
        for (Rating.Result r : mix) r.score = -r.score;
        m = Rating.summarize(mix, sel);
        check("the mirror image is a bounce in a downtrend",
                m.line.equals("Bounce on the 30 minute inside a bigger downtrend") && m.score == -12);
        mix[0].score = 80; mix[1].score = 80; mix[2].score = -80; mix[3].score = -80; mix[4].score = 0;
        m = Rating.summarize(mix, sel);
        check("the weekly outweighs the 1 hour (bias " + m.bias + ")", m.bias > 0 && m.breaksAt == 2);
        mix[8].score = 100;
        check("timeframes below the chosen one are ignored",
                Rating.summarize(mix, sel).score == m.score);
        m = Rating.summarize(mix, 0);
        check("weekly only: just the weekly", m.score == 80 && m.line.equals("Strong bullish on the weekly"));
        mix[1] = null;
        check("a timeframe still loading is skipped", Rating.summarize(mix, sel).hasBias);
        check("nothing loaded yet", Rating.summarize(new Rating.Result[Rating.TF.length], sel)
                .line.equals("No rating yet"));
        check("VWAP only on an hour or less", !Rating.vwapOk(0) && !Rating.vwapOk(2)
                && Rating.vwapOk(3) && Rating.vwapOk(8));

        System.out.println(fails == 0 ? "\nALL PASSED" : "\n" + fails + " FAILED");
        if (fails > 0) System.exit(1);
    }
}
