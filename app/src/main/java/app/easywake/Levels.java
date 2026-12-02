package app.easywake;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Finds support and resistance: prices where the chart has turned around more than once.
 *
 * It marks every swing high and swing low (a bar whose high or low stands out from the
 * three bars on each side), groups the ones that sit close together, and keeps the
 * groups that were touched most. A level under the current price is support, one over it
 * is resistance; that can flip as price moves. No Android in here.
 */
final class Levels {
    /** Which timeframes can lend their levels to the chart, as bits of a saved choice. */
    static final String[] NAMES = {"This chart", "15m", "1h", "Daily", "Weekly"};
    /** The full chart's bar index for each choice (-1 is whatever the chart is showing). */
    static final int[] BARS = {-1, 2, 3, 4, 5};
    static final int[] COLORS = {0xFFC9D1D9, 0xFF38BDF8, 0xFFFBBF24, 0xFFF472B6, 0xFFA78BFA};

    static final class Level {
        double price;
        /** How many swing highs and lows landed here. */
        int touches;
        /** Bar index of the latest touch. */
        int lastTouch;
        String tf = "";
        int color = COLORS[0];
        /** Which choice it came from; a bigger timeframe's label wins when two crowd. */
        int rank;
    }

    private static final int WING = 3;
    private static final int LOOK_BACK = 400;

    private Levels() {}

    /** The strongest levels in a set of bars, at most max of them, lowest price first. */
    static List<Level> find(MarketData.Series s, int max) {
        List<Level> out = new ArrayList<>();
        if (s == null || !s.ok() || s.hi.length != s.values.length) return out;
        double[] hi = s.hi, lo = s.lo, c = s.values;
        int n = c.length;
        if (n < 30) return out;
        int from = Math.max(WING, n - LOOK_BACK);
        double atr = Rating.atr(hi, lo, c);
        double last = c[n - 1];
        // Swings within this distance of each other count as the same level.
        final double near = Math.max(atr * 0.6, Math.abs(last) * 0.0015);
        if (near <= 0) return out;

        List<double[]> swings = new ArrayList<>();
        for (int i = from; i < n - WING; i++) {
            boolean top = true, bottom = true;
            for (int k = 1; k <= WING; k++) {
                if (hi[i] < hi[i - k] || hi[i] < hi[i + k]) top = false;
                if (lo[i] > lo[i - k] || lo[i] > lo[i + k]) bottom = false;
            }
            if (top) swings.add(new double[]{hi[i], i});
            if (bottom) swings.add(new double[]{lo[i], i});
        }
        Collections.sort(swings, new Comparator<double[]>() {
            @Override
            public int compare(double[] a, double[] b) {
                return Double.compare(a[0], b[0]);
            }
        });

        List<Level> groups = new ArrayList<>();
        double sum = 0;
        Level cur = null;
        for (double[] sw : swings) {
            if (cur == null || sw[0] - sum / cur.touches > near) {
                cur = new Level();
                groups.add(cur);
                sum = 0;
            }
            sum += sw[0];
            cur.touches++;
            cur.lastTouch = Math.max(cur.lastTouch, (int) sw[1]);
            cur.price = sum / cur.touches;
        }

        // Keep what was touched at least twice, favoring more touches and recent ones.
        final int recent = n - (n - from) / 3;
        List<Level> strong = new ArrayList<>();
        for (Level l : groups) {
            if (l.touches >= 2) strong.add(l);
        }
        Collections.sort(strong, new Comparator<Level>() {
            @Override
            public int compare(Level a, Level b) {
                int sa = a.touches * 2 + (a.lastTouch >= recent ? 1 : 0);
                int sb = b.touches * 2 + (b.lastTouch >= recent ? 1 : 0);
                if (sa != sb) return Integer.compare(sb, sa);
                return Integer.compare(b.lastTouch, a.lastTouch);
            }
        });
        for (int i = 0; i < strong.size() && i < max; i++) out.add(strong.get(i));
        Collections.sort(out, new Comparator<Level>() {
            @Override
            public int compare(Level a, Level b) {
                return Double.compare(a.price, b.price);
            }
        });
        return out;
    }

    /** Marks a set of levels with the timeframe they came from. */
    static List<Level> tag(List<Level> levels, int choice) {
        for (Level l : levels) {
            l.tf = NAMES[choice];
            l.color = COLORS[choice];
            l.rank = choice;
        }
        return levels;
    }
}
