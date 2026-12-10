package app.easywake;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Stop losses and targets on Paper trading positions: one optional pair per ticker, the rule
 * for when one fills, and the sums behind the order ticket. Pure Java so it can be checked
 * off the phone (tools/paper-check).
 */
final class Guards {
    static final class Guard {
        double stop = Double.NaN, target = Double.NaN;
        /** When it was set (epoch ms): only prices after this can fill it. */
        long since;

        boolean empty() {
            return Double.isNaN(stop) && Double.isNaN(target);
        }
    }

    static final class Fill {
        double price;
        boolean stop;
    }

    private Guards() {
    }

    static Map<String, Guard> parse(String raw) {
        Map<String, Guard> out = new LinkedHashMap<>();
        if (raw == null) return out;
        for (String line : raw.split("\n")) {
            String[] f = line.split("\t");
            if (f.length < 4) continue;
            try {
                Guard g = new Guard();
                g.stop = Double.parseDouble(f[1]);
                g.target = Double.parseDouble(f[2]);
                g.since = Long.parseLong(f[3]);
                if (!g.empty()) out.put(f[0], g);
            } catch (Exception e) {
                // A damaged line: skip it.
            }
        }
        return out;
    }

    static String format(Map<String, Guard> all) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Guard> e : all.entrySet()) {
            Guard g = e.getValue();
            if (g.empty()) continue;
            sb.append(e.getKey()).append('\t').append(g.stop).append('\t').append(g.target)
                    .append('\t').append(g.since).append('\n');
        }
        return sb.toString();
    }

    /** Why a stop or target can't be used at this price, or null when it's fine. */
    static String problem(double stop, double target, double price) {
        if (!Double.isNaN(stop) && (stop <= 0 || stop >= price)) {
            return "The stop loss has to be below the price";
        }
        if (!Double.isNaN(target) && target <= price) {
            return "The target has to be above the price";
        }
        return null;
    }

    /**
     * Whether the guard has been hit by the bars that started after it was set, or by the
     * newest price. A bar that opens beyond the level fills at its open (a gap); a bar that
     * touches both fills the stop, the cautious reading. Null when nothing is hit. open, hi
     * and lo may be empty (a line chart): then closes alone are used.
     */
    static Fill check(Guard g, long[] times, double[] open, double[] hi, double[] lo,
                      double[] close, double last) {
        if (g == null || g.empty() || times == null || close == null) return null;
        boolean bars = open != null && hi != null && lo != null && open.length == close.length
                && hi.length == close.length && lo.length == close.length;
        int n = Math.min(times.length, close.length);
        for (int i = 0; i < n; i++) {
            if (times[i] <= g.since || Double.isNaN(close[i])) continue;
            double o = bars && !Double.isNaN(open[i]) ? open[i] : close[i];
            double h = bars && !Double.isNaN(hi[i]) ? hi[i] : close[i];
            double l = bars && !Double.isNaN(lo[i]) ? lo[i] : close[i];
            Fill f = touch(g, o, h, l);
            if (f != null) return f;
        }
        if (!Double.isNaN(last)) return touch(g, last, last, last);
        return null;
    }

    private static Fill touch(Guard g, double o, double h, double l) {
        if (!Double.isNaN(g.stop) && l <= g.stop) {
            Fill f = new Fill();
            f.stop = true;
            f.price = Math.min(o, g.stop);
            return f;
        }
        if (!Double.isNaN(g.target) && h >= g.target) {
            Fill f = new Fill();
            f.price = Math.max(o, g.target);
            return f;
        }
        return null;
    }

    /**
     * How many shares a ticket means: the share count if one was typed, otherwise the dollar
     * total turned into shares (whole shares when it buys at least one, else a fraction to
     * three places). 0 when neither was filled in.
     */
    static double shares(double typedShares, double dollars, double price) {
        if (typedShares > 0) return typedShares;
        if (dollars > 0 && price > 0) {
            double q = dollars / price;
            return q >= 1 ? Math.floor(q + 1e-9) : Math.floor(q * 1000 + 1e-9) / 1000.0;
        }
        return 0;
    }
}
