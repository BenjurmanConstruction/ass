package app.easywake;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Market Theory's extra inputs: overnight futures, the calendar's seasonal habits, breadth
 * across 100 big stocks, where the big options strikes are, the economy's latest numbers
 * and what was forecast, and earnings dates for the giants. Each one reads data that may not
 * have loaded, and simply returns null then. Pure Java (tools/theory-check).
 */
final class TheoryX {
    private TheoryX() {
    }

    private static double clamp(double v) {
        return v < -1 ? -1 : v > 1 ? 1 : v;
    }

    private static String f(String fmt, Object... a) {
        return String.format(Locale.US, fmt, a);
    }

    private static Calendar ny(long t) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("America/New_York"));
        c.setTimeInMillis(t);
        return c;
    }

    private static int minute(long t) {
        Calendar c = ny(t);
        return c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
    }

    private static boolean weekday(long t) {
        int d = ny(t).get(Calendar.DAY_OF_WEEK);
        return d != Calendar.SATURDAY && d != Calendar.SUNDAY;
    }

    /** The next weekday 9:10 AM New York (20 minutes before the open) after now. */
    static long nextBrief(long now) {
        Calendar c = ny(now);
        c.set(Calendar.HOUR_OF_DAY, 9);
        c.set(Calendar.MINUTE, 10);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        while (c.getTimeInMillis() <= now || c.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY
                || c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
            c.add(Calendar.DAY_OF_MONTH, 1);
        }
        return c.getTimeInMillis();
    }

    // ------------------------------------------------------------------ overnight futures

    /**
     * Percent change in a futures contract since the last 4 PM New York stock close, from its
     * 5-minute bars. NaN while the stock market is open (the tape covers that) or if the
     * close can't be found.
     */
    static double sinceClose(MarketData.Series fut, long now) {
        if (fut == null || !fut.ok() || fut.values.length < 20) return Double.NaN;
        int m = minute(now);
        if (weekday(now) && m >= 570 && m < 960) return Double.NaN;
        int n = fut.values.length;
        for (int i = n - 1; i >= 0; i--) {
            long t = fut.times[i];
            int bm = minute(t);
            // The last bar that ended by 4 PM on a weekday.
            if (weekday(t) && bm < 960 && bm >= 930 && now - t < 4 * 86400000L) {
                if (i == n - 1) return Double.NaN;
                return (fut.values[n - 1] / fut.values[i] - 1) * 100;
            }
        }
        return Double.NaN;
    }

    static Theory.Part futures(Theory.In in) {
        double es = sinceClose(in.es, in.now), nq = sinceClose(in.nq, in.now);
        if (Double.isNaN(es) && Double.isNaN(nq)) return null;
        Theory.Part p = new Theory.Part();
        p.key = Theory.K_FUTURES;
        p.name = "Overnight futures";
        double sum = 0;
        int k = 0;
        StringBuilder sb = new StringBuilder();
        if (!Double.isNaN(es)) {
            sum += es;
            k++;
            sb.append(f("S&P futures %+.2f%%", es));
        }
        if (!Double.isNaN(nq)) {
            sum += nq;
            k++;
            sb.append(k > 1 ? ", " : "").append(f("Nasdaq futures %+.2f%%", nq));
        }
        double avg = sum / k;
        p.score = (int) Math.round(clamp(avg / 0.8) * 100);
        p.lines.add(sb + " since the 4 PM close");
        if (Math.abs(avg) >= 0.5) {
            p.lines.add("That points to a gap " + (avg > 0 ? "up" : "down") + " at the next "
                    + "open if it holds");
        }
        return p;
    }

    // ------------------------------------------------------------------ seasonality

    /** The third Friday of the month of t, as year*10000 + month*100 + day. */
    static int thirdFriday(long t) {
        Calendar c = ny(t);
        c.set(Calendar.DAY_OF_MONTH, 1);
        int shift = (Calendar.FRIDAY - c.get(Calendar.DAY_OF_WEEK) + 7) % 7;
        c.set(Calendar.DAY_OF_MONTH, 1 + shift + 14);
        return Econ.ymd(c);
    }

    /**
     * Habits of the calendar: how this weekday has gone over the past year, options
     * expiration week, and the turn of the month. Small weight: these are tendencies.
     */
    static Theory.Part season(Theory.In in, Theory.Out out) {
        MarketData.Series s = in.index[0];
        if (s == null || !s.ok() || s.values.length < 120) return null;
        Theory.Part p = new Theory.Part();
        p.key = Theory.K_SEASON;
        p.name = "Calendar habits";
        // The session this is about: today, or the next weekday when the market is shut.
        Calendar c = ny(in.now);
        int m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
        if (m >= 960) c.add(Calendar.DAY_OF_MONTH, 1);
        while (c.get(Calendar.DAY_OF_WEEK) == Calendar.SATURDAY
                || c.get(Calendar.DAY_OF_WEEK) == Calendar.SUNDAY) {
            c.add(Calendar.DAY_OF_MONTH, 1);
        }
        long day = c.getTimeInMillis();
        int dow = c.get(Calendar.DAY_OF_WEEK);
        String[] names = {"", "Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday",
                "Saturday"};
        int n = s.values.length, count = 0, up = 0;
        double sum = 0;
        for (int i = n - 1; i >= 1 && count < 52; i--) {
            if (Theory.ymd(s.times[i]) >= Econ.ymd(c)) continue;
            if (ny(s.times[i]).get(Calendar.DAY_OF_WEEK) != dow) continue;
            double mv = (s.values[i] / s.values[i - 1] - 1) * 100;
            count++;
            if (mv > 0) up++;
            sum += mv;
        }
        double score = 0;
        if (count >= 20) {
            double rate = 100.0 * up / count;
            score += clamp((rate - 50) / 25) * 40;
            p.lines.add(f("%ss: the S&P rose on %.0f%% of the last %d (average %+.2f%%)",
                    names[dow], rate, count, sum / count));
        }
        int tf = thirdFriday(day), today = Econ.ymd(c);
        int month = c.get(Calendar.MONTH);
        boolean triple = month == Calendar.MARCH || month == Calendar.JUNE
                || month == Calendar.SEPTEMBER || month == Calendar.DECEMBER;
        if (today <= tf && today >= Econ.addDays(tf, -4)) {
            String what = triple ? "Triple witching (the big quarterly options and futures "
                    + "expiration)" : "Monthly options expiration";
            p.lines.add(today == tf ? what + " is today: expect heavy volume, pinning near "
                    + "big strikes, and odd moves into the close"
                    : what + " is this Friday: price often pins near the big strikes into "
                    + "it and moves more freely the week after");
            out.opex = true;
        }
        int dom = c.get(Calendar.DAY_OF_MONTH), last = c.getActualMaximum(Calendar.DAY_OF_MONTH);
        if (dom <= 4 || dom >= last - 1) {
            score += 20;
            p.lines.add("Turn of the month: new money from paychecks and funds tends to "
                    + "arrive in the last day and first few days, a mild tailwind");
        }
        if (p.lines.isEmpty()) return null;
        p.score = (int) Math.round(Math.max(-100, Math.min(100, score)));
        return p;
    }

    // ------------------------------------------------------------------ true breadth

    /** 100 of the biggest US stocks across every sector, for a wider read than 11 funds. */
    static final String[] WIDE = {
            "AAPL", "MSFT", "NVDA", "AMZN", "GOOGL", "META", "TSLA", "AVGO", "BRK-B", "LLY",
            "JPM", "V", "XOM", "UNH", "MA", "COST", "HD", "PG", "JNJ", "WMT",
            "NFLX", "BAC", "ABBV", "CRM", "ORCL", "CVX", "KO", "MRK", "AMD", "PEP",
            "ADBE", "TMO", "LIN", "CSCO", "ACN", "MCD", "ABT", "WFC", "GE", "IBM",
            "DHR", "QCOM", "TXN", "PM", "INTU", "CAT", "VZ", "DIS", "AMGN", "NOW",
            "ISRG", "GS", "NEE", "PFE", "SPGI", "RTX", "UBER", "CMCSA", "LOW", "T",
            "HON", "AXP", "UNP", "BKNG", "MS", "AMAT", "PGR", "COP", "BLK", "ETN",
            "TJX", "C", "SYK", "BSX", "VRTX", "LMT", "MU", "PANW", "DE", "ADP",
            "MDT", "BA", "CB", "GILD", "SBUX", "MMC", "ADI", "PLD", "SCHW", "BMY",
            "LRCX", "KLAC", "NKE", "UPS", "SO", "MO", "DUK", "INTC", "PYPL", "F"};

    /** closes: one array of daily closes per stock (oldest first); short or null ones skipped. */
    static Theory.Part wide(double[][] closes) {
        if (closes == null) return null;
        int n = 0, over50 = 0, over20 = 0, adv = 0, highs = 0, lows = 0;
        for (double[] c : closes) {
            if (c == null || c.length < 52) continue;
            int k = c.length;
            double last = c[k - 1], s50 = 0, s20 = 0, hi = -Double.MAX_VALUE,
                    lo = Double.MAX_VALUE;
            for (int i = k - 50; i < k; i++) s50 += c[i];
            for (int i = k - 20; i < k; i++) s20 += c[i];
            for (int i = 0; i < k; i++) {
                hi = Math.max(hi, c[i]);
                lo = Math.min(lo, c[i]);
            }
            n++;
            if (last > s50 / 50) over50++;
            if (last > s20 / 20) over20++;
            if (last > c[k - 2]) adv++;
            if (last >= hi) highs++;
            if (last <= lo) lows++;
        }
        if (n < 40) return null;
        Theory.Part p = new Theory.Part();
        p.key = Theory.K_WIDE;
        p.name = "Breadth across " + n + " S&P 500 stocks";
        double a = 100.0 * over50 / n, b = 100.0 * over20 / n, d = 100.0 * adv / n;
        p.score = (int) Math.round((a * 2 - 100) * 0.45 + (b * 2 - 100) * 0.3
                + (d * 2 - 100) * 0.15 + clamp((highs - lows) * 8.0 / n) * 100 * 0.1);
        p.extra = a;
        p.lines.add(f("%.0f%% are above their 50-day average, %.0f%% above their 20-day", a, b));
        p.lines.add(f("%d rose in the last session and %d fell. %d at a three-month high, "
                + "%d at a three-month low", adv, n - adv, highs, lows));
        if (a >= 80) p.lines.add("Nearly everything is in an uptrend: strong, but this is "
                + "also where pullbacks start");
        else if (a <= 20) p.lines.add("Nearly everything is in a downtrend: washed out, "
                + "which is where bounces start");
        return p;
    }

    // ------------------------------------------------------------------ options

    /** What the SPY options chain says: put/call ratios and the biggest strikes nearby. */
    static final class Opt {
        boolean ok;
        double callVol, putVol, callOi, putOi;
        /** The strikes with the most call / put open interest in the next week's expirations. */
        double callWall = Double.NaN, putWall = Double.NaN;
        int contracts;
        /** The move either way priced in by the at-the-money call plus put, in dollars: for
         * the nearest expiration (exp0, as yyyymmdd) and for the one about a week out. */
        double move0 = Double.NaN, moveW = Double.NaN;
        int exp0, expW;
        /** Up to three strikes with the most open contracts above (calls) and below
         * (puts) the price, biggest first, with the contract counts. */
        double[] callTop = new double[0], callTopOi = new double[0];
        double[] putTop = new double[0], putTopOi = new double[0];
    }

    /**
     * Reads Cboe's delayed chain (a long JSON list of contracts named like
     * SPY261218C00600000 with "open_interest" and "volume"). Scans the text rather than
     * building a JSON tree: the file is several megabytes. px is the SPY price; today is
     * year*10000 + month*100 + day.
     */
    static Opt parseChain(String body, String root, double px, int today) {
        Opt o = new Opt();
        if (body == null || px <= 0) return o;
        String tag = "\"option\":\"" + root;
        int weekOut = Econ.addDays(today, 7);
        java.util.Map<Double, double[]> near = new java.util.HashMap<>();
        // Per expiration in the next week, per strike within 1.5% of price: {call, put} cost.
        java.util.Map<Integer, java.util.Map<Double, double[]>> atm = new java.util.TreeMap<>();
        int at = 0;
        while ((at = body.indexOf(tag, at)) >= 0) {
            int nameAt = at + 10, nameEnd = body.indexOf('"', nameAt);
            int end = body.indexOf('}', at);
            if (nameEnd < 0 || end < 0) break;
            String name = body.substring(nameAt, nameEnd);
            String obj = body.substring(at, end);
            at = end;
            int r = root.length();
            if (name.length() != r + 15) continue;
            char side = name.charAt(r + 6);
            if (side != 'C' && side != 'P') continue;
            int exp;
            double strike;
            try {
                exp = 20000000 + Integer.parseInt(name.substring(r, r + 6));
                strike = Integer.parseInt(name.substring(r + 7)) / 1000.0;
            } catch (Exception e) {
                continue;
            }
            double oi = num(obj, "\"open_interest\":"), vol = num(obj, "\"volume\":");
            if (Double.isNaN(oi)) oi = 0;
            if (Double.isNaN(vol)) vol = 0;
            o.contracts++;
            if (side == 'C') {
                o.callVol += vol;
                o.callOi += oi;
            } else {
                o.putVol += vol;
                o.putOi += oi;
            }
            if (exp >= today && exp <= weekOut && Math.abs(strike / px - 1) <= 0.06) {
                double[] v = near.get(strike);
                if (v == null) {
                    v = new double[2];
                    near.put(strike, v);
                }
                v[side == 'C' ? 0 : 1] += oi;
            }
            if (exp >= today && exp <= weekOut && Math.abs(strike / px - 1) <= 0.015) {
                double bid = num(obj, "\"bid\":"), ask = num(obj, "\"ask\":");
                double mid = bid > 0 && ask > 0 ? (bid + ask) / 2
                        : num(obj, "\"last_trade_price\":");
                if (mid > 0) {
                    java.util.Map<Double, double[]> m = atm.get(exp);
                    if (m == null) {
                        m = new java.util.HashMap<>();
                        atm.put(exp, m);
                    }
                    double[] v = m.get(strike);
                    if (v == null) {
                        v = new double[2];
                        m.put(strike, v);
                    }
                    v[side == 'C' ? 0 : 1] = mid;
                }
            }
        }
        for (java.util.Map.Entry<Integer, java.util.Map<Double, double[]>> e : atm.entrySet()) {
            double best = Double.MAX_VALUE, cost = Double.NaN;
            for (java.util.Map.Entry<Double, double[]> k : e.getValue().entrySet()) {
                double[] v = k.getValue();
                if (v[0] <= 0 || v[1] <= 0) continue;
                double d = Math.abs(k.getKey() - px);
                if (d < best) {
                    best = d;
                    cost = v[0] + v[1];
                }
            }
            if (Double.isNaN(cost) || cost > px * 0.2) continue;
            if (o.exp0 == 0) {
                o.exp0 = e.getKey();
                o.move0 = cost;
            }
            // Ends up as the last one inside the week.
            o.expW = e.getKey();
            o.moveW = cost;
        }
        double[][] ct = top(near, px, 0), pt = top(near, px, 1);
        o.callTop = ct[0];
        o.callTopOi = ct[1];
        o.putTop = pt[0];
        o.putTopOi = pt[1];
        double bestC = 0, bestP = 0;
        for (java.util.Map.Entry<Double, double[]> e : near.entrySet()) {
            double k = e.getKey();
            if (k >= px && e.getValue()[0] > bestC) {
                bestC = e.getValue()[0];
                o.callWall = k;
            }
            if (k <= px && e.getValue()[1] > bestP) {
                bestP = e.getValue()[1];
                o.putWall = k;
            }
        }
        o.ok = o.contracts >= 50 && o.callVol + o.putVol > 0;
        return o;
    }

    /** The three strikes with the most open contracts: calls at or above px, puts at or below. */
    private static double[][] top(java.util.Map<Double, double[]> near, double px, int side) {
        List<double[]> rows = new ArrayList<>();
        for (java.util.Map.Entry<Double, double[]> e : near.entrySet()) {
            double k = e.getKey(), oi = e.getValue()[side];
            if (oi > 0 && (side == 0 ? k >= px : k <= px)) rows.add(new double[]{k, oi});
        }
        java.util.Collections.sort(rows, new java.util.Comparator<double[]>() {
            @Override
            public int compare(double[] a, double[] b) {
                return Double.compare(b[1], a[1]);
            }
        });
        int n = Math.min(3, rows.size());
        double[][] out = new double[2][n];
        for (int i = 0; i < n; i++) {
            out[0][i] = rows.get(i)[0];
            out[1][i] = rows.get(i)[1];
        }
        return out;
    }

    private static double num(String obj, String key) {
        int i = obj.indexOf(key);
        if (i < 0) return Double.NaN;
        i += key.length();
        int j = i;
        while (j < obj.length() && " -+.0123456789eE".indexOf(obj.charAt(j)) >= 0) j++;
        try {
            return Double.parseDouble(obj.substring(i, j).trim());
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    /** Lines to watch and cautions from the chain. No score: the ratio alone isn't a signal. */
    static void options(Opt o, double px, Theory.Out out) {
        if (o == null || !o.ok) return;
        double pc = o.callVol > 0 ? o.putVol / o.callVol : Double.NaN;
        StringBuilder sb = new StringBuilder("SPY options");
        if (!Double.isNaN(o.callWall)) {
            sb.append(": most calls at ").append(FullChart.price(o.callWall))
                    .append(" (often acts as a ceiling)");
        }
        if (!Double.isNaN(o.putWall)) {
            sb.append(Double.isNaN(o.callWall) ? ": " : ", ").append("most puts at ")
                    .append(FullChart.price(o.putWall)).append(" (often acts as a floor)");
        }
        sb.append(", for expirations in the next week");
        if (!Double.isNaN(o.callWall) || !Double.isNaN(o.putWall)) out.levels.add(sb.toString());
        if (!Double.isNaN(pc)) {
            out.levels.add(f("SPY put/call volume today: %.2f. %s", pc, pc >= 1.8
                    ? "Heavy put buying: traders are hedging hard, which often shows up "
                    + "near short-term lows" : pc <= 0.8 ? "Heavy call buying: traders are "
                    + "leaning bullish, which often shows up near short-term highs"
                    : "Nothing extreme"));
        }
        if (!Double.isNaN(o.callWall) && px > 0 && Math.abs(o.callWall / px - 1) <= 0.003) {
            out.careful.add("SPY is right at the biggest call strike ("
                    + FullChart.price(o.callWall) + "). Breakouts through it often stall "
                    + "on the first try.");
        }
        if (!Double.isNaN(o.putWall) && px > 0 && Math.abs(o.putWall / px - 1) <= 0.003) {
            out.careful.add("SPY is right at the biggest put strike ("
                    + FullChart.price(o.putWall) + "). It often holds on the first test, "
                    + "and moves fast if it breaks.");
        }
    }

    // ------------------------------------------------------------------ the economy

    /** One economic series from FRED: monthly (or quarterly) values, oldest first. */
    static final class Fred {
        String id = "";
        int[] ym = new int[0];
        double[] v = new double[0];

        boolean ok(int need) {
            return v.length >= need;
        }
    }

    static final String[] FRED = {"CPIAUCSL", "CPILFESL", "PCEPILFE", "PPIFIS", "PAYEMS",
            "UNRATE", "A191RL1Q225SBEA"};
    static final int F_CPI = 0, F_CORE = 1, F_PCE = 2, F_PPI = 3, F_JOBS = 4, F_UNEMP = 5,
            F_GDP = 6;

    /** Reads FRED's "date,value" CSV. Rows with a missing value (".") are skipped. */
    static Fred parseFred(String id, String csv) {
        Fred fr = new Fred();
        fr.id = id;
        if (csv == null) return fr;
        List<int[]> ym = new ArrayList<>();
        List<Double> v = new ArrayList<>();
        for (String line : csv.split("\n")) {
            String[] p = line.trim().split(",");
            if (p.length < 2 || p[0].length() < 10 || !Character.isDigit(p[0].charAt(0))) {
                continue;
            }
            try {
                double x = Double.parseDouble(p[1]);
                ym.add(new int[]{Integer.parseInt(p[0].substring(0, 4)) * 100
                        + Integer.parseInt(p[0].substring(5, 7))});
                v.add(x);
            } catch (Exception e) {
                // "." means not published yet.
            }
        }
        fr.ym = new int[v.size()];
        fr.v = new double[v.size()];
        for (int i = 0; i < fr.v.length; i++) {
            fr.ym[i] = ym.get(i)[0];
            fr.v[i] = v.get(i);
        }
        return fr;
    }

    private static double mom(Fred fr, int back) {
        int n = fr.v.length - back;
        return (fr.v[n - 1] / fr.v[n - 2] - 1) * 100;
    }

    private static double yoy(Fred fr, int back) {
        int n = fr.v.length - back;
        return (fr.v[n - 1] / fr.v[n - 13] - 1) * 100;
    }

    private static String monthName(int ym) {
        String[] m = {"Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct",
                "Nov", "Dec"};
        return m[Math.max(0, Math.min(11, ym % 100 - 1))];
    }

    /** One line of the forecast feed: a scheduled release with what economists expected. */
    static final class Fc {
        String title = "", impact = "", forecast = "", previous = "";
        long at;
    }

    /** Reads the calendar feed (a JSON list of flat objects) and keeps the US entries. */
    static List<Fc> parseForecasts(String body) {
        List<Fc> out = new ArrayList<>();
        if (body == null) return out;
        Matcher m = Pattern.compile("\\{[^{}]*\\}").matcher(body);
        while (m.find()) {
            String o = m.group();
            if (!"USD".equals(str(o, "country"))) continue;
            Fc fc = new Fc();
            fc.title = str(o, "title");
            fc.impact = str(o, "impact");
            fc.forecast = str(o, "forecast");
            fc.previous = str(o, "previous");
            fc.at = isoTime(str(o, "date"));
            if (!fc.title.isEmpty() && fc.at > 0) out.add(fc);
        }
        return out;
    }

    private static String str(String obj, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")
                .matcher(obj);
        return m.find() ? m.group(1).replace("\\/", "/") : "";
    }

    /** "2026-12-10T08:30:00-05:00" as epoch milliseconds, or 0. */
    static long isoTime(String s) {
        try {
            Matcher m = Pattern.compile(
                    "(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2}):(\\d{2})([+-])(\\d{2}):?(\\d{2})")
                    .matcher(s);
            if (!m.find()) return 0;
            Calendar c = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            c.clear();
            c.set(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)) - 1,
                    Integer.parseInt(m.group(3)), Integer.parseInt(m.group(4)),
                    Integer.parseInt(m.group(5)), Integer.parseInt(m.group(6)));
            long off = (Integer.parseInt(m.group(8)) * 60L + Integer.parseInt(m.group(9)))
                    * 60000L;
            return c.getTimeInMillis() - ("-".equals(m.group(7)) ? -off : off);
        } catch (Exception e) {
            return 0;
        }
    }

    /** "0.3%" or "175K" or "-0.1%" as a number (K and M scaled to thousands), else NaN. */
    static double figure(String s) {
        if (s == null) return Double.NaN;
        String t = s.trim().replace(",", "").replace("%", "");
        double scale = 1;
        if (t.endsWith("K")) {
            t = t.substring(0, t.length() - 1);
        } else if (t.endsWith("M")) {
            t = t.substring(0, t.length() - 1);
            scale = 1000;
        }
        try {
            return Double.parseDouble(t) * scale;
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    /** The forecast for a release this week whose time has passed, or null. */
    private static Fc passed(List<Fc> fcs, long now, String... titles) {
        if (fcs == null) return null;
        for (Fc fc : fcs) {
            if (fc.at > now || now - fc.at > 8 * 86400000L) continue;
            for (String t : titles) if (fc.title.equalsIgnoreCase(t)) return fc;
        }
        return null;
    }

    /** Whether a monthly series already holds the month a release in nowYm reported on. */
    private static boolean fresh(Fred fr, long now) {
        Calendar c = ny(now);
        c.add(Calendar.MONTH, -1);
        int want = c.get(Calendar.YEAR) * 100 + c.get(Calendar.MONTH) + 1;
        return fr.v.length > 0 && fr.ym[fr.ym.length - 1] >= want;
    }

    /**
     * The economy's latest numbers and, where a forecast for this week's release is known and
     * the number is already in, whether it beat or missed. Inflation heating up or coming in
     * hot leans against stocks; cooling leans for them.
     */
    static Theory.Part macro(Fred[] fred, List<Fc> fcs, long now, Theory.Out out) {
        if (fred == null) return null;
        Theory.Part p = new Theory.Part();
        p.key = Theory.K_MACRO;
        p.name = "The economy's latest numbers";
        double sum = 0;
        int k = 0;
        String[] label = {"CPI inflation", "Core CPI (without food and energy)",
                "Core PCE (the Fed's gauge)", "PPI wholesale prices"};
        String[][] titles = {{"CPI m/m"}, {"Core CPI m/m"}, {"Core PCE Price Index m/m"},
                {"PPI m/m"}};
        for (int i = 0; i <= F_PPI; i++) {
            Fred fr = i < fred.length ? fred[i] : null;
            if (fr == null || !fr.ok(15)) continue;
            double y = yoy(fr, 0), yPrev = yoy(fr, 1), mm = mom(fr, 0);
            String line = f("%s (%s): %.1f%% over the year, %s %.1f%%. %+.1f%% in the month",
                    label[i], monthName(fr.ym[fr.ym.length - 1]), y,
                    y > yPrev + 0.05 ? "up from" : y < yPrev - 0.05 ? "down from" : "level with",
                    yPrev, mm);
            double w = i == F_PPI ? 0.5 : 1;
            sum += clamp((yPrev - y) / 0.3) * 60 * w;
            k++;
            Fc fc = passed(fcs, now, titles[i]);
            double exp = fc == null ? Double.NaN : figure(fc.forecast);
            if (!Double.isNaN(exp) && fresh(fr, now)) {
                double diff = Math.round(mm * 10) / 10.0 - exp;
                line += f(". Forecast was %s: %s", fc.forecast, diff > 0.05 ? "hotter than "
                        + "expected" : diff < -0.05 ? "cooler than expected" : "as expected");
                sum += clamp(-diff / 0.2) * 80 * w;
                k++;
            }
            p.lines.add(line);
        }
        Fred jobs = F_JOBS < fred.length ? fred[F_JOBS] : null;
        if (jobs != null && jobs.ok(3)) {
            int n = jobs.v.length;
            double add = jobs.v[n - 1] - jobs.v[n - 2], before = jobs.v[n - 2] - jobs.v[n - 3];
            String line = f("Jobs (%s): %+.0f thousand, after %+.0f thousand",
                    monthName(jobs.ym[n - 1]), add, before);
            Fc fc = passed(fcs, now, "Non-Farm Employment Change");
            double exp = fc == null ? Double.NaN : figure(fc.forecast);
            if (!Double.isNaN(exp) && fresh(jobs, now)) {
                line += f(". Forecast was %s: %s", fc.forecast, add > exp + 25 ? "stronger "
                        + "than expected" : add < exp - 25 ? "weaker than expected"
                        : "about as expected");
            }
            if (add < 0) {
                sum -= 40;
                k++;
            }
            p.lines.add(line);
        }
        Fred un = F_UNEMP < fred.length ? fred[F_UNEMP] : null;
        if (un != null && un.ok(4)) {
            int n = un.v.length;
            double ch = un.v[n - 1] - un.v[n - 4];
            p.lines.add(f("Unemployment (%s): %.1f%%, %s over three months",
                    monthName(un.ym[n - 1]), un.v[n - 1], ch >= 0.15 ? f("up %.1f", ch)
                            : ch <= -0.15 ? f("down %.1f", -ch) : "steady"));
            sum += clamp(-ch / 0.5) * 50;
            k++;
        }
        Fred gdp = F_GDP < fred.length ? fred[F_GDP] : null;
        if (gdp != null && gdp.ok(2)) {
            int n = gdp.v.length;
            double g = gdp.v[n - 1];
            p.lines.add(f("Economic growth, latest quarter: %+.1f%% a year, after %+.1f%%", g,
                    gdp.v[n - 2]));
            sum += g < 0 ? -60 : g < 1 ? -25 : g >= 2 ? 20 : 0;
            k++;
        }
        if (k == 0) return null;
        p.score = (int) Math.round(Math.max(-100, Math.min(100, sum / k)));
        p.lines.add("Read for stocks: inflation cooling and steady jobs lean bullish; "
                + "inflation heating up, or jobs and growth cracking, lean bearish");
        return p;
    }

    /** Big US releases from the forecast feed over the next two days, for the reports list. */
    static void upcoming(List<Fc> fcs, long now, Theory.Out out) {
        if (fcs == null) return;
        int shown = 0;
        for (Fc fc : fcs) {
            if (!"High".equalsIgnoreCase(fc.impact) || fc.at <= now
                    || fc.at - now > 2 * 86400000L || shown >= 6) continue;
            boolean dup = false;
            String key = fc.title.split(" ")[0];
            for (String x : out.news) if (x.contains("still to come") && x.contains(key)) dup = true;
            if (dup) continue;
            Calendar c = ny(fc.at);
            int h = c.get(Calendar.HOUR), mi = c.get(Calendar.MINUTE);
            out.news.add(f("%s, %d:%02d %s New York: %s%s (still to come)",
                    Econ.ymd(c) == Theory.ymd(now) ? "Today" : Econ.dayLong(Econ.ymd(c)),
                    h == 0 ? 12 : h, mi, c.get(Calendar.AM_PM) == Calendar.AM ? "AM" : "PM",
                    fc.title, fc.forecast.isEmpty() ? "" : ", forecast " + fc.forecast
                            + (fc.previous.isEmpty() ? "" : " after " + fc.previous)));
            shown++;
        }
    }

    // ------------------------------------------------------------------ earnings

    static final String[] MEGA_NAME = {"Nvidia", "Apple", "Microsoft", "Amazon", "Alphabet",
            "Meta", "Tesla"};

    /** earn: when each of Theory.MEGA reports next (epoch ms, 0 if unknown). */
    static void earnings(long[] earn, long now, Theory.Out out) {
        if (earn == null) return;
        for (int i = 0; i < earn.length && i < MEGA_NAME.length; i++) {
            long t = earn[i];
            if (t <= 0 || t < now - 6 * 3600000L || t - now > 6 * 86400000L) continue;
            Calendar c = ny(t);
            int m = c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE);
            String when = Econ.ymd(c) == Theory.ymd(now) ? "today" : Econ.dayLong(Econ.ymd(c));
            String slot = m >= 960 ? " after the close" : m < 570 ? " before the open" : "";
            out.news.add(MEGA_NAME[i] + " reports earnings " + when + slot
                    + " (date from Yahoo, can change)");
            if (t - now < 36 * 3600000L) {
                out.careful.add(MEGA_NAME[i] + " earnings " + when + slot + ". One of the "
                        + "seven biggest stocks can move the whole index, and the market "
                        + "often goes quiet waiting for it.");
            }
        }
    }

    // ------------------------------------------------------------------ sector rotation

    /** Sectors that do well when investors are confident, by index into Theory.SECTOR. */
    private static final boolean[] OFFENSE = {true, true, true, true, true, true, true, false,
            false, false, false};

    private static double pct(MarketData.Series s, int n) {
        double[] c = s.values;
        return (c[c.length - 1] / c[c.length - 1 - n] - 1) * 100;
    }

    /**
     * Which sectors are gaining and losing ground against the S&P over one month and three,
     * and what kind of market that points to. A sector ahead on both is leading; ahead over
     * three months but behind over one is fading; behind over three but ahead over one is
     * improving.
     */
    static Theory.Part rotation(Theory.In in) {
        if (in.spy == null || !in.spy.ok() || in.spy.values.length < 70) return null;
        double spy1 = pct(in.spy, 21), spy3 = pct(in.spy, 63);
        StringBuilder lead = new StringBuilder(), fade = new StringBuilder(),
                better = new StringBuilder(), lag = new StringBuilder();
        double off = 0, def = 0;
        int offN = 0, defN = 0, leadOff = 0, leadDef = 0, n = 0;
        for (int i = 0; i < in.sector.length && i < OFFENSE.length; i++) {
            MarketData.Series s = in.sector[i];
            if (s == null || !s.ok() || s.values.length < 70) continue;
            n++;
            double r1 = pct(s, 21) - spy1, r3 = pct(s, 63) - spy3;
            StringBuilder to = r3 >= 0 ? (r1 >= 0 ? lead : fade) : (r1 >= 0 ? better : lag);
            to.append(to.length() == 0 ? "" : ", ").append(Theory.SECTOR_NAME[i]);
            if (OFFENSE[i]) {
                off += r1;
                offN++;
                if (r3 >= 0 && r1 >= 0) leadOff++;
            } else {
                def += r1;
                defN++;
                if (r3 >= 0 && r1 >= 0) leadDef++;
            }
        }
        if (n < 8 || offN == 0 || defN == 0) return null;
        Theory.Part p = new Theory.Part();
        p.key = Theory.K_ROTATION;
        p.name = "Sector rotation";
        double gap = off / offN - def / defN;
        p.score = (int) Math.round(clamp(gap / 4) * 100);
        if (lead.length() > 0) p.lines.add("Leading: " + lead);
        if (better.length() > 0) p.lines.add("Improving: " + better);
        if (fade.length() > 0) p.lines.add("Fading: " + fade);
        if (lag.length() > 0) p.lines.add("Lagging: " + lag);
        boolean energy = lead.indexOf("Energy") >= 0 && lead.indexOf("Materials") >= 0;
        p.lines.add(gap >= 1.5 ? "Money is rotating toward offense (growth and economy-"
                + "sensitive sectors): the confident, risk-on pattern"
                : gap <= -1.5 ? "Money is rotating toward defense (staples, utilities, health "
                + "care, real estate): the cautious, late-stage pattern"
                : leadDef > leadOff ? "Defensive sectors hold more of the lead: investors "
                + "are hedging their bets" : "No strong rotation between offense and defense");
        if (energy) p.lines.add("Energy and materials are both leading: the inflation trade");
        return p;
    }

    // ------------------------------------------------------------------ leaders and laggards

    /**
     * Stocks at their three-month high (leaders) and three-month low (laggards), strongest
     * first by one-month change. Fills out.leadIdx / out.lagIdx with indexes into the list
     * the closes came in (Sp500.ALL), eight of each at most.
     */
    static void leaders(double[][] closes, Theory.Out out) {
        if (closes == null) return;
        List<double[]> hi = new ArrayList<>(), lo = new ArrayList<>();
        for (int i = 0; i < closes.length; i++) {
            double[] c = closes[i];
            if (c == null || c.length < 40) continue;
            int k = c.length;
            double last = c[k - 1], max = -Double.MAX_VALUE, min = Double.MAX_VALUE;
            for (double v : c) {
                max = Math.max(max, v);
                min = Math.min(min, v);
            }
            double month = (last / c[Math.max(0, k - 22)] - 1) * 100;
            if (last >= max) hi.add(new double[]{i, month});
            if (last <= min) lo.add(new double[]{i, month});
        }
        java.util.Comparator<double[]> down = new java.util.Comparator<double[]>() {
            @Override
            public int compare(double[] a, double[] b) {
                return Double.compare(b[1], a[1]);
            }
        };
        java.util.Collections.sort(hi, down);
        java.util.Collections.sort(lo, down);
        java.util.Collections.reverse(lo);
        out.highs = hi.size();
        out.lows = lo.size();
        out.leadIdx = new int[Math.min(8, hi.size())];
        out.leadPct = new double[out.leadIdx.length];
        for (int i = 0; i < out.leadIdx.length; i++) {
            out.leadIdx[i] = (int) hi.get(i)[0];
            out.leadPct[i] = hi.get(i)[1];
        }
        out.lagIdx = new int[Math.min(8, lo.size())];
        out.lagPct = new double[out.lagIdx.length];
        for (int i = 0; i < out.lagIdx.length; i++) {
            out.lagIdx[i] = (int) lo.get(i)[0];
            out.lagPct[i] = lo.get(i)[1];
        }
    }

    // ------------------------------------------------------------------ bonds and credit

    /**
     * The yield curve (10-year minus 2-year, FRED T10Y2Y) and the extra yield junk bonds pay
     * over Treasuries (FRED BAMLH0A0HYM2), both in percentage points. A flat or upside-down
     * curve and wide or widening junk spreads are the bond market's warning lights.
     */
    static Theory.Part credit(Fred curve, Fred junk) {
        Theory.Part p = new Theory.Part();
        p.key = Theory.K_CREDIT;
        p.name = "Bonds and credit";
        double sum = 0;
        int k = 0;
        if (curve != null && curve.ok(25)) {
            int n = curve.v.length;
            double now = curve.v[n - 1], before = curve.v[n - 21];
            sum += now < 0 ? -40 : now < 0.3 ? -10 : now < 1.5 ? 20 : 10;
            k++;
            p.lines.add(f("Yield curve: the 10-year pays %.2f points %s than the 2-year (%s "
                            + "a month ago). %s", Math.abs(now), now >= 0 ? "more" : "less",
                    f("%+.2f", before), now < 0 ? "Upside down: the bond market expects a "
                            + "slowdown" : now < 0.3 ? "Nearly flat: bonds are wary"
                            : "A normal upward slope"));
        }
        if (junk != null && junk.ok(25)) {
            int n = junk.v.length;
            double now = junk.v[n - 1], ch = now - junk.v[n - 21];
            sum += Theory.lerp(now, 3, 50, 4, 20, 5, -20, 7, -80, 9, -100);
            sum += clamp(-ch / 0.75) * 60;
            k += 2;
            p.lines.add(f("Junk bonds pay %.2f points over Treasuries, %s over the month. %s",
                    now, Math.abs(ch) < 0.1 ? "steady" : f("%s %.2f", ch > 0 ? "up" : "down",
                            Math.abs(ch)), now >= 5 ? "Lenders are demanding a lot to take "
                            + "risk: credit stress" : ch >= 0.5 ? "Widening fast: stress is "
                            + "building" : now < 3.5 ? "Tight: lenders are relaxed"
                            : "Nothing alarming"));
        }
        if (k == 0) return null;
        p.score = (int) Math.round(Math.max(-100, Math.min(100, sum / k)));
        return p;
    }

    // ------------------------------------------------------------------ oil, metals, Bitcoin

    /**
     * Other markets that often move before stocks: copper against gold (growth against
     * fear), Bitcoin (pure risk appetite) and oil (a spike is an inflation shock, a collapse
     * is a demand scare). All over the last month of daily closes.
     */
    static Theory.Part cross(Theory.In in) {
        Theory.Part p = new Theory.Part();
        p.key = Theory.K_CROSS;
        p.name = "Oil, metals and Bitcoin";
        double sum = 0;
        int k = 0;
        boolean cu = in.copper != null && in.copper.ok() && in.copper.values.length >= 22;
        boolean au = in.gold != null && in.gold.ok() && in.gold.values.length >= 22;
        if (cu && au) {
            double rel = pct(in.copper, 21) - pct(in.gold, 21);
            sum += clamp(rel / 6) * 100;
            k++;
            p.lines.add(f("Copper %+.1f%%, gold %+.1f%% this month: %s", pct(in.copper, 21),
                    pct(in.gold, 21), rel >= 3 ? "copper is winning, a vote for growth"
                            : rel <= -3 ? "gold is winning, a vote for caution" : "no clear vote"));
        }
        if (in.btc != null && in.btc.ok() && in.btc.values.length >= 22) {
            double ch = pct(in.btc, 21);
            sum += clamp(ch / 20) * 100;
            k++;
            p.lines.add(f("Bitcoin %+.1f%% this month: %s", ch, ch >= 10 ? "speculators are "
                    + "confident" : ch <= -10 ? "speculators are pulling back" : "quiet"));
        }
        if (in.oil != null && in.oil.ok() && in.oil.values.length >= 22) {
            double ch = pct(in.oil, 21);
            sum += Math.abs(ch) >= 12 ? -clamp((Math.abs(ch) - 12) / 12) * 100 : 10;
            k++;
            p.lines.add(f("Oil %+.1f%% this month: %s", ch, ch >= 12 ? "a spike, which feeds "
                    + "inflation and squeezes spending" : ch <= -12 ? "a slide this fast "
                    + "usually means demand worries" : "no shock either way"));
        }
        if (k == 0) return null;
        p.score = (int) Math.round(Math.max(-100, Math.min(100, sum / k)));
        return p;
    }

    // ------------------------------------------------------------------ overseas

    static final String[] GLOBAL = {"^N225", "^HSI", "^GDAXI", "^FTSE"};
    static final String[] GLOBAL_NAME = {"Japan", "Hong Kong", "Germany", "Britain"};

    /**
     * How Asia and Europe traded in their latest sessions. Counts only sessions from the
     * last 22 hours, so on a US afternoon it is already old news and is weighted down.
     */
    static Theory.Part overseas(Theory.In in) {
        if (in.global == null) return null;
        StringBuilder sb = new StringBuilder();
        double sum = 0;
        int k = 0;
        for (int i = 0; i < in.global.length && i < GLOBAL_NAME.length; i++) {
            MarketData.Series s = in.global[i];
            if (s == null || !s.ok() || s.values.length < 3) continue;
            int n = s.values.length;
            if (in.now - s.times[n - 1] > 22 * 3600000L || in.now < s.times[n - 1]) continue;
            double ch = (s.values[n - 1] / s.values[n - 2] - 1) * 100;
            sum += ch;
            k++;
            sb.append(k > 1 ? ", " : "").append(GLOBAL_NAME[i]).append(f(" %+.1f%%", ch));
        }
        if (k == 0) return null;
        Theory.Part p = new Theory.Part();
        p.key = Theory.K_GLOBAL;
        p.name = "Overseas markets";
        double avg = sum / k;
        p.score = (int) Math.round(clamp(avg / 1.2) * 100);
        // Before the US open it leads; once New York is trading it has mostly been absorbed.
        int m = minute(in.now);
        p.weight = weekday(in.now) && m < 600 ? 1 : 0.4;
        p.lines.add(sb.toString());
        p.lines.add(Math.abs(avg) < 0.3 ? "A quiet lead-in from overseas" : avg > 0
                ? "A positive lead-in from overseas" : "A negative lead-in from overseas");
        return p;
    }

    // ------------------------------------------------------------------ intraday breadth

    /**
     * Across the S&P 500 right now: how many stocks are up from today's open, and how many
     * sit above their own average price of the day (the plain average of today's 5-minute
     * closes; the free feed carries no volume here, so it isn't true VWAP). Tells an index
     * move carried by a few giants from one the whole market is making.
     * sess: today's 5-minute closes per stock.
     */
    static Theory.Part intraBreadth(double[][] sess) {
        if (sess == null) return null;
        int n = 0, up = 0, over = 0;
        for (double[] c : sess) {
            if (c == null || c.length < 4) continue;
            double sum = 0;
            for (double v : c) sum += v;
            double last = c[c.length - 1];
            n++;
            if (last > c[0]) up++;
            if (last > sum / c.length) over++;
        }
        if (n < 150) return null;
        Theory.Part p = new Theory.Part();
        p.key = Theory.K_INTRA;
        p.name = "Breadth right now";
        double a = 100.0 * up / n, b = 100.0 * over / n;
        p.score = (int) Math.round((a * 2 - 100) * 0.5 + (b * 2 - 100) * 0.5);
        p.lines.add(f("%.0f%% of %d S&P stocks are up from today's open, %.0f%% are above "
                + "their average price of the day", a, n, b));
        p.lines.add(a >= 70 ? "Nearly everything is being bought: a real, broad move"
                : a <= 30 ? "Nearly everything is being sold: a real, broad move"
                : "Mixed under the surface: an index move today leans on a few big names");
        return p;
    }

    // ------------------------------------------------------------------ Fed expectations

    /** The next Fed decision after now from the app's calendar (epoch ms), or 0. */
    static long nextFed(long now) {
        long best = 0;
        for (Econ.Ev e : Econ.all()) {
            if (e.type != Econ.FED) continue;
            long at = Econ.at(e);
            if (at > now && (best == 0 || at < best)) best = at;
        }
        return best;
    }

    /**
     * The Yahoo ticker of the 30-day fed funds future for the month after the next meeting,
     * like ZQF27.CBT. That month's average rate is all post-meeting, so 100 minus its price
     * is what the market expects the rate to be once the meeting is done.
     */
    static String fedContract(long meeting) {
        Calendar c = ny(meeting);
        c.set(Calendar.DAY_OF_MONTH, 1);
        c.add(Calendar.MONTH, 1);
        String codes = "FGHJKMNQUVXZ";
        return "ZQ" + codes.charAt(c.get(Calendar.MONTH)) + f("%02d", c.get(Calendar.YEAR) % 100)
                + ".CBT";
    }

    /**
     * What rate futures expect from the next Fed meeting. fut: daily closes of fedContract;
     * rate: the effective fed funds rate now (FRED DFF). A rough reading: it assumes the
     * move, if any, is a quarter point.
     */
    static Theory.Part fed(MarketData.Series fut, Fred rate, long meeting, long now,
                           Theory.Out out) {
        if (fut == null || !fut.ok() || fut.values.length < 2 || rate == null || !rate.ok(1)
                || meeting <= 0) return null;
        int n = fut.values.length;
        double eff = rate.v[rate.v.length - 1];
        double implied = 100 - fut.values[n - 1];
        double move = implied - eff;
        double before = 100 - fut.values[Math.max(0, n - 6)] - eff;
        if (Math.abs(move) > 1.5) return null;
        Theory.Part p = new Theory.Part();
        p.key = Theory.K_FED;
        p.name = "What the Fed is expected to do";
        double odds = Math.min(100, Math.abs(move) / 0.25 * 100);
        String when = Econ.dayLong(Econ.ymd(ny(meeting)));
        String what = Math.abs(move) < 0.04 ? "no change"
                : f("about a %.0f%% chance of a quarter-point %s", odds, move < 0 ? "cut" : "rise");
        p.lines.add("Rate futures price in " + what + " at the " + when + " meeting (rate now "
                + f("%.2f%%", eff) + ", expected after " + f("%.2f%%", implied) + ")");
        double shift = move - before;
        if (Math.abs(shift) >= 0.03) {
            p.lines.add("Over the past week the market has moved toward " + (shift < 0
                    ? "lower rates, which stocks usually like" : "higher rates, which leans "
                    + "on stocks"));
        }
        p.score = (int) Math.round(clamp(-shift / 0.1) * 70);
        if (meeting - now < 2 * 86400000L) {
            out.careful.add("The Fed decides " + (Econ.ymd(ny(meeting)) == Theory.ymd(now)
                    ? "today" : when) + ". Futures expect " + what + ". A surprise either "
                    + "way moves everything at once.");
        }
        return p;
    }

    // ------------------------------------------------------------------ crowd mood

    /** One ingredient of the mood meter, 0 (fear) to 100 (greed). */
    static final class Gauge {
        String name = "", text = "";
        int value;
    }

    /**
     * The app's own crowd-mood meter: 0 is extreme fear, 100 is extreme greed. It asks how
     * the crowd is behaving, which is a different question from where the market is going:
     * extremes tend to mark turning points the other way.
     */
    static final class Mood {
        boolean ok;
        int value;
        String label = "";
        final List<Gauge> parts = new ArrayList<>();
        /** The price-based ingredients alone, now and in the past (-1 if unknown). */
        int core = -1, weekAgo = -1, monthAgo = -1;
    }

    static final String[] MOOD = {"Extreme fear", "Fear", "Neutral", "Greed", "Extreme greed"};

    static int moodBand(int v) {
        return v < 25 ? 0 : v < 45 ? 1 : v <= 55 ? 2 : v <= 75 ? 3 : 4;
    }

    /** Where x sits between fear (the value that scores 0) and greed (scores 100). */
    private static int scale(double x, double fear, double greed) {
        double t = (x - fear) / (greed - fear);
        return (int) Math.round(Math.max(0, Math.min(1, t)) * 100);
    }

    private static void gauge(Mood m, String name, int value, String text) {
        Gauge g = new Gauge();
        g.name = name;
        g.value = value;
        g.text = text;
        m.parts.add(g);
    }

    private static boolean has(MarketData.Series s, int bars) {
        return s != null && s.ok() && s.values.length >= bars;
    }

    /**
     * Builds the meter from whatever loaded. Up to eight ingredients, each 0 to 100, averaged:
     * momentum, breadth, new highs against new lows, the VIX against its own average,
     * options (puts against calls), junk-bond demand, stocks against safe bonds, and
     * Bitcoin. With deep set, also rebuilds the price-based ones a week and a month back.
     */
    static Mood mood(Theory.In in, boolean deep) {
        Mood m = new Mood();
        int coreSum = 0, coreN = 0;
        MarketData.Series spx = in.index[0];
        if (has(spx, 130)) {
            double avg = FullChart.sma(spx.values, 125)[spx.values.length - 1];
            double gap = (spx.values[spx.values.length - 1] / avg - 1) * 100;
            int v = scale(gap, -6, 8);
            gauge(m, "Momentum", v, f("The S&P is %.1f%% %s its 125-day average", Math.abs(gap),
                    gap >= 0 ? "above" : "below"));
            coreSum += v;
            coreN++;
        }
        if (in.wide != null) {
            int n = 0, over = 0, hi = 0, lo = 0;
            for (double[] c : in.wide) {
                if (c == null || c.length < 52) continue;
                int k = c.length;
                double s50 = 0, max = -Double.MAX_VALUE, min = Double.MAX_VALUE;
                for (int i = k - 50; i < k; i++) s50 += c[i];
                for (double x : c) {
                    max = Math.max(max, x);
                    min = Math.min(min, x);
                }
                n++;
                if (c[k - 1] > s50 / 50) over++;
                if (c[k - 1] >= max) hi++;
                if (c[k - 1] <= min) lo++;
            }
            if (n >= 40) {
                double pct = 100.0 * over / n;
                gauge(m, "Breadth", scale(pct, 15, 85), f("%.0f%% of S&P stocks are above "
                        + "their 50-day average", pct));
                gauge(m, "New highs against new lows", scale(100.0 * (hi - lo) / n, -8, 8),
                        hi + " stocks at a three-month high, " + lo + " at a three-month low");
            }
        }
        if (has(in.vix, 55)) {
            double v = in.vix.values[in.vix.values.length - 1];
            double avg = FullChart.sma(in.vix.values, 50)[in.vix.values.length - 1];
            int val = (scale(v / avg, 1.35, 0.75) + scale(v, 30, 12)) / 2;
            gauge(m, "Volatility", val, f("VIX %.1f against a 50-day average of %.1f", v, avg));
            coreSum += val;
            coreN++;
        }
        if (in.opt != null && in.opt.ok && in.opt.callVol > 0) {
            double pc = in.opt.putVol / in.opt.callVol;
            gauge(m, "Options", scale(pc, 1.9, 0.8), f("%.2f puts traded for every call on "
                    + "SPY", pc));
        }
        if (has(in.hyg, 22) && has(in.lqd, 22)) {
            double rel = pct(in.hyg, 21) - pct(in.lqd, 21);
            int v = scale(rel, -2, 2);
            gauge(m, "Junk-bond demand", v, f("Junk bonds are %s safe bonds by %.1f%% this "
                    + "month", rel >= 0 ? "beating" : "lagging", Math.abs(rel)));
            coreSum += v;
            coreN++;
        }
        if (has(in.spy, 22) && has(in.tlt, 22)) {
            double rel = pct(in.spy, 21) - pct(in.tlt, 21);
            int v = scale(rel, -6, 6);
            gauge(m, "Stocks against safe bonds", v, f("Stocks are %s long Treasuries by "
                    + "%.1f%% this month", rel >= 0 ? "beating" : "lagging", Math.abs(rel)));
            coreSum += v;
            coreN++;
        }
        if (has(in.btc, 22)) {
            double ch = pct(in.btc, 21);
            int v = scale(ch, -25, 25);
            gauge(m, "Speculation (Bitcoin)", v, f("Bitcoin %+.0f%% this month", ch));
            coreSum += v;
            coreN++;
        }
        if (m.parts.size() < 3) return m;
        int sum = 0;
        for (Gauge g : m.parts) sum += g.value;
        m.value = Math.round(sum / (float) m.parts.size());
        m.label = MOOD[moodBand(m.value)];
        m.core = coreN == 0 ? -1 : Math.round(coreSum / (float) coreN);
        m.ok = true;
        if (deep && has(spx, 260)) {
            int n = spx.values.length;
            Mood w = mood(Theory.asOf(in, n - 6), false), mo = mood(Theory.asOf(in, n - 22), false);
            m.weekAgo = w.core;
            m.monthAgo = mo.core;
        }
        return m;
    }

    /** What the meter's reading has usually meant, in a sentence. */
    static String moodMeans(Mood m) {
        if (m == null || !m.ok) return "";
        switch (moodBand(m.value)) {
            case 0:
                return "The crowd is scared. Readings this low have historically been "
                        + "better for buyers than for sellers, though fear can stay for weeks.";
            case 1:
                return "The crowd is nervous. Not an extreme, but dips get sold faster "
                        + "when people are already uneasy.";
            case 2:
                return "No strong mood either way.";
            case 3:
                return "The crowd is confident. That's normal in an uptrend and not a "
                        + "warning by itself.";
            default:
                return "The crowd is all in. Readings this high don't end rallies on their "
                        + "own, but there are few buyers left to surprise, so it's a poor "
                        + "time to chase.";
        }
    }
}
