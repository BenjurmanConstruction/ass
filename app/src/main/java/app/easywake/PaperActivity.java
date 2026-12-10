package app.easywake;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The practice trading desk: a pretend account, the trades that are on, and a review of the
 * ones that are done (last 5, 20, 100 or all of them). Trades are placed from the Trade
 * button on a full-screen chart. None of it is real money.
 */
public class PaperActivity extends Activity {
    private static final int[] WINDOWS = {5, 20, 100, 0};
    private static final String[] WINDOW_NAMES = {"Last 5", "Last 20", "Last 100", "All"};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private PaperBook book;
    private final Map<String, Double> prices = new HashMap<>();
    private LinearLayout body;
    private int window;
    private boolean visible, syncing;
    private String note = "";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        window = Math.max(0, Math.min(WINDOWS.length - 1, Prefs.getInt(this, "paperWindow", 1)));
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 18);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));
        root.addView(Ui.topBar(this, "Practice trading"), Ui.full(this, 0));
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        root.addView(body, Ui.full(this, 0));
        setContentView(scroll);
        Ui.applyNight(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        book = Paper.load(this);
        rebuild();
        handler.removeCallbacks(tick);
        handler.post(tick);
    }

    @Override
    protected void onPause() {
        super.onPause();
        visible = false;
        handler.removeCallbacks(tick);
    }

    /** Every 30 seconds while there are live trades: fresh prices, and any fills. */
    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!visible) return;
            sync();
            handler.postDelayed(this, 30000);
        }
    };

    private void sync() {
        if (syncing || book.live(null).isEmpty()) return;
        syncing = true;
        final PaperBook b = book;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Map<String, Double> got = new HashMap<>();
                final List<PaperBook.Event> ev = Paper.sync(b, got);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        syncing = false;
                        if (isFinishing() || b != book) return;
                        prices.putAll(got);
                        if (!ev.isEmpty()) {
                            Paper.save(PaperActivity.this, book);
                            StringBuilder sb = new StringBuilder();
                            for (PaperBook.Event e : ev) {
                                if (sb.length() > 0) sb.append('\n');
                                sb.append(e.text);
                            }
                            note = sb.toString();
                            PaperBook.Trade last = ev.get(ev.size() - 1).trade;
                            if (last.state == PaperBook.CLOSED) {
                                Sfx.play(PaperActivity.this, last.pnl(0) >= 0 ? Sfx.WIN : Sfx.LOSE);
                            }
                        }
                        if (visible) rebuild();
                    }
                });
            }
        }).start();
    }

    // ------------------------------------------------------------------ the screen

    private static String money(double v) {
        return String.format(Locale.US, "$%,.2f", v);
    }

    private int tint(double v) {
        return v > 0 ? MarketData.UP : v < 0 ? MarketData.DOWN : Ui.SUB;
    }

    private LinearLayout card() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.card(this, 22));
        c.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 14));
        return c;
    }

    /** A label on the left and a value on the right. */
    private void line(LinearLayout into, String label, String value, int color) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        TextView a = Ui.text(this, label, 14, Ui.SUB);
        row.addView(a, new LinearLayout.LayoutParams(0, -2, 1));
        TextView b = Ui.text(this, value, 14, color);
        b.setGravity(Gravity.END);
        row.addView(b);
        into.addView(row, Ui.full(this, 5));
    }

    private void rebuild() {
        body.removeAllViews();
        double open = 0;
        boolean missing = false;
        List<PaperBook.Trade> live = book.live(null);
        for (PaperBook.Trade t : live) {
            if (t.state != PaperBook.OPEN) continue;
            Double p = prices.get(t.symbol);
            if (p == null) missing = true;
            else open += t.pnl(p);
        }

        // ----- the account
        LinearLayout acct = card();
        acct.addView(Ui.text(this, "Account value", 14, Ui.SUB));
        TextView value = Ui.text(this, money(book.balance() + open), 30, Ui.TEXT);
        value.setTypeface(Ui.light());
        acct.addView(value);
        double total = book.balance() + open - book.start;
        line(acct, "Since you started with " + money(book.start), PaperBook.signed(total),
                tint(total));
        if (!live.isEmpty()) {
            line(acct, "Open trades right now", missing ? "loading..." : PaperBook.signed(open),
                    tint(open));
        }
        line(acct, "Buying power (4×, day trading)", money(book.buyingPower()), Ui.TEXT);
        acct.addView(Ui.text(this, "Pretend dollars only. Prices come from the same free feed "
                + "as the charts and can run a little behind.", 12, Ui.SUB), Ui.full(this, 8));
        body.addView(acct, Ui.full(this, 14));
        if (!note.isEmpty()) {
            TextView n = Ui.text(this, note, 14, Ui.TEXT);
            n.setBackground(Ui.card(this, 16));
            n.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
            body.addView(n, Ui.full(this, 10));
        }

        // ----- what's on
        body.addView(Ui.heading(this, "Open and waiting"), Ui.full(this, 22));
        if (live.isEmpty()) {
            body.addView(Ui.text(this, "Nothing on. Open any chart full screen (turn the phone "
                    + "sideways or tap ⤢) and tap Trade to buy or short with a stop and a "
                    + "target.", 13, Ui.SUB), Ui.full(this, 8));
        }
        for (final PaperBook.Trade t : live) body.addView(liveCard(t), Ui.full(this, 10));
        Button find = Ui.button(this, "Open the Market to pick a chart", false);
        find.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(PaperActivity.this, MarketActivity.class));
            }
        });
        body.addView(find, Ui.full(this, 10));

        // ----- the review
        body.addView(Ui.heading(this, "Review"), Ui.full(this, 24));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout tabs = new LinearLayout(this);
        for (int i = 0; i < WINDOWS.length; i++) {
            final int idx = i;
            Button wb = Ui.button(this, WINDOW_NAMES[i], i == window);
            wb.setTextSize(14);
            wb.setMinHeight(Ui.dp(this, 40));
            wb.setMinimumHeight(Ui.dp(this, 40));
            wb.setMinWidth(0);
            wb.setMinimumWidth(0);
            wb.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16), 0);
            wb.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    window = idx;
                    Prefs.putInt(PaperActivity.this, "paperWindow", idx);
                    rebuild();
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.dp(this, 40));
            lp.rightMargin = Ui.dp(this, 8);
            tabs.addView(wb, lp);
        }
        hs.addView(tabs);
        body.addView(hs, Ui.full(this, 8));
        List<PaperBook.Trade> closed = book.closed();
        PaperBook.Stats s = PaperBook.stats(closed, WINDOWS[window], book.start);
        if (s.count == 0) {
            body.addView(Ui.text(this, "No finished trades yet. Once a stop or target is hit, "
                    + "or you close one, it shows up here.", 13, Ui.SUB), Ui.full(this, 10));
        } else {
            body.addView(reviewCard(s), Ui.full(this, 10));
            LinearLayout tips = card();
            tips.addView(Ui.text(this, "What the numbers say", 14, Ui.SUB));
            for (String tip : PaperBook.insights(s)) {
                tips.addView(Ui.text(this, "•  " + tip, 14, Ui.TEXT), Ui.full(this, 8));
            }
            body.addView(tips, Ui.full(this, 10));
            body.addView(splitCard(s), Ui.full(this, 10));
        }

        // ----- history
        if (!closed.isEmpty()) {
            body.addView(Ui.heading(this, "Trade log"), Ui.full(this, 24));
            int shown = 0;
            for (int i = closed.size() - 1; i >= 0 && shown < 60; i--, shown++) {
                body.addView(logRow(closed.get(i)), Ui.full(this, 8));
            }
            if (closed.size() > 60) {
                body.addView(Ui.text(this, "Showing the newest 60 of " + closed.size()
                        + ". The review above counts them all.", 12, Ui.SUB), Ui.full(this, 8));
            }
        }
        Button reset = Ui.button(this, "Start over with a fresh account", false);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                resetAccount();
            }
        });
        body.addView(reset, Ui.full(this, 24));
    }

    private View liveCard(final PaperBook.Trade t) {
        LinearLayout c = card();
        Double p = prices.get(t.symbol);
        boolean open = t.state == PaperBook.OPEN;
        LinearLayout head = new LinearLayout(this);
        TextView name = Ui.text(this, t.symbol + "  " + (t.lng ? "long " : "short ") + t.qty,
                17, Ui.TEXT);
        name.setTypeface(Ui.medium());
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        if (open && p != null) {
            double pnl = t.pnl(p);
            double r = t.r(p);
            head.addView(Ui.text(this, PaperBook.signed(pnl) + (Double.isNaN(r) ? ""
                    : String.format(Locale.US, "  (%+.1fR)", r)), 16, tint(pnl)));
        } else if (!open) {
            head.addView(Ui.text(this, "waiting", 14, Ui.SUB));
        }
        c.addView(head);
        StringBuilder sb = new StringBuilder();
        sb.append(open ? "In at " + PaperBook.money2(t.entry) : "Fills at "
                + PaperBook.money2(t.want));
        if (p != null) sb.append("   •   now ").append(PaperBook.money2(p));
        sb.append("\nStop ").append(Double.isNaN(t.stop) ? "none" : PaperBook.money2(t.stop))
                .append("   •   Target ")
                .append(Double.isNaN(t.target) ? "none" : PaperBook.money2(t.target));
        double risk = Double.isNaN(t.stop) ? Double.NaN
                : Math.abs((open ? t.entry : t.want) - t.firstStop) * t.qty;
        if (!Double.isNaN(risk)) sb.append("\nRisking ").append(money(risk));
        c.addView(Ui.text(this, sb.toString(), 13, Ui.SUB), Ui.full(this, 6));
        LinearLayout btns = new LinearLayout(this);
        Button chart = Ui.button(this, "Chart", false);
        chart.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(PaperActivity.this, FullChartActivity.class)
                        .putExtra("symbol", t.symbol).putExtra("name", t.symbol));
            }
        });
        Button close = Ui.button(this, open ? "Close now" : "Cancel", false);
        close.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Double now = prices.get(t.symbol);
                if (t.state == PaperBook.OPEN && now == null) {
                    note = "Still fetching " + t.symbol + "'s price. Try again in a moment.";
                    rebuild();
                    sync();
                    return;
                }
                book.closeNow(t, now == null ? Double.NaN : now, System.currentTimeMillis());
                Paper.save(PaperActivity.this, book);
                note = t.state == PaperBook.CLOSED ? "Closed: " + PaperBook.result(t)
                        : "Order cancelled.";
                rebuild();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1);
        lp.rightMargin = Ui.dp(this, 8);
        btns.addView(chart, lp);
        btns.addView(close, new LinearLayout.LayoutParams(0, Ui.dp(this, 42), 1));
        c.addView(btns, Ui.full(this, 10));
        return c;
    }

    private View reviewCard(PaperBook.Stats s) {
        LinearLayout c = card();
        c.addView(Ui.text(this, s.count + (s.count == 1 ? " trade" : " trades"), 14, Ui.SUB));
        TextView total = Ui.text(this, PaperBook.signed(s.total), 28, tint(s.total));
        total.setTypeface(Ui.light());
        c.addView(total);
        CurveView curve = new CurveView(this);
        curve.set(s.curve, tint(s.total));
        c.addView(curve, new LinearLayout.LayoutParams(-1, Ui.dp(this, 110)));
        line(c, "Win rate", String.format(Locale.US, "%.0f%%  (%d won, %d lost)",
                s.winRate * 100, s.wins, s.losses), Ui.TEXT);
        line(c, "Average win / average loss", money(s.avgWin) + " / " + money(s.avgLoss),
                Ui.TEXT);
        line(c, "Profit factor (won ÷ lost)", Double.isNaN(s.profitFactor) ? "no losses"
                : String.format(Locale.US, "%.2f", s.profitFactor), Ui.TEXT);
        line(c, "Made per trade, on average", PaperBook.signed(s.expectancy),
                tint(s.expectancy));
        if (s.rCount > 0) {
            line(c, "Average result in R (risk units)", String.format(Locale.US, "%+.2fR",
                    s.avgR), tint(s.avgR));
        }
        line(c, "Best / worst trade", PaperBook.signed(s.best) + " / " + PaperBook.signed(s.worst),
                Ui.TEXT);
        line(c, "Biggest drop from a high", money(s.maxDrawdown), Ui.TEXT);
        line(c, "Longest streaks", s.winStreak + " wins, " + s.lossStreak + " losses", Ui.TEXT);
        line(c, "Ended by", s.targets + " target, " + s.stops + " stop, " + s.manual + " by hand",
                Ui.TEXT);
        line(c, "Average time in a trade", hold(s.avgHoldMin), Ui.TEXT);
        if (!Double.isNaN(s.kept)) {
            line(c, "Winners kept of their best price", String.format(Locale.US, "%.0f%%",
                    s.kept * 100), Ui.TEXT);
        }
        return c;
    }

    private static String hold(double min) {
        if (min < 90) return Math.round(min) + " min";
        if (min < 48 * 60) return String.format(Locale.US, "%.1f hours", min / 60);
        return String.format(Locale.US, "%.1f days", min / 1440);
    }

    /** Results split by side, by time of day and by whether the setup rating agreed. */
    private View splitCard(PaperBook.Stats s) {
        LinearLayout c = card();
        c.addView(Ui.text(this, "Where the money came from", 14, Ui.SUB));
        String[] sides = {"Longs", "Shorts"};
        for (int i = 0; i < 2; i++) {
            if (s.bySideN[i] > 0) split(c, sides[i], s.bySide[i], s.bySideN[i]);
        }
        for (int i = 0; i < 4; i++) {
            if (s.bySessionN[i] > 0) split(c, PaperBook.SESSION_NAMES[i], s.bySession[i],
                    s.bySessionN[i]);
        }
        for (int i = 0; i < 3; i++) {
            if (s.byRatingN[i] > 0) split(c, PaperBook.RATING_NAMES[i], s.byRating[i],
                    s.byRatingN[i]);
        }
        return c;
    }

    private void split(LinearLayout c, String name, double total, int n) {
        line(c, name + "  (" + n + ")", PaperBook.signed(total), tint(total));
    }

    private View logRow(final PaperBook.Trade t) {
        LinearLayout c = card();
        c.setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16), Ui.dp(this, 10));
        double pnl = t.pnl(0), r = t.r(0);
        LinearLayout head = new LinearLayout(this);
        TextView name = Ui.text(this, t.symbol + "  " + (t.lng ? "long " : "short ") + t.qty,
                15, Ui.TEXT);
        head.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
        head.addView(Ui.text(this, PaperBook.signed(pnl) + (Double.isNaN(r) ? ""
                : String.format(Locale.US, "  %+.1fR", r)), 15, tint(pnl)));
        c.addView(head);
        SimpleDateFormat f = new SimpleDateFormat("MMM d, h:mm a", Locale.US);
        String sub = f.format(new Date(t.opened)) + "   •   " + PaperBook.money2(t.entry)
                + " → " + PaperBook.money2(t.exit) + "   •   "
                + (t.reason.equals("stop") ? "stopped" : t.reason.equals("target") ? "target"
                : "by hand");
        if (!t.note.isEmpty()) sub += "\n“" + t.note + "”";
        c.addView(Ui.text(this, sub, 12, Ui.SUB), Ui.full(this, 3));
        c.setBackground(Ui.ripple(this, Ui.card(this, 18), 18));
        c.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                detail(t);
            }
        });
        return c;
    }

    /** Everything about one finished trade, and a box for your own note on it. */
    private void detail(final PaperBook.Trade t) {
        SimpleDateFormat f = new SimpleDateFormat("EEE MMM d, h:mm a", Locale.US);
        StringBuilder sb = new StringBuilder();
        double r = t.r(0);
        sb.append(t.lng ? "Bought " : "Shorted ").append(t.qty).append(" at ")
                .append(PaperBook.money2(t.entry)).append("\n").append(f.format(new Date(t.opened)));
        sb.append("\n\nOut at ").append(PaperBook.money2(t.exit)).append(" (")
                .append(t.reason.equals("stop") ? "stop hit" : t.reason.equals("target")
                        ? "target hit" : "closed by hand").append(")\n")
                .append(f.format(new Date(t.closed)));
        sb.append("\n\nResult: ").append(PaperBook.signed(t.pnl(0)));
        if (!Double.isNaN(r)) sb.append(String.format(Locale.US, "  (%+.2fR)", r));
        if (!Double.isNaN(t.firstStop)) {
            sb.append("\nPlanned stop ").append(PaperBook.money2(t.firstStop));
        }
        if (!Double.isNaN(t.target)) sb.append("   target ").append(PaperBook.money2(t.target));
        if (!Double.isNaN(t.best)) {
            sb.append("\nBest price while in: ").append(PaperBook.money2(t.best))
                    .append("   worst: ").append(PaperBook.money2(t.worst));
        }
        if (!t.tf.isEmpty()) sb.append("\nPlaced from the ").append(t.tf).append(" chart");
        if (t.rating != PaperBook.NO_RATING) {
            sb.append(", setup rating ").append(Rating.signed(t.rating));
        }
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 22);
        wrap.setPadding(pad, Ui.dp(this, 8), pad, 0);
        TextView msg = new TextView(this);
        msg.setText(sb.toString());
        msg.setTextSize(14);
        wrap.addView(msg);
        final EditText noteBox = new EditText(this);
        noteBox.setHint("Your note: why you took it, what you'd do differently");
        noteBox.setText(t.note);
        noteBox.setMaxLines(4);
        wrap.addView(noteBox);
        new AlertDialog.Builder(this).setTitle(t.symbol + (t.lng ? "  long" : "  short"))
                .setView(wrap)
                .setPositiveButton("Save note", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        t.note = noteBox.getText().toString().trim();
                        Paper.save(PaperActivity.this, book);
                        rebuild();
                    }
                })
                .setNegativeButton("Close", null)
                .setNeutralButton("Chart", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        startActivity(new Intent(PaperActivity.this, FullChartActivity.class)
                                .putExtra("symbol", t.symbol).putExtra("name", t.symbol));
                    }
                }).show();
    }

    private void resetAccount() {
        final double[] sizes = {5000, 25000, 50000, 100000};
        String[] items = new String[sizes.length];
        for (int i = 0; i < sizes.length; i++) {
            items[i] = String.format(Locale.US, "Start with $%,.0f", sizes[i]);
        }
        new AlertDialog.Builder(this).setTitle("Start over? This erases every practice trade.")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, final int which) {
                        new AlertDialog.Builder(PaperActivity.this)
                                .setTitle("Erase the whole trade log?")
                                .setMessage(book.trades.size() + " trades will be deleted. "
                                        + "This can't be undone.")
                                .setPositiveButton("Erase and start over",
                                        new DialogInterface.OnClickListener() {
                                            @Override
                                            public void onClick(DialogInterface d2, int w) {
                                                book = new PaperBook();
                                                book.start = sizes[which];
                                                prices.clear();
                                                note = "";
                                                Paper.save(PaperActivity.this, book);
                                                rebuild();
                                            }
                                        })
                                .setNegativeButton("Keep it", null).show();
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    /** The account's value after each trade, as a line. */
    static final class CurveView extends View {
        private double[] v = new double[0];
        private int color = Ui.SUB;
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);

        CurveView(Context c) {
            super(c);
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(Ui.dp(c, 2));
            line.setStrokeJoin(Paint.Join.ROUND);
            base.setColor(0x44FFFFFF);
            base.setStrokeWidth(Ui.dp(c, 1));
        }

        void set(double[] values, int color) {
            v = values;
            this.color = color;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            int n = v.length;
            float w = getWidth(), h = getHeight(), pad = Ui.dp(getContext(), 8);
            if (n < 2 || w <= 0) return;
            double min = v[0], max = v[0];
            for (double x : v) {
                min = Math.min(min, x);
                max = Math.max(max, x);
            }
            double span = max - min <= 0 ? 1 : max - min;
            Path p = new Path(), a = new Path();
            for (int i = 0; i < n; i++) {
                float x = w * i / (n - 1f);
                float y = pad + (float) ((h - 2 * pad) * (1 - (v[i] - min) / span));
                if (i == 0) {
                    p.moveTo(x, y);
                    a.moveTo(x, h);
                    a.lineTo(x, y);
                } else {
                    p.lineTo(x, y);
                    a.lineTo(x, y);
                }
            }
            a.lineTo(w, h);
            a.close();
            fill.setShader(new LinearGradient(0, 0, 0, h, (color & 0x00FFFFFF) | 0x44000000,
                    color & 0x00FFFFFF, Shader.TileMode.CLAMP));
            cv.drawPath(a, fill);
            // Where the account stood before these trades.
            float y0 = pad + (float) ((h - 2 * pad) * (1 - (v[0] - min) / span));
            cv.drawLine(0, y0, w, y0, base);
            line.setColor(color);
            cv.drawPath(p, line);
        }
    }
}
