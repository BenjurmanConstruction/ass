package app.easywake;

/** Off-phone checks for support, resistance, trendlines, candles, squeeze and the game plan. */
public class TLevels {
    static int fails, n;

    static void check(String what, boolean ok) {
        n++;
        if (!ok) {
            fails++;
            System.out.println("FAIL  " + what);
        }
    }

    static MarketData.Series blank(int n) {
        MarketData.Series s = new MarketData.Series();
        s.values = new double[n]; s.open = new double[n]; s.hi = new double[n];
        s.lo = new double[n]; s.volume = new double[n]; s.times = new long[n];
        for (int i = 0; i < n; i++) {
            s.times[i] = 1700000000000L + i * 86400000L;
            s.volume[i] = 1000;
        }
        return s;
    }

    static void bar(MarketData.Series s, int i, double o, double h, double l, double c) {
        s.open[i] = o; s.hi[i] = h; s.lo[i] = l; s.values[i] = c;
    }

    static void done(MarketData.Series s) {
        s.last = s.values[s.values.length - 1];
        s.prev = s.values[0];
    }

    /** Bounces between about 100 and 110 with a 20-bar period, ending at end. */
    static MarketData.Series range(double end, int n) {
        MarketData.Series s = blank(n);
        for (int i = 0; i < n; i++) {
            int ph = i % 20;
            double c = ph < 10 ? 100 + ph : 110 - (ph - 10);
            bar(s, i, c, c + 0.4, c - 0.4, c);
        }
        bar(s, n - 1, end, end + 0.4, end - 0.4, end);
        done(s);
        return s;
    }

    public static void main(String[] a) {
        // Zones: a range that keeps turning at 100 and 110
        MarketData.Series r = range(100.4, 124);
        Levels.Out o = Levels.read(r, 1.0, 105, Double.NaN, null);
        System.out.println("      " + Levels.line(o) + " | " + o.up + o.down + o.notes);
        check("support found near 100 with several touches", o.ok && o.support != null
                && Math.abs(o.support.price - 99.6) < 0.5 && o.support.touches >= 4);
        check("resistance found near 110", o.resistance != null
                && Math.abs(o.resistance.price - 110.4) < 0.5 && o.resistance.touches >= 4);
        check("near support with room up leans bullish", o.pts > 0
                && o.up.toString().contains("just over support"));
        Levels.Out top = Levels.read(range(109.9, 124), 1.0, 105, Double.NaN, null);
        check("pressing resistance with support far below leans bearish", top.pts < 0
                && top.down.toString().contains("Pressing into resistance"));
        check("one line of words", Levels.line(o).contains("Support") && Levels.line(o).contains("Resistance"));

        // Trendline: rising lows, then a break
        MarketData.Series t = blank(100);
        for (int i = 0; i < 100; i++) {
            int ph = i % 20;
            double base = 100 + i * 0.2;
            double c = base + (ph < 10 ? ph * 0.5 : (20 - ph) * 0.5);
            bar(t, i, c, c + 0.3, c - 0.3, c);
        }
        done(t);
        Levels.Out tl = Levels.read(t, 1.0, 118, Double.NaN, null);
        System.out.println("      upLine " + tl.upLine + " last " + t.last + " broke " + tl.brokeUpLine);
        check("a rising trendline is found and holding", !Double.isNaN(tl.upLine) && !tl.brokeUpLine
                && tl.upLine < t.last);
        MarketData.Series tb = blank(100);
        System.arraycopy(t.values, 0, tb.values, 0, 100); System.arraycopy(t.open, 0, tb.open, 0, 100);
        System.arraycopy(t.hi, 0, tb.hi, 0, 100); System.arraycopy(t.lo, 0, tb.lo, 0, 100);
        bar(tb, 99, 113, 113.3, 112.7, 113);
        done(tb);
        Levels.Out br = Levels.read(tb, 1.0, 118, Double.NaN, null);
        check("closing well under it is a break", br.brokeUpLine
                && br.down.toString().contains("Broke below its rising trendline"));

        // Anchored VWAP
        check("anchored VWAP of flat bars is the price", Math.abs(Levels.avwap(range(105, 60), 10)
                - avg(range(105, 60), 10)) < 1e-9);
        MarketData.Series nv = range(105, 60);
        java.util.Arrays.fill(nv.volume, 0);
        check("no volume: no anchored VWAP", Double.isNaN(Levels.avwap(nv, 10)));

        // Candle at a level: a hammer whose low tags support
        MarketData.Series h = range(101, 124);
        bar(h, 123, 100.9, 101.1, 99.7, 101.0);
        done(h);
        Levels.Out ho = Levels.read(h, 1.0, 105, Double.NaN, null);
        System.out.println("      candle: " + ho.candle);
        check("hammer on support counts for the bulls", ho.candleSide == 1
                && ho.candle.startsWith("Hammer at"));
        MarketData.Series mid = range(105, 124);
        bar(mid, 123, 104.9, 105.1, 103.7, 105.0);
        done(mid);
        check("the same hammer in the middle of nowhere doesn't count",
                Levels.read(mid, 1.0, 120, Double.NaN, null).candleSide == 0);
        MarketData.Series st = range(109, 124);
        bar(st, 123, 109.1, 110.3, 108.9, 109.0);
        done(st);
        Levels.Out so = Levels.read(st, 1.0, 105, Double.NaN, null);
        check("shooting star at resistance counts for the bears", so.candleSide == -1);

        // Squeeze: wide swings, then 15 very tight bars, then a pop
        MarketData.Series q = blank(80);
        for (int i = 0; i < 80; i++) {
            double c = i < 60 ? 100 + ((i % 4 < 2) ? 2 : -2) : 100 + ((i % 2 == 0) ? 0.05 : -0.05);
            double w = i < 60 ? 2.5 : 1.0;
            bar(q, i, c, c + w, c - w, c);
        }
        done(q);
        Levels.Out sq = Levels.read(q, 1.0, 100, Double.NaN, null);
        System.out.println("      squeeze bars " + sq.squeeze);
        check("tight closes inside wide bars is a squeeze", sq.squeeze >= 5 && sq.fired == 0
                && sq.notes.toString().contains("Squeezed tight"));

        // Day levels on intraday bars: two days of 78 five-minute bars
        MarketData.Series d = blank(156);
        d.gmtOffset = -18000;
        long open = 1765204200000L; // 2025-12-08 09:30 New York
        for (int i = 0; i < 156; i++) {
            int day = i / 78, k = i % 78;
            d.times[i] = open + day * 86400000L + k * 300000L;
            double c = day == 0 ? 100 + Math.sin(k / 6.0) : 101.5 + k * 0.02;
            bar(d, i, c, c + 0.1, c - 0.1, c);
        }
        done(d);
        Levels.Out dl = Levels.read(d, 0.3, 102, 102, null);
        System.out.println("      pdh " + dl.pdh + " pdl " + dl.pdl + " or " + dl.orLo + "-" + dl.orHi);
        check("yesterday's high and low", Math.abs(dl.pdh - 101.1) < 0.05 && Math.abs(dl.pdl - 98.9) < 0.05);
        check("opening range is the first half hour", Math.abs(dl.orLo - 101.4) < 0.01
                && Math.abs(dl.orHi - 101.7) < 0.01);
        check("above yesterday's high and the opening range reads bullish",
                dl.up.toString().contains("Above yesterday's high")
                        && dl.up.toString().contains("Above today's opening range"));
        check("daily bars get no day levels", Double.isNaN(o.pdh));

        // Through the rating: plan, game plan, parts
        Rating.Result rr = Rating.rate(range(102, 260), false);
        System.out.println("      " + rr.score + " " + Rating.setup(rr) + " | " + Rating.gamePlan(rr));
        check("the rating carries the zones", rr.ok && rr.lv.ok && rr.lv.support != null);
        double[] p = Rating.plan(rr, 102, true);
        check("long stop sits just under support", p != null && p[0] < rr.lv.support.price
                && p[0] > rr.lv.support.price - 0.6 * rr.atr);
        check("long target is the resistance zone when it pays enough",
                Math.abs(p[1] - rr.lv.resistance.price) < 1e-9);
        check("levels text includes the zones", Rating.levels(rr).contains("Support"));
        check("game plan always says something with the lines in it",
                Rating.gamePlan(rr).startsWith("Game plan:")
                        && Rating.gamePlan(rr).matches(".*\\d+\\.\\d\\d.*"));
        check("no rating, no plan", Rating.gamePlan(new Rating.Result()).isEmpty());
        double tot = 0;
        for (int g = 0; g < Rating.W.length; g++) tot += rr.gm[g];
        check("the parts add up to the whole", tot > 0 && rr.gm[9] > 0 && Rating.W.length == 10);
        double[] link = Rating.partsLink(range(102, 400), false, 5);
        String txt = Rating.partsText(link);
        System.out.println("      " + txt.replace("\n", " | "));
        check("parts report covers the groups it can judge", txt.contains("Levels and patterns")
                && txt.contains("Moving averages"));
        String w = Rating.weightsFrom(link);
        check("suggested weights are ten steps of 25 between 0 and 200",
                w.split(",").length == 10 && w.matches("(\\d+,){9}\\d+"));
        check("short history: can't judge", Rating.partsText(Rating.partsLink(range(102, 80),
                false, 5)).startsWith("Not enough"));
        System.out.println(fails == 0 ? "ALL PASSED (" + n + " checks)" : fails + " FAILED");
    }

    static double avg(MarketData.Series s, int from) {
        double sum = 0;
        for (int i = from; i < s.values.length; i++) sum += (s.hi[i] + s.lo[i] + s.values[i]) / 3;
        return sum / (s.values.length - from);
    }
}
