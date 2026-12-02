package app.easywake;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Everything the Stopwatch screen times, with no Android in it: a stopwatch with laps, a
 * countdown, a sequence of timed phases (intervals, focus sessions, breathing), a two-sided
 * game clock, and the whole set saved to and read from text. Times are wall-clock
 * milliseconds handed in by the caller, so a running watch keeps running while the app is shut.
 */
final class Watches {
    private Watches() {}

    /** 0:07.45, 12:07.45, 1:12:07. Hundredths are dropped once there are hours. */
    static String fmt(long ms, boolean hundredths) {
        if (ms < 0) ms = 0;
        long h = ms / 3600000, m = ms / 60000 % 60, s = ms / 1000 % 60, c = ms / 10 % 100;
        if (h > 0) return String.format(Locale.US, "%d:%02d:%02d", h, m, s);
        if (hundredths) return String.format(Locale.US, "%d:%02d.%02d", m, s, c);
        return String.format(Locale.US, "%d:%02d", m, s);
    }

    /** For a countdown: rounds up, so 0:01 shows until the very end. */
    static String left(long ms) {
        return fmt(ms <= 0 ? 0 : (ms + 999) / 1000 * 1000, false);
    }

    static String clean(String name) {
        if (name == null) return "";
        String s = name.replaceAll("[|,;\\n\\r]", " ").trim();
        return s.length() > 24 ? s.substring(0, 24) : s;
    }

    // ================================================================== stopwatch

    static final class Watch {
        String name = "";
        /** Time banked before the current run. */
        long acc;
        /** When the current run began, or 0 if stopped. */
        long started;
        /** Total time at each lap press. */
        final List<Long> laps = new ArrayList<>();

        boolean running() {
            return started > 0;
        }

        long elapsed(long now) {
            return acc + (started > 0 ? Math.max(0, now - started) : 0);
        }

        void start(long now) {
            if (started == 0) started = now;
        }

        void pause(long now) {
            acc = elapsed(now);
            started = 0;
        }

        void toggle(long now) {
            if (running()) pause(now);
            else start(now);
        }

        void reset() {
            acc = 0;
            started = 0;
            laps.clear();
        }

        void lap(long now) {
            if (laps.size() < 99) laps.add(elapsed(now));
        }

        /** How long lap i took (0 is the first). */
        long lapTime(int i) {
            return laps.get(i) - (i == 0 ? 0 : laps.get(i - 1));
        }

        /** Index of the quickest (best true) or slowest lap, or -1 with fewer than two. */
        int extreme(boolean best) {
            if (laps.size() < 2) return -1;
            int at = 0;
            for (int i = 1; i < laps.size(); i++) {
                if (best ? lapTime(i) < lapTime(at) : lapTime(i) > lapTime(at)) at = i;
            }
            return at;
        }

        String save() {
            StringBuilder sb = new StringBuilder();
            sb.append(clean(name)).append('|').append(acc).append('|').append(started).append('|');
            for (int i = 0; i < laps.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(laps.get(i));
            }
            return sb.toString();
        }

        static Watch load(String s) {
            Watch w = new Watch();
            if (s == null) return w;
            try {
                String[] p = s.split("\\|", -1);
                w.name = p[0];
                w.acc = Long.parseLong(p[1]);
                w.started = Long.parseLong(p[2]);
                if (p.length > 3 && !p[3].isEmpty()) {
                    for (String l : p[3].split(",")) w.laps.add(Long.parseLong(l));
                }
            } catch (RuntimeException e) {
                return new Watch();
            }
            return w;
        }
    }

    // ================================================================== countdown

    static final class Countdown {
        long total;
        final Watch w = new Watch();
        /** The end has been announced. */
        boolean rang;

        Countdown(String name, long total) {
            w.name = clean(name);
            this.total = total;
        }

        long left(long now) {
            return Math.max(0, total - w.elapsed(now));
        }

        boolean done(long now) {
            return total > 0 && left(now) == 0;
        }

        /** When it will finish if left alone, or 0 if it is not running or already over. */
        long endsAt(long now) {
            return w.running() && !done(now) ? now + left(now) : 0;
        }

        void toggle(long now) {
            if (done(now)) return;
            w.toggle(now);
        }

        void reset() {
            w.reset();
            rang = false;
        }

        String save() {
            return total + ";" + (rang ? 1 : 0) + ";" + w.save();
        }

        static Countdown load(String s, long fallback) {
            try {
                String[] p = s.split(";", 3);
                Countdown c = new Countdown("", Long.parseLong(p[0]));
                c.rang = "1".equals(p[1]);
                Watch w = Watch.load(p[2]);
                c.w.name = w.name;
                c.w.acc = w.acc;
                c.w.started = w.started;
                return c;
            } catch (RuntimeException e) {
                return new Countdown("", fallback);
            }
        }
    }

    // ================================================================== phases in a row

    /** A run of named phases: some once at the start, then a cycle repeated. */
    static final class Seq {
        final String[] label;
        final long[] ms;
        final int[] color;
        /** How many of the phases at the front are only done once. */
        final int lead;
        /** Times round the cycle; 0 goes on for ever. */
        final int loops;

        Seq(String[] label, long[] ms, int[] color, int lead, int loops) {
            this.label = label;
            this.ms = ms;
            this.color = color;
            this.lead = lead;
            this.loops = loops;
        }

        long leadMs() {
            long t = 0;
            for (int i = 0; i < lead; i++) t += ms[i];
            return t;
        }

        long cycleMs() {
            long t = 0;
            for (int i = lead; i < ms.length; i++) t += ms[i];
            return t;
        }

        /** The whole thing, or -1 if it never ends. */
        long total() {
            return loops == 0 ? -1 : leadMs() + cycleMs() * loops;
        }

        boolean done(long elapsed) {
            return loops > 0 && elapsed >= total();
        }

        /** Where you are: phase index, round (from 1), ms left in the phase, ms the phase lasts. */
        long[] at(long elapsed) {
            if (elapsed < 0) elapsed = 0;
            long t = elapsed;
            for (int i = 0; i < lead; i++) {
                if (t < ms[i]) return new long[]{i, 0, ms[i] - t, ms[i]};
                t -= ms[i];
            }
            long cyc = cycleMs();
            if (cyc <= 0) return new long[]{Math.max(0, ms.length - 1), 1, 0, 1};
            long round = t / cyc;
            if (loops > 0 && round >= loops) {
                return new long[]{ms.length - 1, loops, 0, ms[ms.length - 1]};
            }
            t -= round * cyc;
            for (int i = lead; i < ms.length; i++) {
                if (t < ms[i]) return new long[]{i, round + 1, ms[i] - t, ms[i]};
                t -= ms[i];
            }
            return new long[]{ms.length - 1, round + 1, 0, ms[ms.length - 1]};
        }

        /** When the phase you are in ends, counted from the start. */
        long nextChange(long elapsed) {
            return elapsed + at(elapsed)[2];
        }
    }

    static final int C_WORK = 0xFFFF6B4A, C_REST = 0xFF4AC6A8, C_READY = 0xFFE6B869,
            C_FOCUS = 0xFFE8574E, C_BREAK = 0xFF58B4E8, C_LONG = 0xFF8A7CF0,
            C_IN = 0xFF58B4E8, C_HOLD = 0xFFE6B869, C_OUT = 0xFF4AC6A8;

    /** Get ready, then work and rest for so many rounds. Seconds. */
    static Seq intervals(int work, int rest, int rounds) {
        if (rest <= 0) {
            return new Seq(new String[]{"Get ready", "Work"}, new long[]{5000, work * 1000L},
                    new int[]{C_READY, C_WORK}, 1, rounds);
        }
        return new Seq(new String[]{"Get ready", "Work", "Rest"},
                new long[]{5000, work * 1000L, rest * 1000L},
                new int[]{C_READY, C_WORK, C_REST}, 1, rounds);
    }

    /** Four focus sessions with short breaks, the fourth break long, round and round. Minutes. */
    static Seq pomodoro(int focus, int brk, int longBrk) {
        String[] l = new String[8];
        long[] m = new long[8];
        int[] c = new int[8];
        for (int i = 0; i < 4; i++) {
            l[i * 2] = "Focus";
            m[i * 2] = focus * 60000L;
            c[i * 2] = C_FOCUS;
            l[i * 2 + 1] = i == 3 ? "Long break" : "Break";
            m[i * 2 + 1] = (i == 3 ? longBrk : brk) * 60000L;
            c[i * 2 + 1] = i == 3 ? C_LONG : C_BREAK;
        }
        return new Seq(l, m, c, 0, 0);
    }

    /** Breathing: in, hold, out, hold, in seconds; a zero skips that part. */
    static Seq breathe(int in, int hold1, int out, int hold2) {
        List<String> l = new ArrayList<>();
        List<Long> m = new ArrayList<>();
        List<Integer> c = new ArrayList<>();
        int[] secs = {in, hold1, out, hold2};
        String[] names = {"Breathe in", "Hold", "Breathe out", "Hold"};
        int[] cols = {C_IN, C_HOLD, C_OUT, C_HOLD};
        for (int i = 0; i < 4; i++) {
            if (secs[i] <= 0) continue;
            l.add(names[i]);
            m.add(secs[i] * 1000L);
            c.add(cols[i]);
        }
        long[] ms = new long[m.size()];
        int[] col = new int[m.size()];
        for (int i = 0; i < ms.length; i++) {
            ms[i] = m.get(i);
            col[i] = c.get(i);
        }
        return new Seq(l.toArray(new String[0]), ms, col, 0, 0);
    }

    // ================================================================== game clock

    /** Two countdowns; only the side to move runs. */
    static final class Chess {
        final long[] left = new long[2];
        /** Added to your clock each time you finish a move. */
        long bonus;
        /** Whose clock is running: 0, 1, or -1 for nobody. */
        int active = -1;
        long since;
        /** Who it was when paused, so Resume knows. */
        int paused = -1;
        final int[] moves = new int[2];
        /** What each side started with, for starting again. */
        long each;

        Chess(long each, long bonus) {
            left[0] = left[1] = each;
            this.each = each;
            this.bonus = bonus;
        }

        long left(int side, long now) {
            return Math.max(0, left[side] - (active == side ? Math.max(0, now - since) : 0));
        }

        /** The side that has run out, or -1. */
        int flagged(long now) {
            for (int s = 0; s < 2; s++) {
                if (left(s, now) == 0) return s;
            }
            return -1;
        }

        boolean started() {
            return active >= 0 || paused >= 0 || moves[0] + moves[1] > 0;
        }

        /** A player presses their own half: it stops their clock and starts the other. */
        boolean tap(int side, long now) {
            if (flagged(now) >= 0) return false;
            if (active == -1 && paused == -1) {
                // First press: the presser's opponent goes first.
                active = 1 - side;
                since = now;
                return true;
            }
            if (active != side) return false;
            left[side] = left(side, now) + bonus;
            moves[side]++;
            active = 1 - side;
            since = now;
            return true;
        }

        void pause(long now) {
            if (active < 0) return;
            left[active] = left(active, now);
            paused = active;
            active = -1;
        }

        void resume(long now) {
            if (paused < 0) return;
            active = paused;
            paused = -1;
            since = now;
        }

        String save() {
            return left[0] + "," + left[1] + "," + bonus + "," + active + "," + since + ","
                    + paused + "," + moves[0] + "," + moves[1] + "," + each;
        }

        static Chess load(String s) {
            try {
                String[] p = s.split(",");
                Chess c = new Chess(Long.parseLong(p[0]), Long.parseLong(p[2]));
                c.left[1] = Long.parseLong(p[1]);
                c.active = Integer.parseInt(p[3]);
                c.since = Long.parseLong(p[4]);
                c.paused = Integer.parseInt(p[5]);
                c.moves[0] = Integer.parseInt(p[6]);
                c.moves[1] = Integer.parseInt(p[7]);
                c.each = p.length > 8 ? Long.parseLong(p[8]) : c.each;
                return c;
            } catch (RuntimeException e) {
                return new Chess(5 * 60000L, 0);
            }
        }
    }

    // ================================================================== the whole set

    static final int STOPWATCH = 0, TIMER = 1, INTERVALS = 2, POMODORO = 3, CHESS = 4, MULTI = 5,
            KITCHEN = 6, BREATHE = 7, MODES = 8;
    static final String[] MODE_NAMES = {"Stopwatch", "Timer", "Intervals", "Focus", "Game clock",
            "Multi", "Kitchen", "Breathe"};

    /** Interval presets: name, work, rest, rounds. */
    static final String[] INT_NAMES = {"Tabata", "HIIT 40 / 20", "30 / 30", "Every minute",
            "Boxing rounds"};
    static final int[][] INT_SETS = {{20, 10, 8}, {40, 20, 10}, {30, 30, 10}, {60, 0, 10},
            {180, 60, 6}};
    /** Focus presets: focus, break, long break, in minutes. */
    static final String[] POMO_NAMES = {"Classic 25 / 5", "Deep work 50 / 10", "Short 15 / 3"};
    static final int[][] POMO_SETS = {{25, 5, 15}, {50, 10, 30}, {15, 3, 10}};
    static final String[] BREATH_NAMES = {"Box 4-4-4-4", "Relax 4-7-8", "Even 5-5", "Calm 4-6"};
    static final int[][] BREATH_SETS = {{4, 4, 4, 4}, {4, 7, 8, 0}, {5, 0, 5, 0}, {4, 0, 6, 0}};
    /** Kitchen presets, seconds. The vegetable times match the steaming recipes. */
    static final String[] KITCHEN_NAMES = {"Broccoli steam", "Cauliflower steam", "Kale steam",
            "Cabbage steam", "Brussels sprouts", "Bok choy", "Green beans", "Asparagus",
            "Carrots", "Spinach", "Sweet potato", "Chop and rest", "Garlic rest",
            "Soft-boiled egg", "Hard-boiled egg", "Pasta", "Rice", "Steak rest", "Tea"};
    static final int[] KITCHEN_SECS = {240, 300, 180, 240, 330, 150, 300, 210, 450, 90, 780, 2400,
            600, 390, 660, 600, 1080, 300, 180};
    static final int[] TIMER_PRESETS = {60, 180, 300, 600, 900, 1800, 3600};
    static final int[] CHESS_MIN = {1, 3, 5, 10, 15, 30};
    static final int MAX_LIST = 8;

    static final class All {
        int mode;
        Watch classic = new Watch();
        Countdown timer = new Countdown("", 300000);
        int intSet;
        int[] intCustom = {30, 15, 8};
        Watch intWatch = new Watch();
        int pomoSet;
        Watch pomoWatch = new Watch();
        int breathSet;
        Watch breathWatch = new Watch();
        Chess chess = new Chess(5 * 60000L, 0);
        final List<Watch> multi = new ArrayList<>();
        final List<Countdown> kitchen = new ArrayList<>();

        int[] intervalSet() {
            return intSet >= 0 && intSet < INT_SETS.length ? INT_SETS[intSet] : intCustom;
        }

        Seq intervals() {
            int[] s = intervalSet();
            return Watches.intervals(s[0], s[1], s[2]);
        }

        Seq pomodoro() {
            int[] s = POMO_SETS[Math.max(0, Math.min(POMO_SETS.length - 1, pomoSet))];
            return Watches.pomodoro(s[0], s[1], s[2]);
        }

        Seq breathing() {
            int[] s = BREATH_SETS[Math.max(0, Math.min(BREATH_SETS.length - 1, breathSet))];
            return Watches.breathe(s[0], s[1], s[2], s[3]);
        }

        /** One line per thing; newlines never appear inside a line. */
        String save() {
            StringBuilder sb = new StringBuilder();
            sb.append("mode=").append(mode).append('\n');
            sb.append("classic=").append(classic.save()).append('\n');
            sb.append("timer=").append(timer.save()).append('\n');
            sb.append("int=").append(intSet).append(';').append(intCustom[0]).append(';')
                    .append(intCustom[1]).append(';').append(intCustom[2]).append(';')
                    .append(intWatch.save()).append('\n');
            sb.append("pomo=").append(pomoSet).append(';').append(pomoWatch.save()).append('\n');
            sb.append("breath=").append(breathSet).append(';').append(breathWatch.save())
                    .append('\n');
            sb.append("chess=").append(chess.save()).append('\n');
            for (Watch w : multi) sb.append("multi=").append(w.save()).append('\n');
            for (Countdown c : kitchen) sb.append("kitchen=").append(c.save()).append('\n');
            return sb.toString();
        }

        static All load(String s) {
            All a = new All();
            if (s == null || s.isEmpty()) {
                a.multi.add(named("Watch 1"));
                a.multi.add(named("Watch 2"));
                return a;
            }
            for (String line : s.split("\n")) {
                int eq = line.indexOf('=');
                if (eq < 0) continue;
                String k = line.substring(0, eq), v = line.substring(eq + 1);
                try {
                    switch (k) {
                        case "mode":
                            a.mode = Math.max(0, Math.min(MODES - 1, Integer.parseInt(v)));
                            break;
                        case "classic":
                            a.classic = Watch.load(v);
                            break;
                        case "timer":
                            a.timer = Countdown.load(v, 300000);
                            break;
                        case "int": {
                            String[] p = v.split(";", 5);
                            a.intSet = Integer.parseInt(p[0]);
                            for (int i = 0; i < 3; i++) {
                                a.intCustom[i] = Math.max(i == 1 ? 0 : 1, Integer.parseInt(p[1 + i]));
                            }
                            a.intWatch = Watch.load(p[4]);
                            break;
                        }
                        case "pomo": {
                            String[] p = v.split(";", 2);
                            a.pomoSet = Integer.parseInt(p[0]);
                            a.pomoWatch = Watch.load(p[1]);
                            break;
                        }
                        case "breath": {
                            String[] p = v.split(";", 2);
                            a.breathSet = Integer.parseInt(p[0]);
                            a.breathWatch = Watch.load(p[1]);
                            break;
                        }
                        case "chess":
                            a.chess = Chess.load(v);
                            break;
                        case "multi":
                            if (a.multi.size() < MAX_LIST) a.multi.add(Watch.load(v));
                            break;
                        case "kitchen":
                            if (a.kitchen.size() < MAX_LIST) a.kitchen.add(Countdown.load(v, 60000));
                            break;
                        default:
                            break;
                    }
                } catch (RuntimeException e) {
                    // One bad line loses that one thing, not the rest.
                }
            }
            return a;
        }

        /**
         * The next thing worth a notification while the screen is shut: a countdown ending or
         * a focus phase changing. Returns {when} and fills text[0], text[1]; null if nothing.
         */
        long[] nextAlert(long now, String[] text) {
            long best = Long.MAX_VALUE;
            String title = null, body = null;
            long t = timer.endsAt(now);
            if (t > 0 && t < best) {
                best = t;
                title = "Timer finished";
                body = fmt(timer.total, false) + " is up.";
            }
            for (Countdown c : kitchen) {
                t = c.endsAt(now);
                if (t > 0 && t < best) {
                    best = t;
                    title = (c.w.name.isEmpty() ? "Kitchen timer" : c.w.name) + " is done";
                    body = fmt(c.total, false) + " is up.";
                }
            }
            // Focus sessions keep announcing themselves for four hours, then go quiet.
            if (pomoWatch.running()) {
                Seq q = pomodoro();
                long el = pomoWatch.elapsed(now);
                long change = q.nextChange(el);
                if (change < 4 * 3600000L) {
                    t = now + (change - el);
                    if (t < best) {
                        best = t;
                        long[] next = q.at(change);
                        title = q.label[(int) next[0]] + " time";
                        body = fmt(next[3], false) + ", starting now.";
                    }
                }
            }
            if (title == null) return null;
            text[0] = title;
            text[1] = body;
            return new long[]{best};
        }
    }

    static Watch named(String name) {
        Watch w = new Watch();
        w.name = clean(name);
        return w;
    }
}
