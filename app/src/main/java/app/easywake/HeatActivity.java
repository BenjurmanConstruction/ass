package app.easywake;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.Locale;

/**
 * The S&P 500 as a heat map: one tile per company, grouped by sector, green for up and red
 * for down, bigger tiles for bigger companies. Tap a tile for its numbers and chart.
 */
public class HeatActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LinearLayout chips;
    private TextView summary;
    private MapView map;
    private double[][] closes;
    private double[] caps;
    private int period, sizing;
    private boolean busy, alive = true;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        period = Math.max(0, Math.min(2, Prefs.getInt(this, "heatPeriod", 0)));
        sizing = Prefs.getInt(this, "heatSize", 0) == 1 ? 1 : 0;
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 10);
        root.setPadding(pad, Ui.dp(this, 18), pad, pad);
        scroll.addView(root, new ScrollView.LayoutParams(-1, -2));
        root.addView(Ui.topBar(this, "S&P 500 heat map"), Ui.full(this, 0));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        chips = new LinearLayout(this);
        hs.addView(chips);
        root.addView(hs, Ui.full(this, 10));
        summary = Ui.text(this, "", 13, Ui.SUB);
        root.addView(summary, Ui.full(this, 8));
        map = new MapView(this);
        root.addView(map, Ui.full(this, 8));
        root.addView(Ui.text(this, "Tap a tile for its numbers. Colour runs from full red to "
                + "full green over the move shown in the summary; grey is flat or not loaded. "
                + "Prices can be delayed, and the list of companies is from Dec 15, 2026.",
                11, Ui.SUB), Ui.full(this, 10));
        setContentView(scroll);
        Ui.applyNight(this);
        paintChips();
        load(10 * 60000L);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        alive = false;
    }

    private void chip(String label, boolean on, View.OnClickListener tap) {
        Button b = Ui.button(this, label, on);
        b.setTextSize(13);
        b.setMinHeight(Ui.dp(this, 38));
        b.setMinimumHeight(Ui.dp(this, 38));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        b.setOnClickListener(tap);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, Ui.dp(this, 38));
        lp.rightMargin = Ui.dp(this, 8);
        chips.addView(b, lp);
    }

    private void paintChips() {
        chips.removeAllViews();
        for (int i = 0; i < Heat.PERIOD.length; i++) {
            final int k = i;
            chip(Heat.PERIOD[i], period == i, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    period = k;
                    Prefs.putInt(HeatActivity.this, "heatPeriod", k);
                    paintChips();
                    repaint();
                }
            });
        }
        chip(sizing == 0 ? "Sized by company" : "Equal tiles", false,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        sizing = 1 - sizing;
                        Prefs.putInt(HeatActivity.this, "heatSize", sizing);
                        paintChips();
                        repaint();
                    }
                });
        chip("Refresh", false, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                load(0);
            }
        });
    }

    private void load(final long maxAge) {
        if (busy) return;
        if (MarketData.netOff) {
            summary.setText("Internet is switched off in Settings.");
            return;
        }
        busy = true;
        summary.setText("Loading 500 companies...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                final double[][] c = HeatData.closes(maxAge, true, new HeatData.Progress() {
                    @Override
                    public void at(final int done, final int total) {
                        handler.post(new Runnable() {
                            @Override
                            public void run() {
                                if (busy && alive) {
                                    summary.setText("Loading " + done + " of " + total + "...");
                                }
                            }
                        });
                    }
                });
                final double[] v = HeatData.caps(HeatActivity.this);
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        busy = false;
                        if (!alive) return;
                        closes = c;
                        caps = v;
                        repaint();
                    }
                });
            }
        }).start();
    }

    private void repaint() {
        int[] n = Heat.count(closes, period);
        if (n[3] == 0) {
            summary.setText(busy ? "Loading..." : "Nothing loaded. Check the internet and tap "
                    + "Refresh.");
            map.invalidate();
            return;
        }
        double[] sec = Heat.sectors(closes, period);
        int best = -1, worst = -1;
        for (int i = 0; i < sec.length; i++) {
            if (Double.isNaN(sec[i])) continue;
            if (best < 0 || sec[i] > sec[best]) best = i;
            if (worst < 0 || sec[i] < sec[worst]) worst = i;
        }
        summary.setText(String.format(Locale.US, "%s: %d up, %d down%s.  Best: %s %+.1f%%.  "
                        + "Worst: %s %+.1f%%.  Full colour at ±%.0f%%.%s",
                Heat.PERIOD[period], n[0], n[1], n[3] < Sp500.ALL.length
                        ? " (" + n[3] + " of " + Sp500.ALL.length + " loaded)" : "",
                Sp500.SECTOR[best], sec[best], Sp500.SECTOR[worst], sec[worst],
                Heat.FULL[period], sizing == 0 && caps == null
                        ? "  Company sizes didn't load, so tiles are equal." : ""));
        map.rebuild();
    }

    private void tapped(int i) {
        if (closes == null || i < 0) return;
        final String sym = Sp500.ALL[i];
        double[] c = closes[i];
        StringBuilder sb = new StringBuilder(Sp500.SECTOR[Sp500.SECTOR_OF[i]]).append("\n\n");
        if (c == null || c.length < 2) {
            sb.append("Prices didn't load for this one.");
        } else {
            sb.append("Last close ").append(MarketData.fmt(c[c.length - 1])).append('\n');
            for (int p = 0; p < 3; p++) {
                double ch = Heat.change(c, p);
                if (!Double.isNaN(ch)) {
                    sb.append(String.format(Locale.US, "%s: %+.2f%%\n", Heat.PERIOD[p], ch));
                }
            }
            if (caps != null && caps[i] > 0) {
                sb.append(String.format(Locale.US, "Company value: $%.0f billion", caps[i] / 1e9));
            }
        }
        new AlertDialog.Builder(this).setTitle(sym).setMessage(sb.toString())
                .setPositiveButton("Open chart", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        startActivity(new Intent(HeatActivity.this, ChartActivity.class)
                                .putExtra("symbol", sym).putExtra("name", sym));
                    }
                })
                .setNegativeButton("Close", null).show();
    }

    /** Draws the tiles. About twice the screen tall, so small companies stay readable. */
    private final class MapView extends View {
        private final Paint fill = new Paint(), text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float[][] tile, block;
        private float downX, downY;

        MapView(Context c) {
            super(c);
            text.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }

        @Override
        protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w);
            int screen = getResources().getDisplayMetrics().heightPixels;
            boolean wide = width > screen;
            setMeasuredDimension(width, (int) (wide ? width * 1.1f : screen * 1.9f));
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            rebuild();
        }

        void rebuild() {
            int w = getWidth(), h = getHeight();
            if (w == 0 || h == 0 || closes == null) {
                invalidate();
                return;
            }
            int n = Sp500.ALL.length, sectors = Sp500.SECTOR.length;
            double[] wt = new double[n], secW = new double[sectors];
            boolean byCap = sizing == 0 && caps != null;
            for (int i = 0; i < n; i++) {
                // Softened so the giants don't squeeze everyone else off the map.
                wt[i] = byCap ? Math.pow(Math.max(caps[i], 2e9), 0.6) : 1;
                secW[Sp500.SECTOR_OF[i]] += wt[i];
            }
            block = Treemap.layout(secW, 0, 0, w, h);
            tile = new float[n][];
            float head = Ui.dp(HeatActivity.this, 15), gap = Ui.dp(HeatActivity.this, 2);
            for (int s = 0; s < sectors; s++) {
                int count = 0;
                for (int i = 0; i < n; i++) if (Sp500.SECTOR_OF[i] == s) count++;
                double[] part = new double[count];
                int[] who = new int[count];
                int k = 0;
                for (int i = 0; i < n; i++) {
                    if (Sp500.SECTOR_OF[i] != s) continue;
                    part[k] = wt[i];
                    who[k++] = i;
                }
                float[] b = block[s];
                float[][] r = Treemap.layout(part, b[0] + gap, b[1] + head,
                        b[2] - b[0] - 2 * gap, b[3] - b[1] - head - gap);
                for (int j = 0; j < count; j++) tile[who[j]] = r[j];
            }
            invalidate();
        }

        @Override
        protected void onDraw(Canvas cv) {
            if (tile == null || closes == null) return;
            float d = getResources().getDisplayMetrics().density;
            double[] sec = Heat.sectors(closes, period);
            for (int i = 0; i < tile.length; i++) {
                float[] r = tile[i];
                if (r == null || r[2] - r[0] < 1 || r[3] - r[1] < 1) continue;
                double ch = Heat.change(closes[i], period);
                fill.setColor(Heat.color(ch, period));
                cv.drawRect(r[0] + 0.5f * d, r[1] + 0.5f * d, r[2] - 0.5f * d, r[3] - 0.5f * d,
                        fill);
                float w = r[2] - r[0], h = r[3] - r[1];
                String sym = Sp500.ALL[i];
                float size = Math.min(13 * d, Math.min(h * 0.42f, w / (sym.length() * 0.76f)));
                if (size < 6.5f * d) continue;
                text.setColor(0xFFFFFFFF);
                text.setTextAlign(Paint.Align.CENTER);
                text.setTextSize(size);
                boolean two = h > size * 2.5f && !Double.isNaN(ch);
                float cx = (r[0] + r[2]) / 2, cy = (r[1] + r[3]) / 2;
                cv.drawText(sym, cx, cy + (two ? -size * 0.1f : size * 0.36f), text);
                if (two) {
                    text.setTextSize(size * 0.72f);
                    text.setColor(0xDDFFFFFF);
                    cv.drawText(String.format(Locale.US, "%+.1f%%", ch), cx, cy + size * 0.85f,
                            text);
                }
            }
            text.setTextAlign(Paint.Align.LEFT);
            text.setTextSize(10.5f * d);
            for (int s = 0; s < block.length; s++) {
                float[] b = block[s];
                if (b[2] - b[0] < 30 * d) continue;
                text.setColor(Ui.TEXT);
                String label = Sp500.SECTOR[s] + (Double.isNaN(sec[s]) ? ""
                        : String.format(Locale.US, "  %+.1f%%", sec[s]));
                float max = b[2] - b[0] - 6 * d;
                while (label.length() > 3 && text.measureText(label) > max) {
                    label = label.substring(0, label.length() - 1);
                }
                cv.drawText(label, b[0] + 3 * d, b[1] + 11.5f * d, text);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                downX = e.getX();
                downY = e.getY();
                return true;
            }
            if (e.getAction() == MotionEvent.ACTION_UP && tile != null) {
                float slop = 12 * getResources().getDisplayMetrics().density;
                if (Math.abs(e.getX() - downX) > slop || Math.abs(e.getY() - downY) > slop) {
                    return true;
                }
                for (int i = 0; i < tile.length; i++) {
                    float[] r = tile[i];
                    if (r != null && e.getX() >= r[0] && e.getX() < r[2] && e.getY() >= r[1]
                            && e.getY() < r[3]) {
                        tapped(i);
                        break;
                    }
                }
            }
            return true;
        }
    }
}
