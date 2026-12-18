package app.easywake;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Peg Pop's pieces, boards and physics, kept apart from the screen so they can be tested
 * on their own. Distances are in board widths: the board is 1 wide and h tall.
 *
 * There are two kinds of piece: round pegs, and bricks. A brick is a short rounded bar;
 * bricks laid end to end along a curve make a smooth ramp that the ball rolls down.
 */
final class PegBits {
    /**
     * How big the pieces are against the board. Smaller pieces make a bigger map: at 0.8
     * about half as many pegs again fit across and down as at 1.
     */
    static final float SIZE = 0.8f;
    static final float PEG_R = 0.0165f * SIZE;
    /** Half the thickness of a brick. */
    static final float BRICK_R = 0.0155f * SIZE;
    static final float BALL_R = 0.0155f * SIZE;
    /** Pull on the ball, in board widths per second squared. Lower is floatier. */
    static final float GRAVITY = 1.0f;
    /** The one step size the game and the aim line both use, so the line can be exact. */
    static final float STEP = 0.002f;
    /** How much of its speed the ball keeps when it bounces off a peg, and off a brick. */
    static final float PEG_BOUNCE = 0.86f, BRICK_BOUNCE = 0.78f;
    /** The least speed a wall sends the ball back in with, and a peg sends it off with. */
    static final float WALL_KICK = 0.35f, PEG_KICK = 0.34f;
    /** Every square hit on a round peg also pops the ball up a touch: a weak bumper. */
    static final float PEG_LIFT = 0.03f;
    /** A ball meeting a rail of pegs with less than this share of its speed going into the
     * rail rolls along it instead of bouncing. */
    static final float ROLL_ANGLE = 0.45f;
    /** A bumper's size, how fast it fires the ball, and how often it will in one shot. */
    static final float BUMPER_R = 0.04f * SIZE, BUMPER_KICK = 0.95f;
    static final int BUMPER_SHOTS = 5;
    /** Length of one brick, end to end. */
    static final float BRICK_LEN = 0.062f * SIZE;
    /** Center-to-center spacing of packed pegs: leaves just room for the ball. */
    static final float SPACING = 2 * PEG_R + 2 * BALL_R * 1.16f;

    /** Center-to-center spacing of pegs in a tight chain: nearly touching, a wall of pegs. */
    static final float TIGHT = 2 * PEG_R + 0.0035f;

    static final String[] BOARD_NAMES = {"Twin Slides", "Bullseye", "The Valley", "Heart",
            "Rolling Hills", "Spiral", "Switchback", "Star", "Gem", "Flower Patch", "Halo",
            "Rainbow", "Ripples", "Smiley", "Funnel", "Diamonds", "Pinwheel", "Checkers",
            "Hourglass", "Crown", "Hexagons", "Triangles", "Boxes", "Octagon", "Shape Parade",
            "Crosses"};

    private PegBits() {
    }

    static final class Peg {
        float x, y;
        /** For a brick, the other end; x, y is the first end. */
        float x2, y2;
        boolean brick;
        /** 0 blue, 1 gold, 2 green, 3 purple. */
        int kind;
        /** Pegs in the same chain (above 0) may sit nearly touching each other. */
        int chain;
        /** Seconds left of the little swell a peg does when it's hit (drawing only). */
        float pop;
        /** A stud on a wall. */
        boolean wall;
        boolean hit;
        /** The shot's clock when it was lit. */
        float litAt;
        /** Part of the table: a wall kicker. Never lights, scores or pops. */
        boolean fixed;
        /** Taken off the board (so a rail to it no longer exists). */
        boolean gone;
        /** The next peg along the same tight chain, close enough that the two make one
         * smooth rail the ball can roll along instead of rattling over two bumps. */
        Peg rail;
        /** True when another peg's rail ends here (its own circle is covered by that rail). */
        Peg railFrom;
        /** A moving target: slides side to side around homeX by reach, at this speed. */
        float homeX, reach, speed, phase;
        boolean mover;
        /** A peg on a turning ring: circles (ox, oy) at orad, from oang, at ospeed rad/s. */
        float ox, oy, orad, oang, ospeed;
        /** A bumper: a big round post that fires the ball up and away. Part of the table. */
        boolean bumper;
        /** How many times it has fired this shot (it goes soft after BUMPER_SHOTS). */
        int kicks;
    }

    static final class Ball {
        float x, y, vx, vy;
        float slowFor;
        /** How hard the last contact was (speed into the surface), for the effects. */
        float impact;
        /** Bumper kicks in a row with no peg or wall between. After two the next bumper
         * goes soft, so a pair of bumpers can't bat the ball back and forth. */
        int bumperRun;
        /** Where the ball has just been (x, y pairs, newest first), for the streak behind it. */
        final float[] trail = new float[28];
        int trailN;
    }

    /** A ball that touches nothing new for this long pops what it lit and drops on. */
    static final float NOTHING_NEW_SECONDS = 2.5f;
    /** A lit peg glows this long, then pops off the board even while the ball is in play. */
    static final float LIT_SECONDS = 1.6f;
    /** The hardest a bumper will fire the ball. */
    static final float BUMPER_TOP = 1.9f;

    interface Hits {
        void hit(Peg p);
    }

    // ---------- physics ----------

    /**
     * Moves a ball one small step: gravity, walls, then pegs and bricks.
     *
     * @param hits told about each piece touched, or null when only tracing the aim line
     * @return true if the ball touched anything on this step
     */
    static boolean step(Ball b, List<Peg> pegs, float dt, Hits hits) {
        boolean touched = false;
        b.vy += GRAVITY * dt;
        b.x += b.vx * dt;
        b.y += b.vy * dt;
        // The walls are bumpers: they always send the ball back toward the middle with
        // some pace, so it can't just slide down a side.
        if (b.x < BALL_R) {
            b.x = BALL_R;
            b.vx = Math.max(Math.abs(b.vx) * 0.9f, WALL_KICK);
            b.bumperRun = 0;
            touched = true;
        } else if (b.x > 1 - BALL_R) {
            b.x = 1 - BALL_R;
            b.vx = -Math.max(Math.abs(b.vx) * 0.9f, WALL_KICK);
            b.bumperRun = 0;
            touched = true;
        }
        if (b.y < BALL_R) {
            b.y = BALL_R;
            b.vy = Math.abs(b.vy) * 0.85f;
            touched = true;
        }
        for (int i = 0; i < pegs.size(); i++) {
            Peg p = pegs.get(i);
            if (p.gone) continue;
            float cx, cy, reach;
            Peg lit = p;
            boolean onRail = false;
            if (!p.brick && p.rail != null && !p.rail.gone) {
                // Two pegs of a tight chain: one smooth rail between their centres.
                Peg q = p.rail;
                float m = BALL_R + PEG_R;
                if (b.x < Math.min(p.x, q.x) - m || b.x > Math.max(p.x, q.x) + m
                        || b.y < Math.min(p.y, q.y) - m || b.y > Math.max(p.y, q.y) + m) {
                    continue;
                }
                float sx = q.x - p.x;
                float sy = q.y - p.y;
                float t = ((b.x - p.x) * sx + (b.y - p.y) * sy) / (sx * sx + sy * sy);
                t = Math.max(0, Math.min(1, t));
                cx = p.x + sx * t;
                cy = p.y + sy * t;
                reach = m;
                if (t > 0.5f) lit = q;
                onRail = true;
            } else if (!p.brick && p.railFrom != null && !p.railFrom.gone) {
                // Its circle is the end of the rail that comes into it: already handled.
                continue;
            } else if (p.brick) {
                // Quick skip when the ball is nowhere near this brick.
                float m = BALL_R + BRICK_R;
                if (b.x < Math.min(p.x, p.x2) - m || b.x > Math.max(p.x, p.x2) + m
                        || b.y < Math.min(p.y, p.y2) - m || b.y > Math.max(p.y, p.y2) + m) {
                    continue;
                }
                // The nearest point on the brick's middle line.
                float sx = p.x2 - p.x;
                float sy = p.y2 - p.y;
                float t = ((b.x - p.x) * sx + (b.y - p.y) * sy) / (sx * sx + sy * sy);
                t = Math.max(0, Math.min(1, t));
                cx = p.x + sx * t;
                cy = p.y + sy * t;
                reach = m;
            } else {
                cx = p.x;
                cy = p.y;
                reach = BALL_R + (p.bumper ? BUMPER_R : PEG_R);
            }
            float dx = b.x - cx;
            float dy = b.y - cy;
            float d2 = dx * dx + dy * dy;
            if (d2 >= reach * reach || d2 == 0) continue;
            float d = (float) Math.sqrt(d2);
            float nx = dx / d;
            float ny = dy / d;
            // Push the ball back out to the surface.
            b.x = cx + nx * reach;
            b.y = cy + ny * reach;
            float along = b.vx * nx + b.vy * ny;
            boolean fired = false;
            if (along < 0) b.impact = -along;
            if (along < 0 && p.bumper && p.kicks < BUMPER_SHOTS && b.bumperRun < 2) {
                // A live bumper fires the ball up and away, leaning toward the middle of
                // the board. Hit from underneath it just knocks the ball back down.
                float ax = nx * 0.7f, ay = ny - 1f;
                if (ny > 0.6f) {
                    ax = nx;
                    ay = ny;
                } else if (Math.abs(ax) < 0.3f) {
                    ax = p.x < 0.47f ? 0.3f : p.x > 0.53f ? -0.3f : (b.vx >= 0 ? 0.3f : -0.3f);
                }
                float al = (float) Math.sqrt(ax * ax + ay * ay);
                // The harder the ball comes in, the harder it's fired back out.
                float in = (float) Math.sqrt(b.vx * b.vx + b.vy * b.vy);
                float kick = Math.min(BUMPER_TOP, Math.max(BUMPER_KICK, in * 0.95f));
                b.vx = ax / al * kick;
                b.vy = ay / al * kick;
                b.bumperRun++;
                // The aim line looks ahead without using the bumper up.
                if (hits != null) {
                    p.kicks++;
                    fired = true;
                }
            } else if (along < 0) {
                // Bricks are softer than pegs. A gentle touch doesn't bounce at all, so
                // the ball stays on a ramp and rolls along it.
                float bounce = p.brick ? BRICK_BOUNCE : PEG_BOUNCE;
                // A flat peg bounces the ball nearly as hard as a round one. Only a ball
                // that is all but resting on it goes dead, so it can settle and roll off.
                if (p.brick && -along < 0.07f) bounce = 0;
                float speed = (float) Math.sqrt(b.vx * b.vx + b.vy * b.vy);
                // A ball that meets a rail at a shallow angle hugs it and rolls, which is
                // what carries it round the inside of a curve. A square hit still bounces.
                boolean glance = onRail && (-along < ROLL_ANGLE * speed || -along < 0.1f);
                if (glance) bounce = 0.05f;
                // A ball that comes in fast gets a springier bounce: a hard hit should
                // look like one.
                else if (bounce > 0 && -along > 0.7f) {
                    bounce += 0.12f * Math.min(1f, (-along - 0.7f) / 0.8f);
                }
                if (!p.bumper) b.bumperRun = 0;
                b.vx -= (1 + bounce) * along * nx;
                b.vy -= (1 + bounce) * along * ny;
                if (!p.brick && !glance && -along > 0.1f) {
                    // Pegs are lively: a square hit never leaves the ball dawdling.
                    float after = (float) Math.sqrt(b.vx * b.vx + b.vy * b.vy);
                    if (after > 0 && after < PEG_KICK) {
                        b.vx *= PEG_KICK / after;
                        b.vy *= PEG_KICK / after;
                    }
                    if (!onRail) b.vy -= PEG_LIFT;
                }
                if (p.brick) {
                    // Friction along the ramp, more while rolling than when bouncing, so
                    // a ball rocking in a dip settles down instead of swinging for ages.
                    float f = bounce == 0 ? 0.9965f : 0.9985f;
                    b.vx *= f;
                    b.vy *= f;
                }
            }
            touched = true;
            if (hits != null && (fired || (!lit.hit && !lit.fixed))) hits.hit(lit);
        }
        return touched;
    }

    /** Takes the lit pieces off the board. */
    static void clear(List<Peg> pegs) {
        for (int i = pegs.size() - 1; i >= 0; i--) {
            if (pegs.get(i).hit && !pegs.get(i).fixed) {
                pegs.get(i).gone = true;
                pegs.remove(i);
            }
        }
    }

    /**
     * Pops the pegs that have glowed long enough. now is the shot's clock; each peg's litAt
     * is when it was lit. Anything popped is added to popped, if given.
     */
    static void expire(List<Peg> pegs, float now, List<Peg> popped) {
        for (int i = pegs.size() - 1; i >= 0; i--) {
            Peg p = pegs.get(i);
            if (p.hit && !p.fixed && now - p.litAt > LIT_SECONDS) {
                p.gone = true;
                pegs.remove(i);
                if (popped != null) popped.add(p);
            }
        }
    }

    /** Makes every bumper live again, for a new shot. */
    static void rearm(List<Peg> pegs) {
        for (int i = 0; i < pegs.size(); i++) pegs.get(i).kicks = 0;
    }

    /** Moves the moving targets to where they are t seconds into the map. */
    static void animate(List<Peg> pegs, float t) {
        for (int i = 0; i < pegs.size(); i++) {
            Peg p = pegs.get(i);
            if (p.reach > 0) {
                p.x = p.homeX + p.reach * (float) Math.sin(p.phase + p.speed * t);
            } else if (p.orad > 0) {
                double a = p.oang + p.ospeed * t;
                p.x = p.ox + p.orad * (float) Math.cos(a);
                p.y = p.oy + p.orad * (float) Math.sin(a);
            }
        }
    }

    /**
     * Joins neighbours in a tight chain into rails. Each peg gets at most one rail out and
     * one in, so a line or ring of pegs becomes one smooth run.
     */
    static void rails(List<Peg> pegs) {
        float near = TIGHT * 1.12f;
        for (int i = 0; i < pegs.size(); i++) {
            Peg p = pegs.get(i);
            if (p.brick || p.chain <= 0 || p.reach > 0) continue;
            // (Pegs on a turning ring keep their spacing, so they can be railed too.)
            Peg best = null;
            float bestD = near;
            for (int j = 0; j < pegs.size(); j++) {
                Peg q = pegs.get(j);
                if (q == p || q.brick || q.chain != p.chain || q.railFrom != null
                        || q.rail == p || q.reach > 0) {
                    continue;
                }
                float d = (float) Math.hypot(q.x - p.x, q.y - p.y);
                if (d < bestD) {
                    bestD = d;
                    best = q;
                }
            }
            if (best != null) {
                p.rail = best;
                best.railFrom = p;
            }
        }
    }

    // ---------- boards ----------

    /** Builds a board into out (cleared first). h is the board's height in widths. */
    /** Maps drawn as one design from the top of a tall map to the bottom. */
    static final String[] MEGA_NAMES = {"Marble Run", "The Snake", "Half Pipes",
            "Double Helix", "Ski Jumps", "The Cascade", "Pinball Alley", "Pillars",
            "Loop the Loop", "Chain of Rings", "Lightning", "Fish Scales", "The Garden",
            "Honeycomb", "The Staircase"};

    /** True for the levels that get a whole-map design: every third one. */
    private static boolean mega(int lvl) {
        return lvl % 3 == 0;
    }

    /** Which three patterns a zoned level stacks, top to bottom. */
    private static int[] zones(int lvl) {
        int n = BOARD_NAMES.length;
        // Count only the zoned levels, so the whole-map ones don't skip patterns.
        int k = lvl - 1 - lvl / 3;
        return new int[]{k % n, (k + 7) % n, (k + 13) % n};
    }

    /**
     * Builds a level into out (cleared first). h is the map's height in board widths. A
     * tall map is either one design drawn top to bottom, or three patterns stacked in zones
     * that are each about as tall as the board is wide, so every shape fills its zone. Both
     * kinds get studs down the walls.
     */
    static void build(int lvl, float h, Random rnd, List<Peg> out) {
        build(lvl, lvl, h, rnd, out);
    }

    /** Circles kept clear for turning rings while a map is being laid out: {cx, cy, r}. */
    private static final List<float[]> SPINS = new ArrayList<>();

    /**
     * map picks the layout, lvl how hard it is (how many reds), so a game can start on any
     * map and still begin easy.
     */
    static void build(int lvl, int map, float h, Random rnd, List<Peg> out) {
        int hard = lvl;
        lvl = map;
        SPINS.clear();
        out.clear();
        float top = 0.24f, bottom = h - 0.2f;
        // The kickers go on the walls first, so every pattern is laid out round them.
        Builder walls = new Builder(out, top, bottom, 9000);
        walls.kickers();
        if (h < 2.2f) {
            pattern((lvl - 1) % BOARD_NAMES.length, new Builder(out, top, bottom, 0));
        } else if (mega(lvl)) {
            megaPattern((lvl / 3 - 1) % MEGA_NAMES.length, new Builder(out, top, bottom, 0));
        } else {
            int[] z = zones(lvl);
            // The lanes between the zones are wide enough for a row of moving targets
            // with room for the ball above and below it.
            float gap = 0.11f, each = (bottom - top - 2 * gap) / 3f;
            for (int i = 0; i < 3; i++) {
                float t = top + i * (each + gap);
                pattern(z[i], new Builder(out, t, t + each, 1000 * i));
                if (i < 2) slider(out, t + each + gap / 2, i == 0 ? 1 : -1, lvl);
            }
        }
        walls.studs();
        rails(out);
        colour(hard, rnd, out);
    }

    /**
     * A short row of moving targets sliding side to side along the lane at y. Nothing else
     * is in the lane, so they can't pinch the ball against another peg.
     */
    private static void slider(List<Peg> out, float y, int dir, int lvl) {
        int n = 4;
        float gap = 2 * PEG_R + 2 * BALL_R * 1.25f;
        float width = (n - 1) * gap, reach = 0.5f - 0.1f - width / 2;
        for (int i = 0; i < n; i++) {
            Peg p = new Peg();
            p.homeX = 0.5f - width / 2 + i * gap;
            p.x = p.homeX;
            p.y = y;
            p.reach = reach;
            p.speed = dir * (0.55f + 0.05f * (lvl % 4));
            p.phase = dir > 0 ? 0 : 3.14159f;
            p.mover = true;
            out.add(p);
        }
    }

    /** What a level is called, for the line above the board. */
    static String title(int lvl, float h) {
        if (h < 2.2f) return BOARD_NAMES[(lvl - 1) % BOARD_NAMES.length];
        if (mega(lvl)) return MEGA_NAMES[(lvl / 3 - 1) % MEGA_NAMES.length];
        int[] z = zones(lvl);
        return BOARD_NAMES[z[0]] + ", " + BOARD_NAMES[z[1]] + ", " + BOARD_NAMES[z[2]];
    }

    private static void megaPattern(int which, Builder bd) {
        switch (which) {
            case 0:
                bd.marbleRun();
                break;
            case 1:
                bd.snake();
                break;
            case 2:
                bd.halfPipes();
                break;
            case 3:
                bd.helix();
                break;
            case 4:
                bd.skiJumps();
                break;
            case 5:
                bd.cascade();
                break;
            case 6:
                bd.pinballAlley();
                break;
            case 7:
                bd.pillars();
                break;
            case 8:
                bd.loops();
                break;
            case 9:
                bd.ringChain();
                break;
            case 10:
                bd.lightning();
                break;
            case 11:
                bd.scales();
                break;
            case 12:
                bd.garden();
                break;
            case 13:
                bd.honeycomb();
                break;
            default:
                bd.stairs();
                break;
        }
    }

    private static void pattern(int which, Builder bd) {
        switch (which) {
            case 0:
                bd.twinSlides();
                break;
            case 1:
                bd.bullseye();
                break;
            case 2:
                bd.valley();
                break;
            case 3:
                bd.heart();
                break;
            case 4:
                bd.hills();
                break;
            case 5:
                bd.spiral();
                break;
            case 6:
                bd.switchback();
                break;
            case 7:
                bd.star();
                break;
            case 8:
                bd.gem();
                break;
            case 9:
                bd.flowers();
                break;
            case 10:
                bd.halo();
                break;
            case 11:
                bd.rainbow();
                break;
            case 12:
                bd.ripples();
                break;
            case 13:
                bd.smiley();
                break;
            case 14:
                bd.funnel();
                break;
            case 15:
                bd.diamonds();
                break;
            case 16:
                bd.pinwheel();
                break;
            case 17:
                bd.checkers();
                break;
            case 18:
                bd.hourglass();
                break;
            case 19:
                bd.crown();
                break;
            case 20:
                bd.hexagons();
                break;
            case 21:
                bd.triangles();
                break;
            case 22:
                bd.boxes();
                break;
            case 23:
                bd.octagon();
                break;
            case 24:
                bd.parade();
                break;
            default:
                bd.crosses();
                break;
        }
    }

    /** Colors: some to clear, a few green, and one bonus that moves every shot. */
    private static void colour(int lvl, Random rnd, List<Peg> out) {
        List<Peg> pool = new ArrayList<>();
        // Kickers are part of the table and take no colour.
        for (Peg p : out) if (!p.fixed) pool.add(p);
        java.util.Collections.shuffle(pool, rnd);
        // Each row of moving targets carries one red: the moving target proper.
        Peg lastMover = null;
        for (int i = 0; i < pool.size(); i++) {
            Peg p = pool.get(i);
            if (p.mover && (lastMover == null || lastMover.y != p.y)) {
                lastMover = p;
                pool.remove(i);
                pool.add(0, p);
            }
        }
        // Bigger maps carry more pegs to clear and more second-ball pegs.
        // A map is played with three balls, so there are only a few pegs to clear and they
        // have to be hunted; more of them as the levels go up.
        boolean big = out.size() > 330;
        // Twice what there used to be: the game is about score, and clearing every red
        // with three balls is meant to be rare.
        int gold = Math.min(pool.size() - 6, Math.min(24, 12 + 2 * (lvl / 3)));
        int wantGreen = big ? 5 : 2;
        for (int i = 0; i < gold; i++) pool.get(i).kind = 1;
        int greens = 0;
        for (int i = gold; i < pool.size() && greens < wantGreen; i++) {
            // Green pegs launch a second ball, so keep them round.
            if (!pool.get(i).brick) {
                pool.get(i).kind = 2;
                greens++;
            }
        }
        pickPurple(out, rnd);
    }

    /** Moves the purple bonus to a different blue piece. */
    static void pickPurple(List<Peg> pegs, Random rnd) {
        List<Peg> blue = new ArrayList<>();
        for (Peg p : pegs) {
            if (p.kind == 3) p.kind = 0;
            if (p.kind == 0 && !p.fixed) blue.add(p);
        }
        if (!blue.isEmpty()) blue.get(rnd.nextInt(blue.size())).kind = 3;
    }

    /** A curve on the board, t from 0 to 1. */
    private interface Curve {
        float x(float t);

        float y(float t);
    }

    /** Lays out bricks and pegs, keeping a clear gap between everything. */
    private static final class Builder {
        final List<Peg> out;
        final float h;
        final float top;
        final float bottom;
        final float span;
        final float mid;

        /** Builds into the band of the board from top down to bottom. */
        Builder(List<Peg> out, float top, float bottom, int firstChain) {
            this.out = out;
            this.h = bottom + 0.2f;
            this.top = top;
            this.bottom = bottom;
            span = bottom - top;
            mid = (top + bottom) / 2f;
            chains = firstChain;
        }

        /** Distance from (x, y) to the nearest edge of a piece. */
        private float clearance(Peg p, float x, float y) {
            if (!p.brick) {
                return (float) Math.hypot(x - p.x, y - p.y) - (p.bumper ? BUMPER_R : PEG_R);
            }
            float sx = p.x2 - p.x;
            float sy = p.y2 - p.y;
            float t = ((x - p.x) * sx + (y - p.y) * sy) / (sx * sx + sy * sy);
            t = Math.max(0, Math.min(1, t));
            return (float) Math.hypot(x - (p.x + sx * t), y - (p.y + sy * t)) - BRICK_R;
        }

        /** Adds a round peg unless it would crowd something already there. */
        void peg(float x, float y) {
            peg(x, y, 0);
        }

        /**
         * Adds a round peg. Pegs of the same chain (above 0) may sit nearly touching, which
         * is what lets shapes be drawn in pegs; against everything else there is either a
         * clear gap the ball fits through, or no peg.
         */
        /** Radians a second the next arcs turn at (0: they stay put). */
        float spin;

        /** True if (x, y) is on the track of a turning ring, give or take reach. */
        boolean onTrack(float x, float y, float reach) {
            for (float[] c : SPINS) {
                if (Math.abs((float) Math.hypot(x - c[0], y - c[1]) - c[2]) < reach) return true;
            }
            return false;
        }

        boolean peg(float x, float y, int chain) {
            if (x < 0.05f || x > 0.95f || y < top - 0.02f || y > bottom + 0.02f) return false;
            // Nothing that stands still may sit where a turning ring will sweep.
            if (spin == 0 && onTrack(x, y, 2 * PEG_R + BALL_R * 2 * 1.1f)) return false;
            for (Peg p : out) {
                float room = clearance(p, x, y) - PEG_R;
                float need = p.brick ? BALL_R * 2.3f : BALL_R * 2 * 1.1f;
                if (chain > 0 && p.chain == chain) need = 0.002f;
                if (room < need) return false;
            }
            Peg p = new Peg();
            p.x = x;
            p.y = y;
            p.chain = chain;
            out.add(p);
            return true;
        }

        private int chains;

        /** Starts a new chain and returns its number. */
        int newChain() {
            return ++chains;
        }

        /**
         * Strings pegs along a curve, gap apart center to center (TIGHT for a solid line of
         * pegs). All of them belong to the chain given.
         */
        void string(Curve c, float from, float to, float gap, int chain) {
            int steps = 800;
            float px = c.x(from), py = c.y(from), run = gap;
            for (int i = 0; i <= steps; i++) {
                float t = from + (to - from) * i / steps;
                float x = c.x(t), y = c.y(t);
                run += (float) Math.hypot(x - px, y - py);
                px = x;
                py = y;
                if (run >= gap) {
                    if (peg(x, y, chain)) run = 0;
                }
            }
        }

        /** Part of a circle (angles in degrees, 0 pointing right, 90 down), in tight pegs. */
        void arc(final float cx, final float cy, final float r, float a0, float a1, int chain) {
            int first = out.size();
            if (spin != 0) {
                // Only turn a ring whose whole circle is clear of everything already down
                // (kickers included) and of the walls.
                boolean clear = cx - r > 0.1f && cx + r < 0.9f && cy - r > top - 0.02f
                        && cy + r < bottom + 0.02f;
                for (int i = 0; clear && i < 72; i++) {
                    double a = i * Math.PI / 36;
                    float x = cx + r * (float) Math.cos(a), y = cy + r * (float) Math.sin(a);
                    for (Peg p : out) {
                        boolean own = !p.brick && p.orad > 0 && p.ox == cx && p.oy == cy
                                && p.orad == r;
                        if (!own && clearance(p, x, y) - PEG_R < BALL_R * 2 * 1.1f) {
                            clear = false;
                            break;
                        }
                    }
                }
                // And of every other turning ring's track, wherever both happen to be.
                boolean mine = false;
                for (float[] c : SPINS) {
                    float d = (float) Math.hypot(c[0] - cx, c[1] - cy);
                    if (d == 0 && c[2] == r) {
                        mine = true;
                        continue;
                    }
                    float apart = d >= c[2] + r ? d - c[2] - r
                            : d <= Math.abs(c[2] - r) ? Math.abs(c[2] - r) - d : 0;
                    if (apart < 2 * PEG_R + BALL_R * 2 * 1.1f) clear = false;
                }
                if (!clear) {
                    float keep = spin;
                    spin = 0;
                    arc(cx, cy, r, a0, a1, chain);
                    spin = keep;
                    return;
                }
                if (!mine) SPINS.add(new float[]{cx, cy, r});
            }
            arcPegs(cx, cy, r, a0, a1, chain);
            if (spin != 0) {
                for (int i = first; i < out.size(); i++) {
                    Peg p = out.get(i);
                    p.ox = cx;
                    p.oy = cy;
                    p.orad = r;
                    p.oang = (float) Math.atan2(p.y - cy, p.x - cx);
                    p.ospeed = spin;
                }
            }
        }

        private void arcPegs(final float cx, final float cy, final float r, float a0, float a1,
                             int chain) {
            string(new Curve() {
                public float x(float t) {
                    return cx + r * (float) Math.cos(t);
                }

                public float y(float t) {
                    return cy + r * (float) Math.sin(t);
                }
            }, (float) Math.toRadians(a0), (float) Math.toRadians(a1), TIGHT, chain);
        }

        /** A straight line of tight pegs. */
        void row(float x0, float y0, float x1, float y1, int chain) {
            string(line(x0, y0, x1, y1), 0, 1, TIGHT, chain);
        }

        /** Fills a region with pegs in staggered rows. */
        /**
         * Fills an area. It used to be a packed bunch of pegs; now it's bumpers with loose
         * pegs between them, so the ball gets thrown about instead of rattling down a grid.
         */
        void fill(float x0, float x1, float y0, float y1, Region keep) {
            float cell = 0.27f;
            int brow = 0;
            for (float y = y0 + 0.07f; y <= y1 - 0.05f; y += cell * 0.8f, brow++) {
                float boff = (brow % 2) * cell / 2f;
                for (float x = x0 + 0.08f + boff; x <= x1 - 0.06f; x += cell) {
                    if (keep == null || keep.in(x, y)) bumper(x, y);
                }
            }
            float gap = SPACING * 1.45f, rowGap = gap * 0.866f;
            int row = 0;
            for (float y = y0; y <= y1 + 1e-4f; y += rowGap, row++) {
                float off = (row % 2) * gap / 2f;
                for (float x = x0 + off; x <= x1 + 1e-4f; x += gap) {
                    if (keep == null || keep.in(x, y)) peg(x, y);
                }
            }
        }

        /** Adds a bumper if it has a clear ball's width (and a bit) all round it. */
        boolean bumper(float x, float y) {
            if (x < 0.12f || x > 0.88f || y < top + 0.04f || y > bottom - 0.02f) return false;
            if (onTrack(x, y, BUMPER_R + PEG_R + BALL_R * 2 * 1.35f)) return false;
            for (Peg p : out) {
                if (clearance(p, x, y) - BUMPER_R < BALL_R * 2 * 1.35f) return false;
            }
            Peg p = new Peg();
            p.x = x;
            p.y = y;
            p.bumper = true;
            p.fixed = true;
            out.add(p);
            return true;
        }

        /**
         * Sprinkles loose pegs over the board, wider apart than a packed fill, so a shape
         * drawn in tight pegs stands out instead of being buried.
         */
        void sprinkle() {
            float gap = SPACING * 1.5f, rowGap = gap * 0.866f;
            int row = 0;
            for (float y = top; y <= bottom + 1e-4f; y += rowGap, row++) {
                float off = (row % 2) * gap / 2f;
                for (float x = 0.09f + off; x <= 0.92f; x += gap) peg(x, y);
            }
        }

        /**
         * Lays bricks end to end along a curve. Each brick is a straight piece between
         * two points on the curve, so neighbours share an end and the ramp is smooth.
         */
        void bricks(Curve c, float from, float to) {
            // Walk the curve finely and cut it into equal lengths.
            int steps = 600;
            float px = c.x(from);
            float py = c.y(from);
            float sx = px;
            float sy = py;
            float run = 0;
            for (int i = 1; i <= steps; i++) {
                float t = from + (to - from) * i / steps;
                float x = c.x(t);
                float y = c.y(t);
                run += (float) Math.hypot(x - px, y - py);
                px = x;
                py = y;
                if (run >= BRICK_LEN || i == steps) {
                    if (run > BRICK_LEN * 0.4f) addBrick(sx, sy, x, y);
                    sx = x;
                    sy = y;
                    run = 0;
                }
            }
        }

        private void addBrick(float x1, float y1, float x2, float y2) {
            Peg p = new Peg();
            p.brick = true;
            p.x = x1;
            p.y = y1;
            p.x2 = x2;
            p.y2 = y2;
            out.add(p);
        }

        // ---------- the eight boards ----------

        /** Two long slides from the walls toward the middle, with pegs packed around. */
        void twinSlides() {
            final float y0 = top + span * 0.3f;
            final float y1 = top + span * 0.5f;
            bricks(new Curve() {
                public float x(float t) {
                    return 0.05f + 0.33f * t;
                }

                public float y(float t) {
                    return y0 + (y1 - y0) * (t * t * 0.4f + t * 0.6f);
                }
            }, 0, 1);
            bricks(new Curve() {
                public float x(float t) {
                    return 0.95f - 0.33f * t;
                }

                public float y(float t) {
                    return y0 + (y1 - y0) * (t * t * 0.4f + t * 0.6f);
                }
            }, 0, 1);
            // A second, shorter pair lower down, sloping the other way.
            final float y2 = top + span * 0.72f;
            final float y3 = top + span * 0.84f;
            bricks(line(0.3f, y2, 0.08f, y3), 0, 1);
            bricks(line(0.7f, y2, 0.92f, y3), 0, 1);
            fill(0.08f, 0.92f, top, top + span * 0.26f, null);
            fill(0.12f, 0.88f, top + span * 0.42f, top + span * 0.68f, null);
            fill(0.3f, 0.7f, top + span * 0.76f, bottom, null);
        }

        /** A big U of bricks with pegs packed inside it and around it. */
        void valley() {
            final float yTop = top + span * 0.3f;
            final float depth = span * 0.5f;
            bricks(new Curve() {
                public float x(float t) {
                    return 0.5f - 0.4f * (float) Math.cos(Math.PI * t);
                }

                public float y(float t) {
                    return yTop + depth * (float) Math.sin(Math.PI * t);
                }
            }, 0, 1);
            fill(0.08f, 0.92f, top, top + span * 0.2f, null);
            // Inside the U.
            fill(0.16f, 0.84f, yTop, yTop + depth - 0.04f, new Region() {
                public boolean in(float x, float y) {
                    float u = (x - 0.1f) / 0.8f;
                    return y < yTop + depth * (float) Math.sin(Math.PI * u) - 0.035f;
                }
            });
            // A few under each arm.
            fill(0.06f, 0.2f, yTop + span * 0.1f, bottom, null);
            fill(0.8f, 0.94f, yTop + span * 0.1f, bottom, null);
        }

        /** Two rounded hills of bricks with pegs packed between and on top. */
        void hills() {
            final float r = 0.19f;
            final float baseY = top + span * 0.62f;
            for (final float cx : new float[]{0.27f, 0.73f}) {
                bricks(new Curve() {
                    public float x(float t) {
                        return cx - r * (float) Math.cos(Math.PI * t);
                    }

                    public float y(float t) {
                        return baseY - r * 1.15f * (float) Math.sin(Math.PI * t);
                    }
                }, 0, 1);
            }
            fill(0.06f, 0.94f, top, baseY - 0.2f, null);
            // Between the hills and below them.
            fill(0.44f, 0.56f, baseY - 0.15f, baseY + 0.02f, null);
            fill(0.12f, 0.88f, baseY + 0.07f, bottom, null);
        }

        /** Ramps that zigzag down the board, left then right, with pegs between. */
        void switchback() {
            int n = 4;
            for (int i = 0; i < n; i++) {
                float y = top + span * (0.16f + 0.22f * i);
                if (i % 2 == 0) {
                    bricks(line(0.06f, y, 0.6f, y + 0.13f), 0, 1);
                } else {
                    bricks(line(0.94f, y, 0.4f, y + 0.13f), 0, 1);
                }
            }
            fill(0.08f, 0.92f, top - 0.02f, bottom, null);
        }

        /** A gem of packed pegs, outlined at the bottom by a V of bricks. */
        void gem() {
            final float half = Math.min(0.43f, span * 0.42f);
            float vy = mid + span * 0.36f + 0.05f;
            bricks(line(0.07f, mid + 0.02f, 0.4f, vy), 0, 1);
            bricks(line(0.93f, mid + 0.02f, 0.6f, vy), 0, 1);
            fill(0.08f, 0.92f, mid - span * 0.42f, mid + span * 0.36f, new Region() {
                public boolean in(float x, float y) {
                    float dy = y < mid ? (mid - y) / (span * 0.42f) : (y - mid) / (span * 0.36f);
                    return Math.abs(x - 0.5f) / half + dy < 1.0f;
                }
            });
            fill(0.08f, 0.2f, top, top + span * 0.25f, null);
            fill(0.8f, 0.92f, top, top + span * 0.25f, null);
        }

        /** A ring of bricks, open at the top and bottom, with pegs inside and out. */
        void halo() {
            final float r = Math.min(0.3f, span * 0.3f);
            bricks(new Curve() {
                public float x(float t) {
                    return 0.5f + r * (float) Math.cos(t);
                }

                public float y(float t) {
                    return mid + r * (float) Math.sin(t);
                }
            }, (float) Math.toRadians(-62), (float) Math.toRadians(62));
            bricks(new Curve() {
                public float x(float t) {
                    return 0.5f + r * (float) Math.cos(t);
                }

                public float y(float t) {
                    return mid + r * (float) Math.sin(t);
                }
            }, (float) Math.toRadians(118), (float) Math.toRadians(242));
            fill(0.08f, 0.92f, top, bottom, new Region() {
                public boolean in(float x, float y) {
                    float d = (float) Math.hypot(x - 0.5f, y - mid);
                    return d < r - 0.06f || d > r + 0.06f;
                }
            });
        }

        /** Three wavy ramps across the board, each with a gap, and rows of pegs between. */
        void ripples() {
            for (int i = 0; i < 3; i++) {
                final float y0 = top + span * (0.22f + 0.3f * i);
                final float phase = i * 2.1f;
                // Each wave also tilts, alternately left and right, so balls drain off it.
                final float tilt = i % 2 == 0 ? 0.16f : -0.16f;
                Curve wave = new Curve() {
                    public float x(float t) {
                        return 0.05f + 0.9f * t;
                    }

                    public float y(float t) {
                        return y0 + tilt * (t - 0.5f)
                                + 0.022f * (float) Math.sin(t * Math.PI * 3 + phase);
                    }
                };
                // Leave a gap in each wave, in a different place each time.
                float gap = 0.2f + 0.3f * i;
                bricks(wave, 0, gap - 0.08f);
                bricks(wave, gap + 0.08f, 1);
            }
            fill(0.08f, 0.92f, top - 0.02f, bottom, null);
        }

        /** Two long ramps meeting near the middle, packed pegs above, more below. */
        void funnel() {
            float y0 = top + span * 0.35f;
            float y1 = top + span * 0.62f;
            bricks(line(0.05f, y0, 0.4f, y1), 0, 1);
            bricks(line(0.95f, y0, 0.6f, y1), 0, 1);
            fill(0.08f, 0.92f, top, top + span * 0.4f, null);
            fill(0.12f, 0.88f, top + span * 0.68f, bottom, null);
        }

        // ---------- the walls ----------

        /**
         * Studs down both walls: pegs sunk most of the way into the wall, so they stick out
         * as bumps the ball glances off instead of ledges it could sit on. Left and right
         * are out of step, and a stud is skipped where something already crowds the wall.
         */
        /**
         * Kickers: short slanted bars fixed to the walls, pointing down and in. A ball
         * running down a side lands on one and is rolled back toward the middle. They're
         * part of the table, so they never pop.
         */
        void kickers() {
            float len = 0.085f, drop = len * 0.62f, run = len * 0.78f;
            int k = 0;
            for (float y = top + 0.22f; y <= bottom - 0.1f; y += 0.36f, k++) {
                boolean left = k % 2 == 0;
                // Slide down a little at a time until the bar has clear air round it.
                for (int tries = 0; tries < 8; tries++) {
                    float yy = y + tries * 0.03f;
                    float x1 = left ? BRICK_R : 1 - BRICK_R, x2 = left ? x1 + run : x1 - run;
                    if (airy(x1, yy, x2, yy + drop)) {
                        Peg p = new Peg();
                        p.brick = true;
                        p.fixed = true;
                        p.wall = true;
                        p.x = x1;
                        p.y = yy;
                        p.x2 = x2;
                        p.y2 = yy + drop;
                        out.add(p);
                        break;
                    }
                }
            }
        }

        /** True if a bar between the two points keeps a ball's width clear of everything. */
        private boolean airy(float x1, float y1, float x2, float y2) {
            for (int i = 0; i <= 6; i++) {
                float x = x1 + (x2 - x1) * i / 6f, y = y1 + (y2 - y1) * i / 6f;
                for (Peg p : out) {
                    if (clearance(p, x, y) - BRICK_R < BALL_R * 2.4f) return false;
                }
            }
            return true;
        }

        /**
         * Studs: pegs standing against the walls, wholly on the board and touching the
         * wall, so there's no channel behind them for the ball to slip down.
         */
        void studs() {
            float step = SPACING * 1.7f;
            int k = 0;
            float inset = PEG_R * 1.05f;
            for (float y = top + 0.02f; y <= bottom; y += step / 2, k++) {
                float x = k % 2 == 0 ? inset : 1 - inset;
                boolean clear = true;
                for (Peg p : out) {
                    float room = clearance(p, x, y) - PEG_R;
                    if (room < (p.brick ? BALL_R * 2.3f : BALL_R * 2 * 1.1f)) {
                        clear = false;
                        break;
                    }
                }
                if (!clear) continue;
                Peg p = new Peg();
                p.x = x;
                p.y = y;
                p.wall = true;
                out.add(p);
            }
        }

        // ---------- designs that run the whole height of a tall map ----------

        /** Strings a curve in tight pegs, in runs with gaps the ball can get through. */
        private void runs(Curve c, float run, float gap) {
            float at = 0;
            while (at < 1) {
                string(c, at, Math.min(1, at + run), TIGHT, newChain());
                at += run + gap;
            }
        }

        /** A fat snake of pegs winding from wall to wall all the way down. */
        // ---- Maps built to show the ball off: long rails to roll down, bowls to swing in,
        // jumps to fly from, bumpers to be thrown about by. They keep the air round the
        // rails fairly clear, so the ball's run isn't cut short.

        /** Loose pegs, far thinner than sprinkle(), so the rails stay the stars. */
        void dust(float thin) {
            float gap = SPACING * thin, rowGap = gap * 0.866f;
            int row = 0;
            for (float y = top; y <= bottom + 1e-4f; y += rowGap, row++) {
                float off = (row % 2) * gap / 2f;
                for (float x = 0.09f + off; x <= 0.92f; x += gap) peg(x, y);
            }
        }

        /** Long slanted rails, one side then the other: the ball rolls the whole way down. */
        void marbleRun() {
            int n = Math.max(5, Math.round(span / 0.3f));
            for (int i = 0; i < n; i++) {
                float y = top + 0.05f + (span - 0.22f) * i / (n - 1);
                boolean left = i % 2 == 0;
                row(left ? 0.1f : 0.9f, y, left ? 0.68f : 0.32f, y + 0.12f, newChain());
                // A bumper past the end of each rail throws the ball back over the next.
                bumper(left ? 0.84f : 0.16f, y + 0.2f);
            }
            dust(2.3f);
        }

        /** Wide bowls down the map. The ball swings in each, then drops through the bottom. */
        void halfPipes() {
            int n = Math.max(3, Math.round(span / 0.45f));
            for (int i = 0; i < n; i++) {
                float cy = top + 0.06f + (span - 0.4f) * i / Math.max(1, n - 1);
                float cx = i % 2 == 0 ? 0.37f : 0.63f, r = 0.25f;
                // The lower half of a circle with a ball-and-a-bit gap at the very bottom.
                arc(cx, cy, r, 12, 82, newChain());
                arc(cx, cy, r, 98, 168, newChain());
                // A small one alongside, the other way up, to tip the ball back in.
                float sx = i % 2 == 0 ? 0.8f : 0.2f;
                arc(sx, cy + 0.2f, 0.09f, 200, 340, newChain());
                bumper(sx, cy + 0.02f);
            }
            dust(2.3f);
        }

        /** Rails that run downhill and curl up at the end, so the ball takes off. */
        void skiJumps() {
            int n = Math.max(4, Math.round(span / 0.36f));
            for (int i = 0; i < n; i++) {
                final float y = top + 0.04f + (span - 0.3f) * i / (n - 1);
                final boolean left = i % 2 == 0;
                final float x0 = left ? 0.1f : 0.9f, dir = left ? 1 : -1;
                // Down the slope, then a quarter circle that turns it up into the air.
                row(x0, y, x0 + dir * 0.42f, y + 0.15f, newChain());
                final float r = 0.085f, cx = x0 + dir * 0.42f + dir * r * 0.34f,
                        cy = y + 0.15f - r * 0.94f;
                Curve lip = new Curve() {
                    public float x(float t) {
                        double a = Math.toRadians(110 - 100 * t);
                        return cx + dir * r * (float) Math.cos(a);
                    }

                    public float y(float t) {
                        double a = Math.toRadians(110 - 100 * t);
                        return cy + r * (float) Math.sin(a);
                    }
                };
                string(lip, 0, 1, TIGHT, newChain());
                // Something to land on, and something to be thrown back by.
                bumper(left ? 0.82f : 0.18f, y + 0.07f);
            }
            dust(2.4f);
        }

        /** A pinball table: lanes at the top, bumpers in threes, slanted feeders on the sides. */
        void pinballAlley() {
            // Three lanes to drop through at the top.
            for (float x : new float[]{0.32f, 0.44f, 0.56f, 0.68f}) {
                row(x, top + 0.02f, x, top + 0.14f, newChain());
            }
            int n = Math.max(3, Math.round(span / 0.5f));
            for (int i = 0; i < n; i++) {
                float y = top + 0.3f + (span - 0.55f) * i / Math.max(1, n - 1);
                // A triangle of bumpers, pointing up one time and down the next.
                float tip = i % 2 == 0 ? -0.09f : 0.09f;
                bumper(0.5f, y + tip);
                bumper(0.34f, y - tip);
                bumper(0.66f, y - tip);
                // Feeders: short rails off each side that roll the ball back to the middle.
                row(0.1f, y + 0.12f, 0.27f, y + 0.19f, newChain());
                row(0.9f, y + 0.12f, 0.73f, y + 0.19f, newChain());
                // And a little cup under the middle to catch it for a second.
                arc(0.5f, y + 0.2f, 0.07f, 30, 150, newChain());
            }
            dust(2.2f);
        }

        /** Turning rings with a way in and a way out: the ball goes round inside them. */
        void loops() {
            int n = Math.max(3, Math.round(span / 0.5f));
            for (int i = 0; i < n; i++) {
                float cy = top + 0.24f + (span - 0.5f) * i / Math.max(1, n - 1);
                float cx = i % 2 == 0 ? 0.36f : 0.64f, r = 0.2f;
                spin = i % 2 == 0 ? 0.45f : -0.45f;
                // Two openings, a third of the way round from each other.
                arc(cx, cy, r, 300, 390, newChain());
                arc(cx, cy, r, 60, 240, newChain());
                spin = 0;
                peg(cx, cy, newChain());
                bumper(i % 2 == 0 ? 0.8f : 0.2f, cy);
            }
            dust(2.3f);
        }

        void snake() {
            final float waves = Math.max(2, Math.round(span / 0.62f));
            Curve c = new Curve() {
                public float x(float t) {
                    return 0.5f + 0.36f * (float) Math.sin(t * waves * 2 * Math.PI);
                }

                public float y(float t) {
                    return top + 0.04f + (span - 0.08f) * t;
                }
            };
            runs(c, 0.085f / waves * 2, 0.02f / waves * 2);
            sprinkle();
        }

        /** Two strands twisting round each other, with rungs between them. */
        void helix() {
            final float waves = Math.max(2, Math.round(span / 0.7f));
            for (final int side : new int[]{1, -1}) {
                Curve c = new Curve() {
                    public float x(float t) {
                        return 0.5f + side * 0.3f * (float) Math.sin(t * waves * 2 * Math.PI);
                    }

                    public float y(float t) {
                        return top + 0.04f + (span - 0.08f) * t;
                    }
                };
                runs(c, 0.1f / waves * 2, 0.022f / waves * 2);
            }
            // Rungs across the widest part of each twist, with a hole in the middle.
            for (int i = 0; i < waves * 2; i++) {
                float t = (i + 0.5f) / (waves * 2);
                float y = top + 0.04f + (span - 0.08f) * t;
                row(0.27f, y, 0.44f, y, newChain());
                row(0.56f, y, 0.73f, y, newChain());
            }
            sprinkle();
        }

        /** Ledges stepping down the map from alternate walls, packed pegs between. */
        void cascade() {
            int n = Math.max(4, Math.round(span / 0.34f));
            for (int i = 0; i < n; i++) {
                float y = top + span * (i + 0.35f) / n;
                if (i % 2 == 0) bricks(line(0.05f, y, 0.62f, y + 0.12f), 0, 1);
                else bricks(line(0.95f, y, 0.38f, y + 0.12f), 0, 1);
            }
            // A cluster of pegs under the lip of each ledge, loose pegs everywhere else.
            for (int i = 0; i < n; i++) {
                float y = top + span * (i + 0.35f) / n + 0.2f;
                float x = i % 2 == 0 ? 0.74f : 0.26f;
                int c = newChain();
                peg(x, y, c);
                for (int k = 0; k < 6; k++) {
                    double ang = k * Math.PI / 3;
                    peg(x + TIGHT * (float) Math.cos(ang), y + TIGHT * (float) Math.sin(ang), c);
                }
            }
            sprinkle();
        }

        /** Tall pillars of pegs with doorways cut in them: lanes to drop a ball down. */
        void pillars() {
            float[] xs = {0.17f, 0.335f, 0.5f, 0.665f, 0.83f};
            for (int k = 0; k < xs.length; k++) {
                float y = top + 0.03f + (k % 2) * 0.13f;
                while (y < bottom - 0.05f) {
                    float len = 0.24f;
                    row(xs[k], y, xs[k], Math.min(bottom, y + len), newChain());
                    y += len + 0.1f;
                }
            }
            sprinkle();
        }

        /** Rings linked down the middle, swinging left and right, each with two doors. */
        void ringChain() {
            float r = 0.19f;
            int n = Math.max(3, (int) ((span - 0.1f) / (r * 1.75f)));
            for (int i = 0; i < n; i++) {
                float cy = top + r + 0.04f + i * (span - 2 * r - 0.08f) / Math.max(1, n - 1);
                float cx = i % 2 == 0 ? 0.36f : 0.64f;
                float turn = i * 47;
                // The rings turn, each the other way from the one above.
                spin = i % 2 == 0 ? 0.3f : -0.3f;
                arc(cx, cy, r, turn + 20, turn + 160, newChain());
                arc(cx, cy, r, turn + 200, turn + 340, newChain());
                spin = 0;
                int hub = newChain();
                peg(cx, cy, hub);
                for (int k = 0; k < 6; k++) {
                    double ang = k * Math.PI / 3;
                    peg(cx + TIGHT * (float) Math.cos(ang), cy + TIGHT * (float) Math.sin(ang), hub);
                }
            }
            sprinkle();
        }

        /** A bolt of lightning zigzagging from the top of the map to the bottom. */
        void lightning() {
            int n = Math.max(4, Math.round(span / 0.36f));
            float px = 0.3f, py = top + 0.03f;
            for (int i = 1; i <= n; i++) {
                float x = i % 2 == 1 ? 0.76f : 0.24f;
                float y = top + 0.03f + (span - 0.06f) * i / n;
                // Each stroke stops short of the corner, leaving a way through.
                row(px, py, px + (x - px) * 0.84f, py + (y - py) * 0.84f, newChain());
                // A short spur off each corner, like a fork in the bolt.
                float sx = x > 0.5f ? -0.14f : 0.14f;
                row(x, y + 0.03f, x + sx, y + 0.11f, newChain());
                px = x;
                py = y;
            }
            sprinkle();
        }

        /** Rows of little arches overlapping like fish scales, all the way down. */
        void scales() {
            float r = 0.105f, rowGap = 0.17f;
            int rowN = 0;
            for (float y = top + r + 0.02f; y <= bottom - 0.02f; y += rowGap, rowN++) {
                float off = rowN % 2 == 0 ? 0 : 0.14f;
                for (float x = 0.15f + off; x <= 0.87f; x += 0.28f) {
                    arc(x, y, r, 200, 340, newChain());
                }
            }
            sprinkle();
        }

        /** Six-sided cells all down the map, each with its top side left open. */
        void honeycomb() {
            float r = 0.115f, dx = r * 1.9f, dy = r * 1.75f;
            int rowN = 0;
            for (float y = top + r + 0.02f; y <= bottom - r * 0.6f; y += dy, rowN++) {
                float off = rowN % 2 == 0 ? 0 : dx / 2;
                for (float x = 0.17f + off; x <= 0.86f; x += dx) {
                    int c = newChain();
                    // Four sides of the six: the upper-right is the way in and the
                    // lower-left the way out, so a cell never holds the ball.
                    for (int k = 0; k < 5; k++) {
                        if (k == 2) continue;
                        double a0 = Math.toRadians(-30 + 60 * k), a1 = Math.toRadians(30 + 60 * k);
                        row(x + r * (float) Math.cos(a0), y + r * (float) Math.sin(a0),
                                x + r * (float) Math.cos(a1), y + r * (float) Math.sin(a1), c);
                    }
                }
            }
            sprinkle();
        }

        /** Steps of pegs going down the map, first one way and then back the other. */
        void stairs() {
            int flights = Math.max(3, Math.round(span / 0.75f));
            float flightH = (span - 0.06f) / flights;
            for (int f = 0; f < flights; f++) {
                int steps = 5;
                for (int i = 0; i < steps; i++) {
                    float t = i / (float) steps;
                    float x0 = f % 2 == 0 ? 0.1f + 0.16f * i : 0.9f - 0.16f * i;
                    float x1 = f % 2 == 0 ? x0 + 0.11f : x0 - 0.11f;
                    float y = top + 0.04f + f * flightH + t * (flightH - 0.08f);
                    int c = newChain();
                    row(x0, y, x1, y, c);
                    // The riser: a short drop at the downhill end of each tread.
                    row(x1, y, x1, y + 0.05f, c);
                }
            }
            sprinkle();
        }

        /** Two vines climbing the map with flowers budding off them. */
        void garden() {
            final float waves = Math.max(2, Math.round(span / 0.8f));
            for (final float cx : new float[]{0.28f, 0.72f}) {
                final float phase = cx < 0.5f ? 0 : (float) Math.PI;
                Curve c = new Curve() {
                    public float x(float t) {
                        return cx + 0.09f * (float) Math.sin(t * waves * 2 * Math.PI + phase);
                    }

                    public float y(float t) {
                        return top + 0.04f + (span - 0.08f) * t;
                    }
                };
                runs(c, 0.12f / waves * 2, 0.025f / waves * 2);
            }
            int rowN = 0;
            for (float y = top + 0.12f; y <= bottom - 0.08f; y += 0.21f, rowN++) {
                for (float x : rowN % 2 == 0 ? new float[]{0.1f, 0.5f, 0.9f}
                        : new float[]{0.5f}) {
                    int c = newChain();
                    peg(x, y, c);
                    for (int k = 0; k < 6; k++) {
                        double ang = k * Math.PI / 3;
                        peg(x + TIGHT * (float) Math.cos(ang), y + TIGHT * (float) Math.sin(ang), c);
                    }
                }
            }
            sprinkle();
        }

        // ---------- straight-sided shapes ----------

        /**
         * A regular shape with the given number of sides, drawn in tight pegs. turn is the
         * angle of the first corner in degrees (0 points right, 90 down); side k runs from
         * corner k to corner k + 1. Sides whose bit is set in open are left out; sides whose
         * bit is set in door get a ball-sized doorway cut in the middle, so a shape that
         * would hold the ball like a cup always has a way out of the bottom.
         */
        void polygon(float cx, float cy, float r, int sides, float turn, int open, int door) {
            int first = out.size();
            sides(cx, cy, r, sides, turn, open, door);
            // Shapes turn slowly where there's room, each the other way from the last.
            turns = -turns;
            spinSince(first, cx, cy, turns * (0.2f + 0.02f * sides));
        }

        private int turns = 1;

        /**
         * Sets everything added since first turning about (cx, cy), if the whole band it
         * sweeps is clear of the walls, of every piece that stands still and of every other
         * turning thing. Otherwise it's left standing.
         */
        boolean spinSince(int first, float cx, float cy, float speed) {
            if (out.size() - first < 3) return false;
            float rmin = Float.MAX_VALUE, rmax = 0;
            for (int i = first; i < out.size(); i++) {
                Peg p = out.get(i);
                if (p.brick || p.bumper) return false;
                float d = (float) Math.hypot(p.x - cx, p.y - cy);
                rmin = Math.min(rmin, d);
                rmax = Math.max(rmax, d);
            }
            float need = BALL_R * 2 * 1.1f;
            if (cx - rmax < 0.1f || cx + rmax > 0.9f || cy - rmax < top - 0.02f
                    || cy + rmax > bottom + 0.02f) {
                return false;
            }
            for (int i = 0; i < first; i++) {
                Peg q = out.get(i);
                for (int k = 0; k <= (q.brick ? 6 : 0); k++) {
                    float qx = q.brick ? q.x + (q.x2 - q.x) * k / 6f : q.x;
                    float qy = q.brick ? q.y + (q.y2 - q.y) * k / 6f : q.y;
                    float d = (float) Math.hypot(qx - cx, qy - cy);
                    float off = d < rmin ? rmin - d : d > rmax ? d - rmax : 0;
                    float size = q.brick ? BRICK_R : q.bumper ? BUMPER_R : PEG_R;
                    // Something already turning sweeps its own circle: allow for all of it.
                    if (q.orad > 0) {
                        float dc = (float) Math.hypot(q.ox - cx, q.oy - cy);
                        float lo = Math.abs(dc - q.orad), hi = dc + q.orad;
                        off = hi < rmin ? rmin - hi : lo > rmax ? lo - rmax : 0;
                    }
                    if (off - size - PEG_R < need) return false;
                }
            }
            for (float[] c : SPINS) {
                float dc = (float) Math.hypot(c[0] - cx, c[1] - cy);
                float lo = Math.abs(dc - c[2]), hi = dc + c[2];
                float off = hi < rmin ? rmin - hi : lo > rmax ? lo - rmax : 0;
                if (off - 2 * PEG_R < need) return false;
            }
            // Rings across the band, close enough together that nothing can be put between.
            int n = Math.max(1, (int) Math.ceil((rmax - rmin) / 0.035f));
            for (int k = 0; k <= n; k++) SPINS.add(new float[]{cx, cy, rmin + (rmax - rmin) * k / n});
            for (int i = first; i < out.size(); i++) {
                Peg p = out.get(i);
                p.ox = cx;
                p.oy = cy;
                p.orad = (float) Math.hypot(p.x - cx, p.y - cy);
                p.oang = (float) Math.atan2(p.y - cy, p.x - cx);
                p.ospeed = speed;
            }
            return true;
        }

        private void sides(float cx, float cy, float r, int sides, float turn, int open,
                           int door) {
            int c = newChain();
            for (int k = 0; k < sides; k++) {
                if ((open >> k & 1) == 1) continue;
                double a0 = Math.toRadians(turn + 360.0 * k / sides);
                double a1 = Math.toRadians(turn + 360.0 * (k + 1) / sides);
                float x0 = cx + r * (float) Math.cos(a0), y0 = cy + r * (float) Math.sin(a0);
                float x1 = cx + r * (float) Math.cos(a1), y1 = cy + r * (float) Math.sin(a1);
                if ((door >> k & 1) == 1) {
                    float len = (float) Math.hypot(x1 - x0, y1 - y0);
                    float half = Math.min(0.4f, (BALL_R * 2.6f + PEG_R) / len);
                    row(x0, y0, x0 + (x1 - x0) * (0.5f - half), y0 + (y1 - y0) * (0.5f - half), c);
                    row(x0 + (x1 - x0) * (0.5f + half), y0 + (y1 - y0) * (0.5f + half), x1, y1,
                            newChain());
                } else {
                    row(x0, y0, x1, y1, c);
                }
            }
        }

        /** A big hexagon with a smaller one inside it and little ones in the corners. */
        void hexagons() {
            float r = Math.min(0.36f, span * 0.4f);
            // On a flat-topped hexagon side 4 is the top edge and side 1 the bottom.
            polygon(0.5f, mid, r, 6, 0, 1 << 4, 1 << 1);
            polygon(0.5f, mid, r * 0.5f, 6, 30, 1 << 1 | 1 << 4, 0);
            float e = Math.min(0.09f, span * 0.1f);
            for (float x : new float[]{0.13f, 0.87f}) {
                polygon(x, top + e + 0.02f, e, 6, 0, 1 << 4 | 1 << 1, 0);
                polygon(x, bottom - e - 0.02f, e, 6, 0, 1 << 4 | 1 << 1, 0);
            }
            sprinkle();
        }

        /** Triangles pointing up and down in turn, in staggered rows. */
        void triangles() {
            float r = 0.105f, gx = 0.25f, gy = 0.2f;
            int rowN = 0;
            for (float y = top + r + 0.02f; y <= bottom - r * 0.7f; y += gy, rowN++) {
                float off = rowN % 2 == 0 ? 0 : gx / 2;
                int i = 0;
                for (float x = 0.16f + off; x <= 0.86f; x += gx, i++) {
                    polygon(x, y, r, 3, (i + rowN) % 2 == 0 ? -90 : 90, 0, 0);
                }
            }
            sprinkle();
        }

        /** A square with a diamond inside it, and small boxes in the corners. */
        void boxes() {
            float r = Math.min(0.4f, span * 0.44f);
            // On a square turned 45 degrees side 2 is the top edge and side 0 the bottom.
            polygon(0.5f, mid, r, 4, 45, 1 << 2, 1);
            // The diamond is two chevrons: its upper-left and lower-right sides are open.
            polygon(0.5f, mid, r * 0.52f, 4, 0, 1 | 1 << 2, 0);
            float e = Math.min(0.075f, span * 0.09f);
            for (float x : new float[]{0.12f, 0.88f}) {
                polygon(x, top + e + 0.02f, e, 4, 45, 1 << 2 | 1, 0);
                polygon(x, bottom - e - 0.02f, e, 4, 45, 1 << 2 | 1, 0);
            }
            sprinkle();
        }

        /** An eight-sided ring with a five-sided one inside, and a peg cluster at the heart. */
        void octagon() {
            float r = Math.min(0.4f, span * 0.45f);
            // Sides 5 and 1 of the octagon are its top and bottom edges: both open.
            int c = newChain();
            for (int k = 0; k < 8; k++) {
                if (k == 5 || k == 1) continue;
                double a0 = Math.toRadians(22.5 + 45 * k), a1 = Math.toRadians(22.5 + 45 * (k + 1));
                row(0.5f + r * (float) Math.cos(a0), mid + r * (float) Math.sin(a0),
                        0.5f + r * (float) Math.cos(a1), mid + r * (float) Math.sin(a1),
                        k < 5 && k > 1 ? c : c + 500);
            }
            polygon(0.5f, mid, r * 0.5f, 5, -90, 1 << 2, 0);
            int hub = newChain();
            peg(0.5f, mid, hub);
            for (int k = 0; k < 6; k++) {
                double ang = k * Math.PI / 3;
                peg(0.5f + TIGHT * (float) Math.cos(ang), mid + TIGHT * (float) Math.sin(ang), hub);
            }
            sprinkle();
        }

        /** One of everything: triangle, square, pentagon, hexagon, octagon and a circle. */
        void parade() {
            float r = Math.min(0.115f, span * 0.2f);
            float y0 = top + span * 0.27f, y1 = top + span * 0.73f;
            float[] xs = {0.2f, 0.5f, 0.8f};
            polygon(xs[0], y0, r, 3, -90, 0, 0);
            polygon(xs[1], y0, r, 4, 45, 1 << 2, 1);
            polygon(xs[2], y0, r, 5, -90, 0, 0);
            polygon(xs[0], y1, r, 6, 0, 1 << 4, 1 << 1);
            polygon(xs[1], y1, r, 8, 22.5f, 1 << 5, 1 << 1);
            spin = 0.35f;
            arc(xs[2], y1, r, 115, 245, newChain());
            arc(xs[2], y1, r, -65, 65, newChain());
            spin = 0;
            sprinkle();
        }

        /** Plus signs in staggered rows. */
        void crosses() {
            float arm = 0.07f, gx = 0.26f, gy = 0.21f;
            int rowN = 0;
            for (float y = top + arm + 0.02f; y <= bottom - arm; y += gy, rowN++) {
                float off = rowN % 2 == 0 ? 0 : gx / 2;
                for (float x = 0.15f + off; x <= 0.87f; x += gx) {
                    int c = newChain();
                    row(x - arm, y, x + arm, y, c);
                    row(x, y - arm, x, y + arm, c);
                }
            }
            sprinkle();
        }

        // ---------- boards drawn in tight pegs ----------

        /** Three rings, each with openings in different places, loose pegs between. */
        void bullseye() {
            float r = Math.min(0.4f, span * 0.44f);
            arc(0.5f, mid, r, 115, 245, newChain());
            arc(0.5f, mid, r, -65, 65, newChain());
            // The inner rings turn against each other, so the doors keep lining up and
            // closing again.
            spin = 0.22f;
            arc(0.5f, mid, r * 0.72f, 20, 160, newChain());
            arc(0.5f, mid, r * 0.72f, 200, 340, newChain());
            spin = -0.34f;
            arc(0.5f, mid, r * 0.44f, 110, 250, newChain());
            arc(0.5f, mid, r * 0.44f, -70, 70, newChain());
            spin = 0;
            arc(0.5f, mid, r * 0.17f, 100, 440, newChain());
            sprinkle();
        }

        /** A heart outlined in pegs, open at the top dip, with loose pegs inside and out. */
        void heart() {
            final float s = Math.min(0.026f, span * 0.028f);
            final float cy = mid - span * 0.04f;
            Curve c = new Curve() {
                public float x(float t) {
                    return 0.5f + s * 16 * (float) Math.pow(Math.sin(t), 3);
                }

                public float y(float t) {
                    return cy - s * (13 * (float) Math.cos(t) - 5 * (float) Math.cos(2 * t)
                            - 2 * (float) Math.cos(3 * t) - (float) Math.cos(4 * t));
                }
            };
            int a = newChain(), b = newChain();
            string(c, 0.28f, 2.9f, TIGHT, a);
            string(c, (float) (2 * Math.PI - 2.9f), (float) (2 * Math.PI - 0.28f), TIGHT, b);
            sprinkle();
        }

        /** One long spiral of pegs winding out from the middle. */
        void spiral() {
            final float turns = 3.3f;
            final float rMax = Math.min(0.42f, span * 0.46f);
            Curve c = new Curve() {
                public float x(float t) {
                    return 0.5f + rMax * t * (float) Math.cos(t * turns * 2 * Math.PI);
                }

                public float y(float t) {
                    return mid + rMax * t * (float) Math.sin(t * turns * 2 * Math.PI);
                }
            };
            // Broken into runs so the ball can get in and out of the arms.
            float at = 0.1f;
            while (at < 1) {
                float len = 0.09f + 0.05f * (1 - at);
                string(c, at, Math.min(1, at + len), TIGHT, newChain());
                at += len + 0.028f;
            }
            sprinkle();
        }

        /** A five-pointed star outlined in pegs, with gaps at the inner corners. */
        void star() {
            float ro = Math.min(0.42f, span * 0.44f), ri = ro * 0.42f;
            float[] px = new float[10], py = new float[10];
            for (int i = 0; i < 10; i++) {
                double ang = -Math.PI / 2 + i * Math.PI / 5;
                float r = i % 2 == 0 ? ro : ri;
                px[i] = 0.5f + r * (float) Math.cos(ang);
                py[i] = mid + r * (float) Math.sin(ang);
            }
            for (int i = 0; i < 10; i++) {
                int j = (i + 1) % 10;
                // Each side stops short of the inner corner, leaving a way through.
                float a = i % 2 == 0 ? 0f : 0.2f, b = i % 2 == 0 ? 0.8f : 1f;
                row(px[i] + (px[j] - px[i]) * a, py[i] + (py[j] - py[i]) * a,
                        px[i] + (px[j] - px[i]) * b, py[i] + (py[j] - py[i]) * b,
                        newChain());
            }
            sprinkle();
        }

        /** Little flowers: a peg with six more packed tight around it, on a loose grid. */
        void flowers() {
            float gap = 0.185f;
            int rowN = 0;
            for (float y = top + 0.07f; y <= bottom - 0.03f; y += gap * 0.8f, rowN++) {
                float off = rowN % 2 == 0 ? 0 : gap / 2;
                for (float x = 0.14f + off; x <= 0.88f; x += gap) {
                    int c = newChain();
                    peg(x, y, c);
                    for (int k = 0; k < 6; k++) {
                        double ang = k * Math.PI / 3 + (rowN % 2) * Math.PI / 6;
                        peg(x + TIGHT * (float) Math.cos(ang), y + TIGHT * (float) Math.sin(ang), c);
                    }
                }
            }
            sprinkle();
        }

        /** Four arches stacked like a rainbow, each a solid line of pegs. */
        void rainbow() {
            float cy = top + span * 0.72f;
            float r0 = Math.min(0.43f, span * 0.6f);
            for (int i = 0; i < 5; i++) {
                float r = r0 - i * 0.07f;
                if (r < 0.1f) break;
                // Each arch has a gap, in a different place, so there's a way to the middle.
                float cut = 200 + 28 * i + (i % 2) * 60;
                arc(0.5f, cy, r, 182, cut - 6, newChain());
                arc(0.5f, cy, r, cut + 6, 358, newChain());
            }
            fill(0.08f, 0.92f, top, top + span * 0.2f, null);
            fill(0.08f, 0.92f, cy + 0.06f, bottom, null);
            fill(0.42f, 0.58f, cy - 0.1f, cy, null);
        }

        /** A face: a ring, two eyes and a smile, all in pegs. */
        void smiley() {
            float r = Math.min(0.41f, span * 0.45f);
            arc(0.5f, mid, r, -80, 80, newChain());
            arc(0.5f, mid, r, 100, 260, newChain());
            for (float ex : new float[]{0.5f - r * 0.4f, 0.5f + r * 0.4f}) {
                int e = newChain();
                arc(ex, mid - r * 0.3f, 0.05f, 0, 360, e);
                arc(ex, mid - r * 0.3f, 0.05f - TIGHT, 0, 360, e);
                peg(ex, mid - r * 0.3f, e);
            }
            arc(0.5f, mid + r * 0.02f, r * 0.58f, 25, 155, newChain());
            sprinkle();
        }

        /** Diamond outlines in a staggered grid, each with one corner left open. */
        void diamonds() {
            float gx = 0.25f, gy = 0.235f, sz = 0.085f;
            int rowN = 0;
            for (float y = top + 0.12f; y <= bottom - 0.08f; y += gy, rowN++) {
                float off = rowN % 2 == 0 ? 0 : gx / 2;
                for (float x = 0.21f + off; x <= 0.82f; x += gx) {
                    int c = newChain();
                    // Left, right and bottom corners joined; the top is the way in.
                    row(x - sz * 0.25f, y - sz * 0.75f, x - sz, y, c);
                    row(x - sz, y, x, y + sz, c);
                    row(x, y + sz, x + sz, y, c);
                    row(x + sz, y, x + sz * 0.25f, y - sz * 0.75f, c);
                }
            }
            sprinkle();
        }

        /** Curved arms sweeping out from a hub, like a pinwheel. */
        void pinwheel() {
            final float rMax = Math.min(0.42f, span * 0.46f);
            int hub = newChain();
            arc(0.5f, mid, 0.045f, 0, 360, hub);
            for (int k = 0; k < 6; k++) {
                final double start = k * 2 * Math.PI / 6;
                string(new Curve() {
                    public float x(float t) {
                        float r = 0.11f + (rMax - 0.11f) * t;
                        return 0.5f + r * (float) Math.cos(start + t * 1.5f);
                    }

                    public float y(float t) {
                        float r = 0.11f + (rMax - 0.11f) * t;
                        return mid + r * (float) Math.sin(start + t * 1.5f);
                    }
                }, 0, 1, TIGHT, newChain());
            }
            sprinkle();
        }

        /** Solid three-by-three blocks of pegs on a checkerboard, loose pegs between. */
        void checkers() {
            float cell = 0.165f;
            int rowN = 0;
            for (float y = top + 0.08f; y <= bottom - 0.06f; y += cell, rowN++) {
                for (float x = 0.14f + (rowN % 2) * cell; x <= 0.9f; x += cell * 2) {
                    int c = newChain();
                    for (int i = -1; i <= 1; i++) {
                        for (int j = -1; j <= 1; j++) peg(x + i * TIGHT, y + j * TIGHT, c);
                    }
                }
            }
            sprinkle();
        }

        /** Two peg triangles tip to tip, with a narrow neck between them. */
        void hourglass() {
            float half = 0.4f, neck = 0.07f;
            float yTop = top + span * 0.08f, yBot = bottom - span * 0.06f;
            row(0.5f - half, yTop, 0.5f - neck, mid - 0.02f, newChain());
            row(0.5f + half, yTop, 0.5f + neck, mid - 0.02f, newChain());
            row(0.5f - neck, mid + 0.02f, 0.5f - half, yBot, newChain());
            row(0.5f + neck, mid + 0.02f, 0.5f + half, yBot, newChain());
            // Sand: loose pegs inside the top and bottom bulbs, and down the sides.
            sprinkle();
        }

        /** A crown: a zigzag of pegs with a jewel on each point and a band underneath. */
        void crown() {
            float yBase = top + span * 0.6f, yPeak = top + span * 0.22f;
            float yValley = yBase - span * 0.12f;
            float[] xs = {0.1f, 0.235f, 0.37f, 0.5f, 0.63f, 0.765f, 0.9f};
            for (int i = 0; i + 1 < xs.length; i++) {
                boolean down = i % 2 == 0;
                float ax = xs[i], ay = down ? yPeak : yValley;
                float bx = xs[i + 1], by = down ? yValley : yPeak;
                // Each side stops short of the valley, so the ball can drop through there.
                float f0 = down ? 0f : 0.2f, f1 = down ? 0.8f : 1f;
                row(ax + (bx - ax) * f0, ay + (by - ay) * f0, ax + (bx - ax) * f1,
                        ay + (by - ay) * f1, newChain());
            }
            for (float x : new float[]{0.1f, 0.37f, 0.63f, 0.9f}) {
                arc(x, yPeak - 0.065f, 0.032f, 0, 360, newChain());
            }
            row(0.1f, yBase, 0.43f, yBase, newChain());
            row(0.57f, yBase, 0.9f, yBase, newChain());
            sprinkle();
        }

        private static Curve line(final float x0, final float y0, final float x1,
                                  final float y1) {
            return new Curve() {
                public float x(float t) {
                    return x0 + (x1 - x0) * t;
                }

                public float y(float t) {
                    return y0 + (y1 - y0) * t;
                }
            };
        }
    }

    /** Which spots in a fill get pegs. */
    private interface Region {
        boolean in(float x, float y);
    }
}
