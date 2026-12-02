package app.easywake;

/** The Stopwatch screen's timing rules. */
public class TWatch {
    static int bad;

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
        if (!ok) bad++;
    }

    public static void main(String[] a) {
        long t = 1_800_000_000_000L;
        check("format", Watches.fmt(7450, true).equals("0:07.45") && Watches.fmt(727450, true).equals("12:07.45")
                && Watches.fmt(4327000, true).equals("1:12:07") && Watches.fmt(65000, false).equals("1:05"));
        check("countdown text rounds up", Watches.left(1).equals("0:01") && Watches.left(60000).equals("1:00")
                && Watches.left(59001).equals("1:00") && Watches.left(0).equals("0:00"));

        Watches.Watch w = new Watches.Watch();
        w.start(t);
        w.lap(t + 10000);
        w.lap(t + 14000);
        w.pause(t + 20000);
        w.lap(t + 99999);
        check("stopwatch pauses and banks time", w.elapsed(t + 50000) == 20000 && !w.running());
        w.start(t + 60000);
        check("and carries on", w.elapsed(t + 61000) == 21000);
        check("laps: 10 s, 4 s, 6 s", w.lapTime(0) == 10000 && w.lapTime(1) == 4000 && w.lapTime(2) == 6000);
        check("best and worst lap", w.extreme(true) == 1 && w.extreme(false) == 0);
        w.name = "Leg | one, two";
        Watches.Watch r = Watches.Watch.load(w.save());
        check("stopwatch saves and loads", r.elapsed(t + 61000) == 21000 && r.laps.size() == 3
                && r.name.equals("Leg   one  two") && r.running());
        check("rubbish loads as a fresh watch", Watches.Watch.load("x|y").elapsed(t) == 0);

        Watches.Countdown c = new Watches.Countdown("Eggs", 90000);
        check("countdown not running has no end time", c.endsAt(t) == 0);
        c.toggle(t);
        check("countdown end time", c.endsAt(t + 30000) == t + 90000 && c.left(t + 30000) == 60000);
        c.toggle(t + 30000);
        c.toggle(t + 100000);
        check("pausing moves the end", c.endsAt(t + 100000) == t + 160000);
        check("done at the end, not before", !c.done(t + 159999) && c.done(t + 160000) && c.endsAt(t + 160000) == 0);
        Watches.Countdown c2 = Watches.Countdown.load(c.save(), 1);
        check("countdown saves and loads", c2.total == 90000 && c2.w.name.equals("Eggs") && c2.left(t + 110000) == 50000);

        Watches.Seq q = Watches.intervals(20, 10, 8);
        check("tabata lasts 5 s + 8 x 30 s", q.total() == 245000);
        long[] at = q.at(0);
        check("starts with get ready", q.label[(int) at[0]].equals("Get ready") && at[2] == 5000);
        at = q.at(5000);
        check("then work, round 1", q.label[(int) at[0]].equals("Work") && at[1] == 1 && at[2] == 20000);
        at = q.at(5000 + 25000);
        check("then rest", q.label[(int) at[0]].equals("Rest") && at[2] == 5000);
        at = q.at(5000 + 7 * 30000 + 1000);
        check("round 8", at[1] == 8 && q.label[(int) at[0]].equals("Work"));
        check("finishes", !q.done(244999) && q.done(245000));
        check("next change from mid-work", q.nextChange(6000) == 25000);
        Watches.Seq e = Watches.intervals(60, 0, 10);
        check("no rest means no rest phase", e.label.length == 2 && e.total() == 605000);

        Watches.Seq p = Watches.pomodoro(25, 5, 15);
        check("focus cycle is 130 minutes and never ends", p.cycleMs() == 130 * 60000L && p.total() == -1);
        at = p.at(25 * 60000L);
        check("break after 25", p.label[(int) at[0]].equals("Break") && at[3] == 5 * 60000L);
        at = p.at((25 * 4 + 5 * 3) * 60000L);
        check("long break after the fourth", p.label[(int) at[0]].equals("Long break"));
        at = p.at(130 * 60000L + 1);
        check("then round 2", p.label[(int) at[0]].equals("Focus") && at[1] == 2);

        Watches.Seq b = Watches.breathe(4, 7, 8, 0);
        check("4-7-8 has three parts, 19 s", b.label.length == 3 && b.cycleMs() == 19000);

        Watches.Chess ch = new Watches.Chess(60000, 2000);
        check("game clock idle before the first press", ch.left(0, t + 5000) == 60000 && !ch.started());
        ch.tap(1, t);
        check("first press starts the other side", ch.active == 0);
        check("wrong side pressing does nothing", !ch.tap(1, t + 1000));
        ch.tap(0, t + 10000);
        check("mover's clock stops with the bonus added", ch.left(0, t + 30000) == 52000 && ch.active == 1);
        ch.pause(t + 15000);
        check("pause freezes both", ch.left(1, t + 90000) == 55000 && ch.active == -1);
        ch.resume(t + 100000);
        check("resume gives it back to the same side", ch.active == 1 && ch.left(1, t + 101000) == 54000);
        check("flag falls", ch.flagged(t + 100000 + 54999) == -1 && ch.flagged(t + 100000 + 55000) == 1);
        check("no moves after the flag", !ch.tap(1, t + 200000));
        Watches.Chess ch2 = Watches.Chess.load(ch.save());
        check("game clock saves and loads", ch2.left(1, t + 101000) == 54000 && ch2.moves[0] == 1 && ch2.bonus == 2000);

        Watches.All all = Watches.All.load(null);
        check("fresh set starts with two multi watches", all.multi.size() == 2);
        all.mode = Watches.KITCHEN;
        all.timer = new Watches.Countdown("", 600000);
        all.timer.toggle(t);
        all.kitchen.add(new Watches.Countdown("Broccoli steam", 240000));
        all.kitchen.get(0).toggle(t + 1000);
        all.kitchen.add(new Watches.Countdown("Rice", 1080000));
        all.intSet = -1;
        all.intCustom = new int[]{45, 15, 12};
        all.multi.get(1).start(t);
        String[] text = new String[2];
        long[] next = all.nextAlert(t + 2000, text);
        check("next alert is the broccoli", next != null && next[0] == t + 241000 && text[0].equals("Broccoli steam is done"));
        Watches.All back = Watches.All.load(all.save());
        check("everything saves and loads", back.mode == Watches.KITCHEN && back.kitchen.size() == 2
                && back.kitchen.get(1).w.name.equals("Rice") && back.timer.left(t + 60000) == 540000
                && back.intervals().total() == 5000 + 12 * 60000L && back.multi.get(1).running()
                && back.save().equals(all.save()));
        next = back.nextAlert(t + 300000, text);
        check("after the broccoli, the timer", next != null && next[0] == t + 600000 && text[0].equals("Timer finished"));
        back.pomoWatch.start(t);
        next = back.nextAlert(t + 700000, text);
        check("then the focus break", next != null && next[0] == t + 25 * 60000L && text[0].equals("Break time"));
        check("focus goes quiet after four hours", back.nextAlert(t + 5 * 3600000L, text) == null);
        check("presets line up", Watches.KITCHEN_NAMES.length == Watches.KITCHEN_SECS.length
                && Watches.INT_NAMES.length == Watches.INT_SETS.length && Watches.MODE_NAMES.length == Watches.MODES);
        System.out.println(bad == 0 ? "ALL PASSED" : bad + " FAILED");
        if (bad > 0) System.exit(1);
    }
}
