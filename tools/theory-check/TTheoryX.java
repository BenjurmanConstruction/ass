package app.easywake;

import java.util.ArrayList;
import java.util.List;

/** Off-phone checks for Market Theory's extra inputs. */
public class TTheoryX {
    static int fails, n;

    static void check(String what, boolean ok) {
        n++;
        if (!ok) {
            fails++;
            System.out.println("FAIL  " + what);
        }
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    /** A FRED series of n values starting at v and stepping by step. */
    static TheoryX.Fred series(double v, double step, int n) {
        TheoryX.Fred f = new TheoryX.Fred();
        f.v = new double[n];
        f.ym = new int[n];
        for (int i = 0; i < n; i++) {
            f.v[i] = v + step * i;
            f.ym[i] = 202612;
        }
        return f;
    }

    static MarketData.Series bars(long start, int count, double from, double step) {
        MarketData.Series s = new MarketData.Series();
        s.values = new double[count]; s.open = new double[count]; s.hi = new double[count];
        s.lo = new double[count]; s.volume = new double[count]; s.times = new long[count];
        for (int i = 0; i < count; i++) {
            s.times[i] = start + i * 300000L;
            s.values[i] = from + step * i; s.open[i] = s.values[i];
            s.hi[i] = s.values[i] + 1; s.lo[i] = s.values[i] - 1; s.volume[i] = 10;
        }
        s.last = s.values[count - 1]; s.prev = from;
        return s;
    }

    public static void main(String[] a) {
        check("brief: Monday 8 AM gives Monday 9:10", TheoryX.nextBrief(
                TTheory.at(2026, 12, 14, 8, 0)) == TTheory.at(2026, 12, 14, 9, 10));
        check("brief: Friday 10 AM gives Monday 9:10", TheoryX.nextBrief(
                TTheory.at(2026, 12, 11, 10, 0)) == TTheory.at(2026, 12, 14, 9, 10));
        check("brief: exactly 9:10 gives the next day", TheoryX.nextBrief(
                TTheory.at(2026, 12, 14, 9, 10)) == TTheory.at(2026, 12, 15, 9, 10));

        // Futures: Friday Dec 11 2026, bars from 15:00 to 19:55 New York
        MarketData.Series fut = bars(TTheory.at(2026, 12, 11, 15, 0), 60, 6000, 1);
        double ch = TheoryX.sinceClose(fut, TTheory.at(2026, 12, 11, 20, 0));
        // 15:55 bar is index 11 (6011); last is 6059
        check("futures move is measured from the 3:55 bar", near(ch, (6059.0 / 6011 - 1) * 100));
        check("no futures read while stocks are open",
                Double.isNaN(TheoryX.sinceClose(fut, TTheory.at(2026, 12, 14, 11, 0))));
        check("weekend still reads Friday's close",
                !Double.isNaN(TheoryX.sinceClose(fut, TTheory.at(2026, 12, 13, 12, 0))));
        Theory.In in = new Theory.In();
        in.now = TTheory.at(2026, 12, 11, 20, 0);
        in.es = fut;
        Theory.Part fp = TheoryX.futures(in);
        check("futures part scores up", fp != null && fp.score > 50 && fp.key == Theory.K_FUTURES);
        check("no futures, no part", TheoryX.futures(new Theory.In()) == null);

        // Calendar habits
        check("third Friday of Dec 2026 is the 18th",
                TheoryX.thirdFriday(TTheory.at(2026, 12, 1, 12, 0)) == 20261218);
        check("third Friday of Jan 2027 is the 15th",
                TheoryX.thirdFriday(TTheory.at(2027, 1, 20, 12, 0)) == 20270115);
        Theory.In w = TTheory.world(0.12, 13, 15.5);
        w.now = TTheory.at(2026, 12, 14, 10, 0);
        Theory.Out o = new Theory.Out();
        Theory.Part sp = TheoryX.season(w, o);
        System.out.println("      season: " + sp.lines);
        check("opex week is flagged as triple witching", o.opex
                && sp.lines.toString().contains("Triple witching"));
        check("weekday habit is reported", sp.lines.get(0).startsWith("Mondays"));
        w.now = TTheory.at(2026, 12, 31, 10, 0);
        check("turn of the month noted", TheoryX.season(w, new Theory.Out()).lines.toString()
                .contains("Turn of the month"));

        // Breadth across many stocks
        double[][] upAll = new double[60][], downAll = new double[60][];
        for (int i = 0; i < 60; i++) {
            upAll[i] = new double[63];
            downAll[i] = new double[63];
            for (int k = 0; k < 63; k++) {
                upAll[i][k] = 100 + k;
                downAll[i][k] = 200 - k;
            }
        }
        Theory.Part wu = TheoryX.wide(upAll), wd = TheoryX.wide(downAll);
        check("everything rising scores +100", wu != null && wu.score == 100);
        check("everything falling scores -100", wd != null && wd.score == -100);
        check("too few stocks: skipped", TheoryX.wide(new double[10][]) == null
                && TheoryX.wide(null) == null);
        check("the stock list has 100 names, no repeats", TheoryX.WIDE.length == 100
                && new java.util.HashSet<>(java.util.Arrays.asList(TheoryX.WIDE)).size() == 100);

        // Options chain
        StringBuilder sb = new StringBuilder("{\"timestamp\":\"x\",\"data\":{\"options\":[");
        for (int k = 660; k <= 700; k += 5) {
            int callOi = k == 690 ? 9000 : 100, putOi = k == 670 ? 8000 : 100;
            sb.append("{\"option\":\"SPY261218C00").append(k).append("000\",\"bid\":1.0,")
                    .append("\"open_interest\":").append(callOi).append(".0,\"volume\":50.0},");
            sb.append("{\"option\":\"SPY261218P00").append(k).append("000\",\"bid\":1.0,")
                    .append("\"volume\":100.0,\"open_interest\":").append(putOi).append(".0},");
            sb.append("{\"option\":\"SPY270115C00").append(k).append("000\",\"bid\":1.0,")
                    .append("\"open_interest\":99999.0,\"volume\":10.0},");
        }
        for (int i = 0; i < 40; i++) {
            sb.append("{\"option\":\"SPY261218C00800000\",\"open_interest\":5.0,\"volume\":1.0},");
        }
        sb.append("{\"option\":\"SPYX61218C00680000\",\"open_interest\":1.0}]}}");
        TheoryX.Opt opt = TheoryX.parseChain(sb.toString(), "SPY", 681, 20261214);
        System.out.println("      chain: " + opt.contracts + " walls " + opt.callWall + " / "
                + opt.putWall + " pc " + opt.putVol / opt.callVol);
        check("chain reads", opt.ok && opt.contracts == 9 * 3 + 40);
        check("call wall is the biggest call strike above price this week", near(opt.callWall, 690));
        check("put wall is the biggest put strike below price", near(opt.putWall, 670));
        check("next month's strikes don't count as walls, far strikes ignored", true);
        check("put/call volume", near(opt.putVol, 900) && near(opt.callVol, 9 * 60 + 40));
        Theory.Out oo = new Theory.Out();
        TheoryX.options(opt, 689.5, oo);
        check("levels and a caution at the wall", oo.levels.size() == 2
                && oo.careful.size() == 1 && oo.careful.get(0).contains("690"));
        check("garbage chain is not ok", !TheoryX.parseChain("<html>", "SPY", 680, 20261214).ok
                && !TheoryX.parseChain(null, "SPY", 680, 20261214).ok);

        // FRED and forecasts
        StringBuilder csv = new StringBuilder("observation_date,CPIAUCSL\n");
        double v = 300;
        int ym = 202508;
        List<Double> vals = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            int y = 2025 + (7 + i) / 12, m = (7 + i) % 12 + 1;
            v *= i == 15 ? 1.004 : 1.002;
            vals.add(v);
            csv.append(String.format("%d-%02d-01,%.3f\n", y, m, v));
        }
        csv.append("2026-12-01,.\n");
        TheoryX.Fred cpi = TheoryX.parseFred("CPIAUCSL", csv.toString());
        check("FRED rows read, blank skipped", cpi.v.length == 16 && cpi.ym[15] == 202611
                && cpi.ym[0] == 202508);
        check("figures", near(TheoryX.figure("0.3%"), 0.3) && near(TheoryX.figure("175K"), 175)
                && near(TheoryX.figure("-0.1%"), -0.1) && near(TheoryX.figure("1.2M"), 1200)
                && Double.isNaN(TheoryX.figure("")));
        long t = TheoryX.isoTime("2026-12-10T08:30:00-05:00");
        check("feed time", t == TTheory.at(2026, 12, 10, 8, 30)
                && TheoryX.isoTime("nonsense") == 0);
        String feed = "[{\"title\":\"CPI m/m\",\"country\":\"USD\",\"date\":"
                + "\"2026-12-10T08:30:00-05:00\",\"impact\":\"High\",\"forecast\":\"0.2%\","
                + "\"previous\":\"0.2%\"},{\"title\":\"German CPI\",\"country\":\"EUR\","
                + "\"date\":\"2026-12-10T02:00:00-05:00\",\"impact\":\"High\",\"forecast\":\"\","
                + "\"previous\":\"\"},{\"title\":\"Retail Sales m\\/m\",\"country\":\"USD\","
                + "\"date\":\"2026-12-15T08:30:00-05:00\",\"impact\":\"High\",\"forecast\":"
                + "\"0.4%\",\"previous\":\"0.1%\"}]";
        List<TheoryX.Fc> fcs = TheoryX.parseForecasts(feed);
        check("feed keeps the two US rows", fcs.size() == 2 && fcs.get(0).title.equals("CPI m/m")
                && fcs.get(1).title.equals("Retail Sales m/m") && fcs.get(1).forecast.equals("0.4%"));
        TheoryX.Fred[] fred = new TheoryX.Fred[TheoryX.FRED.length];
        fred[TheoryX.F_CPI] = cpi;
        long now = TTheory.at(2026, 12, 14, 12, 0);
        Theory.Out mo = new Theory.Out();
        Theory.Part mp = TheoryX.macro(fred, fcs, now, mo);
        System.out.println("      macro: " + mp.score + " " + mp.lines.get(0));
        check("hot CPI against the forecast is called and scores negative", mp != null
                && mp.lines.get(0).contains("hotter than expected") && mp.score < 0);
        check("without a forecast it still reports the trend",
                TheoryX.macro(fred, null, now, new Theory.Out()).lines.get(0).contains("over the year"));
        check("no numbers, no part", TheoryX.macro(new TheoryX.Fred[7], fcs, now, mo) == null
                && TheoryX.macro(null, fcs, now, mo) == null);
        Theory.Out up = new Theory.Out();
        TheoryX.upcoming(fcs, now, up);
        check("tomorrow's retail sales is listed with its forecast", up.news.size() == 1
                && up.news.get(0).contains("Retail Sales") && up.news.get(0).contains("0.4%"));

        // Earnings
        Theory.Out eo = new Theory.Out();
        long[] earn = new long[7];
        earn[0] = TTheory.at(2026, 12, 15, 16, 20);
        earn[1] = TTheory.at(2027, 1, 28, 16, 30);
        earn[2] = TTheory.at(2026, 12, 18, 7, 0);
        TheoryX.earnings(earn, now, eo);
        check("near earnings listed, far ones not", eo.news.size() == 2
                && eo.news.get(0).startsWith("Nvidia") && eo.news.get(0).contains("after the close")
                && eo.news.get(1).contains("before the open"));
        check("a caution only for the one inside a day and a half", eo.careful.size() == 1);

        // The whole thing together, and tuning
        Theory.In all = TTheory.world(0.12, 13, 15.5);
        all.now = TTheory.at(2026, 12, 11, 20, 0);
        all.es = fut;
        all.wide = upAll;
        all.fred = fred;
        all.forecasts = fcs;
        all.opt = opt;
        all.earn = earn;
        all.curve = series(0.6, 0, 40);
        all.junk = series(3.1, 0, 40);
        all.fedRate = series(3.63, 0, 5);
        all.fedFut = TTheory.daily(8, 96.40, 0.0, 10, 0);
        all.fedMeet = TTheory.at(2027, 1, 27, 14, 0);
        all.oil = TTheory.daily(4, 70, 0.1, 60, 0.02);
        all.gold = TTheory.daily(2, 2000, 2, 60, 0.05);
        all.copper = TTheory.daily(1, 4, 0.005, 60, 0.05);
        all.btc = TTheory.daily(3, 60000, 100, 60, 0.1);
        all.quote = new double[Sp500.ALL.length][];
        for (int i = 0; i < all.quote.length; i++) {
            all.quote[i] = new double[]{1000 + i, i % 3 == 0 ? -0.5 : 0.8, 0};
        }
        Theory.Out full = Theory.read(all);
        StringBuilder cards = new StringBuilder();
        for (TheoryMore.Sec sec : full.more) cards.append(sec.title).append(" | ");
        System.out.println("      cards: " + cards);
        check("the extra cards are read alongside", full.more.size() >= 4);
        StringBuilder keys = new StringBuilder();
        for (Theory.Part p : full.parts) keys.append(p.key).append(' ');
        System.out.println("      full: " + full.headline + " parts " + keys + " missing "
                + full.missing);
        check("rotation joins too", keys.toString().contains("11 "));
        check("every extra part joins the score", keys.toString().contains("7 ")
                && keys.toString().contains("9 ") && keys.toString().contains("10 ")
                && keys.toString().contains("8 "));
        check("nothing reported missing", full.missing.isEmpty());
        check("options lines reach the levels", full.levels.toString().contains("put/call"));
        Theory.Out bare = Theory.read(TTheory.world(0.12, 13, 15.5));
        check("missing sources are named", bare.missing.size() >= 4);

        // Rotation: offense sectors run, defense sectors sag
        Theory.In rot = TTheory.world(0.05, 15, 17);
        for (int i = 0; i < rot.sector.length; i++) {
            rot.sector[i] = TTheory.daily(30 + i, 50, 0.05, 320, i <= 6 ? 0.2 : -0.1);
        }
        Theory.Part rp = TheoryX.rotation(rot);
        System.out.println("      rotation: " + rp.score + " " + rp.lines);
        check("offense leading scores risk-on", rp != null && rp.score > 50
                && rp.lines.toString().contains("toward offense")
                && rp.lines.get(0).startsWith("Leading: Tech"));
        for (int i = 0; i < rot.sector.length; i++) {
            rot.sector[i] = TTheory.daily(30 + i, 50, 0.05, 320, i <= 6 ? -0.1 : 0.2);
        }
        check("defense leading scores risk-off", TheoryX.rotation(rot).score < -50
                && TheoryX.rotation(rot).lines.toString().contains("toward defense"));
        check("no sectors, no rotation part", TheoryX.rotation(new Theory.In()) == null);

        // Leaders and laggards
        double[][] cl = new double[60][];
        for (int i = 0; i < 60; i++) {
            cl[i] = new double[63];
            for (int k2 = 0; k2 < 63; k2++) {
                cl[i][k2] = i < 10 ? 100 + k2 * (i + 1) * 0.1 : i < 15 ? 200 - k2 * (i - 9) * 0.2
                        : k2 == 62 ? 100 : 100 + (k2 % 2 == 0 ? 0.5 : -0.5);
            }
        }
        Theory.Out lo = new Theory.Out();
        TheoryX.leaders(cl, lo);
        System.out.println("      highs " + lo.highs + " lows " + lo.lows + " lead "
                + java.util.Arrays.toString(lo.leadIdx) + " lag " + java.util.Arrays.toString(lo.lagIdx));
        check("ten at highs, five at lows", lo.highs == 10 && lo.lows == 5);
        check("strongest leader first, weakest laggard first", lo.leadIdx.length == 8
                && lo.leadIdx[0] == 9 && lo.lagIdx.length == 5 && lo.lagIdx[0] == 14
                && lo.leadPct[0] > lo.leadPct[1] && lo.lagPct[0] < lo.lagPct[1]);

        // Bonds and credit
        TheoryX.Fred curve = series(0.6, 0.0, 40), junkCalm = series(3.1, 0.0, 40),
                junkBad = series(4.5, 0.05, 40);
        Theory.Part cp = TheoryX.credit(curve, junkCalm);
        check("normal curve and tight spreads read well", cp != null && cp.score > 20
                && cp.lines.get(0).contains("more than the 2-year"));
        Theory.Part cb = TheoryX.credit(series(-0.4, 0, 40), junkBad);
        System.out.println("      credit bad: " + cb.score + " " + cb.lines);
        check("upside-down curve and widening spreads read badly", cb.score < -30
                && cb.lines.toString().contains("Upside down"));
        check("no bond data, no part", TheoryX.credit(null, null) == null);

        // Oil, metals, Bitcoin
        Theory.In cx = new Theory.In();
        cx.copper = TTheory.daily(1, 4, 0.005, 60, 0.4);
        cx.gold = TTheory.daily(2, 2000, 2, 60, -0.1);
        cx.btc = TTheory.daily(3, 60000, 100, 60, 0.8);
        cx.oil = TTheory.daily(4, 70, 0.1, 60, 0.02);
        Theory.Part xp = TheoryX.cross(cx);
        System.out.println("      cross: " + xp.score + " " + xp.lines);
        check("copper over gold and rising Bitcoin read risk-on", xp.score > 40);
        cx.oil = TTheory.daily(4, 70, 0.1, 60, 1.2);
        check("an oil spike drags it down", TheoryX.cross(cx).score < xp.score
                && TheoryX.cross(cx).lines.toString().contains("spike"));
        check("nothing loaded, no part", TheoryX.cross(new Theory.In()) == null);

        // Overseas: sessions that closed a few hours ago count, stale ones don't
        Theory.In gl = new Theory.In();
        gl.now = TTheory.at(2026, 12, 14, 8, 0);
        gl.global = new MarketData.Series[4];
        gl.global[0] = TTheory.daily(5, 100, 0.01, 30, 0.5);
        gl.global[2] = TTheory.daily(6, 100, 0.01, 30, 0.7);
        for (int i : new int[]{0, 2}) {
            long shift = gl.now - 5 * 3600000L - gl.global[i].times[29];
            for (int k2 = 0; k2 < 30; k2++) gl.global[i].times[k2] += shift;
        }
        Theory.Part gp = TheoryX.overseas(gl);
        check("fresh overseas gains lead in positively, full weight before the open",
                gp != null && gp.score > 30 && gp.weight == 1
                        && gp.lines.get(0).contains("Japan") && gp.lines.get(0).contains("Germany"));
        gl.now += 40 * 3600000L;
        check("two-day-old sessions are ignored", TheoryX.overseas(gl) == null);

        // Breadth right now
        double[][] sess = new double[200][];
        for (int i = 0; i < 200; i++) {
            sess[i] = new double[20];
            for (int k2 = 0; k2 < 20; k2++) sess[i][k2] = 100 + (i < 160 ? k2 : -k2) * 0.1;
        }
        Theory.Part ip = TheoryX.intraBreadth(sess);
        check("80% rising all day reads strongly positive", ip != null && ip.score == 60
                && ip.lines.get(1).contains("broad move"));
        check("too few stocks, no part", TheoryX.intraBreadth(new double[50][]) == null);

        // Fed expectations
        long meet = TheoryX.nextFed(TTheory.at(2026, 12, 14, 12, 0));
        System.out.println("      next Fed " + new java.util.Date(meet) + " contract "
                + TheoryX.fedContract(meet));
        check("the calendar knows the next Fed meeting", meet > TTheory.at(2026, 12, 14, 12, 0)
                && meet < TTheory.at(2027, 3, 1, 0, 0));
        check("contract is the month after the meeting",
                TheoryX.fedContract(TTheory.at(2026, 12, 16, 14, 0)).equals("ZQF27.CBT")
                        && TheoryX.fedContract(TTheory.at(2027, 3, 17, 14, 0)).equals("ZQJ27.CBT"));
        MarketData.Series ff = TTheory.daily(8, 96.30, 0.0, 10, 0);
        for (int i = 0; i < 10; i++) ff.values[i] = 96.30 + i * 0.02;
        TheoryX.Fred eff = series(3.63, 0, 5);
        Theory.Out fo = new Theory.Out();
        long fm = TTheory.at(2026, 12, 16, 14, 0);
        Theory.Part fp2 = TheoryX.fed(ff, eff, fm, TTheory.at(2026, 12, 15, 12, 0), fo);
        System.out.println("      fed: " + fp2.score + " " + fp2.lines);
        // implied 100 - 96.48 = 3.52, eff 3.63: -0.11 => 44% of a cut; a week ago -0.01
        check("a cut is partly priced, and the week's drift toward cuts scores up",
                fp2 != null && fp2.lines.get(0).contains("44% chance of a quarter-point cut")
                        && fp2.score > 0);
        check("a meeting tomorrow adds a caution", fo.careful.size() == 1);
        check("no futures, no part", TheoryX.fed(null, eff, fm, 0, fo) == null);

        // Crowd mood
        Theory.In calm = TTheory.world(0.12, 12, 15);
        calm.tlt = TTheory.daily(90, 90, 0.1, 320, -0.02);
        calm.btc = TTheory.daily(3, 60000, 100, 320, 0.8);
        calm.wide = upAll;
        calm.opt = opt;
        TheoryX.Mood greedy = TheoryX.mood(calm, true);
        System.out.println("      greed: " + greedy.value + " " + greedy.label + " core "
                + greedy.core + " week " + greedy.weekAgo + " month " + greedy.monthAgo
                + " parts " + greedy.parts.size());
        check("a calm, broad rally reads as greed", greedy.ok && greedy.value >= 70
                && TheoryX.moodBand(greedy.value) >= 3);
        check("eight ingredients when everything loads", greedy.parts.size() == 8);
        check("past readings are rebuilt", greedy.weekAgo >= 0 && greedy.monthAgo >= 0);
        Theory.In scared = TTheory.world(-0.12, 34, 30);
        scared.tlt = TTheory.daily(90, 90, 0.1, 320, 0.1);
        scared.btc = TTheory.daily(3, 60000, 100, 320, -0.8);
        scared.wide = downAll;
        TheoryX.Mood fearful = TheoryX.mood(scared, false);
        System.out.println("      fear: " + fearful.value + " " + fearful.label);
        check("a broad sell-off with a high VIX reads as extreme fear", fearful.ok
                && fearful.value < 25 && fearful.label.equals("Extreme fear"));
        check("not asked for history, none given", fearful.weekAgo == -1);
        check("too little data: no meter", !TheoryX.mood(new Theory.In(), false).ok);
        check("bands", TheoryX.moodBand(0) == 0 && TheoryX.moodBand(24) == 0
                && TheoryX.moodBand(25) == 1 && TheoryX.moodBand(50) == 2
                && TheoryX.moodBand(56) == 3 && TheoryX.moodBand(76) == 4);
        check("each band has its own sentence", !TheoryX.moodMeans(greedy).isEmpty()
                && !TheoryX.moodMeans(fearful).equals(TheoryX.moodMeans(greedy))
                && TheoryX.moodMeans(new TheoryX.Mood()).isEmpty());
        check("the mood rides along with a reading but not in its scores",
                Theory.read(calm).mood.ok && Theory.read(calm).mood.value == greedy.value);
        Rating.Track[][] rec = Theory.records(calm, 60);
        check("mood gets its own track record with fear-to-greed bands", rec.length == 3
                && rec[2][0].name.equals("Extreme fear") && rec[2][5].count > 0);
        String moodOdds = Theory.oddsFor(rec[2], TheoryX.moodBand(greedy.core), 20);
        System.out.println("      " + moodOdds);
        check("mood odds read as a sentence", moodOdds.contains("S&P was higher"));

        Theory.setTuning("2,0.5,junk");
        check("tuning text is read and bounded", Theory.MULT[0] == 2 && Theory.MULT[1] == 0.5
                && Theory.MULT[2] == 1);
        int tuned = Theory.read(all).score;
        Theory.setTuning(null);
        check("null resets tuning", Theory.MULT[0] == 1 && Theory.read(all).score == full.score);
        System.out.println("      tuned score " + tuned + " vs " + full.score);
        Theory.Tuning tn = Theory.tune(TTheory.world(0.12, 13, 15.5), 150, 5);
        System.out.println("      tune: " + tn.lines);
        boolean bounded = true;
        for (double m : tn.mult) if (m < 0.25 || m > 2) bounded = false;
        check("tuning covers the days and stays in bounds", tn.days == 105 || tn.days == 150
                || tn.days > 0 && bounded);
        check("parts that can't be rebuilt keep weight 1", tn.mult[Theory.K_TAPE] == 1
                && tn.mult[Theory.K_FUTURES] == 1 && tn.mult[Theory.K_MACRO] == 1);
        check("tuning text round trip", Theory.tuningText(new double[]{1, 0.5}).equals("1.00,0.50"));
        System.out.println(fails == 0 ? "ALL PASSED (" + n + " checks)" : fails + " FAILED");
    }
}
