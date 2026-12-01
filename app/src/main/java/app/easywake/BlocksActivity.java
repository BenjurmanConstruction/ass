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
    /**
     * Stone colors, kept dark and earthy: patina teal, old gold, plum, slate blue,
     * burnt copper, moss and garnet.
     */
    private static final int[] COLORS = {0xFF2F8A8A, 0xFFB5872B, 0xFF72458C, 0xFF3A5891,
            0xFFB0562A, 0xFF4B7C3B, 0xFF9C2A30, 0xFFE9B94E};
    /**
     * The ember: a single molten block you earn by filling the crucible (every ten
     * rows). It is not one of the seven shapes in the bag; it melts every stone within
     * reach of where it lands. Its color is the last entry in COLORS.
     */
    private static final int EMBER = 7;
    /** Stones whose centers are within this many cells (squared) of the ember melt. */
    private static final int EMBER_REACH2 = 5;
    /** The glow that takes full rows away. */
    private static final int GOLD = 0xFFE9B94E;
    private static final int GOLD_HOT = 0xFFFFE7A6;
    /** A warm off-white, so highlights read as worn rather than polished. */
    private static final int WARM = 0xFFEADBB8;
    /** How long a full row takes to melt away, and the rows above to settle. */
    private static final long CLEAR_MS = 720;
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
    // An ember going off uses the same hold-and-melt as a row clear, on a patch of cells.
    private boolean blast;
    private int blastCol;
    private int blastRow;
    private final boolean[][] blastMask = new boolean[ROWS][COLS];
    /** Embers earned but not yet dealt. */
    private int owed;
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
    private Crucible crucible;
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
        crucible = new Crucible(this);
        LinearLayout.LayoutParams lm = new LinearLayout.LayoutParams(Ui.dp(this, 46),
                Ui.dp(this, 36));
        lm.topMargin = Ui.dp(this, 5);
        side.addView(crucible, lm);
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
        clearBlast();
        owed = 0;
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

    private void clearBlast() {
        blast = false;
        for (boolean[] row : blastMask) java.util.Arrays.fill(row, false);
    }

    private void spawn() {
        kind = nextKind;
        if (owed > 0) {
            // An earned ember goes into NEXT, so you see it coming.
            owed--;
            nextKind = EMBER;
        } else {
            nextKind = draw();
        }
        // The ember is one cell: its four cells all sit on the same spot.
        cells = new int[4][2];
        if (kind != EMBER) {
            for (int i = 0; i < 4; i++) {
                cells[i][0] = SHAPES[kind][i][0];
                cells[i][1] = SHAPES[kind][i][1];
            }
        }
        px = kind == EMBER ? COLS / 2 - 1 : (COLS - BOX[kind]) / 2;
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
        if (!running || kind == 1 || kind == EMBER) return;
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

    /** The ember lands: every stone within reach melts, and the ember goes with them. */
    private void detonate() {
        long now = SystemClock.uptimeMillis();
        blastCol = px + cells[0][0];
        blastRow = py + cells[0][1];
        int melted = 0;
        for (int r = 0; r < ROWS; r++) {
            for (int c = 0; c < COLS; c++) {
                int dx = c - blastCol;
                int dy = r - blastRow;
                blastMask[r][c] = board[r][c] != 0 && dx * dx + dy * dy <= EMBER_REACH2;
                if (blastMask[r][c]) melted++;
            }
        }
        // Ten points a stone, times the level, and a tenth of that in coupons as usual.
        int points = 10 * melted * level();
        score += points;
        int pay = points / 10;
        Wallet.addCoupons(this, pay);
        won += pay;
        Sfx.play(this, Sfx.BOOM, 0.45f);
        Sfx.play(this, Sfx.ZAP);
        boardView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);

        popTop = "MELTDOWN";
        popSub = melted == 0 ? "nothing in reach"
                : melted + (melted == 1 ? " stone" : " stones") + "   +"
                + String.format(Locale.US, "%,d", pay) + " FC";
        popRow = Math.max(4, blastRow - 2);
        popStart = now;

        lockStart = 0;
        blast = true;
        clearCount = 4;
        clearSeed = rnd.nextInt(100000);
        clearStart = now;
        clearing = true;
        running = false;
        handler.removeCallbacks(tick);
        handler.postDelayed(endClear, CLEAR_MS);
        paint();
    }

    private void land() {
        if (kind == EMBER) {
            detonate();
            return;
        }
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
        // Every tenth row tips the crucible: one ember is on its way.
        if (lines / 10 < (lines + cleared) / 10) owed++;
        lines += cleared;
        streak++;
        Sfx.play(this, cleared >= 4 ? Sfx.BIG_WIN : Sfx.WIN);
        Sfx.play(this, Sfx.ZAP);
        boardView.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);

        popTop = CLEAR_NAMES[cleared];
        popSub = "+" + String.format(Locale.US, "%,d", pay) + " FC"
                + (level() > levelBefore ? "   EMBER EARNED"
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
        if (blast) {
            // An ember leaves a hole; nothing above it falls.
            for (int r = 0; r < ROWS; r++) {
                for (int c = 0; c < COLS; c++) {
                    if (blastMask[r][c]) board[r][c] = 0;
                }
            }
            clearBlast();
        } else {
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
        }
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
                        + "The crucible under LEVEL fills with gold as you clear rows. "
                        + "Every 10 rows it tips and an ember shows up in NEXT: a single "
                        + "glowing block that melts every stone within about two cells of "
                        + "where it lands (the gold ring shows its reach). Melted stones "
                        + "score 10 each, times your level. Nothing above the hole falls, "
                        + "and it can't be turned.\n\n"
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
        crucible.set((lines % 10) / 10f, owed > 0 || nextKind == EMBER
                || (kind == EMBER && !over));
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
     * Paints one rough-cut stone: a flat table in the middle and four sloped facets lit
     * softly from the top left, with a matte, speckled, slightly scratched surface
     * rather than a polished one.
     */
    private static Bitmap gem(int color, int s) {
        Bitmap square = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(square);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        Path path = new Path();
        float in = s * 0.25f;
        float far = s - in;

        p.setStyle(Paint.Style.FILL);
        facet(c, p, path, 0, 0, s, 0, far, in, in, in, mix(color, WARM, 0.24f));
        facet(c, p, path, 0, 0, in, in, in, far, 0, s, mix(color, WARM, 0.09f));
        facet(c, p, path, s, 0, s, s, far, far, far, in, mix(color, 0xFF000000, 0.32f));
        facet(c, p, path, 0, s, in, far, far, far, s, s, mix(color, 0xFF000000, 0.52f));

        // The table, barely lighter toward the light.
        p.setShader(new LinearGradient(in, in, far, far, mix(color, WARM, 0.05f),
                mix(color, 0xFF000000, 0.20f), Shader.TileMode.CLAMP));
        c.drawRect(in, in, far, far, p);
        p.setShader(null);

        // Wear: specks of dirt and dust, the same every time for each color.
        Random grain = new Random(color);
        int specks = Math.max(12, s * s / 22);
        for (int i = 0; i < specks; i++) {
            float gx = grain.nextFloat() * s;
            float gy = grain.nextFloat() * s;
            float gr = s * (0.010f + 0.022f * grain.nextFloat());
            boolean dark = grain.nextFloat() < 0.68f;
            p.setColor(dark ? alpha(0xFF000000, 22 + 34 * grain.nextFloat())
                    : alpha(WARM, 12 + 22 * grain.nextFloat()));
            c.drawCircle(gx, gy, gr, p);
        }
        // A few fine scratches.
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(Math.max(1f, s * 0.014f));
        for (int i = 0; i < 3; i++) {
            float x0 = grain.nextFloat() * s;
            float y0 = grain.nextFloat() * s;
            float len = s * (0.15f + 0.25f * grain.nextFloat());
            p.setColor(i == 0 ? alpha(WARM, 30) : alpha(0xFF000000, 34));
            c.drawLine(x0, y0, x0 + len, y0 + len * (0.3f + grain.nextFloat() * 0.5f), p);
        }

        // Facet edges, worn down.
        p.setStrokeWidth(Math.max(1f, s * 0.022f));
        p.setColor(alpha(WARM, 54));
        c.drawLine(0, 0, in, in, p);
        c.drawLine(in, in, far, in, p);
        c.drawLine(in, in, in, far, p);
        p.setColor(alpha(WARM, 20));
        c.drawLine(s, 0, far, in, p);
        c.drawLine(0, s, in, far, p);
        p.setColor(0x55000000);
        c.drawLine(s, s, far, far, p);
        c.drawLine(far, in, far, far, p);
        c.drawLine(in, far, far, far, p);
        p.setStyle(Paint.Style.FILL);

        // Only a dull catch of light where the glint used to be.
        p.setColor(alpha(WARM, 40));
        RectF r = new RectF(in + s * 0.05f, in + s * 0.05f, in + s * 0.20f, in + s * 0.11f);
        c.drawOval(r, p);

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
        p.setStrokeWidth(Math.max(1f, s * 0.035f));
        p.setColor(alpha(mix(color, 0xFF000000, 0.72f), 225));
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
                    art[i] = i == EMBER ? ember(s) : gem(COLORS[i], s);
                }
                size = s;
            }
            return art[kind];
        }
    }

    /** A lump of molten gold: bright at the heart, cooling to a dark crust. */
    private static Bitmap ember(int s) {
        Bitmap out = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        float m = s / 2f;
        int[] rings = {0xFF5A200C, 0xFF9A4316, 0xFFD27F26, GOLD, GOLD_HOT};
        float[] reach = {0.46f, 0.41f, 0.33f, 0.23f, 0.11f};
        for (int i = 0; i < rings.length; i++) {
            p.setColor(rings[i]);
            c.drawCircle(m, m, s * reach[i], p);
        }
        Random g = new Random(7);
        p.setColor(0xA02A1006);
        for (int i = 0; i < 7; i++) {
            double ang = g.nextDouble() * Math.PI * 2;
            float far = s * (0.27f + 0.13f * g.nextFloat());
            c.drawCircle(m + (float) Math.cos(ang) * far, m + (float) Math.sin(ang) * far,
                    s * (0.025f + 0.025f * g.nextFloat()), p);
        }
        return out;
    }

    /**
     * The crucible under LEVEL: it fills with gold over the ten rows of a level, and
     * its rim glows while an ember is waiting or in play.
     */
    final class Crucible extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private float part;
        private boolean ready;

        Crucible(Context c) {
            super(c);
        }

        void set(float p, boolean r) {
            if (p != part || r != ready) {
                part = p;
                ready = r;
                invalidate();
            }
        }

        private void pot(float cx, float halfTop, float halfBottom, float y0, float y1,
                         float from) {
            // The pot narrows toward its foot; "from" is the level to start drawing at.
            float half = halfBottom + (halfTop - halfBottom) * (y1 - from) / (y1 - y0);
            path.rewind();
            path.moveTo(cx - half, from);
            path.lineTo(cx + half, from);
            path.lineTo(cx + halfBottom, y1);
            path.lineTo(cx - halfBottom, y1);
            path.close();
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth();
            float h = getHeight();
            float cx = w / 2f;
            float line = Math.max(2f, h * 0.05f);
            float y0 = h * 0.12f;
            float y1 = h - line;
            float halfTop = w * 0.44f;
            float halfBottom = w * 0.30f;

            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(0xFF191512);
            pot(cx, halfTop, halfBottom, y0, y1, y0);
            cv.drawPath(path, paint);
            if (part > 0) {
                float level = y1 - (y1 - y0) * 0.9f * part;
                paint.setShader(new LinearGradient(0, level, 0, y1, GOLD, 0xFFB5531A,
                        Shader.TileMode.CLAMP));
                pot(cx, halfTop, halfBottom, y0, y1, level);
                cv.drawPath(path, paint);
                paint.setShader(null);
                // The bright skin on top of the gold.
                float half = halfBottom + (halfTop - halfBottom) * (y1 - level) / (y1 - y0);
                paint.setColor(GOLD_HOT);
                paint.setStrokeWidth(line);
                cv.drawLine(cx - half + line, level, cx + half - line, level, paint);
            }
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(line);
            paint.setColor(ready ? GOLD_HOT : 0xFF7C6A52);
            pot(cx, halfTop, halfBottom, y0, y1, y0);
            cv.drawPath(path, paint);
            // The rim.
            paint.setStrokeWidth(line * 1.6f);
            paint.setColor(ready ? GOLD_HOT : 0xFF9C876A);
            cv.drawLine(cx - halfTop - line, y0, cx + halfTop + line, y0, paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    /** The playing field. */
    final class BoardView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stamp = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Gems gems = new Gems();
        private Shader backdrop;
        private float backdropTop = -1;
        private float backdropSize = -1;

        BoardView(Context c) {
            super(c);
            stroke.setStyle(Paint.Style.STROKE);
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

        /** How strong the gold glow is at each point of the clear: quick in, slow out. */
        private float glowAt(float t) {
            return clamp(t / 0.12f) * (1 - clamp((t - 0.45f) / 0.5f))
                    * (clearCount >= 4 ? 1f : 0.75f);
        }

        /**
         * A gold glow swells over the full rows and a brighter band of it runs across;
         * as it passes, each stone turns to gold, sags, drips and is gone. t goes from
         * 0 to 1 over the clear.
         */
        private void melt(Canvas cv, float left, float top, float size, float t) {
            float width = size * COLS;
            float glow = glowAt(t);
            float run = clamp(t / 0.5f);
            run = run * run * (3 - 2 * run);
            float runFade = 1 - clamp((t - 0.42f) / 0.14f);

            cv.save();
            cv.clipRect(left, top, left + width, top + size * ROWS);
            paint.setStyle(Paint.Style.FILL);
            if (blast) {
                // The ember bursts: gold light swells out from where it landed.
                float bx = left + (blastCol + 0.5f) * size;
                float by = top + (blastRow + 0.5f) * size;
                float grow = clamp(t / 0.35f);
                grow = 1 - (1 - grow) * (1 - grow);
                float reach = size * ((float) Math.sqrt(EMBER_REACH2) + 0.5f) * grow;
                paint.setColor(alpha(GOLD, 46 * glow));
                cv.drawCircle(bx, by, reach * 1.25f, paint);
                paint.setColor(alpha(GOLD, 70 * glow));
                cv.drawCircle(bx, by, reach, paint);
                paint.setColor(alpha(GOLD_HOT, 120 * glow * (1 - grow * 0.6f)));
                cv.drawCircle(bx, by, reach * 0.45f, paint);
                stroke.setStrokeWidth(size * 0.12f * (1 - grow * 0.6f));
                stroke.setColor(alpha(GOLD_HOT, 200 * (1 - clamp(t / 0.5f))));
                cv.drawCircle(bx, by, reach, stroke);
            }
            for (int r = 0; r < ROWS; r++) {
                boolean row = clearRow[r];
                if (!row && !blast) continue;
                float y = top + r * size;
                if (row) {
                    // A soft halo around the row, wider and fainter toward its edge.
                    paint.setColor(alpha(GOLD, 30 * glow));
                    rect.set(left, y - size * 0.55f, left + width, y + size * 1.55f);
                    cv.drawRoundRect(rect, size * 0.5f, size * 0.5f, paint);
                    paint.setColor(alpha(GOLD, 44 * glow));
                    rect.set(left, y - size * 0.22f, left + width, y + size * 1.22f);
                    cv.drawRoundRect(rect, size * 0.3f, size * 0.3f, paint);
                }

                for (int c = 0; c < COLS; c++) {
                    if (board[r][c] == 0 || (!row && !blastMask[r][c])) continue;
                    int kindIndex = board[r][c] - 1;
                    int color = COLORS[kindIndex];
                    float x = left + c * size;
                    // The melt follows the bright band from left to right.
                    float wait = 0.04f + 0.30f * c / (COLS - 1f) + 0.06f * hash(r, c, clearSeed);
                    if (blast) {
                        // Around an ember the melt spreads outward from the middle.
                        wait = 0.03f + 0.10f * (float) Math.sqrt((c - blastCol)
                                * (c - blastCol) + (r - blastRow) * (r - blastRow));
                    }
                    float u = clamp((t - wait) / (0.97f - wait));
                    float e = u * u * (3 - 2 * u);
                    float fade = 1 - clamp((u - 0.5f) / 0.5f);
                    // The stone sags into a widening puddle at the foot of its cell.
                    float spread = size * 0.12f * e;
                    rect.set(x - spread, y + size * 0.92f * e, x + size + spread, y + size);
                    stamp.setAlpha(Math.round(255 * fade));
                    cv.drawBitmap(gems.get(kindIndex, size), null, rect, stamp);
                    // It turns to gold as it goes.
                    float turn = clamp(u / 0.3f);
                    if (turn > 0) {
                        float inset = size * 0.045f * (1 - e);
                        rect.inset(inset, Math.min(inset, rect.height() * 0.2f));
                        float rad = Math.min(size * 0.17f, rect.height() / 2);
                        paint.setColor(alpha(mix(GOLD, GOLD_HOT, e), 215 * turn * fade));
                        cv.drawRoundRect(rect, rad, rad, paint);
                    }
                    // Drips of it run down, stretching as they fall.
                    for (int d = 0; d < 3; d++) {
                        float begin = 0.08f + 0.42f * hash(r * 31 + d, c, clearSeed + 3);
                        if (u <= begin) continue;
                        float v = (u - begin) / (1 - begin);
                        float cx = x + size * (0.18f + 0.64f * hash(c, r * 17 + d, clearSeed));
                        float w = size * (0.15f - 0.07f * v);
                        float head = y + size * 0.9f + size * (0.15f + 2.7f * v * v);
                        float length = size * (0.2f + 0.75f * v);
                        rect.set(cx - w / 2, head - length, cx + w / 2, head);
                        paint.setColor(alpha(mix(color, GOLD, 0.7f),
                                220 * (1 - v) * (1 - v * 0.4f)));
                        cv.drawRoundRect(rect, w / 2, w / 2, paint);
                    }
                    // And a couple of sparks lift off.
                    for (int d = 0; d < 2; d++) {
                        float begin = 0.05f + 0.4f * hash(c, r * 13 + d, clearSeed + 5);
                        if (u <= begin) continue;
                        float v = (u - begin) / (1 - begin);
                        float mx = x + size * hash(r * 7 + d, c, clearSeed + 9);
                        float my = y + size * 0.4f - size * 1.7f * v;
                        paint.setColor(alpha(GOLD_HOT, 210 * (1 - v) * clamp(v / 0.1f)));
                        cv.drawCircle(mx, my, size * 0.055f * (1 - v * 0.5f), paint);
                    }
                }

                if (!row) continue;
                // The glow lies over the row, with the bright band running along it.
                paint.setColor(alpha(GOLD, 60 * glow));
                cv.drawRect(left, y, left + width, y + size, paint);
                if (runFade > 0) {
                    float bx = left + width * (run * 1.3f - 0.15f);
                    paint.setColor(alpha(GOLD_HOT, 34 * runFade));
                    cv.drawRect(bx - size * 1.1f, y, bx + size * 1.1f, y + size, paint);
                    paint.setColor(alpha(GOLD_HOT, 60 * runFade));
                    cv.drawRect(bx - size * 0.6f, y, bx + size * 0.6f, y + size, paint);
                    paint.setColor(alpha(GOLD_HOT, 110 * runFade));
                    cv.drawRect(bx - size * 0.2f, y, bx + size * 0.2f, y + size, paint);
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
                    if (board[r][c] == 0 || (clearing && blast && blastMask[r][c])) continue;
                    gemAt(cv, board[r][c] - 1, left + c * size, y, size);
                }
            }

            if (cells != null && !over && !clearing && kind == EMBER) {
                // The ember: a ring shows what it will melt, and it pulses as it falls.
                moving = true;
                int gy = ghostY();
                float pulse = 0.5f + 0.5f * (float) Math.sin(now / 150.0);
                float ex = left + (px + cells[0][0] + 0.5f) * size;
                float landY = top + (gy + cells[0][1] + 0.5f) * size;
                float reach = size * ((float) Math.sqrt(EMBER_REACH2) + 0.5f);
                cv.save();
                cv.clipRect(left, top, right, bottom);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(alpha(GOLD, 16 + 10 * pulse));
                cv.drawCircle(ex, landY, reach, paint);
                stroke.setStrokeWidth(Math.max(2f, size * 0.05f));
                stroke.setColor(alpha(GOLD_HOT, 90 + 50 * pulse));
                cv.drawCircle(ex, landY, reach, stroke);
                float ey = top + (py + cells[0][1] + 0.5f) * size;
                paint.setColor(alpha(GOLD, 36 + 30 * pulse));
                cv.drawCircle(ex, ey, size * (0.85f + 0.12f * pulse), paint);
                paint.setColor(alpha(GOLD_HOT, 46 + 30 * pulse));
                cv.drawCircle(ex, ey, size * 0.62f, paint);
                cv.restore();
                gemAt(cv, EMBER, ex - size / 2, ey - size / 2, size);
            } else if (cells != null && !over && !clearing) {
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
                    paint.setColor(alpha(GOLD_HOT, 75 * (1 - q)));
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
                melt(cv, left, top, size, t);
                flash = glowAt(t);
            }

            // The frame, which warms to gold while the glow is up.
            stroke.setStrokeWidth(Math.max(2f, size * 0.05f));
            stroke.setColor(alpha(mix(Ui.ACCENT, GOLD_HOT, flash * 0.7f), 110 + 120 * flash));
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
                    paint.setColor(alpha(GOLD_HOT, 255 * show));
                    cv.drawText(popTop, cx, cy, paint);
                    paint.setLetterSpacing(0.06f);
                    paint.setTextSize(size * 0.72f);
                    paint.setColor(alpha(WARM, 255 * show));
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
        private final Paint stamp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Gems gems = new Gems();

        NextView(Context c) {
            super(c);
        }

        @Override
        protected void onDraw(Canvas cv) {
            float size = Math.min(getWidth() / 4.6f, getHeight() / 3.2f);
            if (nextKind == EMBER) {
                // The ember sits alone in the middle, a little larger, with a glow.
                float big = size * 1.5f;
                float ex = getWidth() / 2f;
                float ey = getHeight() / 2f;
                stamp.setColor(alpha(GOLD, 60));
                cv.drawCircle(ex, ey, big * 0.8f, stamp);
                stamp.setColor(0xFF000000);
                rect.set(ex - big / 2, ey - big / 2, ex + big / 2, ey + big / 2);
                cv.drawBitmap(gems.get(EMBER, big), null, rect, stamp);
                return;
            }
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
