package app.easywake;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * The parts of a chart a trader marks up by hand, worked out automatically so the setup
 * rating can read them: support and resistance zones, trendlines, anchored VWAP, the day
 * trader's levels, candlestick patterns (only where they sit on a level) and the squeeze.
 * Nothing here is drawn: it feeds the score, the reasons and the game plan.
 * Pure Java (tools/rating-check/TLevels).
 */
final class Levels {
    /** A price that has turned the chart more than once. */
    static final class Zone {
        double price;
        int touches, heavy, lastBar;

        int strength() {
            return touches + heavy;
        }
    }

    static final class Out {
        boolean ok;
        /** Points for (+) or against (-) the bulls, out of max. */
        double pts, max;
        final List<Zone> zones = new ArrayList<>();
        /** The nearest zone under and over the price, or null. */
        Zone support, resistance;
        /** Where the rising / falling trendline sits now (NaN if there isn't one). */
        double upLine = Double.NaN, downLine = Double.NaN;
        boolean brokeUpLine, brokeDownLine;
        /** VWAP anchored at the low and at the high of the last 120 bars. */
        double avwapLow = Double.NaN, avwapHigh = Double.NaN;
        /** Yesterday's high, low, close and today's opening range (intraday charts only). */
        double pdh = Double.NaN, pdl = Double.NaN, pdc = Double.NaN, orHi = Double.NaN,
                orLo = Double.NaN;
        /** The candlestick pattern on the last bar ("" if none), and which way it points. */
        String candle = "";
        int candleSide;
        /** How many bars the range has been squeezed tight (0 if not), and a fresh release. */
        int squeeze, fired;
        final List<String> up = new ArrayList<>();
        final List<String> down = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
    }

    private Levels() {
    }

    private static String px(double v) {
        return FullChart.price(v);
    }

    private static void add(Out o, double pts, double max) {
        o.pts += pts;
        o.max += max;
    }

    /** rel: each bar's volume against normal from VolRead (may be null). vwap: NaN if none. */
    static Out read(MarketData.Series s, double atr, double m20, double vwap, double[] rel) {
        try {
            return read0(s, atr, m20, vwap, rel);
        } catch (Throwable t) {
            return new Out();
        }
    }

    private static Out read0(MarketData.Series s, double atr, double m20, double vwap,
                             double[] rel) {
        Out o = new Out();
        if (s == null || !s.ok() || s.hi.length != s.values.length || atr <= 0) return o;
        int n = s.values.length;
        if (n < 40) return o;
        double last = s.values[n - 1];
        zones(s, atr, rel, o);
        trendlines(s, atr, o);
        anchored(s, o);
        if (VolRead.intraday(s)) dayLevels(s, o);
        candle(s, atr, m20, vwap, o);
        squeeze(s, o);

        // Room: buying just over support with space up to resistance is the good side of
        // the trade; pressing into resistance with support far below is the bad side.
        if (o.support != null || o.resistance != null) {
            double roomUp = o.resistance == null ? 4 : Math.min(4, (o.resistance.price - last) / atr);
            double roomDown = o.support == null ? 4 : Math.min(4, (last - o.support.price) / atr);
            double lean = Math.max(-1, Math.min(1, (roomUp - roomDown) / 3));
            add(o, lean * 8, 8);
            if (o.support != null && roomDown <= 1 && roomUp >= 2) {
                o.up.add(String.format(Locale.US, "Sitting just over support at %s (%d "
                        + "touches%s) with room up to %s", px(o.support.price),
                        o.support.touches, o.support.heavy > 0 ? ", heavy volume there" : "",
                        o.resistance == null ? "open air" : px(o.resistance.price)));
            } else if (o.resistance != null && roomUp <= 0.7 && roomDown >= 1.5) {
                o.down.add(String.format(Locale.US, "Pressing into resistance at %s (%d "
                        + "touches%s) with support a long way down at %s",
                        px(o.resistance.price), o.resistance.touches,
                        o.resistance.heavy > 0 ? ", heavy volume there" : "",
                        o.support == null ? "nothing nearby" : px(o.support.price)));
            }
        }
        if (!Double.isNaN(o.upLine)) {
            if (o.brokeUpLine) {
                add(o, -8, 8);
                o.down.add("Broke below its rising trendline (" + px(o.upLine) + ")");
            } else {
                add(o, 5, 8);
                if (last - o.upLine <= atr) {
                    o.up.add("Holding its rising trendline at " + px(o.upLine));
                }
            }
        }
        if (!Double.isNaN(o.downLine)) {
            if (o.brokeDownLine) {
                add(o, 8, 8);
                o.up.add("Broke above its falling trendline (" + px(o.downLine) + ")");
            } else {
                add(o, -5, 8);
                if (o.downLine - last <= atr) {
                    o.down.add("Capped by its falling trendline at " + px(o.downLine));
                }
            }
        }
        if (!Double.isNaN(o.avwapLow)) {
            add(o, last > o.avwapLow ? 3 : -3, 3);
            if (last < o.avwapLow) {
                o.down.add("Under the average price paid since its recent low ("
                        + px(o.avwapLow) + "): buyers of the bounce are losing");
            }
        }
        if (!Double.isNaN(o.avwapHigh)) {
            add(o, last > o.avwapHigh ? 3 : -3, 3);
            if (last > o.avwapHigh) {
                o.up.add("Over the average price paid since its recent high ("
                        + px(o.avwapHigh) + "): sellers from the top are losing");
            }
        }
        if (!Double.isNaN(o.pdh)) {
            if (last > o.pdh) {
                add(o, 6, 6);
                o.up.add("Above yesterday's high (" + px(o.pdh) + ")");
            } else if (last < o.pdl) {
                add(o, -6, 6);
                o.down.add("Below yesterday's low (" + px(o.pdl) + ")");
            } else {
                add(o, 0, 6);
                o.notes.add("Inside yesterday's range (" + px(o.pdl) + " to " + px(o.pdh)
                        + ")");
            }
        }
        if (!Double.isNaN(o.orHi)) {
            if (last > o.orHi) {
                add(o, 3, 3);
                o.up.add("Above today's opening range (" + px(o.orHi) + ")");
            } else if (last < o.orLo) {
                add(o, -3, 3);
                o.down.add("Below today's opening range (" + px(o.orLo) + ")");
            } else {
                add(o, 0, 3);
            }
        }
        if (o.candleSide != 0) {
            add(o, o.candleSide * 6, 6);
            (o.candleSide > 0 ? o.up : o.down).add(o.candle);
        } else if (!o.candle.isEmpty()) {
            o.notes.add(o.candle);
        }
        if (o.fired != 0) {
            add(o, o.fired * 6, 6);
            (o.fired > 0 ? o.up : o.down).add("A tight squeeze just released to the "
                    + (o.fired > 0 ? "upside" : "downside"));
        } else if (o.squeeze >= 5) {
            o.notes.add("Squeezed tight for " + o.squeeze + " bars: a big move usually "
                    + "follows, direction not yet shown");
        }
        o.ok = true;
        return o;
    }

    // ------------------------------------------------------------------ zones

    private static void zones(MarketData.Series s, double atr, double[] rel, Out o) {
        int n = s.values.length, from = Math.max(3, n - 220);
        List<double[]> piv = new ArrayList<>();
        for (int i = from; i < n - 3; i++) {
            boolean top = true, bottom = true;
            for (int k = 1; k <= 3; k++) {
                if (s.hi[i] <= s.hi[i - k] || s.hi[i] < s.hi[i + k]) top = false;
                if (s.lo[i] >= s.lo[i - k] || s.lo[i] > s.lo[i + k]) bottom = false;
            }
            double rv = 1;
            if (rel != null) {
                for (int k = Math.max(0, i - 1); k <= Math.min(rel.length - 1, i + 1); k++) {
                    if (!Double.isNaN(rel[k])) rv = Math.max(rv, rel[k]);
                }
            }
            if (top) piv.add(new double[]{s.hi[i], i, rv});
            if (bottom) piv.add(new double[]{s.lo[i], i, rv});
        }
        Collections.sort(piv, new Comparator<double[]>() {
            @Override
            public int compare(double[] a, double[] b) {
                return Double.compare(a[0], b[0]);
            }
        });
        // Group turns that sit close together: keep merging the two neighbouring groups
        // whose averages are nearest, until none are within 0.6 of a bar-size. (Merging
        // closest-first, rather than sweeping up from the bottom, treats highs and lows alike.)
        double tol = 0.6 * atr;
        List<double[]> sums = new ArrayList<>();
        for (double[] p : piv) {
            Zone z = new Zone();
            z.price = p[0];
            z.touches = 1;
            z.heavy = p[2] >= VolRead.HIGH ? 1 : 0;
            z.lastBar = (int) p[1];
            o.zones.add(z);
            sums.add(new double[]{p[0]});
        }
        while (o.zones.size() > 1) {
            int best = -1;
            double gap = tol;
            for (int i = 0; i + 1 < o.zones.size(); i++) {
                double g = o.zones.get(i + 1).price - o.zones.get(i).price;
                if (g <= gap) {
                    gap = g;
                    best = i;
                }
            }
            if (best < 0) break;
            Zone a = o.zones.get(best), c = o.zones.remove(best + 1);
            double sum = sums.get(best)[0] + sums.remove(best + 1)[0];
            sums.get(best)[0] = sum;
            a.touches += c.touches;
            a.heavy += c.heavy;
            a.lastBar = Math.max(a.lastBar, c.lastBar);
            a.price = sum / a.touches;
        }
        double last = s.values[n - 1];
        for (Zone c : o.zones) {
            if (c.touches < 2 && c.heavy == 0) continue;
            if (c.price < last - 0.1 * atr) {
                if (o.support == null || c.price > o.support.price) o.support = c;
            } else if (c.price > last + 0.1 * atr) {
                if (o.resistance == null || c.price < o.resistance.price) o.resistance = c;
            }
        }
    }

    // ------------------------------------------------------------------ trendlines

    private static void trendlines(MarketData.Series s, double atr, Out o) {
        int n = s.values.length, from = Math.max(3, n - 120);
        List<int[]> lows = new ArrayList<>(), highs = new ArrayList<>();
        for (int i = from; i < n - 3; i++) {
            boolean top = true, bottom = true;
            for (int k = 1; k <= 3; k++) {
                if (s.hi[i] <= s.hi[i - k] || s.hi[i] < s.hi[i + k]) top = false;
                if (s.lo[i] >= s.lo[i - k] || s.lo[i] > s.lo[i + k]) bottom = false;
            }
            if (top) highs.add(new int[]{i});
            if (bottom) lows.add(new int[]{i});
        }
        double last = s.values[n - 1];
        if (lows.size() >= 2) {
            int a = lows.get(lows.size() - 2)[0], b = lows.get(lows.size() - 1)[0];
            if (b - a >= 5 && s.lo[b] > s.lo[a]) {
                double slope = (s.lo[b] - s.lo[a]) / (b - a);
                boolean held = true;
                for (int i = a; i < n - 1 && held; i++) {
                    if (s.values[i] < s.lo[a] + slope * (i - a) - 0.3 * atr) held = false;
                }
                if (held) {
                    o.upLine = s.lo[a] + slope * (n - 1 - a);
                    o.brokeUpLine = last < o.upLine - 0.25 * atr;
                }
            }
        }
        if (highs.size() >= 2) {
            int a = highs.get(highs.size() - 2)[0], b = highs.get(highs.size() - 1)[0];
            if (b - a >= 5 && s.hi[b] < s.hi[a]) {
                double slope = (s.hi[b] - s.hi[a]) / (b - a);
                boolean held = true;
                for (int i = a; i < n - 1 && held; i++) {
                    if (s.values[i] > s.hi[a] + slope * (i - a) + 0.3 * atr) held = false;
                }
                if (held) {
                    o.downLine = s.hi[a] + slope * (n - 1 - a);
                    o.brokeDownLine = last > o.downLine + 0.25 * atr;
                }
            }
        }
    }

    // ------------------------------------------------------------------ anchored VWAP

    /** The volume-weighted average price from bar from to the end (NaN without volume). */
    static double avwap(MarketData.Series s, int from) {
        double pv = 0, vol = 0;
        for (int i = from; i < s.values.length; i++) {
            double v = i < s.volume.length ? s.volume[i] : 0;
            pv += (s.hi[i] + s.lo[i] + s.values[i]) / 3 * v;
            vol += v;
        }
        return vol > 0 ? pv / vol : Double.NaN;
    }

    private static void anchored(MarketData.Series s, Out o) {
        int n = s.values.length, from = Math.max(0, n - 120), lo = from, hi = from;
        for (int i = from; i < n; i++) {
            if (s.lo[i] < s.lo[lo]) lo = i;
            if (s.hi[i] > s.hi[hi]) hi = i;
        }
        if (n - lo > 5) o.avwapLow = avwap(s, lo);
        if (n - hi > 5) o.avwapHigh = avwap(s, hi);
    }

    // ------------------------------------------------------------------ day levels

    private static void dayLevels(MarketData.Series s, Out o) {
        int n = s.values.length;
        long day = Math.floorDiv(s.times[n - 1] / 1000 + s.gmtOffset, 86400L);
        int first = n - 1;
        while (first > 0 && Math.floorDiv(s.times[first - 1] / 1000 + s.gmtOffset, 86400L) == day) {
            first--;
        }
        if (first == 0) return;
        long prev = Math.floorDiv(s.times[first - 1] / 1000 + s.gmtOffset, 86400L);
        o.pdc = s.values[first - 1];
        o.pdh = -Double.MAX_VALUE;
        o.pdl = Double.MAX_VALUE;
        for (int i = first - 1; i >= 0
                && Math.floorDiv(s.times[i] / 1000 + s.gmtOffset, 86400L) == prev; i--) {
            o.pdh = Math.max(o.pdh, s.hi[i]);
            o.pdl = Math.min(o.pdl, s.lo[i]);
        }
        // The opening range is the first half hour, once it's complete.
        long open = s.times[first], end = open + 30 * 60000L;
        if (s.times[n - 1] >= end) {
            o.orHi = -Double.MAX_VALUE;
            o.orLo = Double.MAX_VALUE;
            for (int i = first; i < n && s.times[i] < end; i++) {
                o.orHi = Math.max(o.orHi, s.hi[i]);
                o.orLo = Math.min(o.orLo, s.lo[i]);
            }
        }
    }

    // ------------------------------------------------------------------ candles

    /** Names the level within half a bar-size of price p, or null. */
    private static String levelAt(double p, double atr, double m20, double vwap, Zone zone,
                                  double line, double dayLevel, String dayName) {
        double tol = 0.5 * atr;
        if (zone != null && Math.abs(p - zone.price) <= tol) {
            return "at " + px(zone.price) + " (" + zone.touches + " touches)";
        }
        if (!Double.isNaN(dayLevel) && Math.abs(p - dayLevel) <= tol) {
            return "at " + dayName + " (" + px(dayLevel) + ")";
        }
        if (!Double.isNaN(vwap) && Math.abs(p - vwap) <= tol) return "at VWAP (" + px(vwap) + ")";
        if (!Double.isNaN(line) && Math.abs(p - line) <= tol) {
            return "on its trendline (" + px(line) + ")";
        }
        if (!Double.isNaN(m20) && Math.abs(p - m20) <= tol) {
            return "at the 20 average (" + px(m20) + ")";
        }
        return null;
    }

    private static void candle(MarketData.Series s, double atr, double m20, double vwap,
                               Out o) {
        int n = s.values.length, i = n - 1;
        double op = s.open[i], c = s.values[i], h = s.hi[i], l = s.lo[i];
        double pop = s.open[i - 1], pc = s.values[i - 1];
        double body = Math.abs(c - op), range = h - l;
        if (range <= 0) return;
        double upWick = h - Math.max(op, c), lowWick = Math.min(op, c) - l;
        String bull = null, bear = null;
        if (range >= 0.6 * atr && lowWick >= 2 * body && upWick <= 0.3 * range) bull = "Hammer";
        if (range >= 0.6 * atr && upWick >= 2 * body && lowWick <= 0.3 * range) {
            bear = "Shooting star";
        }
        // An engulfing bar outranks a wick pattern pointing the other way.
        if (pc < pop && c > op && c >= pop && op <= pc && body > Math.abs(pc - pop)) {
            bull = "Bullish engulfing bar";
            bear = null;
        }
        if (pc > pop && c < op && c <= pop && op >= pc && body > Math.abs(pc - pop)) {
            bear = "Bearish engulfing bar";
            bull = null;
        }
        // A zone the bar dipped into counts whether price closed above or below it.
        Zone under = o.support, over = o.resistance;
        for (Zone z : o.zones) {
            if (z.touches < 2 && z.heavy == 0) continue;
            if (Math.abs(l - z.price) <= 0.5 * atr) under = z;
            if (Math.abs(h - z.price) <= 0.5 * atr) over = z;
        }
        if (bull != null) {
            String at = levelAt(l, atr, m20, vwap, under, o.upLine, o.pdl, "yesterday's low");
            if (at != null) {
                o.candle = bull + " " + at + ": buyers stepped in right where they should";
                o.candleSide = 1;
                return;
            }
        }
        if (bear != null) {
            String at = levelAt(h, atr, m20, vwap, over, o.downLine, o.pdh, "yesterday's high");
            if (at != null) {
                o.candle = bear + " " + at + ": sellers stepped in right where they should";
                o.candleSide = -1;
                return;
            }
        }
        if (h <= s.hi[i - 1] && l >= s.lo[i - 1]) {
            o.candle = "Inside bar: the last bar stayed within the one before, coiling";
        }
    }

    // ------------------------------------------------------------------ squeeze

    /**
     * The squeeze: Bollinger Bands (20 bars, 2 deviations) sitting inside Keltner channels
     * (20 bars, 1.5 average ranges) means the range has gone unusually tight. Counts how many
     * bars it has been on; if it ended within the last three bars, says which way price left.
     */
    private static void squeeze(MarketData.Series s, Out o) {
        int n = s.values.length;
        if (n < 45) return;
        double[] c = s.values;
        boolean[] on = new boolean[n];
        double[] mid = new double[n];
        for (int i = n - 25; i < n; i++) {
            double sum = 0, tr = 0;
            for (int k = i - 19; k <= i; k++) {
                sum += c[k];
                tr += Math.max(s.hi[k] - s.lo[k], Math.max(Math.abs(s.hi[k] - c[k - 1]),
                        Math.abs(s.lo[k] - c[k - 1])));
            }
            double m = sum / 20, var = 0;
            for (int k = i - 19; k <= i; k++) var += (c[k] - m) * (c[k] - m);
            double sd = Math.sqrt(var / 20);
            mid[i] = m;
            on[i] = 2 * sd < 1.5 * (tr / 20);
        }
        if (on[n - 1]) {
            for (int i = n - 1; i >= n - 25 && on[i]; i--) o.squeeze++;
            return;
        }
        // Ended recently after lasting a while?
        for (int back = 1; back <= 3; back++) {
            int end = n - 1 - back;
            if (!on[end]) continue;
            int len = 0;
            for (int i = end; i >= n - 25 && on[i]; i--) len++;
            if (len >= 5) o.fired = c[n - 1] > mid[n - 1] ? 1 : -1;
            return;
        }
    }

    // ------------------------------------------------------------------ words

    /** Support and resistance in one line, or "". */
    static String line(Out o) {
        if (o == null || !o.ok) return "";
        StringBuilder sb = new StringBuilder();
        if (o.support != null) {
            sb.append("Support ").append(px(o.support.price)).append(" (")
                    .append(o.support.touches).append(" touches)");
        }
        if (o.resistance != null) {
            sb.append(sb.length() > 0 ? "  ·  " : "").append("Resistance ")
                    .append(px(o.resistance.price)).append(" (").append(o.resistance.touches)
                    .append(" touches)");
        }
        return sb.toString();
    }
}
