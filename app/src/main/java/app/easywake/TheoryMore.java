package app.easywake;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * More reads for Market Theory, shown as their own cards. None of them moves the three
 * scores: each is a second opinion in plain words. Pure Java
 * (tools/theory-check/TTheoryMore).
 *
 * Warning signs, heavy selling and buying days, highs against lows, up against down volume,
 * the gap, chip stocks, SPY options levels, the earnings scoreboard, days like today, and
 * the grade on the morning call.
 */
final class TheoryMore {
    private TheoryMore() {
    }

    /** One card: a title, its lines, and small print underneath. */
    static final class Sec {
        String title = "", note = "";
        /** +1 reads bullish, -1 bearish, 0 neither (tints the first line). */
        int lean;
        final List<String> lines = new ArrayList<>();
    }

    private static String f(String fmt, Object... a) {
        return String.format(Locale.US, fmt, a);
    }

    private static boolean has(MarketData.Series s, int bars) {
        return s != null && s.ok() && s.values != null && s.values.length >= bars;
    }

    private static Calendar ny(long t) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("America/New_York"));
        c.setTimeInMillis(t);
        return c;
    }

    private static double pct(double[] c, int back) {
        return (c[c.length - 1] / c[c.length - 1 - back] - 1) * 100;
    }

    private static double max(double[] c, int from, int to) {
        double m = -Double.MAX_VALUE;
        for (int i = Math.max(0, from); i < to; i++) m = Math.max(m, c[i]);
        return m;
    }

    /** Every card that can be read from what loaded, in the order they're shown. */
    static List<Sec> read(Theory.In in, Theory.Out out) {
        List<Sec> all = new ArrayList<>();
        if (in == null) return all;
        Object[] made = new Object[8];
        try {
            made[0] = warnings(in);
        } catch (Throwable t) {
            made[0] = null;
        }
        try {
            made[1] = heavyDays(in);
        } catch (Throwable t) {
            made[1] = null;
        }
        try {
            made[2] = highsLows(in.wide);
        } catch (Throwable t) {
            made[2] = null;
        }
        try {
            made[3] = upVolume(in.quote);
        } catch (Throwable t) {
            made[3] = null;
        }
        try {
            made[4] = gap(in);
        } catch (Throwable t) {
            made[4] = null;
        }
        try {
            made[5] = chips(in.smh, in.spy);
        } catch (Throwable t) {
            made[5] = null;
        }
        try {
            made[6] = optionLevels(in.opt, in.spy);
        } catch (Throwable t) {
            made[6] = null;
        }
        try {
            made[7] = earningsBoard(in.quote, in.wide, in.now);
        } catch (Throwable t) {
            made[7] = null;
        }
        for (Object o : made) if (o != null) all.add((Sec) o);
        return all;
    }

    // ------------------------------------------------------------------ warning signs

    /**
     * Things that usually confirm a move and aren't. Only looked for when the S&P is close
     * to a three-month high (is the rally thin?) or a three-month low (is the selling thin?).
     */
    static Sec warnings(Theory.In in) {
        MarketData.Series sp = in.index[0];
        if (!has(sp, 70)) return null;
        Sec s = new Sec();
        s.title = "WARNING SIGNS";
        double[] c = sp.values;
        int n = c.length;
        double hi = max(c, n - 63, n), lo = -max(neg(c), n - 63, n);
        boolean nearHigh = c[n - 1] >= hi * 0.99, nearLow = c[n - 1] <= lo * 1.01;
        if (!nearHigh && !nearLow) {
            s.lines.add("Nothing to check right now: the S&P is in the middle of its "
                    + "three-month range. This looks for cracks when it's within 1% of a "
                    + "three-month high or low.");
            return s;
        }
        String[] name = {"The average stock (equal-weight S&P)", "Small caps (Russell 2000)",
                "Junk bonds", "Tech (the Nasdaq)", "Chip stocks"};
        MarketData.Series[] other = {in.rsp, in.index[3], in.hyg, in.index[1], in.smh};
        int bad = 0, seen = 0;
        for (int i = 0; i < other.length; i++) {
            if (!has(other[i], 70)) continue;
            double[] o = other[i].values;
            int m = o.length;
            double oh = max(o, m - 63, m), ol = -max(neg(o), m - 63, m);
            seen++;
            if (nearHigh && o[m - 1] < oh * 0.97) {
                bad++;
                s.lines.add(f("%s: %.1f%% under its own three-month high while the S&P is "
                        + "at its high.", name[i], (1 - o[m - 1] / oh) * 100));
            } else if (nearLow && o[m - 1] > ol * 1.03) {
                bad++;
                s.lines.add(f("%s: %.1f%% above its own three-month low while the S&P is "
                        + "at its low.", name[i], (o[m - 1] / ol - 1) * 100));
            }
        }
        // Breadth now against breadth the last time the S&P was about here.
        double[] br = breadth50(in.wide, 25);
        if (br != null && nearHigh) {
            seen++;
            double then = 0;
            for (int k = 10; k < br.length; k++) then = Math.max(then, br[k]);
            if (br[0] < then - 12) {
                bad++;
                s.lines.add(f("Fewer stocks are taking part: %.0f%% are above their 50-day "
                        + "average now, down from %.0f%% a few weeks ago, with the index "
                        + "no lower.", br[0], then));
            }
        } else if (br != null) {
            seen++;
            double then = 100;
            for (int k = 10; k < br.length; k++) then = Math.min(then, br[k]);
            if (br[0] > then + 12) {
                bad++;
                s.lines.add(f("Fewer stocks are breaking down: %.0f%% are above their 50-day "
                        + "average now, up from %.0f%% a few weeks ago, with the index no "
                        + "higher.", br[0], then));
            }
        }
        if (seen == 0) return null;
        String where = nearHigh ? "high" : "low";
        if (bad == 0) {
            s.lines.add(0, "The S&P is near a three-month " + where + " and everything "
                    + "checked is going with it (" + seen + " of " + seen + "). No cracks.");
            s.lean = nearHigh ? 1 : -1;
        } else {
            s.lines.add(0, f("The S&P is near a three-month %s, but %d of %d things that "
                    + "usually confirm it aren't. %s", where, bad, seen, nearHigh
                    ? (bad >= 3 ? "That's a thin rally: these often fade."
                    : "Worth watching, not a sell signal by itself.")
                    : (bad >= 3 ? "The selling is narrow: lows like this often hold."
                    : "Worth watching, not a buy signal by itself.")));
            s.lean = bad >= 3 ? (nearHigh ? -1 : 1) : 0;
        }
        s.note = "A divergence can last weeks before it matters. It says be pickier, not "
                + "get out.";
        return s;
    }

    private static double[] neg(double[] c) {
        double[] o = new double[c.length];
        for (int i = 0; i < c.length; i++) o[i] = -c[i];
        return o;
    }

    /** Percent of stocks above their 50-day average, today first, going back days. */
    static double[] breadth50(double[][] wide, int days) {
        if (wide == null) return null;
        double[] out = new double[days];
        int[] cnt = new int[days];
        for (double[] c : wide) {
            if (c == null || c.length < 50 + days) continue;
            int n = c.length;
            double sum = 0;
            for (int i = n - 50; i < n; i++) sum += c[i];
            for (int k = 0; k < days; k++) {
                int end = n - 1 - k;
                if (c[end] > sum / 50) out[k]++;
                cnt[k]++;
                sum += c[end - 50] - c[end];
            }
        }
        if (cnt[0] < 100) return null;
        for (int k = 0; k < days; k++) out[k] = 100 * out[k] / cnt[k];
        return out;
    }

    // ------------------------------------------------------------------ heavy days

    /** {heavy selling days, heavy buying days} in the last 25 sessions, or null. */
    static int[] heavyCount(MarketData.Series s) {
        if (!has(s, 30) || s.volume == null || s.volume.length != s.values.length) return null;
        int n = s.values.length, sell = 0, buy = 0, withVol = 0;
        for (int i = n - 25; i < n; i++) {
            if (s.volume[i] <= 0 || s.volume[i - 1] <= 0) continue;
            withVol++;
            double ch = (s.values[i] / s.values[i - 1] - 1) * 100;
            if (s.volume[i] <= s.volume[i - 1]) continue;
            if (ch <= -0.2) sell++;
            if (ch >= 0.2) buy++;
        }
        return withVol < 15 ? null : new int[]{sell, buy};
    }

    /**
     * Days an index fell 0.2% or more on bigger volume than the day before (big money
     * leaving), and the mirror for buying, over the last 25 sessions. Five or more selling
     * days is the classic warning.
     */
    static Sec heavyDays(Theory.In in) {
        String[] name = {"S&P 500", "Nasdaq"};
        int[][] got = {heavyCount(in.index[0]), heavyCount(in.index[1])};
        // The index's own volume is sometimes missing: SPY stands in for the S&P.
        if (got[0] == null) got[0] = heavyCount(in.spy);
        if (got[0] == null && got[1] == null) return null;
        Sec s = new Sec();
        s.title = "HEAVY SELLING AND BUYING DAYS";
        int worst = 0, best = 0;
        for (int i = 0; i < 2; i++) {
            if (got[i] == null) continue;
            worst = Math.max(worst, got[i][0]);
            best = Math.max(best, got[i][1]);
            s.lines.add(f("%s: %d heavy selling day%s and %d heavy buying day%s in the last "
                    + "five weeks.", name[i], got[i][0], got[i][0] == 1 ? "" : "s", got[i][1],
                    got[i][1] == 1 ? "" : "s"));
        }
        String say;
        if (worst >= 6) {
            say = "Big money has been selling into this market. Six or more of these in "
                    + "five weeks has come before most real corrections.";
            s.lean = -1;
        } else if (worst >= 5) {
            say = "Five heavy selling days is the usual warning line: rallies need "
                    + "watching more closely here.";
            s.lean = -1;
        } else if (best >= 5 && best >= worst + 2) {
            say = "More heavy buying than selling: big money has been adding.";
            s.lean = 1;
        } else {
            say = "Nothing unusual: a few of each is normal in a healthy market.";
        }
        s.lines.add(0, say);
        s.note = "A heavy day is a move of 0.2% or more on bigger volume than the day "
                + "before. Daily volume for the whole index is used, not 5-minute volume.";
        return s;
    }

    // ------------------------------------------------------------------ highs and lows

    /** {highs, lows} across the stocks: closes at the top or bottom of the last look days, back days ago. */
    static int[] hiLo(double[][] wide, int look, int back) {
        int hi = 0, lo = 0, seen = 0;
        for (double[] c : wide) {
            if (c == null || c.length < look + back + 1) continue;
            int end = c.length - 1 - back;
            double mx = -Double.MAX_VALUE, mn = Double.MAX_VALUE;
            for (int i = end - look + 1; i <= end; i++) {
                mx = Math.max(mx, c[i]);
                mn = Math.min(mn, c[i]);
            }
            seen++;
            if (c[end] >= mx) hi++;
            if (c[end] <= mn) lo++;
        }
        return seen < 100 ? null : new int[]{hi, lo, seen};
    }

    static Sec highsLows(double[][] wide) {
        if (wide == null) return null;
        int longest = 0;
        for (double[] c : wide) if (c != null) longest = Math.max(longest, c.length);
        // A year if that much loaded, else whatever did (about three months).
        int look = Math.min(250, longest - 12);
        if (look < 40) return null;
        int[] now = hiLo(wide, look, 0);
        if (now == null) return null;
        Sec s = new Sec();
        s.title = "NEW HIGHS AGAINST NEW LOWS";
        String span = look >= 240 ? "52-week" : look >= 100 ? "six-month" : "three-month";
        StringBuilder trail = new StringBuilder();
        double before = 0;
        int cnt = 0;
        for (int b = 9; b >= 0; b--) {
            int[] d = hiLo(wide, look, b);
            if (d == null) continue;
            trail.append(trail.length() == 0 ? "" : ", ").append(f("%+d", d[0] - d[1]));
            if (b >= 5) {
                before += d[0] - d[1];
                cnt++;
            }
        }
        int net = now[0] - now[1];
        s.lines.add(f("%d of the S&P 500's stocks closed at a %s high and %d at a %s low "
                + "(net %+d).", now[0], span, now[1], span, net));
        if (cnt > 0) {
            double was = before / cnt;
            String dir = net > was + 8 ? "improving" : net < was - 8 ? "getting worse"
                    : "about the same";
            s.lines.add(f("Net highs minus lows over the last ten days, oldest first: %s. "
                    + "That's %s against a week ago.", trail, dir));
            s.lean = net > 15 && net >= was ? 1 : net < -15 && net <= was ? -1 : 0;
        }
        if (now[0] >= 20 && now[1] >= 20) {
            s.lines.add("Lots of highs and lots of lows on the same day means a split "
                    + "market, which is usually an unstable one.");
        }
        s.note = "Uses the closes the heat map already loads (" + span + " window).";
        return s;
    }

    // ------------------------------------------------------------------ up and down volume

    /** quote rows are {today's volume, today's percent change, earnings time ms}. */
    static Sec upVolume(double[][] quote) {
        if (quote == null) return null;
        double up = 0, down = 0;
        int adv = 0, dec = 0;
        for (double[] q : quote) {
            if (q == null || q[0] <= 0 || Double.isNaN(q[1])) continue;
            if (q[1] > 0) {
                up += q[0];
                adv++;
            } else if (q[1] < 0) {
                down += q[0];
                dec++;
            }
        }
        if (adv + dec < 100 || up + down <= 0) return null;
        double share = 100 * up / (up + down);
        Sec s = new Sec();
        s.title = "UP VOLUME AGAINST DOWN VOLUME";
        String say;
        if (share >= 90) {
            say = "A 90% up day: nearly all the volume went into rising stocks. After a "
                    + "sell-off this is one of the better signs that a low is in.";
            s.lean = 1;
        } else if (share <= 10) {
            say = "A 90% down day: nearly all the volume went into falling stocks. That's "
                    + "panic selling. One doesn't mark a low, but lows usually have them.";
            s.lean = -1;
        } else if (share >= 70) {
            say = "Buyers are firmly in control today.";
            s.lean = 1;
        } else if (share <= 30) {
            say = "Sellers are firmly in control today.";
            s.lean = -1;
        } else {
            say = "Mixed: neither side has control.";
        }
        s.lines.add(f("%.0f%% of today's volume in S&P 500 stocks is in stocks that are up "
                + "(%d up, %d down). %s", share, adv, dec, say));
        s.note = "Each stock's total volume for the day, not 5-minute bars. Early in the "
                + "day it moves around a lot.";
        return s;
    }

    // ------------------------------------------------------------------ the gap

    /**
     * Today's opening gap in the S&P (from SPY's daily bars, or what futures point to before
     * the open) and how gaps like it have played out over the bars loaded.
     */
    static Sec gap(Theory.In in) {
        MarketData.Series s = in.spy;
        if (!has(s, 120) || s.open == null || s.open.length != s.values.length
                || s.hi.length != s.values.length || s.times == null) {
            return null;
        }
        int n = s.values.length;
        double g = Double.NaN;
        boolean ahead = false;
        int lastIdx = n;
        if (in.live && Theory.ymd(s.times[n - 1]) == Theory.ymd(in.now) && s.open[n - 1] > 0) {
            int m = ny(in.now).get(Calendar.HOUR_OF_DAY) * 60 + ny(in.now).get(Calendar.MINUTE);
            if (m >= 570) {
                g = (s.open[n - 1] / s.values[n - 2] - 1) * 100;
                lastIdx = n - 1;
            }
        }
        if (Double.isNaN(g) && in.live) {
            g = TheoryX.sinceClose(in.es, in.now);
            ahead = true;
        }
        if (!in.live) {
            g = (s.open[n - 1] / s.values[n - 2] - 1) * 100;
            lastIdx = n - 1;
        }
        if (Double.isNaN(g)) return null;
        Sec sec = new Sec();
        sec.title = "THE GAP";
        if (Math.abs(g) < 0.15) {
            sec.lines.add(f("No real gap %s (%+.2f%%). Nothing to read here.", ahead
                    ? "pointed to for the next open" : "at today's open", g));
            return sec;
        }
        int cnt = 0, filled = 0, went = 0;
        double lo = Math.abs(g) * 0.6, hi = Math.max(Math.abs(g) * 1.8, Math.abs(g) + 0.2);
        for (int i = 1; i < lastIdx; i++) {
            if (s.open[i] <= 0) continue;
            double pg = (s.open[i] / s.values[i - 1] - 1) * 100;
            if (pg * g <= 0 || Math.abs(pg) < lo || Math.abs(pg) > hi) continue;
            cnt++;
            boolean fill = g > 0 ? s.lo[i] <= s.values[i - 1] : s.hi[i] >= s.values[i - 1];
            if (fill) filled++;
            if (g > 0 ? s.values[i] > s.open[i] : s.values[i] < s.open[i]) went++;
        }
        String dir = g > 0 ? "up" : "down";
        sec.lines.add(f("%s a gap %s of %.2f%%.", ahead ? "Futures point to" : "Today opened "
                + "with", dir, Math.abs(g)));
        if (cnt < 8) {
            sec.lines.add("Too few gaps this size in the history loaded to say how they "
                    + "usually go.");
            return sec;
        }
        double pf = 100.0 * filled / cnt, pw = 100.0 * went / cnt;
        sec.lines.add(f("Of %d gaps %s of about this size in the last two years, %.0f%% "
                + "were filled the same day (price got back to the prior close) and "
                + "%.0f%% closed further %s than they opened.", cnt, dir, pf, pw, dir));
        sec.lines.add(pf >= 60 ? "Gaps like this get filled more often than not: chasing "
                + "the open has been the losing side." : pf <= 35 ? "Gaps like this usually "
                + "hold: fading the open has been the losing side." : "No strong habit "
                + "either way: let the first half hour show its hand.");
        sec.lean = 0;
        sec.note = "Counted on SPY's daily bars. Past habits, not a forecast.";
        return sec;
    }

    // ------------------------------------------------------------------ chip stocks

    static Sec chips(MarketData.Series smh, MarketData.Series spy) {
        if (!has(smh, 60) || !has(spy, 60)) return null;
        int n = Math.min(smh.values.length, spy.values.length);
        double[] r = new double[n];
        for (int i = 0; i < n; i++) {
            r[i] = smh.values[smh.values.length - n + i] / spy.values[spy.values.length - n + i];
        }
        double avg = 0;
        for (int i = n - 20; i < n; i++) avg += r[i];
        avg /= 20;
        double month = (r[n - 1] / r[n - 22] - 1) * 100, week = (r[n - 1] / r[n - 6] - 1) * 100;
        Sec s = new Sec();
        s.title = "CHIP STOCKS AGAINST THE MARKET";
        boolean above = r[n - 1] > avg;
        String say;
        if (above && month > 1.5) {
            say = "Chips are leading. They tend to turn first, so this backs the rally.";
            s.lean = 1;
        } else if (!above && month < -1.5) {
            say = "Chips are lagging. They tend to turn first, so treat rallies in the "
                    + "indexes with more suspicion.";
            s.lean = -1;
        } else if (above && week > 1) {
            say = "Chips have started to pick up against the market this week.";
        } else if (!above && week < -1) {
            say = "Chips have started to slip against the market this week.";
        } else {
            say = "Chips are moving with the market: no early tell.";
        }
        s.lines.add(f("Chip stocks (SMH) against the S&P: %+.1f%% over a month, %+.1f%% "
                + "over a week. %s", month, week, say));
        return s;
    }

    // ------------------------------------------------------------------ options levels

    static Sec optionLevels(TheoryX.Opt o, MarketData.Series spy) {
        if (o == null || !o.ok || !has(spy, 2)) return null;
        double px = spy.values[spy.values.length - 1];
        Sec s = new Sec();
        s.title = "OPTIONS LEVELS FOR SPY";
        if (!Double.isNaN(o.move0) && o.exp0 > 0) {
            s.lines.add(f("Options are pricing a move of about %.2f (%.1f%%) either way by "
                    + "the close on %s: roughly %s to %s.", o.move0, o.move0 / px * 100,
                    Econ.dayLong(o.exp0), FullChart.price(px - o.move0),
                    FullChart.price(px + o.move0)));
        }
        if (!Double.isNaN(o.moveW) && o.expW > 0 && o.expW != o.exp0) {
            s.lines.add(f("By %s they're pricing about %.2f (%.1f%%) either way: roughly "
                    + "%s to %s.", Econ.dayLong(o.expW), o.moveW, o.moveW / px * 100,
                    FullChart.price(px - o.moveW), FullChart.price(px + o.moveW)));
        }
        if (o.callTop != null && o.callTop.length > 0) {
            s.lines.add("Most call contracts above price (likely ceilings): "
                    + strikes(o.callTop, o.callTopOi) + ".");
        }
        if (o.putTop != null && o.putTop.length > 0) {
            s.lines.add("Most put contracts below price (likely floors): "
                    + strikes(o.putTop, o.putTopOi) + ".");
        }
        if (s.lines.isEmpty()) return null;
        s.note = "From Cboe's delayed SPY chain, expirations in the next week. The priced "
                + "move is the cost of the at-the-money call plus put. Price ends inside "
                + "it about two times in three.";
        return s;
    }

    private static String strikes(double[] k, double[] oi) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < k.length; i++) {
            sb.append(i == 0 ? "" : ", ").append(FullChart.price(k[i])).append(f(" (%.0fk)",
                    oi[i] / 1000));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ earnings scoreboard

    /** Trading days (Monday to Friday) from the session that first traded on news at t to the latest one. */
    static int sessionsAgo(long t, long now) {
        Calendar r = ny(t);
        // News after 4 PM is traded the next session.
        if (r.get(Calendar.HOUR_OF_DAY) >= 16) r.add(Calendar.DAY_OF_MONTH, 1);
        while (r.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY
                || r.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
            r.add(Calendar.DAY_OF_MONTH, 1);
        }
        Calendar l = ny(now);
        // Before the open the latest session is the day before.
        if (l.get(Calendar.HOUR_OF_DAY) * 60 + l.get(Calendar.MINUTE) < 570) {
            l.add(Calendar.DAY_OF_MONTH, -1);
        }
        while (l.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY
                || l.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
            l.add(Calendar.DAY_OF_MONTH, -1);
        }
        int a = Econ.ymd(r), b = Econ.ymd(l);
        if (a > b) return -1;
        int d = 0;
        while (a < b && d < 30) {
            r.add(Calendar.DAY_OF_MONTH, 1);
            int dow = r.get(Calendar.DAY_OF_WEEK);
            if (dow != Calendar.SATURDAY && dow != Calendar.SUNDAY) d++;
            a = Econ.ymd(r);
        }
        return d;
    }

    /**
     * How the S&P 500 companies that reported in the last week traded on the news: the move
     * on the first session after each report.
     */
    static Sec earningsBoard(double[][] quote, double[][] wide, long now) {
        if (quote == null || wide == null) return null;
        int up = 0, down = 0, big = 0, drop = 0;
        double sum = 0;
        List<double[]> rows = new ArrayList<>();
        for (int i = 0; i < quote.length && i < wide.length; i++) {
            double[] q = quote[i], c = wide[i];
            if (q == null || c == null || q.length < 3 || q[2] <= 0) continue;
            long t = (long) q[2];
            if (t > now || now - t > 8 * 86400000L) continue;
            int ago = sessionsAgo(t, now);
            if (ago < 0 || c.length < ago + 3) continue;
            int at = c.length - 1 - ago;
            double mv = (c[at] / c[at - 1] - 1) * 100;
            if (Double.isNaN(mv) || Math.abs(mv) > 60) continue;
            rows.add(new double[]{i, mv});
            sum += mv;
            if (mv > 0) up++;
            else down++;
            if (mv >= 5) big++;
            if (mv <= -5) drop++;
        }
        int n = rows.size();
        if (n == 0) return null;
        Sec s = new Sec();
        s.title = "EARNINGS SCOREBOARD";
        if (n < 5) {
            s.lines.add(n + " S&P 500 compan" + (n == 1 ? "y has" : "ies have") + " reported "
                    + "in the last week: too few to read the mood from.");
        } else {
            double share = 100.0 * up / n;
            s.lines.add(f("%d S&P 500 companies reported in the last week. %d rose on the "
                    + "news and %d fell (%.0f%% up), average move %+.1f%%. %d jumped 5%% "
                    + "or more, %d dropped 5%% or more.", n, up, down, share, sum / n, big,
                    drop));
            if (share >= 62 && sum / n > 0.5) {
                s.lines.add("The market is rewarding reports. That's a market that wants "
                        + "to go up.");
                s.lean = 1;
            } else if (share <= 40 && sum / n < -0.5) {
                s.lines.add("The market is punishing reports, even decent ones. That's a "
                        + "market looking for reasons to sell.");
                s.lean = -1;
            } else {
                s.lines.add("Reactions are mixed: no message from earnings.");
            }
        }
        java.util.Collections.sort(rows, new java.util.Comparator<double[]>() {
            @Override
            public int compare(double[] a, double[] b) {
                return Double.compare(Math.abs(b[1]), Math.abs(a[1]));
            }
        });
        StringBuilder sb = new StringBuilder("Biggest reactions: ");
        for (int i = 0; i < Math.min(6, n); i++) {
            sb.append(i == 0 ? "" : ", ").append(Sp500.ALL[(int) rows.get(i)[0]])
                    .append(f(" %+.1f%%", rows.get(i)[1]));
        }
        s.lines.add(sb.append('.').toString());
        s.note = "The move on the first session after each report. Report dates come from "
                + "Yahoo and can be off by a day.";
        return s;
    }

    // ------------------------------------------------------------------ days like today

    /**
     * past rows are {bar index in the S&P's daily series, week score, big-picture score,
     * mood} for each day of the backtest. Finds the days that read most like today on all
     * three and says what the S&P did next.
     */
    static String analogs(List<double[]> past, MarketData.Series sp, int week, int big,
                          int mood) {
        if (past == null || past.size() < 60 || !has(sp, 60) || week == Theory.NONE) return "";
        List<double[]> near = new ArrayList<>();
        for (double[] p : past) {
            double d = Math.abs(p[1] - week) / 100.0;
            int dims = 1;
            if (big != Theory.NONE && p[2] != Theory.NONE) {
                d += Math.abs(p[2] - big) / 100.0;
                dims++;
            }
            if (mood >= 0 && p[3] >= 0) {
                d += Math.abs(p[3] - mood) / 50.0;
                dims++;
            }
            near.add(new double[]{d / dims, p[0]});
        }
        java.util.Collections.sort(near, new java.util.Comparator<double[]>() {
            @Override
            public int compare(double[] a, double[] b) {
                return Double.compare(a[0], b[0]);
            }
        });
        // The closest days, but only ones that really are close, and not ten in a row
        // from the same week.
        List<Integer> pick = new ArrayList<>();
        for (double[] x : near) {
            if (x[0] > 0.2 || pick.size() >= 20) break;
            int k = (int) x[1];
            boolean dup = false;
            for (int q : pick) if (Math.abs(q - k) < 3) dup = true;
            if (!dup) pick.add(k);
        }
        if (pick.size() < 6) {
            return "Days like today: fewer than six days in the past year read like this "
                    + "one, so there's nothing fair to compare it with.";
        }
        int[] ahead = {1, 5, 20};
        String[] nm = {"next day", "a week later", "a month later"};
        StringBuilder sb = new StringBuilder(f("Days like today: the %d days in the past "
                + "year that read most like this one (same kind of scores and mood). "
                + "What the S&P did after them:", pick.size()));
        int n = sp.values.length;
        for (int j = 0; j < 3; j++) {
            int cnt = 0, up = 0;
            double sum = 0, worst = 0, best = 0;
            for (int k : pick) {
                if (k + ahead[j] >= n) continue;
                double mv = (sp.values[k + ahead[j]] / sp.values[k] - 1) * 100;
                cnt++;
                sum += mv;
                if (mv > 0) up++;
                worst = Math.min(worst, mv);
                best = Math.max(best, mv);
            }
            if (cnt < 5) continue;
            sb.append(f("\n%s: up %d of %d times, average %+.1f%%, worst %+.1f%%, best "
                    + "%+.1f%%.", nm[j].substring(0, 1).toUpperCase(Locale.US)
                    + nm[j].substring(1), up, cnt, sum / cnt, worst, best));
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------ the morning call, graded

    /** One day's grade: 1 right, -1 wrong, 0 no call or a flat day. */
    static final class Grade {
        int ymd, score, result;
        double move;
    }

    /**
     * calls are {ymd, Today score, SPY price when the morning reading was taken}. A call is
     * right when the S&P closed the day on the side the score leaned, measured from the
     * price at the reading. Scores inside 15 of zero aren't calls; moves under 0.1% are a
     * wash. Days that haven't closed yet are left out.
     */
    static List<Grade> grade(List<double[]> calls, MarketData.Series spy, long now) {
        List<Grade> out = new ArrayList<>();
        if (calls == null || !has(spy, 5) || spy.times == null) return out;
        int today = Theory.ymd(now);
        Calendar c = ny(now);
        boolean closed = c.get(Calendar.HOUR_OF_DAY) >= 16;
        for (double[] call : calls) {
            int ymd = (int) call[0];
            if (ymd > today || (ymd == today && !closed) || call[2] <= 0) continue;
            for (int i = spy.values.length - 1; i >= 0 && i >= spy.values.length - 200; i--) {
                if (Theory.ymd(spy.times[i]) != ymd) continue;
                Grade g = new Grade();
                g.ymd = ymd;
                g.score = (int) call[1];
                g.move = (spy.values[i] / call[2] - 1) * 100;
                if (Math.abs(g.score) < 15 || Math.abs(g.move) < 0.1) g.result = 0;
                else g.result = (g.score > 0) == (g.move > 0) ? 1 : -1;
                out.add(g);
                break;
            }
        }
        return out;
    }

    static String gradeLine(List<Grade> g) {
        int right = 0, wrong = 0, none = 0;
        for (Grade x : g) {
            if (x.result > 0) right++;
            else if (x.result < 0) wrong++;
            else none++;
        }
        if (right + wrong == 0) {
            return "No graded calls yet. Open Market Theory before 11 AM New York time on a "
                    + "trading day and that morning's Today score gets graded after the "
                    + "close.";
        }
        return f("Morning calls graded so far: %d right, %d wrong (%.0f%%)%s.%s", right,
                wrong, 100.0 * right / (right + wrong), none == 0 ? "" : ", plus " + none
                        + " with no call or a flat day", right + wrong < 20
                        ? " Too few to judge yet: it takes about twenty." : "");
    }
}
