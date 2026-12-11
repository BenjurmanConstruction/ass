package app.easywake;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.text.InputType;
import android.text.format.DateFormat;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Date;
import java.util.Map;

/**
 * Buying and selling in the Paper trading account (Book "paper") from any screen: the Paper
 * trading screen itself and both charts. One short ticket: shares or a dollar total, and an
 * optional stop loss and target. Pretend money only.
 */
final class PaperTrade {
    private static final String KEY = "paperStops";

    private PaperTrade() {
    }

    static Book book(Context c) {
        Book b = Book.load(c, "paper");
        if (!b.eventsReady) {
            b.readOldLog(c);
            b.save(c);
        }
        if (b.deposited <= 0 && b.positions.isEmpty() && b.cash <= 0) {
            b.cash = PaperActivity.STARTER_CASH;
            b.deposited = PaperActivity.STARTER_CASH;
            b.history.add(stamp(c) + "  Account opened with "
                    + Book.money(PaperActivity.STARTER_CASH));
            b.log(PaperPerf.OPEN, "", 0, 0, PaperActivity.STARTER_CASH, 0);
            b.save(c);
        }
        return b;
    }

    static String stamp(Context c) {
        Date now = new Date();
        return DateFormat.getDateFormat(c).format(now) + " "
                + DateFormat.getTimeFormat(c).format(now);
    }

    static Map<String, Guards.Guard> guards(Context c) {
        return Guards.parse(Prefs.getString(c, KEY));
    }

    static Guards.Guard guard(Context c, String sym) {
        return guards(c).get(sym);
    }

    static void setGuard(Context c, String sym, double stop, double target) {
        Map<String, Guards.Guard> all = guards(c);
        Guards.Guard g = new Guards.Guard();
        g.stop = stop;
        g.target = target;
        g.since = System.currentTimeMillis();
        if (g.empty()) all.remove(sym);
        else all.put(sym, g);
        Prefs.putString(c, KEY, Guards.format(all));
    }

    /**
     * Checks this ticker's stop and target against fresh prices. If one was hit, the whole
     * position is sold there and a sentence saying so comes back; otherwise null.
     */
    static String check(Context c, Book b, String sym, MarketData.Series s) {
        if (s == null || !s.ok()) return null;
        Guards.Guard g = guard(c, sym);
        if (g == null) return null;
        Book.Pos p = b.find(sym);
        if (p == null || p.qty <= 0) {
            setGuard(c, sym, Double.NaN, Double.NaN);
            return null;
        }
        Guards.Fill f = Guards.check(g, s.times, s.open, s.hi, s.lo, s.values, s.last);
        if (f == null) return null;
        double q = p.qty;
        double gain = b.remove(sym, q, f.price);
        b.cash += q * f.price;
        String what = f.stop ? "Stop loss hit" : "Target hit";
        b.history.add(stamp(c) + "  " + what + ": sold " + Book.qty(q) + " " + sym + " at "
                + Book.money(f.price) + " = " + Book.money(q * f.price) + "  ("
                + Book.signed(gain) + ")");
        b.log(PaperPerf.SELL, sym, q, f.price, 0, gain);
        b.save(c);
        setGuard(c, sym, Double.NaN, Double.NaN);
        return what + ": sold " + Book.qty(q) + " " + sym + " at " + Book.money(f.price)
                + " for " + Book.signed(gain) + ".";
    }

    private static EditText box(Context c, String hint, double value) {
        EditText e = new EditText(c);
        e.setSingleLine(true);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setHint(hint);
        e.setTextSize(15);
        if (!Double.isNaN(value)) e.setText(MarketData.fmt(value).replace(",", ""));
        return e;
    }

    private static double price(EditText e) {
        double v = PortfolioActivity.parse(e.getText().toString());
        return v > 0 ? v : Double.NaN;
    }

    private static void say(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_LONG).show();
    }

    /** The ticket. done runs after anything changed (a buy, a sell, or new stop / target). */
    static void ticket(Activity a, String sym, double px, Runnable done) {
        ticket(a, sym, px, null, done);
    }

    /** plan is a suggested {stop, target} from the setup rating (or null): one tap fills it in. */
    static void ticket(final Activity a, final String sym, final double px,
                       final double[] plan, final Runnable done) {
        if (Double.isNaN(px) || px <= 0) {
            say(a, "No price for " + sym + " yet. Try again in a moment.");
            return;
        }
        final Book b = book(a);
        Book.Pos held = b.find(sym);
        final double have = held == null ? 0 : held.qty;
        final Guards.Guard g0 = guard(a, sym);

        LinearLayout wrap = new LinearLayout(a);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(a, 20);
        wrap.setPadding(pad, Ui.dp(a, 8), pad, 0);
        TextView info = new TextView(a);
        info.setTextSize(14);
        info.setText("Price " + Book.money(px) + "   •   Cash " + Book.money(b.cash)
                + (have > 0 ? "\nYou hold " + Book.qty(have) + " shares, bought at "
                + Book.money(held.cost) + ". To sell them all, leave the top two boxes blank "
                + "and tap Sell." : ""));
        wrap.addView(info);
        final EditText shares = box(a, "Shares", Double.NaN);
        final EditText dollars = box(a, "or a dollar total", Double.NaN);
        final EditText stop = box(a, "Stop loss price (optional)",
                g0 == null ? Double.NaN : g0.stop);
        final EditText target = box(a, "Target price (optional)",
                g0 == null ? Double.NaN : g0.target);
        wrap.addView(shares);
        wrap.addView(dollars);
        wrap.addView(stop);
        wrap.addView(target);
        if (plan != null && Guards.problem(plan[0], plan[1], px) == null) {
            android.widget.Button use = Ui.button(a, "Use suggested: stop "
                    + MarketData.fmt(plan[0]) + ", target " + MarketData.fmt(plan[1]), false);
            use.setTextSize(13);
            use.setOnClickListener(new android.view.View.OnClickListener() {
                @Override
                public void onClick(android.view.View v) {
                    stop.setText(MarketData.fmt(plan[0]).replace(",", ""));
                    target.setText(MarketData.fmt(plan[1]).replace(",", ""));
                }
            });
            wrap.addView(use);
        }
        ScrollView sv = new ScrollView(a);
        sv.addView(wrap);

        AlertDialog.Builder dlg = new AlertDialog.Builder(a)
                .setTitle("Paper trade  " + sym)
                .setView(sv)
                .setPositiveButton("Buy", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        double q = Guards.shares(PortfolioActivity.parse(
                                shares.getText().toString()), PortfolioActivity.parse(
                                dollars.getText().toString()), px);
                        double sp = price(stop), tg = price(target);
                        String bad = Guards.problem(sp, tg, px);
                        if (bad != null) {
                            say(a, bad + " (" + Book.money(px) + "). Nothing was done.");
                            return;
                        }
                        boolean guardChanged = g0 == null ? !(Double.isNaN(sp)
                                && Double.isNaN(tg)) : !(same(g0.stop, sp)
                                && same(g0.target, tg));
                        if (q <= 0) {
                            if (have > 0 && guardChanged) {
                                setGuard(a, sym, sp, tg);
                                say(a, "Stop and target updated for " + sym + ".");
                                if (done != null) done.run();
                            } else {
                                say(a, "Enter shares or a dollar total.");
                            }
                            return;
                        }
                        if (q * px > b.cash + 0.005) {
                            say(a, "Not enough cash. That costs " + Book.money(q * px)
                                    + " and you have " + Book.money(b.cash) + ".");
                            return;
                        }
                        b.cash -= q * px;
                        b.add(sym, q, px);
                        b.history.add(stamp(a) + "  Bought " + Book.qty(q) + " " + sym
                                + " at " + Book.money(px) + " = " + Book.money(q * px));
                        b.log(PaperPerf.BUY, sym, q, px, 0, 0);
                        b.save(a);
                        if (guardChanged || g0 != null) setGuard(a, sym, sp, tg);
                        Sfx.play(a, Sfx.CLICK);
                        say(a, "Bought " + Book.qty(q) + " " + sym + " at " + Book.money(px)
                                + (Double.isNaN(sp) ? "" : ", stop " + Book.money(sp))
                                + (Double.isNaN(tg) ? "" : ", target " + Book.money(tg))
                                + ".");
                        if (done != null) done.run();
                    }
                })
                .setNeutralButton("Cancel", null);
        if (have > 0) {
            dlg.setNegativeButton("Sell", new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface d, int which) {
                    double q = Guards.shares(PortfolioActivity.parse(
                            shares.getText().toString()), PortfolioActivity.parse(
                            dollars.getText().toString()), px);
                    if (q <= 0 || q > have - 0.0001) q = Math.min(have, q <= 0 ? have : q);
                    double gain = b.remove(sym, q, px);
                    b.cash += q * px;
                    b.history.add(stamp(a) + "  Sold " + Book.qty(q) + " " + sym + " at "
                            + Book.money(px) + " = " + Book.money(q * px) + "  ("
                            + Book.signed(gain) + ")");
                    b.log(PaperPerf.SELL, sym, q, px, 0, gain);
                    b.save(a);
                    if (b.find(sym) == null) setGuard(a, sym, Double.NaN, Double.NaN);
                    Sfx.play(a, gain >= 0 ? Sfx.WIN : Sfx.LOSE);
                    say(a, "Sold " + Book.qty(q) + " " + sym + " for " + Book.signed(gain)
                            + ".");
                    if (done != null) done.run();
                }
            });
        }
        dlg.show();
    }

    private static boolean same(double x, double y) {
        return Double.isNaN(x) ? Double.isNaN(y) : !Double.isNaN(y) && Math.abs(x - y) < 0.005;
    }
}
