package app.easywake;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Rates every ticker on your watchlist (and anything you hold) at once and ranks them: best
 * setups, weakest, or best long-term dips. Tap one to open its chart.
 */
public class ScanActivity extends Activity {
    /** The timeframes offered here, as indexes into Rating.TF: daily, weekly, 1 hour, 15 min. */
    private static final int[] TFS = {1, 0, 3, 5};
    private static final String[] SORTS = {"Best setups", "Weakest", "Long-term dips"};

    private static final class Row {
        String symbol;
        Rating.Result r;
        Rating.Dip dip;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<Integer, List<Row>> cache = new HashMap<>();
    private final Map<Integer, Rating.Result> market = new HashMap<>();
    private LinearLayout body;
    private int tf, sort, token;
    private String note = "";
    private boolean busy;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        RateTools.init(this);
        tf = Math.max(0, Math.min(TFS.length - 1, Prefs.getInt(this, "scanTf", 0)));
        sort = Math.max(0, Math.min(SORTS.length - 1, Prefs.getInt(this, "scanSort", 0)));
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 18);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));
        root.addView(Ui.topBar(this, "Setup scanner"), Ui.full(this, 0));
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        root.addView(body, Ui.full(this, 0));
        setContentView(scroll);
        Ui.applyNight(this);
        rebuild();
        scan(false);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        token++;
    }

    /** Watchlist first, then anything held in Paper trading or My portfolio. */
    private List<String> symbols() {
        List<String> out = new ArrayList<>(MarketData.list(this, "marketWatch", ""));
        for (String key : new String[]{"paper", "portfolio"}) {
            for (Book.Pos p : Book.load(this, key).positions) {
                if (!out.contains(p.sym)) out.add(p.sym);
            }
        }
        return out;
    }

    private void scan(boolean again) {
        final int which = tf;
        if (busy || (!again && cache.containsKey(which))) return;
        final List<String> syms = symbols();
        if (syms.isEmpty()) {
            note = "Your watchlist is empty. Add tickers to it from any chart, then come back.";
            rebuild();
            return;
        }
        if (MarketData.netOff) {
            note = "Internet is switched off in Settings, so nothing can be scanned.";
            rebuild();
            return;
        }
        busy = true;
        final int my = ++token;
        final int ti = TFS[which];
        final List<Row> rows = new ArrayList<>();
        cache.put(which, rows);
        note = "Scanning " + syms.size() + " tickers...";
        rebuild();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final MarketData.Series bench = Rating.regularOnly(MarketData.fetchInterval(
                        RateTools.BENCH, Rating.TF_INTERVAL[ti], Rating.TF_RANGE[ti]));
                final Rating.Result mk = Rating.rate(bench, Rating.vwapOk(ti));
                int done = 0;
                for (final String sym : syms) {
                    if (my != token) return;
                    MarketData.Series raw = MarketData.fetchInterval(sym,
                            Rating.TF_INTERVAL[ti], Rating.TF_RANGE[ti]);
                    final Row row = new Row();
                    row.symbol = sym;
                    row.r = Rating.rate(Rating.regularOnly(raw), Rating.vwapOk(ti),
                            RateTools.hasBench(sym) && bench != null && bench.ok() ? bench
                                    : null, RateTools.BENCH);
                    row.dip = Rating.dip(ti == 1 ? raw
                            : MarketData.fetchInterval(sym, "1d", "2y"));
                    final int count = ++done;
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (my != token || isFinishing()) return;
                            rows.add(row);
                            market.put(which, mk);
                            note = count < syms.size() ? "Scanned " + count + " of "
                                    + syms.size() + "..." : "";
                            if (count == syms.size()) busy = false;
                            if (which == tf) rebuild();
                        }
                    });
                }
            }
        }).start();
    }

    private void chips(String[] names, final int on, final boolean isTf) {
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout row = new LinearLayout(this);
        for (int i = 0; i < names.length; i++) {
            final int k = i;
            Button b = Ui.button(this, names[i], i == on);
            b.setTextSize(13);
            b.setMinHeight(Ui.dp(this, 38));
            b.setMinimumHeight(Ui.dp(this, 38));
            b.setMinWidth(0);
            b.setMinimumWidth(0);
            b.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (isTf) {
                        if (busy) return;
                        tf = k;
                        Prefs.putInt(ScanActivity.this, "scanTf", k);
                        note = "";
                        rebuild();
                        scan(false);
                    } else {
                        sort = k;
                        Prefs.putInt(ScanActivity.this, "scanSort", k);
                        rebuild();
                    }
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.dp(this, 38));
            lp.rightMargin = Ui.dp(this, 8);
            row.addView(b, lp);
        }
        hs.addView(row);
        body.addView(hs, Ui.full(this, 10));
    }

    private int tint(int score) {
        return score >= 25 ? MarketData.UP : score <= -25 ? MarketData.DOWN : Ui.SUB;
    }

    private void rebuild() {
        body.removeAllViews();
        String[] tfNames = new String[TFS.length];
        for (int i = 0; i < TFS.length; i++) tfNames[i] = Rating.TF_NAME[TFS[i]];
        chips(tfNames, tf, true);
        chips(SORTS, sort, false);
        Rating.Result mk = market.get(tf);
        if (mk != null && mk.ok) {
            body.addView(Ui.text(this, "The market (" + RateTools.BENCH + ", "
                    + Rating.TF_NAME[TFS[tf]].toLowerCase(Locale.US) + "):  "
                    + Rating.label(mk.score) + " " + Rating.signed(mk.score), 14,
                    tint(mk.score)), Ui.full(this, 12));
        }
        if (!note.isEmpty()) body.addView(Ui.text(this, note, 13, Ui.SUB), Ui.full(this, 10));

        List<Row> rows = new ArrayList<>();
        if (cache.get(tf) != null) rows.addAll(cache.get(tf));
        final int how = sort;
        Collections.sort(rows, new Comparator<Row>() {
            @Override
            public int compare(Row a, Row b) {
                if (how == 2) return Integer.compare(key(b.dip), key(a.dip));
                int x = a.r.ok ? a.r.score : (how == 0 ? -999 : 999);
                int y = b.r.ok ? b.r.score : (how == 0 ? -999 : 999);
                return how == 0 ? Integer.compare(y, x) : Integer.compare(x, y);
            }

            int key(Rating.Dip d) {
                return d != null && d.ok ? d.score : -1;
            }
        });
        for (final Row row : rows) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackground(Ui.ripple(this, Ui.card(this, 18), 18));
            card.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 18), Ui.dp(this, 12));
            LinearLayout head = new LinearLayout(this);
            head.setGravity(Gravity.CENTER_VERTICAL);
            TextView sym = Ui.text(this, row.symbol, 18, Ui.TEXT);
            sym.setTypeface(Ui.medium());
            head.addView(sym, new LinearLayout.LayoutParams(0, -2, 1));
            if (how == 2) {
                boolean ok = row.dip != null && row.dip.ok;
                head.addView(Ui.text(this, ok ? row.dip.score + " / 100" : "no data", 16,
                        ok && row.dip.score >= 50 ? MarketData.UP : Ui.SUB));
            } else {
                head.addView(Ui.text(this, row.r.ok ? Rating.label(row.r.score) + "  "
                        + Rating.signed(row.r.score) : "no rating", 16,
                        row.r.ok ? tint(row.r.score) : Ui.SUB));
            }
            card.addView(head);
            String setup = row.r.ok ? Rating.setup(row.r) : row.r.why;
            String dip = row.dip != null && row.dip.ok ? row.dip.label + String.format(
                    Locale.US, "  ·  %.0f%% off its high", row.dip.off)
                    : "Long-term: " + (row.dip == null ? "no data" : row.dip.why);
            if (how == 2) {
                card.addView(Ui.text(this, dip, 14, Ui.TEXT), Ui.full(this, 4));
                card.addView(Ui.text(this, Rating.TF_NAME[TFS[tf]] + " setup: " + (row.r.ok
                        ? Rating.signed(row.r.score) + ", " : "") + setup, 12, Ui.SUB),
                        Ui.full(this, 2));
            } else {
                card.addView(Ui.text(this, setup, 14, Ui.TEXT), Ui.full(this, 4));
                String warn = RateTools.hasBench(row.symbol)
                        ? Rating.marketWarning(row.r, mk, RateTools.BENCH) : "";
                if (!warn.isEmpty()) {
                    card.addView(Ui.text(this, warn, 12, Ui.DANGER), Ui.full(this, 2));
                }
                String plan = Rating.gamePlan(row.r);
                if (!plan.isEmpty()) {
                    card.addView(Ui.text(this, plan, 12, Ui.SUB), Ui.full(this, 3));
                }
                card.addView(Ui.text(this, "Long-term: " + dip, 12, Ui.SUB), Ui.full(this, 2));
            }
            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new Intent(ScanActivity.this, ChartActivity.class)
                            .putExtra("symbol", row.symbol).putExtra("name", row.symbol));
                }
            });
            body.addView(card, Ui.full(this, 10));
        }

        if (!busy) {
            Button again = Ui.button(this, "Scan again", false);
            again.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    scan(true);
                }
            });
            body.addView(again, Ui.full(this, 14));
        }
        body.addView(Ui.text(this, "Setups are rated on regular trading hours and weighed "
                + "against " + RateTools.BENCH + ". Long-term dips use two years of daily "
                + "prices and read the other way: weakness inside a healthy long trend scores "
                + "high. Price only, quotes can be delayed, and none of it is advice.", 12,
                Ui.SUB), Ui.full(this, 14));
    }
}
