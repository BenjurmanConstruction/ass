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
    static final float GRAVITY = 1.2f;
    /** How much of its speed the ball keeps when it bounces off a peg, and off a brick. */
    static final float PEG_BOUNCE = 0.86f, BRICK_BOUNCE = 0.5f;
    /** Length of one brick, end to end. */
    static final float BRICK_LEN = 0.062f * SIZE;
    /** Center-to-center spacing of packed pegs: leaves just room for the ball. */
    static final float SPACING = 2 * PEG_R + 2 * BALL_R * 1.16f;

    /** Center-to-center spacing of pegs in a tight chain: nearly touching, a wall of pegs. */
    static final float TIGHT = 2 * PEG_R + 0.0035f;

    static final String[] BOARD_NAMES = {"Twin Slides", "Bullseye", "The Valley", "Heart",
            "Rolling Hills", "Spiral", "Switchback", "Star", "Gem", "Flower Patch", "Halo",
            "Rainbow", "Ripples", "Smiley", "Funnel", "Diamonds", "Pinwheel", "Checkers",
            "Hourglass", "Crown"};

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
        boolean hit;
    }

    static final class Ball {
        float x, y, vx, vy;
        float slowFor;
        /** Where the ball has just been (x, y pairs, newest first), for the streak behind it. */
        final float[] trail = new float[28];
        int trailN;
    }

    /** A ball that touches nothing new for this long pops what it lit and drops on. */
    static final float NOTHING_NEW_SECONDS = 2.5f;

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
        if (b.x < BALL_R) {
            b.x = BALL_R;
            b.vx = Math.abs(b.vx) * 0.85f;
            touched = true;
        } else if (b.x > 1 - BALL_R) {
            b.x = 1 - BALL_R;
            b.vx = -Math.abs(b.vx) * 0.85f;
            touched = true;
        }
        if (b.y < BALL_R) {
            b.y = BALL_R;
            b.vy = Math.abs(b.vy) * 0.85f;
            touched = true;
        }
        for (int i = 0; i < pegs.size(); i++) {
            Peg p = pegs.get(i);
            float cx, cy, reach;
            if (p.brick) {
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
                reach = BALL_R + PEG_R;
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
            if (along < 0) {
                // Bricks are softer than pegs. A gentle touch doesn't bounce at all, so
                // the ball stays on a ramp and rolls along it.
                float bounce = p.brick ? BRICK_BOUNCE : PEG_BOUNCE;
                // Only bricks go dead under a gentle touch (that's what lets the ball roll
                // down a ramp); a peg always kicks the ball back.
                if (p.brick && -along < 0.2f) bounce = 0;
                b.vx -= (1 + bounce) * along * nx;
                b.vy -= (1 + bounce) * along * ny;
                if (p.brick) {
                    // Friction along the ramp, more while rolling than when bouncing, so
                    // a ball rocking in a dip settles down instead of swinging for ages.
                    float f = bounce == 0 ? 0.9965f : 0.9985f;
                    b.vx *= f;
                    b.vy *= f;
                }
            }
            touched = true;
            if (hits != null && !p.hit) hits.hit(p);
        }
        return touched;
    }

    // ---------- boards ----------

    /** Builds a board into out (cleared first). h is the board's height in widths. */
    static void build(int lvl, float h, Random rnd, List<Peg> out) {
        out.clear();
        int n = BOARD_NAMES.length;
        if (h >= 2.2f) {
            // A tall map is two patterns, one above the other: the level's own on top and
            // a different one underneath.
            float cut = 0.24f + (h - 0.44f) * 0.5f;
            pattern((lvl - 1) % n, new Builder(out, 0.24f, cut - 0.035f, 0));
            pattern((lvl - 1 + 7) % n, new Builder(out, cut + 0.035f, h - 0.2f, 1000));
        } else {
            pattern((lvl - 1) % n, new Builder(out, 0.24f, h - 0.2f, 0));
        }
        colour(lvl, rnd, out);
    }

    /** The name of the second pattern on a tall map. */
    static String lowerName(int lvl) {
        return BOARD_NAMES[(lvl - 1 + 7) % BOARD_NAMES.length];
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
            default:
                bd.crown();
                break;
        }
    }

    /** Colors: some to clear, a few green, and one bonus that moves every shot. */
    private static void colour(int lvl, Random rnd, List<Peg> out) {
        List<Peg> pool = new ArrayList<>(out);
        java.util.Collections.shuffle(pool, rnd);
        // Bigger maps carry more pegs to clear and more second-ball pegs.
        boolean big = out.size() > 330;
        int gold = Math.min(pool.size() - 6, Math.min(big ? 36 : 25, (big ? 26 : 18) + lvl));
        int wantGreen = big ? 4 : 2;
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
            if (p.kind == 0) blue.add(p);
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
                return (float) Math.hypot(x - p.x, y - p.y) - PEG_R;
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
        boolean peg(float x, float y, int chain) {
            if (x < 0.05f || x > 0.95f || y < top - 0.02f || y > bottom + 0.02f) return false;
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
        void fill(float x0, float x1, float y0, float y1, Region keep) {
            float rowGap = SPACING * 0.866f;
            int row = 0;
            for (float y = y0; y <= y1 + 1e-4f; y += rowGap, row++) {
                float off = (row % 2) * SPACING / 2f;
                for (float x = x0 + off; x <= x1 + 1e-4f; x += SPACING) {
                    if (keep == null || keep.in(x, y)) peg(x, y);
                }
            }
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

        // ---------- boards drawn in tight pegs ----------

        /** Three rings, each with openings in different places, loose pegs between. */
        void bullseye() {
            float r = Math.min(0.4f, span * 0.44f);
            arc(0.5f, mid, r, 115, 245, newChain());
            arc(0.5f, mid, r, -65, 65, newChain());
            arc(0.5f, mid, r * 0.72f, 20, 160, newChain());
            arc(0.5f, mid, r * 0.72f, 200, 340, newChain());
            arc(0.5f, mid, r * 0.44f, 110, 250, newChain());
            arc(0.5f, mid, r * 0.44f, -70, 70, newChain());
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
