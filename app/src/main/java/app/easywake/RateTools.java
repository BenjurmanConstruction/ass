package app.easywake;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

/** The setup rating's extra screens: weights, long-term dip check, track record, alerts. */
final class RateTools {
    /** What "the market" means when a stock is weighed against it. */
    static final String BENCH = "QQQ";

    private RateTools() {
    }

    /** Loads your saved weights into the rating. Call before rating anything. */
    static void init(Context c) {
        Rating.setWeights(Prefs.getString(c, "rateW"));
    }

    /** Indexes, index funds, futures and crypto aren't weighed against the market. */
    static boolean hasBench(String symbol) {
        String s = symbol.toUpperCase(Locale.US);
        return !(s.equals("QQQ") || s.equals("SPY") || s.equals("DIA") || s.equals("IWM")
                || s.startsWith("^") || s.contains("=") || s.endsWith("-USD"));
    }

    private static void say(Context c, String msg) {
        Toast.makeText(c, msg, Toast.LENGTH_LONG).show();
    }

    private static LinearLayout form(Context c) {
        LinearLayout wrap = new LinearLayout(c);
        wrap.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(c, 20);
        wrap.setPadding(pad, Ui.dp(c, 8), pad, 0);
        return wrap;
    }

    // ------------------------------------------------------------------ weights

    /** Sliders for how much each part of the rating counts. done runs after a change. */
    static void weights(final Activity a, final Runnable done) {
        init(a);
        LinearLayout wrap = form(a);
        TextView info = new TextView(a);
        info.setTextSize(13);
        info.setText("How much each part counts. 100% is normal, 0% switches it off, 200% "
                + "doubles it.");
        wrap.addView(info);
        final SeekBar[] bars = new SeekBar[Rating.W.length];
        for (int i = 0; i < bars.length; i++) {
            final int k = i;
            final TextView label = new TextView(a);
            label.setTextSize(14);
            label.setPadding(0, Ui.dp(a, 10), 0, 0);
            wrap.addView(label);
            bars[i] = new SeekBar(a);
            bars[i].setMax(8);
            bars[i].setProgress((int) Math.round(Rating.W[i] * 4));
            label.setText(Rating.W_NAMES[i] + ":  " + bars[i].getProgress() * 25 + "%");
            bars[i].setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override
                public void onProgressChanged(SeekBar sb, int p, boolean user) {
                    label.setText(Rating.W_NAMES[k] + ":  " + p * 25 + "%");
                }

                @Override
                public void onStartTrackingTouch(SeekBar sb) {
                }

                @Override
                public void onStopTrackingTouch(SeekBar sb) {
                }
            });
            wrap.addView(bars[i]);
        }
        ScrollView sv = new ScrollView(a);
        sv.addView(wrap);
        new AlertDialog.Builder(a).setTitle("Rating weights")
                .setView(sv)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        StringBuilder sb = new StringBuilder();
                        int total = 0;
                        for (int i = 0; i < bars.length; i++) {
                            sb.append(i == 0 ? "" : ",").append(bars[i].getProgress() * 25);
                            total += bars[i].getProgress();
                        }
                        if (total == 0) {
                            say(a, "Everything is switched off, so nothing was saved.");
                            return;
                        }
                        Prefs.putString(a, "rateW", sb.toString());
                        init(a);
                        if (done != null) done.run();
                    }
                })
                .setNeutralButton("Back to normal", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Prefs.putString(a, "rateW", "");
                        init(a);
                        if (done != null) done.run();
                    }
                })
                .setNegativeButton("Cancel", null).show();
    }

    // ------------------------------------------------------------------ long-term dip

    /** Downloads two years of daily prices and shows the long-term dip check. */
    static void dip(final Activity a, final String symbol) {
        final Handler h = new Handler(Looper.getMainLooper());
        say(a, "Checking " + symbol + " for a long-term dip...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Rating.Dip d = Rating.dip(MarketData.fetchInterval(symbol, "1d", "2y"));
                h.post(new Runnable() {
                    @Override
                    public void run() {
                        if (a.isFinishing()) return;
                        new AlertDialog.Builder(a).setTitle(symbol + "  long-term dip check")
                                .setMessage(Rating.dipText(d))
                                .setPositiveButton("Close", null).show();
                    }
                });
            }
        }).start();
    }

    // ------------------------------------------------------------------ track record

    /** Checks the rating against this chart's own past, 5 and 10 bars ahead. */
    static void track(final Activity a, final String symbol, final MarketData.Series s,
                      final boolean intraday, final String tfName) {
        final Handler h = new Handler(Looper.getMainLooper());
        say(a, "Checking the rating against " + symbol + "'s past...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                MarketData.Series reg = Rating.regularOnly(s);
                final String five = Rating.trackText(Rating.backtest(reg, intraday, 5), 5);
                final String ten = Rating.trackText(Rating.backtest(reg, intraday, 10), 10);
                final int n = reg == null ? 0 : reg.values.length;
                final double[] link = Rating.partsLink(reg, intraday, 5);
                final String parts = Rating.partsText(link);
                h.post(new Runnable() {
                    @Override
                    public void run() {
                        if (a.isFinishing()) return;
                        String msg = five.startsWith("Not enough") ? five
                                : "5 BARS LATER\n" + five + "\n\n10 BARS LATER\n" + ten
                                + "\n\nHow this works: at each past bar the rating is worked "
                                + "out from only the bars up to then, and compared with where "
                                + "price was afterward. It covers the " + Math.min(500, n)
                                + " most recent " + tfName.toLowerCase(Locale.US) + " bars "
                                + "loaded, without the market comparison. The past doesn't "
                                + "promise the future, and a few hundred bars is a small "
                                + "sample.\n\nWHICH PARTS EARNED THEIR PLACE HERE\n" + parts
                                + "\nEach part's own reading against price 5 bars later. "
                                + "\"Weight by what helped\" turns up the parts that worked "
                                + "on this chart and turns down the ones that didn't, for "
                                + "every chart. Rating menu, Weights, puts it back.";
                        AlertDialog.Builder dlg = new AlertDialog.Builder(a)
                                .setTitle(symbol + "  " + tfName + " track record")
                                .setMessage(msg).setPositiveButton("Close", null);
                        if (!five.startsWith("Not enough") && !parts.startsWith("Not enough")) {
                            dlg.setNeutralButton("Weight by what helped",
                                    new DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(DialogInterface d, int which) {
                                            Prefs.putString(a, "rateW", Rating.weightsFrom(link));
                                            init(a);
                                            say(a, "Weights set from " + symbol + "'s track "
                                                    + "record. Reopen the rating to see the "
                                                    + "new score.");
                                        }
                                    });
                        }
                        dlg.show();
                    }
                });
            }
        }).start();
    }

    // ------------------------------------------------------------------ rating alerts

    private static final int[] ALERT_TF = {1, 3, 5, 0};

    /** Sets up an alert for when a ticker's rating crosses a level. symbol may be null. */
    static void alert(final Activity a, final String symbol, final Runnable done) {
        if (Alerts.load(a).size() >= Alerts.MAX) {
            say(a, "That's the limit of " + Alerts.MAX + " alerts. Delete one first.");
            return;
        }
        String[] items = new String[ALERT_TF.length];
        for (int i = 0; i < items.length; i++) items[i] = Rating.TF_NAME[ALERT_TF[i]] + " rating";
        new AlertDialog.Builder(a).setTitle("Alert on which rating?")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        alertLevel(a, symbol, ALERT_TF[which], done);
                    }
                }).show();
    }

    private static void alertLevel(final Activity a, String symbol, final int tf,
                                   final Runnable done) {
        LinearLayout wrap = form(a);
        final EditText ticker = new EditText(a);
        ticker.setSingleLine(true);
        ticker.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        ticker.setHint("Ticker, like NVDA");
        if (symbol != null) ticker.setText(symbol);
        wrap.addView(ticker);
        final EditText level = new EditText(a);
        level.setSingleLine(true);
        level.setInputType(InputType.TYPE_CLASS_NUMBER);
        level.setHint("Level, 0 to 100 (25 = bullish or bearish, 60 = strong)");
        level.setText("25");
        wrap.addView(level);
        DialogInterface.OnClickListener go = new DialogInterface.OnClickListener() {
            @Override
            public void onClick(DialogInterface d, int which) {
                String sym = MarketData.clean(ticker.getText().toString());
                int lv;
                try {
                    lv = Integer.parseInt(level.getText().toString().trim());
                } catch (Exception e) {
                    lv = -1;
                }
                if (sym == null || lv < 0 || lv > 100) {
                    say(a, "Enter a ticker and a level from 0 to 100.");
                    return;
                }
                boolean bull = which == DialogInterface.BUTTON_POSITIVE;
                Alerts.Item it = new Alerts.Item();
                it.id = Alerts.newId(a);
                it.symbol = sym;
                it.kind = Alerts.RATING;
                it.tf = tf;
                it.above = bull;
                it.price = bull ? lv : -lv;
                List<Alerts.Item> items = Alerts.load(a);
                items.add(it);
                Alerts.save(a, items);
                say(a, "Alert set: " + Alerts.describe(it) + ". Checked about every 15 "
                        + "minutes in the background.");
                if (done != null) done.run();
            }
        };
        new AlertDialog.Builder(a).setTitle(Rating.TF_NAME[tf] + " rating alert")
                .setMessage("Tell me when the rating...")
                .setView(wrap)
                .setPositiveButton("Turns bullish", go)
                .setNegativeButton("Turns bearish", go)
                .setNeutralButton("Cancel", null).show();
    }
}
