package app.easywake;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

/**
 * A rough read of what traders expect from the next Fed decision, worked out from the
 * price of fed funds futures (the same idea as the CME FedWatch tool).
 *
 * A fed funds future settles at 100 minus the average overnight rate for its month. In
 * a month with a Fed meeting, the days up to the decision run at today's rate and the
 * days after it at the new one, so the price tells you the new rate traders expect.
 */
final class RateOdds {
    private static final String CODES = "FGHJKMNQUVXZ";

    static final class Result {
        boolean ok;
        /** The decision this is about, year*10000 + month*100 + day. 0 if none is left. */
        int fedDay;
        String text = "";
        String detail = "";
    }

    private RateOdds() {}

    /** Yahoo's ticker for the fed funds future of one month, like ZQZ26.CBT. */
    static String contract(int year, int month) {
        return "ZQ" + CODES.charAt(month - 1) + String.format(Locale.US, "%02d", year % 100)
                + ".CBT";
    }

    static int daysIn(int year, int month) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(year, month - 1, 1);
        return c.getActualMaximum(Calendar.DAY_OF_MONTH);
    }

    /**
     * The rate expected after the meeting. The new rate starts the day after the
     * decision, so the first meetingDay days of the month run at the old one.
     */
    static double after(double rateNow, double price, int monthDays, int meetingDay) {
        double average = 100 - price;
        return (average * monthDays - rateNow * meetingDay) / (monthDays - meetingDay);
    }

    /** Plain words for the gap between today's rate and the expected one, or null. */
    static String describe(double rateNow, double rateAfter) {
        double steps = (rateAfter - rateNow) / 0.25;
        if (Double.isNaN(steps) || Math.abs(steps) > 3.2) return null;
        String dir = steps < 0 ? "cut" : "hike";
        double size = Math.abs(steps);
        if (size < 0.05) {
            return "Traders see almost no chance of a change: a hold looks close to certain.";
        }
        if (size < 0.95) {
            long p = Math.round(size * 100);
            return "Traders put about " + p + "% odds on a quarter-point " + dir + " and "
                    + (100 - p) + "% on no change.";
        }
        long extra = Math.round((size - 1) * 100);
        if (extra < 5) return "A quarter-point " + dir + " is fully priced in.";
        if (extra > 95) return "A half-point " + dir + " is close to fully priced in.";
        return "A quarter-point " + dir + " is fully priced in, with about " + extra
                + "% odds of a half-point " + dir + ".";
    }

    private static double fredLast(String id) throws Exception {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -30);
        String start = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.getTime());
        String body = MarketData.http("https://fred.stlouisfed.org/graph/fredgraph.csv?id="
                + id + "&cosd=" + start);
        double last = Double.NaN;
        String[] lines = body.split("\n");
        for (int i = 1; i < lines.length; i++) {
            String[] parts = lines[i].trim().split(",");
            if (parts.length < 2) continue;
            try {
                last = Double.parseDouble(parts[1]);
            } catch (NumberFormatException e) {
                // Missing readings are listed as a "." instead of a number.
            }
        }
        if (Double.isNaN(last)) throw new Exception("no rate returned");
        return last;
    }

    private static double price(String symbol) throws Exception {
        MarketData.Series s = MarketData.fetch(new MarketData.Sym(symbol, symbol, null), 2);
        if (!s.ok() || Double.isNaN(s.last)) throw new Exception("no price for " + symbol);
        // A fed funds future can only sensibly sit between a 10% rate and a 0% one.
        if (s.last < 90 || s.last > 100) throw new Exception("odd price for " + symbol);
        return s.last;
    }

    /**
     * The meeting month's contract. If its own ticker doesn't answer and the meeting is
     * this month, the front-month ticker (ZQ=F) is the same contract, so that is tried.
     */
    private static double meetingMonthPrice(int y, int m) throws Exception {
        try {
            return price(contract(y, m));
        } catch (Exception e) {
            Calendar now = Calendar.getInstance();
            if (now.get(Calendar.YEAR) == y && now.get(Calendar.MONTH) + 1 == m) {
                return price("ZQ=F");
            }
            throw e;
        }
    }

    /** Uses the internet, so call it off the main thread. */
    static Result load(long now) {
        Result r = new Result();
        Econ.Ev fed = Econ.nextOf(Econ.FED, now);
        if (fed == null) return r;
        r.fedDay = fed.day;
        try {
            int y = fed.day / 10000, m = fed.day / 100 % 100, d = fed.day % 100;
            int n = daysIn(y, m);
            int ny = m == 12 ? y + 1 : y, nm = m == 12 ? 1 : m + 1;
            double rateNow = fredLast("DFF");
            double price;
            double rateAfter;
            int usedMonth;
            if (n - d >= 10 || Econ.hasFed(ny, nm)) {
                // Enough days left after the decision for this month's price to show it.
                if (n - d < 3) return r;
                price = meetingMonthPrice(y, m);
                rateAfter = after(rateNow, price, n, d);
                usedMonth = m;
            } else {
                // A late-month meeting barely moves its own month's average, so read
                // the next month instead: with no meeting in it, it is all the new rate.
                price = price(contract(ny, nm));
                rateAfter = 100 - price;
                usedMonth = nm;
            }
            String text = describe(rateNow, rateAfter);
            if (text == null) return r;
            Calendar c = Calendar.getInstance();
            c.clear();
            c.set(2000, usedMonth - 1, 1);
            r.text = text;
            r.detail = "Rough estimate from the "
                    + new SimpleDateFormat("MMMM", Locale.US).format(c.getTime())
                    + " fed funds futures price (" + String.format(Locale.US, "%.3f", price)
                    + ") and today's overnight rate ("
                    + String.format(Locale.US, "%.2f%%", rateNow) + "), the same way the "
                    + "CME FedWatch tool does it. CME publishes no free feed of its own "
                    + "numbers, so tap below for the official figures; they can differ "
                    + "from this by a few points.";
            r.ok = true;
        } catch (Exception e) {
            r.ok = false;
        }
        return r;
    }
}
