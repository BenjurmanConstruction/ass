package app.easywake;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * The scheduled US reports and Federal Reserve meetings that move markets: the dates,
 * what a strong or weak number usually means, and the sums for the Week ahead screen
 * and its heads-up notifications. No Android in here, so it can be checked off the phone
 * (tools/week-check).
 *
 * Dates were copied in November 2026 from the Federal Reserve's meeting calendar, the
 * Bureau of Labor Statistics release schedule and the Bureau of Economic Analysis
 * release schedule. They are built into the app, so they don't update on their own.
 */
final class Econ {
    static final int FED = 0, MINUTES = 1, CPI = 2, PPI = 3, PCE = 4, GDP = 5, JOBS = 6;

    static final String[] NAMES = {
            "Fed interest rate decision", "Fed meeting minutes",
            "CPI inflation report", "PPI wholesale inflation report",
            "PCE inflation, income and spending", "GDP report", "Jobs report"};
    static final String[] SHORT = {"Fed decision", "Fed minutes", "CPI", "PPI", "PCE",
            "GDP", "Jobs report"};
    static final String[] IMPACT = {"Very high", "Medium", "Very high", "Medium", "High",
            "High", "Very high"};
    /** 3 = very high, 2 = high, 1 = medium. */
    static final int[] LEVEL = {3, 1, 3, 1, 2, 2, 3};
    /** Release time in minutes after midnight, New York time. */
    static final int[] ET_MINUTES = {14 * 60, 14 * 60, 510, 510, 510, 510, 510};

    /**
     * What usually follows a number or tone that points to higher rates. Worded to hold
     * whether the Fed is raising, holding or cutting: "rate expectations move up" means
     * more or bigger hikes when it is raising, and fewer or later cuts when it is cutting.
     */
    static final String[] HAWK = {
            "Hawkish: a hike, or a hint that rates will go higher or stay high for longer "
                    + "than traders thought. Yields and the dollar tend to rise, and tech "
                    + "and small companies usually feel it most.",
            "Hawkish: more officials worried about inflation than traders expected.",
            "Hot (above forecast) is hawkish: rate expectations move up, yields rise and "
                    + "stocks often drop at the open.",
            "Hot is hawkish, but this is a smaller mover. Traders use it to guess the "
                    + "next CPI and PCE.",
            "Hot is hawkish: this is the inflation gauge the Fed itself watches, so rate "
                    + "expectations move up and yields rise.",
            "Strong growth gives the Fed room to keep rates high or raise them, so yields "
                    + "can rise. Stocks are usually fine with it unless inflation is the "
                    + "worry.",
            "Strong (more jobs, lower unemployment, faster pay) is hawkish: the Fed has "
                    + "more room to raise rates or hold them high, so rate expectations "
                    + "move up and yields rise."};
    /** What usually follows a number or tone that points to lower rates. */
    static final String[] DOVE = {
            "Dovish: a hold or a cut, or a hint that the Fed is nearly done raising. "
                    + "Yields tend to fall and stocks usually like it. The press conference "
                    + "half an hour later often moves markets more than the decision.",
            "Dovish: more officials worried about jobs and growth than about inflation.",
            "Cool (below forecast) is dovish: rate expectations ease, yields fall and "
                    + "stocks usually bounce.",
            "Cool is dovish, with the same small-mover warning.",
            "Cool is dovish: rate expectations ease and yields fall.",
            "Weak growth pulls rate expectations down, but a big miss stirs up recession "
                    + "fear, which stocks don't like.",
            "Weak is dovish: rate expectations ease and yields fall. A very weak number "
                    + "can still sink stocks on recession fear."};

    // Each date is year*10000 + month*100 + day.
    static final int[] FED_DAYS = {20261209, 20270127, 20270317, 20270428, 20270609,
            20270728, 20270915, 20271027, 20271208};
    /** Minutes come out three weeks after each decision. */
    static final int[] MINUTES_DAYS = {20261230, 20270217, 20270407, 20270519,
            20270630, 20270818, 20271006, 20271117, 20271229};
    static final int[] CPI_DAYS = {20261210, 20270113, 20270211, 20270310, 20270413,
            20270512, 20270610, 20270714, 20270811, 20270914, 20271014, 20271110, 20271210};
    static final int[] PPI_DAYS = {20261215, 20270114, 20270212, 20270312, 20270414,
            20270513, 20270611, 20270715, 20270810, 20270910, 20271015, 20271112, 20271215};
    static final int[] JOBS_DAYS = {20261204, 20270108, 20270205, 20270305, 20270402,
            20270507, 20270604, 20270702, 20270806, 20270903, 20271008, 20271105, 20271203};
    /** GDP and the PCE report come out together. */
    static final int[] BEA_DAYS = {20261223, 20270128, 20270225, 20270331, 20270429,
            20270527, 20270625, 20270729, 20270825, 20270930, 20271028, 20271124, 20271222};

    static final class Ev {
        int day;
        int type;
        // One-off events (WATCH) carry their own words, time and level.
        String title, shortTitle, impactText, goodText, badText;
        int minutes = -1, lvl;

        String name() {
            return title != null ? title : NAMES[type];
        }

        String shortName() {
            return shortTitle != null ? shortTitle : SHORT[type];
        }

        String impact() {
            return impactText != null ? impactText : IMPACT[type];
        }

        int level() {
            return type == WATCH ? lvl : LEVEL[type];
        }

        int etMinutes() {
            return minutes >= 0 ? minutes : ET_MINUTES[type];
        }

        /** What the up side looks like: the hawkish read for reports, "goes well" for one-offs. */
        String upText() {
            return goodText != null ? goodText : HAWK[type];
        }

        String downText() {
            return badText != null ? badText : DOVE[type];
        }
    }

    /** One-off market events (earnings, filings, hearings), not a regular report. */
    static final int WATCH = 7;

    private static Ev watch(int day, int etMinutes, int level, String title, String shortTitle,
                            String good, String bad) {
        Ev e = new Ev();
        e.day = day;
        e.type = WATCH;
        e.minutes = etMinutes;
        e.lvl = level;
        e.title = title;
        e.shortTitle = shortTitle;
        e.impactText = level >= 3 ? "Very high" : level == 2 ? "High" : "Medium";
        e.goodText = good;
        e.badText = bad;
        return e;
    }

    /**
     * One-off events the owner asked to watch (Dec 2026). Dates and times are as reported
     * at the time and can move; these go stale once they pass, which is fine.
     */
    static List<Ev> watchList() {
        List<Ev> out = new ArrayList<>();
        out.add(watch(20261209, 17 * 60 + 30, 3, "Nvidia quarterly report (10-Q) deadline",
                "Nvidia 10-Q",
                "Goes well: filed by today's extended deadline, with nothing worse than the "
                        + "late notice already said. The biggest overhang starts to lift.",
                "Goes badly: not filed, or it shows restated numbers or export penalties. "
                        + "Expect another leg down, and a Nasdaq deficiency notice would "
                        + "follow a missed deadline. (The filing can land any time before "
                        + "the 5:30 PM New York cutoff.)"));
        out.add(watch(20261209, 16 * 60 + 5, 3, "Broadcom earnings (after the close)",
                "Broadcom",
                "Goes well: it raises its AI revenue outlook for next year, meaning Google, "
                        + "Meta and its other custom-chip buyers are still ordering. That "
                        + "pushes back on the \"AI spending peaks in 2027\" fear and can "
                        + "lift chips, Nvidia included.",
                "Goes badly: a flat or lower AI outlook backs up the spending-slowdown "
                        + "fear, and chip stocks likely fall further. Call at 5 PM New York "
                        + "time."));
        out.add(watch(20261210, 9 * 60 + 30, 2,
                "Jensen Huang before the House intelligence committee", "Huang hearing",
                "Goes well: no new allegations, and clear answers on export controls.",
                "Goes badly: new revelations about shipments or his conduct, or lawmakers "
                        + "pushing for penalties. The exact time hasn't been announced, so "
                        + "this shows at the market open."));
        out.add(watch(20261214, 16 * 60 + 5, 2, "Oracle earnings (date expected, not "
                        + "confirmed)", "Oracle",
                "Goes well: a growing backlog of AI contracts and steady spending plans, "
                        + "easing worry about its debt.",
                "Goes badly: cuts to its data center spending, or more credit stress. The "
                        + "most stretched AI builder pulling back would feed the capex "
                        + "fear."));
        out.add(watch(20261217, 16 * 60 + 5, 2, "Micron earnings (after the close)", "Micron",
                "Goes well: rising memory prices and strong AI demand comments, an early "
                        + "sign chip orders are holding up.",
                "Goes badly: memory prices slipping or orders being pushed out. Memory "
                        + "orders are usually the first to be cut when demand slows."));
        return out;
    }

    private static List<Ev> cache;

    private Econ() {}

    private static void add(List<Ev> out, int[] days, int type) {
        for (int d : days) {
            Ev e = new Ev();
            e.day = d;
            e.type = type;
            out.add(e);
        }
    }

    /** Every built-in event, earliest first; on the same day the bigger one comes first. */
    static synchronized List<Ev> all() {
        if (cache != null) return cache;
        List<Ev> out = new ArrayList<>();
        add(out, FED_DAYS, FED);
        add(out, MINUTES_DAYS, MINUTES);
        add(out, CPI_DAYS, CPI);
        add(out, PPI_DAYS, PPI);
        add(out, JOBS_DAYS, JOBS);
        add(out, BEA_DAYS, GDP);
        add(out, BEA_DAYS, PCE);
        out.addAll(watchList());
        Collections.sort(out, new Comparator<Ev>() {
            @Override
            public int compare(Ev x, Ev y) {
                if (x.day != y.day) return Integer.compare(x.day, y.day);
                if (x.etMinutes() != y.etMinutes()) {
                    return Integer.compare(x.etMinutes(), y.etMinutes());
                }
                return Integer.compare(y.level(), x.level());
            }
        });
        cache = out;
        return out;
    }

    // ---------- dates ----------

    static int ymd(Calendar c) {
        return c.get(Calendar.YEAR) * 10000 + (c.get(Calendar.MONTH) + 1) * 100
                + c.get(Calendar.DAY_OF_MONTH);
    }

    /** Noon on that date in the phone's time zone. */
    static Calendar cal(int ymd) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(ymd / 10000, ymd / 100 % 100 - 1, ymd % 100, 12, 0, 0);
        return c;
    }

    static int addDays(int ymd, int n) {
        Calendar c = cal(ymd);
        c.add(Calendar.DAY_OF_MONTH, n);
        return ymd(c);
    }

    /** The Monday of the week to show: this week, or the coming one on a weekend. */
    static int weekStart(Calendar now) {
        Calendar c = cal(ymd(now));
        int dow = c.get(Calendar.DAY_OF_WEEK);
        if (dow == Calendar.SATURDAY) c.add(Calendar.DAY_OF_MONTH, 2);
        else if (dow == Calendar.SUNDAY) c.add(Calendar.DAY_OF_MONTH, 1);
        else c.add(Calendar.DAY_OF_MONTH, Calendar.MONDAY - dow);
        return ymd(c);
    }

    /** The moment an event is released. */
    static long at(Ev e) {
        Calendar c = Calendar.getInstance(TimeZone.getTimeZone("America/New_York"));
        c.clear();
        c.set(e.day / 10000, e.day / 100 % 100 - 1, e.day % 100,
                e.etMinutes() / 60, e.etMinutes() % 60, 0);
        return c.getTimeInMillis();
    }

    /** A moment as the phone's own clock time, like "7:30 AM". */
    static String clock(long t) {
        return new SimpleDateFormat("h:mm a", Locale.US).format(new Date(t));
    }

    static String dayShort(int ymd) {
        return new SimpleDateFormat("EEE", Locale.US).format(cal(ymd).getTime());
    }

    static String dayLong(int ymd) {
        return new SimpleDateFormat("EEE, MMM d", Locale.US).format(cal(ymd).getTime());
    }

    // ---------- picking events ----------

    /** Events from one date to another, both included. */
    static List<Ev> between(int from, int to) {
        List<Ev> out = new ArrayList<>();
        for (Ev e : all()) {
            if (e.day >= from && e.day <= to) out.add(e);
        }
        return out;
    }

    static List<Ev> on(int day) {
        return between(day, day);
    }

    /** The next event of one kind that hasn't been released yet, or null. */
    static Ev nextOf(int type, long now) {
        for (Ev e : all()) {
            if (e.type == type && at(e) > now) return e;
        }
        return null;
    }

    static boolean hasFed(int year, int month) {
        for (int d : FED_DAYS) {
            if (d / 100 == year * 100 + month) return true;
        }
        return false;
    }

    static int level(List<Ev> events) {
        int top = 0;
        for (Ev e : events) top = Math.max(top, e.level());
        return top;
    }

    static String rating(int level) {
        return level >= 3 ? "Big week" : (level == 2 ? "Worth watching" : "Quiet week");
    }

    // ---------- words ----------

    /** "Jobs report Fri" style list of the events that matter, for one line. */
    static String names(List<Ev> events, int minLevel) {
        StringBuilder sb = new StringBuilder();
        for (Ev e : events) {
            if (e.level() < minLevel) continue;
            if (sb.length() > 0) sb.append(", ");
            sb.append(e.shortName()).append(' ').append(dayShort(e.day));
        }
        return sb.toString();
    }

    /** One line about the week after the one shown, or "" if nothing big is in it. */
    static String nextLine(List<Ev> next) {
        String s = names(next, 2);
        return s.isEmpty() ? "" : "Next week: " + s + ".";
    }

    /** The Sunday heads-up: {title, text}. */
    static String[] sunday(Calendar now) {
        int mon = weekStart(now);
        List<Ev> week = between(mon, addDays(mon, 4));
        List<Ev> next = between(addDays(mon, 7), addDays(mon, 11));
        String title = "Week ahead: " + rating(level(week)).toLowerCase(Locale.US);
        StringBuilder sb = new StringBuilder();
        for (Ev e : week) {
            if (sb.length() > 0) sb.append('\n');
            sb.append(dayShort(e.day)).append(' ').append(clock(at(e))).append("  ")
                    .append(e.name());
        }
        if (week.isEmpty()) sb.append("No major scheduled reports this week.");
        String after = nextLine(next);
        if (!after.isEmpty()) sb.append('\n').append(after);
        return new String[]{title, sb.toString()};
    }

    /** The heads-up an hour before a release: {title, text}, or null if nothing is due. */
    static String[] reminder(long release) {
        List<Ev> due = new ArrayList<>();
        for (Ev e : all()) {
            if (at(e) == release) due.add(e);
        }
        if (due.isEmpty()) return null;
        StringBuilder title = new StringBuilder();
        for (int i = 0; i < due.size(); i++) {
            if (i > 0) title.append(i == due.size() - 1 ? " and " : ", ");
            title.append(due.get(i).shortName());
        }
        title.append(" at ").append(clock(release));
        StringBuilder sb = new StringBuilder();
        for (Ev e : due) {
            if (sb.length() > 0) sb.append("\n\n");
            if (due.size() > 1) sb.append(e.shortName()).append(": ");
            sb.append(e.upText()).append('\n').append(e.downText());
        }
        return new String[]{title.toString(), sb.toString()};
    }

    /** Today's releases as bullet lines for the wake screen, or "". */
    static String todayText(Calendar now) {
        StringBuilder sb = new StringBuilder();
        for (Ev e : on(ymd(now))) {
            if (sb.length() > 0) sb.append('\n');
            sb.append("• ").append(clock(at(e))).append("  ").append(e.name())
                    .append(e.level() >= 2 ? " (market mover)" : "");
        }
        return sb.toString();
    }

    // ---------- heads-up times ----------

    static final long HOUR = 3600000L;

    /**
     * The next heads-up after now: {when to show it, kind (0 Sunday, 1 before a report),
     * the report's release time}. Null if both kinds are switched off.
     */
    static long[] nextAlert(long now, boolean sunday, boolean beforeReports) {
        long best = Long.MAX_VALUE;
        long kind = 0;
        long release = 0;
        if (sunday) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(now);
            int ahead = (Calendar.SUNDAY - c.get(Calendar.DAY_OF_WEEK) + 7) % 7;
            c.add(Calendar.DAY_OF_MONTH, ahead);
            c.set(Calendar.HOUR_OF_DAY, 18);
            c.set(Calendar.MINUTE, 0);
            c.set(Calendar.SECOND, 0);
            c.set(Calendar.MILLISECOND, 0);
            if (c.getTimeInMillis() <= now) c.add(Calendar.DAY_OF_MONTH, 7);
            best = c.getTimeInMillis();
        }
        if (beforeReports) {
            for (Ev e : all()) {
                if (e.level() < 2) continue;
                long t = at(e) - HOUR;
                if (t > now && t < best) {
                    best = t;
                    kind = 1;
                    release = at(e);
                }
            }
        }
        return best == Long.MAX_VALUE ? null : new long[]{best, kind, release};
    }
}
