package app.easywake;

/** The sums behind the heat map: changes, colours and the summary. Pure Java. */
final class Heat {
    static final int DAY = 0, WEEK = 1, MONTH = 2;
    static final String[] PERIOD = {"Today", "5 days", "1 month"};
    /** The move, in percent, that gets the full colour for each period. */
    static final double[] FULL = {3, 8, 15};

    private Heat() {
    }

    /** Percent change of the newest close over the period (NaN if there aren't enough). */
    static double change(double[] c, int period) {
        int back = period == DAY ? 1 : period == WEEK ? 5 : 21;
        if (c == null || c.length < 2) return Double.NaN;
        int from = Math.max(0, c.length - 1 - back);
        return c[from] > 0 ? (c[c.length - 1] / c[from] - 1) * 100 : Double.NaN;
    }

    /** Dark grey at no change, through to full green or red at the period's full move. */
    static int color(double pct, int period) {
        if (Double.isNaN(pct)) return 0xFF21262D;
        double t = Math.max(-1, Math.min(1, pct / FULL[period]));
        double k = Math.pow(Math.abs(t), 0.7);
        int[] base = {0x2D, 0x33, 0x3B};
        int[] to = t >= 0 ? new int[]{0x1F, 0xB3, 0x5A} : new int[]{0xE0, 0x3B, 0x3B};
        int r = (int) Math.round(base[0] + (to[0] - base[0]) * k);
        int g = (int) Math.round(base[1] + (to[1] - base[1]) * k);
        int b = (int) Math.round(base[2] + (to[2] - base[2]) * k);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** {up, down, flat, loaded} over all tickers for a period. */
    static int[] count(double[][] closes, int period) {
        int[] out = new int[4];
        if (closes == null) return out;
        for (double[] c : closes) {
            double ch = change(c, period);
            if (Double.isNaN(ch)) continue;
            out[3]++;
            if (ch > 0.005) out[0]++;
            else if (ch < -0.005) out[1]++;
            else out[2]++;
        }
        return out;
    }

    /** Each sector's average change for a period (NaN where nothing loaded). */
    static double[] sectors(double[][] closes, int period) {
        double[] sum = new double[Sp500.SECTOR.length];
        int[] n = new int[sum.length];
        if (closes != null) {
            for (int i = 0; i < closes.length && i < Sp500.SECTOR_OF.length; i++) {
                double ch = change(closes[i], period);
                if (Double.isNaN(ch)) continue;
                sum[Sp500.SECTOR_OF[i]] += ch;
                n[Sp500.SECTOR_OF[i]]++;
            }
        }
        for (int i = 0; i < sum.length; i++) sum[i] = n[i] == 0 ? Double.NaN : sum[i] / n[i];
        return sum;
    }
}
