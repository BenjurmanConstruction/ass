package app.easywake;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/**
 * One chart, full screen, either way up (turn the phone sideways to see more). Candles,
 * hollow candles, line or area; volume; VWAP and the 9 / 20 / 50 / 200 averages; pre and
 * post market. Pinch to zoom, drag to scroll back, double-tap to jump to now, press and hold
 * for the crosshair. FullChart does the drawing.
 */
public class FullChartActivity extends Activity {
    private String symbol, name;
    private final FullChart.State st = new FullChart.State();
    private ChartView chart;
    private TextView title, status;
    private final TextView[] barChips = new TextView[MarketData.BAR_LABELS.length];
    private TextView extChip, typeChip, indChip, rateChip, linesChip;
    /** The setup rating comes with the "m_rating" unlock in the skill tree. */
    private boolean unlocked;
    /** The ticker to go back to if the one just typed in can't be loaded. */
    private String prevSymbol;
    private Rating.Result[] rates;
    private int rateToken;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int loadToken;
    private boolean paused;
    private float d;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        symbol = getIntent().getStringExtra("symbol");
        name = getIntent().getStringExtra("name");
        if (symbol == null) {
            finish();
            return;
        }
        if (name == null) name = symbol;
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        d = getResources().getDisplayMetrics().density;
        // "fcBar2": the list gained a 30m button, so older saved choices shift along by one.
        int savedBar = Prefs.getInt(this, "fcBar2", -1);
        if (savedBar < 0) {
            int old = Prefs.getInt(this, "fcBar", 1);
            savedBar = old >= 3 ? old + 1 : old;
        }
        st.bar = clampInt(savedBar, 0, MarketData.BAR_LABELS.length - 1);
        st.type = clampInt(Prefs.getInt(this, "fcType", FullChart.CANDLES), 0, 3);
        st.ind = Prefs.getInt(this, "fcInd", FullChart.VOL | FullChart.VWAP);
        // The volume tags were in the way and the free feed's volume isn't good enough for
        // them: switched off once for everyone. They can be put back from Indicators.
        if (Prefs.getInt(this, "fcVolTagsOff", 0) == 0) {
            st.ind &= ~FullChart.VOLREAD;
            Prefs.putInt(this, "fcInd", st.ind);
            Prefs.putInt(this, "fcVolTagsOff", 1);
        }
        st.ext = Prefs.getInt(this, "fcExt", 1) == 1;
        st.topPad = 46 * d;
        unlocked = Tree.owned(this, "m_rating");
        st.showRate = unlocked && Prefs.getInt(this, "fcRate", 1) == 1;
        st.rateSel = clampInt(Prefs.getInt(this, "fcRateTf", Rating.DEFAULT_TF), 0,
                Rating.TF.length - 1);
        loadLines();
        RateTools.init(this);
        st.showRateLine = unlocked && Prefs.getInt(this, "fcRateLine", 0) == 1;

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(FullChart.BG);
        chart = new ChartView(this);
        root.addView(chart, new FrameLayout.LayoutParams(-1, -1));
        root.addView(topBar(), new FrameLayout.LayoutParams(-1, (int) (46 * d)));
        status = new TextView(this);
        status.setTextColor(0xFFB0B8C2);
        status.setTextSize(14);
        status.setGravity(Gravity.CENTER);
        status.setText("Loading " + symbol + "...");
        root.addView(status, new FrameLayout.LayoutParams(-1, -2, Gravity.CENTER));
        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(-2, (int) (44 * d),
                Gravity.BOTTOM | Gravity.LEFT);
        rlp.leftMargin = (int) (8 * d);
        rlp.bottomMargin = (int) (30 * d);
        root.addView(replayControls(), rlp);
        setContentView(root);
        hideBars();
        paintChips();
        load(true);
        loadRatings();
    }

    private static int clampInt(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    // ------------------------------------------------------------------ the bar on top

    private View topBar() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(0xF0161B22);
        TextView back = chip("←", false);
        back.setTextSize(20);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        bar.addView(back);
        title = new TextView(this);
        title.setTextColor(0xFFFFFFFF);
        title.setTextSize(15);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setSingleLine(true);
        title.setPadding((int) (4 * d), 0, (int) (10 * d), 0);
        title.setText(symbol);
        title.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                typeTicker();
            }
        });
        bar.addView(title);
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        chips.setOrientation(LinearLayout.HORIZONTAL);
        chips.setGravity(Gravity.CENTER_VERTICAL);
        TextView find = chip("Ticker \u270e", false);
        find.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                typeTicker();
            }
        });
        chips.addView(find);
        TextView watch = chip("Watchlist \u25be", false);
        watch.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickWatch();
            }
        });
        chips.addView(watch);
        for (int i = 0; i < barChips.length; i++) {
            final int k = i;
            barChips[i] = chip(MarketData.BAR_LABELS[i], false);
            barChips[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (st.bar == k) return;
                    st.bar = k;
                    Prefs.putInt(FullChartActivity.this, "fcBar2", k);
                    loadLines();
                    paintChips();
                    load(true);
                }
            });
            chips.addView(barChips[i]);
        }
        extChip = chip("Pre/Post", false);
        extChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!MarketData.intraday(st.bar)) {
                    status("Pre and post market show on 1m, 5m, 15m and 1h charts.", 2500);
                    return;
                }
                st.ext = !st.ext;
                Prefs.putInt(FullChartActivity.this, "fcExt", st.ext ? 1 : 0);
                paintChips();
                load(false);
            }
        });
        chips.addView(extChip);
        typeChip = chip("Candles ▾", false);
        typeChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickType();
            }
        });
        chips.addView(typeChip);
        indChip = chip("Indicators ▾", false);
        indChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickIndicators();
            }
        });
        chips.addView(indChip);
        rateChip = chip("Rating", false);
        rateChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (unlocked) rateHub();
                else locked();
            }
        });
        chips.addView(rateChip);
        linesChip = chip("Lines", false);
        linesChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                editLines();
            }
        });
        chips.addView(linesChip);
        tradeChip = chip("Trade", false);
        tradeChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tradeMenu();
            }
        });
        chips.addView(tradeChip);
        replayChip = chip("Replay", false);
        replayChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (st.n() < 2) status("The chart is still loading.", 2000);
                else replayMenu();
            }
        });
        chips.addView(replayChip);
        hs.addView(chips);
        bar.addView(hs, new LinearLayout.LayoutParams(0, -1, 1));
        return bar;
    }

    private TextView chip(String text, boolean on) {
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(13);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setGravity(Gravity.CENTER);
        t.setPadding((int) (11 * d), (int) (6 * d), (int) (11 * d), (int) (6 * d));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins((int) (3 * d), 0, (int) (3 * d), 0);
        t.setLayoutParams(lp);
        paintChip(t, on);
        return t;
    }

    private void paintChip(TextView t, boolean on) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(14 * d);
        g.setColor(on ? 0xFF2F81F7 : 0xFF242B35);
        t.setBackground(g);
        t.setTextColor(on ? 0xFFFFFFFF : 0xFFC9D1D9);
    }

    private void paintChips() {
        for (int i = 0; i < barChips.length; i++) paintChip(barChips[i], i == st.bar);
        paintChip(extChip, st.ext && MarketData.intraday(st.bar));
        extChip.setAlpha(MarketData.intraday(st.bar) ? 1 : 0.45f);
        typeChip.setText(FullChart.TYPES[st.type] + " ▾");
        paintChip(typeChip, false);
        int on = Integer.bitCount(st.ind & 63);
        indChip.setText(on == 0 ? "Indicators ▾" : "Indicators (" + on + ") ▾");
        paintChip(indChip, false);
        paintChip(rateChip, false);
        if (!unlocked) {
            rateChip.setText("Rating \uD83D\uDD12");
        } else if (rates == null) {
            rateChip.setText("Rating");
        } else {
            int sc = Rating.summarize(rates, st.rateSel).score;
            rateChip.setText("Rating " + Rating.signed(sc));
            rateChip.setTextColor(sc >= 25 ? FullChart.UP : sc <= -25 ? FullChart.DOWN
                    : 0xFFC9D1D9);
        }
        int lines = 0;
        if (st.userLines != null) {
            for (double v : st.userLines) if (!Double.isNaN(v)) lines++;
        }
        linesChip.setText(lines == 0 ? "Lines" : "Lines (" + lines + ")");
        paintChip(linesChip, false);
    }

    // ------------------------------------------------------------------ rating and levels

    private void locked() {
        new AlertDialog.Builder(this).setTitle("Locked")
                .setMessage("The setup rating comes with \"Setup rating\" on the Market "
                        + "branch of the skill tree.")
                .setPositiveButton("Open skill tree", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        startActivity(new android.content.Intent(FullChartActivity.this,
                                TreeActivity.class));
                    }
                }).setNegativeButton("Not now", null).show();
    }

    /** Rates weekly first, then each timeframe down to the chosen one, filling the strip in. */
    private void loadRatings() {
        if (!unlocked || MarketData.netOff) return;
        final int token = ++rateToken;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Rating.Result[] out = rates == null ? new Rating.Result[Rating.TF.length]
                        : rates.clone();
                final int sel = st.rateSel;
                MarketData.Series hourly = null;
                for (int i = 0; i <= sel; i++) {
                    if (token != rateToken || isFinishing()) return;
                    MarketData.Series s;
                    if (Rating.TF_INTERVAL[i].equals("60m")) {
                        // One download feeds both the 4 hour and the 1 hour.
                        if (hourly == null) {
                            hourly = MarketData.fetchInterval(symbol, "60m", Rating.TF_RANGE[i]);
                        }
                        s = i == Rating.TF_4H ? Rating.fourHour(hourly) : hourly;
                    } else {
                        s = MarketData.fetchInterval(symbol, Rating.TF_INTERVAL[i],
                                Rating.TF_RANGE[i]);
                    }
                    out[i] = Rating.rate(s, Rating.vwapOk(i));
                    final Rating.Result[] snap = out.clone();
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (token != rateToken || isFinishing()) return;
                            rates = snap;
                            st.rates = snap;
                            paintChips();
                            chart.invalidate();
                        }
                    });
                }
            }
        }).start();
        handler.removeCallbacks(rateRefresh);
        handler.postDelayed(rateRefresh, 120000);
    }

    private final Runnable rateRefresh = new Runnable() {
        @Override
        public void run() {
            if (!paused) loadRatings();
        }
    };

    private static void reasons(StringBuilder sb, Rating.Result r) {
        for (String x : r.up) sb.append("  \u25b2 ").append(x).append('\n');
        for (String x : r.down) sb.append("  \u25bc ").append(x).append('\n');
        for (String x : r.notes) sb.append("  \u2022 ").append(x).append('\n');
    }

    /** Opens whichever rating view was used last: just this chart's timeframe, or top-down. */
    private void showRating() {
        // In a replay only the chart's own timeframe is rated: the others would show the future.
        if (replayFull == null && Prefs.getInt(this, "fcRateView", 0) == 1) showTopDown();
        else showThisTf();
    }

    // ------------------------------------------------------------------ rating: the menu

    private MarketData.Series benchS;
    private int benchBar = -1;
    private long benchAt;
    private int histToken;

    /** Whether VWAP counts on the timeframe on screen. */
    private boolean vwNow() {
        int tf = Rating.tfOf(MarketData.BAR_LABELS[st.bar]);
        return MarketData.intraday(st.bar) && (tf < 0 || Rating.vwapOk(tf));
    }

    /** The market's bars for this timeframe, when they're loaded and fair to use. */
    private MarketData.Series benchNow() {
        return replayFull == null && benchBar == st.bar && RateTools.hasBench(symbol)
                ? benchS : null;
    }

    /** The rating of the chart on screen, regular hours only, weighed against the market. */
    private Rating.Result rateNow() {
        return Rating.rate(Rating.regularOnly(st.s), vwNow(), benchNow(), RateTools.BENCH);
    }

    private String marketWarning(Rating.Result r) {
        MarketData.Series b = benchNow();
        if (b == null) return "";
        return Rating.marketWarning(r, Rating.rate(b, vwNow()), RateTools.BENCH);
    }

    /** Fetches the market's bars for the timeframe on screen, at most every two minutes. */
    private void loadBench() {
        if (!unlocked || MarketData.netOff || replayFull != null
                || !RateTools.hasBench(symbol)) return;
        final int bar = st.bar;
        long now = System.currentTimeMillis();
        if (benchBar == bar && now - benchAt < 120000) return;
        benchAt = now;
        benchBar = bar;
        benchS = null;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final MarketData.Series s = Rating.regularOnly(
                        MarketData.fetchBars(RateTools.BENCH, bar, false));
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (bar == st.bar && s != null && s.ok()) benchS = s;
                    }
                });
            }
        }).start();
    }

    /**
     * Reads volume at the turns on regular-hours bars and lines the results up with the bars
     * on screen (which may include pre-market and after-hours).
     */
    private VolRead.Out loadVolRead() {
        st.volEv = null;
        st.turns = null;
        if (st.n() < 30) return null;
        if ((st.ind & FullChart.TURNS) != 0) {
            try {
                st.turns = Turns.find(st.s);
            } catch (Throwable t) {
                st.turns = null;
            }
        }
        MarketData.Series reg = Rating.regularOnly(st.s);
        // On a live chart the newest bar is still filling in, so its volume isn't judged.
        int n = st.n();
        long barMs = Math.max(60000L, st.s.times[n - 1] - st.s.times[n - 2]);
        boolean live = replayFull == null && MarketData.intraday(st.bar)
                && System.currentTimeMillis() - st.s.times[n - 1] < barMs;
        VolRead.Out o = VolRead.read(reg, vwNow(), live);
        if (!o.ok) return o;
        java.util.List<VolRead.Ev> out = new java.util.ArrayList<>();
        int k = 0;
        for (VolRead.Ev e : o.events) {
            while (k < st.n() && st.s.times[k] < e.time) k++;
            if (k >= st.n() || st.s.times[k] != e.time) continue;
            VolRead.Ev c = new VolRead.Ev();
            c.bar = k;
            c.kind = e.kind;
            c.time = e.time;
            c.price = e.price;
            c.rel = e.rel;
            c.closePos = e.closePos;
            out.add(c);
        }
        st.volEv = out;
        return o;
    }

    /** What the turn arrows are and how they have done on this chart. */
    private void showTurns() {
        String rec = "";
        try {
            int[] sig = Turns.find(st.s);
            rec = Turns.record(st.s, sig, 5) + "\n" + Turns.record(st.s, sig, 10);
        } catch (Throwable t) {
            rec = "The record couldn't be worked out for this chart.";
        }
        new AlertDialog.Builder(this)
                .setTitle(symbol + "  " + MarketData.BAR_LABELS[st.bar] + " turn arrows")
                .setMessage("A small green arrow under a candle marks a possible bottom, a red "
                        + "one over a candle a possible top. They use price only, no volume. "
                        + "An arrow needs all three on the same candle: price stretched 1.5 "
                        + "candle-sizes or more from its 20 average, RSI past 35 or 65 and "
                        + "turning back, and a close beyond the candle before. They're rare "
                        + "on purpose, and they mark a possible turn, not a sure one.\n\n"
                        + "ON THIS CHART, 5 CANDLES LATER, THEN 10\n" + rec
                        + "\nTurn them off again from the Rating menu or Indicators.")
                .setPositiveButton("Close", null).show();
    }

    /** The volume read in words: the verdict, then the latest turns, newest first. */
    private void showVolRead() {
        VolRead.Out o = loadVolRead();
        StringBuilder sb = new StringBuilder();
        if (o == null || !o.ok) {
            sb.append(o == null ? "The chart is still loading." : o.why + ".");
        } else {
            for (String x : o.up) sb.append("+ ").append(x).append("\n");
            for (String x : o.down) sb.append("\u2212 ").append(x).append("\n");
            for (String x : o.notes) sb.append("\u2022 ").append(x).append("\n");
            sb.append("\nLATEST, NEWEST FIRST\n");
            int shown = 0;
            for (int i = o.events.size() - 1; i >= 0 && shown < 14; i--, shown++) {
                VolRead.Ev e = o.events.get(i);
                sb.append(VolRead.describe(e, stampOf(st.s, e.time, st.bar))).append("\n");
            }
            if (shown == 0) sb.append("No clear turns on the bars loaded.\n");
            sb.append("\nHow to read it: a bounce or rejection on heavy volume is a price "
                    + "somebody defended, so it matters more next time. One on light volume "
                    + "is just a pause and is more likely to be tested again or broken. "
                    + "Heavy means 1.5\u00d7 normal or more, light 0.75\u00d7 or less. On "
                    + "intraday charts normal is the same time of day on earlier days, so "
                    + "the busy open and close aren't flagged every day. On the chart: B is "
                    + "a bounce, R a rejection, V a VWAP test, H a very heavy bar; solid "
                    + "tags are heavy volume, outlined ones light. Regular hours only.");
        }
        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setTitle(symbol + "  " + MarketData.BAR_LABELS[st.bar] + " volume read")
                .setMessage(sb.toString()).setPositiveButton("Close", null).show();
        // How complete is this feed's intraday volume? Compare it with the official daily.
        if (o != null && o.ok && MarketData.intraday(st.bar) && replayFull == null) {
            final String text = sb.toString();
            final String sym = symbol;
            final MarketData.Series intra = Rating.regularOnly(st.s);
            new Thread(new Runnable() {
                @Override
                public void run() {
                    final double[] cov = VolRead.coverage(intra,
                            MarketData.fetchInterval(sym, "1d", "1mo"));
                    handler.post(new Runnable() {
                        @Override
                        public void run() {
                            if (!dlg.isShowing() || cov[1] < 1) return;
                            dlg.setMessage(String.format(Locale.US, "VOLUME CHECK: these "
                                    + "bars add up to %.0f%% of the official daily volume "
                                    + "(%d day%s compared). The rest is the opening and "
                                    + "closing auctions and trades this free feed doesn't "
                                    + "put in its bars. %s\n\n", cov[0] * 100, (int) cov[1],
                                    cov[1] == 1 ? "" : "s", cov[0] >= 0.6 ? "That's enough "
                                    + "to trust heavy against light, since every bar is "
                                    + "compared with the same feed's own normal."
                                    : "That's thin, so treat the heavy and light labels on "
                                    + "this ticker as rough.") + text);
                        }
                    });
                }
            }).start();
        }
    }

    /** Works out the rating at each recent bar for the panel under the chart. */
    private void loadRateLine() {
        if (!st.showRateLine || st.n() < 60) return;
        final MarketData.Series s = st.s;
        final boolean vw = vwNow();
        final int token = ++histToken;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final int[] h = Rating.historyOn(s, vw, 320);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (token != histToken || st.s != s) return;
                        st.rateHist = h;
                        chart.invalidate();
                    }
                });
            }
        }).start();
    }

    /** Everything the rating can do, with the headline of each on its row. */
    private void rateHub() {
        if (st.n() < 2) {
            status("The chart is still loading.", 2000);
            return;
        }
        final String bar = MarketData.BAR_LABELS[st.bar];
        Rating.Result r = rateNow();
        String here = bar + " chart: " + (r.ok ? Rating.label(r.score) + " "
                + Rating.signed(r.score) + "  \u00b7  " + Rating.setup(r) : r.why);
        String top = "Top-down, weekly to " + Rating.TF[st.rateSel];
        if (rates != null && replayFull == null) {
            Rating.Summary sum = Rating.summarize(rates, st.rateSel);
            top += ": " + sum.line + " (" + Rating.signed(sum.score) + ")";
        }
        final String[] items = {here, top,
                "Long-term dip check (for investing)",
                "Track record: has the rating worked on this chart?",
                (st.showRateLine ? "Hide" : "Show") + " the rating history under the chart",
                (st.showRate ? "Hide" : "Show") + " the rating strip",
                "Scan my watchlist for the best setups",
                "Alert me when this rating flips",
                "Weights: what counts for how much",
                "Volume read: bounces and rejections on heavy or light volume",
                ((st.ind & FullChart.TURNS) != 0 ? "Hide" : "Show")
                        + " turn arrows, and how they've done here"};
        new AlertDialog.Builder(this).setTitle(symbol + "  setup rating")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        hideBars();
                        boolean replay = replayFull != null;
                        if (replay && (which == 1 || which == 2 || which == 6 || which == 7)) {
                            status("That's off during a replay: it would show the future.",
                                    3500);
                            return;
                        }
                        switch (which) {
                            case 0:
                                showThisTf();
                                break;
                            case 1:
                                showTopDown();
                                break;
                            case 2:
                                RateTools.dip(FullChartActivity.this, symbol);
                                break;
                            case 3: {
                                int tf = Rating.tfOf(bar);
                                RateTools.track(FullChartActivity.this, symbol,
                                        replay ? replayFull : st.s, vwNow(),
                                        tf >= 0 ? Rating.TF_NAME[tf] : "Monthly");
                                break;
                            }
                            case 4:
                                st.showRateLine = !st.showRateLine;
                                Prefs.putInt(FullChartActivity.this, "fcRateLine",
                                        st.showRateLine ? 1 : 0);
                                st.rateHist = null;
                                loadRateLine();
                                chart.invalidate();
                                break;
                            case 5:
                                st.showRate = !st.showRate;
                                if (!replay) {
                                    Prefs.putInt(FullChartActivity.this, "fcRate",
                                            st.showRate ? 1 : 0);
                                }
                                chart.invalidate();
                                break;
                            case 6:
                                startActivity(new android.content.Intent(
                                        FullChartActivity.this, ScanActivity.class));
                                break;
                            case 7:
                                RateTools.alert(FullChartActivity.this, symbol, null);
                                break;
                            case 9:
                                showVolRead();
                                break;
                            case 10:
                                st.ind ^= FullChart.TURNS;
                                Prefs.putInt(FullChartActivity.this, "fcInd", st.ind);
                                loadVolRead();
                                chart.invalidate();
                                if ((st.ind & FullChart.TURNS) != 0) showTurns();
                                break;
                            default:
                                RateTools.weights(FullChartActivity.this, new Runnable() {
                                    @Override
                                    public void run() {
                                        st.rateHist = null;
                                        loadRateLine();
                                        loadRatings();
                                        chart.invalidate();
                                    }
                                });
                        }
                    }
                }).show();
    }

    /** The rating for the timeframe on screen only, worked out from the bars already loaded. */
    private void showThisTf() {
        String label = MarketData.BAR_LABELS[st.bar];
        int tf = Rating.tfOf(label);
        String tfName = tf >= 0 ? Rating.TF_NAME[tf] : "Monthly";
        StringBuilder sb = new StringBuilder();
        if (st.n() < 2) {
            sb.append("The chart is still loading.");
        } else {
            Rating.Result r = rateNow();
            if (!r.ok) {
                sb.append(r.why).append('.');
            } else {
                sb.append(Rating.label(r.score)).append("  ").append(Rating.signed(r.score))
                        .append("\n").append(Rating.setup(r))
                        .append("\n\n").append(Rating.gamePlan(r))
                        .append("\n\n").append(Rating.levels(r)).append("\n\n");
                String warn = marketWarning(r);
                if (!warn.isEmpty()) sb.append(warn).append("\n\n");
                reasons(sb, r);
                sb.append("\nThis is the ").append(tfName.toLowerCase(Locale.US))
                        .append(" chart on its own, regular hours only. Tap \"Top-down\" to "
                                + "see how the bigger timeframes line up above it. It "
                                + "describes the chart as it stands; it is not a prediction "
                                + "or advice.");
            }
        }
        new AlertDialog.Builder(this).setTitle(symbol + "  " + tfName + " rating")
                .setMessage(sb.toString())
                .setPositiveButton("Close", null)
                .setNegativeButton("Top-down \u203a", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        Prefs.putInt(FullChartActivity.this, "fcRateView", 1);
                        showTopDown();
                    }
                })
                .setNeutralButton(st.showRate ? "Hide the strip" : "Show the strip",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int which) {
                                st.showRate = !st.showRate;
                                Prefs.putInt(FullChartActivity.this, "fcRate",
                                        st.showRate ? 1 : 0);
                                chart.invalidate();
                            }
                        }).show();
    }

    /** Weekly down to the chosen timeframe: one line each, then the trigger in full. */
    private void showTopDown() {
        if (replayFull != null) {
            status("The top-down rating is off during a replay: it would show the future.",
                    3500);
            return;
        }
        StringBuilder sb = new StringBuilder();
        if (rates == null) {
            sb.append("Still loading. Give it a few seconds and tap Rating again.");
            loadRatings();
        } else {
            Rating.Summary sum = Rating.summarize(rates, st.rateSel);
            sb.append(sum.line).append(" (").append(Rating.signed(sum.score)).append(")\n");
            if (sum.hasBias && sum.hasTrigger) {
                sb.append("Bigger picture ").append(Rating.signed(sum.bias)).append(", ")
                        .append(Rating.TF[st.rateSel]).append(" trigger ")
                        .append(Rating.signed(sum.trigger)).append('\n');
            }
            if (sum.breaksAt > 0) {
                sb.append("Agreement from the top stops at the ")
                        .append(Rating.TF_NAME[sum.breaksAt].toLowerCase(Locale.US))
                        .append(".\n");
            }
            sb.append('\n');
            for (int i = 0; i <= st.rateSel; i++) {
                Rating.Result r = rates[i];
                sb.append(Rating.TF_NAME[i]).append(":  ");
                if (r == null) sb.append("loading...");
                else if (!r.ok) sb.append(r.why);
                else {
                    sb.append(Rating.label(r.score)).append("  ").append(Rating.signed(r.score))
                            .append('\n').append(Rating.levels(r)).append('\n');
                }
                sb.append('\n');
            }
            Rating.Result trig = rates[st.rateSel];
            if (trig != null && trig.ok) {
                sb.append("\nWhy the ").append(Rating.TF_NAME[st.rateSel].toLowerCase(Locale.US))
                        .append(" reads that way:\n");
                reasons(sb, trig);
            }
            sb.append("\nThe weekly sets the direction, each smaller timeframe refines it, "
                    + "and the last is your trigger: 60% bigger picture (biggest counts "
                    + "most), 40% trigger. For any other timeframe's reasons, switch the "
                    + "chart to it and tap \"Just this chart\". Regular hours, refreshed "
                    + "every two minutes; quotes can be delayed. Not a prediction or advice.");
        }
        new AlertDialog.Builder(this).setTitle(symbol + "  top-down rating")
                .setMessage(sb.toString())
                .setPositiveButton("Close", null)
                .setNegativeButton("Down to: " + Rating.TF[st.rateSel] + " \u25be",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int which) {
                                pickRateTf();
                            }
                        })
                .setNeutralButton("Just this chart (" + MarketData.BAR_LABELS[st.bar] + ")",
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dlg, int which) {
                                Prefs.putInt(FullChartActivity.this, "fcRateView", 0);
                                showThisTf();
                            }
                        }).show();
    }

    /** Choose the timeframe you trade on; the rating runs from weekly down to it. */
    private void pickRateTf() {
        String[] items = new String[Rating.TF.length];
        for (int i = 0; i < items.length; i++) {
            StringBuilder chain = new StringBuilder();
            for (int k = 0; k <= i; k++) chain.append(k > 0 ? " \u203a " : "").append(Rating.TF[k]);
            items[i] = Rating.TF_NAME[i] + "   (" + chain + ")";
        }
        new AlertDialog.Builder(this).setTitle("Rate from weekly down to...")
                .setSingleChoiceItems(items, st.rateSel, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        dlg.dismiss();
                        if (which == st.rateSel) return;
                        st.rateSel = which;
                        Prefs.putInt(FullChartActivity.this, "fcRateTf", which);
                        rates = null;
                        st.rates = null;
                        paintChips();
                        chart.invalidate();
                        loadRatings();
                    }
                }).show();
    }

    // ------------------------------------------------------------------ paper trading

    private TextView tradeChip, replayChip, playChip;
    private LinearLayout replayBar;

    private double lastPrice() {
        return st.n() < 1 ? Double.NaN : st.s.values[st.n() - 1];
    }

    private boolean paperOwned() {
        return Tree.owned(this, "m_paper");
    }

    /** Sells if this ticker's stop loss or target was hit, then redraws the trade lines. */
    private void checkPaper() {
        if (replayFull == null && st.n() >= 2 && paperOwned()) {
            String hit = PaperTrade.check(this, PaperTrade.book(this), symbol, st.s);
            if (hit != null) {
                status(hit, 5000);
                Sfx.play(this, hit.startsWith("Target") ? Sfx.WIN : Sfx.LOSE);
            }
        }
        paintTrades();
    }

    /** Puts what you hold on the chart: the price you paid, the stop and the target. */
    private void paintTrades() {
        java.util.List<Double> lv = new java.util.ArrayList<>();
        java.util.List<String> txt = new java.util.ArrayList<>();
        java.util.List<Integer> col = new java.util.ArrayList<>();
        double px = lastPrice(), open = 0;
        boolean any = false;
        if (replayFull != null) {
            for (PaperBook.Trade t : rbook.live(symbol)) {
                any = true;
                open += t.pnl(px);
                lv.add(t.entry);
                txt.add((t.lng ? "LONG " : "SHORT ") + t.qty + "  "
                        + PaperBook.signed(t.pnl(px)));
                col.add(0xFF58A6FF);
                if (!Double.isNaN(t.stop)) {
                    lv.add(t.stop);
                    txt.add("STOP " + FullChart.price(t.stop));
                    col.add(FullChart.DOWN);
                }
                if (!Double.isNaN(t.target)) {
                    lv.add(t.target);
                    txt.add("TARGET " + FullChart.price(t.target));
                    col.add(FullChart.UP);
                }
            }
        } else if (paperOwned()) {
            Book.Pos p = PaperTrade.book(this).find(symbol);
            if (p != null && p.qty > 0) {
                any = true;
                open = Double.isNaN(px) ? 0 : p.qty * (px - p.cost);
                lv.add(p.cost);
                txt.add("HOLD " + Book.qty(p.qty) + "  " + Book.signed(open));
                col.add(0xFF58A6FF);
                Guards.Guard g = PaperTrade.guard(this, symbol);
                if (g != null && !Double.isNaN(g.stop)) {
                    lv.add(g.stop);
                    txt.add("STOP " + FullChart.price(g.stop));
                    col.add(FullChart.DOWN);
                }
                if (g != null && !Double.isNaN(g.target)) {
                    lv.add(g.target);
                    txt.add("TARGET " + FullChart.price(g.target));
                    col.add(FullChart.UP);
                }
            }
        }
        if (lv.isEmpty()) {
            st.tradeLv = null;
        } else {
            st.tradeLv = new double[lv.size()];
            st.tradeTxt = txt.toArray(new String[0]);
            st.tradeCol = new int[lv.size()];
            for (int i = 0; i < lv.size(); i++) {
                st.tradeLv[i] = lv.get(i);
                st.tradeCol[i] = col.get(i);
            }
        }
        if (tradeChip != null) {
            tradeChip.setText(any ? "Trade " + Book.signed(open) : "Trade");
            paintChip(tradeChip, any);
        }
        if (chart != null) chart.invalidate();
    }

    /** The Trade button: the Paper trading ticket, or the replay one while replaying. */
    private void tradeMenu() {
        if (st.n() < 2) {
            status("The chart is still loading.", 2000);
            return;
        }
        if (replayFull != null) {
            replayTrade();
            return;
        }
        if (!paperOwned()) {
            status("Unlock Paper trading on the Market branch of the skill tree to trade "
                    + "from charts.", 4000);
            return;
        }
        PaperTrade.ticket(this, symbol, lastPrice(), unlocked ? Rating.plan(rateNow(),
                lastPrice(), true) : null, new Runnable() {
            @Override
            public void run() {
                paintTrades();
                hideBars();
            }
        });
    }

    private LinearLayout formWrap() {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * d);
        wrap.setPadding(pad, (int) (8 * d), pad, 0);
        return wrap;
    }

    // ------------------------------------------------------------------ replay

    /** While replaying: every candle that was loaded. The chart shows the first replayN. */
    private MarketData.Series replayFull;
    private int replayN;
    private boolean replayPlaying, replaySavedRate;
    private PaperBook rbook;

    private View replayControls() {
        replayBar = new LinearLayout(this);
        replayBar.setOrientation(LinearLayout.HORIZONTAL);
        replayBar.setGravity(Gravity.CENTER_VERTICAL);
        replayBar.setBackgroundColor(0xE6161B22);
        replayBar.setVisibility(View.GONE);
        TextView next = chip("Next ▸", true);
        next.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopPlay();
                replayStep();
            }
        });
        replayBar.addView(next);
        playChip = chip("Play", false);
        playChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (replayPlaying) {
                    stopPlay();
                } else {
                    replayPlaying = true;
                    playChip.setText("Pause");
                    paintChip(playChip, true);
                    handler.postDelayed(playTick, 300);
                }
            }
        });
        replayBar.addView(playChip);
        TextView trade = chip("Buy / Sell", false);
        trade.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopPlay();
                replayTrade();
            }
        });
        replayBar.addView(trade);
        TextView exit = chip("Exit replay", false);
        exit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                endReplay(true);
            }
        });
        replayBar.addView(exit);
        return replayBar;
    }

    private final Runnable playTick = new Runnable() {
        @Override
        public void run() {
            if (!replayPlaying || replayFull == null || paused) return;
            replayStep();
            if (replayPlaying) handler.postDelayed(this, 800);
        }
    };

    private void stopPlay() {
        replayPlaying = false;
        handler.removeCallbacks(playTick);
        if (playChip != null) {
            playChip.setText("Play");
            paintChip(playChip, false);
        }
    }

    /** The Replay button: pick how far back to start, or leave the replay. */
    private void replayMenu() {
        if (replayFull != null) {
            endReplay(true);
            return;
        }
        final int n = st.n();
        final java.util.List<Integer> backs = new java.util.ArrayList<>();
        for (int b : new int[] {30, 60, 120, 250, 500}) if (n - b >= 30) backs.add(b);
        if (backs.isEmpty()) {
            status("Not enough candles loaded here to replay. Try another timeframe.", 3500);
            return;
        }
        String[] items = new String[backs.size()];
        for (int i = 0; i < items.length; i++) {
            int at = n - backs.get(i);
            items[i] = "Go back " + backs.get(i) + " candles  (" + stampOf(st.s,
                    st.s.times[at - 1], st.bar) + ")";
        }
        new AlertDialog.Builder(this)
                .setTitle("Replay " + symbol + " " + MarketData.BAR_LABELS[st.bar]
                        + ": start where?")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        startReplay(backs.get(which));
                    }
                }).show();
    }

    private void startReplay(int back) {
        if (st.n() - back < 30) return;
        handler.removeCallbacks(refresh);
        loadToken++;
        replayFull = st.s;
        replayN = st.n() - back;
        rbook = Paper.load(this);
        // Anything left on from a replay that was cut short ends flat.
        for (PaperBook.Trade t : rbook.trades) {
            if (t.state == PaperBook.OPEN) rbook.closeNow(t, t.entry, t.opened);
            else if (t.state == PaperBook.PENDING) rbook.closeNow(t, t.want, t.placed);
        }
        Paper.save(this, rbook);
        extQuote = null;
        replaySavedRate = st.showRate;
        st.showRate = false;
        replayBar.setVisibility(View.VISIBLE);
        replayChip.setText("Exit replay");
        paintChip(replayChip, true);
        st.s = slice(replayFull, replayN);
        st.compute();
        st.cross = -1;
        st.home(chart.getWidth() > 0 ? chart.getWidth() : 1000, d);
        st.clamp();
        st.rateHist = null;
        loadRateLine();
        loadVolRead();
        paintTitle();
        paintTrades();
        status("Replay: the candles after this one are hidden. Next shows one more. Trades "
                + "here use replay money, not your Paper account.", 6000);
    }

    /** A candle's date (and time, on intraday charts) in the exchange's own clock. */
    private static String stampOf(MarketData.Series s, long t, int bar) {
        java.text.SimpleDateFormat f = new java.text.SimpleDateFormat(
                MarketData.intraday(bar) ? "MMM d, h:mm a" : "MMM d, yyyy", Locale.US);
        f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
        return f.format(new java.util.Date(t + s.gmtOffset * 1000L));
    }

    /** The first n candles of a series, as a series of its own. */
    private static MarketData.Series slice(MarketData.Series f, int n) {
        MarketData.Series s = new MarketData.Series();
        s.values = java.util.Arrays.copyOf(f.values, n);
        s.times = java.util.Arrays.copyOf(f.times, n);
        s.volume = java.util.Arrays.copyOf(f.volume, Math.min(n, f.volume.length));
        s.open = java.util.Arrays.copyOf(f.open, n);
        s.hi = java.util.Arrays.copyOf(f.hi, n);
        s.lo = java.util.Arrays.copyOf(f.lo, n);
        s.last = s.values[n - 1];
        s.prev = f.prev;
        s.high = f.high;
        s.low = f.low;
        s.live = f.live;
        s.regStart = f.regStart;
        s.regEnd = f.regEnd;
        s.gmtOffset = f.gmtOffset;
        s.sesStart = f.sesStart;
        s.sesEnd = f.sesEnd;
        return s;
    }

    /** Shows one more candle and runs it past the replay trades. */
    private void replayStep() {
        if (replayFull == null) return;
        MarketData.Series f = replayFull;
        if (replayN >= f.values.length) {
            stopPlay();
            status("That's the newest candle. Tap Exit replay to finish.", 4000);
            return;
        }
        int i = replayN++;
        boolean following = st.end >= i - 1;
        java.util.List<PaperBook.Event> ev = new java.util.ArrayList<>();
        rbook.onBar(symbol, f.open[i], f.hi[i], f.lo[i], f.values[i], f.times[i], ev);
        st.s = slice(f, replayN);
        st.compute();
        if (following) st.end += 1;
        st.clamp();
        if (st.cross >= 0) st.cross = -1;
        loadRateLine();
        loadVolRead();
        paintTitle();
        if (!ev.isEmpty()) {
            Paper.save(this, rbook);
            PaperBook.Event last = ev.get(ev.size() - 1);
            status(last.text, 4000);
            if (last.trade.state == PaperBook.CLOSED) {
                Sfx.play(this, last.trade.pnl(0) >= 0 ? Sfx.WIN : Sfx.LOSE);
                stopPlay();
            }
        }
        paintTrades();
    }

    /** Leaves the replay: open replay trades close at the candle on screen. */
    private void endReplay(boolean reload) {
        if (replayFull == null) return;
        stopPlay();
        double px = lastPrice();
        long when = st.s.times[st.n() - 1];
        int done = 0;
        double sum = 0;
        for (PaperBook.Trade t : rbook.trades) {
            if (t.state == PaperBook.OPEN || t.state == PaperBook.PENDING) {
                rbook.closeNow(t, px, when);
            }
        }
        for (PaperBook.Trade t : rbook.closed()) {
            if (t.id >= replayFirstId && replayFirstId > 0) {
                done++;
                sum += t.pnl(0);
            }
        }
        Paper.save(this, rbook);
        replayFirstId = 0;
        replayFull = null;
        st.showRate = replaySavedRate;
        replayBar.setVisibility(View.GONE);
        replayChip.setText("Replay");
        paintChip(replayChip, false);
        st.tradeLv = null;
        if (reload) {
            load(true);
            status(done == 0 ? "Replay over." : "Replay over: " + done + (done == 1
                    ? " trade, " : " trades, ") + PaperBook.signed(sum) + ". Review them "
                    + "under Market, Replay trainer review.", 6000);
        }
    }

    /** The id of the first trade placed in this replay (0 when none yet). */
    private long replayFirstId;

    private void replayTrade() {
        final java.util.List<PaperBook.Trade> live = rbook.live(symbol);
        if (live.isEmpty()) {
            replayTicket();
            return;
        }
        final double px = lastPrice();
        final java.util.List<String> items = new java.util.ArrayList<>();
        for (PaperBook.Trade t : live) {
            items.add("Close: " + (t.lng ? "Long " : "Short ") + t.qty + " @ "
                    + FullChart.price(t.entry) + "  (" + PaperBook.signed(t.pnl(px)) + ")");
        }
        items.add("New trade");
        new AlertDialog.Builder(this).setTitle("Replay trades")
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        if (which == live.size()) {
                            replayTicket();
                            return;
                        }
                        PaperBook.Trade t = live.get(which);
                        rbook.closeNow(t, lastPrice(), st.s.times[st.n() - 1]);
                        Paper.save(FullChartActivity.this, rbook);
                        status("Closed: " + PaperBook.result(t), 3500);
                        Sfx.play(FullChartActivity.this, t.pnl(0) >= 0 ? Sfx.WIN : Sfx.LOSE);
                        paintTrades();
                        hideBars();
                    }
                }).show();
    }

    /** The replay ticket: shares or dollars, optional stop and target, buy or short. */
    private void replayTicket() {
        final double px = lastPrice();
        LinearLayout wrap = formWrap();
        TextView info = new TextView(this);
        info.setTextSize(14);
        info.setText(String.format(Locale.US, "%s at %s   •   replay money $%,.0f",
                symbol, FullChart.price(px), rbook.balance()));
        wrap.addView(info);
        final android.widget.EditText shares = priceBox("Shares", Double.NaN);
        final android.widget.EditText dollars = priceBox("or a dollar total", Double.NaN);
        final android.widget.EditText stop = priceBox("Stop loss price (optional)", Double.NaN);
        final android.widget.EditText target = priceBox("Target price (optional)", Double.NaN);
        wrap.addView(shares);
        wrap.addView(dollars);
        wrap.addView(stop);
        wrap.addView(target);
        if (unlocked) {
            final Rating.Result rr = rateNow();
            LinearLayout sug = new LinearLayout(this);
            for (final boolean side : new boolean[]{true, false}) {
                final double[] plan = Rating.plan(rr, px, side);
                if (plan == null) continue;
                android.widget.Button b = new android.widget.Button(this);
                b.setAllCaps(false);
                b.setTextSize(12);
                b.setText("Suggest for a " + (side ? "buy" : "short"));
                b.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        stop.setText(FullChart.price(plan[0]).replace(",", ""));
                        target.setText(FullChart.price(plan[1]).replace(",", ""));
                    }
                });
                sug.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
            }
            wrap.addView(sug);
        }
        android.widget.ScrollView sv = new android.widget.ScrollView(this);
        sv.addView(wrap);
        DialogInterface.OnClickListener go = new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface dlg, int which) {
                boolean isLong = which == DialogInterface.BUTTON_POSITIVE;
                double typed = parsePrice(shares.getText().toString());
                double cash = parsePrice(dollars.getText().toString());
                int qty = (int) Math.floor(Guards.shares(Double.isNaN(typed) ? 0 : typed,
                        Double.isNaN(cash) ? 0 : cash, px));
                long bar = st.s.times[st.n() - 1];
                String[] why = new String[1];
                PaperBook.Trade t = rbook.place(symbol, isLong, qty, px, Double.NaN,
                        parsePrice(stop.getText().toString()),
                        parsePrice(target.getText().toString()), bar, bar, why);
                hideBars();
                if (t == null) {
                    status(why[0] + ". Nothing was placed.", 4500);
                    return;
                }
                if (replayFirstId == 0) replayFirstId = t.id;
                t.tf = MarketData.BAR_LABELS[st.bar];
                Rating.Result r = rateNow();
                if (r.ok) t.rating = r.score;
                t.minuteOfDay = FullChart.minuteOfDay(st.s, bar);
                Paper.save(FullChartActivity.this, rbook);
                Sfx.play(FullChartActivity.this, Sfx.CLICK);
                status("Filled: " + PaperBook.describe(t), 3500);
                paintTrades();
            }
        };
        new AlertDialog.Builder(this).setTitle("Replay trade")
                .setView(sv)
                .setPositiveButton("Buy", go)
                .setNegativeButton("Short", go)
                .setNeutralButton("Cancel", null)
                .show();
    }

    // ------------------------------------------------------------------ your own lines

    /** Where this ticker's lines are kept: one pair per timeframe, or one pair for all. */
    private String linesKey() {
        boolean all = "1".equals(Prefs.getString(this, "fcLinesAll_" + symbol));
        return "fcLines_" + symbol + "_" + (all ? "all" : MarketData.BAR_LABELS[st.bar]);
    }

    private static double parsePrice(String raw) {
        try {
            double v = Double.parseDouble(raw.trim().replace(",", "").replace("$", ""));
            return v > 0 && !Double.isInfinite(v) ? v : Double.NaN;
        } catch (Exception e) {
            return Double.NaN;
        }
    }

    /** Reads the saved lines for this ticker and timeframe into the chart. */
    private void loadLines() {
        double[] out = {Double.NaN, Double.NaN};
        String raw = Prefs.getString(this, linesKey());
        if (raw != null) {
            String[] parts = raw.split(";", -1);
            for (int i = 0; i < 2 && i < parts.length; i++) out[i] = parsePrice(parts[i]);
        }
        st.userLines = out;
        if (chart != null) chart.invalidate();
    }

    private android.widget.EditText priceBox(String hint, double value) {
        android.widget.EditText e = new android.widget.EditText(this);
        e.setSingleLine(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setHint(hint);
        if (!Double.isNaN(value)) {
            e.setText(FullChart.price(value).replace(",", ""));
        }
        return e;
    }

    /** Two boxes to type prices into; they are drawn as lines and remembered. */
    private void editLines() {
        final String tf = MarketData.BAR_LABELS[st.bar];
        final android.widget.EditText a = priceBox("Line 1 price", st.userLines[0]);
        final android.widget.EditText b = priceBox("Line 2 price", st.userLines[1]);
        final android.widget.CheckBox everywhere = new android.widget.CheckBox(this);
        everywhere.setText("Use the same lines on every timeframe for " + symbol);
        everywhere.setChecked("1".equals(Prefs.getString(this, "fcLinesAll_" + symbol)));
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * d);
        wrap.setPadding(pad, (int) (8 * d), pad, 0);
        TextView help = new TextView(this);
        help.setTextSize(13);
        help.setText("Type one or two prices. A line under the current price is marked S, "
                + "one over it R. Leave a box empty for no line."
                + (st.n() >= 2 ? "\nLast price: " + FullChart.price(st.s.values[st.n() - 1]) : ""));
        wrap.addView(help);
        wrap.addView(a, new LinearLayout.LayoutParams(-1, -2));
        wrap.addView(b, new LinearLayout.LayoutParams(-1, -2));
        wrap.addView(everywhere);
        new AlertDialog.Builder(this).setTitle("Your lines: " + symbol + " " + tf)
                .setView(wrap)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        Prefs.putString(FullChartActivity.this, "fcLinesAll_" + symbol,
                                everywhere.isChecked() ? "1" : "0");
                        double p1 = parsePrice(a.getText().toString());
                        double p2 = parsePrice(b.getText().toString());
                        Prefs.putString(FullChartActivity.this, linesKey(),
                                (Double.isNaN(p1) ? "" : String.valueOf(p1)) + ";"
                                        + (Double.isNaN(p2) ? "" : String.valueOf(p2)));
                        loadLines();
                        paintChips();
                        hideBars();
                    }
                })
                .setNeutralButton("Clear both", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        Prefs.putString(FullChartActivity.this, linesKey(), ";");
                        loadLines();
                        paintChips();
                        hideBars();
                    }
                })
                .setNegativeButton("Cancel", null).show();
    }

    // ------------------------------------------------------------------ changing ticker

    /** Swaps the chart to another ticker without leaving the screen. */
    private void switchTo(String raw) {
        String t = MarketData.clean(raw == null ? "" : raw);
        hideBars();
        if (t == null) {
            status("That doesn't look like a ticker symbol.", 2500);
            return;
        }
        if (t.equals(symbol)) return;
        prevSymbol = symbol;
        symbol = t;
        name = t;
        rates = null;
        st.rates = null;
        rateToken++;
        title.setTextColor(0xFFFFFFFF);
        title.setText(symbol);
        loadLines();
        paintChips();
        load(true);
        loadRatings();
    }

    /** A box to type any ticker into, with your watchlist under it to tap. */
    private void typeTicker() {
        final android.widget.EditText input = new android.widget.EditText(this);
        input.setSingleLine(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setHint("AAPL, SPY, BTC-USD ...");
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_GO);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * d);
        wrap.setPadding(pad, (int) (8 * d), pad, 0);
        wrap.addView(input, new LinearLayout.LayoutParams(-1, -2));
        final AlertDialog dlg = new AlertDialog.Builder(this).setTitle("Go to a ticker")
                .setView(wrap)
                .setPositiveButton("Go", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface di, int which) {
                        switchTo(input.getText().toString());
                    }
                })
                .setNeutralButton("Watchlist", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface di, int which) {
                        pickWatch();
                    }
                })
                .setNegativeButton("Cancel", null).create();
        input.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int action, android.view.KeyEvent e) {
                dlg.dismiss();
                switchTo(input.getText().toString());
                return true;
            }
        });
        if (dlg.getWindow() != null) {
            dlg.getWindow().setSoftInputMode(
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        dlg.show();
        input.requestFocus();
    }

    /** Your watchlist as a drop-down: tap one to chart it. */
    private void pickWatch() {
        final java.util.List<String> list = MarketData.list(this, "marketWatch", "");
        if (list.isEmpty()) {
            status("Your watchlist is empty. Add tickers on the Market screen.", 3000);
            return;
        }
        final String[] items = list.toArray(new String[0]);
        int at = list.indexOf(symbol);
        new AlertDialog.Builder(this).setTitle("Watchlist")
                .setSingleChoiceItems(items, at, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        dlg.dismiss();
                        switchTo(items[which]);
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void pickType() {
        new AlertDialog.Builder(this).setTitle("Chart style")
                .setSingleChoiceItems(FullChart.TYPES, st.type, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        st.type = which;
                        Prefs.putInt(FullChartActivity.this, "fcType", which);
                        paintChips();
                        chart.invalidate();
                        dlg.dismiss();
                    }
                }).show();
    }

    private void pickIndicators() {
        final boolean[] on = new boolean[FullChart.IND_BITS.length];
        for (int i = 0; i < on.length; i++) on[i] = (st.ind & FullChart.IND_BITS[i]) != 0;
        String[] names = FullChart.IND_NAMES.clone();
        names[1] = "VWAP (intraday)";
        new AlertDialog.Builder(this).setTitle("Show on the chart")
                .setMultiChoiceItems(names, on, new DialogInterface.OnMultiChoiceClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which, boolean checked) {
                        if (checked) st.ind |= FullChart.IND_BITS[which];
                        else st.ind &= ~FullChart.IND_BITS[which];
                        Prefs.putInt(FullChartActivity.this, "fcInd", st.ind);
                        paintChips();
                        chart.invalidate();
                    }
                }).setPositiveButton("Done", null).show();
    }

    private void status(String text, long hideAfter) {
        status.setText(text);
        status.setVisibility(View.VISIBLE);
        if (hideAfter > 0) {
            handler.postDelayed(new Runnable() {
                @Override
                public void run() {
                    if (st.n() >= 2) status.setVisibility(View.GONE);
                }
            }, hideAfter);
        }
    }

    // ------------------------------------------------------------------ data

    /** Loads bars; fresh resets the view to the newest bars, otherwise it keeps your place. */
    private void load(final boolean fresh) {
        if (replayFull != null) {
            // A replay stays on the candles it started with; a new chart ends it.
            if (!fresh) return;
            endReplay(false);
        }
        if (fresh) st.rateHist = null;
        final int token = ++loadToken;
        final int bar = st.bar;
        final boolean ext = st.ext;
        if (fresh || st.n() < 2) status("Loading " + symbol + " " + MarketData.BAR_LABELS[bar]
                + "...", 0);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final MarketData.Series s = MarketData.fetchBars(symbol, bar, ext);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (token != loadToken || isFinishing()) return;
                        got(s, fresh);
                    }
                });
            }
        }).start();
    }

    private void got(MarketData.Series s, boolean fresh) {
        if (replayFull != null) return;
        if (!s.ok() || s.open.length != s.values.length) {
            if (prevSymbol != null) {
                // A ticker just typed in didn't load: go back to the one before it.
                String bad = symbol;
                symbol = prevSymbol;
                name = symbol;
                prevSymbol = null;
                loadLines();
                paintChips();
                if (st.n() >= 2) paintTitle();
                status("Couldn't load " + bad + ". Still showing " + symbol + ".", 3500);
                loadRatings();
            } else if (st.n() < 2) {
                status("Couldn't load " + symbol + ". " + s.error, 0);
            }
            scheduleRefresh();
            return;
        }
        prevSymbol = null;
        int oldN = st.n();
        boolean following = oldN == 0 || st.end >= oldN - 1;
        st.s = s;
        st.compute();
        st.cross = -1;
        if (fresh || oldN == 0) {
            st.home(chart.getWidth() > 0 ? chart.getWidth() : 1000, d);
        } else if (following) {
            st.end += st.n() - oldN;
        }
        st.clamp();
        status.setVisibility(View.GONE);
        paintTitle();
        checkPaper();
        chart.invalidate();
        scheduleRefresh();
        loadExtQuote();
        loadBench();
        loadRateLine();
        loadVolRead();
    }

    /** The newest extended-hours quote for this ticker, or null. */
    private MarketData.Quote extQuote;
    private String extQuoteFor = "";

    /** Outside regular hours, asks Yahoo's quote line for a newer price than the chart has. */
    private void loadExtQuote() {
        if (st.n() < 2 || st.s.sesStart < 0) return;
        if (FullChart.inSession(st.s, System.currentTimeMillis())) {
            extQuote = null;
            return;
        }
        final String sym = symbol;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final MarketData.Quote q = MarketData.extendedQuote(sym);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || !sym.equals(symbol)) return;
                        extQuote = q;
                        extQuoteFor = sym;
                        if (st.n() >= 2) paintTitle();
                    }
                });
            }
        }).start();
    }

    private void paintTitle() {
        if (!symbol.equals(extQuoteFor)) extQuote = null;
        MarketData.Series s = st.s;
        int n = st.n();
        double last = s.values[n - 1];
        double prev = st.dayPrev;
        String t = String.format(Locale.US, "%s  %s", symbol, FullChart.price(last));
        if (!Double.isNaN(prev) && prev != 0) {
            double ch = last - prev;
            t += String.format(Locale.US, "  %s%s (%s%.2f%%)", ch >= 0 ? "+" : "",
                    FullChart.price(ch), ch >= 0 ? "+" : "", ch / prev * 100);
            title.setTextColor(ch >= 0 ? FullChart.UP : FullChart.DOWN);
        }
        if (replayFull != null) {
            title.setText("REPLAY  " + t + "  \u00b7 " + stampOf(s, s.times[n - 1],
                    st.bar));
            return;
        }
        // A newer price from Yahoo's quote line (overnight, usually) than the chart has.
        MarketData.Quote q = extQuote;
        if (q != null && q.ok() && q.time > s.times[n - 1] + 5 * 60000L
                && System.currentTimeMillis() - q.time < 12 * 3600000L) {
            java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("h:mm a", Locale.US);
            f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
            t += String.format(Locale.US, "  \u00b7 %s %s", q.session, FullChart.price(q.price));
            if (!Double.isNaN(q.pct)) {
                t += String.format(Locale.US, " (%s%.2f%%)", q.pct >= 0 ? "+" : "", q.pct);
            }
        } else if (MarketData.intraday(st.bar) && s.sesStart >= 0 && s.times[n - 1] > 0) {
            long age = System.currentTimeMillis() - s.times[n - 1];
            boolean lastReg = FullChart.inSession(s, s.times[n - 1]);
            boolean nowReg = FullChart.inSession(s, System.currentTimeMillis());
            if (!nowReg || !lastReg) {
                java.text.SimpleDateFormat f = new java.text.SimpleDateFormat("h:mm a",
                        Locale.US);
                f.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                String at = f.format(new java.util.Date(s.times[n - 1] + s.gmtOffset * 1000L));
                String now = FullChart.sessionName(s, System.currentTimeMillis());
                if (age > 20 * 60000L) {
                    // An old price: say nothing more; the top bar has no room to spare.
                } else if (!lastReg) {
                    String sn = FullChart.sessionName(s, s.times[n - 1]);
                    t += "  \u00b7 " + sn.charAt(0) + sn.substring(1).toLowerCase(Locale.US);
                }
            }
        }
        title.setText(t);
    }

    private final Runnable refresh = new Runnable() {
        @Override
        public void run() {
            if (!paused) load(false);
        }
    };

    private void scheduleRefresh() {
        handler.removeCallbacks(refresh);
        handler.postDelayed(refresh, MarketData.intraday(st.bar) ? 30000 : 120000);
    }

    @Override
    protected void onResume() {
        super.onResume();
        paused = false;
        if (st.n() >= 2) checkPaper();
        hideBars();
        if (!unlocked && Tree.owned(this, "m_rating")) {
            // Just bought in the skill tree: switch everything on.
            unlocked = true;
            st.showRate = Prefs.getInt(this, "fcRate", 1) == 1;
            paintChips();
        }
        if (st.n() >= 2) {
            load(false);
            loadRatings();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        paused = true;
        stopPlay();
        handler.removeCallbacks(refresh);
        handler.removeCallbacks(rateRefresh);
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        hideBars();
    }

    // ------------------------------------------------------------------ the chart view

    final class ChartView extends View implements FullChart.Pen {
        private final Paint fill = new Paint(), stroke = new Paint(Paint.ANTI_ALIAS_FLAG),
                text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final ScaleGestureDetector scale;
        private final GestureDetector gestures;
        private boolean crossMode;
        private float flingV;
        private long flingAt;
        private int lastW;

        ChartView(Context c) {
            super(c);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            text.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
            scale = new ScaleGestureDetector(c, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScale(ScaleGestureDetector det) {
                    if (st.n() < 2) return false;
                    float sp = spacing();
                    float xr = xr();
                    float fx = det.getFocusX();
                    // Keep the bar under your fingers where it is while zooming.
                    float idx = st.end - (xr - 4 * d - fx) / sp;
                    st.count /= det.getScaleFactor();
                    st.clamp();
                    float sp2 = spacing();
                    st.end = idx + (xr - 4 * d - fx) / sp2;
                    st.clamp();
                    invalidate();
                    return true;
                }
            });
            gestures = new GestureDetector(c, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(MotionEvent e) {
                    flingV = 0;
                    return true;
                }

                @Override
                public boolean onScroll(MotionEvent e1, MotionEvent e2, float dx, float dy) {
                    if (crossMode || st.n() < 2) return false;
                    st.end += dx / spacing();
                    st.clamp();
                    invalidate();
                    return true;
                }

                @Override
                public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
                    if (crossMode) return false;
                    flingV = -vx / spacing();
                    flingAt = System.nanoTime();
                    invalidate();
                    return true;
                }

                @Override
                public void onLongPress(MotionEvent e) {
                    if (st.n() < 2) return;
                    crossMode = true;
                    performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                    crossAt(e.getX(), e.getY());
                }

                @Override
                public boolean onSingleTapConfirmed(MotionEvent e) {
                    if (st.cross >= 0) {
                        st.cross = -1;
                        invalidate();
                    }
                    return true;
                }

                @Override
                public boolean onDoubleTap(MotionEvent e) {
                    if (st.n() < 2) return false;
                    st.cross = -1;
                    st.home(getWidth(), d);
                    st.clamp();
                    invalidate();
                    return true;
                }
            });
            gestures.setIsLongpressEnabled(true);
        }

        private float xr() {
            return getWidth() - 62 * d;
        }

        private float spacing() {
            return (xr() - 4 * d) / st.count;
        }

        /** Puts the crosshair on the bar under x and reads the price at y. */
        private void crossAt(float x, float y) {
            int n = st.n();
            float sp = spacing();
            int i = Math.round(st.end - (xr() - 4 * d - x) / sp - 0.5f);
            st.cross = Math.max(0, Math.min(n - 1, i));
            st.crossPrice = priceAt(y);
            invalidate();
        }

        /** The price at a height on screen (same fit FullChart.draw uses). */
        private double priceAt(float y) {
            MarketData.Series s = st.s;
            int n = st.n();
            int i0 = Math.max(0, (int) Math.floor(st.end - st.count));
            int i1 = Math.min(n - 1, (int) Math.ceil(st.end));
            boolean candles = st.type == FullChart.CANDLES || st.type == FullChart.HOLLOW;
            double max = -Double.MAX_VALUE, min = Double.MAX_VALUE;
            for (int i = i0; i <= i1; i++) {
                max = Math.max(max, candles ? s.hi[i] : s.values[i]);
                min = Math.min(min, candles ? s.lo[i] : s.values[i]);
            }
            double pad = (max - min) * 0.07;
            max += pad;
            min -= pad;
            boolean vol = (st.ind & FullChart.VOL) != 0;
            float h = getHeight(), timeH = 20 * d;
            float pTop = FullChart.priceTop(st, d);
            float base = h - timeH - FullChart.ratePaneH(st, h, d);
            float volH = vol ? (base - pTop) * 0.18f : 0;
            float pBot = base - volH - (vol ? 6 * d : 4 * d);
            return max - (y - pTop) / (pBot - pTop) * (max - min);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            scale.onTouchEvent(e);
            if (crossMode) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_MOVE) crossAt(e.getX(), e.getY());
                if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) crossMode = false;
                return true;
            }
            if (!scale.isInProgress()) gestures.onTouchEvent(e);
            return true;
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            // Turning the phone keeps the candles the same size, so you see more sideways.
            if (ow > 0 && st.n() >= 2) {
                float right = st.end;
                st.count *= (w - 62 * d) / Math.max(1f, ow - 62 * d);
                st.end = right;
                st.clamp();
            }
            lastW = w;
        }

        @Override
        protected void onDraw(Canvas c) {
            this.canvas = c;
            if (flingV != 0) {
                long now = System.nanoTime();
                float dt = Math.min(0.05f, (now - flingAt) / 1e9f);
                flingAt = now;
                st.end += flingV * dt;
                flingV *= (float) Math.pow(0.06, dt);
                if (Math.abs(flingV) < 0.5f) flingV = 0;
                float before = st.end;
                st.clamp();
                if (st.end != before) flingV = 0;
            }
            FullChart.draw(this, st, getWidth(), getHeight(), d);
            if (flingV != 0) postInvalidateOnAnimation();
        }

        private Canvas canvas;

        @Override
        public void rect(float x0, float y0, float x1, float y1, int color) {
            fill.setColor(color);
            fill.setShader(null);
            canvas.drawRect(x0, y0, x1, y1, fill);
        }

        @Override
        public void line(float x0, float y0, float x1, float y1, float width, int color) {
            stroke.setColor(color);
            stroke.setStrokeWidth(width);
            canvas.drawLine(x0, y0, x1, y1, stroke);
        }

        @Override
        public void poly(float[] xs, float[] ys, int n, float width, int color) {
            if (n < 2) return;
            path.reset();
            path.moveTo(xs[0], ys[0]);
            for (int i = 1; i < n; i++) path.lineTo(xs[i], ys[i]);
            stroke.setColor(color);
            stroke.setStrokeWidth(width);
            canvas.drawPath(path, stroke);
        }

        @Override
        public void area(float[] xs, float[] ys, int n, float baseY, int top, int bottom) {
            if (n < 2) return;
            path.reset();
            path.moveTo(xs[0], baseY);
            float minY = baseY;
            for (int i = 0; i < n; i++) {
                path.lineTo(xs[i], ys[i]);
                minY = Math.min(minY, ys[i]);
            }
            path.lineTo(xs[n - 1], baseY);
            path.close();
            fill.setShader(new LinearGradient(0, minY, 0, baseY, top, bottom, Shader.TileMode.CLAMP));
            fill.setColor(0xFFFFFFFF);
            canvas.drawPath(path, fill);
            fill.setShader(null);
        }

        @Override
        public void text(String s, float x, float y, float size, int color, int align,
                         boolean bold) {
            text.setTextSize(size);
            text.setColor(color);
            text.setFakeBoldText(bold);
            text.setTextAlign(align == 0 ? Paint.Align.LEFT : align == 1 ? Paint.Align.CENTER
                    : Paint.Align.RIGHT);
            canvas.drawText(s, x, y, text);
        }

        @Override
        public float textWidth(String s, float size, boolean bold) {
            text.setTextSize(size);
            text.setFakeBoldText(bold);
            return text.measureText(s);
        }
    }
}
