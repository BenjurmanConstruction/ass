package app.easywake;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * The full-screen chart's math and drawing, kept free of Android so it can be drawn and
 * checked off the phone too. FullChartActivity supplies a Pen that draws on a Canvas.
 *
 * Bars are laid out from the right: `end` is the (fractional) bar index at the right edge,
 * `count` how many bars fit across. Pinch changes count, dragging changes end.
 */
final class FullChart {
    /** What the chart draws with. align: 0 left, 1 center, 2 right. */
    interface Pen {
        void rect(float x0, float y0, float x1, float y1, int color);

        void line(float x0, float y0, float x1, float y1, float width, int color);

        void poly(float[] xs, float[] ys, int n, float width, int color);

        void area(float[] xs, float[] ys, int n, float baseY, int top, int bottom);

        void text(String s, float x, float y, float size, int color, int align, boolean bold);

        float textWidth(String s, float size, boolean bold);
    }

    static final int CANDLES = 0, HOLLOW = 1, LINE = 2, AREA = 3;
    static final String[] TYPES = {"Candles", "Hollow candles", "Line", "Area"};

    static final int VOL = 1, VWAP = 2, MA9 = 4, MA20 = 8, MA50 = 16, MA200 = 32,
            VOLREAD = 64, TURNS = 128;
    static final String[] IND_NAMES = {"Volume", "VWAP", "MA 9", "MA 20", "MA 50", "MA 200",
            "Volume at bounces and rejections (tags)", "Turn arrows (price only)"};
    static final int[] IND_BITS = {VOL, VWAP, MA9, MA20, MA50, MA200, VOLREAD, TURNS};
    /** Legend colors: soft, so the candles stay the loudest thing on screen. */
    static final int C_VWAP = 0xFFD9A066, C_MA9 = 0xFFD6CDA4, C_MA20 = 0xFF9DB8C9,
            C_MA50 = 0xFFB3A6C4, C_MA200 = 0xFFC2C8CF;
    /** How solid the lines themselves are drawn (0-255): see-through, candles show under. */
    static final int LINE_ALPHA = 0x8C, VWAP_ALPHA = 0xA6;

    static final int BG = 0xFF0D1117, GRID = 0xFF1C222B, AXIS_TEXT = 0xFF8B949E,
            UP = 0xFF22C55E, DOWN = 0xFFEF4444, EXT_SHADE = 0xFF141A22;
    /** Your own lines: one color under the price (support), another over it (resistance). */
    static final int C_SUPPORT = 0xFF34D399, C_RESIST = 0xFFFB7185;

    /** Everything the drawing needs. */
    static final class State {
        MarketData.Series s;
        String title = "";
        int bar = 2;
        int type = CANDLES;
        int ind = VOL;
        boolean ext;
        float end, count = 80;
        /** Crosshair: bar index (-1 off) and the price under the finger. */
        int cross = -1;
        double crossPrice;
        double[] ma9, ma20, ma50, ma200, vwap;
        boolean[] inSession;
        double dayPrev = Double.NaN;
        /** Space at the top for the buttons (px). */
        float topPad;
        /** The setup rating strip under the legend: one result per Rating.TF once loaded. */
        boolean showRate;
        /** The rating-history panel: on or off, and the rating at each bar (or null). */
        boolean showRateLine;
        int[] rateHist;
        /** Bounces, rejections and heavy bars with their volume, on this chart's own bars. */
        java.util.List<VolRead.Ev> volEv;
        /** Turn arrows, one slot per bar on screen: +1 under a bar, -1 over it, 0 none. */
        int[] turns;
        Rating.Result[] rates;
        /** The timeframe the rating scales down to (an index into Rating.TF). */
        int rateSel = Rating.DEFAULT_TF;
        /** Prices of the lines you typed in for this ticker (NaN for an empty slot), or null. */
        double[] userLines;
        /** Practice trades on this ticker: each line's price, tag and color, or null. */
        double[] tradeLv;
        String[] tradeTxt;
        int[] tradeCol;

        int n() {
            return s == null ? 0 : s.values.length;
        }

        /** Works out the averages, VWAP and which bars are in regular hours. */
        void compute() {
            if (s == null) return;
            double[] c = s.values;
            ma9 = sma(c, 9);
            ma20 = sma(c, 20);
            ma50 = sma(c, 50);
            ma200 = sma(c, 200);
            inSession = new boolean[c.length];
            for (int i = 0; i < c.length; i++) inSession[i] = inSession(s, s.times[i]);
            vwap = MarketData.intraday(bar) ? vwap(s) : null;
            dayPrev = dayPrevClose(s, bar);
        }

        /** Shows the newest bars at a comfortable zoom for this screen width (px, density). */
        void home(float width, float d) {
            count = Math.max(20, Math.min(n() + 4, width / (7.5f * d)));
            end = n() - 1 + 3;
        }

        void clamp() {
            int n = n();
            count = Math.max(8, Math.min(Math.max(8, n + 10), count));
            end = Math.max(count * 0.25f, Math.min(n - 1 + count * 0.4f, end));
        }
    }

    private FullChart() {
    }

    // ------------------------------------------------------------------ math

    static double[] sma(double[] v, int n) {
        double[] out = new double[v.length];
        double sum = 0;
        for (int i = 0; i < v.length; i++) {
            sum += v[i];
            if (i >= n) sum -= v[i - n];
            out[i] = i >= n - 1 ? sum / n : Double.NaN;
        }
        return out;
    }

    /** Local day number at the exchange, for resetting VWAP each session. */
    static long day(MarketData.Series s, long t) {
        return Math.floorDiv(t / 1000 + s.gmtOffset, 86400);
    }

    static int minuteOfDay(MarketData.Series s, long t) {
        return (int) (Math.floorMod(t / 1000 + s.gmtOffset, 86400) / 60);
    }

    /** True if the bar is in regular trading hours (always, if the hours are unknown). */
    static boolean inSession(MarketData.Series s, long t) {
        if (s.sesStart < 0 || t == 0) return true;
        int m = minuteOfDay(s, t);
        return s.sesStart < s.sesEnd ? m >= s.sesStart && m < s.sesEnd
                : m >= s.sesStart || m < s.sesEnd;
    }

    /** Volume-weighted average price, starting over each trading day. */
    static double[] vwap(MarketData.Series s) {
        int n = s.values.length;
        double[] out = new double[n];
        double pv = 0, vol = 0;
        long d = Long.MIN_VALUE;
        boolean any = false;
        for (int i = 0; i < n; i++) {
            long di = day(s, s.times[i]);
            if (di != d) {
                d = di;
                pv = 0;
                vol = 0;
            }
            double typical = (s.hi[i] + s.lo[i] + s.values[i]) / 3;
            double v = s.volume[i];
            pv += typical * v;
            vol += v;
            if (vol > 0) any = true;
            out[i] = vol > 0 ? pv / vol : Double.NaN;
        }
        return any ? out : null;
    }

    /** Yesterday's regular close (intraday), or the bar before last's close (daily and up). */
    static double dayPrevClose(MarketData.Series s, int bar) {
        int n = s.values.length;
        if (n < 2) return Double.NaN;
        if (!MarketData.intraday(bar)) return s.values[n - 2];
        long today = day(s, s.times[n - 1]);
        for (int i = n - 1; i >= 0; i--) {
            if (day(s, s.times[i]) < today && inSession(s, s.times[i])) return s.values[i];
        }
        return s.prev;
    }

    /** A round grid step (1, 2, 2.5 or 5 times a power of ten) near raw. */
    static double niceStep(double raw) {
        if (raw <= 0 || Double.isNaN(raw)) return 1;
        double p = Math.pow(10, Math.floor(Math.log10(raw)));
        double f = raw / p;
        double m = f < 1.5 ? 1 : f < 2.25 ? 2 : f < 3.5 ? 2.5 : f < 7.5 ? 5 : 10;
        return m * p;
    }

    static String price(double v) {
        double a = Math.abs(v);
        return String.format(Locale.US, a >= 1000 ? "%,.2f" : a >= 2 ? "%.2f" : "%.4f", v);
    }

    static String vol(double v) {
        if (v >= 1e9) return String.format(Locale.US, "%.2fB", v / 1e9);
        if (v >= 1e6) return String.format(Locale.US, "%.2fM", v / 1e6);
        if (v >= 1e3) return String.format(Locale.US, "%.1fK", v / 1e3);
        return String.format(Locale.US, "%.0f", v);
    }

    // ------------------------------------------------------------------ drawing

    /** Where the price panel starts: below the buttons, the legend and the rating strip. */
    static float priceTop(State st, float d) {
        return st.topPad + (st.showRate ? 58 : 40) * d;
    }

    /** Height of the rating-history panel under the chart (0 when it's off). */
    static float ratePaneH(State st, float h, float d) {
        if (!st.showRateLine) return 0;
        return Math.max(56 * d, (h - priceTop(st, d) - 20 * d) * 0.2f);
    }

    /** The rating at each bar as bars up (green) or down (red) from a zero line. */
    private static void drawRatePane(Pen p, State st, float top, float bot, float xr,
                                     float rightPad, float sp, int i0, int i1, float d) {
        float mid = (top + bot) / 2, half = (bot - top) / 2 - 2 * d;
        p.line(0, top, xr, top, 1, GRID);
        p.line(0, mid, xr, mid, 1, 0xFF3A4350);
        for (int lv : new int[]{25, -25}) {
            float y = mid - half * lv / 100f;
            p.line(0, y, xr, y, 1, GRID);
        }
        int[] r = st.rateHist;
        String tag = "Setup rating";
        if (r == null) {
            tag += ": working it out...";
        } else {
            float bw = Math.max(1, sp * 0.6f);
            for (int i = i0; i <= i1; i++) {
                if (i >= r.length || r[i] == Rating.NONE) continue;
                float x = bx(st, i, xr, rightPad, sp);
                float y = mid - half * Math.max(-100, Math.min(100, r[i])) / 100f;
                int col = r[i] >= 25 ? UP : r[i] <= -25 ? DOWN : 0xFF8B949E;
                p.rect(x - bw / 2, Math.min(mid, y), x + bw / 2, Math.max(mid, y) + 1,
                        (col & 0x00FFFFFF) | 0xB0000000);
            }
            int at = st.cross >= 0 && st.cross < r.length ? st.cross : r.length - 1;
            if (r[at] != Rating.NONE) tag += "  " + Rating.signed(r[at]);
        }
        p.text(tag, 6 * d, top + 12 * d, 10 * d, AXIS_TEXT, 0, false);
        p.text("+100", xr + 56 * d, top + 10 * d, 9 * d, AXIS_TEXT, 2, false);
        p.text("\u2212100", xr + 56 * d, bot - 2 * d, 9 * d, AXIS_TEXT, 2, false);
    }

    /** Draws the whole chart into w x h pixels; d is pixels per dp. */
    static void draw(Pen p, State st, float w, float h, float d) {
        p.rect(0, 0, w, h, BG);
        MarketData.Series s = st.s;
        int n = st.n();
        if (n < 2) return;
        boolean showVol = (st.ind & VOL) != 0;
        float axisW = 62 * d, timeH = 20 * d, rightPad = 4 * d;
        float xr = w - axisW;
        float pTop = priceTop(st, d);
        float rateH = ratePaneH(st, h, d);
        float base = h - timeH - rateH;
        float volH = showVol ? (base - pTop) * 0.18f : 0;
        float pBot = base - volH - (showVol ? 6 * d : 4 * d);
        float vTop = pBot + 6 * d, vBot = base;
        float sp = (xr - rightPad) / st.count;
        int i0 = Math.max(0, (int) Math.floor(st.end - st.count));
        int i1 = Math.min(n - 1, (int) Math.ceil(st.end));
        if (i1 < i0) return;

        // Price range of what's on screen.
        boolean candles = st.type == CANDLES || st.type == HOLLOW;
        double max = -Double.MAX_VALUE, min = Double.MAX_VALUE, vmax = 0;
        for (int i = i0; i <= i1; i++) {
            double hi = candles ? s.hi[i] : s.values[i], lo = candles ? s.lo[i] : s.values[i];
            if (hi > max) max = hi;
            if (lo < min) min = lo;
            if (s.volume[i] > vmax) vmax = s.volume[i];
        }
        if (max <= min) {
            max += Math.abs(max) * 0.01 + 0.01;
            min -= Math.abs(min) * 0.01 + 0.01;
        }
        double padP = (max - min) * 0.07;
        max += padP;
        min -= padP;
        final double fMax = max, fMin = min;
        float ph = pBot - pTop;

        // Shade pre-market and after-hours.
        if (st.ext && MarketData.intraday(st.bar)) {
            for (int i = i0; i <= i1; i++) {
                if (st.inSession[i]) continue;
                float x = bx(st, i, xr, rightPad, sp);
                p.rect(Math.max(0, x - sp / 2), pTop - 6 * d, Math.min(xr, x + sp / 2), vBot,
                        EXT_SHADE);
            }
        }

        // Price grid and axis labels.
        double step = niceStep((max - min) / Math.max(2, ph / (48 * d)));
        for (double g = Math.ceil(min / step) * step; g <= max; g += step) {
            float y = py(g, fMax, fMin, pTop, ph);
            p.line(0, y, xr, y, 1, GRID);
            p.text(price(g), w - 6 * d, y + 4 * d, 11 * d, AXIS_TEXT, 2, false);
        }

        // Time labels (and day lines on intraday charts).
        boolean intra = MarketData.intraday(st.bar);
        float minGap = 78 * d;
        float lastLabelX = -1e9f;
        SimpleDateFormat hm = F_HM, md = F_MD, my = F_MY, yy = F_YY;
        for (int i = Math.max(i0, 1); i <= i1; i++) {
            long t = s.times[i] + s.gmtOffset * 1000L, tp = s.times[i - 1] + s.gmtOffset * 1000L;
            float x = bx(st, i, xr, rightPad, sp);
            boolean newDay = day(s, s.times[i]) != day(s, s.times[i - 1]);
            if (intra && newDay) p.line(x - sp / 2, pTop - 6 * d, x - sp / 2, vBot, 1, 0xFF262D38);
            String label = null;
            if (intra) {
                if (newDay) label = md.format(new Date(t));
                else if (x - lastLabelX > minGap && minuteOfDay(s, s.times[i]) % 30 == 0) {
                    label = hm.format(new Date(t));
                }
            } else {
                boolean monthly = st.bar == MarketData.BAR_M, daily = st.bar == MarketData.BAR_D;
                String a = monthly ? yy.format(new Date(t)) : my.format(new Date(t));
                String b = monthly ? yy.format(new Date(tp)) : my.format(new Date(tp));
                if (!a.equals(b)) label = daily ? F_M3.format(new Date(t)) : a;
                if (daily && label != null && F_M1.format(new Date(t)).equals("1")) {
                    label = yy.format(new Date(t));
                }
            }
            if (label != null && x - lastLabelX > minGap * 0.8f && x > 20 * d && x < xr - 20 * d) {
                p.line(x, pTop - 6 * d, x, vBot, 1, GRID);
                p.text(label, x, h - 6 * d, 11 * d, AXIS_TEXT, 1, false);
                lastLabelX = x;
            }
        }

        // Volume.
        if (showVol && vmax > 0) {
            for (int i = i0; i <= i1; i++) {
                float x = bx(st, i, xr, rightPad, sp);
                float vh = (float) (s.volume[i] / vmax) * (vBot - vTop);
                boolean up = s.values[i] >= s.open[i];
                float bw = Math.max(1, sp * 0.72f);
                p.rect(x - bw / 2, vBot - vh, x + bw / 2, vBot, (up ? UP : DOWN) & 0x00FFFFFF
                        | 0x70000000);
            }
            p.text("Vol " + vol(st.cross >= 0 ? s.volume[st.cross] : s.volume[n - 1]),
                    6 * d, vTop + 12 * d, 10 * d, AXIS_TEXT, 0, false);
        }

        // Price: candles, or a line / area.
        if (candles) {
            float bw = Math.max(1, sp * 0.72f);
            float wick = Math.max(1, Math.min(1.6f * d, sp * 0.14f));
            for (int i = i0; i <= i1; i++) {
                float x = bx(st, i, xr, rightPad, sp);
                boolean up = s.values[i] >= s.open[i];
                int col = up ? UP : DOWN;
                if (st.ext && intra && !st.inSession[i]) col = up ? 0xFF15803D : 0xFFB91C1C;
                float yh = py(s.hi[i], fMax, fMin, pTop, ph), yl = py(s.lo[i], fMax, fMin, pTop, ph);
                float yo = py(s.open[i], fMax, fMin, pTop, ph), yc = py(s.values[i], fMax, fMin, pTop, ph);
                float top = Math.min(yo, yc), bot = Math.max(yo, yc);
                if (bot - top < 1) bot = top + 1;
                if (st.type == HOLLOW && up && bw >= 4) {
                    p.line(x, yh, x, top, wick, col);
                    p.line(x, bot, x, yl, wick, col);
                    p.rect(x - bw / 2, top, x + bw / 2, top + wick, col);
                    p.rect(x - bw / 2, bot - wick, x + bw / 2, bot, col);
                    p.rect(x - bw / 2, top, x - bw / 2 + wick, bot, col);
                    p.rect(x + bw / 2 - wick, top, x + bw / 2, bot, col);
                } else {
                    p.line(x, yh, x, yl, wick, col);
                    p.rect(x - bw / 2, top, x + bw / 2, bot, col);
                }
            }
        } else {
            int k = i1 - i0 + 1;
            float[] xs = new float[k], ys = new float[k];
            for (int i = i0; i <= i1; i++) {
                xs[i - i0] = bx(st, i, xr, rightPad, sp);
                ys[i - i0] = py(s.values[i], fMax, fMin, pTop, ph);
            }
            boolean upDay = Double.isNaN(st.dayPrev) || s.values[n - 1] >= st.dayPrev;
            int col = upDay ? UP : DOWN;
            if (st.type == AREA) {
                p.area(xs, ys, k, pBot, (col & 0x00FFFFFF) | 0x66000000, col & 0x00FFFFFF);
            }
            p.poly(xs, ys, k, 2 * d, col);
        }
        if (rateH > 0) {
            drawRatePane(p, st, base + 4 * d, h - timeH, xr, rightPad, sp, i0, i1, d);
        }

        // Overlays.
        int[] bits = {MA200, MA50, MA20, MA9, VWAP};
        double[][] arrs = {st.ma200, st.ma50, st.ma20, st.ma9, st.vwap};
        int[] cols = {C_MA200, C_MA50, C_MA20, C_MA9, C_VWAP};
        for (int k = 0; k < bits.length; k++) {
            if ((st.ind & bits[k]) == 0 || arrs[k] == null) continue;
            overlay(p, st, arrs[k], i0, i1, xr, rightPad, sp, fMax, fMin, pTop, ph,
                    bits[k] == VWAP ? 1.4f * d : 1.1f * d,
                    (cols[k] & 0x00FFFFFF) | (bits[k] == VWAP ? VWAP_ALPHA : LINE_ALPHA) << 24,
                    bits[k] == VWAP);
        }

        // Volume at the turns: B under a bounce, R over a rejection, with the volume against
        // normal. Heavy-volume turns are solid, light ones hollow; ordinary ones a dot.
        // Turn arrows: a small triangle under a possible bottom or over a possible top.
        // No text, nothing else, so they stay out of the way.
        if ((st.ind & TURNS) != 0 && st.turns != null) {
            for (int i = i0; i <= i1 && i < st.turns.length && i < n; i++) {
                if (st.turns[i] == 0) continue;
                boolean up = st.turns[i] > 0;
                float x = bx(st, i, xr, rightPad, sp);
                float y = up ? py(s.lo[i], fMax, fMin, pTop, ph) + 7 * d
                        : py(s.hi[i], fMax, fMin, pTop, ph) - 7 * d;
                float sz = 4.5f * d;
                // Three stacked bars make a triangle with the pen's rectangles.
                for (int k = 0; k < 3; k++) {
                    float half = sz * (k + 1) / 3f, ty = up ? y + k * 2 * d : y - k * 2 * d;
                    p.rect(x - half, ty - d, x + half, ty + d, up ? UP : DOWN);
                }
            }
        }

        if ((st.ind & VOLREAD) != 0 && st.volEv != null && sp >= 2.5f * d) {
            for (VolRead.Ev e : st.volEv) {
                if (e.bar < i0 || e.bar > i1 || e.bar >= n) continue;
                boolean under = e.kind == VolRead.BOUNCE || e.kind == VolRead.VWAP_BOUNCE
                        || (e.kind == VolRead.HEAVY && e.closePos >= 0.5);
                float x = bx(st, e.bar, xr, rightPad, sp);
                float y = under ? py(s.lo[e.bar], fMax, fMin, pTop, ph) + 13 * d
                        : py(s.hi[e.bar], fMax, fMin, pTop, ph) - 13 * d;
                int col = e.kind == VolRead.HEAVY ? 0xFFE3B341 : under ? UP : DOWN;
                int hv = e.weight();
                boolean vwap = e.kind == VolRead.VWAP_BOUNCE || e.kind == VolRead.VWAP_REJECT;
                if (hv == 0 && e.kind != VolRead.HEAVY) {
                    if (!vwap) p.rect(x - 2 * d, y - 2 * d, x + 2 * d, y + 2 * d,
                            (col & 0x00FFFFFF) | 0x90000000);
                    continue;
                }
                String tag = e.tag();
                float tw = p.textWidth(tag, 9 * d, true) / 2 + 4 * d;
                if (hv > 0 || e.kind == VolRead.HEAVY) {
                    p.rect(x - tw, y - 8 * d, x + tw, y + 7 * d, col);
                    p.text(tag, x, y + 3.5f * d, 9 * d, 0xFF0D1117, 1, true);
                } else {
                    p.rect(x - tw, y - 8 * d, x + tw, y + 7 * d, 0xE00D1117);
                    p.line(x - tw, y - 8 * d, x + tw, y - 8 * d, 1, col);
                    p.line(x - tw, y + 7 * d, x + tw, y + 7 * d, 1, col);
                    p.text(tag, x, y + 3.5f * d, 9 * d, col, 1, false);
                }
            }
        }

        // Practice trades: entry, stop and target, dashed, tagged on the left.
        if (st.tradeLv != null) {
            for (int k = 0; k < st.tradeLv.length; k++) {
                double lv = st.tradeLv[k];
                if (Double.isNaN(lv) || lv >= fMax || lv <= fMin) continue;
                float y = py(lv, fMax, fMin, pTop, ph);
                int col = st.tradeCol[k];
                for (float x = 0; x < xr; x += 10 * d) {
                    p.line(x, y, Math.min(xr, x + 6 * d), y, 1.4f * d, col);
                }
                float tw = p.textWidth(st.tradeTxt[k], 10.5f * d, true) + 12 * d;
                p.rect(0, y - 9 * d, tw, y + 9 * d, col);
                p.text(st.tradeTxt[k], 6 * d, y + 4 * d, 10.5f * d, 0xFF0D1117, 0, true);
            }
        }

        // Your own lines: S if under the latest price, R if over it. One that is off the
        // screen is noted at the top or bottom edge, so you know which way it lies.
        if (st.userLines != null) {
            double now = s.values[n - 1];
            float upY = pTop + 12 * d, downY = pBot - 5 * d;
            for (double lv : st.userLines) {
                if (Double.isNaN(lv)) continue;
                boolean res = lv > now;
                int col = res ? C_RESIST : C_SUPPORT;
                String name = (res ? "R " : "S ") + price(lv);
                if (lv >= fMax) {
                    p.text("\u25b2 " + name, xr - 8 * d, upY, 10.5f * d, col, 2, true);
                    upY += 14 * d;
                } else if (lv <= fMin) {
                    p.text("\u25bc " + name, xr - 8 * d, downY, 10.5f * d, col, 2, true);
                    downY -= 14 * d;
                } else {
                    float y = py(lv, fMax, fMin, pTop, ph);
                    p.line(0, y, xr, y, 1.6f * d, col);
                    float tw = p.textWidth(name, 10.5f * d, true);
                    p.rect(5 * d, y - 16 * d, 11 * d + tw, y - 2 * d, 0xD00D1117);
                    p.text(name, 8 * d, y - 5 * d, 10.5f * d, col, 0, true);
                    tag(p, price(lv), w - axisW, y, axisW, d, col, 0xFF0D1117);
                }
            }
        }

        // Last price: a dotted line across and a tag on the axis.
        double last = s.values[n - 1];
        boolean lastUp = s.values[n - 1] >= s.open[n - 1];
        int lc = lastUp ? UP : DOWN;
        float ly = py(last, fMax, fMin, pTop, ph);
        if (ly > pTop - 2 && ly < pBot + 2) {
            for (float x = 0; x < xr; x += 6 * d) p.line(x, ly, Math.min(xr, x + 3 * d), ly, 1, lc);
            tag(p, price(last), w - axisW, ly, axisW, d, lc, 0xFFFFFFFF);
        }

        // Crosshair.
        if (st.cross >= 0 && st.cross < n) {
            float cx = bx(st, st.cross, xr, rightPad, sp);
            float cy = py(st.crossPrice, fMax, fMin, pTop, ph);
            int cc = 0xAA9BA4AE;
            for (float y = pTop - 6 * d; y < vBot; y += 6 * d) p.line(cx, y, cx, Math.min(vBot, y + 3 * d), 1, cc);
            if (cy > pTop - 6 * d && cy < pBot) {
                for (float x = 0; x < xr; x += 6 * d) p.line(x, cy, Math.min(xr, x + 3 * d), cy, 1, cc);
                tag(p, price(st.crossPrice), w - axisW, cy, axisW, d, 0xFF3A4350, 0xFFFFFFFF);
            }
            String tl = (intra ? F_CROSS_I : F_CROSS_D).format(new Date(s.times[st.cross]
                    + s.gmtOffset * 1000L));
            float tw = p.textWidth(tl, 11 * d, false) + 12 * d;
            float tx = Math.max(tw / 2, Math.min(xr - tw / 2, cx));
            p.rect(tx - tw / 2, h - timeH, tx + tw / 2, h, 0xFF3A4350);
            p.text(tl, tx, h - 6 * d, 11 * d, 0xFFFFFFFF, 1, false);
        }

        // Legend: the bar under the crosshair (or the latest), then each overlay's value.
        int li = st.cross >= 0 ? st.cross : n - 1;
        float lx = 8 * d, ly2 = st.topPad + 14 * d;
        double ref = li > 0 ? s.values[li - 1] : s.values[li];
        double chg = s.values[li] - ref, pct = ref == 0 ? 0 : chg / ref * 100;
        int dc = chg >= 0 ? UP : DOWN;
        String[] parts = {"O", price(s.open[li]), "H", price(s.hi[li]), "L", price(s.lo[li]),
                "C", price(s.values[li])};
        for (int k = 0; k < parts.length; k += 2) {
            p.text(parts[k], lx, ly2, 11 * d, AXIS_TEXT, 0, false);
            lx += p.textWidth(parts[k], 11 * d, false) + 3 * d;
            p.text(parts[k + 1], lx, ly2, 11 * d, dc, 0, false);
            lx += p.textWidth(parts[k + 1], 11 * d, false) + 9 * d;
        }
        String c2 = String.format(Locale.US, "%s%s (%s%.2f%%)", chg >= 0 ? "+" : "", price(chg),
                chg >= 0 ? "+" : "", pct);
        p.text(c2, lx, ly2, 11 * d, dc, 0, false);
        float lineEnd = lx + p.textWidth(c2, 11 * d, false);
        lx = 8 * d;
        float ly3 = ly2 + 15 * d;
        String[] names = {"VWAP", "MA9", "MA20", "MA50", "MA200"};
        int[] lb = {VWAP, MA9, MA20, MA50, MA200};
        double[][] la = {st.vwap, st.ma9, st.ma20, st.ma50, st.ma200};
        int[] lcol = {C_VWAP, C_MA9, C_MA20, C_MA50, C_MA200};
        for (int k = 0; k < lb.length; k++) {
            if ((st.ind & lb[k]) == 0) continue;
            String v = la[k] == null ? "n/a" : Double.isNaN(la[k][li]) ? "-" : price(la[k][li]);
            String txt = names[k] + " " + v;
            p.text(txt, lx, ly3, 10.5f * d, lcol[k], 0, false);
            lx += p.textWidth(txt, 10.5f * d, false) + 12 * d;
        }
        if (st.ext && intra && !st.inSession[li]) {
            String lbl = sessionName(s, s.times[li]);
            // On a narrow screen it drops below the averages instead of sitting on the prices.
            float lw = p.textWidth(lbl, 10 * d, true);
            boolean room = lineEnd + lw + 20 * d < xr - 8 * d;
            p.text(lbl, room ? xr - 8 * d : 8 * d,
                    room ? ly2 : ly3 + (st.showRate ? 31 : 15) * d, 10 * d,
                    0xFFFFC857, room ? 2 : 0, true);
        }

        // The setup rating: one score per timeframe, green for bullish, red for bearish.
        if (st.showRate) {
            float sx = 8 * d, sy = st.topPad + 46 * d;
            if (st.rates == null) {
                p.text("Setup rating: loading...", sx, sy, 10 * d, AXIS_TEXT, 0, false);
            } else {
                // Top down: weekly first, ending at the timeframe you picked.
                for (int k = 0; k <= st.rateSel && k < st.rates.length; k++) {
                    Rating.Result r = st.rates[k];
                    if (k > 0) {
                        p.text("›", sx - 6 * d, sy, 10 * d, 0xFF4A5360, 0, false);
                    }
                    p.text(Rating.TF[k], sx, sy, 10 * d, AXIS_TEXT, 0, false);
                    sx += p.textWidth(Rating.TF[k], 10 * d, false) + 3 * d;
                    String v = r == null ? "..." : r.ok ? Rating.signed(r.score) : "n/a";
                    int col = r == null || !r.ok ? AXIS_TEXT : r.score >= 25 ? UP
                            : r.score <= -25 ? DOWN : 0xFFC9D1D9;
                    p.text(v, sx, sy, 10 * d, col, 0, true);
                    sx += p.textWidth(v, 10 * d, true) + 14 * d;
                }
            }
        }
    }

    /**
     * Which part of the day a bar outside regular hours belongs to. US stocks: pre-market
     * 4:00-9:30, after hours 4:00-8:00 pm, overnight 8:00 pm-4:00 am (exchange time).
     */
    static String sessionName(MarketData.Series s, long t) {
        int m = minuteOfDay(s, t);
        if (m >= 20 * 60 || m < 4 * 60) return "OVERNIGHT";
        return m < Math.max(0, s.sesStart) ? "PRE-MARKET" : "AFTER HOURS";
    }

    static float bx(State st, int i, float xr, float rightPad, float sp) {
        return xr - rightPad - (st.end - i) * sp - sp / 2;
    }

    private static float py(double v, double max, double min, float top, float h) {
        return top + (float) ((max - v) / (max - min)) * h;
    }

    private static void overlay(Pen p, State st, double[] a, int i0, int i1, float xr,
                                float rightPad, float sp, double max, double min, float top,
                                float h, float width, int color, boolean dayBreaks) {
        float[] xs = new float[i1 - i0 + 1], ys = new float[i1 - i0 + 1];
        int k = 0;
        long lastDay = Long.MIN_VALUE;
        for (int i = i0; i <= i1; i++) {
            long dd = dayBreaks ? day(st.s, st.s.times[i]) : 0;
            if (Double.isNaN(a[i]) || dd != lastDay && k > 0 && dayBreaks) {
                if (k > 1) p.poly(xs, ys, k, width, color);
                k = 0;
            }
            lastDay = dd;
            if (Double.isNaN(a[i])) continue;
            xs[k] = bx(st, i, xr, rightPad, sp);
            ys[k] = py(a[i], max, min, top, h);
            k++;
        }
        if (k > 1) p.poly(xs, ys, k, width, color);
    }

    private static void tag(Pen p, String text, float x, float y, float w, float d, int bg,
                            int fg) {
        p.rect(x + 2 * d, y - 9 * d, x + w, y + 9 * d, bg);
        p.text(text, x + w - 6 * d, y + 4 * d, 11 * d, fg, 2, true);
    }

    private static final SimpleDateFormat F_HM = fmt("HH:mm"), F_MD = fmt("MMM d"),
            F_MY = fmt("MMM yyyy"), F_YY = fmt("yyyy"), F_M3 = fmt("MMM"), F_M1 = fmt("M"),
            F_CROSS_I = fmt("EEE MMM d  HH:mm"), F_CROSS_D = fmt("EEE MMM d, yyyy");

    /** Formats in exchange time (times are shifted by the exchange's offset first). */
    private static SimpleDateFormat fmt(String pattern) {
        TimeZone tz = TimeZone.getTimeZone("UTC");
        SimpleDateFormat f = new SimpleDateFormat(pattern, Locale.US);
        f.setTimeZone(tz);
        return f;
    }
}
