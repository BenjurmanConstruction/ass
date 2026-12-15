package app.easywake;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Market Theory: one score for how bullish or bearish the whole market is, what kind of
 * market and day it is, and how that kind of day is usually traded. Theory has the rules.
 */
public class TheoryActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout body;
    private Theory.Out out;
    private String note = "";
    private boolean busy, visible;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 18);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));
        root.addView(Ui.topBar(this, "Market Theory"), Ui.full(this, 0));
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
        load(4 * 60000L);
    }

    @Override
    protected void onPause() {
        super.onPause();
        visible = false;
    }

    private void load(final long maxAge) {
        if (busy) return;
        if (MarketData.netOff) {
            note = "Internet is switched off in Settings, so the market can't be read.";
            rebuild();
            return;
        }
        busy = true;
        note = out == null ? "Reading the market: indexes, sectors, the VIX, bonds, the dollar "
                + "and today's tape..." : "Refreshing...";
        rebuild();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Theory.Out o = TheoryData.get(TheoryActivity.this, maxAge);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        if (o.ok) {
                            out = o;
                            note = "";
                        } else {
                            note = o.why;
                        }
                        if (visible && !isFinishing()) rebuild();
                    }
                });
            }
        }).start();
    }

    private int tint(int score) {
        return score >= 25 ? MarketData.UP : score <= -25 ? MarketData.DOWN : Ui.SUB;
    }

    private LinearLayout card(String title) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setBackground(Ui.card(this, 22));
        c.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 16));
        if (title != null) c.addView(Ui.text(this, title, 13, Ui.SUB));
        body.addView(c, Ui.full(this, 12));
        return c;
    }

    /** A wrapping row of tappable tickers with their one-month change. */
    private void tickers(LinearLayout into, String title, int[] idx, double[] pct, int color) {
        if (idx.length == 0) return;
        into.addView(Ui.text(this, title, 12, Ui.SUB), Ui.full(this, 10));
        LinearLayout row = null;
        int shown = 0;
        for (int i = 0; i < idx.length; i++) {
            if (idx[i] < 0 || idx[i] >= Sp500.ALL.length) continue;
            if (shown++ % 4 == 0) {
                row = new LinearLayout(this);
                into.addView(row, Ui.full(this, 4));
            }
            final String sym = Sp500.ALL[idx[i]];
            TextView t = Ui.text(this, sym + String.format(Locale.US, "\n%+.0f%%", pct[i]), 14,
                    color);
            t.setGravity(Gravity.CENTER);
            t.setPadding(0, Ui.dp(this, 8), 0, Ui.dp(this, 8));
            t.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new android.content.Intent(TheoryActivity.this,
                            ChartActivity.class).putExtra("symbol", sym)
                            .putExtra("name", sym));
                }
            });
            row.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
        }
    }

    private void bullets(LinearLayout into, List<String> lines, String mark) {
        for (String x : lines) {
            into.addView(Ui.text(this, mark + "  " + x, 14, Ui.TEXT), Ui.full(this, 8));
        }
    }

    private void rebuild() {
        body.removeAllViews();
        if (!note.isEmpty()) body.addView(Ui.text(this, note, 13, Ui.SUB), Ui.full(this, 10));
        if (out == null) return;

        // The verdict.
        LinearLayout top = card(null);
        TextView score = Ui.text(this, Rating.signed(out.score), 44, tint(out.score));
        score.setTypeface(Ui.light());
        top.addView(score);
        top.addView(Ui.text(this, out.label + "  (−100 bearish to +100 bullish)", 14,
                tint(out.score)));
        TextView regime = Ui.text(this, out.regime, 20, Ui.TEXT);
        regime.setTypeface(Ui.medium());
        top.addView(regime, Ui.full(this, 12));
        top.addView(Ui.text(this, out.regimeWhy, 13, Ui.SUB), Ui.full(this, 2));
        TextView day = Ui.text(this, out.day, 17, Ui.TEXT);
        day.setTypeface(Ui.medium());
        top.addView(day, Ui.full(this, 12));
        top.addView(Ui.text(this, out.dayWhy, 13, Ui.SUB), Ui.full(this, 2));
        long age = TheoryData.age();
        if (age < 86400000L) {
            top.addView(Ui.text(this, "Read at " + DateFormat.getTimeFormat(this).format(
                    new Date(System.currentTimeMillis() - age)), 11, Ui.SUB), Ui.full(this, 10));
        }

        LinearLayout play = card("HOW THIS KIND OF MARKET IS USUALLY TRADED");
        bullets(play, out.play, "•");
        if (!out.careful.isEmpty()) {
            LinearLayout care = card("WHAT TENDS TO LOSE MONEY HERE");
            bullets(care, out.careful, "✕");
        }
        if (!out.levels.isEmpty()) {
            LinearLayout lv = card("LINES TO WATCH");
            bullets(lv, out.levels, "•");
        }

        // What the score is made of.
        LinearLayout parts = card("WHAT THE SCORE IS MADE OF");
        double total = 0;
        for (Theory.Part p : out.parts) total += p.weight;
        for (Theory.Part p : out.parts) {
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            TextView name = Ui.text(this, p.name, 15, Ui.TEXT);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1));
            row.addView(Ui.text(this, Rating.signed(p.score), 16, tint(p.score)));
            parts.addView(row, Ui.full(this, 12));
            parts.addView(Ui.text(this, String.format(Locale.US, "%.0f%% of the score",
                    p.weight / total * 100), 11, Ui.SUB));
            for (String x : p.lines) {
                parts.addView(Ui.text(this, x, 13, Ui.SUB), Ui.full(this, 3));
            }
        }

        if (Prefs.getString(this, "theoryW") != null
                && !Prefs.getString(this, "theoryW").isEmpty()) {
            parts.addView(Ui.text(this, "Weights are tuned from the track record.", 11,
                    Ui.SUB), Ui.full(this, 10));
        }
        if (!out.missing.isEmpty()) {
            StringBuilder miss = new StringBuilder("Didn't load this time, so left out: ");
            for (int i = 0; i < out.missing.size(); i++) {
                miss.append(i == 0 ? "" : ", ").append(out.missing.get(i));
            }
            parts.addView(Ui.text(this, miss + ".", 11, Ui.DANGER), Ui.full(this, 10));
        }

        LinearLayout idx = card("WHERE EACH INDEX IS ON ITS DAILY CHART");
        for (String x : out.indexNotes) {
            idx.addView(Ui.text(this, x, 13, Ui.TEXT), Ui.full(this, 10));
        }

        if (out.leadIdx.length > 0 || out.lagIdx.length > 0) {
            LinearLayout ll = card("LEADERS AND LAGGARDS IN THE S&P 500");
            ll.addView(Ui.text(this, out.highs + " stocks are at a three-month high, "
                    + out.lows + " at a three-month low. Tap one for its chart.", 13,
                    Ui.SUB), Ui.full(this, 6));
            tickers(ll, "Strongest at highs", out.leadIdx, out.leadPct, MarketData.UP);
            tickers(ll, "Weakest at lows", out.lagIdx, out.lagPct, MarketData.DOWN);
        }

        if (!out.news.isEmpty()) {
            LinearLayout news = card("ECONOMIC REPORTS");
            bullets(news, out.news, "•");
            news.addView(Ui.text(this, "Dates come from the app's built-in calendar. It "
                    + "can't see the numbers in a report, only how the S&P traded that day.",
                    11, Ui.SUB), Ui.full(this, 8));
        }

        List<String[]> hist = TheoryData.history(this);
        if (hist.size() >= 2) {
            LinearLayout h = card("THE SCORE OVER THE LAST DAYS");
            for (int i = hist.size() - 1; i >= Math.max(0, hist.size() - 10); i--) {
                String[] f = hist.get(i);
                int sc = 0, ymd = 0;
                try {
                    sc = Integer.parseInt(f[1]);
                    ymd = Integer.parseInt(f[0]);
                } catch (Exception e) {
                    continue;
                }
                LinearLayout row = new LinearLayout(this);
                row.addView(Ui.text(this, Econ.dayLong(ymd) + "   " + f[2], 13, Ui.SUB),
                        new LinearLayout.LayoutParams(0, -2, 1));
                row.addView(Ui.text(this, Rating.signed(sc), 14, tint(sc)));
                h.addView(row, Ui.full(this, 6));
            }
        }

        if (!busy) {
            Button refresh = Ui.button(this, "Read the market again", true);
            refresh.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    load(0);
                }
            });
            body.addView(refresh, Ui.full(this, 14));
            Button heat = Ui.button(this, "S&P 500 heat map", false);
            heat.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startActivity(new android.content.Intent(TheoryActivity.this,
                            HeatActivity.class));
                }
            });
            body.addView(heat, Ui.full(this, 10));
            Button proof = Ui.button(this, "Has this score worked?", false);
            proof.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    proof();
                }
            });
            body.addView(proof, Ui.full(this, 10));
            Button tune = Ui.button(this, "Tune the weights from the track record", false);
            tune.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    tune();
                }
            });
            body.addView(tune, Ui.full(this, 10));
            final boolean morn = Prefs.getInt(this, "theoryMorn", 1) == 1;
            Button brief = Ui.button(this, "Morning brief notification: " + (morn ? "on"
                    : "off"), false);
            brief.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Prefs.putInt(TheoryActivity.this, "theoryMorn", morn ? 0 : 1);
                    TheoryBrief.schedule(TheoryActivity.this);
                    if (!morn && android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                            android.Manifest.permission.POST_NOTIFICATIONS)
                            != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{
                                android.Manifest.permission.POST_NOTIFICATIONS}, 1);
                    }
                    rebuild();
                }
            });
            body.addView(brief, Ui.full(this, 10));
            body.addView(Ui.text(this, "The brief arrives 20 minutes before the stock market "
                    + "opens on weekdays.", 11, Ui.SUB), Ui.full(this, 4));
        }
        body.addView(Ui.text(this, "Market Theory is a set of rules of thumb run on free, "
                + "sometimes delayed prices. It describes what has usually worked in this "
                + "kind of market. It doesn't know your account or your risk, and it isn't "
                + "advice.", 12, Ui.SUB), Ui.full(this, 14));
    }

    /** Rebuilds the score for each of the last 200 days and checks what the S&P did next. */
    private void proof() {
        final Theory.In in = TheoryData.inputs();
        if (in == null) return;
        note = "Checking the score against the last 200 trading days...";
        busy = true;
        rebuild();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String one = words(Rating.trackText(Theory.backtest(in, 200, 1), 1));
                final String five = words(Rating.trackText(Theory.backtest(in, 200, 5), 5));
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        note = "";
                        if (isFinishing()) return;
                        rebuild();
                        new AlertDialog.Builder(TheoryActivity.this)
                                .setTitle("Market Theory track record")
                                .setMessage("THE NEXT DAY\n" + one + "\n\n5 DAYS LATER\n" + five
                                        + "\n\nHow this works: for each of the last 200 "
                                        + "trading days the score is rebuilt from only what "
                                        + "was known at that day's close, then compared "
                                        + "with what the S&P 500 did next. Today's tape and "
                                        + "the report reactions are left out because they "
                                        + "can't be rebuilt. 200 days is a small sample and "
                                        + "the past doesn't promise the future."
                                        + (tuned() ? " The weights were tuned on these same "
                                        + "days, so this record flatters the score." : ""))
                                .setPositiveButton("Close", null).show();
                    }
                });
            }
        }).start();
    }

    /** Lets the last 200 days decide how much each part counts. */
    private void tune() {
        final Theory.In in = TheoryData.inputs();
        if (in == null) return;
        note = "Lining each part up against the last 200 trading days...";
        busy = true;
        rebuild();
        new Thread(new Runnable() {
            @Override
            public void run() {
                // Tune from the normal weights, not from an earlier tuning.
                final Theory.Tuning t = Theory.tune(in, 200, 5);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        note = "";
                        if (isFinishing()) return;
                        rebuild();
                        if (t.lines.isEmpty()) {
                            new AlertDialog.Builder(TheoryActivity.this)
                                    .setTitle("Not enough history to tune")
                                    .setPositiveButton("Close", null).show();
                            return;
                        }
                        StringBuilder sb = new StringBuilder();
                        for (String x : t.lines) sb.append(x).append("\n\n");
                        sb.append("Each part was rebuilt for " + t.days + " past days and "
                                + "compared with the S&P's next 5 days. Parts that pointed "
                                + "the right way get more say, the others less, between a "
                                + "quarter and double. The tape, futures, 100-stock breadth, "
                                + "report reactions and the economy can't be rebuilt for the "
                                + "past, so they keep their normal weight. This is a small "
                                + "sample: what worked lately can stop working.");
                        new AlertDialog.Builder(TheoryActivity.this)
                                .setTitle("Tuned weights")
                                .setMessage(sb.toString())
                                .setPositiveButton("Use these", new android.content
                                        .DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d,
                                                        int which) {
                                        Prefs.putString(TheoryActivity.this, "theoryW",
                                                Theory.tuningText(t.mult));
                                        load(0);
                                    }
                                })
                                .setNeutralButton("Back to normal", new android.content
                                        .DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(android.content.DialogInterface d,
                                                        int which) {
                                        Prefs.putString(TheoryActivity.this, "theoryW", "");
                                        load(0);
                                    }
                                })
                                .setNegativeButton("Cancel", null).show();
                    }
                });
            }
        }).start();
    }

    private boolean tuned() {
        String w = Prefs.getString(this, "theoryW");
        return w != null && !w.isEmpty();
    }

    private static String words(String s) {
        return s.replace("1 bars later", "the next day").replace(" bars later", " days later")
                .replace("on this chart", "in this market").replace("here.", "lately.")
                .replace("the average bar", "the average day")
                .replace("this chart has been", "the market has been")
                .replace("to check the rating", "to check the score")
                .replace("The rating hasn't", "The score hasn't").replace("the rating,", "the score,");
    }
}
