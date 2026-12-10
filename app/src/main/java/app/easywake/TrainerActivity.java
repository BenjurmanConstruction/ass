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
 * The replay trainer's review: every trade taken in Replay mode on the full-screen chart
 * (last 5, 20, 100 or all of them), with the numbers and what they say. Replay has its own
 * pretend money, separate from the Paper trading account.
 */
public class TrainerActivity extends Activity {
    private static final int[] WINDOWS = {5, 20, 100, 0};
    private static final String[] WINDOW_NAMES = {"Last 5", "Last 20", "Last 100", "All"};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private PaperBook book;
    private LinearLayout body;
    private int window;
    private boolean visible;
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
        root.addView(Ui.topBar(this, "Replay trainer"), Ui.full(this, 0));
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
    }

    @Override
    protected void onPause() {
        super.onPause();
        visible = false;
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
        LinearLayout acct = card();
        acct.addView(Ui.text(this, "Replay account", 14, Ui.SUB));
        TextView value = Ui.text(this, money(book.balance()), 30, Ui.TEXT);
        value.setTypeface(Ui.light());
        acct.addView(value);
        double total = book.balance() - book.start;
        line(acct, "Since you started with " + money(book.start), PaperBook.signed(total),
                tint(total));
        acct.addView(Ui.text(this, "Replay practice money, separate from your Paper trading "
                + "account. To practice: open a chart full screen (turn the phone sideways or "
                + "tap \u2922), tap Replay, pick a starting point, then step through the "
                + "candles and trade them.", 12, Ui.SUB), Ui.full(this, 8));
        body.addView(acct, Ui.full(this, 14));
        Button find = Ui.button(this, "Open the Market to pick a chart", false);
        find.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(TrainerActivity.this, MarketActivity.class));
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
                    Prefs.putInt(TrainerActivity.this, "paperWindow", idx);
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
            body.addView(Ui.text(this, "No replay trades yet. Every trade you finish in Replay "
                    + "mode shows up here.", 13, Ui.SUB), Ui.full(this, 10));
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
        Button reset = Ui.button(this, "Start over with a fresh replay account", false);
        reset.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                resetAccount();
            }
        });
        body.addView(reset, Ui.full(this, 24));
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
                        Paper.save(TrainerActivity.this, book);
                        rebuild();
                    }
                })
                .setNegativeButton("Close", null)
                .setNeutralButton("Chart", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        startActivity(new Intent(TrainerActivity.this, FullChartActivity.class)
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
        new AlertDialog.Builder(this).setTitle("Start over? This erases every replay trade.")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, final int which) {
                        new AlertDialog.Builder(TrainerActivity.this)
                                .setTitle("Erase the whole trade log?")
                                .setMessage(book.trades.size() + " replay trades will be "
                                        + "deleted. Your Paper trading account is not "
                                        + "touched. This can't be undone.")
                                .setPositiveButton("Erase and start over",
                                        new DialogInterface.OnClickListener() {
                                            @Override
                                            public void onClick(DialogInterface d2, int w) {
                                                book = new PaperBook();
                                                book.start = sizes[which];
                                                note = "";
                                                Paper.save(TrainerActivity.this, book);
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
