package app.easywake;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Indexes, other markets and your own watchlist, each with a line chart. */
public class MarketActivity extends Activity {

    /** The views for one symbol. */
    private static final class Card {
        MarketData.Sym sym;
        TextView value;
        TextView change;
        TextView range;
        ChartView chart;
        /** This card's own range (swipe its chart to change it), and the row that shows it. */
        int r;
        TextView[] tabs;
        /** What was last loaded for each range, and when, so swiping back is instant. */
        final MarketData.Series[] cache = new MarketData.Series[MarketData.RANGE_LABELS.length];
        final long[] cacheAt = new long[MarketData.RANGE_LABELS.length];
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ExecutorService pool = Executors.newFixedThreadPool(4);
    private final List<Card> cards = new ArrayList<>();
    private final Button[] rangeBtns = new Button[MarketData.RANGE_LABELS.length];
    private LinearLayout body;
    private ScrollView scroll;
    private TextView footer;
    private int range;
    private int unlockStamp = -1;
    private int generation;
    private int pending;
    private int okCount;
    private int dailyCount;
    private String firstError = "";
    private boolean visible;

    private final Runnable autoRefresh = new Runnable() {
        @Override
        public void run() {
            if (!visible) return;
            load();
            handler.postDelayed(this, 60000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        range = Prefs.getInt(this, "marketRange", 0);
        if (range < 0 || range >= MarketData.RANGE_LABELS.length) range = 0;

        scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 18);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        root.addView(Ui.topBar(this, "Market"), Ui.full(this, 0));

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout ranges = new LinearLayout(this);
        ranges.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < rangeBtns.length; i++) {
            final int idx = i;
            Button rb = Ui.button(this, MarketData.RANGE_LABELS[i], false);
            rb.setTextSize(14);
            rb.setMinHeight(Ui.dp(this, 40));
            rb.setMinimumHeight(Ui.dp(this, 40));
            rb.setMinWidth(0);
            rb.setMinimumWidth(0);
            rb.setPadding(Ui.dp(this, 18), 0, Ui.dp(this, 18), 0);
            rb.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    range = idx;
                    Prefs.putInt(MarketActivity.this, "marketRange", idx);
                    paintRanges();
                    // The buttons up top set every card at once.
                    for (Card c : cards) {
                        c.r = idx;
                        paintTabs(c);
                    }
                    load();
                }
            });
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, Ui.dp(this, 40));
            rp.rightMargin = Ui.dp(this, 8);
            ranges.addView(rb, rp);
            rangeBtns[i] = rb;
        }
        hs.addView(ranges);
        root.addView(hs, Ui.full(this, 14));

        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        root.addView(body, Ui.full(this, 0));

        footer = Ui.text(this, "", 12, Ui.SUB);
        root.addView(footer, Ui.full(this, 16));

        Button refresh = Ui.button(this, "Refresh", false);
        refresh.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                load();
            }
        });
        root.addView(refresh, Ui.full(this, 12));

        setContentView(scroll);
        Bg.apply(this, scroll);
        paintRanges();
        rebuild();
    }

    private int unlockCount() {
        return MarketData.list(this, "treeOwned", "").size();
    }

    /** Rebuilds the list of cards from the saved choices. */
    private void rebuild() {
        body.removeAllViews();
        cards.clear();

        body.addView(Ui.heading(this, "Tools"), Ui.full(this, 18));
        body.addView(tool("My portfolio", "m_portfolio"), Ui.full(this, 10));
        body.addView(tool("Paper trading", "m_paper"), Ui.full(this, 10));
        final boolean rated = Tree.owned(this, "m_rating");
        Ui.Row scan = Ui.row(this, "Setup scanner", rated ? "Open" : "Locked");
        scan.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Tree.owned(MarketActivity.this, "m_rating")) {
                    startActivity(new android.content.Intent(MarketActivity.this,
                            ScanActivity.class));
                } else {
                    Toast.makeText(MarketActivity.this, "Unlock Setup rating on the Market "
                            + "branch of the skill tree.", Toast.LENGTH_LONG).show();
                }
            }
        });
        body.addView(scan.view, Ui.full(this, 10));
        Ui.Row trainer = Ui.row(this, "Replay trainer review", "Open");
        trainer.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new android.content.Intent(MarketActivity.this,
                        TrainerActivity.class));
            }
        });
        body.addView(trainer.view, Ui.full(this, 10));
        body.addView(tool("Price alerts", "m_alerts"), Ui.full(this, 10));
        body.addView(tool("Economic calendar", "m_econ"), Ui.full(this, 10));
        body.addView(weekRow(), Ui.full(this, 10));
        body.addView(tool("Chart school", "m_school"), Ui.full(this, 10));

        body.addView(Ui.heading(this, "Indexes"), Ui.full(this, 24));
        Button theory = Ui.button(this, Tree.owned(this, "m_rating") ? "Market Theory: today's "
                + "read on the market" : "Market Theory (unlock Setup rating first)", true);
        theory.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Tree.owned(MarketActivity.this, "m_rating")) {
                    startActivity(new android.content.Intent(MarketActivity.this,
                            TheoryActivity.class));
                } else {
                    Toast.makeText(MarketActivity.this, "Unlock Setup rating on the Market "
                            + "branch of the skill tree.", Toast.LENGTH_LONG).show();
                }
            }
        });
        body.addView(theory, Ui.full(this, 10));
        Button heat = Ui.button(this, "S&P 500 heat map", false);
        heat.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new android.content.Intent(MarketActivity.this,
                        HeatActivity.class));
            }
        });
        body.addView(heat, Ui.full(this, 10));
        for (MarketData.Sym s : MarketData.INDEXES) addCard(s, true, false);

        body.addView(Ui.heading(this, "More markets"), Ui.full(this, 24));
        List<String> extras = MarketData.list(this, "marketExtras", MarketData.DEFAULT_EXTRAS);
        for (MarketData.Sym s : MarketData.EXTRAS) {
            if (extras.contains(s.symbol)) addCard(s, false, false);
        }
        Button choose = Ui.button(this, "Choose markets", false);
        choose.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                chooseExtras();
            }
        });
        body.addView(choose, Ui.full(this, 10));

        body.addView(Ui.heading(this, "My watchlist"), Ui.full(this, 24));
        List<String> watch = MarketData.list(this, "marketWatch", "");
        if (watch.isEmpty()) {
            body.addView(Ui.text(this, "Add any stock, ETF or crypto ticker, like AAPL, SPY "
                    + "or ETH-USD.", 13, Ui.SUB), Ui.full(this, 8));
        }
        for (String t : watch) addCard(new MarketData.Sym(t, t, null), false, true);
        Button add = Ui.button(this, "+  Add or look up a ticker", false);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                addTicker();
            }
        });
        body.addView(add, Ui.full(this, 10));
        if (!watch.isEmpty()) {
            body.addView(Ui.text(this, "Tap any card for the full chart. Hold a watchlist "
                            + "card to remove it.", 12, Ui.SUB),
                    Ui.full(this, 6));
        }

        body.addView(Ui.heading(this, "Show the three indexes"), Ui.full(this, 24));
        body.addView(toggle("On the home screen", "marketHome"), Ui.full(this, 10));
        body.addView(toggle("On the alarm screen", "marketRing"), Ui.full(this, 10));
    }

    /** A row that opens an unlockable tool, or points to the skill tree if it's locked. */
    private View tool(String title, final String nodeId) {
        final boolean owned = Tree.owned(this, nodeId);
        Ui.Row row = Ui.row(this, title, owned ? "Open" : "Locked");
        row.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Tree.owned(MarketActivity.this, nodeId)) {
                    startActivity(new android.content.Intent(MarketActivity.this,
                            Tree.screen(nodeId)));
                } else {
                    Toast.makeText(MarketActivity.this, "Unlock this on the Market branch "
                            + "of the skill tree.", Toast.LENGTH_LONG).show();
                    startActivity(new android.content.Intent(MarketActivity.this,
                            TreeActivity.class));
                }
            }
        });
        return row.view;
    }

    /** Opens Week ahead, which comes with the Economic calendar unlock. */
    private View weekRow() {
        boolean owned = Tree.owned(this, "m_econ");
        java.util.Calendar now = java.util.Calendar.getInstance();
        int mon = Econ.weekStart(now);
        Ui.Row row = Ui.row(this, "Week ahead", owned
                ? Econ.rating(Econ.level(Econ.between(mon, Econ.addDays(mon, 4))))
                : "Locked");
        row.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Tree.owned(MarketActivity.this, "m_econ")) {
                    startActivity(new android.content.Intent(MarketActivity.this,
                            WeekActivity.class));
                } else {
                    Toast.makeText(MarketActivity.this, "Week ahead comes with the "
                            + "Economic calendar on the Market branch of the skill tree.",
                            Toast.LENGTH_LONG).show();
                    startActivity(new android.content.Intent(MarketActivity.this,
                            TreeActivity.class));
                }
            }
        });
        return row.view;
    }

    private View toggle(String title, final String key) {
        final Ui.Row row = Ui.row(this, title, Prefs.getInt(this, key, 1) == 1 ? "On" : "Off");
        row.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int now = Prefs.getInt(MarketActivity.this, key, 1) == 1 ? 0 : 1;
                Prefs.putInt(MarketActivity.this, key, now);
                row.value.setText(now == 1 ? "On" : "Off");
            }
        });
        return row.view;
    }

    private void addCard(final MarketData.Sym sym, boolean big, final boolean removable) {
        final Card c = new Card();
        c.sym = sym;
        c.r = range;

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this, 22));
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 12));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.BOTTOM);
        TextView name = Ui.text(this, sym.name, 16, Ui.SUB);
        name.setTypeface(Ui.medium());
        head.addView(name, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        c.change = Ui.text(this, "", 14, Ui.SUB);
        head.addView(c.change);
        card.addView(head);

        c.value = Ui.text(this, "Loading...", big ? 30 : 24, Ui.TEXT);
        c.value.setTypeface(Ui.light());
        card.addView(c.value);

        c.chart = new ChartView(this);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, big ? 140 : 104));
        cp.topMargin = Ui.dp(this, 8);
        card.addView(c.chart, cp);

        // The ranges, small, under the chart: swipe the chart or tap one.
        LinearLayout tabRow = new LinearLayout(this);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        c.tabs = new TextView[MarketData.RANGE_LABELS.length];
        for (int i = 0; i < c.tabs.length; i++) {
            final int idx = i;
            TextView t = Ui.text(this, MarketData.RANGE_LABELS[i], 12, Ui.SUB);
            t.setGravity(Gravity.CENTER);
            t.setPadding(Ui.dp(this, 9), Ui.dp(this, 5), Ui.dp(this, 9), Ui.dp(this, 5));
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (idx != c.r) setRange(c, idx, idx > c.r ? 1 : -1);
                }
            });
            LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
            tp.rightMargin = Ui.dp(this, 2);
            tabRow.addView(t, tp);
            c.tabs[i] = t;
        }
        card.addView(tabRow, Ui.full(this, 4));
        paintTabs(c);

        c.range = Ui.text(this, "", 12, Ui.SUB);
        card.addView(c.range, Ui.full(this, 4));

        // Tap a card to open that chart on its own screen.
        card.setBackground(Ui.ripple(this, Ui.card(this, 22), 22));
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new android.content.Intent(MarketActivity.this,
                        ChartActivity.class)
                        .putExtra("symbol", sym.symbol)
                        .putExtra("name", sym.name)
                        .putExtra("fred", sym.fred)
                        .putExtra("range", c.r));
            }
        });
        final LinearLayout cardView = card;
        c.chart.listener = new ChartView.Listener() {
            @Override
            public boolean canGo(int dir) {
                int to = c.r + dir;
                return to >= 0 && to < MarketData.RANGE_LABELS.length;
            }

            @Override
            public void swipe(int dir) {
                setRange(c, c.r + dir, dir);
            }

            @Override
            public void tap() {
                cardView.performClick();
            }

            @Override
            public void hold() {
                if (removable) cardView.performLongClick();
            }
        };
        if (removable) {
            card.setOnLongClickListener(new View.OnLongClickListener() {
                @Override
                public boolean onLongClick(View v) {
                    confirmRemove(sym.symbol);
                    return true;
                }
            });
        }
        body.addView(card, Ui.full(this, 12));
        cards.add(c);
    }

    private void chooseExtras() {
        final List<String> current = MarketData.list(this, "marketExtras",
                MarketData.DEFAULT_EXTRAS);
        final String[] names = new String[MarketData.EXTRAS.length];
        final boolean[] checked = new boolean[names.length];
        for (int i = 0; i < names.length; i++) {
            names[i] = MarketData.EXTRAS[i].name;
            checked[i] = current.contains(MarketData.EXTRAS[i].symbol);
        }
        new AlertDialog.Builder(this)
                .setTitle("Choose markets")
                .setMultiChoiceItems(names, checked,
                        new DialogInterface.OnMultiChoiceClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which, boolean on) {
                                checked[which] = on;
                            }
                        })
                .setPositiveButton("Done", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        List<String> out = new ArrayList<>();
                        for (int i = 0; i < checked.length; i++) {
                            if (checked[i]) out.add(MarketData.EXTRAS[i].symbol);
                        }
                        MarketData.saveList(MarketActivity.this, "marketExtras", out);
                        rebuild();
                        load();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void addTicker() {
        final EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        input.setHint("AAPL, SPY, ETH-USD ...");
        LinearLayout wrap = new LinearLayout(this);
        int pad = Ui.dp(this, 20);
        wrap.setPadding(pad, Ui.dp(this, 8), pad, 0);
        wrap.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
                .setTitle("Add a ticker")
                .setView(wrap)
                .setPositiveButton("Add", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String t = MarketData.clean(input.getText().toString());
                        if (t == null) {
                            Toast.makeText(MarketActivity.this,
                                    "That doesn't look like a ticker symbol.",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        List<String> watch = MarketData.list(MarketActivity.this,
                                "marketWatch", "");
                        if (!watch.contains(t)) watch.add(t);
                        MarketData.saveList(MarketActivity.this, "marketWatch", watch);
                        rebuild();
                        load();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmRemove(final String symbol) {
        new AlertDialog.Builder(this)
                .setMessage("Remove " + symbol + " from your watchlist?")
                .setPositiveButton("Remove", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        List<String> watch = MarketData.list(MarketActivity.this,
                                "marketWatch", "");
                        watch.remove(symbol);
                        MarketData.saveList(MarketActivity.this, "marketWatch", watch);
                        rebuild();
                        load();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        // Coming back from another screen: pick up unlocks and line color changes.
        if (body != null && unlockStamp != unlockCount()) {
            unlockStamp = unlockCount();
            rebuild();
        }
        handler.removeCallbacks(autoRefresh);
        handler.post(autoRefresh);
    }

    @Override
    protected void onPause() {
        visible = false;
        handler.removeCallbacks(autoRefresh);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        pool.shutdownNow();
        super.onDestroy();
    }

    private void paintRanges() {
        for (int i = 0; i < rangeBtns.length; i++) {
            boolean on = i == range;
            rangeBtns[i].setBackground(on ? Ui.gold(this, 20)
                    : Ui.ripple(this, Ui.card(this, 20), 20));
            rangeBtns[i].setTextColor(on ? Ui.ON_ACCENT : Ui.TEXT);
        }
    }

    private void paintTabs(Card c) {
        for (int i = 0; i < c.tabs.length; i++) {
            boolean on = i == c.r;
            c.tabs[i].setTextColor(on ? Ui.ON_ACCENT : Ui.SUB);
            c.tabs[i].setBackground(on ? Ui.gold(this, 12) : null);
        }
    }

    /**
     * Moves one card to another range. dir is the way it moved (+1 longer, -1 shorter), so
     * the new line slides in from the matching side. A recent copy is used if there is one.
     */
    private void setRange(final Card c, final int r, final int dir) {
        if (r < 0 || r >= MarketData.RANGE_LABELS.length) return;
        c.r = r;
        paintTabs(c);
        c.chart.slideFrom = dir;
        if (c.cache[r] != null && System.currentTimeMillis() - c.cacheAt[r] < 60000) {
            show(c, c.cache[r], r);
            return;
        }
        c.range.setText("Loading " + MarketData.RANGE_LABELS[r] + "...");
        final int gen = generation;
        try {
            pool.execute(new Runnable() {
                @Override
                public void run() {
                    final MarketData.Series s = MarketData.fetch(c.sym, r);
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (gen != generation || c.r != r) return;
                            c.chart.slideFrom = dir;
                            show(c, s, r);
                        }
                    });
                }
            });
        } catch (Exception e) {
            // Screen is closing.
        }
    }

    private void load() {
        final int gen = ++generation;
        final int r = range;
        pending = cards.size();
        okCount = 0;
        dailyCount = 0;
        firstError = "";
        footer.setText("Loading...");
        for (final Card c : new ArrayList<>(cards)) {
            try {
                pool.execute(new Runnable() {
                    @Override
                    public void run() {
                        final int cr = c.r;
                        final MarketData.Series s = MarketData.fetch(c.sym, cr);
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (gen != generation) return;
                                if (c.r == cr) show(c, s, cr);
                                pending--;
                                if (pending <= 0) paintFooter(r);
                            }
                        });
                    }
                });
            } catch (Exception e) {
                // Screen is closing.
            }
        }
    }

    private void show(Card c, MarketData.Series s, int r) {
        if (!s.ok()) {
            if (firstError.isEmpty()) firstError = s.error;
            c.value.setText("No data");
            c.change.setText("");
            c.range.setText("");
            c.chart.setData(new double[0], Double.NaN, Ui.SUB);
            return;
        }
        okCount++;
        if (!s.live) dailyCount++;
        c.cache[r] = s;
        c.cacheAt[r] = System.currentTimeMillis();
        c.value.setText(MarketData.fmt(s.last));
        int color = Ui.SUB;
        if (!Double.isNaN(s.prev) && s.prev != 0) {
            color = s.change() >= 0 ? MarketData.UP : MarketData.DOWN;
        }
        c.change.setText(MarketData.changeText(s));
        c.change.setTextColor(color);
        c.range.setText("Low " + MarketData.fmt(s.low) + "   •   High "
                + MarketData.fmt(s.high));
        c.chart.setData(s.values, r == 0 && s.live ? s.prev : Double.NaN,
                MarketData.lineColor(this, color));
    }

    private void paintFooter(int r) {
        StringBuilder sb = new StringBuilder();
        if (okCount == 0) {
            sb.append(MarketData.netOff
                    ? "Internet is switched off for this app. Turn it on in Menu, Settings "
                    + "to load market data."
                    : "Couldn't load market data. Check your internet connection and tap "
                    + "Refresh.");
            if (!firstError.isEmpty()) sb.append(" (Details: ").append(firstError).append(")");
        } else {
            sb.append("Updated ").append(DateFormat.getTimeFormat(this).format(new Date()))
                    .append(". Data from Yahoo Finance; it can run a few minutes behind. "
                            + "Change is versus the ")
                    .append(r == 0 ? "previous close. " : "start of the period. ");
            if (dailyCount > 0) {
                sb.append("Live data was unavailable for some indexes, so those show daily "
                        + "closing values from the St. Louis Fed. ");
            }
            sb.append("For information only, not investment advice.");
        }
        footer.setText(sb.toString());
    }

    /** Simple line chart with a soft fill under the line. */
    static final class ChartView extends View {
        private double[] values = new double[0];
        private double baseline = Double.NaN;
        private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final Path area = new Path();
        private final Paint gauge = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF pill = new android.graphics.RectF();
        private int color = Ui.SUB;

        /** Swiping: the card decides what a swipe, a tap and a long press do. */
        interface Listener {
            boolean canGo(int dir);

            void swipe(int dir);

            void tap();

            void hold();
        }

        Listener listener;
        /** Set before new data arrives to slide it in: +1 from the right, -1 from the left. */
        int slideFrom;
        private float offset, downX, downY;
        private boolean dragging, moved, held;
        private android.animation.ValueAnimator anim;
        private final float slop;
        private final Runnable holdCheck = new Runnable() {
            @Override
            public void run() {
                if (!moved && listener != null) {
                    held = true;
                    listener.hold();
                }
            }
        };

        private void animateTo(float to, long ms, final Runnable then) {
            if (anim != null) anim.cancel();
            anim = android.animation.ValueAnimator.ofFloat(offset, to);
            anim.setDuration(ms);
            anim.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
            anim.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(android.animation.ValueAnimator a) {
                    offset = (Float) a.getAnimatedValue();
                    invalidate();
                }
            });
            if (then != null) {
                anim.addListener(new android.animation.AnimatorListenerAdapter() {
                    boolean cancelled;

                    @Override
                    public void onAnimationCancel(android.animation.Animator a) {
                        cancelled = true;
                    }

                    @Override
                    public void onAnimationEnd(android.animation.Animator a) {
                        if (!cancelled) then.run();
                    }
                });
            }
            anim.start();
        }

        @Override
        public boolean onTouchEvent(android.view.MotionEvent e) {
            if (listener == null) return super.onTouchEvent(e);
            switch (e.getActionMasked()) {
                case android.view.MotionEvent.ACTION_DOWN:
                    downX = e.getX();
                    downY = e.getY();
                    dragging = moved = held = false;
                    postDelayed(holdCheck, 500);
                    return true;
                case android.view.MotionEvent.ACTION_MOVE: {
                    float dx = e.getX() - downX, dy = e.getY() - downY;
                    if (!dragging && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.3f) {
                        // Sideways: this is ours, stop the page from scrolling.
                        dragging = moved = true;
                        removeCallbacks(holdCheck);
                        getParent().requestDisallowInterceptTouchEvent(true);
                        if (anim != null) anim.cancel();
                    } else if (!dragging && Math.abs(dy) > slop) {
                        moved = true;
                        removeCallbacks(holdCheck);
                    }
                    if (dragging) {
                        // Swipe left for a longer range; at either end it only gives a little.
                        int dir = dx < 0 ? 1 : -1;
                        offset = listener.canGo(dir) ? dx : dx * 0.2f;
                        invalidate();
                    }
                    return true;
                }
                case android.view.MotionEvent.ACTION_UP: {
                    removeCallbacks(holdCheck);
                    if (dragging) {
                        float dx = e.getX() - downX;
                        final int dir = dx < 0 ? 1 : -1;
                        if (Math.abs(dx) > getWidth() * 0.18f && listener.canGo(dir)) {
                            animateTo(-dir * getWidth(), 140, new Runnable() {
                                @Override
                                public void run() {
                                    values = new double[0];
                                    offset = 0;
                                    listener.swipe(dir);
                                }
                            });
                        } else {
                            animateTo(0, 180, null);
                        }
                    } else if (!moved && !held) {
                        listener.tap();
                    }
                    dragging = false;
                    return true;
                }
                case android.view.MotionEvent.ACTION_CANCEL:
                    removeCallbacks(holdCheck);
                    if (dragging) animateTo(0, 180, null);
                    dragging = false;
                    return true;
                default:
                    return true;
            }
        }

        ChartView(Context c) {
            super(c);
            slop = android.view.ViewConfiguration.get(c).getScaledTouchSlop();
            line.setStyle(Paint.Style.STROKE);
            line.setStrokeWidth(Ui.dp(c, 1.5f));
            line.setStrokeJoin(Paint.Join.ROUND);
            line.setStrokeCap(Paint.Cap.ROUND);
            fill.setStyle(Paint.Style.FILL);
            base.setStyle(Paint.Style.STROKE);
            base.setStrokeWidth(Ui.dp(c, 1));
            base.setColor(0x55FFFFFF);
            base.setPathEffect(new DashPathEffect(
                    new float[]{Ui.dp(c, 4), Ui.dp(c, 4)}, 0));
        }

        /** @param baseline value to draw as a dashed reference line, or NaN for none */
        void setData(double[] v, double baseline, int color) {
            this.values = v == null ? new double[0] : v;
            this.baseline = baseline;
            this.color = color;
            if (slideFrom != 0 && getWidth() > 0 && this.values.length >= 2) {
                offset = slideFrom * getWidth() * 0.6f;
                animateTo(0, 240, null);
            }
            slideFrom = 0;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            int n = values.length;
            float w = getWidth();
            float h = getHeight();
            if (n < 2 || w <= 0 || h <= 0) return;

            double min = Double.MAX_VALUE;
            double max = -Double.MAX_VALUE;
            for (double v : values) {
                if (v < min) min = v;
                if (v > max) max = v;
            }
            if (!Double.isNaN(baseline)) {
                if (baseline < min) min = baseline;
                if (baseline > max) max = baseline;
            }
            double span = max - min;
            if (span <= 0) span = 1;
            float padY = Ui.dp(getContext(), 6);
            float usable = h - 2 * padY;
            // Sliding: the line follows your finger and fades as it leaves.
            int layer = -1;
            if (offset != 0) {
                int alpha = (int) (255 * Math.max(0f, 1 - Math.abs(offset) / w));
                layer = cv.saveLayerAlpha(0, 0, w, h, alpha);
                cv.translate(offset, 0);
            }

            path.reset();
            area.reset();
            for (int i = 0; i < n; i++) {
                float x = w * i / (float) (n - 1);
                float y = padY + (float) (usable * (1 - (values[i] - min) / span));
                if (i == 0) {
                    path.moveTo(x, y);
                    area.moveTo(x, h);
                    area.lineTo(x, y);
                } else {
                    path.lineTo(x, y);
                    area.lineTo(x, y);
                }
            }
            area.lineTo(w, h);
            area.close();

            fill.setShader(new LinearGradient(0, 0, 0, h, (color & 0x00FFFFFF) | 0x55000000,
                    color & 0x00FFFFFF, Shader.TileMode.CLAMP));
            cv.drawPath(area, fill);

            if (!Double.isNaN(baseline)) {
                float y = padY + (float) (usable * (1 - (baseline - min) / span));
                Path p = new Path();
                p.moveTo(0, y);
                p.lineTo(w, y);
                cv.drawPath(p, base);
            }

            line.setColor(color);
            cv.drawPath(path, line);

            // The gauge: see-through bars at the high, the middle and the low, each with its
            // price, so you can tell at a glance where the line sits in its range.
            double hi = -Double.MAX_VALUE, lo = Double.MAX_VALUE;
            for (double v : values) {
                if (v > hi) hi = v;
                if (v < lo) lo = v;
            }
            if (hi > lo) {
                double[] lv = {hi, (hi + lo) / 2, lo};
                float bar = Ui.dp(getContext(), 3);
                float ts = Ui.dp(getContext(), 10);
                gauge.setTextSize(ts);
                for (int k = 0; k < 3; k++) {
                    float y = padY + (float) (usable * (1 - (lv[k] - min) / span));
                    gauge.setStyle(Paint.Style.FILL);
                    gauge.setColor(k == 1 ? 0x20FFFFFF : 0x30FFFFFF);
                    cv.drawRect(0, y - bar / 2, w, y + bar / 2, gauge);
                    String t = MarketData.fmt(lv[k]);
                    float tw = gauge.measureText(t);
                    // High's price hangs under its bar, low's sits on top, middle's is centered.
                    float ty = k == 0 ? y + bar + ts : k == 2 ? y - bar - ts * 0.25f
                            : y + ts * 0.36f;
                    float px = Ui.dp(getContext(), 5);
                    gauge.setColor(0x99000000);
                    // On the left, over the oldest prices, so the newest stay clear.
                    pill.set(0, ty - ts, tw + 2 * px, ty + ts * 0.32f);
                    cv.drawRoundRect(pill, px, px, gauge);
                    gauge.setColor(0xD9FFFFFF);
                    cv.drawText(t, px, ty, gauge);
                }
            }
            if (layer >= 0) cv.restoreToCount(layer);
        }
    }
}
