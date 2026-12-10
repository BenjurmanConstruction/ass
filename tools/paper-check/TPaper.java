package app.easywake;

import java.util.ArrayList;
import java.util.List;

/** Off-device checks of the practice-trading rules. javac PaperBook.java TPaper.java; java app.easywake.TPaper */
public class TPaper {
    static int fails;

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
        if (!ok) fails++;
    }

    static boolean near(double a, double b) {
        return Math.abs(a - b) < 1e-6;
    }

    public static void main(String[] a) {
        String[] why = new String[1];
        List<PaperBook.Event> ev = new ArrayList<>();

        PaperBook b = new PaperBook();
        check("starts with $25,000 and 4x buying power", b.balance() == 25000 && b.buyingPower() == 100000);
        PaperBook.Trade t = b.place("QQQ", true, 100, 650, Double.NaN, 648, 654, 900, 900, why);
        check("market buy opens at the price", t != null && t.state == PaperBook.OPEN && t.entry == 650);
        check("buying power drops by the cost", near(b.buyingPower(), 100000 - 65000));
        check("risk is entry to stop times shares", near(t.risk(), 200));
        b.onBar("QQQ", 650, 651, 649, 650.5, 900, ev);
        check("a bar it has already seen changes nothing", t.state == PaperBook.OPEN && ev.isEmpty());
        b.onBar("QQQ", 650.5, 653, 650, 652, 1000, ev);
        check("a bar inside the stop and target leaves it open", t.state == PaperBook.OPEN && t.best == 653);
        b.onBar("QQQ", 652, 655, 651.5, 654.5, 1100, ev);
        check("target hit closes at the target: +$400, +2R", t.state == PaperBook.CLOSED
                && t.exit == 654 && near(t.pnl(0), 400) && near(t.r(0), 2) && t.reason.equals("target"));
        check("and says so", ev.size() == 1 && ev.get(0).text.startsWith("Target hit"));
        check("balance is up $400", near(b.balance(), 25400));

        t = b.place("QQQ", true, 100, 650, Double.NaN, 648, 654, 1100, 1100, why);
        b.onBar("QQQ", 650, 655, 647, 651, 1200, ev);
        check("one bar through both stop and target counts as the stop", t.reason.equals("stop")
                && t.exit == 648 && near(t.r(0), -1));
        t = b.place("QQQ", true, 100, 650, Double.NaN, 648, 654, 1200, 1200, why);
        b.onBar("QQQ", 645, 646, 644, 645, 1300, ev);
        check("a gap down through the stop fills at the open, worse than the stop",
                t.exit == 645 && near(t.pnl(0), -500) && near(t.r(0), -2.5));

        // Shorts
        t = b.place("NVDA", false, 50, 200, Double.NaN, 203, 194, 1300, 1300, why);
        b.onBar("NVDA", 200, 201, 193.5, 194, 1400, ev);
        check("short target: falls to 194, +$300, +2R", t.reason.equals("target")
                && near(t.pnl(0), 300) && near(t.r(0), 2));
        t = b.place("NVDA", false, 50, 200, Double.NaN, 203, 194, 1400, 1400, why);
        b.onBar("NVDA", 200, 203.5, 199, 203, 1500, ev);
        check("short stop: rises to 203, -$150", t.reason.equals("stop") && near(t.pnl(0), -150));

        // Waiting orders
        t = b.place("AAPL", true, 10, 200, 198, 196, 204, 1500, 1500, why);
        check("a buy below the market waits", t.state == PaperBook.PENDING && !t.wantAbove);
        b.onBar("AAPL", 200, 201, 199, 200, 1600, ev);
        check("and doesn't fill until price gets there", t.state == PaperBook.PENDING);
        b.onBar("AAPL", 199.5, 199.8, 197.5, 198.2, 1700, ev);
        check("fills at its price when the bar reaches it", t.state == PaperBook.OPEN && t.entry == 198);
        check("the fill bar's low doesn't stop it out", t.state == PaperBook.OPEN);
        b.closeNow(t, 199, 7000);
        check("closing by hand: +$10, marked manual", near(t.pnl(0), 10) && t.reason.equals("manual"));
        t = b.place("AAPL", true, 10, 200, 202, 200.5, 206, 1700, 1700, why);
        check("a buy above the market is a breakout order", t.state == PaperBook.PENDING && t.wantAbove);
        b.onBar("AAPL", 203, 204, 202.5, 203.5, 1800, ev);
        check("a gap over it fills at the open, not the price asked", t.entry == 203);
        b.onPrice("AAPL", 206.2, 9000, ev);
        check("a live price past the target closes it there", t.state == PaperBook.CLOSED && t.exit == 206.2);
        t = b.place("AAPL", false, 10, 200, 201, 203, 197, 1800, 1800, why);
        b.closeNow(t, 200, 9600);
        check("a waiting order can be cancelled", t.state == PaperBook.CANCELLED && b.live(null).isEmpty());

        // Nothing from before you got in may fill a trade, whatever chart shows it later
        t = b.place("MSFT", true, 10, 400, Double.NaN, 398, 404, 5000, 3000, why);
        b.onBar("MSFT", 400, 405, 397, 400, 4000, ev);
        check("a bar from before the order was placed is ignored", t.state == PaperBook.OPEN);
        b.closeNow(t, 400, 5001);

        // Refusals
        check("no shares is refused", b.place("X", true, 0, 10, Double.NaN, 9, 11, 1, 1, why) == null);
        check("stop on the wrong side is refused", b.place("X", true, 10, 10, Double.NaN, 11, 12, 1, 1, why) == null
                && why[0].contains("below"));
        check("short target on the wrong side is refused", b.place("X", false, 10, 10, Double.NaN, 11, 12, 1, 1, why) == null);
        check("more than the buying power is refused", b.place("X", true, 100000, 10, Double.NaN, 9, 11, 1, 1, why) == null
                && why[0].contains("buying power"));
        t = b.place("X", true, 10, 10, Double.NaN, 9, 11, 1, 1, why);
        check("moving a stop to the wrong side is refused", !b.amend(t, 10.5, 11, 10));
        check("moving it up is fine, and risk still counts from the first stop", b.amend(t, 9.5, 12, 10)
                && t.stop == 9.5 && near(t.risk(), 10));
        b.closeNow(t, 10, 2);

        // process(): bars in order, only new ones
        t = b.place("SPY", true, 10, 500, Double.NaN, 498, 503, 2000, 2000, why);
        long[] tm = {1900, 2000, 2100, 2200, 2300};
        double[] o = {490, 500, 500, 501, 502}, h = {491, 500.5, 501, 503.5, 510}, l = {480, 499.5, 499.9, 500.5, 501},
                c = {490, 500, 500.8, 503, 509};
        ev.clear();
        b.process("SPY", tm, o, h, l, c, ev);
        check("catch-up ignores bars from before the trade and stops at the first exit",
                t.reason.equals("target") && t.closed == 2200 && ev.size() == 1);

        // Save and load
        t.note = "Opening range break\twith a tab\nand a new line \\ slash";
        t.tf = "5m";
        t.rating = 62;
        t.minuteOfDay = 575;
        b.place("TSLA", false, 5, 400, 395, 399, 380, 2300, 2300, why);
        PaperBook b2 = PaperBook.load(b.save());
        check("save and load keeps every trade (" + b2.trades.size() + ")", b2.trades.size() == b.trades.size()
                && b2.save().equals(b.save()));
        check("and the balance", near(b2.balance(), b.balance()));
        PaperBook.Trade last = b2.closed().get(b2.closed().size() - 1);
        check("notes survive tabs and new lines", last.note.contains("\nand a new line \\ slash") && last.rating == 62);
        check("new trades after loading get new ids", b2.place("Z", true, 1, 5, Double.NaN, Double.NaN, Double.NaN, 1, 1, why).id
                > last.id);
        check("garbage loads as an empty book", PaperBook.load("nonsense").trades.isEmpty()
                && PaperBook.load(null).balance() == 25000);

        // Stats
        PaperBook s = new PaperBook();
        double[] results = {2, -1, 2, -1, -1, 3, -1, 2, -1, -1};
        long clock = 1;
        for (int i = 0; i < results.length; i++) {
            PaperBook.Trade x = s.place("QQQ", true, 100, 100, Double.NaN, 99, 110, clock, clock, why);
            x.rating = i % 2 == 0 ? 60 : -60;
            x.minuteOfDay = i % 2 == 0 ? 580 : 720;
            x.opened = clock * 60000;
            s.closeNow(x, 100 + results[i], (clock + 10) * 60000);
            clock += 20;
        }
        PaperBook.Stats st = PaperBook.stats(s.closed(), 0, s.start);
        System.out.printf("      %d trades, %.0f%% wins, total %s, PF %.2f, avg R %.2f, max drawdown $%.0f%n",
                st.count, st.winRate * 100, PaperBook.signed(st.total), st.profitFactor, st.avgR, st.maxDrawdown);
        check("10 trades: 4 wins, 6 losses", st.count == 10 && st.wins == 4 && st.losses == 6);
        check("total +$300", near(st.total, 300));
        check("average win $225, average loss $100", near(st.avgWin, 225) && near(st.avgLoss, 100));
        check("profit factor 1.5", near(st.profitFactor, 1.5));
        check("average +0.3R, $30 a trade", near(st.avgR, 0.3) && near(st.expectancy, 30));
        check("worst drop from a peak is $200", near(st.maxDrawdown, 200));
        check("longest losing streak 2, winning streak 1", st.lossStreak == 2 && st.winStreak == 1);
        check("the curve starts at $25,000 and ends at $25,300", st.curve.length == 11 && st.curve[0] == 25000
                && near(st.curve[10], 25300));
        check("with the rating +$100 over 5, against it +$200 over 5", near(st.byRating[0], 100)
                && st.byRatingN[0] == 5 && near(st.byRating[1], 200) && st.byRatingN[1] == 5);
        check("first hour vs midday split", st.bySessionN[0] == 5 && st.bySessionN[1] == 5);
        check("held 10 minutes on average", near(st.avgHoldMin, 10));
        PaperBook.Stats last5 = PaperBook.stats(s.closed(), 5, s.start);
        check("last 5 only: 2 wins, +$200, starting from the value before them", last5.count == 5 && last5.wins == 2
                && near(last5.total, 200) && near(last5.curve[0], 25100));
        for (String line : PaperBook.insights(st)) System.out.println("      > " + line);
        check("insights mention the rating split", PaperBook.insights(st).toString().contains("setup rating"));
        check("too few trades says so", PaperBook.insights(PaperBook.stats(s.closed(), 3, s.start)).get(0).contains("Only 3"));
        check("no trades: zeros, no crash", PaperBook.stats(new ArrayList<PaperBook.Trade>(), 0, 25000).count == 0);

        System.out.println(fails == 0 ? "\nALL PASSED" : "\n" + fails + " FAILED");
        if (fails > 0) System.exit(1);
    }
}
