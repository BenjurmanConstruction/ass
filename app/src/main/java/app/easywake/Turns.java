package app.easywake;

import java.util.Locale;

/**
 * Turn signals from price alone (no volume): a small arrow where a stretched move shows the
 * first sign of giving up. An up arrow needs three things on the same bar: price well below
 * its 20 average (1.5 bar-sizes or more), RSI under 35 and rising, and a close above the
 * bar before's high. A down arrow is the mirror. They fire on the bar itself, not three
 * bars later, and they're rare on purpose. Pure Java (tools/rating-check/TTurns).
 */
final class Turns {
    private Turns() {
    }

    /** +1 (possible bottom), -1 (possible top) or 0 for every bar. */
    static int[] find(MarketData.Series s) {
        if (s == null || !s.ok() || s.hi.length != s.values.length) return new int[0];
        int n = s.values.length;
        int[] out = new int[n];
        if (n < 40) return out;
        double[] c = s.values;
        double[] ma = FullChart.sma(c, 20);
        double[] rsi = Rating.rsiSeries(c);
        double atr = 0;
        int last = 0;
        for (int i = 1; i < n; i++) {
            double tr = Math.max(s.hi[i] - s.lo[i], Math.max(Math.abs(s.hi[i] - c[i - 1]),
                    Math.abs(s.lo[i] - c[i - 1])));
            atr = i <= 14 ? (atr * (i - 1) + tr) / i : (atr * 13 + tr) / 14;
            if (i < 25 || Double.isNaN(ma[i]) || atr <= 0) continue;
            double stretch = (c[i] - ma[i]) / atr;
            // The low (or high) of the move has to be recent: within the last three bars.
            double lo = Math.min(s.lo[i], Math.min(s.lo[i - 1], s.lo[i - 2]));
            double hi = Math.max(s.hi[i], Math.max(s.hi[i - 1], s.hi[i - 2]));
            boolean up = (ma[i] - lo) / atr >= 1.5 && rsi[i - 1] < 35 && rsi[i] > rsi[i - 1]
                    && c[i] > s.hi[i - 1] && stretch < 0;
            boolean down = (hi - ma[i]) / atr >= 1.5 && rsi[i - 1] > 65 && rsi[i] < rsi[i - 1]
                    && c[i] < s.lo[i - 1] && stretch > 0;
            // One arrow per move: nothing the same way within eight bars of the last.
            if (up && !(last > 0 && i - last < 8 && out[last] > 0)) {
                out[i] = 1;
                last = i;
            } else if (down && !(last > 0 && i - last < 8 && out[last] < 0)) {
                out[i] = -1;
                last = i;
            }
        }
        return out;
    }

    /**
     * How the arrows have done on this chart: for each kind, how often price was the right
     * side of the arrow's close ahead bars later, and the average move.
     */
    static String record(MarketData.Series s, int[] sig, int ahead) {
        if (s == null || sig == null || sig.length != s.values.length) return "";
        int n = sig.length, ups = 0, upWin = 0, downs = 0, downWin = 0;
        double upSum = 0, downSum = 0;
        for (int i = 0; i < n - ahead; i++) {
            if (sig[i] == 0) continue;
            double mv = (s.values[i + ahead] / s.values[i] - 1) * 100;
            if (sig[i] > 0) {
                ups++;
                upSum += mv;
                if (mv > 0) upWin++;
            } else {
                downs++;
                downSum += mv;
                if (mv < 0) downWin++;
            }
        }
        StringBuilder sb = new StringBuilder();
        sb.append(ups == 0 ? "No up arrows on the bars loaded.\n" : String.format(Locale.US,
                "Up arrows: %d. Price was higher %d bars later %d times (%.0f%%), average "
                        + "move %+.2f%%.\n", ups, ahead, upWin, 100.0 * upWin / ups, upSum / ups));
        sb.append(downs == 0 ? "No down arrows on the bars loaded.\n" : String.format(Locale.US,
                "Down arrows: %d. Price was lower %d bars later %d times (%.0f%%), average "
                        + "move %+.2f%%.\n", downs, ahead, downWin, 100.0 * downWin / downs,
                downSum / downs));
        if (ups + downs < 8) sb.append("That's too few to trust either way.\n");
        return sb.toString();
    }
}
