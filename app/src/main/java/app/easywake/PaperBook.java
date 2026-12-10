package app.easywake;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Practice trading with pretend dollars: the account, the orders, how they fill against the
 * chart's prices, and the numbers for reviewing how it went. No Android in here, so every
 * rule can be checked off the phone. Nothing in it is real money or a real order.
 *
 * A trade starts PENDING if it waits for a price you set, becomes OPEN when it fills, and
 * CLOSED when its stop or target is hit or you close it yourself.
 */
final class PaperBook {
    static final int PENDING = 0, OPEN = 1, CLOSED = 2, CANCELLED = 3;
    static final int NO_RATING = 999;
    /** Day-trading buying power: four times what the account is worth. */
    static final double MARGIN = 4;

    static final class Trade {
        long id;
        String symbol = "";
        /** true: bought hoping it rises. false: sold short hoping it falls. */
        boolean lng = true;
        int qty;
        int state = OPEN;
        /** A waiting order's price, and whether it fills when price rises to it (a breakout
         * entry) or falls to it (a pullback entry). */
        double want = Double.NaN;
        boolean wantAbove;
        double entry = Double.NaN, exit = Double.NaN, stop = Double.NaN, target = Double.NaN;
        /** The stop when the trade opened: risk is measured from here even if you move it. */
        double firstStop = Double.NaN;
        long placed, opened, closed;
        /** The time of the newest bar already checked for this trade. */
        long seen;
        /** Why it closed: "stop", "target", "manual". */
        String reason = "";
        /** The chart timeframe and setup rating when you placed it, and your own note. */
        String tf = "";
        int rating = NO_RATING;
        String note = "";
        /** Best and worst price reached while open, for seeing what was left on the table. */
        double best = Double.NaN, worst = Double.NaN;
        /** Minutes after the exchange's midnight when it opened (-1 unknown). */
        int minuteOfDay = -1;

        double dir() {
            return lng ? 1 : -1;
        }

        /** Dollars made or lost; for an open trade, pass the current price. */
        double pnl(double price) {
            double p = state == CLOSED ? exit : price;
            return Double.isNaN(p) || Double.isNaN(entry) ? 0 : (p - entry) * dir() * qty;
        }

        /** Dollars at risk between entry and the first stop (NaN with no stop). */
        double risk() {
            return Double.isNaN(firstStop) || Double.isNaN(entry) ? Double.NaN
                    : Math.abs(entry - firstStop) * qty;
        }

        /** The result as a multiple of what was risked ("R"). */
        double r(double price) {
            double k = risk();
            return Double.isNaN(k) || k <= 0 ? Double.NaN : pnl(price) / k;
        }
    }

    /** Something that just happened, to tell the player about. */
    static final class Event {
        final Trade trade;
        final String text;

        Event(Trade t, String text) {
            this.trade = t;
            this.text = text;
        }
    }

    double start = 25000;
    final List<Trade> trades = new ArrayList<>();
    private long nextId = 1;

    // ------------------------------------------------------------------ the account

    double realized() {
        double sum = 0;
        for (Trade t : trades) if (t.state == CLOSED) sum += t.pnl(0);
        return sum;
    }

    /** What the account is worth with open trades counted at their entry price. */
    double balance() {
        return start + realized();
    }

    /** Dollars tied up in open and waiting trades. */
    double exposure() {
        double sum = 0;
        for (Trade t : trades) {
            if (t.state == OPEN) sum += t.entry * t.qty;
            else if (t.state == PENDING) sum += t.want * t.qty;
        }
        return sum;
    }

    double buyingPower() {
        return Math.max(0, balance() * MARGIN - exposure());
    }

    List<Trade> live(String symbol) {
        List<Trade> out = new ArrayList<>();
        for (Trade t : trades) {
            if ((t.state == OPEN || t.state == PENDING) && (symbol == null
                    || t.symbol.equals(symbol))) out.add(t);
        }
        return out;
    }

    List<Trade> closed() {
        List<Trade> out = new ArrayList<>();
        for (Trade t : trades) if (t.state == CLOSED) out.add(t);
        return out;
    }

    // ------------------------------------------------------------------ orders

    /**
     * Places a trade. want NaN buys or shorts now at price; otherwise it waits for want.
     * Returns null and fills why[0] if it can't be placed.
     */
    Trade place(String symbol, boolean lng, int qty, double price, double want, double stop,
                double target, long now, long lastBar, String[] why) {
        boolean waits = !Double.isNaN(want);
        double at = waits ? want : price;
        String bad = null;
        if (qty <= 0) bad = "Enter how many shares";
        else if (Double.isNaN(at) || at <= 0) bad = "No price yet";
        else if (at * qty > buyingPower() + 0.005) {
            bad = String.format(Locale.US, "That's $%,.0f; you have $%,.0f of buying power",
                    at * qty, buyingPower());
        } else if (!Double.isNaN(stop) && (lng ? stop >= at : stop <= at)) {
            bad = lng ? "The stop has to be below the entry" : "The stop has to be above the entry";
        } else if (!Double.isNaN(target) && (lng ? target <= at : target >= at)) {
            bad = lng ? "The target has to be above the entry"
                    : "The target has to be below the entry";
        }
        if (bad != null) {
            if (why != null && why.length > 0) why[0] = bad;
            return null;
        }
        Trade t = new Trade();
        t.id = nextId++;
        t.symbol = symbol;
        t.lng = lng;
        t.qty = qty;
        t.stop = t.firstStop = stop;
        t.target = target;
        t.placed = now;
        // Nothing from before this moment may fill it, whatever chart is looked at later.
        t.seen = Math.max(lastBar, now);
        if (waits) {
            t.state = PENDING;
            t.want = want;
            t.wantAbove = want > price;
        } else {
            open(t, price, now);
        }
        trades.add(t);
        return t;
    }

    private static void open(Trade t, double price, long when) {
        t.state = OPEN;
        t.entry = t.best = t.worst = price;
        t.opened = when;
    }

    private static void close(Trade t, double price, long when, String reason) {
        t.state = CLOSED;
        t.exit = price;
        t.closed = when;
        t.reason = reason;
        track(t, price, price);
    }

    private static void track(Trade t, double hi, double lo) {
        double good = t.lng ? hi : lo, bad = t.lng ? lo : hi;
        if (Double.isNaN(t.best) || (t.lng ? good > t.best : good < t.best)) t.best = good;
        if (Double.isNaN(t.worst) || (t.lng ? bad < t.worst : bad > t.worst)) t.worst = bad;
    }

    /** Closes an open trade at price, or cancels one that's still waiting. */
    void closeNow(Trade t, double price, long now) {
        if (t.state == PENDING) t.state = CANCELLED;
        else if (t.state == OPEN && !Double.isNaN(price)) close(t, price, now, "manual");
    }

    /** Moves the stop or target of a live trade; false if the new price makes no sense. */
    boolean amend(Trade t, double stop, double target, double price) {
        double at = t.state == PENDING ? t.want : price;
        if (!Double.isNaN(stop) && (t.lng ? stop >= at : stop <= at)) return false;
        if (!Double.isNaN(target) && (t.lng ? target <= at : target >= at)) return false;
        t.stop = stop;
        t.target = target;
        if (t.state == PENDING || Double.isNaN(t.firstStop)) t.firstStop = stop;
        return true;
    }

    // ------------------------------------------------------------------ fills

    /**
     * Runs one price bar past every live trade in symbol. Waiting orders fill when the bar
     * reaches their price (at the open if it gapped past). Open trades close at the stop or
     * the target; if one bar touches both, the stop is assumed to have come first, because
     * there's no telling and the cautious answer is the honest one.
     */
    void onBar(String symbol, double o, double h, double l, double c, long time,
               List<Event> out) {
        for (Trade t : trades) {
            if (!t.symbol.equals(symbol) || time <= t.seen) continue;
            if (t.state != PENDING && t.state != OPEN) continue;
            t.seen = time;
            if (t.state == PENDING) {
                boolean hit = t.wantAbove ? h >= t.want : l <= t.want;
                if (!hit) continue;
                // Gapped past the price: you get the open, not the price you wanted.
                double px = t.wantAbove ? Math.max(t.want, o) : Math.min(t.want, o);
                open(t, px, time);
                if (out != null) out.add(new Event(t, "Filled: " + describe(t)));
                // The same bar can't be trusted for the exit: its high and low may have come
                // before the fill.
                track(t, c, c);
                continue;
            }
            boolean stopHit = !Double.isNaN(t.stop) && (t.lng ? l <= t.stop : h >= t.stop);
            boolean targetHit = !Double.isNaN(t.target)
                    && (t.lng ? h >= t.target : l <= t.target);
            if (stopHit) {
                double px = t.lng ? Math.min(t.stop, o) : Math.max(t.stop, o);
                close(t, px, time, "stop");
                if (out != null) out.add(new Event(t, "Stopped out: " + result(t)));
            } else if (targetHit) {
                double px = t.lng ? Math.max(t.target, o) : Math.min(t.target, o);
                track(t, h, l);
                close(t, px, time, "target");
                if (out != null) out.add(new Event(t, "Target hit: " + result(t)));
            } else {
                track(t, h, l);
            }
        }
    }

    /** Runs every bar newer than each trade has seen, oldest first. */
    void process(String symbol, long[] times, double[] open, double[] hi, double[] lo,
                 double[] close, List<Event> out) {
        if (times == null) return;
        long oldest = Long.MAX_VALUE;
        for (Trade t : live(symbol)) oldest = Math.min(oldest, t.seen);
        if (oldest == Long.MAX_VALUE) return;
        for (int i = 0; i < times.length; i++) {
            if (times[i] <= oldest || Double.isNaN(close[i])) continue;
            onBar(symbol, open[i], hi[i], lo[i], close[i], times[i], out);
        }
    }

    /**
     * A single latest price (the bar still forming): checks stops, targets and waiting
     * orders against it without marking any bar as seen.
     */
    void onPrice(String symbol, double price, long now, List<Event> out) {
        if (Double.isNaN(price)) return;
        for (Trade t : trades) {
            if (!t.symbol.equals(symbol)) continue;
            if (t.state == PENDING) {
                if (t.wantAbove ? price >= t.want : price <= t.want) {
                    open(t, price, now);
                    if (out != null) out.add(new Event(t, "Filled: " + describe(t)));
                }
            } else if (t.state == OPEN) {
                if (!Double.isNaN(t.stop) && (t.lng ? price <= t.stop : price >= t.stop)) {
                    close(t, price, now, "stop");
                    if (out != null) out.add(new Event(t, "Stopped out: " + result(t)));
                } else if (!Double.isNaN(t.target)
                        && (t.lng ? price >= t.target : price <= t.target)) {
                    close(t, price, now, "target");
                    if (out != null) out.add(new Event(t, "Target hit: " + result(t)));
                } else {
                    track(t, price, price);
                }
            }
        }
    }

    static String describe(Trade t) {
        return String.format(Locale.US, "%s %d %s at %s", t.lng ? "bought" : "shorted", t.qty,
                t.symbol, money2(t.state == PENDING ? t.want : t.entry));
    }

    static String result(Trade t) {
        double r = t.r(0);
        return String.format(Locale.US, "%s %s%s", t.symbol, signed(t.pnl(0)),
                Double.isNaN(r) ? "" : String.format(Locale.US, " (%+.1fR)", r));
    }

    static String money2(double v) {
        return String.format(Locale.US, Math.abs(v) >= 2 ? "%,.2f" : "%.4f", v);
    }

    static String signed(double v) {
        return (v >= 0 ? "+$" : "−$") + String.format(Locale.US, "%,.2f", Math.abs(v));
    }

    // ------------------------------------------------------------------ the review

    /** The numbers for a set of finished trades. */
    static final class Stats {
        int count, wins, losses, flat;
        double total, grossWin, grossLoss, best, worst;
        double avgWin, avgLoss, winRate, profitFactor = Double.NaN, expectancy;
        double avgR = Double.NaN, maxDrawdown;
        int rCount, winStreak, lossStreak, stops, targets, manual;
        double avgHoldMin;
        /** Dollars made per trade when the setup rating agreed, disagreed, or was neutral. */
        final double[] byRating = new double[3];
        final int[] byRatingN = new int[3];
        /** First hour, midday, last hour, outside regular hours. */
        final double[] bySession = new double[4];
        final int[] bySessionN = new int[4];
        final double[] bySide = new double[2];
        final int[] bySideN = new int[2];
        /** How much of the best price reached the winners actually kept, 0..1. */
        double kept = Double.NaN;
        /** Account value after each trade, starting with the value before the first. */
        double[] curve = new double[0];
    }

    static final String[] RATING_NAMES = {"With the rating", "Against the rating",
            "Rating neutral"};
    static final String[] SESSION_NAMES = {"First hour", "Midday", "Last hour",
            "Outside regular hours"};

    /**
     * Stats for the last n finished trades (all of them if n is 0 or less), oldest first.
     * startValue is the account value before the first of them.
     */
    static Stats stats(List<Trade> closed, int n, double startValue) {
        Stats s = new Stats();
        int from = n > 0 ? Math.max(0, closed.size() - n) : 0;
        double before = startValue;
        for (int i = 0; i < from; i++) before += closed.get(i).pnl(0);
        int m = closed.size() - from;
        s.curve = new double[m + 1];
        s.curve[0] = before;
        double peak = before, value = before, rSum = 0, hold = 0, keptSum = 0;
        int run = 0, keptN = 0;
        s.best = -Double.MAX_VALUE;
        s.worst = Double.MAX_VALUE;
        for (int i = 0; i < m; i++) {
            Trade t = closed.get(from + i);
            double p = t.pnl(0);
            s.count++;
            s.total += p;
            value += p;
            s.curve[i + 1] = value;
            peak = Math.max(peak, value);
            s.maxDrawdown = Math.max(s.maxDrawdown, peak - value);
            s.best = Math.max(s.best, p);
            s.worst = Math.min(s.worst, p);
            if (p > 0) {
                s.wins++;
                s.grossWin += p;
                run = run > 0 ? run + 1 : 1;
                s.winStreak = Math.max(s.winStreak, run);
                double reach = (t.best - t.entry) * t.dir();
                if (reach > 0) {
                    keptSum += Math.min(1, (t.exit - t.entry) * t.dir() / reach);
                    keptN++;
                }
            } else if (p < 0) {
                s.losses++;
                s.grossLoss -= p;
                run = run < 0 ? run - 1 : -1;
                s.lossStreak = Math.max(s.lossStreak, -run);
            } else {
                s.flat++;
            }
            double r = t.r(0);
            if (!Double.isNaN(r)) {
                rSum += r;
                s.rCount++;
            }
            if (t.reason.equals("stop")) s.stops++;
            else if (t.reason.equals("target")) s.targets++;
            else s.manual++;
            hold += Math.max(0, t.closed - t.opened) / 60000.0;
            int rb = t.rating == NO_RATING ? -1 : t.rating * t.dir() >= 25 ? 0
                    : t.rating * t.dir() <= -25 ? 1 : 2;
            if (rb >= 0) {
                s.byRating[rb] += p;
                s.byRatingN[rb]++;
            }
            int sb = t.minuteOfDay < 0 ? -1 : t.minuteOfDay < 570 || t.minuteOfDay >= 960 ? 3
                    : t.minuteOfDay < 630 ? 0 : t.minuteOfDay >= 900 ? 2 : 1;
            if (sb >= 0) {
                s.bySession[sb] += p;
                s.bySessionN[sb]++;
            }
            s.bySide[t.lng ? 0 : 1] += p;
            s.bySideN[t.lng ? 0 : 1]++;
        }
        if (s.count == 0) {
            s.best = s.worst = 0;
            return s;
        }
        s.winRate = s.wins / (double) s.count;
        s.avgWin = s.wins > 0 ? s.grossWin / s.wins : 0;
        s.avgLoss = s.losses > 0 ? s.grossLoss / s.losses : 0;
        if (s.grossLoss > 0) s.profitFactor = s.grossWin / s.grossLoss;
        s.expectancy = s.total / s.count;
        if (s.rCount > 0) s.avgR = rSum / s.rCount;
        s.avgHoldMin = hold / s.count;
        if (keptN > 0) s.kept = keptSum / keptN;
        return s;
    }

    /** Plain-words observations about the numbers: what's working and what isn't. */
    static List<String> insights(Stats s) {
        List<String> out = new ArrayList<>();
        if (s.count < 5) {
            out.add("Only " + s.count + (s.count == 1 ? " trade" : " trades")
                    + " so far. Patterns start to mean something after 20 or more.");
            return out;
        }
        if (s.wins > 0 && s.losses > 0) {
            double ratio = s.avgWin / s.avgLoss;
            double need = 1 / (1 + ratio);
            out.add(String.format(Locale.US, "Your average win is %.1f times your average loss, "
                            + "so you need to win more than %.0f%% of the time to come out "
                            + "ahead. You're winning %.0f%%.", ratio, need * 100,
                    s.winRate * 100));
            if (ratio < 1 && s.winRate < 0.6) {
                out.add("Losses are bigger than wins. Tighter stops, or letting winners run "
                        + "to their targets, would help most.");
            }
        }
        if (!Double.isNaN(s.kept) && s.kept < 0.5 && s.wins >= 3) {
            out.add(String.format(Locale.US, "Your winners kept only %.0f%% of the best price "
                    + "they reached. You may be taking profit early, or giving it back.",
                    s.kept * 100));
        }
        if (s.manual > s.count * 0.6) {
            out.add("Most trades were closed by hand rather than at the stop or target. "
                    + "Check whether the plan or the nerves are deciding the exits.");
        }
        if (s.byRatingN[0] >= 3 && s.byRatingN[1] >= 3) {
            double with = s.byRating[0] / s.byRatingN[0], against = s.byRating[1] / s.byRatingN[1];
            if (with > against) {
                out.add(String.format(Locale.US, "Trades that agreed with the setup rating "
                        + "averaged %s; trades against it averaged %s.", signed(with),
                        signed(against)));
            } else {
                out.add(String.format(Locale.US, "Going against the setup rating has worked "
                        + "better for you so far (%s a trade against %s with it).",
                        signed(against), signed(with)));
            }
        }
        int bestS = -1, worstS = -1;
        for (int i = 0; i < 4; i++) {
            if (s.bySessionN[i] < 3) continue;
            double avg = s.bySession[i] / s.bySessionN[i];
            if (bestS < 0 || avg > s.bySession[bestS] / s.bySessionN[bestS]) bestS = i;
            if (worstS < 0 || avg < s.bySession[worstS] / s.bySessionN[worstS]) worstS = i;
        }
        if (bestS >= 0 && worstS >= 0 && bestS != worstS) {
            out.add(String.format(Locale.US, "Best time of day: %s (%s a trade). Worst: %s "
                            + "(%s a trade).", SESSION_NAMES[bestS].toLowerCase(Locale.US),
                    signed(s.bySession[bestS] / s.bySessionN[bestS]),
                    SESSION_NAMES[worstS].toLowerCase(Locale.US),
                    signed(s.bySession[worstS] / s.bySessionN[worstS])));
        }
        if (s.lossStreak >= 4) {
            out.add("Longest losing streak: " + s.lossStreak + " in a row. A rule to stop for "
                    + "the day after three losses keeps one bad run from becoming a big one.");
        }
        if (out.isEmpty()) out.add("Nothing stands out yet. Keep logging trades.");
        return out;
    }

    // ------------------------------------------------------------------ saving

    private static String esc(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\t", " ").replace("\n", "\\n");
    }

    private static String unesc(String s) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char d = s.charAt(++i);
                sb.append(d == 'n' ? '\n' : d);
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /** The whole book as text: a header line, then one line per trade. */
    String save() {
        StringBuilder sb = new StringBuilder();
        sb.append("v1\t").append(start).append('\t').append(nextId).append('\n');
        for (Trade t : trades) {
            sb.append(t.id).append('\t').append(esc(t.symbol)).append('\t')
                    .append(t.lng ? 1 : 0).append('\t').append(t.qty).append('\t')
                    .append(t.state).append('\t').append(t.want).append('\t')
                    .append(t.wantAbove ? 1 : 0).append('\t').append(t.entry).append('\t')
                    .append(t.exit).append('\t').append(t.stop).append('\t').append(t.target)
                    .append('\t').append(t.firstStop).append('\t').append(t.placed).append('\t')
                    .append(t.opened).append('\t').append(t.closed).append('\t').append(t.seen)
                    .append('\t').append(esc(t.reason)).append('\t').append(esc(t.tf))
                    .append('\t').append(t.rating).append('\t').append(t.best).append('\t')
                    .append(t.worst).append('\t').append(t.minuteOfDay).append('\t')
                    .append(esc(t.note)).append('\n');
        }
        return sb.toString();
    }

    static PaperBook load(String text) {
        PaperBook b = new PaperBook();
        if (text == null || text.isEmpty()) return b;
        String[] lines = text.split("\n");
        try {
            String[] h = lines[0].split("\t");
            b.start = Double.parseDouble(h[1]);
            b.nextId = Long.parseLong(h[2]);
        } catch (Exception e) {
            return b;
        }
        for (int i = 1; i < lines.length; i++) {
            String[] f = lines[i].split("\t", -1);
            if (f.length < 23) continue;
            try {
                Trade t = new Trade();
                t.id = Long.parseLong(f[0]);
                t.symbol = unesc(f[1]);
                t.lng = f[2].equals("1");
                t.qty = Integer.parseInt(f[3]);
                t.state = Integer.parseInt(f[4]);
                t.want = Double.parseDouble(f[5]);
                t.wantAbove = f[6].equals("1");
                t.entry = Double.parseDouble(f[7]);
                t.exit = Double.parseDouble(f[8]);
                t.stop = Double.parseDouble(f[9]);
                t.target = Double.parseDouble(f[10]);
                t.firstStop = Double.parseDouble(f[11]);
                t.placed = Long.parseLong(f[12]);
                t.opened = Long.parseLong(f[13]);
                t.closed = Long.parseLong(f[14]);
                t.seen = Long.parseLong(f[15]);
                t.reason = unesc(f[16]);
                t.tf = unesc(f[17]);
                t.rating = Integer.parseInt(f[18]);
                t.best = Double.parseDouble(f[19]);
                t.worst = Double.parseDouble(f[20]);
                t.minuteOfDay = Integer.parseInt(f[21]);
                t.note = unesc(f[22]);
                b.trades.add(t);
                b.nextId = Math.max(b.nextId, t.id + 1);
            } catch (Exception e) {
                // A damaged line: skip it and keep the rest.
            }
        }
        return b;
    }
}
