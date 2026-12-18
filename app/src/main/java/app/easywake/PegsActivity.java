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
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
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
 * Peg Pop: aim the cannon, fire a ball and let it bounce down through a pattern of
 * pegs. Clear every red peg before you run out of balls. Unlocked on the skill tree.
 */
public class PegsActivity extends Activity {
    private static final int BALLS = 3;
    /** Light this many pegs with one ball and you get the ball back. */
    private static final int BIG_SHOT = 85;
    /** Most Knowledge Points this game can pay in one day. */
    private static final int DAILY_KP = 50;
    private static final String[] BOARD_NAMES = PegBits.BOARD_NAMES;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private BoardView board;
    private TextView info;
    private int level;
    private int score;
    private int balls;
    /** Precision Aim shots in hand, whether the next shot is one, and the score that earns the next. */
    private int precision;
    private boolean armed;
    private int nextPrecisionAt;
    /** Ball colours to pick from: name, then light, middle and edge shades. */
    private static final String[] BALL_NAMES = {"Cream", "Gold", "Orange", "Lime", "Pink"};
    private static final int[][] BALL_COLORS = {
            {0xFFFFFDF0, 0xFFFFEFB0, 0xFFD9B35A},
            {0xFFFFF6C8, 0xFFFFCB3A, 0xFFB07A10},
            {0xFFFFE6C4, 0xFFFF9A3D, 0xFFB3501F},
            {0xFFF4FFD6, 0xFFA8E04A, 0xFF4F8A1E},
            {0xFFFFE6EE, 0xFFFF7FA8, 0xFFB03A62}};
    /** Which map the game starts on: a different one every time. */
    private int mapShift;
    private Button aimBtn;
    /** A Precision Aim shot is earned every this many points. */
    private static final int PRECISION_EVERY = 30000;
    /** Clearing every red peg on a map is rare, and pays like it. */
    private static final int CLEAR_BONUS = 500000, CLEAR_PER_BALL = 50000;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Tree.owned(this, "pegs")) {
            Toast.makeText(this, "Unlock Peg Pop in the skill tree first.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        // Thin margins: the board gets nearly the whole width of the screen.
        int pad = Ui.dp(this, 4);
        root.setPadding(pad, Ui.dp(this, 10), pad, Ui.dp(this, 6));
        LinearLayout bar = Ui.topBar(this, "Peg Pop");
        Button how = small("How");
        how.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showHow();
            }
        });
        Button look = small("Look");
        look.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                board.look();
            }
        });
        LinearLayout.LayoutParams lk = new LinearLayout.LayoutParams(Ui.dp(this, 64),
                Ui.dp(this, 40));
        lk.rightMargin = Ui.dp(this, 6);
        aimBtn = small("Aim+ 0");
        aimBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (precision <= 0) {
                    Toast.makeText(PegsActivity.this, "Precision Aim: a free shot that shows "
                            + "its whole path. You earn one every " + String.format(Locale.US,
                            "%,d", PRECISION_EVERY) + " points.", Toast.LENGTH_LONG).show();
                    return;
                }
                armed = !armed;
                paint();
                board.invalidate();
            }
        });
        LinearLayout.LayoutParams ak = new LinearLayout.LayoutParams(Ui.dp(this, 84),
                Ui.dp(this, 40));
        ak.rightMargin = Ui.dp(this, 6);
        bar.addView(aimBtn, ak);
        bar.addView(look, lk);
        bar.addView(how, new LinearLayout.LayoutParams(Ui.dp(this, 64), Ui.dp(this, 40)));
        root.addView(bar, Ui.full(this, 0));

        info = Ui.text(this, "", 14, Ui.ACCENT);
        info.setTypeface(Ui.medium());
        root.addView(info, Ui.full(this, 6));

        board = new BoardView(this);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        bp.topMargin = Ui.dp(this, 4);
        root.addView(board, bp);

        // Aim a hair left, fire, aim a hair right.
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        controls.addView(nudge("◀", -1), side());
        Button fire = Ui.button(this, "FIRE", true);
        fire.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        fire.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                board.shoot();
            }
        });
        LinearLayout.LayoutParams fp = new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 2f);
        int m = Ui.dp(this, 4);
        fp.setMargins(m, 0, m, 0);
        controls.addView(fire, fp);
        controls.addView(nudge("▶", 1), side());
        root.addView(controls, Ui.full(this, 4));

        setContentView(root);
        Bg.apply(this, root);
        newGame();
    }

    private Button small(String label) {
        Button bt = Ui.button(this, label, false);
        bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        bt.setPadding(0, 0, 0, 0);
        return bt;
    }

    private LinearLayout.LayoutParams side() {
        return new LinearLayout.LayoutParams(0, Ui.dp(this, 52), 1f);
    }

    /** A button that turns the cannon a little, and keeps turning while held. */
    private Button nudge(String label, final int dir) {
        final Button bt = Ui.button(this, label, false);
        bt.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        bt.setPadding(0, 0, 0, 0);
        final int[] ticks = {0};
        final Runnable repeat = new Runnable() {
            @Override
            public void run() {
                // The longer the arrow is held, the faster it swings: up to eight times as
                // fast after about a second and a half.
                float fast = Math.min(8f, 1f + ticks[0]++ / 5f);
                board.turn(dir * 0.012f * fast);
                handler.postDelayed(this, 40);
            }
        };
        bt.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent e) {
                int a = e.getActionMasked();
                if (a == MotionEvent.ACTION_DOWN) {
                    v.setPressed(true);
                    ticks[0] = 0;
                    board.turn(dir * 0.006f);
                    handler.postDelayed(repeat, 220);
                } else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) {
                    v.setPressed(false);
                    handler.removeCallbacks(repeat);
                }
                return true;
            }
        });
        return bt;
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }

    private void newGame() {
        level = 1;
        score = 0;
        balls = BALLS;
        precision = 0;
        armed = false;
        mapShift = new Random().nextInt(45);
        nextPrecisionAt = PRECISION_EVERY;
        board.build(level);
        paint();
    }

    private void paint() {
        info.setText(String.format(Locale.US, "Level %d: %s   •   Balls %d   •   Red "
                + "%d   •   x%d   •   %,d", level,
                board.title(level), balls, board.goldLeft(),
                board.multiplier(), score));
        if (aimBtn != null) {
            aimBtn.setText(armed ? "AIM ON" : "Aim+ " + precision);
            aimBtn.setAlpha(precision > 0 ? 1f : 0.5f);
        }
    }

    /** Called by the board when a shot has finished and its pegs are cleared. */
    private void shotDone(int points, boolean caught, int feverBonus) {
        score += points + feverBonus;
        earnPrecision();
        if (caught) {
            balls++;
            Toast.makeText(this, "In the bucket. Free ball!", Toast.LENGTH_SHORT).show();
        }
        // With only three balls a map, a huge shot earns the ball back.
        if (board.lastHits() >= BIG_SHOT) {
            balls++;
            Toast.makeText(this, board.lastHits() + " pegs in one shot. Free ball!",
                    Toast.LENGTH_SHORT).show();
        }
        if (board.goldLeft() == 0) {
            int bonus = CLEAR_BONUS + balls * CLEAR_PER_BALL;
            score += bonus;
            earnPrecision();
            Sfx.play(this, Sfx.BIG_WIN);
            final int cleared = level;
            level++;
            balls = BALLS;
            board.build(level);
            paint();
            new AlertDialog.Builder(this)
                    .setTitle("MAP " + cleared + " CLEARED!")
                    .setMessage(String.format(Locale.US, "Every red peg gone. That's rare."
                            + "\n\nFinal shot bonus: %,d\nClear bonus: %,d\nScore: %,d"
                            + "\n\nNext board: %s", feverBonus, bonus,
                            score, board.title(level)))
                    .setPositiveButton("Next level", null)
                    .show();
            return;
        }
        if (balls <= 0 && precision <= 0) {
            outOfBalls();
            return;
        }
        // No balls left but a Precision Aim shot in hand: that's the next shot.
        if (balls <= 0) armed = true;
        paint();
    }

    /** Hands out a Precision Aim shot for every PRECISION_EVERY points passed. */
    private void earnPrecision() {
        int won = 0;
        while (score >= nextPrecisionAt && won < 3) {
            nextPrecisionAt += PRECISION_EVERY;
            won++;
        }
        // A huge bonus doesn't hand out a pile of them: three at most, then catch up.
        if (score >= nextPrecisionAt) {
            nextPrecisionAt = (score / PRECISION_EVERY + 1) * PRECISION_EVERY;
        }
        if (won > 0) {
            precision += won;
            Toast.makeText(this, "Precision Aim earned! Tap Aim+ to use it.",
                    Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Out of balls with red pegs still up: the map doesn't have to be cleared to move on.
     * Carry on to the next map with the score so far, or stop here and bank it.
     */
    private void outOfBalls() {
        if (isFinishing()) {
            gameOver();
            return;
        }
        final int left = board.goldLeft();
        new AlertDialog.Builder(this)
                .setTitle("Out of balls")
                .setMessage(String.format(Locale.US, "%d red peg%s left on this map.\nScore "
                        + "so far: %,d\n\nMove on to the next map and keep your score, or "
                        + "finish here and bank it. Clearing a map still pays a bonus for "
                        + "every ball left.", left, left == 1 ? "" : "s", score))
                .setCancelable(false)
                .setPositiveButton("Next map", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        level++;
                        balls = BALLS;
                        armed = false;
                        board.build(level);
                        paint();
                    }
                })
                .setNegativeButton("Finish", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        gameOver();
                    }
                })
                .show();
    }

    private void gameOver() {
        int best = Prefs.getInt(this, "pegsBest", 0);
        boolean record = score > best;
        if (record) Prefs.putInt(this, "pegsBest", score);
        int earnedToday = Prefs.getInt(this, "pegsKpDay", 0) == Progress.today()
                ? Prefs.getInt(this, "pegsKp", 0) : 0;
        int kp = Math.max(0, Math.min(Math.min(25, score / 10000), DAILY_KP - earnedToday));
        if (kp > 0) {
            Scores.addPoints(this, kp);
            Prefs.putInt(this, "pegsKpDay", Progress.today());
            Prefs.putInt(this, "pegsKp", earnedToday + kp);
        }
        Stats.add(this, "pegsGames", 1);
        Stats.log(this, String.format(Locale.US, "Peg Pop: %,d points, reached level %d",
                score, level));
        String msg = String.format(Locale.US, "Score %,d\nReached level %d", score, level)
                + (record ? "\n\nNew best score!" : String.format(Locale.US, "\nBest: %,d",
                best))
                + (kp > 0 ? "\n\n+" + kp + " Knowledge Points"
                : "\n\nNo Knowledge Points this time. They come at 1 per 10,000 points, up "
                + "to " + DAILY_KP + " a day.");
        paint();
        if (isFinishing()) return;
        new AlertDialog.Builder(this)
                .setTitle("Game over")
                .setMessage(msg)
                .setCancelable(false)
                .setPositiveButton("Play again", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        newGame();
                    }
                })
                .setNegativeButton("Close", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        finish();
                    }
                })
                .show();
    }

    /** Lets the player choose the ball's colour. It's remembered. */
    private void pickBall() {
        int now = Math.max(0, Math.min(BALL_NAMES.length - 1, Prefs.getInt(this, "pegBall", 0)));
        new AlertDialog.Builder(this)
                .setTitle("Ball colour")
                .setSingleChoiceItems(BALL_NAMES, now, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        Prefs.putInt(PegsActivity.this, "pegBall", which);
                        board.ballColour(which);
                        d.dismiss();
                    }
                })
                .setNegativeButton("Close", null).show();
    }

    private void showHow() {
        new AlertDialog.Builder(this)
                .setTitle("How to play")
                .setNeutralButton("Ball colour", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        pickBall();
                    }
                })
                .setMessage("Drag on the board to swing the cannon, or use the arrows for "
                        + "fine aim. The dotted line shows the ball's path up to its "
                        + "first bounce and a little beyond. Press FIRE to shoot.\n\n"
                        + "Every peg or brick the ball touches lights up and pops a moment "
                        + "later. Clear all the RED ones for the big bonus.\n\n"
                        + "Bricks join up into ramps: the ball rolls down them, lighting "
                        + "every brick it passes.\n\n"
                        + "• Yellow pegs: 10 points\n"
                        + "• Red pegs: 100 points\n"
                        + "• Pink peg: 500 points. It moves every shot.\n"
                        + "• Green pegs: fire a second ball from the peg.\n\n"
                        + "As the red pegs run down, every point is multiplied: x2, x3, "
                        + "x5 and finally x10 for the last few. Long shots also build a "
                        + "combo.\n\n"
                        + "Land a ball in the bucket for a free ball, and light " + BIG_SHOT
                        + " or more pegs with one ball to get that ball back. When you hit the "
                        + "last red peg the ball slows down and drops into one of five "
                        + "bonus slots, worth up to 100,000.\n\n"
                        + "The map is taller than the screen: the view follows the ball "
                        + "down, and Look steps it down the map so you can plan a shot. "
                        + "Hold an arrow and the aim swings faster the longer you hold; tap "
                        + "it for a fine nudge, or just touch the board where you want to "
                        + "aim.\n\n"
                        + "You get " + BALLS + " balls a map, and it's a game for score: run "
                        + "out and you move on to the next map. Clearing every red peg is "
                        + "rare and pays 500,000, plus 50,000 a ball left.\n\n"
                        + "Bumpers fire the ball back up. Bars on the walls kick it toward "
                        + "the middle. A line or curve of pegs packed tight is a rail: come "
                        + "in at a shallow angle and the ball rolls along it. The rows that "
                        + "slide side to side each carry a red peg.\n\n"
                        + "Every 30,000 points earns a Precision Aim: a free shot that shows "
                        + "its whole path. Tap Aim+ to use one.\n\nWhen the game ends you earn 1 Knowledge Point "
                        + "per 10,000 points, up to 25 a game and " + DAILY_KP + " a day.")
                .setPositiveButton("Got it", null)
                .show();
    }

    /** The board: pegs, balls, the bucket and the physics that moves them. */
    final class BoardView extends View {
        private static final float PEG_R = PegBits.PEG_R;
        private static final float BRICK_R = PegBits.BRICK_R;
        private static final float BALL_R = PegBits.BALL_R;
        private static final float SPEED = 1.0f;
        /** The map is this many screens tall; the view scrolls to follow the ball. */
        private static final float TALL = 1.8f;
        // ---------- eye candy: sparks, floating scores, fading pegs ----------

        /** A fleck thrown off a peg when the ball hits it. */
        private final class Spark {
            float x, y, vx, vy, life;
            int color;
        }

        /** Points drifting up from a hit. */
        private final class Rise {
            float x, y, life;
            String text;
            int color;
        }

        /** A cleared peg, shrinking away. */
        private final class Ghost {
            PegBits.Peg peg;
            float life;
        }

        /** A shockwave spreading from a hit. */
        private final class Ring {
            float x, y, life, span, size;
            int color;
        }

        private final List<Ring> rings = new ArrayList<>();
        /** Seconds the map has been on screen: drives the moving targets. */
        private float mapClock;
        /** A brief flash over the whole board when a red peg goes. */
        private float flash;
        private Shader glowShade, bucketShade, bumperShade, steelShade;
        /** Tints for the glow: the four peg colours, the bumper's amber, the bucket's gold. */
        private final android.graphics.ColorFilter[] tints = new android.graphics.ColorFilter[6];

        {
            int[] c = {0xFFF2C230, 0xFFFF4B3A, 0xFF7BD63F, 0xFFFF6B9D, 0xFFFFB347, 0xFFFFC65C};
            for (int i = 0; i < c.length; i++) {
                tints[i] = new android.graphics.PorterDuffColorFilter(c[i],
                        android.graphics.PorterDuff.Mode.MULTIPLY);
            }
        }

        private final android.graphics.PorterDuffXfermode addMode =
                new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.ADD);
        private final List<Spark> sparks = new ArrayList<>();
        private final List<Rise> rises = new ArrayList<>();
        private final List<Ghost> ghosts = new ArrayList<>();
        private long lastFrame;

        private void burst(PegBits.Peg p, int points) {
            float px = p.brick ? (p.x + p.x2) / 2 : p.x, py = p.brick ? (p.y + p.y2) / 2 : p.y;
            float hard = hardness();
            int n = (int) ((p.bumper ? 14 : p.kind == 0 ? 7 : 16) * hard);
            int tone = p.bumper ? 0xFFFFB347 : colors[p.kind];
            // A hard hit makes the peg jump more, too.
            p.pop *= Math.min(1.6f, hard);
            if (rings.size() < 40) {
                Ring g = new Ring();
                g.x = px;
                g.y = py;
                g.span = p.kind == 1 || p.kind == 3 || p.bumper ? 0.5f : 0.32f;
                g.life = g.span;
                g.size = (p.bumper ? 0.11f : p.kind == 1 || p.kind == 3 ? 0.1f : 0.05f) * hard;
                g.color = tone;
                rings.add(g);
            }
            if (p.kind == 1) flash = 0.12f;
            for (int i = 0; i < n && sparks.size() < 260; i++) {
                Spark s = new Spark();
                double a = rnd.nextFloat() * Math.PI * 2;
                float v = (0.15f + rnd.nextFloat() * 0.35f) * hard;
                s.x = px;
                s.y = py;
                s.vx = (float) Math.cos(a) * v;
                s.vy = (float) Math.sin(a) * v - 0.15f;
                s.life = 0.35f + rnd.nextFloat() * 0.4f;
                // Every third fleck is white-hot.
                s.color = i % 3 == 0 ? 0xFFFFFFFF : tone;
                sparks.add(s);
            }
            if (points >= 100 && rises.size() < 24) {
                Rise r = new Rise();
                r.x = px;
                r.y = py - PEG_R * 2;
                r.life = 0.9f;
                r.text = "+" + (points >= 1000 ? String.format(Locale.US, "%,d", points)
                        : String.valueOf(points));
                r.color = tone;
                rises.add(r);
            }
            // Call out a long run every ten pegs.
            if (!p.bumper && shotHits > 0 && shotHits % 10 == 0 && rises.size() < 26) {
                Rise r = new Rise();
                r.x = Math.max(0.15f, Math.min(0.85f, px));
                r.y = py - PEG_R * 5;
                r.life = 1.1f;
                r.text = shotHits + " PEGS!";
                r.color = 0xFFFFFFFF;
                rises.add(r);
            }
        }

        /** Moves the sparks, scores and fading pegs on by dt seconds. */
        private void animate(float dt) {
            for (int i = sparks.size() - 1; i >= 0; i--) {
                Spark s = sparks.get(i);
                s.life -= dt;
                if (s.life <= 0) {
                    sparks.remove(i);
                    continue;
                }
                s.vy += 0.9f * dt;
                s.x += s.vx * dt;
                s.y += s.vy * dt;
            }
            for (int i = rises.size() - 1; i >= 0; i--) {
                Rise r = rises.get(i);
                r.life -= dt;
                r.y -= 0.07f * dt;
                if (r.life <= 0) rises.remove(i);
            }
            for (int i = rings.size() - 1; i >= 0; i--) {
                Ring g = rings.get(i);
                g.life -= dt;
                if (g.life <= 0) rings.remove(i);
            }
            if (flash > 0) flash -= dt;
            for (int i = ghosts.size() - 1; i >= 0; i--) {
                Ghost g = ghosts.get(i);
                g.life -= dt;
                if (g.life <= 0) ghosts.remove(i);
            }
        }

        /** How far the view has scrolled down the map, in board widths. */
        private float camY;
        /** Where the Look button has parked the view (0 top, 1 middle, 2 bottom). */
        private int lookAt;
        private boolean returning;

        /** How many pegs the shot that just ended lit. */
        int lastHits() {
            return shotHits;
        }

        /** What this level's map is called. */
        String title(int lvl) {
            return PegBits.title(lvl + mapShift, worldUnits());
        }

        /** The whole map's height in board widths. */
        private float worldUnits() {
            return heightUnits() * TALL;
        }

        private float maxCam() {
            return Math.max(0, worldUnits() - heightUnits());
        }

        /** The Look button: step the view down the map to plan a shot, then back to the top. */
        void look() {
            if (shooting) return;
            lookAt = (lookAt + 1) % 3;
            returning = false;
            invalidate();
        }
        private static final float CANNON_Y = 0.07f;
        private static final float BUCKET_HALF = 0.13f;
        /**
         * Warm colours only, easy on the eyes at night: most pegs golden yellow, the ones
         * to clear red, the second-ball pegs green, the moving bonus pink.
         */
        private final int[] colors = {0xFFF2C230, 0xFFFF4B3A, 0xFF7BD63F, 0xFFFF6B9D};
        /** The painted scene behind the pegs, one per level, made once per board size. */
        private Bitmap backdrop;
        private BitmapShader backdropShade;
        private int backdropFor = -1;
        private final int[] feverSlots = {10000, 50000, 100000, 50000, 10000};

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path path = new Path();
        private final Random rnd = new Random();
        private final List<PegBits.Peg> pegs = new ArrayList<>();
        private final List<PegBits.Ball> flying = new ArrayList<>();
        /** Shading for each color, made to fit the board's size. */
        private Shader[] pegShade;
        private Shader[] brickShade;
        private Shader ballShade;
        private float shadeWidth;
        /** Seconds since the shot began, and when it last lit something new. */
        private float shotClock;
        private float lastNewHit;
        /** Lit pegs still on the board, oldest first. */
        private final List<PegBits.Peg> litOrder = new ArrayList<>();
        /** The same, for the aim line's look ahead. */
        private final List<PegBits.Peg> traceLit = new ArrayList<>();
        private float traceClock;

        /** How hard the ball in play last hit something: 1 is an ordinary knock. */
        private float hardness() {
            float most = 0;
            for (PegBits.Ball b : flying) most = Math.max(most, b.impact);
            return Math.max(0.7f, Math.min(2.2f, most / 0.8f));
        }

        /** Pops the pegs whose glow has run out, each leaving a quick fade behind. */
        private void expireLit() {
            while (!litOrder.isEmpty()
                    && shotClock - litOrder.get(0).litAt > PegBits.LIT_SECONDS) {
                PegBits.Peg p = litOrder.remove(0);
                if (p.gone) continue;
                p.gone = true;
                pegs.remove(p);
                if (ghosts.size() < 400) {
                    Ghost g = new Ghost();
                    g.peg = p;
                    g.life = 0.28f;
                    ghosts.add(g);
                }
            }
        }

        private final PegBits.Hits hitter = new PegBits.Hits() {
            @Override
            public void hit(PegBits.Peg p) {
                hitPeg(p);
            }
        };
        private int pendingLevel = -1;
        private int goldAtStart = 1;

        /** Cannon angle in radians: 0 points straight down, positive to the right. */
        private float angle = 0.3f;
        private boolean shooting;
        private boolean fever;
        private boolean caught;
        private int feverBonus;
        private long lastStep;
        private long shotStart;
        private int shotHits;
        private int shotPoints;
        private float bucketPhase;

        BoardView(Context c) {
            super(c);
        }

        private float heightUnits() {
            return getWidth() <= 0 ? 1.4f : getHeight() / (float) getWidth();
        }

        int goldLeft() {
            int n = 0;
            for (PegBits.Peg p : pegs) {
                if (p.kind == 1) n++;
            }
            return n;
        }

        /** Points are worth more as the gold pegs run out. */
        int multiplier() {
            float left = goldLeft() / (float) Math.max(1, goldAtStart);
            if (left > 0.6f) return 1;
            if (left > 0.4f) return 2;
            if (left > 0.24f) return 3;
            if (left > 0.1f) return 5;
            return 10;
        }

        // ---------- backdrops ----------

        /** Dark scenes and bright ones take turns, map by map. */
        private static final int[] THEME_ORDER = {8, 0, 9, 4, 10, 1, 11, 3, 8, 7, 9, 2, 10, 5,
                11, 6};

        /**
         * Paints the scene for this level at half size (it is soft anyway, and that keeps it
         * light on memory), then stretches it over the board. Everything is in warm, dark
         * colours so the yellow pegs stand out and nothing glares at night.
         */
        private void makeBackdrop(int w, int h) {
            int key = (level + mapShift) * 100000 + w + 7;
            if (w <= 0 || h <= 0 || (backdrop != null && backdropFor == key)) return;
            backdropFor = key;
            try {
                int bw = Math.max(1, w / 2), bh = Math.max(1, h / 2);
                Bitmap bm = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
                Canvas c = new Canvas(bm);
                paintScene(c, THEME_ORDER[(level - 1 + mapShift) % THEME_ORDER.length], bw, bh,
                        new Random(level * 7919L));
                if (backdrop != null) backdrop.recycle();
                backdrop = bm;
                backdropShade = new BitmapShader(bm, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                android.graphics.Matrix m = new android.graphics.Matrix();
                m.setScale(w / (float) bw, h / (float) bh);
                backdropShade.setLocalMatrix(m);
            } catch (Throwable t) {
                // Out of memory or anything else: fall back to the plain dark board.
                backdrop = null;
                backdropShade = null;
            }
        }

        private void sky(Canvas c, Paint p, float w, float h, int[] cols, float[] stops) {
            p.setShader(new LinearGradient(0, 0, 0, h, cols, stops, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
        }

        private void glow(Canvas c, Paint p, float x, float y, float r, int color) {
            p.setShader(new RadialGradient(x, y, r, new int[]{color, color & 0x00FFFFFF},
                    null, Shader.TileMode.CLAMP));
            c.drawCircle(x, y, r, p);
            p.setShader(null);
        }

        /** A jagged or rolling skyline from the left edge to the right, filled to the bottom. */
        private void ridge(Canvas c, Paint p, Random r, float w, float h, float y, float rough,
                           int color, boolean smooth) {
            Path path = new Path();
            path.moveTo(0, h);
            path.lineTo(0, y);
            int n = smooth ? 6 : 14;
            float px = 0, py = y;
            for (int i = 1; i <= n; i++) {
                float x = w * i / n;
                float ny = y + (r.nextFloat() - 0.5f) * 2 * rough;
                if (smooth) path.quadTo((px + x) / 2, py - rough * (r.nextFloat() - 0.2f), x, ny);
                else path.lineTo(x, ny);
                px = x;
                py = ny;
            }
            path.lineTo(w, h);
            path.close();
            p.setColor(color);
            c.drawPath(path, p);
        }

        private void paintScene(Canvas c, int theme, float w, float h, Random r) {
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setStyle(Paint.Style.FILL);
            switch (theme) {
                case 0: // Sunset: a big sun going down behind plum ridges.
                    sky(c, p, w, h, new int[]{0xFF4A1040, 0xFFB5234A, 0xFFFF7A2E, 0xFFFFC04A},
                            new float[]{0f, 0.35f, 0.62f, 0.76f});
                    glow(c, p, w * 0.5f, h * 0.72f, w * 0.7f, 0xCCFFE08A);
                    p.setColor(0xFFFFF0B0);
                    c.drawCircle(w * 0.5f, h * 0.72f, w * 0.13f, p);
                    ridge(c, p, r, w, h, h * 0.74f, h * 0.04f, 0xFF7A1F4A, false);
                    ridge(c, p, r, w, h, h * 0.82f, h * 0.035f, 0xFF4A1238, false);
                    ridge(c, p, r, w, h, h * 0.91f, h * 0.03f, 0xFF2A0A24, false);
                    break;
                case 1: // Canyon: bright bands of rock.
                    c.drawColor(0xFFFFB45A);
                    int[] rock = {0xFFF08A3A, 0xFFE0602E, 0xFFC9403A, 0xFFA82E4A, 0xFF7A2248,
                            0xFF4A163A};
                    for (int i = 0; i < rock.length; i++) {
                        ridge(c, p, r, w, h, h * (0.08f + 0.16f * i), h * 0.035f, rock[i], true);
                    }
                    glow(c, p, w * 0.8f, h * 0.04f, w * 0.7f, 0xAAFFF0B0);
                    break;
                case 2: // Embers: sparks pouring up out of a furnace glow.
                    sky(c, p, w, h, new int[]{0xFF3A0A1E, 0xFF8A1A2A, 0xFFE0502A, 0xFFFFA83A},
                            new float[]{0f, 0.45f, 0.8f, 1f});
                    glow(c, p, w * 0.5f, h * 1.02f, w * 1.0f, 0xEEFFD06A);
                    // Soft drifts of heat, big and blurred: nothing small and round that
                    // could be taken for a peg.
                    for (int i = 0; i < 9; i++) {
                        glow(c, p, r.nextFloat() * w, h * (0.35f + 0.65f * r.nextFloat()),
                                w * (0.22f + 0.2f * r.nextFloat()), 0x33FFB03A);
                    }
                    p.setAlpha(255);
                    break;
                case 3: // Forest: green depths with shafts of gold light.
                    sky(c, p, w, h, new int[]{0xFF1E6A3A, 0xFF2E9A4A, 0xFF8AC94A, 0xFF1A4A2A},
                            new float[]{0f, 0.35f, 0.6f, 1f});
                    for (int i = 0; i < 5; i++) {
                        Path ray = new Path();
                        float x = w * (0.1f + 0.2f * i + 0.1f * r.nextFloat());
                        ray.moveTo(x, 0);
                        ray.lineTo(x + w * 0.09f, 0);
                        ray.lineTo(x + w * 0.3f, h);
                        ray.lineTo(x + w * 0.12f, h);
                        ray.close();
                        p.setColor(0x33FFF0A0);
                        c.drawPath(ray, p);
                    }
                    for (int i = 0; i < 8; i++) {
                        float x = w * (i + r.nextFloat() * 0.6f) / 8f;
                        float tw = w * (0.025f + 0.04f * r.nextFloat());
                        p.setColor(i % 2 == 0 ? 0xFF14422A : 0xFF1E5A34);
                        c.drawRect(x, 0, x + tw, h, p);
                    }
                    break;
                case 4: // Dunes: rose sky over golden sand.
                    sky(c, p, w, h, new int[]{0xFFB52A5A, 0xFFFF6A4A, 0xFFFFB85A, 0xFFFFE08A},
                            new float[]{0f, 0.35f, 0.6f, 0.72f});
                    glow(c, p, w * 0.72f, h * 0.3f, w * 0.45f, 0xCCFFF6C0);
                    p.setColor(0xFFFFFBE0);
                    c.drawCircle(w * 0.72f, h * 0.3f, w * 0.09f, p);
                    int[] sand = {0xFFF2B04A, 0xFFE08A34, 0xFFC0622A, 0xFF8A3A24};
                    for (int i = 0; i < sand.length; i++) {
                        ridge(c, p, r, w, h, h * (0.6f + 0.1f * i), h * 0.05f, sand[i], true);
                    }
                    break;
                case 5: // Lava: bright rivers through dark red rock.
                    sky(c, p, w, h, new int[]{0xFF3A0A14, 0xFF6A1420, 0xFF3A0A14},
                            new float[]{0f, 0.5f, 1f});
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeCap(Paint.Cap.ROUND);
                    for (int i = 0; i < 11; i++) {
                        Path crack = new Path();
                        float x = r.nextFloat() * w, y = r.nextFloat() * h;
                        crack.moveTo(x, y);
                        for (int k = 0; k < 7; k++) {
                            x += (r.nextFloat() - 0.5f) * w * 0.3f;
                            y += r.nextFloat() * h * 0.09f;
                            crack.lineTo(x, y);
                        }
                        p.setColor(0x66FF5A1F);
                        p.setStrokeWidth(w * 0.045f);
                        c.drawPath(crack, p);
                        p.setColor(0xFFFF9A2E);
                        p.setStrokeWidth(w * 0.014f);
                        c.drawPath(crack, p);
                        p.setColor(0xFFFFE08A);
                        p.setStrokeWidth(w * 0.005f);
                        c.drawPath(crack, p);
                    }
                    p.setStyle(Paint.Style.FILL);
                    glow(c, p, w * 0.5f, h, w * 0.9f, 0x99FF7A2E);
                    break;
                case 6: // Lanterns: soft coloured lights on plum.
                    sky(c, p, w, h, new int[]{0xFF4A1238, 0xFF7A1F4A, 0xFF3A0E2E},
                            new float[]{0f, 0.5f, 1f});
                    int[] lights = {0xFF6A8A, 0xFFC04D, 0xFF8A3C, 0xFFE2A0, 0x8AE06A, 0xFF4A6A};
                    // Few, wide and faint, so they read as light and not as things to hit.
                    for (int i = 0; i < 12; i++) {
                        float rad = w * (0.22f + 0.22f * r.nextFloat());
                        int a = 40 + r.nextInt(40);
                        glow(c, p, r.nextFloat() * w, r.nextFloat() * h, rad,
                                (a << 24) | lights[r.nextInt(lights.length)]);
                    }
                    break;
                case 8: // Night ridge: dark plum hills under a dim moon glow.
                    sky(c, p, w, h, new int[]{0xFF120812, 0xFF1E0E1E, 0xFF2A1420},
                            new float[]{0f, 0.6f, 1f});
                    glow(c, p, w * 0.72f, h * 0.2f, w * 0.5f, 0x44FFD9A0);
                    ridge(c, p, r, w, h, h * 0.7f, h * 0.04f, 0xFF24101E, false);
                    ridge(c, p, r, w, h, h * 0.82f, h * 0.035f, 0xFF190A16, false);
                    ridge(c, p, r, w, h, h * 0.92f, h * 0.03f, 0xFF0E060C, false);
                    break;
                case 9: // Cave: near-black rock with faint amber light from above.
                    sky(c, p, w, h, new int[]{0xFF1A120C, 0xFF120C08, 0xFF0A0705},
                            new float[]{0f, 0.5f, 1f});
                    for (int i = 0; i < 3; i++) {
                        Path ray = new Path();
                        float x = w * (0.15f + 0.3f * i + 0.1f * r.nextFloat());
                        ray.moveTo(x, 0);
                        ray.lineTo(x + w * 0.1f, 0);
                        ray.lineTo(x + w * 0.34f, h);
                        ray.lineTo(x + w * 0.1f, h);
                        ray.close();
                        p.setColor(0x16FFC870);
                        c.drawPath(ray, p);
                    }
                    ridge(c, p, r, w, h, h * 0.9f, h * 0.04f, 0xFF070504, false);
                    break;
                case 10: // Coals: charcoal with a low red glow along the floor.
                    sky(c, p, w, h, new int[]{0xFF0E0C0C, 0xFF171010, 0xFF2A0E0A},
                            new float[]{0f, 0.65f, 1f});
                    glow(c, p, w * 0.5f, h * 1.05f, w * 1.1f, 0x77FF5A1F);
                    glow(c, p, w * 0.2f, h * 1.0f, w * 0.5f, 0x33FFA03A);
                    break;
                case 11: // Night woods: dark trunks against a deep green dusk.
                    sky(c, p, w, h, new int[]{0xFF0C1A12, 0xFF10261A, 0xFF08120C},
                            new float[]{0f, 0.5f, 1f});
                    glow(c, p, w * 0.5f, h * 0.45f, w * 0.8f, 0x2288C96A);
                    for (int i = 0; i < 7; i++) {
                        float x = w * (i + r.nextFloat() * 0.6f) / 7f;
                        float tw = w * (0.03f + 0.04f * r.nextFloat());
                        p.setColor(i % 2 == 0 ? 0xFF07100A : 0xFF0A170F);
                        c.drawRect(x, 0, x + tw, h, p);
                    }
                    break;
                default: // A striped sun over a glowing floor.
                    sky(c, p, w, h, new int[]{0xFF4A0E4A, 0xFFB5235A, 0xFFFF6A3A, 0xFF2A0A24},
                            new float[]{0f, 0.38f, 0.62f, 0.64f});
                    float sy = h * 0.62f, sr = w * 0.32f;
                    p.setShader(new LinearGradient(0, sy - sr, 0, sy, 0xFFFFF08A, 0xFFFF4A6A,
                            Shader.TileMode.CLAMP));
                    c.save();
                    c.clipRect(0, 0, w, sy);
                    c.drawCircle(w * 0.5f, sy, sr, p);
                    c.restore();
                    p.setShader(null);
                    p.setColor(0xFFB5235A);
                    for (int i = 0; i < 5; i++) {
                        float y = sy - sr * (0.12f + 0.16f * i);
                        c.drawRect(w * 0.15f, y, w * 0.85f, y + sr * (0.07f - 0.01f * i), p);
                    }
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(w * 0.005f);
                    p.setColor(0xCCFF6AA0);
                    for (int i = 0; i <= 10; i++) {
                        float x = w * i / 10f;
                        c.drawLine(w * 0.5f + (x - w * 0.5f) * 0.25f, sy, (x - w * 0.5f) * 3 + w * 0.5f,
                                h, p);
                    }
                    for (int i = 1; i <= 7; i++) {
                        float y = sy + (h - sy) * (float) Math.pow(i / 7f, 1.8);
                        c.drawLine(0, y, w, y, p);
                    }
                    p.setStyle(Paint.Style.FILL);
                    break;
            }
            // A light veil, just enough for the pegs to read; each peg also has a dark rim.
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(theme >= 8 ? 0x14000000 : 0x52000000);
            c.drawRect(0, 0, w, h, p);
        }

        private final PegBits.Peg[] ramp = new PegBits.Peg[2];
        /** Game time waiting to be played out in whole steps. */
        private float owed;

        /**
         * Puts the two ramps where the bucket is now: each slopes down into the mouth, so a
         * ball that lands just wide rolls in. They're put away while the bonus slots are up.
         */
        private void placeRamps() {
            if (ramp[0] == null) return;
            float h = worldUnits(), bx = bucketX(), y = fever ? h + 1f : h - 0.082f;
            for (int i = 0; i < 2; i++) {
                float side = i == 0 ? -1 : 1;
                ramp[i].x = bx + side * (BUCKET_HALF + 0.004f);
                ramp[i].y = y;
                ramp[i].x2 = bx + side * (BUCKET_HALF + 0.062f);
                ramp[i].y2 = y - 0.034f;
            }
        }

        /**
         * Draws where a shot fired now would go, stepped exactly as the game steps it.
         * Precision Aim shows the first four bounces; the ordinary line stops just after
         * the first.
         */
        private void drawAim(Canvas cv, float w, boolean precise) {
            PegBits.Ball t = new PegBits.Ball();
            t.x = 0.5f + (float) Math.sin(angle) * 0.05f;
            t.y = CANNON_Y + (float) Math.cos(angle) * 0.05f;
            t.vx = (float) Math.sin(angle) * SPEED;
            t.vy = (float) Math.cos(angle) * SPEED;
            float clock = mapClock, phase = bucketPhase, end = worldUnits();
            traceClock = 0;
            traceLit.clear();
            final float phaseWas = bucketPhase;
            int bounces = 0, after = -1, most = precise ? 3500 : 1040;
            boolean touching = false;
            float lx = t.x, ly = t.y;
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (int i = 0; i < most; i++) {
                // The same order as a real step: clock on, things move, then the ball.
                clock += PegBits.STEP;
                phase += PegBits.STEP * 0.75f;
                bucketPhase = phase;
                traceClock += PegBits.STEP;
                PegBits.animate(pegs, clock);
                placeRamps();
                for (int k = 0; k < traceLit.size(); k++) {
                    PegBits.Peg lp = traceLit.get(k);
                    if (traceClock - lp.litAt > PegBits.LIT_SECONDS) lp.gone = true;
                }
                boolean hit = PegBits.step(t, pegs, PegBits.STEP, quiet);
                if (hit && !touching) {
                    bounces++;
                    if (precise) {
                        paint.setColor(0xFFFFFFFF);
                        paint.setStyle(Paint.Style.STROKE);
                        paint.setStrokeWidth(0.004f * w);
                        cv.drawCircle(t.x * w, t.y * w, 0.016f * w, paint);
                        paint.setStyle(Paint.Style.FILL);
                    }
                }
                touching = hit;
                if (hit && after < 0) after = 0;
                if (!precise && after >= 0 && ++after > 110) break;
                if (precise && bounces > 4) break;
                if (t.y > end) break;
                if (precise) {
                    // A solid line, a little fainter after each bounce.
                    if (i % 5 == 4) {
                        paint.setColor(0xFFFFFFFF);
                        paint.setAlpha(Math.max(110, 255 - bounces * 35));
                        paint.setStrokeWidth(0.006f * w);
                        cv.drawLine(lx * w, ly * w, t.x * w, t.y * w, paint);
                        lx = t.x;
                        ly = t.y;
                    }
                } else if (i % 12 == 0) {
                    paint.setColor(0xDDFFE9B0);
                    paint.setAlpha(after > 0 ? 110 : 220);
                    cv.drawCircle(t.x * w, t.y * w, (after > 0 ? 0.005f : 0.007f) * w, paint);
                }
            }
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setAlpha(255);
            // Put everything back exactly as it was.
            for (PegBits.Peg lp : traceLit) lp.gone = false;
            traceLit.clear();
            bucketPhase = phaseWas;
            PegBits.animate(pegs, mapClock);
            placeRamps();
            PegBits.rearm(pegs);
        }

        /** Listens to nothing: lets the aim line use bumpers the way a real shot would. */
        private final PegBits.Hits quiet = new PegBits.Hits() {
            @Override
            public void hit(PegBits.Peg p) {
                // Remember when the look-ahead lit it, so it can pop on time there too.
                if (!p.bumper && !traceLit.contains(p)) {
                    p.litAt = traceClock;
                    traceLit.add(p);
                }
            }
        };

        private float bucketX() {
            return 0.5f + 0.37f * (float) Math.sin(bucketPhase);
        }

        void turn(float by) {
            if (shooting) return;
            angle = Math.max(-1.35f, Math.min(1.35f, angle + by));
            invalidate();
        }

        // ---------- boards ----------

        void build(int lvl) {
            if (getWidth() <= 0) {
                // Not laid out yet; build once the size is known.
                pendingLevel = lvl;
                return;
            }
            pendingLevel = -1;
            flying.clear();
            shooting = false;
            fever = false;
            PegBits.build(lvl, lvl + mapShift, worldUnits(), rnd, pegs);
            // A small ramp either side of the bucket, riding along with it.
            for (int i = 0; i < 2; i++) {
                ramp[i] = new PegBits.Peg();
                ramp[i].brick = true;
                ramp[i].fixed = true;
                pegs.add(ramp[i]);
            }
            mapClock = 0;
            placeRamps();
            camY = 0;
            lookAt = 0;
            goldAtStart = Math.max(1, goldLeft());
            invalidate();
        }

        private void pickPurple() {
            PegBits.pickPurple(pegs, rnd);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldW, int oldH) {
            super.onSizeChanged(w, h, oldW, oldH);
            if (pendingLevel > 0 || pegs.isEmpty()) {
                build(pendingLevel > 0 ? pendingLevel : level);
                PegsActivity.this.paint();
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (shooting || getWidth() <= 0) return true;
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN || a == MotionEvent.ACTION_MOVE) {
                float x = e.getX() / getWidth() - 0.5f;
                float y = Math.max(0.03f, e.getY() / getWidth() + camY - CANNON_Y);
                angle = Math.max(-1.35f, Math.min(1.35f, (float) Math.atan2(x, y)));
                invalidate();
            }
            return true;
        }

        void shoot() {
            boolean free = armed && precision > 0;
            if (shooting || (balls <= 0 && !free) || getWidth() <= 0) return;
            PegBits.rearm(pegs);
            PegBits.Ball b = new PegBits.Ball();
            b.x = 0.5f + (float) Math.sin(angle) * 0.05f;
            b.y = CANNON_Y + (float) Math.cos(angle) * 0.05f;
            b.vx = (float) Math.sin(angle) * SPEED;
            b.vy = (float) Math.cos(angle) * SPEED;
            flying.clear();
            flying.add(b);
            shooting = true;
            lookAt = 0;
            returning = false;
            fever = false;
            caught = false;
            feverBonus = 0;
            // A Precision Aim shot is a free ball.
            if (free) {
                precision--;
                armed = false;
            } else {
                balls--;
            }
            shotHits = 0;
            shotPoints = 0;
            shotClock = 0;
            lastNewHit = 0;
            lastStep = SystemClock.uptimeMillis();
            shotStart = lastStep;
            owed = 0;
            Sfx.play(getContext(), Sfx.CHIPS);
            PegsActivity.this.paint();
            invalidate();
        }

        /** Moves one ball a small step; real = false when only tracing the aim line. */
        private boolean step(PegBits.Ball b, float dt, boolean real) {
            return PegBits.step(b, pegs, dt, real ? hitter : null);
        }

        private void hitPeg(PegBits.Peg p) {
            if (p.bumper) {
                // A bumper pays a little every time it fires, and stays on the board.
                int pts = 50 * multiplier();
                shotPoints += pts;
                p.pop = 0.25f;
                lastNewHit = shotClock;
                burst(p, pts);
                Sfx.play(getContext(), Sfx.CLACK);
                return;
            }
            int before = multiplier();
            p.hit = true;
            p.litAt = shotClock;
            litOrder.add(p);
            p.pop = 0.2f;
            lastNewHit = shotClock;
            shotHits++;
            int base = p.kind == 1 ? 100 : (p.kind == 3 ? 500 : 10);
            // A long run of pegs in one shot builds a combo on top of the multiplier.
            int gained = base * before * (1 + shotHits / 5);
            shotPoints += gained;
            burst(p, gained);
            Sfx.play(getContext(), Sfx.PEG);
            if (p.kind == 2) {
                // Green: a second ball bursts out of the peg.
                PegBits.Ball extra = new PegBits.Ball();
                extra.x = p.x;
                extra.y = p.y - PEG_R * 2.2f;
                extra.vx = (rnd.nextBoolean() ? 0.5f : -0.5f);
                extra.vy = -0.55f;
                flying.add(extra);
            }
            if (p.kind == 1) {
                boolean anyLeft = false;
                for (PegBits.Peg q : pegs) {
                    if (q.kind == 1 && !q.hit) anyLeft = true;
                }
                if (!anyLeft) fever = true;
            }
        }

        private void clearHit() {
            litOrder.clear();
            for (int i = pegs.size() - 1; i >= 0; i--) {
                if (pegs.get(i).hit && !pegs.get(i).fixed) {
                    pegs.get(i).gone = true;
                    if (ghosts.size() < 400) {
                        Ghost g = new Ghost();
                        g.peg = pegs.get(i);
                        g.life = 0.28f;
                        ghosts.add(g);
                    }
                    pegs.remove(i);
                }
            }
        }

        private void advance(float dt) {
            float h = worldUnits();
            for (PegBits.Peg p : pegs) {
                if (p.pop > 0) p.pop -= dt;
            }
            bucketPhase += dt * 0.75f;
            shotClock += dt;
            mapClock += dt;
            PegBits.animate(pegs, mapClock);
            placeRamps();
            expireLit();
            // A ball that rolls or rocks about without lighting anything new for a while
            // (say in the bottom of a bowl) pops what it lit, so it can drop on through.
            if (shotClock - lastNewHit > PegBits.NOTHING_NEW_SECONDS) {
                clearHit();
                lastNewHit = shotClock;
            }
            for (int i = flying.size() - 1; i >= 0; i--) {
                PegBits.Ball b = flying.get(i);
                step(b, dt, true);
                // A ball resting on pegs would never finish, so once it has crawled for
                // a while, pop the pegs it touched and let it fall.
                float speed = (float) Math.sqrt(b.vx * b.vx + b.vy * b.vy);
                b.slowFor = speed < 0.12f ? b.slowFor + dt : 0;
                if (b.slowFor > 1.1f) {
                    clearHit();
                    b.slowFor = 0;
                }
                if (fever) {
                    if (b.y > h - 0.06f) {
                        int slot = Math.max(0, Math.min(4, (int) (b.x * 5)));
                        feverBonus = Math.max(feverBonus, feverSlots[slot]);
                        flying.remove(i);
                    }
                } else if (b.y > h - 0.075f && b.vy > 0
                        && Math.abs(b.x - bucketX()) < BUCKET_HALF - BALL_R * 0.5f) {
                    caught = true;
                    flying.remove(i);
                } else if (b.y > h + BALL_R) {
                    flying.remove(i);
                }
            }
            if (SystemClock.uptimeMillis() - shotStart > 120000) flying.clear();
            if (flying.isEmpty()) {
                shooting = false;
                clearHit();
                pickPurple();
                if (caught) Sfx.play(getContext(), Sfx.WIN);
                shotDone(shotPoints, caught, feverBonus);
            }
        }

        @Override
        protected void onDraw(Canvas cv) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0) return;
            float hu = heightUnits();

            long now = SystemClock.uptimeMillis();
            if (shooting) {
                float dt = Math.min(0.05f, (now - lastStep) / 1000f);
                // The last gold peg plays out in slow motion.
                if (fever) dt *= 0.4f;
                lastStep = now;
                // Always the same small step, however long the frame took: that's what
                // lets the aim line predict a shot exactly.
                owed += dt;
                for (int i = 0; i < 40 && owed >= PegBits.STEP && shooting; i++) {
                    advance(PegBits.STEP);
                    owed -= PegBits.STEP;
                }
                if (owed > 0.05f) owed = 0;
            } else if (!(armed && precision > 0)) {
                bucketPhase += 0.012f;
                mapClock += 0.016f;
                PegBits.animate(pegs, mapClock);
                placeRamps();
            }
            // (With Precision Aim armed everything holds still, so the line stays true.)

            float frame = lastFrame == 0 ? 0 : Math.min(0.05f, (now - lastFrame) / 1000f);
            lastFrame = now;
            animate(frame);
            for (PegBits.Ball b : flying) {
                // Remember where each ball has been, newest first.
                System.arraycopy(b.trail, 0, b.trail, 2, b.trail.length - 2);
                b.trail[0] = b.x;
                b.trail[1] = b.y;
                b.trailN = Math.min(b.trail.length / 2, b.trailN + 1);
            }

            paint.setStyle(Paint.Style.FILL);
            makeBackdrop((int) w, (int) h);
            rect.set(0, 0, w, h);
            if (backdropShade != null) {
                paint.setShader(backdropShade);
                cv.drawRoundRect(rect, w * 0.03f, w * 0.03f, paint);
                paint.setShader(null);
            } else {
                paint.setColor(0x77000000);
                cv.drawRoundRect(rect, w * 0.03f, w * 0.03f, paint);
            }

            // The camera: follow the lowest ball during a shot, drift back to the cannon
            // afterwards, or sit where the Look button put it.
            float viewUnits = hu;
            float want;
            if (shooting && !flying.isEmpty()) {
                float low = 0;
                for (PegBits.Ball b : flying) low = Math.max(low, b.y);
                want = low - viewUnits * 0.45f;
                returning = true;
            } else {
                want = lookAt * maxCam() / 2f;
            }
            want = Math.max(0, Math.min(maxCam(), want));
            camY += (want - camY) * (shooting ? 0.14f : 0.1f);
            if (Math.abs(want - camY) < 0.002f) camY = want;
            float viewH = h;
            cv.save();
            cv.clipRect(0, 0, w, viewH);
            cv.translate(0, -camY * w);
            // From here on everything is drawn on the map, which is taller than the view.
            hu = worldUnits();
            h = hu * w;

            // The aim line: the path up to the first bounce and a little after.
            boolean precise = armed && precision > 0;
            if (!shooting && (balls > 0 || precise)) drawAim(cv, w, precise);

            makeShading(w);
            float seeTop = camY - 0.08f, seeBottom = camY + viewUnits + 0.08f;
            // Pegs that were just cleared shrink and fade.
            for (Ghost g : ghosts) {
                if (g.peg.brick) continue;
                float k = g.life / 0.28f;
                paint.setShader(null);
                paint.setColor(0xFFFFFFFF);
                paint.setAlpha((int) (200 * k));
                cv.drawCircle(g.peg.x * w, g.peg.y * w, PEG_R * w * (0.4f + 1.3f * (1 - k)), paint);
                paint.setAlpha(255);
            }
            for (PegBits.Peg p : pegs) {
                // Only the part of the map that's on screen is drawn.
                float py = p.brick ? Math.min(p.y, p.y2) : p.y;
                float py2 = p.brick ? Math.max(p.y, p.y2) : p.y;
                if (py2 < seeTop || py > seeBottom) continue;
                drawPiece(cv, p, w);
            }

            if (fever) {
                // Five bonus slots along the bottom for the final ball.
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(0.035f * w);
                paint.setFakeBoldText(true);
                for (int i = 0; i < 5; i++) {
                    paint.setColor(i == 2 ? Ui.ACCENT : (i % 2 == 1 ? 0xFFFF6B9D : 0xFFFF8A3A));
                    rect.set(i * w / 5f + 0.008f * w, h - 0.07f * w, (i + 1) * w / 5f - 0.008f * w,
                            h);
                    cv.drawRoundRect(rect, 0.015f * w, 0.015f * w, paint);
                    paint.setColor(0xFF10141F);
                    cv.drawText(feverSlots[i] / 1000 + "K", (i + 0.5f) * w / 5f,
                            h - 0.022f * w, paint);
                }
                paint.setFakeBoldText(false);
            } else {
                drawBucket(cv, bucketX() * w, h, w);
            }

            // The cannon.
            float cx = 0.5f * w;
            float cy = CANNON_Y * w;
            cv.save();
            cv.rotate((float) Math.toDegrees(-angle), cx, cy);
            paint.setColor(Ui.ACCENT_LO);
            rect.set(cx - 0.026f * w, cy, cx + 0.026f * w, cy + 0.075f * w);
            cv.drawRoundRect(rect, 0.012f * w, 0.012f * w, paint);
            cv.restore();
            paint.setColor(Ui.ACCENT);
            cv.drawCircle(cx, cy, 0.04f * w, paint);
            paint.setColor(0xFF10141F);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(0.04f * w);
            paint.setFakeBoldText(true);
            cv.drawText(String.valueOf(balls), cx, cy - (paint.ascent() + paint.descent()) / 2f,
                    paint);
            paint.setFakeBoldText(false);

            // Sparks thrown off the pegs.
            paint.setShader(null);
            // Shockwaves first, then the flecks as short bright streaks. Both add light.
            paint.setXfermode(addMode);
            paint.setStyle(Paint.Style.STROKE);
            for (Ring g : rings) {
                float k = 1 - g.life / g.span;
                paint.setColor(g.color);
                paint.setAlpha((int) (230 * (1 - k)));
                paint.setStrokeWidth(0.012f * w * (1 - k) + 0.002f * w);
                cv.drawCircle(g.x * w, g.y * w, (PEG_R + g.size * k) * w, paint);
            }
            paint.setStrokeCap(Paint.Cap.ROUND);
            for (Spark s : sparks) {
                paint.setColor(s.color);
                paint.setAlpha((int) (255 * Math.min(1, s.life / 0.3f)));
                paint.setStrokeWidth(0.006f * w);
                cv.drawLine(s.x * w, s.y * w, (s.x - s.vx * 0.035f) * w,
                        (s.y - s.vy * 0.035f) * w, paint);
            }
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStyle(Paint.Style.FILL);
            if (flash > 0) {
                paint.setColor(0xFFFF6A4A);
                paint.setAlpha((int) (40 * flash / 0.12f));
                cv.drawRect(0, camY * w, w, (camY + viewUnits) * w, paint);
            }
            paint.setXfermode(null);
            paint.setAlpha(255);
            for (PegBits.Ball b : flying) {
                // A warm streak behind the ball, thinner and fainter toward its tail.
                for (int i = b.trailN - 1; i >= 1; i--) {
                    float k = 1 - i / (float) b.trailN;
                    paint.setColor(ballTone);
                    paint.setAlpha((int) (170 * k));
                    cv.drawCircle(b.trail[i * 2] * w, b.trail[i * 2 + 1] * w,
                            BALL_R * w * (0.35f + 0.6f * k), paint);
                }
                paint.setAlpha(255);
                // A white halo so the eye finds the ball at once, a dark edge so it
                // stands off bright pegs, then the ball itself.
                paint.setXfermode(addMode);
                paint.setShader(glowShade);
                paint.setColorFilter(ballTint);
                paint.setAlpha(150);
                cv.save();
                cv.translate(b.x * w, b.y * w);
                cv.scale(BALL_R * w * 3.2f, BALL_R * w * 3.2f);
                cv.drawCircle(0, 0, 1f, paint);
                cv.restore();
                paint.setAlpha(255);
                paint.setColorFilter(null);
                paint.setShader(null);
                paint.setXfermode(null);
                paint.setColor(0xFF1A1208);
                cv.drawCircle(b.x * w, b.y * w, BALL_R * w * 1.22f, paint);
                cv.save();
                cv.translate(b.x * w, b.y * w);
                paint.setShader(ballShade);
                cv.drawCircle(0, 0, BALL_R * w * 1.05f, paint);
                paint.setShader(null);
                cv.restore();
            }
            // Points drifting up from the pegs that earned them.
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setFakeBoldText(true);
            for (Rise r : rises) {
                paint.setTextSize((r.text.length() > 4 ? 0.04f : 0.034f) * w);
                paint.setColor(0xFF000000);
                paint.setAlpha((int) (160 * Math.min(1, r.life / 0.4f)));
                cv.drawText(r.text, r.x * w + 0.003f * w, r.y * w + 0.003f * w, paint);
                paint.setColor(r.color);
                paint.setAlpha((int) (255 * Math.min(1, r.life / 0.4f)));
                cv.drawText(r.text, r.x * w, r.y * w, paint);
            }
            paint.setAlpha(255);
            paint.setFakeBoldText(false);
            cv.restore();
            // A thin warm frame round the board.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(0.004f * w);
            paint.setColor(0x66FFE9B0);
            rect.set(0.002f * w, 0.002f * w, w - 0.002f * w, viewH - 0.002f * w);
            cv.drawRoundRect(rect, w * 0.03f, w * 0.03f, paint);
            paint.setStyle(Paint.Style.FILL);
            // A slim marker down the right edge shows where the view is on the map.
            float track = viewH - 0.1f * w, frac = viewUnits / hu;
            paint.setColor(0x33FFFFFF);
            rect.set(w - 0.012f * w, 0.05f * w, w - 0.006f * w, 0.05f * w + track);
            cv.drawRoundRect(rect, 0.003f * w, 0.003f * w, paint);
            paint.setColor(0xCCFFE9B0);
            float at = 0.05f * w + track * (camY / hu);
            rect.set(w - 0.014f * w, at, w - 0.004f * w, at + track * frac);
            cv.drawRoundRect(rect, 0.005f * w, 0.005f * w, paint);
            postInvalidateOnAnimation();
        }

        /** Lighter or darker shade of a color: f above 1 lightens, below 1 darkens. */
        private int tint(int color, float f) {
            int r = (color >> 16) & 0xFF;
            int g = (color >> 8) & 0xFF;
            int b = color & 0xFF;
            if (f >= 1) {
                float k = f - 1;
                r += (int) ((255 - r) * k);
                g += (int) ((255 - g) * k);
                b += (int) ((255 - b) * k);
            } else {
                r = (int) (r * f);
                g = (int) (g * f);
                b = (int) (b * f);
            }
            return 0xFF000000 | (Math.min(255, r) << 16) | (Math.min(255, g) << 8)
                    | Math.min(255, b);
        }

        /**
         * Builds the shiny shading once per board size. Shaders are centered on 0, 0 and
         * each piece is drawn there after moving the canvas, so one shader serves them all.
         * Index 4 is the lit (hit) look.
         */
        private void makeShading(float w) {
            if (pegShade != null && shadeWidth == w) return;
            shadeWidth = w;
            int[] all = {colors[0], colors[1], colors[2], colors[3], 0xFFFFFFFF};
            pegShade = new Shader[all.length];
            brickShade = new Shader[all.length];
            float r = PEG_R * w;
            float t = BRICK_R * w;
            for (int i = 0; i < all.length; i++) {
                int c = all[i];
                // Light from the upper left: a bright spot, the color, a darker rim.
                pegShade[i] = new RadialGradient(-r * 0.35f, -r * 0.4f, r * 1.5f,
                        new int[]{tint(c, 1.75f), c, tint(c, 0.5f)},
                        new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP);
                // A brick is lit along its top edge and shadowed along its bottom.
                brickShade[i] = new LinearGradient(0, -t, 0, t,
                        new int[]{tint(c, 1.6f), c, tint(c, 0.85f), tint(c, 0.5f)},
                        new float[]{0f, 0.35f, 0.7f, 1f}, Shader.TileMode.CLAMP);
            }
            // A soft round glow, drawn scaled and tinted under anything that's lit.
            glowShade = new RadialGradient(0, 0, 1f, new int[]{0xFFFFFFFF, 0x99FFFFFF,
                    0x33FFFFFF, 0x00FFFFFF}, new float[]{0f, 0.25f, 0.6f, 1f},
                    Shader.TileMode.CLAMP);
            float bh = BUCKET_HALF * w;
            bucketShade = new LinearGradient(-bh, 0, bh, 0, new int[]{0xFF6B3A12, 0xFFD98B2B,
                    0xFFFFE08A, 0xFFE0952E, 0xFF7A4315}, new float[]{0f, 0.25f, 0.45f, 0.7f, 1f},
                    Shader.TileMode.CLAMP);
            float bmp = PegBits.BUMPER_R * w;
            bumperShade = new RadialGradient(-bmp * 0.3f, -bmp * 0.35f, bmp * 1.4f,
                    new int[]{0xFFFFF1C2, 0xFFFF9A3D, 0xFFB3401F}, new float[]{0f, 0.5f, 1f},
                    Shader.TileMode.CLAMP);
            steelShade = new LinearGradient(0, -t, 0, t, new int[]{0xFFF3E9DA, 0xFFB9AC9A,
                    0xFF6E6457}, new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP);
            ballColour(Prefs.getInt(getContext(), "pegBall", 0));
        }

        private int ballTone = 0xFFFFEFB0;
        private android.graphics.ColorFilter ballTint;

        /** Shades the ball in one of the BALL_COLORS. */
        void ballColour(int which) {
            int[] c = BALL_COLORS[Math.max(0, Math.min(BALL_COLORS.length - 1, which))];
            float br = BALL_R * Math.max(1, getWidth());
            ballShade = new RadialGradient(-br * 0.35f, -br * 0.4f, br * 1.5f,
                    new int[]{0xFFFFFFFF, c[0], c[1], c[2]},
                    new float[]{0f, 0.2f, 0.6f, 1f}, Shader.TileMode.CLAMP);
            ballTone = c[1];
            ballTint = new android.graphics.PorterDuffColorFilter(c[0],
                    android.graphics.PorterDuff.Mode.MULTIPLY);
            invalidate();
        }

        /** The free-ball bucket: brushed brass with a glowing mouth and a bright rim. */
        private void drawBucket(Canvas cv, float bx, float h, float w) {
            float half = BUCKET_HALF * w, top = h - 0.078f * w, lip = 0.016f * w;
            float beat = 0.5f + 0.5f * (float) Math.sin(SystemClock.uptimeMillis() / 300.0);
            // A warm light spilling up out of the mouth.
            paint.setXfermode(addMode);
            paint.setShader(glowShade);
            paint.setColorFilter(tints[5]);
            cv.save();
            cv.translate(bx, top);
            cv.scale(half * (1.25f + 0.15f * beat), 0.06f * w * (1f + 0.3f * beat));
            cv.drawCircle(0, 0, 1f, paint);
            cv.restore();
            paint.setColorFilter(null);
            paint.setShader(null);
            paint.setXfermode(null);
            // Shadow, then the body: wide at the mouth, rounded at the foot.
            path.reset();
            path.moveTo(bx - half, top);
            path.lineTo(bx + half, top);
            path.lineTo(bx + half * 0.78f, h - 0.012f * w);
            path.quadTo(bx + half * 0.76f, h, bx + half * 0.66f, h);
            path.lineTo(bx - half * 0.66f, h);
            path.quadTo(bx - half * 0.76f, h, bx - half * 0.78f, h - 0.012f * w);
            path.close();
            cv.save();
            cv.translate(0.005f * w, 0.004f * w);
            paint.setColor(0x66000000);
            cv.drawPath(path, paint);
            cv.restore();
            cv.save();
            cv.translate(bx, 0);
            path.offset(-bx, 0);
            paint.setShader(bucketShade);
            cv.drawPath(path, paint);
            // The lips: the bucket's own sides flaring up and out, in the same brass, each
            // running exactly where its ramp is.
            float wing = 0.062f * w, rise = 0.036f * w, thick = 0.02f * w;
            for (int side = -1; side <= 1; side += 2) {
                path.reset();
                path.moveTo(side * half * 0.9f, top + thick * 1.6f);
                path.lineTo(side * half * 0.98f, top - 0.006f * w);
                path.lineTo(side * (half + wing), top - rise - 0.006f * w);
                path.quadTo(side * (half + wing + 0.008f * w), top - rise + 0.002f * w,
                        side * (half + wing - 0.002f * w), top - rise + thick * 0.75f);
                path.lineTo(side * half * 1.0f, top + thick * 1.6f);
                path.close();
                cv.drawPath(path, paint);
            }
            paint.setShader(null);
            // A bright edge along the top of each lip, joined to the rim.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeWidth(0.007f * w);
            paint.setColor(0xFFFFF1C2);
            for (int side = -1; side <= 1; side += 2) {
                cv.drawLine(side * half * 0.99f, top - 0.004f * w, side * (half + wing),
                        top - rise - 0.004f * w, paint);
            }
            paint.setStrokeCap(Paint.Cap.BUTT);
            paint.setStyle(Paint.Style.FILL);
            // Two dark bands round the body, like hoops.
            paint.setColor(0x553A1D08);
            rect.set(-half * 0.93f, top + 0.028f * w, half * 0.93f, top + 0.036f * w);
            cv.drawRect(rect, paint);
            rect.set(-half * 0.84f, top + 0.052f * w, half * 0.84f, top + 0.058f * w);
            cv.drawRect(rect, paint);
            // The mouth: a dark opening with a glowing floor.
            paint.setColor(0xFF1C0E06);
            rect.set(-half * 0.94f, top - lip * 0.55f, half * 0.94f, top + lip * 0.9f);
            cv.drawOval(rect, paint);
            paint.setColor(0xFFFFB347);
            paint.setAlpha((int) (70 + 80 * beat));
            rect.set(-half * 0.7f, top - lip * 0.1f, half * 0.7f, top + lip * 0.75f);
            cv.drawOval(rect, paint);
            paint.setAlpha(255);
            // The rim: a bright ring round the mouth.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(0.007f * w);
            paint.setColor(0xFFFFF1C2);
            rect.set(-half, top - lip * 0.7f, half, top + lip);
            cv.drawOval(rect, paint);
            paint.setStyle(Paint.Style.FILL);
            // A glint that slides along the rim.
            float gx = half * 0.8f * (float) Math.sin(SystemClock.uptimeMillis() / 700.0);
            paint.setColor(0xFFFFFFFF);
            paint.setAlpha(200);
            cv.drawCircle(gx, top - lip * 0.55f, 0.006f * w, paint);
            paint.setAlpha(255);
            cv.restore();
        }

        /** A bumper: a domed post with a ring that flares when it fires. */
        private void drawBumper(Canvas cv, PegBits.Peg p, float w) {
            float x = p.x * w, y = p.y * w, r = PegBits.BUMPER_R * w;
            float fire = p.pop > 0 ? p.pop / 0.25f : 0;
            boolean live = p.kicks < PegBits.BUMPER_SHOTS;
            paint.setShader(null);
            if (fire > 0) {
                paint.setXfermode(addMode);
                paint.setShader(glowShade);
                paint.setColorFilter(tints[4]);
                cv.save();
                cv.translate(x, y);
                cv.scale(r * (2.2f + fire), r * (2.2f + fire));
                cv.drawCircle(0, 0, 1f, paint);
                cv.restore();
                paint.setColorFilter(null);
                paint.setShader(null);
                paint.setXfermode(null);
            }
            paint.setColor(0x66000000);
            cv.drawCircle(x + 0.005f * w, y + 0.006f * w, r * 1.08f, paint);
            // The outer ring, then the dome.
            paint.setColor(live ? 0xFFFFE9B0 : 0xFF8A7F70);
            cv.drawCircle(x, y, r * (1.08f + 0.12f * fire), paint);
            paint.setColor(0xFF3A1D12);
            cv.drawCircle(x, y, r * 0.9f, paint);
            cv.save();
            cv.translate(x, y);
            float sc = 1 + 0.15f * fire;
            cv.scale(sc, sc);
            paint.setShader(bumperShade);
            if (!live) paint.setAlpha(120);
            cv.drawCircle(0, 0, r * 0.78f, paint);
            paint.setAlpha(255);
            paint.setShader(null);
            cv.restore();
            // An arrow on the dome: this thing sends you up.
            paint.setColor(live ? 0xFFFFFFFF : 0x99FFFFFF);
            path.reset();
            path.moveTo(x, y - r * 0.42f);
            path.lineTo(x + r * 0.36f, y + r * 0.12f);
            path.lineTo(x - r * 0.36f, y + r * 0.12f);
            path.close();
            cv.drawPath(path, paint);
        }

        /** Draws one peg or brick with its shadow, shading and, when lit, a glow. */
        private void drawPiece(Canvas cv, PegBits.Peg p, float w) {
            int shade = p.hit ? 4 : p.kind;
            float sx = 0.004f * w;
            float sy = 0.005f * w;
            if (p.bumper) {
                drawBumper(cv, p, w);
                return;
            }
            // The bucket's ramps are drawn as part of the bucket, not as loose pieces.
            if (p == ramp[0] || p == ramp[1]) return;
            if (p.brick) {
                float x1 = p.x * w;
                float y1 = p.y * w;
                float len = (float) Math.hypot(p.x2 - p.x, p.y2 - p.y) * w;
                float t = BRICK_R * w;
                // Each end reaches a little past its point, so neighbours join up.
                float over = t * 0.45f;
                float deg = (float) Math.toDegrees(Math.atan2(p.y2 - p.y, p.x2 - p.x));
                if (p.hit) {
                    cv.save();
                    cv.translate(x1, y1);
                    cv.rotate(deg);
                    paint.setShader(null);
                    paint.setColor((colors[p.kind] & 0x00FFFFFF) | 0x66000000);
                    rect.set(-over - t * 0.8f, -t * 1.8f, len + over + t * 0.8f, t * 1.8f);
                    cv.drawRoundRect(rect, t * 1.8f, t * 1.8f, paint);
                    cv.restore();
                }
                // Shadow.
                cv.save();
                cv.translate(x1 + sx, y1 + sy);
                cv.rotate(deg);
                paint.setShader(null);
                paint.setColor(0x55000000);
                rect.set(-over, -t, len + over, t);
                cv.drawRoundRect(rect, t, t, paint);
                cv.restore();
                // The brick.
                cv.save();
                cv.translate(x1, y1);
                cv.rotate(deg);
                paint.setShader(p.fixed ? steelShade : brickShade[shade]);
                rect.set(-over, -t, len + over, t);
                cv.drawRoundRect(rect, t, t, paint);
                paint.setShader(null);
                cv.restore();
            } else {
                float x = p.x * w;
                float y = p.y * w;
                float r = PEG_R * w;
                // A peg swells for a moment when the ball hits it.
                float swell = p.pop > 0 ? 1 + 0.55f * (p.pop / 0.2f) : 1;
                if (p.pop <= 0 && !p.hit) {
                    // A ripple runs down the map every few seconds: each peg swells a
                    // touch as it passes, reds a little more.
                    float wave = (float) Math.sin(mapClock * 2.2f - p.y * 5f + p.x * 1.5f);
                    if (wave > 0.86f) {
                        swell = 1 + (p.kind == 1 ? 1.6f : 1f) * (wave - 0.86f);
                    }
                }
                paint.setShader(null);
                if (p.hit) {
                    // Lit: a soft coloured glow that breathes slowly and draws in as the
                    // peg's time runs out, with a thin ring closing on it like a fuse.
                    float left = shooting ? Math.max(0f, Math.min(1f,
                            1 - (shotClock - p.litAt) / PegBits.LIT_SECONDS)) : 1f;
                    float beat = 0.5f + 0.5f * (float) Math.sin(
                            SystemClock.uptimeMillis() / 420.0 + p.x * 9 + p.y * 5);
                    float gr = r * (2.0f + 1.3f * left + 0.25f * beat);
                    paint.setXfermode(addMode);
                    paint.setShader(glowShade);
                    paint.setColorFilter(tints[p.kind]);
                    paint.setAlpha((int) (150 + 80 * left + 25 * beat));
                    cv.save();
                    cv.translate(x, y);
                    cv.scale(gr, gr);
                    cv.drawCircle(0, 0, 1f, paint);
                    cv.restore();
                    paint.setColorFilter(null);
                    paint.setShader(null);
                    paint.setAlpha(255);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(r * 0.2f);
                    paint.setColor(colors[p.kind]);
                    paint.setAlpha((int) (200 * left + 40));
                    cv.drawCircle(x, y, r * (1.25f + 1.1f * left), paint);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setXfermode(null);
                    if (p.kind != 0) {
                        // Reds, greens and the pink keep their turning rays.
                        paint.setColor(0xFFFFFFFF);
                        paint.setAlpha((int) (90 + 90 * beat));
                        paint.setStrokeWidth(r * 0.22f);
                        float turn = SystemClock.uptimeMillis() / 600f + p.x * 12;
                        for (int k = 0; k < 2; k++) {
                            float ca = (float) Math.cos(turn + k * 1.5708f) * r * 2.2f;
                            float sa = (float) Math.sin(turn + k * 1.5708f) * r * 2.2f;
                            cv.drawLine(x - ca, y - sa, x + ca, y + sa, paint);
                        }
                    }
                    paint.setAlpha(255);
                } else if (p.mover) {
                    // A moving target wears a thin ring so it reads as different.
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(r * 0.22f);
                    paint.setColor(0xCCFFFFFF);
                    cv.drawCircle(x, y, r * 1.65f, paint);
                    paint.setStyle(Paint.Style.FILL);
                }
                if (!p.hit && (p.kind == 1 || p.kind == 3)) {
                    // The pegs that matter breathe a soft glow, each a little out of step.
                    float beat = 0.5f + 0.5f * (float) Math.sin(
                            SystemClock.uptimeMillis() / 420.0 + p.x * 9 + p.y * 7);
                    paint.setColor(colors[p.kind]);
                    paint.setAlpha((int) (40 + 70 * beat));
                    cv.drawCircle(x, y, r * (1.5f + 0.35f * beat), paint);
                    paint.setAlpha(255);
                }
                paint.setColor(0x55000000);
                cv.drawCircle(x + sx, y + sy, r, paint);
                // A dark rim keeps the peg sharp against a bright backdrop.
                paint.setColor(0xB0180A10);
                cv.drawCircle(x, y, r * 1.2f, paint);
                cv.save();
                cv.translate(x, y);
                if (swell != 1) cv.scale(swell, swell);
                paint.setShader(pegShade[shade]);
                cv.drawCircle(0, 0, r, paint);
                paint.setShader(null);
                cv.restore();
            }
        }
    }
}
