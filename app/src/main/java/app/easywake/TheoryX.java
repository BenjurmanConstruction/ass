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
        }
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
}
