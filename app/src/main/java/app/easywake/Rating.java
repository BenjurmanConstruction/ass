package app.easywake;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Reads one chart the way a trader would glance at it and boils it down to a score from
 * -100 (everything points down) to +100 (everything points up), with the reasons.
 *
 * It looks at trend (price against the 20 and 50 bar averages, and which way the 20 is
 * heading), momentum (RSI and MACD), where price sits against VWAP on intraday charts,
 * and whether volume is backing the latest move. It describes the chart as it stands; it
 * does not predict anything. No Android in here, so it can be checked off the phone
 * (tools/rating-check).
 */
final class Rating {
    /** The timeframes rated on the full chart, and what to ask the data source for. */
    static final String[] TF = {"1m", "2m", "5m", "15m", "1h", "D"};
    static final String[] TF_INTERVAL = {"1m", "2m", "5m", "15m", "60m", "1d"};
    static final String[] TF_RANGE = {"5d", "5d", "5d", "1mo", "3mo", "1y"};
    /** How many of the timeframes count as "short term" in the overall line. */
    static final int SHORT_COUNT = 4;

    static final class Result {
        boolean ok;
        int score;
        /** Why there is no score, when ok is false. */
        String why = "";
        final List<String> up = new ArrayList<>();
        final List<String> down = new ArrayList<>();
        /** Things worth knowing that don't move the score, like a stretched RSI. */
        final List<String> notes = new ArrayList<>();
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

    /** Rates one set of bars. intraday says whether VWAP means anything for them. */
    static Result rate(MarketData.Series s, boolean intraday) {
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
        double sum = 0, possible = 0;

        // ----- Trend
        double[] ma20 = FullChart.sma(c, 20);
        double[] ma50 = FullChart.sma(c, 50);
        double m20 = ma20[n - 1], m50 = ma50[n - 1];
        possible += 12;
        if (last > m20) {
            sum += 12;
            r.up.add("Price is above its 20-bar average");
        } else if (last < m20) {
            sum -= 12;
            r.down.add("Price is below its 20-bar average");
        }
        possible += 12;
        if (last > m50) {
            sum += 12;
            r.up.add("Price is above its 50-bar average");
        } else if (last < m50) {
            sum -= 12;
            r.down.add("Price is below its 50-bar average");
        }
        possible += 8;
        if (m20 > m50) {
            sum += 8;
            r.up.add("The 20 average is above the 50: the trend is up");
        } else if (m20 < m50) {
            sum -= 8;
            r.down.add("The 20 average is below the 50: the trend is down");
        }
        double atr = atr(s.hi, s.lo, c);
        possible += 8;
        if (atr > 0) {
            double slope = clamp((m20 - ma20[n - 6]) / atr / 0.5);
            sum += slope * 8;
            if (slope >= 0.5) r.up.add("The 20 average is rising");
            else if (slope <= -0.5) r.down.add("The 20 average is falling");
        }

        // ----- Momentum
        double rsi = rsi(c);
        possible += 15;
        if (!Double.isNaN(rsi)) {
            // Full credit by 70 (or 30); past that it is stretched, so the credit tapers.
            double lean = clamp((rsi - 50) / 20);
            double over = Math.max(0, Math.abs(rsi - 50) - 20) / 30;
            sum += lean * (1 - 0.6 * over) * 15;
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
        possible += 10;
        if (hist > 0) {
            sum += 10;
            r.up.add("MACD is above its signal line");
        } else if (hist < 0) {
            sum -= 10;
            r.down.add("MACD is below its signal line");
        }
        possible += 8;
        if (hist > histBefore) {
            sum += 8;
            r.up.add(hist > 0 ? "Upward momentum is building" : "Downward momentum is fading");
        } else if (hist < histBefore) {
            sum -= 8;
            r.down.add(hist < 0 ? "Downward momentum is building" : "Upward momentum is fading");
        }

        // ----- VWAP (intraday only, and only when there is volume to weight by)
        double[] vwap = intraday ? FullChart.vwap(s) : null;
        if (vwap != null && !Double.isNaN(vwap[n - 1])) {
            possible += 15;
            if (last > vwap[n - 1]) {
                sum += 15;
                r.up.add("Price is above VWAP: buyers have had the better of the session");
            } else if (last < vwap[n - 1]) {
                sum -= 15;
                r.down.add("Price is below VWAP: sellers have had the better of the session");
            }
        }

        // ----- Volume behind the latest move
        double recent = 0, usual = 0;
        for (int i = n - 5; i < n; i++) recent += s.volume[i];
        for (int i = n - 25; i < n - 5; i++) usual += s.volume[i];
        recent /= 5;
        usual /= 20;
        if (usual > 0) {
            possible += 12;
            double ratio = recent / usual;
            double move = last - c[n - 6];
            if (ratio >= 1.3 && move != 0) {
                String x = String.format(Locale.US, "Volume is %.1f× normal behind the move ", ratio);
                if (move > 0) {
                    sum += 12;
                    r.up.add(x + "up");
                } else {
                    sum -= 12;
                    r.down.add(x + "down");
                }
            } else if (ratio < 0.7) {
                r.notes.add("Volume is light, so the latest move has less behind it");
            }
        }

        r.score = (int) Math.round(100 * sum / possible);
        r.ok = true;
        return r;
    }

    /** The average of the scores that loaded, over a slice of the timeframes. */
    private static double average(Result[] all, int from, int to) {
        double sum = 0;
        int count = 0;
        for (int i = from; i < to && i < all.length; i++) {
            if (all[i] != null && all[i].ok) {
                sum += all[i].score;
                count++;
            }
        }
        return count == 0 ? Double.NaN : sum / count;
    }

    /** One line that says how the short and long timeframes line up. */
    static String overall(Result[] all) {
        double near = average(all, 0, SHORT_COUNT);
        double far = average(all, SHORT_COUNT, all.length);
        if (Double.isNaN(near) && Double.isNaN(far)) return "No rating yet";
        if (Double.isNaN(far)) return label((int) Math.round(near)) + " short term";
        if (Double.isNaN(near)) return label((int) Math.round(far)) + " on the bigger picture";
        if (near >= 25 && far >= 25) return "Bullish across the board";
        if (near <= -25 && far <= -25) return "Bearish across the board";
        if (near >= 25 && far <= -25) return "Short-term bounce inside a bigger downtrend";
        if (near <= -25 && far >= 25) return "Pullback inside a bigger uptrend";
        if (near >= 25) return "Short-term strength, bigger picture undecided";
        if (near <= -25) return "Short-term weakness, bigger picture undecided";
        if (far >= 25) return "Bigger picture up, short term undecided";
        if (far <= -25) return "Bigger picture down, short term undecided";
        return "Mixed: no clear lean either way";
    }

    /** The average of every score that loaded, or 0. */
    static int overallScore(Result[] all) {
        double a = average(all, 0, all.length);
        return Double.isNaN(a) ? 0 : (int) Math.round(a);
    }
}
