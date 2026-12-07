package app.easywake;

import java.util.Calendar;
import java.util.List;
import java.util.TimeZone;

/**
 * Off-phone checks for Week ahead: dates, the week verdict, heads-up times and the
 * rate-odds sums. Compile with Econ.java, RateOdds.java and a MarketData stub that has
 * just Sym, Series, fetch() and http().
 */
public class TWeek {
    static int fails;

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
        if (!ok) fails++;
    }

    static Calendar at(int y, int m, int d, int h, int min) {
        Calendar c = Calendar.getInstance();
        c.clear();
        c.set(y, m - 1, d, h, min, 0);
        return c;
    }

    public static void main(String[] a) {
        TimeZone.setDefault(TimeZone.getTimeZone("America/Chicago"));

        // Every built-in date is a weekday.
        boolean weekdays = true;
        for (Econ.Ev e : Econ.all()) {
            int dow = Econ.cal(e.day).get(Calendar.DAY_OF_WEEK);
            if (dow == Calendar.SATURDAY || dow == Calendar.SUNDAY) {
                weekdays = false;
                System.out.println("      weekend date " + e.day + " " + e.name());
            }
        }
        check("all " + Econ.all().size() + " dates fall on weekdays", weekdays);

        // Which week is shown.
        check("Mon Nov 30 shows its own week", Econ.weekStart(at(2026, 11, 30, 18, 30)) == 20261130);
        check("Fri Dec 4 shows its own week", Econ.weekStart(at(2026, 12, 4, 9, 0)) == 20261130);
        check("Sat Dec 5 shows the coming week", Econ.weekStart(at(2026, 12, 5, 9, 0)) == 20261207);
        check("Sun Dec 6 shows the coming week", Econ.weekStart(at(2026, 12, 6, 18, 0)) == 20261207);
        check("week start crosses a year end", Econ.weekStart(at(2027, 1, 1, 9, 0)) == 20261228);
        check("addDays crosses a month", Econ.addDays(20261130, 4) == 20261204);

        // This week and next.
        List<Econ.Ev> week = Econ.between(20261130, 20261204);
        check("this week has just the jobs report",
                week.size() == 1 && week.get(0).type == Econ.JOBS);
        check("this week is a Big week", Econ.rating(Econ.level(week)).equals("Big week"));
        List<Econ.Ev> next = Econ.between(20261207, 20261211);
        check("next week line, watched events included", Econ.nextLine(next).equals(
                "Next week: Fed decision Wed, Broadcom Wed, Nvidia 10-Q Wed, CPI Thu, "
                        + "Huang hearing Thu."));
        check("a week with only minutes is quiet",
                Econ.rating(Econ.level(Econ.between(20261228, 20270101))).equals("Quiet week"));
        check("jobs at 7:30 AM Central", Econ.clock(Econ.at(week.get(0))).equals("7:30 AM"));
        check("Fed at 1:00 PM Central", Econ.clock(Econ.at(next.get(0))).equals("1:00 PM"));

        // Heads-ups, walking forward from Monday evening.
        long now = at(2026, 11, 30, 18, 30).getTimeInMillis();
        long[] n1 = Econ.nextAlert(now, true, true);
        check("first: jobs heads-up Fri 6:30 AM",
                n1[1] == 1 && n1[0] == at(2026, 12, 4, 6, 30).getTimeInMillis());
        long[] n2 = Econ.nextAlert(n1[0], true, true);
        check("then: Sunday Dec 6 at 6 PM",
                n2[1] == 0 && n2[0] == at(2026, 12, 6, 18, 0).getTimeInMillis());
        long[] n3 = Econ.nextAlert(n2[0], true, true);
        check("then: Fed heads-up Wed noon",
                n3[1] == 1 && n3[0] == at(2026, 12, 9, 12, 0).getTimeInMillis());
        long[] n3b = Econ.nextAlert(n3[0], true, true);
        check("then: Broadcom heads-up Wed 2:05 PM",
                n3b[1] == 1 && n3b[0] == at(2026, 12, 9, 14, 5).getTimeInMillis()
                        && Econ.reminder(n3b[2])[0].startsWith("Broadcom at"));
        long[] n3c = Econ.nextAlert(n3b[0], true, true);
        check("then: Nvidia 10-Q heads-up Wed 3:30 PM",
                n3c[1] == 1 && n3c[0] == at(2026, 12, 9, 15, 30).getTimeInMillis()
                        && Econ.reminder(n3c[2])[1].startsWith("Goes well"));
        long[] n4 = Econ.nextAlert(n3c[0], true, true);
        check("then: CPI heads-up Thu 6:30 AM",
                n4[1] == 1 && n4[0] == at(2026, 12, 10, 6, 30).getTimeInMillis());
        check("Sunday only skips reports", Econ.nextAlert(now, true, false)[1] == 0);
        check("both off gives nothing", Econ.nextAlert(now, false, false) == null);
        // Walk the whole schedule: always moves forward, never gets stuck.
        long t = now;
        int count = 0;
        boolean forward = true;
        while (count < 500) {
            long[] n = Econ.nextAlert(t, true, true);
            if (n == null || n[0] <= t) {
                forward = false;
                break;
            }
            t = n[0];
            count++;
            if (t > at(2028, 1, 15, 0, 0).getTimeInMillis()) break;
        }
        check("heads-ups keep moving forward (" + count + " through 2027)", forward && count > 100);

        // The words.
        String[] sun = Econ.sunday(at(2026, 12, 6, 18, 0));
        System.out.println("      [" + sun[0] + "]\n      " + sun[1].replace("\n", "\n      "));
        check("Sunday Dec 6 title", sun[0].equals("Week ahead: big week"));
        check("Sunday Dec 6 lists Fed and CPI", sun[1].contains("Wed 1:00 PM  Fed interest rate decision")
                && sun[1].contains("Thu 7:30 AM  CPI inflation report"));
        String[] rem = Econ.reminder(Econ.at(week.get(0)));
        System.out.println("      [" + rem[0] + "]\n      " + rem[1].replace("\n", "\n      "));
        check("jobs reminder title", rem[0].equals("Jobs report at 7:30 AM"));
        String[] two = Econ.reminder(Econ.at(Econ.on(20261223).get(0)));
        System.out.println("      [" + two[0] + "]");
        check("GDP and PCE share one reminder", two[0].equals("PCE and GDP at 7:30 AM")
                || two[0].equals("GDP and PCE at 7:30 AM"));
        check("nothing due at a random time", Econ.reminder(12345L) == null);
        check("wake screen line on jobs day", Econ.todayText(at(2026, 12, 4, 6, 0))
                .equals("• 7:30 AM  Jobs report (market mover)"));
        check("wake screen empty on a plain day", Econ.todayText(at(2026, 12, 1, 6, 0)).isEmpty());

        // Rate odds.
        check("December 2026 contract", RateOdds.contract(2026, 12).equals("ZQZ26.CBT"));
        check("January 2027 contract", RateOdds.contract(2027, 1).equals("ZQF27.CBT"));
        check("December has 31 days", RateOdds.daysIn(2026, 12) == 31);
        check("February 2027 has 28 days", RateOdds.daysIn(2027, 2) == 28);
        double r0 = 3.63;
        // Price that a full quarter-point cut on Dec 9 would give.
        double full = 100 - (9 * r0 + 22 * (r0 - 0.25)) / 31;
        check("full cut comes back as -0.25",
                Math.abs(RateOdds.after(r0, full, 31, 9) - (r0 - 0.25)) < 1e-9);
        check("full cut wording", RateOdds.describe(r0, r0 - 0.25)
                .equals("A quarter-point cut is fully priced in."));
        double sixty = 100 - (9 * r0 + 22 * (r0 - 0.15)) / 31;
        String s60 = RateOdds.describe(r0, RateOdds.after(r0, sixty, 31, 9));
        System.out.println("      " + s60);
        check("60% cut wording", s60.equals(
                "Traders put about 60% odds on a quarter-point cut and 40% on no change."));
        check("hold wording", RateOdds.describe(r0, r0 - 0.005).startsWith("Traders see almost no"));
        check("cut plus some half-point", RateOdds.describe(r0, r0 - 0.35)
                .equals("A quarter-point cut is fully priced in, with about 40% odds of a "
                        + "half-point cut."));
        check("hike wording", RateOdds.describe(r0, r0 + 0.10).contains("40% odds on a quarter-point hike"));
        check("nonsense gap is refused", RateOdds.describe(r0, r0 - 2) == null);
        check("next Fed after Monday is Dec 9", Econ.nextOf(Econ.FED, now).day == 20261209);
        check("next Fed after the Dec 9 decision is Jan 27",
                Econ.nextOf(Econ.FED, at(2026, 12, 9, 13, 1).getTimeInMillis()).day == 20270127);
        check("February 2027 has no meeting, January does",
                !Econ.hasFed(2027, 2) && Econ.hasFed(2027, 1));

        System.out.println(fails == 0 ? "\nALL PASSED" : "\n" + fails + " FAILED");
        if (fails > 0) System.exit(1);
    }
}
