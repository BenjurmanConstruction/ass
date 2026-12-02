package app.easywake;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The classic three-reel machines: a drawn cabinet with a lit marquee, a pay table on the
 * glass, three spinning reels behind a chrome bezel, red LED meters, a button deck and a
 * handle to pull. ClassicSlotMath decides every result; this only shows it.
 */
public class ClassicSlotActivity extends Activity {
    private final Random rnd = new Random();
    private int machineIdx;
    private ClassicSlotMath.Machine m;
    private CabinetView view;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Tree.owned(this, "classics")) {
            Toast.makeText(this, "Unlock Classic reels on the Casino branch of the skill "
                    + "tree first.", Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        int want = getIntent().getIntExtra("machine", Prefs.getInt(this, "classicMachine", 0));
        setMachine(Math.max(0, Math.min(ClassicSlotMath.MACHINES.length - 1, want)));
        view = new CabinetView(this);
        setContentView(view);
    }

    private void setMachine(int i) {
        machineIdx = i;
        m = ClassicSlotMath.MACHINES[i].solve();
        Prefs.putInt(this, "classicMachine", i);
    }

    private static String pct(double v) {
        return String.format(Locale.US, "%.2f%%", v * 100);
    }

    /** The exact odds, worked out from every possible spin. */
    private void showOdds() {
        StringBuilder sb = new StringBuilder();
        sb.append(m.blurb).append("\n\n");
        sb.append("Payback with every line played:\n");
        for (int c = 1; c <= ClassicSlotMath.MAX_COINS; c++) {
            sb.append("  ").append(c).append(c == 1 ? " coin a line:  " : " coins a line: ")
                    .append(pct(m.rtp[c - 1])).append('\n');
        }
        sb.append(String.format(Locale.US, "\nA spin pays something %.0f%% of the time.\n",
                m.hit * 100));
        sb.append(String.format(Locale.US, "The top award comes about once in %,.0f spins.\n",
                m.topOdds));
        if (m.freeSpins > 0) {
            sb.append(String.format(Locale.US, "Free spins start about once in %,.0f spins.\n",
                    m.bonusOdds));
        }
        sb.append("\nThese are exact: the reels are small enough to count every possible "
                + "spin. Max coins pays back the most because the top award is bigger per "
                + "coin. Over time the machine keeps the rest, so the longer you play, the "
                + "closer you get to losing that share. Fun Coupons are play money.");
        new AlertDialog.Builder(this).setTitle(m.name + " odds").setMessage(sb.toString())
                .setPositiveButton("OK", null).show();
    }

    private void pickMachine() {
        String[] names = new String[ClassicSlotMath.MACHINES.length];
        for (int i = 0; i < names.length; i++) {
            ClassicSlotMath.Machine x = ClassicSlotMath.MACHINES[i].solve();
            names[i] = x.name + "  •  " + x.lines + (x.lines == 1 ? " line" : " lines")
                    + "  •  " + pct(x.rtp[2]);
        }
        new AlertDialog.Builder(this).setTitle("Move to another machine")
                .setSingleChoiceItems(names, machineIdx, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        dlg.dismiss();
                        if (view.busy()) return;
                        setMachine(which);
                        view.reset();
                    }
                }).setNegativeButton("Stay", null).show();
    }

    // ================================================================== symbols

    /** Draws one reel symbol centered on (x, y) in a cell of size s. */
    static void symbol(Canvas c, Paint p, Path path, RectF r, int sym,
                       ClassicSlotMath.Machine m, float x, float y, float s) {
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        switch (sym) {
            case ClassicSlotMath.SEVEN:
                seven(c, p, x, y, s, 0xFFFF6A5A, 0xFFB00012, 0xFF3A0006);
                break;
            case ClassicSlotMath.SEVEN_W:
                seven(c, p, x, y, s, 0xFFFFFFFF, 0xFFBFC6D2, 0xFF1B2A6B);
                break;
            case ClassicSlotMath.SEVEN_B:
                seven(c, p, x, y, s, 0xFF6DB6FF, 0xFF0B3BB5, 0xFF04154A);
                break;
            case ClassicSlotMath.BAR1:
                bars(c, p, r, x, y, s, 1);
                break;
            case ClassicSlotMath.BAR2:
                bars(c, p, r, x, y, s, 2);
                break;
            case ClassicSlotMath.BAR3:
                bars(c, p, r, x, y, s, 3);
                break;
            case ClassicSlotMath.CHERRY:
                cherry(c, p, path, x, y, s);
                break;
            case ClassicSlotMath.WILD:
                wild(c, p, path, x, y, s, m);
                break;
            case ClassicSlotMath.BELL:
                bell(c, p, path, r, x, y, s);
                break;
            case ClassicSlotMath.STAR:
                star(path, x, y, s * 0.40f, s * 0.17f, 5);
                grad(p, y - s * 0.4f, y + s * 0.4f, 0xFFFFF2A8, 0xFFE09A12);
                c.drawPath(path, p);
                outline(c, p, path, s, 0xFF7A4A00);
                break;
            case ClassicSlotMath.SHOE:
                shoe(c, p, path, x, y, s);
                break;
            case ClassicSlotMath.HEART:
                heart(path, x, y, s * 0.36f);
                grad(p, y - s * 0.36f, y + s * 0.36f, 0xFFFF6A7A, 0xFFB0001E);
                c.drawPath(path, p);
                outline(c, p, path, s, 0xFF5A000E);
                break;
            case ClassicSlotMath.SPADE:
                spade(path, x, y, s * 0.36f);
                grad(p, y - s * 0.36f, y + s * 0.36f, 0xFF4A4F5C, 0xFF0B0D12);
                c.drawPath(path, p);
                outline(c, p, path, s, 0xFF000000);
                break;
            case ClassicSlotMath.DIAMOND:
                path.rewind();
                path.moveTo(x, y - s * 0.4f);
                path.lineTo(x + s * 0.28f, y);
                path.lineTo(x, y + s * 0.4f);
                path.lineTo(x - s * 0.28f, y);
                path.close();
                grad(p, y - s * 0.4f, y + s * 0.4f, 0xFFFF7A6A, 0xFFB8001E);
                c.drawPath(path, p);
                outline(c, p, path, s, 0xFF5A000E);
                break;
            case ClassicSlotMath.LEMON:
                fruit(c, p, r, x, y, s * 0.40f, s * 0.29f, 0xFFFFF27A, 0xFFE0B400, 0xFF8A6A00, s);
                p.setColor(0xFFE0B400);
                c.drawCircle(x - s * 0.40f, y, s * 0.05f, p);
                c.drawCircle(x + s * 0.40f, y, s * 0.05f, p);
                break;
            case ClassicSlotMath.ORANGE:
                fruit(c, p, r, x, y, s * 0.33f, s * 0.33f, 0xFFFFB347, 0xFFE06A00, 0xFF8A3A00, s);
                leaf(c, p, path, x + s * 0.04f, y - s * 0.32f, s);
                break;
            case ClassicSlotMath.PLUM:
                fruit(c, p, r, x, y + s * 0.03f, s * 0.30f, s * 0.33f, 0xFFB07AE8, 0xFF4A1A8A,
                        0xFF24083F, s);
                leaf(c, p, path, x + s * 0.02f, y - s * 0.3f, s);
                break;
            case ClassicSlotMath.MELON:
                melon(c, p, path, x, y, s);
                break;
            case ClassicSlotMath.BONUS:
                bonus(c, p, path, x, y, s);
                break;
            default:
                break;
        }
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
    }

    private static void grad(Paint p, float y0, float y1, int top, int bottom) {
        p.setShader(new LinearGradient(0, y0, 0, y1, top, bottom, Shader.TileMode.CLAMP));
    }

    private static void outline(Canvas c, Paint p, Path path, float s, int color) {
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.5f, s * 0.025f));
        p.setColor(color);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }

    private static final Typeface SEVEN_FACE = Typeface.create(Typeface.SERIF,
            Typeface.BOLD_ITALIC);
    private static final Typeface BLOCK_FACE = Typeface.create(Typeface.SANS_SERIF,
            Typeface.BOLD);

    private static void seven(Canvas c, Paint p, float x, float y, float s, int top, int bottom,
                              int edge) {
        p.setTypeface(SEVEN_FACE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(s * 0.98f);
        float base = y + s * 0.34f;
        // A dark edge, then the lit face, then a thin shine.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.10f);
        p.setColor(edge);
        c.drawText("7", x, base, p);
        p.setStrokeWidth(s * 0.045f);
        p.setColor(0xFFFFD86A);
        c.drawText("7", x, base, p);
        p.setStyle(Paint.Style.FILL);
        grad(p, y - s * 0.4f, y + s * 0.36f, top, bottom);
        c.drawText("7", x, base, p);
        p.setShader(null);
        p.setTypeface(null);
    }

    private static void bars(Canvas c, Paint p, RectF r, float x, float y, float s, int n) {
        int[] rim = {0xFFE9C46A, 0xFF7CC7FF, 0xFFFF7A6A};
        float h = n == 1 ? s * 0.30f : n == 2 ? s * 0.24f : s * 0.19f;
        float gap = s * 0.035f;
        float total = n * h + (n - 1) * gap;
        float w = s * 0.78f;
        p.setTypeface(BLOCK_FACE);
        p.setTextAlign(Paint.Align.CENTER);
        for (int i = 0; i < n; i++) {
            float top = y - total / 2 + i * (h + gap);
            r.set(x - w / 2, top, x + w / 2, top + h);
            p.setShader(null);
            p.setColor(rim[n - 1]);
            c.drawRoundRect(r, h * 0.2f, h * 0.2f, p);
            float in = Math.max(1.5f, s * 0.022f);
            r.set(x - w / 2 + in, top + in, x + w / 2 - in, top + h - in);
            grad(p, top, top + h, 0xFF3A3A44, 0xFF08080C);
            c.drawRoundRect(r, h * 0.16f, h * 0.16f, p);
            p.setShader(null);
            p.setColor(0xFFFFFFFF);
            p.setTextSize(h * 0.74f);
            c.drawText("BAR", x, top + h * 0.76f, p);
        }
        p.setTypeface(null);
    }

    private static void fruit(Canvas c, Paint p, RectF r, float x, float y, float rx, float ry,
                              int light, int dark, int edge, float s) {
        r.set(x - rx, y - ry, x + rx, y + ry);
        grad(p, y - ry, y + ry, light, dark);
        c.drawOval(r, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1.5f, s * 0.022f));
        p.setColor(edge);
        c.drawOval(r, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x66FFFFFF);
        r.set(x - rx * 0.55f, y - ry * 0.68f, x - rx * 0.05f, y - ry * 0.3f);
        c.drawOval(r, p);
    }

    private static void leaf(Canvas c, Paint p, Path path, float x, float y, float s) {
        path.rewind();
        path.moveTo(x, y);
        path.quadTo(x + s * 0.12f, y - s * 0.14f, x + s * 0.24f, y - s * 0.06f);
        path.quadTo(x + s * 0.12f, y + s * 0.04f, x, y);
        path.close();
        p.setColor(0xFF2E9E4A);
        c.drawPath(path, p);
    }

    private static void cherry(Canvas c, Paint p, Path path, float x, float y, float s) {
        // Stems meeting at a leaf, then two glossy cherries.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(2f, s * 0.035f));
        p.setColor(0xFF2E7D32);
        path.rewind();
        path.moveTo(x - s * 0.17f, y + s * 0.08f);
        path.quadTo(x - s * 0.08f, y - s * 0.22f, x + s * 0.12f, y - s * 0.36f);
        path.moveTo(x + s * 0.19f, y + s * 0.12f);
        path.quadTo(x + s * 0.2f, y - s * 0.18f, x + s * 0.12f, y - s * 0.36f);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
        leaf(c, p, path, x + s * 0.12f, y - s * 0.36f, s);
        float[][] at = {{x - s * 0.17f, y + s * 0.18f}, {x + s * 0.19f, y + s * 0.22f}};
        for (float[] a : at) {
            float rad = s * 0.19f;
            grad(p, a[1] - rad, a[1] + rad, 0xFFFF5A5A, 0xFF9A0010);
            c.drawCircle(a[0], a[1], rad, p);
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(Math.max(1.5f, s * 0.02f));
            p.setColor(0xFF4A0008);
            c.drawCircle(a[0], a[1], rad, p);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0x88FFFFFF);
            c.drawCircle(a[0] - rad * 0.35f, a[1] - rad * 0.4f, rad * 0.22f, p);
        }
    }

    private static void wild(Canvas c, Paint p, Path path, float x, float y, float s,
                             ClassicSlotMath.Machine m) {
        boolean gold = m.look == ClassicSlotMath.GOLD;
        int light = gold ? 0xFFFFF4B8 : 0xFFE8FBFF, mid = gold ? 0xFFFFC53D : 0xFF7FD8FF,
                dark = gold ? 0xFF9A6200 : 0xFF1560B8, edge = gold ? 0xFF5A3600 : 0xFF0A2E66;
        // A brilliant cut seen from the side: crown on top, long pavilion below.
        float w = s * 0.44f, top = y - s * 0.34f, girdle = y - s * 0.12f, tip = y + s * 0.40f;
        path.rewind();
        path.moveTo(x - w * 0.6f, top);
        path.lineTo(x + w * 0.6f, top);
        path.lineTo(x + w, girdle);
        path.lineTo(x, tip);
        path.lineTo(x - w, girdle);
        path.close();
        grad(p, top, tip, light, dark);
        c.drawPath(path, p);
        p.setShader(null);
        // Facets.
        p.setColor((mid & 0x00FFFFFF) | 0xCC000000);
        path.rewind();
        path.moveTo(x - w * 0.6f, top);
        path.lineTo(x - w * 0.25f, girdle);
        path.lineTo(x - w, girdle);
        path.close();
        path.moveTo(x + w * 0.25f, girdle);
        path.lineTo(x + w, girdle);
        path.lineTo(x, tip);
        path.close();
        c.drawPath(path, p);
        p.setColor(0x99FFFFFF);
        path.rewind();
        path.moveTo(x - w * 0.25f, girdle);
        path.lineTo(x + w * 0.25f, girdle);
        path.lineTo(x + w * 0.6f, top);
        path.lineTo(x - w * 0.6f, top);
        path.close();
        c.drawPath(path, p);
        path.rewind();
        path.moveTo(x - w * 0.6f, top);
        path.lineTo(x + w * 0.6f, top);
        path.lineTo(x + w, girdle);
        path.lineTo(x, tip);
        path.lineTo(x - w, girdle);
        path.close();
        outline(c, p, path, s, edge);
        // The multiplier across it.
        String label = m.wildMult + "X";
        p.setTypeface(BLOCK_FACE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(s * (label.length() > 2 ? 0.36f : 0.44f));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(s * 0.07f);
        p.setColor(0xFF10131C);
        c.drawText(label, x, y + s * 0.13f, p);
        p.setStyle(Paint.Style.FILL);
        p.setColor(gold ? 0xFFFFFFFF : 0xFFFFE45C);
        c.drawText(label, x, y + s * 0.13f, p);
        p.setTypeface(null);
    }

    private static void bell(Canvas c, Paint p, Path path, RectF r, float x, float y, float s) {
        path.rewind();
        path.moveTo(x - s * 0.34f, y + s * 0.22f);
        path.cubicTo(x - s * 0.18f, y + s * 0.10f, x - s * 0.26f, y - s * 0.34f, x, y - s * 0.34f);
        path.cubicTo(x + s * 0.26f, y - s * 0.34f, x + s * 0.18f, y + s * 0.10f, x + s * 0.34f,
                y + s * 0.22f);
        path.close();
        grad(p, y - s * 0.34f, y + s * 0.22f, 0xFFFFF0A0, 0xFFD08A10);
        c.drawPath(path, p);
        outline(c, p, path, s, 0xFF6A3E00);
        r.set(x - s * 0.36f, y + s * 0.19f, x + s * 0.36f, y + s * 0.28f);
        p.setColor(0xFFB87408);
        c.drawRoundRect(r, s * 0.04f, s * 0.04f, p);
        p.setColor(0xFF8A5200);
        c.drawCircle(x, y + s * 0.33f, s * 0.06f, p);
        c.drawCircle(x, y - s * 0.36f, s * 0.045f, p);
        p.setColor(0x77FFFFFF);
        r.set(x - s * 0.15f, y - s * 0.24f, x - s * 0.05f, y + s * 0.05f);
        c.drawOval(r, p);
    }

    private static void star(Path path, float x, float y, float outer, float inner, int points) {
        path.rewind();
        for (int i = 0; i < points * 2; i++) {
            double a = -Math.PI / 2 + i * Math.PI / points;
            float rad = i % 2 == 0 ? outer : inner;
            float px = x + (float) Math.cos(a) * rad, py = y + (float) Math.sin(a) * rad;
            if (i == 0) path.moveTo(px, py);
            else path.lineTo(px, py);
        }
        path.close();
    }

    private static void shoe(Canvas c, Paint p, Path path, float x, float y, float s) {
        // A thick U, open at the bottom, drawn as an outer and an inner arc.
        float ro = s * 0.36f, ri = s * 0.20f, cy = y - s * 0.04f;
        path.rewind();
        int n = 14;
        for (int i = 0; i <= n; i++) {
            double a = Math.PI * 0.82 + i * (Math.PI * 1.36) / n;
            float px = x + (float) Math.cos(a) * ro, py = cy + (float) Math.sin(a) * ro * 1.08f;
            if (i == 0) path.moveTo(px, py);
            else path.lineTo(px, py);
        }
        for (int i = n; i >= 0; i--) {
            double a = Math.PI * 0.86 + i * (Math.PI * 1.28) / n;
            path.lineTo(x + (float) Math.cos(a) * ri, cy + (float) Math.sin(a) * ri * 1.08f);
        }
        path.close();
        grad(p, cy - ro, cy + ro, 0xFFF4F6FA, 0xFF6A7382);
        c.drawPath(path, p);
        outline(c, p, path, s, 0xFF2A303A);
        p.setColor(0xFF2A303A);
        for (int i = 0; i < 5; i++) {
            double a = Math.PI * 1.05 + i * (Math.PI * 0.9) / 4;
            c.drawCircle(x + (float) Math.cos(a) * (ro + ri) / 2,
                    cy + (float) Math.sin(a) * (ro + ri) / 2 * 1.08f, s * 0.022f, p);
        }
    }

    private static void heart(Path path, float x, float y, float r) {
        path.rewind();
        path.moveTo(x, y + r);
        path.cubicTo(x - r * 1.5f, y - r * 0.1f, x - r * 0.9f, y - r * 1.25f, x, y - r * 0.45f);
        path.cubicTo(x + r * 0.9f, y - r * 1.25f, x + r * 1.5f, y - r * 0.1f, x, y + r);
        path.close();
    }

    private static void spade(Path path, float x, float y, float r) {
        path.rewind();
        path.moveTo(x, y - r * 1.05f);
        path.cubicTo(x + r * 1.5f, y + r * 0.1f, x + r * 0.9f, y + r * 0.95f, x + r * 0.1f,
                y + r * 0.45f);
        path.lineTo(x + r * 0.32f, y + r * 1.05f);
        path.lineTo(x - r * 0.32f, y + r * 1.05f);
        path.lineTo(x - r * 0.1f, y + r * 0.45f);
        path.cubicTo(x - r * 0.9f, y + r * 0.95f, x - r * 1.5f, y + r * 0.1f, x, y - r * 1.05f);
        path.close();
    }

    private static void melon(Canvas c, Paint p, Path path, float x, float y, float s) {
        // A slice: a half disc of rind, then the flesh and seeds.
        float r = s * 0.40f, cy = y - s * 0.12f;
        int n = 16;
        for (int layer = 0; layer < 3; layer++) {
            float rad = layer == 0 ? r : layer == 1 ? r * 0.88f : r * 0.80f;
            path.rewind();
            for (int i = 0; i <= n; i++) {
                double a = i * Math.PI / n;
                float px = x + (float) Math.cos(a) * rad, py = cy + (float) Math.sin(a) * rad;
                if (i == 0) path.moveTo(px, py);
                else path.lineTo(px, py);
            }
            path.close();
            p.setShader(null);
            if (layer == 2) grad(p, cy, cy + rad, 0xFFFF6A6A, 0xFFD81B3A);
            else p.setColor(layer == 0 ? 0xFF1E7A34 : 0xFFE8F6C8);
            c.drawPath(path, p);
        }
        p.setShader(null);
        p.setColor(0xFF2A0A10);
        float[][] seeds = {{-0.2f, 0.12f}, {0, 0.2f}, {0.2f, 0.12f}, {-0.1f, 0.05f}, {0.1f, 0.05f}};
        for (float[] sd : seeds) c.drawCircle(x + sd[0] * s, cy + sd[1] * s, s * 0.022f, p);
    }

    private static void bonus(Canvas c, Paint p, Path path, float x, float y, float s) {
        star(path, x, y, s * 0.46f, s * 0.36f, 12);
        grad(p, y - s * 0.46f, y + s * 0.46f, 0xFFFFE45C, 0xFFFF5A00);
        c.drawPath(path, p);
        outline(c, p, path, s, 0xFF7A1E00);
        grad(p, y - s * 0.3f, y + s * 0.3f, 0xFFB01010, 0xFF5A0000);
        c.drawCircle(x, y, s * 0.30f, p);
        p.setShader(null);
        p.setTypeface(BLOCK_FACE);
        p.setTextAlign(Paint.Align.CENTER);
        p.setColor(0xFFFFF4B8);
        p.setTextSize(s * 0.17f);
        c.drawText("FREE", x, y - s * 0.02f, p);
        c.drawText("SPINS", x, y + s * 0.15f, p);
        p.setTypeface(null);
    }

    // ================================================================== the cabinet

    final class CabinetView extends View {
        private static final int IDLE = 0, SPINNING = 1, PAYING = 2;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF r = new RectF();
        private final float d;

        private int denomIdx, coins = 1, lines = 1;
        private int state = IDLE;
        private long spinStart;
        private final float[] pos = new float[3];
        private final float[] from = new float[3];
        private final boolean[] stopped = new boolean[3];
        private ClassicSlotMath.Spin spin;
        /** Free spins already rolled and paid for, waiting to be shown. */
        private final List<ClassicSlotMath.Spin> queue = new ArrayList<>();
        private int freeLeft, freeTotal;
        private boolean freeNow;
        /** Winnings already in the wallet that the meters haven't counted up yet. */
        private long pending;
        private long shownWin, payStart;
        private int lastWin;
        private String banner = "";
        private long bannerAt;
        private float leverPull;
        private boolean leverHeld;

        // Where things are, set in layout().
        private final RectF cab = new RectF(), marquee = new RectF(), glass = new RectF(),
                win = new RectF(), meters = new RectF(), deck = new RectF(), lever = new RectF(),
                back = new RectF(), oddsBtn = new RectF(), moveBtn = new RectF();
        private final RectF[] btn = {new RectF(), new RectF(), new RectF(), new RectF(),
                new RectF()};
        private float cell;

        CabinetView(Context c) {
            super(c);
            d = getResources().getDisplayMetrics().density;
            denomIdx = Math.max(0, Math.min(ClassicSlotMath.DENOMS.length - 1,
                    Prefs.getInt(c, "classicDenom", 1)));
            reset();
        }

        boolean busy() {
            return state != IDLE || freeLeft > 0 || !queue.isEmpty();
        }

        /** A fresh machine: reels parked on a random stop, bets back to the start. */
        void reset() {
            lines = m.lines;
            coins = Math.max(1, Math.min(ClassicSlotMath.MAX_COINS,
                    Prefs.getInt(getContext(), "classicCoins", 1)));
            for (int i = 0; i < 3; i++) pos[i] = rnd.nextInt(m.strip[i].length);
            spin = null;
            lastWin = 0;
            shownWin = 0;
            state = IDLE;
            banner = "";
            if (getWidth() > 0) layout(getWidth(), getHeight());
            invalidate();
        }

        private int denom() {
            return ClassicSlotMath.DENOMS[denomIdx];
        }

        private int betCoins() {
            return lines * coins;
        }

        // ---------------------------------------------------------------- playing

        private void startSpin() {
            if (state != IDLE) return;
            ClassicSlotMath.Spin next;
            if (!queue.isEmpty()) {
                next = queue.remove(0);
                freeLeft--;
                freeNow = true;
            } else {
                freeNow = false;
                int cost = betCoins() * denom();
                Context ctx = getContext();
                if (Wallet.coupons(ctx) - pending < cost) {
                    say("Not enough Fun Coupons for that bet.");
                    return;
                }
                next = ClassicSlotMath.spin(m, rnd, lines, coins, 1);
                // Roll any free spins now and pay for the lot, so nothing is lost if the
                // app closes mid-feature. The meters catch up as each one is shown.
                long won = next.total;
                if (next.bonus) {
                    int left = m.freeSpins;
                    while (left > 0 && queue.size() < 200) {
                        left--;
                        ClassicSlotMath.Spin f = ClassicSlotMath.spin(m, rnd, lines, coins,
                                m.freeMult);
                        queue.add(f);
                        won += f.total;
                        if (f.bonus) left += m.freeSpins;
                    }
                    freeLeft = queue.size();
                    freeTotal = queue.size();
                }
                long net = won * denom() - cost;
                Wallet.addCoupons(ctx, (int) Math.max(Integer.MIN_VALUE, Math.min(
                        Integer.MAX_VALUE, net)));
                pending += won * denom();
                Stats.bet(ctx, "classic", cost, (int) Math.min(Integer.MAX_VALUE, won * denom()));
                shownWin = 0;
            }
            spin = next;
            lastWin = 0;
            for (int i = 0; i < 3; i++) {
                from[i] = pos[i];
                stopped[i] = false;
            }
            spinStart = SystemClock.uptimeMillis();
            state = SPINNING;
            Sfx.play(getContext(), Sfx.SPIN);
            invalidate();
        }

        private void say(String s) {
            banner = s;
            bannerAt = SystemClock.uptimeMillis();
            invalidate();
        }

        /** When each reel lands, in seconds after the handle is pulled. */
        private float stopTime(int reel) {
            return 0.75f + reel * 0.38f;
        }

        private static final float SPEED = 16f, EASE = 0.28f;

        /** Moves the reels; returns true when all three have landed. */
        private boolean roll(long now) {
            float t = (now - spinStart) / 1000f;
            boolean all = true;
            for (int i = 0; i < 3; i++) {
                int n = m.strip[i].length;
                float left = stopTime(i) - t;
                if (left <= 0) {
                    // A small bounce as it settles.
                    float u = Math.min(1, -left / 0.16f);
                    pos[i] = spin.stop[i] - 0.10f * (float) Math.sin(Math.PI * u) * (1 - u);
                    if (!stopped[i]) {
                        stopped[i] = true;
                        Sfx.play(getContext(), Sfx.CLICK);
                        performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    }
                    if (u < 1) all = false;
                } else {
                    float dist = left > EASE ? SPEED * EASE / 2 + SPEED * (left - EASE)
                            : SPEED * left * left / (2 * EASE);
                    pos[i] = spin.stop[i] + dist;
                    all = false;
                }
                pos[i] = ((pos[i] % n) + n) % n;
            }
            return all;
        }

        private void landed() {
            for (int i = 0; i < 3; i++) pos[i] = spin.stop[i];
            lastWin = spin.total;
            if (spin.total > 0) {
                state = PAYING;
                payStart = SystemClock.uptimeMillis();
                int betNow = Math.max(1, betCoins());
                Sfx.play(getContext(), spin.top ? Sfx.JACKPOT
                        : spin.total >= betNow * 10 ? Sfx.BIG_WIN : Sfx.WIN);
                if (spin.top) say("TOP AWARD!");
                else if (spin.total >= betNow * 25) say("HUGE WIN!");
                else if (spin.total >= betNow * 10) say("BIG WIN!");
            } else {
                finishSpin();
            }
            if (spin.bonus) {
                say(freeNow ? "+" + m.freeSpins + " MORE FREE SPINS!"
                        : m.freeSpins + " FREE SPINS, WINS x" + m.freeMult + "!");
                Sfx.play(getContext(), Sfx.BIG_WIN);
            }
        }

        private void finishSpin() {
            pending -= (long) spin.total * denom();
            if (pending < 0) pending = 0;
            shownWin += spin.total;
            state = IDLE;
            if (!queue.isEmpty()) {
                // The next free spin starts by itself after a breath.
                postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        if (state == IDLE && !queue.isEmpty()) startSpin();
                    }
                }, spin.total > 0 ? 500 : 250);
            } else if (freeTotal > 0) {
                say("Free spins paid " + String.format(Locale.US, "%,d", shownWin) + " coins");
                freeTotal = 0;
            }
        }

        // ---------------------------------------------------------------- layout

        private void layout(int w, int h) {
            float pad = 8 * d;
            float ch = h - 2 * pad;
            float cw = Math.min(w * 0.60f, ch * 1.18f);
            cab.set((w - cw) / 2, pad, (w + cw) / 2, h - pad);
            float in = cw * 0.045f;
            marquee.set(cab.left + in, cab.top + in * 0.7f, cab.right - in, cab.top + ch * 0.15f);
            deck.set(cab.left + in, cab.bottom - ch * 0.15f, cab.right - in, cab.bottom - in * 0.6f);
            meters.set(cab.left + in, deck.top - ch * 0.105f, cab.right - in, deck.top - in * 0.35f);
            float top = marquee.bottom + in * 0.5f, bottom = meters.top - in * 0.5f;
            // Three square cells across, three rows tall, as big as fits.
            float tagW = m.lines > 1 ? cw * 0.07f : cw * 0.045f;
            float availW = cw - 2 * in - 2 * tagW, availH = bottom - top;
            float gap = availW * 0.025f;
            cell = Math.min((availW - 2 * gap) / 3, availH / 2.6f);
            float ww = cell * 3 + gap * 2, wh = cell * 2.6f;
            win.set(cab.centerX() - ww / 2, (top + bottom) / 2 - wh / 2, cab.centerX() + ww / 2,
                    (top + bottom) / 2 + wh / 2);
            glass.set(pad, pad + 44 * d, cab.left - pad, h - pad);
            lever.set(cab.right + pad, cab.top + ch * 0.18f, Math.min(w - pad,
                    cab.right + pad + 70 * d), cab.top + ch * 0.72f);
            back.set(pad, pad, pad + 86 * d, pad + 36 * d);
            oddsBtn.set(w - pad - 96 * d, pad, w - pad, pad + 36 * d);
            moveBtn.set(w - pad - 96 * d, h - pad - 40 * d, w - pad, h - pad);
            float bw = deck.width() / 5f;
            for (int i = 0; i < 5; i++) {
                btn[i].set(deck.left + i * bw + 3 * d, deck.top + 3 * d,
                        deck.left + (i + 1) * bw - 3 * d, deck.bottom - 3 * d);
            }
        }

        @Override
        protected void onSizeChanged(int w, int h, int ow, int oh) {
            layout(w, h);
        }

        // ---------------------------------------------------------------- drawing

        private int[] metal() {
            switch (m.look) {
                case ClassicSlotMath.GOLD:
                    return new int[]{0xFFFFE9A6, 0xFFC8922A, 0xFF6E4A0C};
                case ClassicSlotMath.VINTAGE:
                    return new int[]{0xFF8A5A32, 0xFF5A3418, 0xFF2A160A};
                case ClassicSlotMath.NEON:
                    return new int[]{0xFF2A2E3C, 0xFF14161E, 0xFF07080C};
                default:
                    return new int[]{0xFFF2F4F8, 0xFFA9B0BC, 0xFF4A505C};
            }
        }

        private void plate(Canvas c, RectF b, float rad, int top, int bottom) {
            p.setShader(new LinearGradient(0, b.top, 0, b.bottom, top, bottom,
                    Shader.TileMode.CLAMP));
            c.drawRoundRect(b, rad, rad, p);
            p.setShader(null);
        }

        private void label(Canvas c, String s, float x, float y, float size, int color,
                           Paint.Align align) {
            p.setTypeface(BLOCK_FACE);
            p.setTextAlign(align);
            p.setTextSize(size);
            p.setColor(color);
            c.drawText(s, x, y, p);
            p.setTypeface(null);
        }

        @Override
        protected void onDraw(Canvas c) {
            long now = SystemClock.uptimeMillis();
            int w = getWidth(), h = getHeight();
            if (cab.isEmpty()) layout(w, h);
            boolean moving = false;

            if (state == SPINNING) {
                if (roll(now)) landed();
                moving = true;
            }
            int showing = lastWin;
            if (state == PAYING) {
                // The win meter counts up; bigger wins take a little longer.
                float dur = Math.min(2600, 500 + spin.total * 12f);
                float u = Math.max(0, Math.min(1, (now - payStart) / dur));
                showing = Math.round(spin.total * u);
                if (u >= 1) finishSpin();
                moving = true;
            }

            // The room.
            p.setShader(new LinearGradient(0, 0, 0, h, 0xFF1B1024, 0xFF07060B,
                    Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);

            // ---- the cabinet body
            int[] mt = metal();
            plate(c, cab, 22 * d, mt[0], mt[2]);
            r.set(cab.left + 4 * d, cab.top + 4 * d, cab.right - 4 * d, cab.bottom - 4 * d);
            plate(c, r, 18 * d, mt[1], mt[2]);
            if (m.look == ClassicSlotMath.NEON) {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(3 * d);
                p.setColor(m.accent);
                c.drawRoundRect(r, 18 * d, 18 * d, p);
                p.setStyle(Paint.Style.FILL);
            }

            marquee(c, now);
            reels(c, now);
            meters(c, showing);
            deck(c);
            glass(c);
            lever(c);

            // Corner buttons.
            small(c, back, "← Leave");
            small(c, oddsBtn, "Odds");
            small(c, moveBtn, "Machines");

            // A message across the reels for a moment.
            if (!banner.isEmpty()) {
                float age = (now - bannerAt) / 1000f;
                if (age < 2.4f) {
                    moving = true;
                    float a = age > 1.9f ? 1 - (age - 1.9f) / 0.5f : 1;
                    r.set(win.left - 6 * d, win.centerY() - cell * 0.30f, win.right + 6 * d,
                            win.centerY() + cell * 0.30f);
                    p.setColor(((int) (a * 0xE6) << 24) | 0x0A0A10);
                    c.drawRoundRect(r, 12 * d, 12 * d, p);
                    float size = Math.min(cell * 0.34f, r.width() / (banner.length() * 0.62f));
                    label(c, banner, r.centerX(), r.centerY() + size * 0.36f, size,
                            ((int) (a * 255) << 24) | 0xFFE45C, Paint.Align.CENTER);
                } else {
                    banner = "";
                }
            }
            if (state == IDLE && !queue.isEmpty()) moving = true;
            if (moving || leverPull > 0.01f) postInvalidateOnAnimation();
        }

        private void small(Canvas c, RectF b, String s) {
            p.setColor(0x33FFFFFF);
            c.drawRoundRect(b, b.height() / 2, b.height() / 2, p);
            label(c, s, b.centerX(), b.centerY() + 5 * d, 14 * d, 0xFFFFFFFF, Paint.Align.CENTER);
        }

        private void marquee(Canvas c, long now) {
            int dark = mixColor(m.accent, 0xFF000000, 0.72f);
            plate(c, marquee, 10 * d, mixColor(m.accent, 0xFF000000, 0.25f), dark);
            // Chaser bulbs round the edge.
            int n = 22;
            int lit = (int) ((now / 110) % 3);
            for (int i = 0; i < n; i++) {
                float x = marquee.left + 9 * d + i * (marquee.width() - 18 * d) / (n - 1);
                for (int row = 0; row < 2; row++) {
                    float y = row == 0 ? marquee.top + 7 * d : marquee.bottom - 7 * d;
                    boolean on = (i + row) % 3 == lit || state == PAYING;
                    p.setColor(on ? 0xFFFFF6C8 : 0xFF6A5A30);
                    c.drawCircle(x, y, 2.6f * d, p);
                }
            }
            String name = m.name.toUpperCase(Locale.US);
            float size = Math.min(marquee.height() * 0.50f,
                    marquee.width() / (name.length() * 0.66f));
            p.setTypeface(BLOCK_FACE);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTextSize(size);
            float y = marquee.centerY() + size * 0.36f;
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(size * 0.16f);
            p.setColor(0xFF12060A);
            c.drawText(name, marquee.centerX(), y, p);
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(0, y - size, 0, y, 0xFFFFFFFF, 0xFFFFD86A,
                    Shader.TileMode.CLAMP));
            c.drawText(name, marquee.centerX(), y, p);
            p.setShader(null);
            p.setTypeface(null);
        }

        private float rowY(int row) {
            return win.centerY() + (row - 1) * cell * 0.86f;
        }

        private void reels(Canvas c, long now) {
            float gap = (win.width() - cell * 3) / 2;
            // The bezel.
            r.set(win.left - 9 * d, win.top - 9 * d, win.right + 9 * d, win.bottom + 9 * d);
            plate(c, r, 12 * d, 0xFFFDFDFD, 0xFF6F7682);
            r.set(win.left - 4 * d, win.top - 4 * d, win.right + 4 * d, win.bottom + 4 * d);
            p.setColor(0xFF07080B);
            c.drawRoundRect(r, 8 * d, 8 * d, p);

            boolean winFlash = state == PAYING && (now / 220) % 2 == 0;
            for (int reel = 0; reel < 3; reel++) {
                float x0 = win.left + reel * (cell + gap);
                r.set(x0, win.top, x0 + cell, win.bottom);
                c.save();
                c.clipRect(r);
                // The strip: warm white, as if lit from behind.
                p.setShader(new LinearGradient(x0, 0, x0 + cell, 0,
                        new int[]{0xFFE9E4D6, 0xFFFFFDF4, 0xFFE9E4D6}, new float[]{0, 0.5f, 1},
                        Shader.TileMode.CLAMP));
                c.drawRect(r, p);
                p.setShader(null);
                int n = m.strip[reel].length;
                int base = (int) Math.floor(pos[reel]);
                float frac = pos[reel] - base;
                boolean fast = state == SPINNING && !stopped[reel];
                for (int k = -2; k <= 3; k++) {
                    int idx = ((base + k) % n + n) % n;
                    float y = win.centerY() + (k - frac) * cell * 0.86f;
                    if (y < win.top - cell || y > win.bottom + cell) continue;
                    symbol(c, p, path, r, m.strip[reel][idx], m, x0 + cell / 2, y, cell * 0.92f);
                }
                r.set(x0, win.top, x0 + cell, win.bottom);
                if (fast) {
                    // Speed streaks.
                    p.setColor(0x66FFFDF4);
                    c.drawRect(r, p);
                }
                // The reel curves away at the top and bottom. One-line machines fade
                // the rows above and below; the others keep all three rows readable.
                float edge = m.lines > 1 ? 0.10f : 0.27f;
                int shade = m.lines > 1 ? 0xAA000000 : 0xE6000000;
                p.setShader(new LinearGradient(0, win.top, 0, win.bottom,
                        new int[]{shade, 0x00000000, 0x00000000, shade},
                        new float[]{0, edge, 1 - edge, 1}, Shader.TileMode.CLAMP));
                c.drawRect(r, p);
                p.setShader(null);
                c.restore();
            }

            // Paylines: a tag on each side, and the line itself when it is lit.
            int[] colors = {0xFFFF3B30, 0xFF34C759, 0xFF0A84FF, 0xFFFFCC00, 0xFFFF2D95};
            for (int l = 0; l < m.lines; l++) {
                boolean played = l < lines;
                boolean won = spin != null && state != SPINNING && spin.lineWin[l] > 0;
                float y0 = rowY(ClassicSlotMath.LINES[l][0]), y1 = rowY(ClassicSlotMath.LINES[l][2]);
                // Diagonals get their tags nudged so they don't sit on the straight lines.
                float nudge = l >= 3 ? cell * 0.20f * (l == 3 ? 1 : -1) : 0;
                float ty0 = l >= 3 ? y0 + nudge : y0, ty1 = l >= 3 ? y1 - nudge : y1;
                int col = played ? colors[l] : 0xFF4A4E58;
                if (m.lines > 1) {
                    float tw = cell * 0.26f, th = cell * 0.2f;
                    for (int side = 0; side < 2; side++) {
                        float cx = side == 0 ? win.left - 9 * d - tw / 2 - 2 * d
                                : win.right + 9 * d + tw / 2 + 2 * d;
                        float cy = side == 0 ? ty0 : ty1;
                        r.set(cx - tw / 2, cy - th / 2, cx + tw / 2, cy + th / 2);
                        p.setColor(col);
                        c.drawRoundRect(r, th * 0.3f, th * 0.3f, p);
                        label(c, String.valueOf(l + 1), cx, cy + th * 0.3f, th * 0.8f,
                                played ? 0xFF000000 : 0xFF9AA0AA, Paint.Align.CENTER);
                    }
                } else {
                    // One line: the classic pointers either side of the window.
                    for (int side = 0; side < 2; side++) {
                        float tip = side == 0 ? win.left - 3 * d : win.right + 3 * d;
                        float dir = side == 0 ? -1 : 1;
                        path.rewind();
                        path.moveTo(tip, y0);
                        path.lineTo(tip + dir * cell * 0.16f, y0 - cell * 0.09f);
                        path.lineTo(tip + dir * cell * 0.16f, y0 + cell * 0.09f);
                        path.close();
                        p.setColor(0xFFFF3B30);
                        c.drawPath(path, p);
                    }
                }
                if ((won && winFlash) || (m.lines == 1 && state != SPINNING)) {
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(won ? 4 * d : 1.5f * d);
                    p.setColor(won ? colors[l] : 0x88FF3B30);
                    c.drawLine(win.left, y0, win.right, y1, p);
                    p.setStyle(Paint.Style.FILL);
                }
            }
            // A sheen across the glass.
            path.rewind();
            path.moveTo(win.left, win.top);
            path.lineTo(win.left + win.width() * 0.42f, win.top);
            path.lineTo(win.left + win.width() * 0.18f, win.bottom);
            path.lineTo(win.left, win.bottom);
            path.close();
            p.setColor(0x0FFFFFFF);
            c.drawPath(path, p);
        }

        private void led(Canvas c, RectF b, String caption, String value, int digits) {
            p.setColor(0xFF050305);
            c.drawRoundRect(b, 6 * d, 6 * d, p);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f * d);
            p.setColor(0xFF5A5F6A);
            c.drawRoundRect(b, 6 * d, 6 * d, p);
            p.setStyle(Paint.Style.FILL);
            label(c, caption, b.centerX(), b.top + b.height() * 0.26f, b.height() * 0.19f,
                    0xFFC9CED6, Paint.Align.CENTER);
            p.setTypeface(Typeface.MONOSPACE);
            p.setFakeBoldText(true);
            p.setTextAlign(Paint.Align.RIGHT);
            float size = Math.min(b.height() * 0.52f, b.width() / (digits * 0.64f));
            p.setTextSize(size);
            float x = b.right - 8 * d, y = b.bottom - b.height() * 0.14f;
            StringBuilder ghost = new StringBuilder();
            for (int i = 0; i < digits; i++) ghost.append('8');
            p.setColor(0xFF2A0606);
            c.drawText(ghost.toString(), x, y, p);
            p.setColor(0xFFFF2A1E);
            c.drawText(value, x, y, p);
            p.setFakeBoldText(false);
            p.setTypeface(null);
        }

        private void meters(Canvas c, int showingWin) {
            float gw = meters.width();
            float gap = 6 * d;
            long fc = Math.max(0, Wallet.coupons(getContext()) - pending
                    + (state == PAYING ? (long) showingWin * denom() : 0));
            RectF a = new RectF(meters.left, meters.top, meters.left + gw * 0.42f - gap,
                    meters.bottom);
            RectF b = new RectF(a.right + gap, meters.top, a.right + gap + gw * 0.2f, meters.bottom);
            RectF e = new RectF(b.right + gap, meters.top, meters.right, meters.bottom);
            led(c, a, "CREDITS (" + denom() + " FC COINS)", String.valueOf(fc / denom()), 8);
            led(c, b, freeNow && state != IDLE ? "FREE SPIN" : "BET",
                    String.valueOf(betCoins()), 3);
            led(c, e, freeTotal > 0 ? "FREE SPINS LEFT " + queue.size() : "WINNER PAID",
                    String.valueOf(freeTotal > 0 ? shownWin + (state == PAYING ? showingWin : 0)
                            : showingWin), 7);
        }

        private void deckButton(Canvas c, RectF b, String top, String bottom, int color,
                                boolean lit) {
            r.set(b.left, b.top + 3 * d, b.right, b.bottom + 2 * d);
            p.setColor(0x99000000);
            c.drawRoundRect(r, 9 * d, 9 * d, p);
            plate(c, b, 9 * d, lit ? mixColor(color, 0xFFFFFFFF, 0.35f)
                    : mixColor(color, 0xFF000000, 0.35f), mixColor(color, 0xFF000000,
                    lit ? 0.25f : 0.65f));
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f * d);
            p.setColor(0x66FFFFFF);
            c.drawRoundRect(b, 9 * d, 9 * d, p);
            p.setStyle(Paint.Style.FILL);
            float size = Math.min(b.height() * 0.26f, b.width() / 6.2f);
            int ink = lit ? 0xFF14100A : 0xFFFFFFFF;
            if (bottom.isEmpty()) {
                label(c, top, b.centerX(), b.centerY() + size * 0.5f, size * 1.35f, ink,
                        Paint.Align.CENTER);
            } else {
                label(c, top, b.centerX(), b.centerY() - size * 0.15f, size, ink,
                        Paint.Align.CENTER);
                label(c, bottom, b.centerX(), b.centerY() + size * 1.05f, size, ink,
                        Paint.Align.CENTER);
            }
        }

        private void deck(Canvas c) {
            boolean idle = state == IDLE && queue.isEmpty();
            deckButton(c, btn[0], "COIN", denom() + " FC", 0xFF4A90E2, false);
            deckButton(c, btn[1], "LINES", m.lines == 1 ? "1" : lines + " of " + m.lines,
                    0xFF8E6AD8, false);
            deckButton(c, btn[2], "BET ONE", coins + (coins == 1 ? " coin" : " coins"),
                    0xFF2EAD5B, false);
            deckButton(c, btn[3], "BET MAX", "& spin", 0xFFE0792A, idle);
            deckButton(c, btn[4], "SPIN", "", 0xFFE5262B, idle);
        }

        /** The pay table, as printed on the glass beside the reels. */
        private void glass(Canvas c) {
            if (glass.width() < 90 * d) return;
            plate(c, glass, 12 * d, 0xFF16121C, 0xFF0A080E);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * d);
            p.setColor(mixColor(m.accent, 0xFF000000, 0.3f));
            c.drawRoundRect(glass, 12 * d, 12 * d, p);
            p.setStyle(Paint.Style.FILL);
            List<int[]> rows = payRows();
            float head = 22 * d;
            label(c, "PAYS PER COIN", glass.centerX(), glass.top + head * 0.8f, 12 * d,
                    0xFFFFD86A, Paint.Align.CENTER);
            float rowH = Math.min(30 * d, (glass.height() - head - 26 * d) / rows.size());
            float ic = Math.min(rowH * 0.92f, glass.width() / 5.2f);
            float y = glass.top + head + rowH / 2;
            for (int[] row : rows) {
                float x = glass.left + 8 * d + ic / 2;
                for (int k = 0; k < 3; k++) {
                    int sym = row[k];
                    if (sym == -1) {
                        label(c, "any", x, y + ic * 0.14f, ic * 0.36f, 0xFF9AA0AA,
                                Paint.Align.CENTER);
                    } else if (sym == -2) {
                        label(c, "7s", x, y + ic * 0.16f, ic * 0.44f, 0xFFFF6A5A,
                                Paint.Align.CENTER);
                    } else if (sym == -3) {
                        label(c, "bars", x, y + ic * 0.14f, ic * 0.34f, 0xFFE9C46A,
                                Paint.Align.CENTER);
                    } else if (sym > 0) {
                        symbol(c, p, path, r, sym, m, x, y, ic);
                    }
                    x += ic * 1.02f;
                }
                label(c, String.format(Locale.US, "%,d", row[3]), glass.right - 8 * d,
                        y + ic * 0.16f, Math.min(15 * d, ic * 0.5f), 0xFFFFFFFF,
                        Paint.Align.RIGHT);
                y += rowH;
            }
            String foot = m.top[2] > m.top[0] * 3
                    ? "Top award at 3 coins: " + String.format(Locale.US, "%,d", m.top[2])
                    : "";
            if (m.freeSpins > 0) foot = "3 FREE SPINS symbols: " + m.freeSpins + " spins x" + m.freeMult;
            if (m.wildMult > 0 && m.freeSpins == 0) {
                foot = m.wildMult + "X wild: x" + m.wildMult + ", two x" + m.wildMult * m.wildMult
                        + ". " + foot;
            }
            float fs = Math.min(10.5f * d, glass.width() / (foot.length() * 0.52f + 1));
            label(c, foot, glass.centerX(), glass.bottom - 9 * d, fs, 0xFFC9CED6,
                    Paint.Align.CENTER);
        }

        /** Rows for the glass: three symbols (or -1 any, -2 sevens, -3 bars) and the pay. */
        private List<int[]> payRows() {
            List<int[]> out = new ArrayList<>();
            if (m.ordered != null) {
                out.add(new int[]{m.ordered[0], m.ordered[1], m.ordered[2], m.top[0]});
            } else if (m.wildMult > 0) {
                out.add(new int[]{ClassicSlotMath.WILD, ClassicSlotMath.WILD, ClassicSlotMath.WILD,
                        m.top[0]});
            } else {
                out.add(new int[]{m.topSym, m.topSym, m.topSym, m.top[0]});
            }
            // Three of a kind, best first.
            boolean[] used = new boolean[ClassicSlotMath.SYMBOLS];
            for (int n = 0; n < ClassicSlotMath.SYMBOLS; n++) {
                int best = -1;
                for (int s = 1; s < ClassicSlotMath.SYMBOLS; s++) {
                    if (!used[s] && m.pay3[s] > 0 && (best < 0 || m.pay3[s] > m.pay3[best])) {
                        best = s;
                    }
                }
                if (best < 0) break;
                used[best] = true;
                out.add(new int[]{best, best, best, m.pay3[best]});
                if (m.anySeven > 0 && ClassicSlotMath.seven(best) && !moreSevens(used)) {
                    out.add(new int[]{-2, -2, -2, m.anySeven});
                }
            }
            if (m.anyBar > 0) out.add(new int[]{-3, -3, -3, m.anyBar});
            if (m.fruit2 > 0) out.add(new int[]{m.fruit, m.fruit, -1, m.fruit2});
            if (m.fruit1 > 0) out.add(new int[]{m.fruit, -1, -1, m.fruit1});
            if (m.anyThree > 0) out.add(new int[]{-1, -1, -1, m.anyThree});
            return out;
        }

        private boolean moreSevens(boolean[] used) {
            for (int s = 1; s < ClassicSlotMath.SYMBOLS; s++) {
                if (ClassicSlotMath.seven(s) && m.pay3[s] > 0 && !used[s]) return true;
            }
            return false;
        }

        private void lever(Canvas c) {
            if (lever.width() < 40 * d) return;
            if (!leverHeld && leverPull > 0) leverPull = Math.max(0, leverPull - 0.09f);
            float x = lever.centerX();
            float top = lever.top + 22 * d, bottom = lever.bottom - 16 * d;
            float knobY = top + (bottom - top) * 0.55f * leverPull;
            // The slot it rides in, the arm, and the knob.
            r.set(x - 9 * d, top - 8 * d, x + 9 * d, bottom + 8 * d);
            plate(c, r, 9 * d, 0xFF2A2E38, 0xFF0C0E12);
            r.set(x - 5 * d, knobY, x + 5 * d, bottom);
            plate(c, r, 5 * d, 0xFFF2F4F8, 0xFF6F7682);
            p.setShader(new LinearGradient(0, knobY - 20 * d, 0, knobY + 20 * d, 0xFFFF6A5A,
                    0xFF8A0010, Shader.TileMode.CLAMP));
            c.drawCircle(x, knobY, 20 * d, p);
            p.setShader(null);
            p.setColor(0x77FFFFFF);
            c.drawCircle(x - 7 * d, knobY - 8 * d, 5 * d, p);
            label(c, "PULL", x, lever.bottom + 2 * d, 11 * d, 0xFF9AA0AA, Paint.Align.CENTER);
        }

        // ---------------------------------------------------------------- touch

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (lever.contains(x, y)) {
                        leverHeld = true;
                        leverPull = 0.05f;
                        invalidate();
                        return true;
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (leverHeld) {
                        leverPull = Math.max(0, Math.min(1, (y - lever.top - 22 * d)
                                / ((lever.height() - 38 * d) * 0.55f)));
                        invalidate();
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    if (leverHeld) {
                        leverHeld = false;
                        // A tap on the handle counts as a pull too.
                        if (leverPull < 0.3f) leverPull = 1;
                        if (state == IDLE && queue.isEmpty()) startSpin();
                        invalidate();
                        return true;
                    }
                    tap(x, y);
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    leverHeld = false;
                    return true;
                default:
                    return true;
            }
        }

        private void tap(float x, float y) {
            if (back.contains(x, y)) {
                finish();
                return;
            }
            if (oddsBtn.contains(x, y)) {
                showOdds();
                return;
            }
            boolean idle = state == IDLE && queue.isEmpty();
            if (moveBtn.contains(x, y)) {
                if (idle) pickMachine();
                else say("Finish this spin first.");
                return;
            }
            if (state == PAYING) {
                // A tap skips the count-up.
                payStart = 0;
                invalidate();
                return;
            }
            if (!idle) return;
            Context ctx = getContext();
            if (btn[0].contains(x, y)) {
                denomIdx = (denomIdx + 1) % ClassicSlotMath.DENOMS.length;
                Prefs.putInt(ctx, "classicDenom", denomIdx);
                Sfx.play(ctx, Sfx.CLICK);
            } else if (btn[1].contains(x, y)) {
                if (m.lines > 1) {
                    lines = lines % m.lines + 1;
                    // Machines go 1, 3, 5: skip the even counts.
                    if (lines % 2 == 0) lines++;
                    if (lines > m.lines) lines = 1;
                    Sfx.play(ctx, Sfx.CLICK);
                } else {
                    say("This machine has one line.");
                }
            } else if (btn[2].contains(x, y)) {
                coins = coins % ClassicSlotMath.MAX_COINS + 1;
                Prefs.putInt(ctx, "classicCoins", coins);
                Sfx.play(ctx, Sfx.CLICK);
            } else if (btn[3].contains(x, y)) {
                coins = ClassicSlotMath.MAX_COINS;
                lines = m.lines;
                Prefs.putInt(ctx, "classicCoins", coins);
                startSpin();
            } else if (btn[4].contains(x, y) || win.contains(x, y)) {
                startSpin();
            }
            invalidate();
        }
    }

    static int mixColor(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }
}
