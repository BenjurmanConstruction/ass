package app.easywake;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Block Drop: a falling-blocks puzzle. Slide and turn the falling shapes to fill whole
 * rows; full rows clear and score. Unlocked on the skill tree, and clearing rows earns
 * Knowledge Points.
 */
public class BlocksActivity extends Activity {
    private static final int COLS = 10;
    private static final int ROWS = 24;
    /** Most Knowledge Points this game can pay in one day. */
    private static final int DAILY_KP = 50;

    /** The seven shapes, each as four cells (x, y) in its starting position. */
    private static final int[][][] SHAPES = {
            {{0, 1}, {1, 1}, {2, 1}, {3, 1}},   // long bar
            {{1, 0}, {2, 0}, {1, 1}, {2, 1}},   // square
            {{1, 0}, {0, 1}, {1, 1}, {2, 1}},   // tee
            {{0, 0}, {0, 1}, {1, 1}, {2, 1}},   // left hook
            {{2, 0}, {0, 1}, {1, 1}, {2, 1}},   // right hook
            {{1, 0}, {2, 0}, {0, 1}, {1, 1}},   // right step
            {{0, 0}, {1, 0}, {1, 1}, {2, 1}},   // left step
    };
    /** The box each shape turns inside. */
    private static final int[] BOX = {4, 4, 3, 3, 3, 3, 3};
    /** Gem colors: aquamarine, topaz, amethyst, sapphire, fire opal, emerald, ruby. */
    private static final int[] COLORS = {0xFF1FB6E0, 0xFFF2B01E, 0xFF9A4BEA, 0xFF2F66F5,
            0xFFFF761A, 0xFF12B565, 0xFFE0103A};
    /** How long a full row takes to melt away, and the rows above to settle. */
    private static final long CLEAR_MS = 950;
    private static final long SETTLE_MS = 240;
    private static final long POP_MS = 1400;
    private static final long LOCK_MS = 170;
    private static final String[] CLEAR_NAMES = {"", "SINGLE", "DOUBLE", "TRIPLE", "FOUR!"};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Random rnd = new Random();
    private final int[][] board = new int[ROWS][COLS];
    private final List<Integer> bag = new ArrayList<>();
    private int kind;
    private int nextKind;
    private int[][] cells;
    private int px;
    private int py;
    private int score;
    private int lines;
    /** Fun Coupons paid out this game. */
    private int won;
    private boolean running;
    private boolean over;
    private boolean paused;

    // The melt: full rows stay on the board while they melt, then the rows above drop.
    private boolean clearing;
    private long clearStart;
    private int clearCount;
    private int clearSeed;
    private final boolean[] clearRow = new boolean[ROWS];
    /** After a clear, how many rows each row of the board has just fallen. */
    private final int[] fallBy = new int[ROWS];
    private long settleStart;
    /** The four cells of the shape that just landed, for a brief flash. */
    private final int[][] lockCells = new int[4][2];
    private long lockStart;
    /** Clears in a row without a miss. */
    private int streak;
    private long popStart;
    /** The top melting row; the callout rises from just above it. */
    private float popRow;
    private String popTop = "";
    private String popSub = "";

    private BoardView boardView;
    private NextView nextView;
    private TextView scoreText;
    private TextView rowsText;
    private TextView levelText;
    private TextView bestText;
    private TextView wonText;
    private TextView walletText;
    private Meter levelMeter;
    private Button pauseBtn;

    private final Runnable endClear = new Runnable() {
        @Override
        public void run() {
            finishClear();
        }
    };

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            if (!running) return;
            if (!move(0, 1)) land();
            if (running) handler.postDelayed(this, delay());
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Tree.owned(this, "blocks") && !getIntent().getBooleanExtra("arcade", false)) {
            Toast.makeText(this, "Unlock Block Drop in the skill tree first.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 10);
        root.setPadding(pad, pad, pad, pad);
        root.addView(Ui.topBar(this, "Block Drop"), Ui.full(this, 0));

        LinearLayout middle = new LinearLayout(this);
        middle.setOrientation(LinearLayout.HORIZONTAL);
        boardView = new BoardView(this);
        middle.addView(boardView, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.MATCH_PARENT, 1f));

        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setPadding(Ui.dp(this, 8), 0, 0, 0);
        side.addView(label("NEXT"));
        nextView = new NextView(this);
        nextView.setBackground(Ui.card(this, 14));
        LinearLayout.LayoutParams np = new LinearLayout.LayoutParams(Ui.dp(this, 66),
                Ui.dp(this, 60));
        np.topMargin = Ui.dp(this, 4);
        side.addView(nextView, np);
        scoreText = Ui.text(this, "", 20, Ui.ACCENT);
        scoreText.setTypeface(Ui.medium());
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        sp.topMargin = Ui.dp(this, 12);
        side.addView(scoreText, sp);
        rowsText = stat(side, "ROWS");
        levelText = stat(side, "LEVEL");
        levelMeter = new Meter(this);
        LinearLayout.LayoutParams lm = new LinearLayout.LayoutParams(Ui.dp(this, 60),
                Ui.dp(this, 4));
        lm.topMargin = Ui.dp(this, 3);
        side.addView(levelMeter, lm);
        bestText = stat(side, "BEST");
        wonText = stat(side, "WON");
        walletText = stat(side, "WALLET");
        pauseBtn = Ui.button(this, "Pause", false);
        pauseBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        pauseBtn.setPadding(0, 0, 0, 0);
        pauseBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (over) {
                    newGame();
                } else {
                    setPaused(!paused);
                }
            }
        });
        LinearLayout.LayoutParams pp = new LinearLayout.LayoutParams(Ui.dp(this, 66),
                Ui.dp(this, 44));
        pp.topMargin = Ui.dp(this, 14);
        side.addView(pauseBtn, pp);
        Button how = Ui.button(this, "How", false);
        how.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        how.setPadding(0, 0, 0, 0);
        how.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!over) setPaused(true);
                showHow();
            }
        });
        LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(Ui.dp(this, 66),
                Ui.dp(this, 44));
        hp.topMargin = Ui.dp(this, 8);
        side.addView(how, hp);
        middle.addView(side, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT));
        LinearLayout.LayoutParams mp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        mp.topMargin = Ui.dp(this, 10);
        root.addView(middle, mp);

        // Controls.
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.addView(hold("◀", new Runnable() {
            @Override
            public void run() {
                move(-1, 0);
            }
        }), weight());
        controls.addView(hold("▶", new Runnable() {
            @Override
            public void run() {
                move(1, 0);
            }
        }), weight());
        controls.addView(tap("↻", new Runnable() {
            @Override
            public void run() {
                turn();
            }
        }), weight());
        controls.addView(hold("▼", new Runnable() {
            @Override
            public void run() {
                if (move(0, 1)) score++;
                paint();
            }
        }, 90), weight());
        controls.addView(tap("DROP", true, new Runnable() {
            @Override
            public void run() {
                drop();
            }
        }), weight());
        root.addView(controls, Ui.full(this, 10));

        setContentView(root);
        Bg.apply(this, root);
        newGame();
    }

    private LinearLayout.LayoutParams weight() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.dp(this, 58), 1f);
        int m = Ui.dp(this, 3);
        p.setMargins(m, 0, m, 0);
        return p;
    }

    private TextView label(String s) {
        TextView t = Ui.text(this, s, 9, Ui.SUB);
        t.setLetterSpacing(0.16f);
        t.setTypeface(Ui.medium());
        return t;
    }

    /** A small caption with its number under it, for the side panel. */
    private TextView stat(LinearLayout side, String name) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 7);
        side.addView(label(name), lp);
        TextView v = Ui.text(this, "", 14, Ui.TEXT);
        v.setTypeface(Ui.medium());
        v.setMaxLines(1);
        side.addView(v);
        return v;
    }

    private static String compact(int n) {
        return n >= 1000000 ? String.format(Locale.US, "%.2fM", n / 1000000.0)
                : String.format(Locale.US, "%,d", n);
    }

    private Button plain(String label, boolean filled) {
        Button bt = Ui.button(this, label, filled);
        bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, label.length() > 1 ? 14 : 22);
        bt.setPadding(0, 0, 0, 0);
        return bt;
    }

    private Button plain(String label) {
        return plain(label, false);
    }

    private Button tap(String label, final Runnable action) {
        return tap(label, false, action);
    }

    private Button tap(String label, boolean filled, final Runnable action) {
        Button bt = plain(label, filled);
        bt.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (running) action.run();
            }
        });
        return bt;
    }

    /** A button that repeats while it is held down. */
    private Button hold(String label, final Runnable action) {
        return hold(label, action, 120);
    }

    /** A button that repeats every stepMs while it is held down, after a short pause. */
    private Button hold(String label, final Runnable action, final long stepMs) {
        final Button bt = plain(label);
        final Runnable repeat = new Runnable() {
            @Override
            public void run() {
                if (!running) return;
                action.run();
                handler.postDelayed(this, stepMs);
            }
        };
        bt.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        v.setPressed(true);
                        if (running) action.run();
                        handler.postDelayed(repeat, 320);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        v.setPressed(false);
                        handler.removeCallbacks(repeat);
                        return true;
                    default:
                        return true;
                }
            }
        });
        return bt;
    }

    private int level() {
        return lines / 10 + 1;
    }

    private long delay() {
        // A slow start (1.2 seconds a step), quickening gently each level.
        return Math.max(180, 1200 - (level() - 1) * 60L);
    }

    private void newGame() {
        for (int[] row : board) java.util.Arrays.fill(row, 0);
        bag.clear();
        score = 0;
        won = 0;
        lines = 0;
        over = false;
        paused = false;
        clearing = false;
        handler.removeCallbacks(endClear);
        java.util.Arrays.fill(clearRow, false);
        java.util.Arrays.fill(fallBy, 0);
        settleStart = 0;
        lockStart = 0;
        popStart = 0;
        streak = 0;
        nextKind = draw();
        spawn();
        running = true;
        pauseBtn.setText("Pause");
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, delay());
        paint();
    }

    /** Deals shapes from a shuffled bag of all seven, so none goes missing for long. */
    private int draw() {
        if (bag.isEmpty()) {
            for (int i = 0; i < SHAPES.length; i++) bag.add(i);
            Collections.shuffle(bag, rnd);
        }
        return bag.remove(bag.size() - 1);
    }

    private void spawn() {
        kind = nextKind;
        nextKind = draw();
        cells = new int[4][2];
        for (int i = 0; i < 4; i++) {
            cells[i][0] = SHAPES[kind][i][0];
            cells[i][1] = SHAPES[kind][i][1];
        }
        px = (COLS - BOX[kind]) / 2;
        py = kind == 0 ? -1 : 0;
        if (!fits(cells, px, py)) gameOver();
    }

    private boolean fits(int[][] shape, int x, int y) {
        for (int[] c : shape) {
            int cx = x + c[0];
            int cy = y + c[1];
            if (cx < 0 || cx >= COLS || cy >= ROWS) return false;
            if (cy >= 0 && board[cy][cx] != 0) return false;
        }
        return true;
    }

    private boolean move(int dx, int dy) {
        if (!running) return false;
        if (!fits(cells, px + dx, py + dy)) return false;
        px += dx;
        py += dy;
        boardView.invalidate();
        return true;
    }

    private void turn() {
        if (!running || kind == 1) return;
        int n = BOX[kind];
        int[][] turned = new int[4][2];
        for (int i = 0; i < 4; i++) {
            turned[i][0] = n - 1 - cells[i][1];
            turned[i][1] = cells[i][0];
        }
        // If the turned shape hits a wall or a block, try nudging it sideways or up.
        int[][] kicks = {{0, 0}, {-1, 0}, {1, 0}, {-2, 0}, {2, 0}, {0, -1}};
        for (int[] k : kicks) {
            if (fits(turned, px + k[0], py + k[1])) {
                cells = turned;
                px += k[0];
                py += k[1];
                boardView.invalidate();
                return;
            }
        }
    }

    private void drop() {
        if (!running) return;
        int fell = 0;
        while (fits(cells, px, py + 1)) {
            py++;
            fell++;
        }
        score += fell * 2;
        boardView.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        land();
        if (running) {
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, delay());
        }
    }

    private int ghostY() {
        int y = py;
        while (fits(cells, px, y + 1)) y++;
        return y;
    }

    private void land() {
        long now = SystemClock.uptimeMillis();
        for (int i = 0; i < 4; i++) {
            int cy = py + cells[i][1];
            int cx = px + cells[i][0];
            if (cy >= 0) board[cy][cx] = kind + 1;
            lockCells[i][0] = cx;
            lockCells[i][1] = cy;
        }
        lockStart = now;
        int cleared = 0;
        int topRow = ROWS;
        for (int r = 0; r < ROWS; r++) {
            boolean full = true;
            for (int c = 0; c < COLS; c++) {
                if (board[r][c] == 0) {
                    full = false;
                    break;
                }
            }
            clearRow[r] = full;
            if (full) {
                cleared++;
                topRow = Math.min(topRow, r);
            }
        }
        if (cleared == 0) {
            streak = 0;
            spawn();
            paint();
            return;
        }
        // One shape can only ever finish four rows; this just keeps the tables safe.
        cleared = Math.min(4, cleared);
        int[] worth = {0, 100, 300, 500, 800};
        int levelBefore = level();
        score += worth[cleared] * level();
        // Every clear pays Fun Coupons on the spot: a tenth of the points.
        int pay = worth[cleared] * level() / 10;
        Wallet.addCoupons(this, pay);
        won += pay;
        lines += cleared;
        streak++;
        Sfx.play(this, cleared >= 4 ? Sfx.BIG_WIN : Sfx.WIN);
        Sfx.play(this, Sfx.ZAP);
        boardView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);

        popTop = CLEAR_NAMES[cleared];
        popSub = "+" + String.format(Locale.US, "%,d", pay) + " FC"
                + (level() > levelBefore ? "   LEVEL " + level()
                : (streak > 1 ? "   STREAK x" + streak : ""));
        popRow = topRow;
        popStart = now;

        // Hold the game still while the rows melt; finishClear() carries on from here.
        clearCount = cleared;
        clearSeed = rnd.nextInt(100000);
        clearStart = now;
        clearing = true;
        running = false;
        handler.removeCallbacks(tick);
        handler.postDelayed(endClear, CLEAR_MS);
        paint();
    }

    /** Takes the melted rows out, lets the rows above fall, and deals the next shape. */
    private void finishClear() {
        if (!clearing) return;
        clearing = false;
        handler.removeCallbacks(endClear);
        int write = ROWS - 1;
        for (int r = ROWS - 1; r >= 0; r--) {
            if (clearRow[r]) continue;
            if (write != r) System.arraycopy(board[r], 0, board[write], 0, COLS);
            fallBy[write] = write - r;
            write--;
        }
        for (int r = write; r >= 0; r--) {
            java.util.Arrays.fill(board[r], 0);
            fallBy[r] = 0;
        }
        java.util.Arrays.fill(clearRow, false);
        settleStart = SystemClock.uptimeMillis();
        running = true;
        spawn();
        if (running) {
            handler.removeCallbacks(tick);
            handler.postDelayed(tick, delay());
        }
        paint();
    }

    private void setPaused(boolean p) {
        // Pausing in the middle of a melt finishes it first, so nothing is left hanging.
        if (clearing) finishClear();
        if (over) return;
        paused = p;
        running = !p;
        handler.removeCallbacks(tick);
        if (running) handler.postDelayed(tick, delay());
        pauseBtn.setText(p ? "Resume" : "Pause");
        boardView.invalidate();
    }

    private void gameOver() {
        running = false;
        over = true;
        handler.removeCallbacks(tick);
        pauseBtn.setText("New");
        int best = Prefs.getInt(this, "blocksBest", 0);
        boolean record = score > best;
        if (record) Prefs.putInt(this, "blocksBest", score);

        // Two cleared rows earn a Knowledge Point, up to a daily limit.
        int earnedToday = Prefs.getInt(this, "blocksKpDay", 0) == Progress.today()
                ? Prefs.getInt(this, "blocksKp", 0) : 0;
        int kp = Math.max(0, Math.min(lines / 2, DAILY_KP - earnedToday));
        if (kp > 0) {
            Scores.addPoints(this, kp);
            Prefs.putInt(this, "blocksKpDay", Progress.today());
            Prefs.putInt(this, "blocksKp", earnedToday + kp);
        }
        Stats.add(this, "blocksGames", 1);
        Stats.add(this, "blocksRows", lines);
        Stats.log(this, String.format(Locale.US, "Block Drop: %,d points, %d rows", score,
                lines));
        String msg = String.format(Locale.US, "Score %,d\nRows cleared: %d\nLevel %d"
                        + "\nFun Coupons won: %,d", score, lines, level(), won)
                + (record ? "\n\nNew best score!" : String.format(Locale.US,
                "\nBest: %,d", best))
                + (kp > 0 ? "\n\n+" + kp + " Knowledge Points"
                : (lines >= 2 ? "\n\nYou've earned today's " + DAILY_KP
                + " Knowledge Points from this game. More tomorrow."
                : "\n\nClear two rows to earn a Knowledge Point."));
        paint();
        if (isFinishing()) return;
        new AlertDialog.Builder(this)
                .setTitle("Game over")
                .setMessage(msg)
                .setPositiveButton("Play again", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        newGame();
                    }
                })
                .setNegativeButton("Close", null)
                .show();
    }

    private void showHow() {
        new AlertDialog.Builder(this)
                .setTitle("How to play")
                .setMessage("Shapes fall from the top. Fill a whole row with no gaps and "
                        + "it melts away.\n\n"
                        + "◀ ▶  slide the shape (hold to keep sliding)\n"
                        + "↻  turn it (or tap the board)\n"
                        + "▼  fall faster\n"
                        + "DROP  send it straight down\n\n"
                        + "The faint outline shows where the shape will land. Clearing "
                        + "more rows at once scores more: 100, 300, 500, then 800 for "
                        + "four, times your level. Every 10 rows the level goes up and "
                        + "the shapes fall faster.\n\n"
                        + "Every clear pays Fun Coupons right away: a tenth of the points "
                        + "(10 for one row at level 1, 80 for four, more at higher levels).\n\n"
                        + "Every 2 rows cleared earns 1 Knowledge Point when the game "
                        + "ends, up to " + DAILY_KP + " a day.")
                .setPositiveButton("Got it", null)
                .show();
    }

    private void paint() {
        scoreText.setText(String.format(Locale.US, "%,d", score));
        rowsText.setText(String.valueOf(lines));
        levelText.setText(String.valueOf(level()));
        levelMeter.set((lines % 10) / 10f);
        bestText.setText(compact(Math.max(score, Prefs.getInt(this, "blocksBest", 0))));
        wonText.setText(compact(won));
        walletText.setText(compact(Wallet.coupons(this)));
        boardView.invalidate();
        nextView.invalidate();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (clearing) finishClear();
        if (running) setPaused(true);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    // ---------- colors ----------

    private static int mix(int a, int b, float t) {
        int r = Math.round(((a >> 16) & 255) + (((b >> 16) & 255) - ((a >> 16) & 255)) * t);
        int g = Math.round(((a >> 8) & 255) + (((b >> 8) & 255) - ((a >> 8) & 255)) * t);
        int bl = Math.round((a & 255) + ((b & 255) - (a & 255)) * t);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    private static int alpha(int color, float a) {
        int v = Math.max(0, Math.min(255, Math.round(a)));
        return (color & 0x00FFFFFF) | (v << 24);
    }

    private static float clamp(float v) {
        return v < 0 ? 0 : (v > 1 ? 1 : v);
    }

    /** A steady pretend-random number from 0 to 1 for one cell, so effects don't jump. */
    private static float hash(int a, int b, int c) {
        int h = a * 73856093 ^ b * 19349663 ^ c * 83492791;
        h ^= h >>> 13;
        h *= 0x5bd1e995;
        h ^= h >>> 15;
        return (h & 0x7FFFFFFF) % 10007 / 10007f;
    }

    // ---------- gems ----------

    private static void facet(Canvas c, Paint p, Path path, float x1, float y1, float x2,
                              float y2, float x3, float y3, float x4, float y4, int color) {
        path.rewind();
        path.moveTo(x1, y1);
        path.lineTo(x2, y2);
        path.lineTo(x3, y3);
        path.lineTo(x4, y4);
        path.close();
        p.setColor(color);
        c.drawPath(path, p);
    }

    /**
     * Paints one cut gem: a flat table in the middle, four sloped facets around it lit
     * from the top left, a streak of fire inside and a glint.
     */
    private static Bitmap gem(int color, int s) {
        Bitmap square = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(square);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path path = new Path();
        float in = s * 0.25f;
        float far = s - in;

        p.setStyle(Paint.Style.FILL);
        facet(c, p, path, 0, 0, s, 0, far, in, in, in, mix(color, 0xFFFFFFFF, 0.50f));
        facet(c, p, path, 0, 0, in, in, in, far, 0, s, mix(color, 0xFFFFFFFF, 0.20f));
        facet(c, p, path, s, 0, s, s, far, far, far, in, mix(color, 0xFF000000, 0.30f));
        facet(c, p, path, 0, s, in, far, far, far, s, s, mix(color, 0xFF000000, 0.52f));

        // The table, a touch lighter toward the light.
        p.setShader(new LinearGradient(in, in, far, far, mix(color, 0xFFFFFFFF, 0.14f),
                mix(color, 0xFF000000, 0.16f), Shader.TileMode.CLAMP));
        c.drawRect(in, in, far, far, p);
        p.setShader(null);
        // A lit half and a band of fire across it give the table its depth.
        path.rewind();
        path.moveTo(in, in);
        path.lineTo(far, in);
        path.lineTo(in, far);
        path.close();
        p.setColor(0x24FFFFFF);
        c.drawPath(path, p);
        path.rewind();
        path.moveTo(in, far - s * 0.10f);
        path.lineTo(far - s * 0.10f, in);
        path.lineTo(far, in + s * 0.04f);
        path.lineTo(in + s * 0.04f, far);
        path.close();
        p.setColor(0x30FFFFFF);
        c.drawPath(path, p);

        // Facet edges catch the light.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, s * 0.022f));
        p.setColor(0x55FFFFFF);
        c.drawLine(0, 0, in, in, p);
        c.drawLine(in, in, far, in, p);
        c.drawLine(in, in, in, far, p);
        p.setColor(0x26FFFFFF);
        c.drawLine(s, 0, far, in, p);
        c.drawLine(0, s, in, far, p);
        p.setColor(0x40000000);
        c.drawLine(s, s, far, far, p);
        c.drawLine(far, in, far, far, p);
        c.drawLine(in, far, far, far, p);
        p.setStyle(Paint.Style.FILL);

        // The glint.
        p.setColor(0xB0FFFFFF);
        RectF r = new RectF(in + s * 0.05f, in + s * 0.05f, in + s * 0.22f, in + s * 0.13f);
        c.drawOval(r, p);
        p.setColor(0x66FFFFFF);
        c.drawCircle(s * 0.13f, s * 0.13f, s * 0.035f, p);

        // Stamp it out with rounded corners, then give it a dark rim.
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas oc = new Canvas(out);
        float gap = s * 0.045f;
        float rad = s * 0.17f;
        r.set(gap, gap, s - gap, s - gap);
        p.setColor(0xFFFFFFFF);
        p.setShader(new BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
        oc.drawRoundRect(r, rad, rad, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, s * 0.03f));
        p.setColor(alpha(mix(color, 0xFF000000, 0.65f), 200));
        oc.drawRoundRect(r, rad, rad, p);
        square.recycle();
        return out;
    }

    /** The seven gems painted once at the size a view needs, then stamped each frame. */
    private static final class Gems {
        private final Bitmap[] art = new Bitmap[COLORS.length];
        private int size;

        Bitmap get(int kind, float cell) {
            int s = Math.max(6, Math.round(cell));
            if (s != size) {
                for (int i = 0; i < art.length; i++) {
                    if (art[i] != null) art[i].recycle();
                    art[i] = gem(COLORS[i], s);
                }
                size = s;
            }
            return art[kind];
        }
    }

    /** The thin bar under LEVEL: how far through the ten rows of this level you are. */
    final class Meter extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private float part;

        Meter(Context c) {
            super(c);
        }

        void set(float p) {
            if (p != part) {
                part = p;
                invalidate();
            }
        }

        @Override
        protected void onDraw(Canvas cv) {
            float h = getHeight();
            rect.set(0, 0, getWidth(), h);
            paint.setColor(0x33FFFFFF);
            cv.drawRoundRect(rect, h / 2, h / 2, paint);
            if (part > 0) {
                rect.set(0, 0, Math.max(h, getWidth() * part), h);
                paint.setColor(Ui.ACCENT);
                cv.drawRoundRect(rect, h / 2, h / 2, paint);
            }
        }
    }

    /** The playing field. */
    final class BoardView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stamp = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path path = new Path();
        private final Random fx = new Random();
        private final Gems gems = new Gems();
        private Shader backdrop;
        private float backdropTop = -1;
        private float backdropSize = -1;

        BoardView(Context c) {
            super(c);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            setOnClickListener(new OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (running) turn();
                }
            });
        }

        private void gemAt(Canvas cv, int kindIndex, float x, float y, float size) {
            rect.set(x, y, x + size, y + size);
            stamp.setAlpha(255);
            cv.drawBitmap(gems.get(kindIndex, size), null, rect, stamp);
        }

        /** The faint outline that shows where the shape will land. */
        private void ghost(Canvas cv, float x, float y, float size, int color) {
            float gap = size * 0.09f;
            float rad = size * 0.16f;
            rect.set(x + gap, y + gap, x + size - gap, y + size - gap);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(alpha(color, 30));
            cv.drawRoundRect(rect, rad, rad, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(size * 0.05f);
            paint.setColor(alpha(mix(color, 0xFFFFFFFF, 0.35f), 150));
            cv.drawRoundRect(rect, rad, rad, paint);
            paint.setStyle(Paint.Style.FILL);
        }

        /** One jagged bolt along a row, with a soft glow and split colors at its edges. */
        private void bolt(Canvas cv, float x0, float x1, float cy, float size, long seed,
                          float k) {
            fx.setSeed(seed * 0x9E3779B97F4A7C15L);
            fx.nextFloat();
            path.rewind();
            int n = 15;
            path.moveTo(x0, cy + (fx.nextFloat() - 0.5f) * size * 0.5f);
            for (int i = 1; i <= n; i++) {
                float x = x0 + (x1 - x0) * i / n;
                if (i < n) x += (fx.nextFloat() - 0.5f) * size * 0.3f;
                path.lineTo(x, cy + (fx.nextFloat() - 0.5f) * size * 0.8f);
            }
            stroke.setStrokeWidth(size * 0.24f);
            stroke.setColor(alpha(0xFF5CC8FF, 60 * k));
            cv.drawPath(path, stroke);
            stroke.setStrokeWidth(size * 0.05f);
            cv.save();
            cv.translate(size * 0.07f, 0);
            stroke.setColor(alpha(0xFFFF4DD8, 120 * k));
            cv.drawPath(path, stroke);
            cv.translate(-size * 0.14f, 0);
            stroke.setColor(alpha(0xFF4DFFF0, 120 * k));
            cv.drawPath(path, stroke);
            cv.restore();
            stroke.setStrokeWidth(size * 0.06f);
            stroke.setColor(alpha(0xFFFFFFFF, 240 * k));
            cv.drawPath(path, stroke);
        }

        /**
         * The full rows crackle with static, then each gem sags, runs and drips away.
         * t goes from 0 to 1 over the clear.
         */
        private void melt(Canvas cv, float left, float top, float size, float t, long now) {
            float width = size * COLS;
            // The crackle is strongest at the start and gone before the halfway mark.
            float k = clamp(1 - t / 0.46f) * (clearCount >= 4 ? 1f : 0.8f);
            long bucket = now / 48;
            float jitter = k > 0
                    ? (hash((int) bucket, clearSeed, 7) - 0.5f) * size * 0.10f * k : 0;

            cv.save();
            cv.clipRect(left, top, left + width, top + size * ROWS);
            for (int r = 0; r < ROWS; r++) {
                if (!clearRow[r]) continue;
                float y = top + r * size;
                for (int c = 0; c < COLS; c++) {
                    if (board[r][c] == 0) continue;
                    int kindIndex = board[r][c] - 1;
                    int color = COLORS[kindIndex];
                    float x = left + c * size + jitter;
                    float wait = 0.14f + 0.14f * hash(r, c, clearSeed);
                    float u = clamp((t - wait) / (0.97f - wait));
                    float e = u * u * (3 - 2 * u);
                    float fade = 1 - clamp((u - 0.5f) / 0.5f);
                    // The gem sags into a widening puddle at the foot of its cell.
                    float spread = size * 0.12f * e;
                    rect.set(x - spread, y + size * 0.92f * e, x + size + spread, y + size);
                    stamp.setAlpha(Math.round(255 * fade));
                    cv.drawBitmap(gems.get(kindIndex, size), null, rect, stamp);
                    if (e > 0.02f) {
                        // A hot skin on top of the melt.
                        float skin = Math.min(size * 0.16f, rect.height() * 0.5f);
                        rect.bottom = rect.top + skin;
                        paint.setStyle(Paint.Style.FILL);
                        paint.setColor(alpha(mix(color, 0xFFFFFFFF, 0.7f), 150 * e * fade));
                        cv.drawRoundRect(rect, skin / 2, skin / 2, paint);
                    }
                    // Drips run down from the foot of the gem, stretching as they fall.
                    for (int d = 0; d < 3; d++) {
                        float begin = 0.08f + 0.42f * hash(r * 31 + d, c, clearSeed + 3);
                        if (u <= begin) continue;
                        float v = (u - begin) / (1 - begin);
                        float cx = x + size * (0.18f + 0.64f * hash(c, r * 17 + d, clearSeed));
                        float w = size * (0.15f - 0.07f * v);
                        float head = y + size * 0.9f + size * (0.15f + 2.7f * v * v);
                        float length = size * (0.2f + 0.75f * v);
                        rect.set(cx - w / 2, head - length, cx + w / 2, head);
                        paint.setColor(alpha(mix(color, 0xFFFFFFFF, 0.28f),
                                230 * (1 - v) * (1 - v * 0.4f)));
                        cv.drawRoundRect(rect, w / 2, w / 2, paint);
                        paint.setColor(alpha(0xFFFFFFFF, 120 * (1 - v)));
                        cv.drawCircle(cx - w * 0.15f, head - w * 0.55f, w * 0.16f, paint);
                    }
                }
                if (k > 0) {
                    // The row flares and static runs along it.
                    float flick = hash((int) bucket, r, clearSeed);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(alpha(0xFFDDF4FF, 120 * k * flick));
                    cv.drawRect(left, y, left + width, y + size, paint);
                    if (flick > 0.25f) {
                        bolt(cv, left, left + width, y + size / 2, size,
                                bucket * 131 + r * 7 + clearSeed, k);
                    }
                    if (clearCount >= 4 && flick > 0.55f) {
                        bolt(cv, left, left + width, y + size / 2, size,
                                bucket * 577 + r * 13 + clearSeed, k * 0.7f);
                    }
                }
            }
            if (k > 0) {
                // Interference: a few thin bright bands flicker across the whole board.
                paint.setStyle(Paint.Style.FILL);
                for (int i = 0; i < 4; i++) {
                    float by = top + size * ROWS * hash((int) bucket, i, clearSeed + 11);
                    float bh = size * (0.04f + 0.14f * hash(i, (int) bucket, clearSeed));
                    paint.setColor(alpha(0xFFBFE9FF, 26 * k));
                    cv.drawRect(left, by, left + width, by + bh, paint);
                }
                if (clearCount >= 4) {
                    paint.setColor(alpha(0xFFFFFFFF, 14 * k));
                    cv.drawRect(left, top, left + width, top + size * ROWS, paint);
                }
            }
            cv.restore();
        }

        @Override
        protected void onDraw(Canvas cv) {
            long now = SystemClock.uptimeMillis();
            float size = Math.min(getWidth() / (float) COLS, getHeight() / (float) ROWS);
            float left = (getWidth() - size * COLS) / 2f;
            float top = (getHeight() - size * ROWS) / 2f;
            float right = left + size * COLS;
            float bottom = top + size * ROWS;
            boolean moving = false;

            // The well: a deep backdrop, a faint grid and a hairline frame in your color.
            if (backdrop == null || backdropTop != top || backdropSize != size) {
                backdrop = new LinearGradient(0, top, 0, bottom,
                        new int[]{0xE6161B2C, 0xE60B0E18, 0xF005060B},
                        new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP);
                backdropTop = top;
                backdropSize = size;
            }
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xFFFFFFFF);
            paint.setShader(backdrop);
            rect.set(left, top, right, bottom);
            cv.drawRoundRect(rect, size * 0.3f, size * 0.3f, paint);
            paint.setShader(null);
            paint.setColor(0x0FFFFFFF);
            paint.setStrokeWidth(1f);
            for (int c = 1; c < COLS; c++) {
                cv.drawLine(left + c * size, top, left + c * size, bottom, paint);
            }
            for (int r = 1; r < ROWS; r++) {
                cv.drawLine(left, top + r * size, right, top + r * size, paint);
            }

            // Rows that have just lost the rows under them ease down into place.
            float settle = 1;
            if (settleStart != 0) {
                settle = clamp((now - settleStart) / (float) SETTLE_MS);
                if (settle >= 1) {
                    settleStart = 0;
                } else {
                    moving = true;
                }
            }
            float lift = (1 - settle) * (1 - settle) * (1 - settle);
            for (int r = 0; r < ROWS; r++) {
                if (clearing && clearRow[r]) continue;
                float y = top + r * size - (settle < 1 ? fallBy[r] * size * lift : 0);
                for (int c = 0; c < COLS; c++) {
                    if (board[r][c] != 0) gemAt(cv, board[r][c] - 1, left + c * size, y, size);
                }
            }

            if (cells != null && !over && !clearing) {
                int gy = ghostY();
                for (int[] cell : cells) {
                    int y = gy + cell[1];
                    if (y >= 0 && gy != py) {
                        ghost(cv, left + (px + cell[0]) * size, top + y * size, size,
                                COLORS[kind]);
                    }
                }
                for (int[] cell : cells) {
                    int y = py + cell[1];
                    if (y >= 0) gemAt(cv, kind, left + (px + cell[0]) * size, top + y * size, size);
                }
            }

            // A quick flash where a shape has just locked in.
            if (lockStart != 0) {
                float q = (now - lockStart) / (float) LOCK_MS;
                if (q >= 1) {
                    lockStart = 0;
                } else {
                    moving = true;
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(alpha(0xFFFFFFFF, 130 * (1 - q)));
                    float gap = size * 0.045f;
                    for (int[] cell : lockCells) {
                        if (cell[1] < 0) continue;
                        rect.set(left + cell[0] * size + gap, top + cell[1] * size + gap,
                                left + (cell[0] + 1) * size - gap,
                                top + (cell[1] + 1) * size - gap);
                        cv.drawRoundRect(rect, size * 0.17f, size * 0.17f, paint);
                    }
                }
            }

            float flash = 0;
            if (clearing) {
                moving = true;
                float t = clamp((now - clearStart) / (float) CLEAR_MS);
                melt(cv, left, top, size, t, now);
                flash = clamp(1 - t / 0.46f) * (clearCount >= 4 ? 1f : 0.5f);
            }

            // The frame, which brightens while the static is running.
            stroke.setStrokeWidth(Math.max(2f, size * 0.05f));
            stroke.setColor(alpha(mix(Ui.ACCENT, 0xFFFFFFFF, flash * 0.6f), 110 + 140 * flash));
            rect.set(left, top, right, bottom);
            cv.drawRoundRect(rect, size * 0.3f, size * 0.3f, stroke);

            // What the clear was worth, drifting up from the rows it came from.
            if (popStart != 0 && !paused && !over) {
                float q = (now - popStart) / (float) POP_MS;
                if (q >= 1) {
                    popStart = 0;
                } else {
                    moving = true;
                    float show = clamp(q / 0.12f) * (1 - clamp((q - 0.6f) / 0.4f));
                    float cx = left + size * COLS / 2f;
                    float cy = top + popRow * size - size * (1.5f + 1.6f * q);
                    cy = Math.max(top + size * 2.2f, cy);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setTextAlign(Paint.Align.CENTER);
                    paint.setTypeface(Ui.medium());
                    paint.setLetterSpacing(0.16f);
                    paint.setShadowLayer(size * 0.35f, 0, 0, alpha(0xFF000000, 230 * show));
                    paint.setTextSize(size * 1.15f);
                    paint.setColor(alpha(0xFFFFFFFF, 255 * show));
                    cv.drawText(popTop, cx, cy, paint);
                    paint.setLetterSpacing(0.06f);
                    paint.setTextSize(size * 0.72f);
                    paint.setColor(alpha(Ui.ACCENT, 255 * show));
                    cv.drawText(popSub, cx, cy + size * 0.95f, paint);
                    paint.clearShadowLayer();
                    paint.setLetterSpacing(0f);
                    paint.setTypeface(null);
                }
            }

            if (paused || over) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xB3000000);
                rect.set(left, top, right, bottom);
                cv.drawRoundRect(rect, size * 0.3f, size * 0.3f, paint);
                paint.setColor(Ui.TEXT);
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTypeface(Ui.light());
                paint.setLetterSpacing(0.22f);
                paint.setTextSize(size * 1.05f);
                cv.drawText(over ? "GAME OVER" : "PAUSED", left + size * COLS / 2f,
                        top + size * ROWS / 2f, paint);
                paint.setLetterSpacing(0f);
                paint.setTypeface(null);
            }
            if (moving) postInvalidateOnAnimation();
        }
    }

    /** Shows the shape that comes next. */
    final class NextView extends View {
        private final Paint stamp = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final RectF rect = new RectF();
        private final Gems gems = new Gems();

        NextView(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float size = Math.min(getWidth() / 4.6f, getHeight() / 3.2f);
            int minX = 4, maxX = 0, minY = 4, maxY = 0;
            for (int[] cell : SHAPES[nextKind]) {
                minX = Math.min(minX, cell[0]);
                maxX = Math.max(maxX, cell[0]);
                minY = Math.min(minY, cell[1]);
                maxY = Math.max(maxY, cell[1]);
            }
            // Centered on the shape itself, not on the box it turns in.
            float offX = (getWidth() - (maxX - minX + 1) * size) / 2f - minX * size;
            float offY = (getHeight() - (maxY - minY + 1) * size) / 2f - minY * size;
            for (int[] cell : SHAPES[nextKind]) {
                float x = offX + cell[0] * size;
                float y = offY + cell[1] * size;
                rect.set(x, y, x + size, y + size);
                cv.drawBitmap(gems.get(nextKind, size), null, rect, stamp);
            }
        }
    }
}
