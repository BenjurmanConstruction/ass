package app.easywake;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads one chart the way a trader would glance at it and boils it down to a score from
 * -100 (everything points down) to +100 (everything points up), with the reasons.
 *
 * It looks at trend (price against the 9, 20, 50 and 200 bar averages, how they stack, and
 * which way the 20 is heading), trend strength (ADX and the directional lines), structure
 * (higher highs and lows, or lower), breakouts from the last 20 bars, momentum (RSI and
 * MACD), where price sits against VWAP on intraday charts, and whether volume is backing
 * the latest move.
 *
 * Timeframes are read from the top down: weekly first, then daily, 4 hour, 1 hour, and on
 * down to the one you choose to trade on. The bigger ones set the bias; yours is the
 * trigger. It describes the chart as it stands; it
 * does not predict anything. No Android in here, so it can be checked off the phone
 * (tools/rating-check).
 */
final class Rating {
    /** The timeframes rated on the full chart, and what to ask the data source for. */
    static final String[] TF = {"W", "D", "4h", "1h", "30m", "15m", "5m", "2m", "1m"};
    static final String[] TF_NAME = {"Weekly", "Daily", "4 hour", "1 hour", "30 minute",
            "15 minute", "5 minute", "2 minute", "1 minute"};
    static final String[] TF_INTERVAL = {"1wk", "1d", "60m", "60m", "30m", "15m", "5m", "2m",
            "1m"};
    static final String[] TF_RANGE = {"5y", "2y", "1y", "1y", "1mo", "1mo", "5d", "5d", "5d"};
    /** The 4 hour bars are built from the 1 hour ones. */
    static final int TF_4H = 2;
    /** The timeframe the rating scales down to unless you pick another: 30 minute. */
    static final int DEFAULT_TF = 4;

    /** VWAP restarts every day, so it only means something on bars of an hour or less. */
    static boolean vwapOk(int tf) {
        return tf >= 3;
    }

    /** Which rating timeframe a chart button ("5m", "1h", "D"...) is, or -1 (monthly). */
    static int tfOf(String barLabel) {
        for (int i = 0; i < TF.length; i++) if (TF[i].equals(barLabel)) return i;
        return -1;
    }

    /** The same bars with pre-market, after-hours and overnight ones taken out. */
    static MarketData.Series regularOnly(MarketData.Series a) {
        if (a == null || !a.ok() || a.hi.length != a.values.length || a.sesStart < 0) return a;
        int n = a.values.length, m = 0;
        boolean[] keep = new boolean[n];
        for (int i = 0; i < n; i++) {
            keep[i] = FullChart.inSession(a, a.times[i]);
            if (keep[i]) m++;
        }
        if (m == n) return a;
        MarketData.Series s = new MarketData.Series();
        s.values = new double[m];
        s.open = new double[m];
        s.hi = new double[m];
        s.lo = new double[m];
        s.volume = new double[m];
        s.times = new long[m];
        int k = 0;
        for (int i = 0; i < n; i++) {
            if (!keep[i]) continue;
            s.values[k] = a.values[i];
            s.open[k] = a.open[i];
            s.hi[k] = a.hi[i];
            s.lo[k] = a.lo[i];
            s.volume[k] = a.volume[i];
            s.times[k++] = a.times[i];
        }
        s.last = m > 0 ? s.values[m - 1] : a.last;
        s.prev = a.prev;
        s.live = a.live;
        s.gmtOffset = a.gmtOffset;
        s.sesStart = a.sesStart;
        s.sesEnd = a.sesEnd;
        return s;
    }

    /** Joins hourly bars four at a time within each trading day (9:30-1:30, 1:30-4:00). */
    static MarketData.Series fourHour(MarketData.Series h) {
        if (h == null || !h.ok() || h.hi.length != h.values.length) return h;
        int n = h.values.length;
        double[] o = new double[n], hi = new double[n], lo = new double[n], c = new double[n],
                v = new double[n];
        long[] t = new long[n];
        int k = -1, inBar = 0;
        long day = Long.MIN_VALUE;
        for (int i = 0; i < n; i++) {
            long d = FullChart.day(h, h.times[i]);
            if (d != day || inBar == 4) {
                k++;
                inBar = 0;
                day = d;
                o[k] = h.open[i];
                hi[k] = h.hi[i];
                lo[k] = h.lo[i];
                t[k] = h.times[i];
                v[k] = 0;
            }
            hi[k] = Math.max(hi[k], h.hi[i]);
            lo[k] = Math.min(lo[k], h.lo[i]);
            c[k] = h.values[i];
            v[k] += h.volume[i];
            inBar++;
        }
        int m = k + 1;
        MarketData.Series s = new MarketData.Series();
        s.open = java.util.Arrays.copyOf(o, m);
        s.hi = java.util.Arrays.copyOf(hi, m);
        s.lo = java.util.Arrays.copyOf(lo, m);
        s.values = java.util.Arrays.copyOf(c, m);
        s.volume = java.util.Arrays.copyOf(v, m);
        s.times = java.util.Arrays.copyOf(t, m);
        s.last = h.last;
        s.prev = h.prev;
        s.live = h.live;
        s.gmtOffset = h.gmtOffset;
        s.sesStart = h.sesStart;
        s.sesEnd = h.sesEnd;
        return s;
    }

    /** ADX 14 and the two directional lines for the last bar: {adx, +DI, -DI}, or null. */
    static double[] adx(double[] hi, double[] lo, double[] c) {
        int n = c.length;
        if (n < 40) return null;
        double tr = 0, plus = 0, minus = 0, adx = 0, dxSum = 0;
        double pdi = 0, mdi = 0;
        for (int i = 1; i < n; i++) {
            double up = hi[i] - hi[i - 1], dn = lo[i - 1] - lo[i];
            double p = up > dn && up > 0 ? up : 0, m = dn > up && dn > 0 ? dn : 0;
            double t = Math.max(hi[i] - lo[i],
                    Math.max(Math.abs(hi[i] - c[i - 1]), Math.abs(lo[i] - c[i - 1])));
            if (i <= 14) {
                tr += t;
                plus += p;
                minus += m;
                if (i < 14) continue;
            } else {
                tr = tr - tr / 14 + t;
                plus = plus - plus / 14 + p;
                minus = minus - minus / 14 + m;
            }
            pdi = tr == 0 ? 0 : 100 * plus / tr;
            mdi = tr == 0 ? 0 : 100 * minus / tr;
            double dx = pdi + mdi == 0 ? 0 : 100 * Math.abs(pdi - mdi) / (pdi + mdi);
            if (i < 28) {
                dxSum += dx;
                adx = dxSum / (i - 13);
            } else {
                adx = (adx * 13 + dx) / 14;
            }
        }
        return new double[]{adx, pdi, mdi};
    }

    /**
     * The last two swing highs and swing lows (a bar higher, or lower, than the three bars on
     * each side), looking back 80 bars: {high before, last high, low before, last low}, or null.
     */
    static double[] swings(double[] hi, double[] lo) {
        int n = hi.length;
        double h1 = Double.NaN, h0 = Double.NaN, l1 = Double.NaN, l0 = Double.NaN;
        for (int i = n - 4; i >= Math.max(3, n - 80); i--) {
            boolean top = true, bottom = true;
            for (int k = 1; k <= 3; k++) {
                if (hi[i] <= hi[i - k] || hi[i] < hi[i + k]) top = false;
                if (lo[i] >= lo[i - k] || lo[i] > lo[i + k]) bottom = false;
            }
            if (top) {
                if (Double.isNaN(h1)) h1 = hi[i];
                else if (Double.isNaN(h0)) h0 = hi[i];
            }
            if (bottom) {
                if (Double.isNaN(l1)) l1 = lo[i];
                else if (Double.isNaN(l0)) l0 = lo[i];
            }
            if (!Double.isNaN(h0) && !Double.isNaN(l0)) break;
        }
        if (Double.isNaN(h0) || Double.isNaN(l0)) return null;
        return new double[]{h0, h1, l0, l1};
    }

    static final class Result {
        boolean ok;
        int score;
        /** Why there is no score, when ok is false. */
        String why = "";
        final List<String> up = new ArrayList<>();
        final List<String> down = new ArrayList<>();
        /** Things worth knowing that don't move the score, like a stretched RSI. */
        final List<String> notes = new ArrayList<>();
        /** The high and low of the last 20 bars (this bar included). */
        double hi20 = Double.NaN, lo20 = Double.NaN;
        /** The most recent swing high and swing low, NaN if none were found. */
        double swingHi = Double.NaN, swingLo = Double.NaN;
        /** Pieces the setup name and the trade plan are built from. */
        double atr, m20, m50, adx = Double.NaN, rsi = Double.NaN, stretch, relVol = Double.NaN;
        /** Percent ahead of (or behind) the market over the last 20 bars, NaN if not compared. */
        double rs = Double.NaN;
        /** +1 the averages are stacked up and price is over them, -1 the reverse, 0 neither. */
        int trend;
        boolean brokeUp, brokeDown, macdRising;
        double last;
        /** Support, resistance, trendlines and the rest (never null once rated). */
        Levels.Out lv = new Levels.Out();
        /** Each part's points and the most it could have had, by weight group. */
        final double[] gs = new double[W.length], gm = new double[W.length];
        double tS, tP;
    }

    /** "High 655.20 · Low 643.10 (last 20 bars)", then the last swings when there are any. */
    static String levels(Result r) {
        if (r == null || !r.ok || Double.isNaN(r.hi20)) return "";
        String s = "High " + FullChart.price(r.hi20) + "  \u00b7  Low " + FullChart.price(r.lo20)
                + "  (last 20 bars)";
        if (!Double.isNaN(r.swingHi) && !Double.isNaN(r.swingLo)) {
            s += "\nLast swing high " + FullChart.price(r.swingHi) + "  \u00b7  swing low "
                    + FullChart.price(r.swingLo);
        }
        String zones = Levels.line(r.lv);
        if (!zones.isEmpty()) s += "\n" + zones;
        return s;
    }

    private Rating() {}

    static String label(int score) {
        if (score >= 60) return "Strong bullish";
        if (score >= 25) return "Bullish";
        if (score > -25) return "Neutral";
        if (score > -60) return "Bearish";
        return "Strong bearish";
    }

    static String signed(int score) {
        return (score > 0 ? "+" : score < 0 ? "−" : "") + Math.abs(score);
    }

    private static double clamp(double v) {
        return v < -1 ? -1 : (v > 1 ? 1 : v);
    }

    static double[] ema(double[] v, int n) {
        double[] out = new double[v.length];
        double k = 2.0 / (n + 1);
        for (int i = 0; i < v.length; i++) {
            out[i] = i == 0 ? v[0] : v[i] * k + out[i - 1] * (1 - k);
        }
        return out;
    }

    /** RSI 14 with Wilder's smoothing, for the last bar. */
    static double rsi(double[] c) {
        int n = c.length;
        if (n < 16) return Double.NaN;
        double gain = 0, loss = 0;
        for (int i = 1; i <= 14; i++) {
            double ch = c[i] - c[i - 1];
            if (ch > 0) gain += ch;
            else loss -= ch;
        }
        gain /= 14;
        loss /= 14;
        for (int i = 15; i < n; i++) {
            double ch = c[i] - c[i - 1];
            gain = (gain * 13 + Math.max(0, ch)) / 14;
            loss = (loss * 13 + Math.max(0, -ch)) / 14;
        }
        if (gain + loss == 0) return 50;
        return 100 * gain / (gain + loss);
    }

    /** Average true range over the last 14 bars: the typical size of one bar. */
    static double atr(double[] hi, double[] lo, double[] c) {
        int n = c.length;
        double sum = 0;
        int count = 0;
        for (int i = Math.max(1, n - 14); i < n; i++) {
            double tr = Math.max(hi[i] - lo[i],
                    Math.max(Math.abs(hi[i] - c[i - 1]), Math.abs(lo[i] - c[i - 1])));
            sum += tr;
            count++;
        }
        return count == 0 ? 0 : sum / count;
    }

    /** What each part of the rating is called, and how much each counts (1 = normal). */
    static final String[] W_NAMES = {"Moving averages", "Trend strength (ADX)",
            "Higher highs / lower lows", "Breakouts", "Momentum (RSI, MACD)", "VWAP", "Volume",
            "Stretch from the 20 average", "Strength against the market",
            "Levels and patterns (support, trendlines, candles, squeeze)"};
    static final double[] W = {1, 1, 1, 1, 1, 1, 1, 1, 1, 1};

    /** Reads weights saved as "100,150,0,..." (percent); anything odd leaves them at normal. */
    static void setWeights(String raw) {
        java.util.Arrays.fill(W, 1);
        if (raw == null || raw.isEmpty()) return;
        String[] f = raw.split(",");
        for (int i = 0; i < W.length && i < f.length; i++) {
            try {
                W[i] = Math.max(0, Math.min(300, Integer.parseInt(f[i].trim()))) / 100.0;
            } catch (Exception e) {
                W[i] = 1;
            }
        }
    }

    static String weightsText() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < W.length; i++) {
            sb.append(i == 0 ? "" : ",").append((int) Math.round(W[i] * 100));
        }
        return sb.toString();
    }

    /** RSI 14 for every bar (50 until there are enough bars). */
    static double[] rsiSeries(double[] c) {
        int n = c.length;
        double[] out = new double[n];
        java.util.Arrays.fill(out, 50);
        if (n < 16) return out;
        double gain = 0, loss = 0;
        for (int i = 1; i <= 14; i++) {
            double ch = c[i] - c[i - 1];
            if (ch > 0) gain += ch;
            else loss -= ch;
        }
        gain /= 14;
        loss /= 14;
        out[14] = gain + loss == 0 ? 50 : 100 * gain / (gain + loss);
        for (int i = 15; i < n; i++) {
            double ch = c[i] - c[i - 1];
            gain = (gain * 13 + Math.max(0, ch)) / 14;
            loss = (loss * 13 + Math.max(0, -ch)) / 14;
            out[i] = gain + loss == 0 ? 50 : 100 * gain / (gain + loss);
        }
        return out;
    }

    /** Where the last two swing highs and lows are: {high before, last high, low before,
     * last low} as bar numbers, or null. Same rule as swings(). */
    static int[] swingIdx(double[] hi, double[] lo) {
        int n = hi.length;
        int h1 = -1, h0 = -1, l1 = -1, l0 = -1;
        for (int i = n - 4; i >= Math.max(3, n - 80); i--) {
            boolean top = true, bottom = true;
            for (int k = 1; k <= 3; k++) {
                if (hi[i] <= hi[i - k] || hi[i] < hi[i + k]) top = false;
                if (lo[i] >= lo[i - k] || lo[i] > lo[i + k]) bottom = false;
            }
            if (top) {
                if (h1 < 0) h1 = i;
                else if (h0 < 0) h0 = i;
            }
            if (bottom) {
                if (l1 < 0) l1 = i;
                else if (l0 < 0) l0 = i;
            }
            if (h0 >= 0 && l0 >= 0) break;
        }
        if (h0 < 0 || l0 < 0) return null;
        return new int[]{h0, h1, l0, l1};
    }

    /** Credits what was scored since the last call to weight group g. */
    private static void tally(Result r, int g, double sum, double possible) {
        r.gs[g] += sum - r.tS;
        r.gm[g] += possible - r.tP;
        r.tS = sum;
        r.tP = possible;
    }

    /** Rates one set of bars. intraday says whether VWAP means anything for them. */
    static Result rate(MarketData.Series s, boolean intraday) {
        return rate(s, intraday, null, "");
    }

    /** The same, also weighing the last 20 bars against the market (bench, same timeframe). */
    static Result rate(MarketData.Series s, boolean intraday, MarketData.Series bench,
                       String benchName) {
        try {
            return rate0(s, intraday, bench, benchName);
        } catch (Throwable t) {
            // Odd data must never take the app down: say it couldn't be rated instead.
            Result r = new Result();
            r.why = "This chart couldn't be rated";
            return r;
        }
    }

    private static Result rate0(MarketData.Series s, boolean intraday, MarketData.Series bench,
                                String benchName) {
        Result r = new Result();
        if (s == null || !s.ok() || s.hi.length != s.values.length) {
            r.why = "No data";
            return r;
        }
        double[] c = s.values;
        int n = c.length;
        if (n < 60) {
            r.why = "Not enough bars yet";
            return r;
        }
        double last = c[n - 1];
        r.last = last;
        double sum = 0, possible = 0;

// ----- Trend
        double[] ma20 = FullChart.sma(c, 20);
        double[] ma50 = FullChart.sma(c, 50);
        double m20 = ma20[n - 1], m50 = ma50[n - 1];
        double[] ma9 = FullChart.sma(c, 9);
        double m9 = ma9[n - 1];
        possible += 7 * W[0];
        if (last > m9) {
            sum += (7) * W[0];
            r.up.add("Price is above its 9-bar average");
        } else if (last < m9) {
            sum -= (7) * W[0];
            r.down.add("Price is below its 9-bar average");
        }
        possible += 7 * W[0];
        if (m9 > m20) {
            sum += (7) * W[0];
            r.up.add("The 9 average is above the 20: short-term trend is up");
        } else if (m9 < m20) {
            sum -= (7) * W[0];
            r.down.add("The 9 average is below the 20: short-term trend is down");
        }
        if (n >= 200) {
            double m200 = FullChart.sma(c, 200)[n - 1];
            possible += 9 * W[0];
            if (last > m200) {
                sum += (9) * W[0];
                r.up.add("Price is above its 200-bar average");
            } else if (last < m200) {
                sum -= (9) * W[0];
                r.down.add("Price is below its 200-bar average");
            }
            possible += 6 * W[0];
            if (m50 > m200) {
                sum += (6) * W[0];
                r.up.add("The 50 average is above the 200: the long trend is up");
            } else if (m50 < m200) {
                sum -= (6) * W[0];
                r.down.add("The 50 average is below the 200: the long trend is down");
            }
        }
        possible += 12 * W[0];
        if (last > m20) {
            sum += (12) * W[0];
            r.up.add("Price is above its 20-bar average");
        } else if (last < m20) {
            sum -= (12) * W[0];
            r.down.add("Price is below its 20-bar average");
        }
        possible += 12 * W[0];
        if (last > m50) {
            sum += (12) * W[0];
            r.up.add("Price is above its 50-bar average");
        } else if (last < m50) {
            sum -= (12) * W[0];
            r.down.add("Price is below its 50-bar average");
        }
        possible += 8 * W[0];
        if (m20 > m50) {
            sum += (8) * W[0];
            r.up.add("The 20 average is above the 50: the trend is up");
        } else if (m20 < m50) {
            sum -= (8) * W[0];
            r.down.add("The 20 average is below the 50: the trend is down");
        }
        double atr = atr(s.hi, s.lo, c);
        r.atr = atr;
        r.m20 = m20;
        r.m50 = m50;
        r.trend = m20 > m50 && last > m50 ? 1 : m20 < m50 && last < m50 ? -1 : 0;
        if (atr > 0) r.stretch = (last - m20) / atr;
        possible += 8 * W[0];
        if (atr > 0) {
            double slope = clamp((m20 - ma20[n - 6]) / atr / 0.5);
            sum += (slope * 8) * W[0];
            if (slope >= 0.5) r.up.add("The 20 average is rising");
            else if (slope <= -0.5) r.down.add("The 20 average is falling");
        }

        tally(r, 0, sum, possible);
        // ----- How strong the trend is, and which side has it
        double[] dm = adx(s.hi, s.lo, c);
        if (dm != null) {
            r.adx = dm[0];
            possible += 10 * W[1];
            double strength = clamp((dm[0] - 12) / 13);
            if (strength > 0 && dm[1] != dm[2]) {
                boolean bulls = dm[1] > dm[2];
                sum += ((bulls ? 1 : -1) * Math.max(0, strength) * 10) * W[1];
                if (dm[0] >= 25) {
                    (bulls ? r.up : r.down).add(String.format(Locale.US,
                            "ADX %.0f: a strong trend, and %s are driving it", dm[0],
                            bulls ? "buyers" : "sellers"));
                }
            }
            if (dm[0] < 18) {
                r.notes.add(String.format(Locale.US,
                        "ADX %.0f: no real trend here, mostly chop", dm[0]));
            }
        }

        tally(r, 1, sum, possible);
        // ----- Structure: are the swings stepping up or down?
        double[] sw = swings(s.hi, s.lo);
        if (sw != null) {
            r.swingHi = sw[1];
            r.swingLo = sw[3];
            possible += 9 * W[2];
            boolean hh = sw[1] > sw[0], hl = sw[3] > sw[2];
            boolean lh = sw[1] < sw[0], ll = sw[3] < sw[2];
            if (hh && hl) {
                sum += (9) * W[2];
                r.up.add("Higher highs and higher lows");
            } else if (lh && ll) {
                sum -= (9) * W[2];
                r.down.add("Lower highs and lower lows");
            }
        }

        tally(r, 2, sum, possible);
        // ----- Breakout from the last 20 bars
        double top20 = -Double.MAX_VALUE, bot20 = Double.MAX_VALUE;
        for (int i = n - 21; i < n - 1; i++) {
            top20 = Math.max(top20, s.hi[i]);
            bot20 = Math.min(bot20, s.lo[i]);
        }
        r.hi20 = Math.max(top20, s.hi[n - 1]);
        r.lo20 = Math.min(bot20, s.lo[n - 1]);
        possible += 8 * W[3];
        if (last > top20) {
            sum += (8) * W[3];
            r.brokeUp = true;
            r.up.add("Breaking out above the last 20 bars' high");
        } else if (last < bot20) {
            sum -= (8) * W[3];
            r.brokeDown = true;
            r.down.add("Breaking down below the last 20 bars' low");
        }

        tally(r, 3, sum, possible);
        // ----- Momentum
        double rsi = rsi(c);
        r.rsi = rsi;
        possible += 15 * W[4];
        if (!Double.isNaN(rsi)) {
            // Full credit by 70 (or 30); past that it is stretched, so the credit tapers.
            double lean = clamp((rsi - 50) / 20);
            double over = Math.max(0, Math.abs(rsi - 50) - 20) / 30;
            sum += (lean * (1 - 0.6 * over) * 15) * W[4];
            String v = String.format(Locale.US, "RSI %.0f", rsi);
            if (rsi >= 55) r.up.add(v + ": buyers have the momentum");
            else if (rsi <= 45) r.down.add(v + ": sellers have the momentum");
            if (rsi >= 70) r.notes.add(v + " is stretched; pullbacks are common from here");
            else if (rsi <= 30) r.notes.add(v + " is washed out; bounces are common from here");
        }
        double[] fast = ema(c, 12), slow = ema(c, 26);
        double[] macd = new double[n];
        for (int i = 0; i < n; i++) macd[i] = fast[i] - slow[i];
        double[] signal = ema(macd, 9);
        double hist = macd[n - 1] - signal[n - 1];
        double histBefore = macd[n - 4] - signal[n - 4];
        r.macdRising = hist > histBefore;
        possible += 10 * W[4];
        if (hist > 0) {
            sum += (10) * W[4];
            r.up.add("MACD is above its signal line");
        } else if (hist < 0) {
            sum -= (10) * W[4];
            r.down.add("MACD is below its signal line");
        }
        possible += 8 * W[4];
        if (hist > histBefore) {
            sum += (8) * W[4];
            r.up.add(hist > 0 ? "Upward momentum is building" : "Downward momentum is fading");
        } else if (hist < histBefore) {
            sum -= (8) * W[4];
            r.down.add(hist < 0 ? "Downward momentum is building" : "Upward momentum is fading");
        }

        tally(r, 4, sum, possible);
        // ----- VWAP (intraday only, and only when there is volume to weight by)
        double[] vwap = intraday ? FullChart.vwap(s) : null;
        if (vwap != null && !Double.isNaN(vwap[n - 1])) {
            possible += 15 * W[5];
            if (last > vwap[n - 1]) {
                sum += (15) * W[5];
                r.up.add("Price is above VWAP: buyers have had the better of the session");
            } else if (last < vwap[n - 1]) {
                sum -= (15) * W[5];
                r.down.add("Price is below VWAP: sellers have had the better of the session");
            }
        }

        tally(r, 5, sum, possible);
        // ----- Volume behind the latest move
        double recent = 0, usual = 0;
        for (int i = n - 5; i < n; i++) recent += s.volume[i];
        for (int i = n - 25; i < n - 5; i++) usual += s.volume[i];
        recent /= 5;
        usual /= 20;
        if (usual > 0) {
            possible += 12 * W[6];
            double ratio = recent / usual;
            r.relVol = ratio;
            double move = last - c[n - 6];
            if (ratio >= 1.3 && move != 0) {
                String x = String.format(Locale.US, "Volume is %.1f× normal behind the move ", ratio);
                if (move > 0) {
                    sum += (12) * W[6];
                    r.up.add(x + "up");
                } else {
                    sum -= (12) * W[6];
                    r.down.add(x + "down");
                }
            } else if (ratio < 0.7) {
                r.notes.add("Volume is light, so the latest move has less behind it");
            }
        }

        tally(r, 6, sum, possible);
        // ----- Volume at the turns: were the last bounce and rejection defended?
        VolRead.Out vr = VolRead.read(s, intraday);
        if (vr.ok && (vr.lastBounce != null || vr.lastReject != null)) {
            possible += 8 * W[6];
            sum += vr.lean / 100.0 * 8 * W[6];
            r.up.addAll(vr.up);
            r.down.addAll(vr.down);
            r.notes.addAll(vr.notes);
        }

        tally(r, 6, sum, possible);
        // ----- Divergence: price makes a new swing but RSI doesn't follow
        int[] si = swingIdx(s.hi, s.lo);
        if (si != null) {
            double[] rs = rsiSeries(c);
            possible += 6 * W[4];
            if (n - si[1] <= 25 && s.hi[si[1]] > s.hi[si[0]] && rs[si[1]] < rs[si[0]] - 3) {
                sum -= 6 * W[4];
                r.down.add("Bearish divergence: a higher high in price but a lower one in RSI");
            } else if (n - si[3] <= 25 && s.lo[si[3]] < s.lo[si[2]]
                    && rs[si[3]] > rs[si[2]] + 3) {
                sum += 6 * W[4];
                r.up.add("Bullish divergence: a lower low in price but a higher one in RSI");
            }
        }

        tally(r, 4, sum, possible);
        // ----- Stretch: a long way from the 20 average tends to snap back
        if (atr > 0) {
            possible += 6 * W[7];
            if (r.stretch > 2.5) {
                sum -= 6 * clamp((r.stretch - 2.5) / 2) * W[7];
                r.notes.add(String.format(Locale.US, "Stretched: %.1f bar-sizes above the 20 "
                        + "average. Chasing here is risky", r.stretch));
            } else if (r.stretch < -2.5) {
                sum += 6 * clamp((-r.stretch - 2.5) / 2) * W[7];
                r.notes.add(String.format(Locale.US, "Stretched: %.1f bar-sizes below the 20 "
                        + "average. Snap-back bounces are common", -r.stretch));
            }
        }

        tally(r, 7, sum, possible);
        // ----- Strength against the market over the last 20 bars
        if (bench != null && bench.ok() && bench.values.length >= 21 && c[n - 21] > 0) {
            double[] bc = bench.values;
            double mine = (last / c[n - 21] - 1) * 100;
            double mkt = (bc[bc.length - 1] / bc[bc.length - 21] - 1) * 100;
            double scale = Math.max(0.5, 2 * atr / last * 100);
            double lean = clamp((mine - mkt) / scale);
            r.rs = mine - mkt;
            possible += 8 * W[8];
            sum += lean * 8 * W[8];
            String x = String.format(Locale.US, " %s over the last 20 bars (%+.1f%% against "
                    + "%+.1f%%)", benchName, mine, mkt);
            if (lean >= 0.5) r.up.add("Stronger than" + x);
            else if (lean <= -0.5) r.down.add("Weaker than" + x);
        }

        tally(r, 8, sum, possible);
        // ----- Levels and patterns: support and resistance, trendlines, anchored VWAP,
        // the day's levels, candles at levels, the squeeze
        double vwLast = Double.NaN;
        if (intraday) {
            double[] vw = FullChart.vwap(s);
            vwLast = vw[n - 1];
        }
        Levels.Out lv = Levels.read(s, atr, m20, vwLast, vr.ok ? vr.rel : null);
        r.lv = lv;
        if (lv.ok && lv.max > 0) {
            possible += lv.max * W[9];
            sum += lv.pts * W[9];
            r.up.addAll(lv.up);
            r.down.addAll(lv.down);
            r.notes.addAll(lv.notes);
        }
        tally(r, 9, sum, possible);

        // Rounded away from zero both ways, so a mirrored chart gets the mirrored score.
        double raw = possible <= 0 ? 0 : 100 * sum / possible;
        r.score = (int) (Math.signum(raw) * Math.round(Math.abs(raw)));
        r.ok = true;
        return r;
    }

    /** What the timeframes add up to, read from the top down to the one you chose. */
    static final class Summary {
        /** The bigger timeframes' lean, your timeframe's score, and the two combined. */
        int bias, trigger, score;
        boolean hasBias, hasTrigger;
        /** One line that says how they line up. */
        String line = "No rating yet";
        /** Where agreement from the top stops (a timeframe index), or -1 if it never does. */
        int breaksAt = -1;
        /** How many timeframes in a row, from the top, lean the same way. */
        int aligned;
    }

    /**
     * Reads the scores from weekly down to timeframe sel. The ones above sel make the bias,
     * with the biggest counting most; sel itself is the trigger. Score is 60% bias and 40%
     * trigger, so a great-looking small chart can't outvote the big picture.
     */
    static Summary summarize(Result[] all, int sel) {
        Summary m = new Summary();
        sel = Math.max(0, Math.min(Math.min(TF.length, all.length) - 1, sel));
        double sum = 0, weight = 0;
        for (int i = 0; i < sel; i++) {
            if (all[i] == null || !all[i].ok) continue;
            double w = sel - i + 1;
            sum += all[i].score * w;
            weight += w;
        }
        m.hasBias = weight > 0;
        if (m.hasBias) m.bias = (int) Math.round(sum / weight);
        m.hasTrigger = all[sel] != null && all[sel].ok;
        if (m.hasTrigger) m.trigger = all[sel].score;
        if (!m.hasBias && !m.hasTrigger) return m;
        m.score = !m.hasBias ? m.trigger : !m.hasTrigger ? m.bias
                : (int) Math.round(0.6 * m.bias + 0.4 * m.trigger);
        // How far down from the top do they agree?
        int lean = 0;
        for (int i = 0; i <= sel; i++) {
            if (all[i] == null || !all[i].ok) continue;
            int l = all[i].score >= 25 ? 1 : all[i].score <= -25 ? -1 : 0;
            if (m.aligned == 0) {
                if (l == 0) {
                    m.breaksAt = i;
                    break;
                }
                lean = l;
                m.aligned = 1;
            } else if (l == lean) {
                m.aligned++;
            } else {
                m.breaksAt = i;
                break;
            }
        }
        String tf = TF_NAME[sel].toLowerCase(Locale.US);
        if (!m.hasBias) {
            m.line = label(m.trigger) + " on the " + tf;
        } else if (!m.hasTrigger) {
            m.line = label(m.bias) + " on the bigger picture; the " + tf + " hasn't loaded";
        } else {
            int b = m.bias, t = m.trigger;
            String top = TF_NAME[firstOk(all)].toLowerCase(Locale.US);
            if (b >= 25 && t >= 25) {
                m.line = m.breaksAt < 0 ? "Lined up bullish from the " + top + " down to the "
                        + tf : "Bullish on the bigger picture and on the " + tf;
            } else if (b <= -25 && t <= -25) {
                m.line = m.breaksAt < 0 ? "Lined up bearish from the " + top + " down to the "
                        + tf : "Bearish on the bigger picture and on the " + tf;
            } else if (b >= 25 && t <= -25) {
                m.line = "Pullback on the " + tf + " inside a bigger uptrend";
            } else if (b <= -25 && t >= 25) {
                m.line = "Bounce on the " + tf + " inside a bigger downtrend";
            } else if (b >= 25) {
                m.line = "Bigger picture is up; the " + tf + " hasn't joined in yet";
            } else if (b <= -25) {
                m.line = "Bigger picture is down; the " + tf + " hasn't joined in yet";
            } else if (t >= 25) {
                m.line = "The " + tf + " is strong, but the bigger picture is undecided";
            } else if (t <= -25) {
                m.line = "The " + tf + " is weak, but the bigger picture is undecided";
            } else {
                m.line = "Mixed: no clear lean from the " + top + " down";
            }
        }
        return m;
    }

    private static int firstOk(Result[] all) {
        for (int i = 0; i < all.length; i++) if (all[i] != null && all[i].ok) return i;
        return 0;
    }

    // ------------------------------------------------------------------ the setup's name

    /** What a trader would call this chart in a few words. */
    static String setup(Result r) {
        if (r == null || !r.ok) return "";
        boolean vol = !Double.isNaN(r.relVol) && r.relVol >= 1.3;
        double toM20 = r.atr > 0 ? Math.abs(r.last - r.m20) / r.atr : 9;
        boolean chop = !Double.isNaN(r.adx) && r.adx < 18;
        if (r.lv.fired > 0) return "Squeeze releasing to the upside";
        if (r.lv.fired < 0) return "Squeeze releasing to the downside";
        if (r.brokeUp) return vol ? "Breakout on strong volume" : "Breakout over the 20-bar high";
        if (r.brokeDown) return vol ? "Breakdown on strong volume" : "Breakdown under the 20-bar low";
        if (r.stretch >= 3) {
            return r.trend < 0 ? "Sharp bounce inside a downtrend"
                    : "Extended: far above the 20 average";
        }
        if (r.stretch <= -3) {
            return r.trend > 0 ? "Sharp drop inside an uptrend"
                    : "Washed out: far below the 20 average";
        }
        if (r.trend > 0) {
            if (toM20 <= 0.7) return "Pullback to the 20 in an uptrend";
            if (r.last < r.m20) return "Deeper pullback toward the 50 in an uptrend";
            return "Uptrend, riding above the 20";
        }
        if (r.trend < 0) {
            if (toM20 <= 0.7) return "Bounce into the 20 in a downtrend";
            if (r.last > r.m20) return "Trying to turn up out of a downtrend";
            return "Downtrend, under the 20";
        }
        if (r.lv.squeeze >= 5) return "Squeeze: coiled tight, waiting to break";
        if (chop && Math.abs(r.score) < 25) return "Chop: no trend";
        if (r.last > r.m20 && r.last > r.m50) return "Trying to turn up";
        if (r.last < r.m20 && r.last < r.m50) return "Rolling over";
        return "Mixed: between the averages";
    }

    /** A warning when the stock and the market disagree, or "" when they don't. */
    static String marketWarning(Result stock, Result market, String name) {
        if (stock == null || market == null || !stock.ok || !market.ok) return "";
        if (stock.score >= 25 && market.score <= -25) {
            return "Careful: " + name + " is rated bearish here (" + signed(market.score)
                    + "). Longs are swimming against the market.";
        }
        if (stock.score <= -25 && market.score >= 25) {
            return "Careful: " + name + " is rated bullish here (" + signed(market.score)
                    + "). Shorts are swimming against the market.";
        }
        return "";
    }

    /**
     * A suggested stop and target for a trade taken at px. The stop goes just past the
     * support (or resistance, for a short) zone when one sits half to four bar-sizes away,
     * otherwise past the last swing, otherwise one and a half bar-sizes. The target is the
     * next zone the other way when that pays at least one and a half times the risk,
     * otherwise twice the risk. {stop, target}, or null.
     */
    static double[] plan(Result r, double px, boolean lng) {
        if (r == null || !r.ok || r.atr <= 0 || Double.isNaN(px) || px <= 0) return null;
        Levels.Zone guard = lng ? r.lv.support : r.lv.resistance;
        Levels.Zone goal = lng ? r.lv.resistance : r.lv.support;
        double dist = Double.NaN;
        if (guard != null) {
            dist = (lng ? px - guard.price : guard.price - px) + 0.3 * r.atr;
            if (dist < 0.5 * r.atr || dist > 4 * r.atr) dist = Double.NaN;
        }
        if (Double.isNaN(dist)) {
            double swing = lng ? r.swingLo : r.swingHi;
            dist = Double.isNaN(swing) ? Double.NaN : (lng ? px - swing : swing - px);
            if (Double.isNaN(dist) || dist < 0.5 * r.atr || dist > 4 * r.atr) dist = 1.5 * r.atr;
        }
        double stop = lng ? px - dist : px + dist;
        double target = lng ? px + 2 * dist : px - 2 * dist;
        if (goal != null) {
            double reward = lng ? goal.price - px : px - goal.price;
            if (reward >= 1.5 * dist && reward <= 6 * dist) target = goal.price;
        }
        if (stop <= 0 || target <= 0) return null;
        return new double[]{stop, target};
    }

    /** The whole read in one or two sentences: which way to lean, where, and the lines. */
    static String gamePlan(Result r) {
        if (r == null || !r.ok || r.atr <= 0) return "";
        double px = r.last;
        String sup = r.lv.support != null ? FullChart.price(r.lv.support.price)
                : !Double.isNaN(r.swingLo) && r.swingLo < px ? FullChart.price(r.swingLo) : null;
        String res = r.lv.resistance != null ? FullChart.price(r.lv.resistance.price)
                : !Double.isNaN(r.swingHi) && r.swingHi > px ? FullChart.price(r.swingHi) : null;
        if (r.score >= 25) {
            double[] p = plan(r, px, true);
            if (r.stretch >= 2.5) {
                return "Game plan: bullish but stretched, so don't chase. Wait for a dip "
                        + "toward the 20 average (" + FullChart.price(r.m20) + ")"
                        + (sup != null ? " or support at " + sup : "") + ".";
            }
            // The nearest thing under price to buy against: the 20 average or the zone.
            String dip = r.m20 < px && (r.lv.support == null || r.m20 > r.lv.support.price)
                    ? "the 20 average (" + FullChart.price(r.m20) + ")" : sup;
            return "Game plan: lean long. "
                    + (dip != null ? "Dips toward " + dip + " are better entries than "
                    + "chasing. " : "") + (p == null ? "" : "Taken here, the stop goes under "
                    + FullChart.price(p[0]) + " and the first target is "
                    + FullChart.price(p[1]) + ".");
        }
        if (r.score <= -25) {
            double[] p = plan(r, px, false);
            if (r.stretch <= -2.5) {
                return "Game plan: bearish but stretched, so don't chase it lower. A bounce "
                        + "toward the 20 average (" + FullChart.price(r.m20) + ")"
                        + (res != null ? " or resistance at " + res : "")
                        + " is the better short, and longs are still early.";
            }
            String pop = r.m20 > px && (r.lv.resistance == null
                    || r.m20 < r.lv.resistance.price)
                    ? "the 20 average (" + FullChart.price(r.m20) + ")" : res;
            return "Game plan: lean short, or stay out of longs. "
                    + (pop != null ? "Bounces toward " + pop + " are better entries than "
                    + "chasing. " : "") + (p == null ? "" : "Taken here, the stop goes over "
                    + FullChart.price(p[0]) + " and the first target is "
                    + FullChart.price(p[1]) + ".");
        }
        if (r.lv.squeeze >= 5) {
            return "Game plan: wait for the squeeze to break. "
                    + (res != null ? "Over " + res + " go with the bulls" : "")
                    + (res != null && sup != null ? ", " : "")
                    + (sup != null ? "under " + sup + " go with the bears" : "") + ".";
        }
        return "Game plan: no edge yet. "
                + (res != null ? "Over " + res + " the bulls have it" : "")
                + (res != null && sup != null ? ", " : "")
                + (sup != null ? "under " + sup + " the bears do" : "")
                + (res != null || sup != null ? ". In between is chop." : "Wait for a level.");
    }

    // ------------------------------------------------------------------ history and proof

    /** Bars from..to (to not included) as a series of their own. */
    static MarketData.Series window(MarketData.Series a, int from, int to) {
        MarketData.Series s = new MarketData.Series();
        s.values = java.util.Arrays.copyOfRange(a.values, from, to);
        s.open = part(a.open, from, to);
        s.hi = part(a.hi, from, to);
        s.lo = part(a.lo, from, to);
        s.volume = part(a.volume, from, to);
        s.times = java.util.Arrays.copyOfRange(a.times, from, to);
        s.last = s.values[s.values.length - 1];
        s.prev = a.prev;
        s.live = a.live;
        s.gmtOffset = a.gmtOffset;
        s.sesStart = a.sesStart;
        s.sesEnd = a.sesEnd;
        return s;
    }

    /** copyOfRange that copes with an array shorter than the rest (pads with zeros). */
    private static double[] part(double[] a, int from, int to) {
        if (a == null || a.length < from) return new double[to - from];
        return java.util.Arrays.copyOfRange(a, from, to);
    }

    static final int NONE = Integer.MIN_VALUE;
    /** How many bars back each past rating looks: enough for the 200 average. */
    private static final int LOOK = 260;

    /** The rating as it stood at bar i, using only bars up to i. NONE if it can't be rated. */
    static int scoreAt(MarketData.Series s, boolean intraday, int i) {
        if (i < 59) return NONE;
        Result r = rate(window(s, Math.max(0, i + 1 - LOOK), i + 1), intraday);
        return r.ok ? r.score : NONE;
    }

    /** The rating at each of the last count bars (NONE where there isn't one), one per bar. */
    static int[] history(MarketData.Series s, boolean intraday, int count) {
        if (s == null || !s.ok() || s.hi.length != s.values.length) return new int[0];
        int n = s.values.length;
        int[] out = new int[n];
        java.util.Arrays.fill(out, NONE);
        for (int i = Math.max(59, n - count); i < n; i++) out[i] = scoreAt(s, intraday, i);
        return out;
    }

    /**
     * history() for a chart that also shows pre-market and after-hours bars: rated on regular
     * hours only, then lined back up with every bar (an extended-hours bar shows the rating
     * of the regular bar before it).
     */
    static int[] historyOn(MarketData.Series full, boolean intraday, int count) {
        MarketData.Series reg = regularOnly(full);
        if (reg == full || reg == null) return history(full, intraday, count);
        int[] h = history(reg, intraday, count);
        int[] out = new int[full.values.length];
        int k = 0, cur = NONE;
        for (int i = 0; i < out.length; i++) {
            while (k < h.length && reg.times[k] <= full.times[i]) cur = h[k++];
            out[i] = cur;
        }
        return out;
    }

    /** What price did after the rating stood in one band. */
    static final class Track {
        String name = "";
        int count, up;
        double avg;

        double upRate() {
            return count == 0 ? 0 : 100.0 * up / count;
        }
    }

    static final String[] BANDS = {"Strong bullish (+60 or more)", "Bullish (+25 to +59)",
            "Neutral (-24 to +24)", "Bearish (-25 to -59)", "Strong bearish (-60 or less)"};

    static int band(int score) {
        return score >= 60 ? 0 : score >= 25 ? 1 : score > -25 ? 2 : score > -60 ? 3 : 4;
    }

    /**
     * Walks back through the chart: at each past bar, what was the rating (from the bars up to
     * then only), and where was price ahead bars later? One Track per band, plus a sixth for
     * every bar as the baseline. At most the last 500 bars are checked.
     */
    static Track[] backtest(MarketData.Series s, boolean intraday, int ahead) {
        Track[] t = new Track[BANDS.length + 1];
        for (int i = 0; i < t.length; i++) {
            t[i] = new Track();
            t[i].name = i < BANDS.length ? BANDS[i] : "Any bar (baseline)";
        }
        if (s == null || !s.ok() || s.hi.length != s.values.length) return t;
        int n = s.values.length;
        double[] sum = new double[t.length];
        for (int i = Math.max(59, n - ahead - 500); i < n - ahead; i++) {
            int sc = scoreAt(s, intraday, i);
            if (sc == NONE || s.values[i] <= 0) continue;
            double move = (s.values[i + ahead] / s.values[i] - 1) * 100;
            for (int b : new int[]{band(sc), BANDS.length}) {
                t[b].count++;
                if (move > 0) t[b].up++;
                sum[b] += move;
            }
        }
        for (int i = 0; i < t.length; i++) t[i].avg = t[i].count == 0 ? 0 : sum[i] / t[i].count;
        return t;
    }

    /**
     * Which parts of the rating have earned their place on this chart: for each weight group,
     * how well its own reading lined up with price ahead bars later over the last 500 bars
     * (a correlation, -1 to +1). Returns one entry per group, NaN where it can't be judged.
     */
    static double[] partsLink(MarketData.Series s, boolean intraday, int ahead) {
        double[] out = new double[W.length];
        java.util.Arrays.fill(out, Double.NaN);
        if (s == null || !s.ok() || s.hi.length != s.values.length) return out;
        int n = s.values.length, from = Math.max(59, n - ahead - 500);
        int rows = n - ahead - from;
        if (rows < 60) return out;
        double[][] x = new double[W.length][rows];
        boolean[][] got = new boolean[W.length][rows];
        double[] y = new double[rows];
        for (int i = from; i < n - ahead; i++) {
            Result r = rate(window(s, Math.max(0, i + 1 - LOOK), i + 1), intraday);
            int row = i - from;
            y[row] = (s.values[i + ahead] / s.values[i] - 1) * 100;
            if (!r.ok) continue;
            for (int g = 0; g < W.length; g++) {
                if (r.gm[g] <= 0) continue;
                x[g][row] = r.gs[g] / r.gm[g];
                got[g][row] = true;
            }
        }
        for (int g = 0; g < W.length; g++) {
            double sx = 0, sy = 0, sxx = 0, syy = 0, sxy = 0;
            int c = 0;
            for (int row = 0; row < rows; row++) {
                if (!got[g][row]) continue;
                c++;
                sx += x[g][row];
                sy += y[row];
                sxx += x[g][row] * x[g][row];
                syy += y[row] * y[row];
                sxy += x[g][row] * y[row];
            }
            if (c < 60) continue;
            double vx = sxx - sx * sx / c, vy = syy - sy * sy / c;
            if (vx <= 1e-12 || vy <= 1e-12) continue;
            out[g] = (sxy - sx * sy / c) / Math.sqrt(vx * vy);
        }
        return out;
    }

    /** partsLink in words, best first. */
    static String partsText(double[] link) {
        StringBuilder sb = new StringBuilder();
        boolean[] used = new boolean[link.length];
        for (int pick = 0; pick < link.length; pick++) {
            int best = -1;
            for (int g = 0; g < link.length; g++) {
                if (used[g] || Double.isNaN(link[g])) continue;
                if (best < 0 || link[g] > link[best]) best = g;
            }
            if (best < 0) break;
            used[best] = true;
            sb.append(link[best] >= 0.08 ? "\u2713 " : link[best] <= -0.08 ? "\u2717 " : "\u2022 ")
                    .append(W_NAMES[best]).append(String.format(Locale.US, ": %s (%+.2f)\n",
                            link[best] >= 0.08 ? "helped" : link[best] <= -0.08
                                    ? "pointed the wrong way" : "no clear link", link[best]));
        }
        return sb.length() == 0 ? "Not enough history to judge the parts." : sb.toString();
    }

    /** Weights that follow what helped: 1 + 3 x the link, in steps of 25%, 0 to 200%. */
    static String weightsFrom(double[] link) {
        StringBuilder sb = new StringBuilder();
        for (int g = 0; g < W.length; g++) {
            double m = Double.isNaN(link[g]) ? 1 : Math.max(0, Math.min(2, 1 + 3 * link[g]));
            sb.append(g == 0 ? "" : ",").append((int) (Math.round(m * 4) * 25));
        }
        return sb.toString();
    }

    /** The track record as text, with a plain verdict on whether the rating has helped here. */
    static String trackText(Track[] t, int ahead) {
        Track base = t[t.length - 1];
        if (base.count < 30) return "Not enough history on this chart to check the rating.";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < t.length; i++) {
            sb.append(t[i].name).append('\n');
            if (t[i].count == 0) {
                sb.append("   never happened\n");
            } else {
                sb.append(String.format(Locale.US, "   %d times  \u00b7  up %d bars later "
                                + "%.0f%% of the time  \u00b7  average move %+.2f%%\n",
                        t[i].count, ahead, t[i].upRate(), t[i].avg));
            }
        }
        int bullN = t[0].count + t[1].count, bearN = t[3].count + t[4].count;
        sb.append('\n');
        if (bullN < 15 && bearN < 15) {
            sb.append("Verdict: too few strong readings to judge.");
        } else {
            double bull = bullN == 0 ? base.avg
                    : (t[0].avg * t[0].count + t[1].avg * t[1].count) / bullN;
            double bear = bearN == 0 ? base.avg
                    : (t[3].avg * t[3].count + t[4].avg * t[4].count) / bearN;
            if (bull > base.avg && bear < base.avg) {
                sb.append("Verdict: it has helped here. Bullish readings beat the average "
                        + "bar and bearish ones did worse.");
            } else if (bull < base.avg && bear > base.avg) {
                sb.append("Verdict: it has been backwards here. Price tended to fade the "
                        + "rating, so this chart has been mean-reverting: dips got bought "
                        + "and strength got sold.");
            } else {
                sb.append("Verdict: mixed. The rating hasn't separated good spots from bad "
                        + "on this chart, so lean on it less here.");
            }
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ long-term dip

    /** How good a long-term buying spot the daily chart looks, from price alone. */
    static final class Dip {
        boolean ok;
        String why = "";
        /** 0 (no deal) to 100 (a healthy long-term uptrend on a deep, washed-out sale). */
        int score;
        String label = "";
        double high52 = Double.NaN, low52 = Double.NaN, ma200 = Double.NaN, off;
        final List<String> good = new ArrayList<>();
        final List<String> bad = new ArrayList<>();
    }

    /**
     * Scores a dip for a long-term buyer from daily bars (about a year or more of them).
     * Quality first: is the long trend up (200-day average rising, up over the year, 50 over
     * 200)? Then the discount: how far off the 52-week high. Then timing: washed-out RSI,
     * sitting near the 200-day, and a first sign of turning. A broken long trend caps the
     * score: cheap can get cheaper.
     */
    static Dip dip(MarketData.Series d) {
        Dip r = new Dip();
        if (d == null || !d.ok() || d.hi.length != d.values.length) {
            r.why = "No data";
            return r;
        }
        double[] c = d.values;
        int n = c.length;
        if (n < 220) {
            r.why = "Needs about a year of daily prices";
            return r;
        }
        double last = c[n - 1];
        int yr = Math.min(n, 252);
        double hi = -Double.MAX_VALUE, lo = Double.MAX_VALUE;
        for (int i = n - yr; i < n; i++) {
            hi = Math.max(hi, d.hi[i]);
            lo = Math.min(lo, d.lo[i]);
        }
        double[] ma200 = FullChart.sma(c, 200);
        double m200 = ma200[n - 1], m200Before = ma200[Math.max(199, n - 41)];
        double m50 = FullChart.sma(c, 50)[n - 1];
        r.high52 = hi;
        r.low52 = lo;
        r.ma200 = m200;
        r.off = (hi - last) / hi * 100;
        double yearChange = (last / c[n - yr] - 1) * 100;
        double rsi = rsi(c);

        double quality = 0;
        if (m200 > m200Before) {
            quality += 20;
            r.good.add("The 200-day average is rising: the long trend is up");
        } else {
            r.bad.add("The 200-day average is falling: the long trend is down");
        }
        if (yearChange > 0) {
            quality += 10;
            r.good.add(String.format(Locale.US, "Up %.0f%% over the past year", yearChange));
        } else {
            r.bad.add(String.format(Locale.US, "Down %.0f%% over the past year", -yearChange));
        }
        if (m50 > m200) {
            quality += 10;
        } else {
            r.bad.add("The 50-day average is under the 200-day");
        }

        double discount = 35 * clamp(r.off / 25);
        String offText = String.format(Locale.US, "%.0f%% off its 52-week high of %s", r.off,
                FullChart.price(hi));
        if (r.off >= 8) r.good.add("On sale: " + offText);
        else r.bad.add("Only " + offText + ": not much of a dip");

        double timing = 0;
        if (!Double.isNaN(rsi)) {
            if (rsi <= 30) {
                timing += 12;
                r.good.add(String.format(Locale.US, "Daily RSI %.0f: washed out", rsi));
            } else if (rsi <= 40) {
                timing += 8;
                r.good.add(String.format(Locale.US, "Daily RSI %.0f: sold down", rsi));
            } else if (rsi >= 70) {
                r.bad.add(String.format(Locale.US, "Daily RSI %.0f: running hot, not a dip",
                        rsi));
            }
        }
        double to200 = (last - m200) / m200 * 100;
        if (Math.abs(to200) <= 4) {
            timing += 6;
            r.good.add(String.format(Locale.US, "Sitting %.0f%% %s its 200-day average (%s), "
                            + "where long-term buyers often step in", Math.abs(to200),
                    to200 >= 0 ? "above" : "below", FullChart.price(m200)));
        } else if (to200 < -4) {
            r.bad.add(String.format(Locale.US, "%.0f%% below its 200-day average (%s)", -to200,
                    FullChart.price(m200)));
        }
        if (last > c[n - 6] && last > FullChart.sma(c, 9)[n - 1]) {
            timing += 7;
            if (r.off >= 8) r.good.add("Starting to turn up over the last week");
        } else if (r.off >= 8) {
            r.bad.add("Still falling: no sign of a turn yet");
        }

        double total = quality + discount + timing;
        boolean broken = quality < 15;
        if (broken) total = Math.min(total, 35);
        if (r.off < 5) total = Math.min(total, 30);
        r.score = (int) Math.round(Math.max(0, Math.min(100, total)));
        if (r.off < 5) r.label = "Near its highs: no dip to buy";
        else if (broken) r.label = "Falling knife: the long trend is down";
        else if (r.score >= 70) r.label = "Strong long-term dip";
        else if (r.score >= 50) r.label = "Decent long-term dip";
        else r.label = "Small dip: could get better";
        r.ok = true;
        return r;
    }

    static String dipText(Dip d) {
        if (d == null || !d.ok) return d == null ? "" : d.why + ".";
        StringBuilder sb = new StringBuilder();
        sb.append(d.label).append("  (").append(d.score).append(" out of 100)\n");
        sb.append("52-week high ").append(FullChart.price(d.high52)).append("  \u00b7  low ")
                .append(FullChart.price(d.low52)).append("  \u00b7  200-day ")
                .append(FullChart.price(d.ma200)).append("\n\n");
        if (!d.good.isEmpty()) {
            sb.append("For buying here:\n");
            for (String x : d.good) sb.append("  + ").append(x).append('\n');
        }
        if (!d.bad.isEmpty()) {
            sb.append("Against:\n");
            for (String x : d.bad) sb.append("  \u2212 ").append(x).append('\n');
        }
        sb.append("\nThis is for investing over months or years, so it reads the opposite way "
                + "to the setup rating: weakness inside a healthy long trend is the deal. It "
                + "looks at price only, not earnings or what the company is worth, and it is "
                + "not advice.");
        return sb.toString();
    }
}
