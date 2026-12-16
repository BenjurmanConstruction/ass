package app.easywake;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Reads volume at the turns: where price bounced or was rejected, was the volume there heavy
 * or light? Also notes single bars of very heavy volume and tests of VWAP. A turn on heavy
 * volume is a level somebody defended; a turn on light volume is just a pause and is more
 * likely to be tested again. Pure Java (tools/rating-check/TVolRead).
 */
final class VolRead {
    static final int BOUNCE = 0, REJECT = 1, HEAVY = 2, VWAP_BOUNCE = 3, VWAP_REJECT = 4;
    /** Volume against normal: at or over HIGH is heavy, at or under LOW is light. */
    static final double HIGH = 1.5, LOW = 0.75, VERY = 2.5;

    static final class Ev {
        int bar, kind;
        long time;
        double price, rel;
        /** For a heavy bar: where it closed in its own range, 0 (low) to 1 (high). */
        double closePos = Double.NaN;

        /** +1 heavy volume, -1 light, 0 ordinary. */
        int weight() {
            return rel >= HIGH ? 1 : rel <= LOW ? -1 : 0;
        }

        String tag() {
            String k = kind == BOUNCE ? "B" : kind == REJECT ? "R" : kind == VWAP_BOUNCE ? "VB"
                    : kind == VWAP_REJECT ? "VR" : "H";
            return k + String.format(Locale.US, " %.1f×", rel);
        }
    }

    static final class Out {
        boolean ok;
        String why = "";
        /** Each bar's volume against normal for that bar (NaN when it can't be judged). */
        double[] rel = new double[0];
        final List<Ev> events = new ArrayList<>();
        /** The newest confirmed bounce and rejection, or null. */
        Ev lastBounce, lastReject;
        /** -100 (volume backs the sellers) to +100 (volume backs the buyers). */
        int lean;
        final List<String> up = new ArrayList<>();
        final List<String> down = new ArrayList<>();
        final List<String> notes = new ArrayList<>();
    }

    private VolRead() {
    }

    /** True when bars are closer together than a day. */
    static boolean intraday(MarketData.Series s) {
        int n = s.times.length;
        if (n < 3) return false;
        long gap = Long.MAX_VALUE;
        for (int i = Math.max(1, n - 10); i < n; i++) gap = Math.min(gap, s.times[i] - s.times[i - 1]);
        return gap < 20 * 3600000L;
    }

    /**
     * Each bar's volume against normal. On intraday charts normal is the same time of day on
     * the earlier days loaded (the open and close are always busy, so comparing with the
     * bars just before would flag them every day); with fewer than two earlier days, or on
     * daily charts, normal is the average of the 20 bars before.
     */
    static double[] relVol(MarketData.Series s) {
        int n = s.values.length;
        double[] rel = new double[n];
        boolean intra = intraday(s);
        Map<Integer, double[]> slots = new HashMap<>();
        List<double[]> today = new ArrayList<>();
        long day = Long.MIN_VALUE;
        double run = 0;
        for (int i = 0; i < n; i++) {
            double v = i < s.volume.length ? s.volume[i] : 0;
            double base = Double.NaN;
            if (intra) {
                long d = Math.floorDiv(s.times[i] / 1000 + s.gmtOffset, 86400L);
                if (d != day) {
                    // Yesterday's bars join the record only once the day is over.
                    for (double[] t : today) {
                        double[] a = slots.get((int) t[0]);
                        if (a == null) {
                            a = new double[2];
                            slots.put((int) t[0], a);
                        }
                        a[0] += t[1];
                        a[1]++;
                    }
                    today.clear();
                    day = d;
                }
                int slot = FullChart.minuteOfDay(s, s.times[i]);
                double[] a = slots.get(slot);
                if (a != null && a[1] >= 2 && a[0] > 0) base = a[0] / a[1];
                if (v > 0) today.add(new double[]{slot, v});
            }
            if (Double.isNaN(base) && i >= 20) {
                double sum = run;
                base = sum > 0 ? sum / 20 : Double.NaN;
            }
            rel[i] = v > 0 && !Double.isNaN(base) && base > 0 ? v / base : Double.NaN;
            run += v;
            if (i >= 20 && i - 20 < s.volume.length) run -= s.volume[i - 20];
        }
        return rel;
    }

    /**
     * The volume of a turn: the busiest of the bar and its two neighbours when any of them
     * was heavy (the climax bar is what matters), otherwise their average, so a turn only
     * reads as light when the whole turn was quiet.
     */
    private static double turnVol(double[] rel, int i) {
        double best = Double.NaN, sum = 0;
        int c = 0;
        for (int k = Math.max(0, i - 1); k <= Math.min(rel.length - 1, i + 1); k++) {
            if (Double.isNaN(rel[k])) continue;
            if (Double.isNaN(best) || rel[k] > best) best = rel[k];
            sum += rel[k];
            c++;
        }
        if (c == 0) return Double.NaN;
        return best >= HIGH ? best : sum / c;
    }

    private static Ev ev(MarketData.Series s, int bar, int kind, double price, double rel) {
        Ev e = new Ev();
        e.bar = bar;
        e.kind = kind;
        e.time = s.times[bar];
        e.price = price;
        e.rel = rel;
        return e;
    }

    /** vwapOk: whether VWAP means anything on these bars (intraday, an hour or less). */
    static Out read(MarketData.Series s, boolean vwapOk) {
        return read(s, vwapOk, false);
    }

    /**
     * liveLast: the newest bar is still forming, so its volume is only part of a bar. It is
     * left out of the heavy-bar and VWAP notes (turns already need three finished bars).
     */
    static Out read(MarketData.Series s, boolean vwapOk, boolean liveLast) {
        try {
            return read0(s, vwapOk, liveLast);
        } catch (Throwable t) {
            Out o = new Out();
            o.why = "The volume couldn't be read";
            return o;
        }
    }

    private static Out read0(MarketData.Series s, boolean vwapOk, boolean liveLast) {
        Out o = new Out();
        if (s == null || !s.ok() || s.hi.length != s.values.length) {
            o.why = "No data";
            return o;
        }
        int n = s.values.length;
        if (n < 30) {
            o.why = "Not enough bars";
            return o;
        }
        o.rel = relVol(s);
        int judged = 0;
        for (double r : o.rel) if (!Double.isNaN(r)) judged++;
        if (judged < 10) {
            o.why = "No volume is reported for this one (indexes don't trade)";
            return o;
        }
        // Turns: a high with three lower highs each side is a rejection, a low with three
        // higher lows each side is a bounce. The volume of the turn is the busiest of the
        // bar and its two neighbours.
        boolean[] pivot = new boolean[n];
        for (int i = 3; i < n - 3; i++) {
            boolean top = true, bottom = true;
            for (int k = 1; k <= 3; k++) {
                if (s.hi[i] <= s.hi[i - k] || s.hi[i] < s.hi[i + k]) top = false;
                if (s.lo[i] >= s.lo[i - k] || s.lo[i] > s.lo[i + k]) bottom = false;
            }
            if (!top && !bottom) continue;
            double rv = turnVol(o.rel, i);
            if (Double.isNaN(rv)) continue;
            pivot[i] = true;
            if (top) {
                Ev e = ev(s, i, REJECT, s.hi[i], rv);
                o.events.add(e);
                o.lastReject = e;
            }
            if (bottom) {
                Ev e = ev(s, i, BOUNCE, s.lo[i], rv);
                o.events.add(e);
                o.lastBounce = e;
            }
        }
        // Single bars of very heavy volume that aren't themselves a turn.
        int stop = liveLast ? n - 1 : n;
        for (int i = 1; i < stop; i++) {
            if (Double.isNaN(o.rel[i]) || o.rel[i] < VERY) continue;
            boolean near = false;
            for (int k = Math.max(0, i - 1); k <= Math.min(n - 1, i + 1); k++) near |= pivot[k];
            if (near) continue;
            Ev e = ev(s, i, HEAVY, s.values[i], o.rel[i]);
            double range = s.hi[i] - s.lo[i];
            e.closePos = range > 0 ? (s.values[i] - s.lo[i]) / range : 0.5;
            o.events.add(e);
        }
        // Tests of VWAP.
        if (vwapOk && intraday(s)) {
            double[] vw = FullChart.vwap(s);
            int lastB = -9, lastR = -9;
            for (int i = 1; i < stop; i++) {
                if (Double.isNaN(vw[i]) || Double.isNaN(vw[i - 1]) || Double.isNaN(o.rel[i])) {
                    continue;
                }
                boolean wasOver = s.values[i - 1] > vw[i - 1];
                if (wasOver && s.lo[i] <= vw[i] && s.values[i] > vw[i] && i - lastB > 3) {
                    o.events.add(ev(s, i, VWAP_BOUNCE, vw[i], o.rel[i]));
                    lastB = i;
                } else if (!wasOver && s.hi[i] >= vw[i] && s.values[i] < vw[i]
                        && i - lastR > 3) {
                    o.events.add(ev(s, i, VWAP_REJECT, vw[i], o.rel[i]));
                    lastR = i;
                }
            }
        }
        java.util.Collections.sort(o.events, new java.util.Comparator<Ev>() {
            @Override
            public int compare(Ev a, Ev b) {
                return Integer.compare(a.bar, b.bar);
            }
        });
        verdict(s, o);
        o.ok = true;
        return o;
    }

    private static String x(double rel) {
        return String.format(Locale.US, "%.1f× normal", rel);
    }

    /** What the last turns say about who has the volume behind them. */
    private static void verdict(MarketData.Series s, Out o) {
        int n = s.values.length;
        double last = s.values[n - 1];
        double lean = 0;
        Ev b = o.lastBounce != null && n - o.lastBounce.bar <= 80 ? o.lastBounce : null;
        Ev r = o.lastReject != null && n - o.lastReject.bar <= 80 ? o.lastReject : null;
        if (b != null) {
            String at = FullChart.price(b.price);
            if (last < b.price) {
                if (b.weight() > 0) {
                    lean -= 45;
                    o.down.add("Fell back under " + at + ", where it had bounced on heavy "
                            + "volume (" + x(b.rel) + "): that support failed");
                } else {
                    lean -= 15;
                    o.down.add("Under its last bounce at " + at);
                }
            } else if (b.weight() > 0) {
                lean += 40;
                o.up.add("Last bounce, at " + at + ", came on heavy volume (" + x(b.rel)
                        + "): buyers defended it");
            } else if (b.weight() < 0) {
                lean += 5;
                o.notes.add("Last bounce, at " + at + ", came on light volume (" + x(b.rel)
                        + "): a weak bounce, often tested again");
            } else {
                lean += 15;
                o.notes.add("Last bounce at " + at + " on ordinary volume (" + x(b.rel) + ")");
            }
        }
        if (r != null) {
            String at = FullChart.price(r.price);
            if (last > r.price) {
                if (r.weight() > 0) {
                    lean += 45;
                    o.up.add("Broke over " + at + ", where it had been rejected on heavy "
                            + "volume (" + x(r.rel) + "): that resistance gave way");
                } else {
                    lean += 15;
                    o.up.add("Over its last rejection at " + at);
                }
            } else if (r.weight() > 0) {
                lean -= 40;
                o.down.add("Last rejection, at " + at + ", came on heavy volume (" + x(r.rel)
                        + "): sellers defended it");
            } else if (r.weight() < 0) {
                lean -= 5;
                o.notes.add("Last rejection, at " + at + ", came on light volume ("
                        + x(r.rel) + "): buyers just ran out, so it's more likely to "
                        + "break on another try");
            } else {
                lean -= 15;
                o.notes.add("Last rejection at " + at + " on ordinary volume (" + x(r.rel)
                        + ")");
            }
        }
        o.lean = (int) Math.round(Math.max(-100, Math.min(100, lean)));
    }

    /**
     * How much of each day's official volume the intraday bars add up to: {average share
     * (1 = all of it), days compared}. The newest intraday day is skipped (it may not be
     * over). Bars miss the opening and closing auctions and some off-exchange prints, so
     * well under 1 is normal; what matters is that it's steady from day to day.
     */
    static double[] coverage(MarketData.Series intra, MarketData.Series daily) {
        if (intra == null || daily == null || !intra.ok() || !daily.ok()) return new double[]{0, 0};
        Map<Long, Double> perDay = new java.util.LinkedHashMap<>();
        long newest = Long.MIN_VALUE;
        for (int i = 0; i < intra.values.length && i < intra.volume.length; i++) {
            long d = Math.floorDiv(intra.times[i] / 1000 + intra.gmtOffset, 86400L);
            newest = Math.max(newest, d);
            Double sum = perDay.get(d);
            perDay.put(d, (sum == null ? 0 : sum) + intra.volume[i]);
        }
        double total = 0;
        int days = 0;
        for (int k = 0; k < daily.values.length && k < daily.volume.length; k++) {
            long d = Math.floorDiv(daily.times[k] / 1000 + daily.gmtOffset, 86400L);
            Double sum = perDay.get(d);
            if (sum == null || d == newest || daily.volume[k] <= 0 || sum <= 0) continue;
            total += sum / daily.volume[k];
            days++;
        }
        return new double[]{days == 0 ? 0 : total / days, days};
    }

    /** One event in a sentence. when is its time, already formatted. */
    static String describe(Ev e, String when) {
        String vol = e.weight() > 0 ? "heavy volume" : e.weight() < 0 ? "light volume"
                : "ordinary volume";
        String at = FullChart.price(e.price);
        String head = when + ": ";
        switch (e.kind) {
            case BOUNCE:
                return head + "bounced at " + at + " on " + vol + " (" + x(e.rel) + ")";
            case REJECT:
                return head + "rejected at " + at + " on " + vol + " (" + x(e.rel) + ")";
            case VWAP_BOUNCE:
                return head + "bounced off VWAP (" + at + ") on " + vol + " (" + x(e.rel) + ")";
            case VWAP_REJECT:
                return head + "rejected at VWAP (" + at + ") on " + vol + " (" + x(e.rel) + ")";
            default:
                return head + "very heavy volume (" + x(e.rel) + ") at " + at + ": "
                        + (e.closePos >= 0.67 ? "closed near its high, buyers won the bar"
                        : e.closePos <= 0.33 ? "closed near its low, sellers won the bar"
                        : "closed mid-bar, a fight with little progress");
        }
    }
}
