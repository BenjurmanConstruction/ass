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
        double[] ma9 = FullChart.sma(c, 9);
        double m9 = ma9[n - 1];
        possible += 7;
        if (last > m9) {
            sum += 7;
            r.up.add("Price is above its 9-bar average");
        } else if (last < m9) {
            sum -= 7;
            r.down.add("Price is below its 9-bar average");
        }
        possible += 7;
        if (m9 > m20) {
            sum += 7;
            r.up.add("The 9 average is above the 20: short-term trend is up");
        } else if (m9 < m20) {
            sum -= 7;
            r.down.add("The 9 average is below the 20: short-term trend is down");
        }
        if (n >= 200) {
            double m200 = FullChart.sma(c, 200)[n - 1];
            possible += 9;
            if (last > m200) {
                sum += 9;
                r.up.add("Price is above its 200-bar average");
            } else if (last < m200) {
                sum -= 9;
                r.down.add("Price is below its 200-bar average");
            }
            possible += 6;
            if (m50 > m200) {
                sum += 6;
                r.up.add("The 50 average is above the 200: the long trend is up");
            } else if (m50 < m200) {
                sum -= 6;
                r.down.add("The 50 average is below the 200: the long trend is down");
            }
        }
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

        // ----- How strong the trend is, and which side has it
        double[] dm = adx(s.hi, s.lo, c);
        if (dm != null) {
            possible += 10;
            double strength = clamp((dm[0] - 12) / 13);
            if (strength > 0 && dm[1] != dm[2]) {
                boolean bulls = dm[1] > dm[2];
                sum += (bulls ? 1 : -1) * Math.max(0, strength) * 10;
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

        // ----- Structure: are the swings stepping up or down?
        double[] sw = swings(s.hi, s.lo);
        if (sw != null) {
            r.swingHi = sw[1];
            r.swingLo = sw[3];
            possible += 9;
            boolean hh = sw[1] > sw[0], hl = sw[3] > sw[2];
            boolean lh = sw[1] < sw[0], ll = sw[3] < sw[2];
            if (hh && hl) {
                sum += 9;
                r.up.add("Higher highs and higher lows");
            } else if (lh && ll) {
                sum -= 9;
                r.down.add("Lower highs and lower lows");
            }
        }

        // ----- Breakout from the last 20 bars
        double top20 = -Double.MAX_VALUE, bot20 = Double.MAX_VALUE;
        for (int i = n - 21; i < n - 1; i++) {
            top20 = Math.max(top20, s.hi[i]);
            bot20 = Math.min(bot20, s.lo[i]);
        }
        r.hi20 = Math.max(top20, s.hi[n - 1]);
        r.lo20 = Math.min(bot20, s.lo[n - 1]);
        possible += 8;
        if (last > top20) {
            sum += 8;
            r.up.add("Breaking out above the last 20 bars' high");
        } else if (last < bot20) {
            sum -= 8;
            r.down.add("Breaking down below the last 20 bars' low");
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
}
