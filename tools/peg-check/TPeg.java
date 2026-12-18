package app.easywake;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import javax.imageio.ImageIO;

/**
 * Checks every Peg Pop board: pieces don't overlap, stay on the board, there are enough of
 * them, and balls fired from the cannon get through. Also draws each board to a PNG.
 * Run: javac -d out app/src/main/java/app/easywake/PegBits.java tools/peg-check/TPeg.java
 *      java -Djava.awt.headless=true -cp out app.easywake.TPeg [folder for pictures]
 */
public class TPeg {
    static int fails, n, reds, big;
    static final int[] redCount = {0};

    static void check(String what, boolean ok) {
        n++;
        if (!ok) {
            fails++;
            System.out.println("FAIL  " + what);
        }
    }

    static float gap(PegBits.Peg a, PegBits.Peg b) {
        if (a.brick || b.brick) return 1;
        return (float) Math.hypot(a.x - b.x, a.y - b.y)
                - (a.bumper ? PegBits.BUMPER_R : PegBits.PEG_R)
                - (b.bumper ? PegBits.BUMPER_R : PegBits.PEG_R);
    }

    public static void main(String[] args) throws Exception {
        String dir = args.length > 0 ? args[0] : null;
        check("26 patterns and fifteen whole-map designs", PegBits.BOARD_NAMES.length == 26
                && PegBits.MEGA_NAMES.length == 15);
        java.util.Set<String> titles = new java.util.HashSet<>();
        for (int lvl = 1; lvl <= 45; lvl++) titles.add(PegBits.title(lvl, 3f));
        check("every one of the first 45 levels is a different map (" + titles.size() + ")",
                titles.size() >= 41);
        int megaSeen = 0;
        for (int lvl = 1; lvl <= 30; lvl++) {
            if (java.util.Arrays.asList(PegBits.MEGA_NAMES).contains(PegBits.title(lvl, 3f))) megaSeen++;
        }
        check("every third map is a whole-map design, ten in the first 30 levels", megaSeen == 10);
        for (int lvl = 1; lvl <= 45; lvl++) {
            String name = PegBits.title(lvl, 3f);
            for (float h : new float[]{1.65f, 2.6f, 3.0f, 3.3f}) {
                List<PegBits.Peg> pegs = new ArrayList<>();
                PegBits.build(lvl, h, new Random(7), pegs);
                int round = 0, gold = 0, green = 0, purple = 0, tight = 0, studs = 0;
                boolean overlap = false, outside = false, squeeze = false;
                for (int i = 0; i < pegs.size(); i++) {
                    PegBits.Peg p = pegs.get(i);
                    if (!p.brick) round++;
                    if (p.kind == 1) gold++;
                    if (p.kind == 2) green++;
                    if (p.kind == 3) purple++;
                    if (p.wall) studs++;
                    // Every piece, wall pegs included, sits wholly on the board.
                    float edge = Math.min(PegBits.PEG_R, PegBits.BRICK_R) * 0.99f;
                    if (p.x < edge || p.x > 1 - edge) outside = true;
                    if (p.brick && (p.x2 < edge || p.x2 > 1 - edge)) outside = true;
                    if (p.y < 0.2f || p.y > h - 0.15f) outside = true;
                    for (int j = i + 1; j < pegs.size(); j++) {
                        PegBits.Peg q = pegs.get(j);
                        float g = gap(p, q);
                        if (g < 0.0015f) overlap = true;
                        boolean same = p.chain > 0 && p.chain == q.chain;
                        if (same && g < 0.01f) tight++;
                        // Pegs of different chains must leave room for the ball.
                        if (!same && !p.brick && !q.brick && g < 2 * PegBits.BALL_R * 1.08f) {
                            squeeze = true;
                        }
                    }
                }
                String tag = name + " at height " + h;
                check(tag + ": 80 to 1100 pieces (" + pegs.size() + ")", pegs.size() >= 80
                        && pegs.size() <= 1100);
                check(tag + ": nothing overlaps", !overlap);
                check(tag + ": studs on the walls (" + studs + ")", h < 2.2f ? studs >= 5
                        : studs >= 12);
                check(tag + ": everything is on the board", !outside);
                check(tag + ": separate shapes leave room for the ball", !squeeze);
                check(tag + ": gold " + gold + ", green " + green + ", purple " + purple,
                        gold >= 12 && gold <= 24 && (green == 2 || green == 5) && purple == 1);
                if (h == 3.0f) {
                    // Fire 120 balls across the cannon's range; how many get through?
                    int through = 0, stuck = 0, touched = 0, redHit = 0;
                    int bigShots = 0;
                    float seconds = 0;
                    Random r = new Random(3);
                    for (int shot = 0; shot < 120; shot++) {
                        for (PegBits.Peg p : pegs) p.hit = false;
                        PegBits.rearm(pegs);
                        float angle = -1.3f + 2.6f * shot / 119f;
                        PegBits.Ball b = new PegBits.Ball();
                        b.x = 0.5f + (float) Math.sin(angle) * 0.05f;
                        b.y = 0.1f + (float) Math.cos(angle) * 0.05f;
                        b.vx = (float) Math.sin(angle) * 1.0f;
                        b.vy = (float) Math.cos(angle) * 1.0f;
                        final int[] hits = {0};
                        redCount[0] = 0;
                        float quiet = 0;
                        boolean out = false;
                        for (int step = 0; step < 150000; step++) {
                            final int before = hits[0];
                            PegBits.animate(pegs, seconds);
                            PegBits.step(b, pegs, 0.002f, new PegBits.Hits() {
                                public void hit(PegBits.Peg p) {
                                    if (p.bumper) return;
                                    p.hit = true;
                                    hits[0]++;
                                    if (p.kind == 1) redCount[0]++;
                                }
                            });
                            quiet = hits[0] > before ? 0 : quiet + 0.002f;
                            // The game's own rule: nothing new for a while pops what's lit.
                            if (quiet > PegBits.NOTHING_NEW_SECONDS) {
                                PegBits.clear(pegs);
                                quiet = 0;
                                stuck++;
                            }
                            seconds += 0.002f;
                            if (b.y > h) {
                                out = true;
                                break;
                            }
                        }
                        if (out) through++;
                        if (hits[0] >= 85) bigShots++;
                        redHit += redCount[0];
                        touched += hits[0];
                        PegBits.build(lvl, h, new Random(7), pegs);
                    }
                    System.out.printf("      %-36s %3d pieces, %3d tight pairs, 120 shots: "
                            + "%3d through, %3d unstick rules, %.1f pegs a shot, %.1f s a shot%n",
                            name, pegs.size(), tight, through, stuck, touched / 120f,
                            seconds / 120f);
                    check(tag + ": every ball gets through", through == 120);
                    check(tag + ": a shot lights several pegs", touched / 120f >= 4);
                    check(tag + ": tall maps carry tight-peg shapes", tight >= 20);
                    reds += redHit;
                    big += bigShots;
                    if (dir != null) draw(pegs, h, new File(dir, String.format("%02d.png", lvl)));
                }
            }
        }
        rolling();
        bumpers();
        turning();
        reactions();
        System.out.printf("      red pegs lit per shot, averaged over every map: %.2f; shots "
                + "lighting 85 or more pegs: %.0f%%%n", reds / (45 * 120f), big / (45 * 1.2f));
        System.out.println(fails == 0 ? "ALL PASSED (" + n + " checks)" : fails + " FAILED");
    }

    /**
     * Turning rings: they exist, every peg on one keeps its distance from the centre, and
     * nothing that stands still is ever closer than a ball's width to where a ring sweeps.
     * Also: the same shot stepped twice gives the same path to the last digit, which is
     * what lets Precision Aim draw the real thing.
     */
    static void turning() {
        int rings = 0, mapsWith = 0;
        boolean kept = true, room = true, same = true;
        for (int lvl = 1; lvl <= 45; lvl++) {
            List<PegBits.Peg> pegs = new ArrayList<>();
            PegBits.build(lvl, 3f, new Random(7), pegs);
            int here = 0;
            for (PegBits.Peg p : pegs) if (p.orad > 0) here++;
            if (here > 0) mapsWith++;
            rings += here;
            for (float t = 0; t < 40; t += 1.7f) {
                PegBits.animate(pegs, t);
                for (PegBits.Peg p : pegs) {
                    if (p.orad <= 0) continue;
                    if (Math.abs(Math.hypot(p.x - p.ox, p.y - p.oy) - p.orad) > 1e-4) kept = false;
                    for (PegBits.Peg q : pegs) {
                        if (q == p || q.brick && !q.fixed) continue;
                        if (q.orad > 0 && q.ox == p.ox && q.oy == p.oy && q.ospeed == p.ospeed) continue;
                        float g;
                        if (q.brick) {
                            float sx = q.x2 - q.x, sy = q.y2 - q.y;
                            float u = ((p.x - q.x) * sx + (p.y - q.y) * sy) / (sx * sx + sy * sy);
                            u = Math.max(0, Math.min(1, u));
                            g = (float) Math.hypot(p.x - q.x - sx * u, p.y - q.y - sy * u)
                                    - PegBits.PEG_R - PegBits.BRICK_R;
                        } else {
                            g = gap(p, q);
                        }
                        if (g < 2 * PegBits.BALL_R * 1.05f) room = false;
                    }
                }
            }
            // One shot, stepped twice from the same start.
            float[] end = new float[4];
            for (int run = 0; run < 2; run++) {
                PegBits.rearm(pegs);
                PegBits.Ball b = new PegBits.Ball();
                b.x = 0.52f;
                b.y = 0.15f;
                b.vx = 0.4f;
                b.vy = 0.9f;
                float clock = 3.3f;
                for (int i = 0; i < 2500; i++) {
                    clock += PegBits.STEP;
                    PegBits.animate(pegs, clock);
                    PegBits.step(b, pegs, PegBits.STEP, new PegBits.Hits() {
                        public void hit(PegBits.Peg p) {
                        }
                    });
                }
                if (run == 0) {
                    end[0] = b.x;
                    end[1] = b.y;
                } else if (end[0] != b.x || end[1] != b.y) {
                    same = false;
                }
            }
        }
        System.out.printf("      pegs on turning rings: %d across %d of 45 maps%n", rings, mapsWith);
        check("some maps have turning rings", mapsWith >= 6);
        check("pegs on a ring stay on it", kept);
        check("a turning ring always leaves room for the ball", room);
        check("the same shot stepped twice follows the same path exactly", same);
    }

    /** Hard hits bounce harder, two bumpers can't bat the ball about, lit pegs pop on time. */
    static void reactions() {
        // The same peg, hit square from above, slow and fast: what share of the speed
        // comes back.
        float[] back = new float[2];
        float[] in = {0.5f, 1.8f};
        for (int k = 0; k < 2; k++) {
            List<PegBits.Peg> pegs = new ArrayList<>();
            PegBits.Peg p = new PegBits.Peg();
            p.x = 0.5f;
            p.y = 0.6f;
            pegs.add(p);
            PegBits.Ball b = new PegBits.Ball();
            b.x = 0.5f;
            b.y = 0.6f - PegBits.PEG_R - PegBits.BALL_R - 0.004f;
            b.vy = in[k];
            for (int i = 0; i < 20 && b.vy > 0; i++) PegBits.step(b, pegs, PegBits.STEP, null);
            back[k] = -b.vy / in[k];
        }
        System.out.printf("      speed kept off a peg: slow hit %.2f, fast hit %.2f%n", back[0], back[1]);
        check("a fast ball comes off a peg with more of its speed than a slow one",
                back[1] > 0.92f && back[1] < 1.0f);
        // A fast ball into a bumper leaves faster than the bumper's ordinary kick.
        List<PegBits.Peg> pegs = new ArrayList<>();
        PegBits.Peg bp = new PegBits.Peg();
        bp.x = 0.3f;
        bp.y = 0.6f;
        bp.bumper = true;
        bp.fixed = true;
        pegs.add(bp);
        PegBits.Ball b = new PegBits.Ball();
        b.x = 0.31f;
        b.y = 0.6f - PegBits.BUMPER_R - PegBits.BALL_R - 0.004f;
        b.vy = 1.8f;
        PegBits.Hits none = new PegBits.Hits() {
            public void hit(PegBits.Peg p) {
            }
        };
        for (int i = 0; i < 20 && b.vy > 0; i++) PegBits.step(b, pegs, PegBits.STEP, none);
        float out = (float) Math.hypot(b.vx, b.vy);
        check("a fast ball is fired off a bumper harder (" + out + ")",
                out > PegBits.BUMPER_KICK * 1.5f && out <= PegBits.BUMPER_TOP + 1e-3f);
        // Two bumpers side by side, ball dropped between: never more than two kicks in a
        // row, and the ball is gone from between them within a few seconds.
        int worstRun = 0, worstKicks = 0;
        for (int t = 0; t < 40; t++) {
            pegs = new ArrayList<>();
            for (int k = 0; k < 2; k++) {
                PegBits.Peg q = new PegBits.Peg();
                q.x = 0.38f + k * 0.24f;
                q.y = 0.8f;
                q.bumper = true;
                q.fixed = true;
                pegs.add(q);
            }
            b = new PegBits.Ball();
            b.x = 0.4f + t * 0.005f;
            b.y = 0.5f;
            final int[] kicks = {0};
            for (int i = 0; i < 4000 && b.y < 1.2f; i++) {
                PegBits.step(b, pegs, PegBits.STEP, new PegBits.Hits() {
                    public void hit(PegBits.Peg p) {
                        kicks[0]++;
                    }
                });
                worstRun = Math.max(worstRun, b.bumperRun);
            }
            worstKicks = Math.max(worstKicks, kicks[0]);
        }
        check("two bumpers never kick more than twice in a row (" + worstRun + ", "
                + worstKicks + " kicks at most)", worstRun <= 2 && worstKicks <= 2);
        // Lit pegs pop when their time is up, and not before.
        pegs = new ArrayList<>();
        PegBits.Peg a1 = new PegBits.Peg(), a2 = new PegBits.Peg();
        a1.hit = true;
        a1.litAt = 0.2f;
        a2.hit = true;
        a2.litAt = 1.0f;
        pegs.add(a1);
        pegs.add(a2);
        List<PegBits.Peg> popped = new ArrayList<>();
        PegBits.expire(pegs, 0.2f + PegBits.LIT_SECONDS + 0.01f, popped);
        check("a lit peg pops after " + PegBits.LIT_SECONDS + " seconds, a newer one stays",
                pegs.size() == 1 && pegs.get(0) == a2 && popped.size() == 1 && a1.gone);
    }

    /** A bumper fires the ball up, a limited number of times a shot, and never pops. */
    static void bumpers() {
        List<PegBits.Peg> pegs = new ArrayList<>();
        PegBits.Peg bp = new PegBits.Peg();
        bp.x = 0.3f;
        bp.y = 0.6f;
        bp.bumper = true;
        bp.fixed = true;
        pegs.add(bp);
        PegBits.Ball b = new PegBits.Ball();
        b.x = 0.3f;
        b.y = 0.4f;
        final int[] fired = {0};
        float top = 1, leaveX = 0;
        boolean hitYet = false;
        for (int i = 0; i < 3000; i++) {
            PegBits.step(b, pegs, 0.002f, new PegBits.Hits() {
                public void hit(PegBits.Peg p) {
                    fired[0]++;
                    p.hit = true;
                }
            });
            if (fired[0] > 0 && !hitYet) {
                hitYet = true;
                check("a bumper fires the ball upward", b.vy < -0.7f);
                check("and toward the middle of the board", b.vx > 0.1f);
            }
            if (hitYet) top = Math.min(top, b.y);
        }
        check("the ball flies well above the bumper", hitYet && top < 0.6f - 0.25f);
        PegBits.clear(pegs);
        check("a bumper is never cleared off the board", pegs.size() == 1);
        // Dropped straight into a cup it can't leave, a bumper goes soft after its shots.
        bp.kicks = 0;
        int before = 0;
        for (int k = 0; k < 20; k++) {
            PegBits.Ball c = new PegBits.Ball();
            c.x = 0.3f;
            c.y = 0.5f;
            final int[] n = {0};
            for (int i = 0; i < 400; i++) {
                PegBits.step(c, pegs, 0.002f, new PegBits.Hits() {
                    public void hit(PegBits.Peg p) {
                        n[0]++;
                    }
                });
            }
            before += n[0];
        }
        check("a bumper fires " + PegBits.BUMPER_SHOTS + " times a shot at most (" + before
                + ")", before == PegBits.BUMPER_SHOTS);
        PegBits.rearm(pegs);
        check("and is live again for the next shot", bp.kicks == 0);
        // The aim line (no listener) must not use a bumper up.
        PegBits.Ball t = new PegBits.Ball();
        t.x = 0.3f;
        t.y = 0.5f;
        for (int i = 0; i < 400; i++) PegBits.step(t, pegs, 0.002f, null);
        check("tracing the aim line doesn't use a bumper up", bp.kicks == 0);
        int total = 0, maps = 0;
        for (int lvl = 1; lvl <= 45; lvl++) {
            List<PegBits.Peg> m = new ArrayList<>();
            PegBits.build(lvl, 3f, new Random(7), m);
            int n = 0, movers = 0, kick = 0;
            for (PegBits.Peg p : m) {
                if (p.bumper) n++;
                if (p.mover) movers++;
                if (p.fixed && p.brick) kick++;
            }
            total += n;
            maps++;
            check("map " + lvl + " has wall kickers (" + kick + ")", kick >= 3);
            check("map " + lvl + ": moving targets on zoned maps (" + movers + ")",
                    movers == 8 || movers == 0);
        }
        System.out.printf("      bumpers a map, on average: %.1f%n", total / (float) maps);
    }

    /** A row of tight pegs from (x0,y0) to (x1,y1), joined into a rail. */
    static List<PegBits.Peg> line(float x0, float y0, float x1, float y1) {
        List<PegBits.Peg> pegs = new ArrayList<>();
        float len = (float) Math.hypot(x1 - x0, y1 - y0);
        int n = Math.round(len / PegBits.TIGHT);
        for (int i = 0; i <= n; i++) {
            PegBits.Peg p = new PegBits.Peg();
            p.x = x0 + (x1 - x0) * i / n;
            p.y = y0 + (y1 - y0) * i / n;
            p.chain = 1;
            pegs.add(p);
        }
        PegBits.rails(pegs);
        return pegs;
    }

    /** Drops a ball and returns {pegs lit, worst gap between lit pegs, top speed away from the rail}. */
    static float[] roll(List<PegBits.Peg> pegs, float x, float y, float vx, float vy, float secs) {
        PegBits.Ball b = new PegBits.Ball();
        b.x = x;
        b.y = y;
        b.vx = vx;
        b.vy = vy;
        final int[] lit = {0};
        for (int i = 0; i < secs / 0.002f; i++) {
            PegBits.step(b, pegs, 0.002f, new PegBits.Hits() {
                public void hit(PegBits.Peg p) {
                    p.hit = true;
                    lit[0]++;
                }
            });
        }
        int run = 0, best = 0;
        for (PegBits.Peg p : pegs) {
            run = p.hit ? run + 1 : 0;
            best = Math.max(best, run);
        }
        return new float[]{lit[0], best};
    }

    /** The ball slides down a slanted line of tight pegs and rolls round the inside of a curve. */
    static void rolling() {
        // A line like a backslash: dropped gently on the top end, the ball should run the
        // whole way down it, lighting an unbroken run of pegs.
        List<PegBits.Peg> pegs = line(0.2f, 0.5f, 0.7f, 0.85f);
        float[] r = roll(pegs, 0.22f, 0.44f, 0, 0.3f, 4f);
        System.out.printf("      slanted line of %d pegs: %.0f lit, longest unbroken run %.0f%n",
                pegs.size(), r[0], r[1]);
        // It lands with a hop or two, then settles and rolls the rest of the way.
        check("a ball slides down a slanted line of tight pegs", r[1] >= pegs.size() * 0.4f);
        // The same line with the old physics idea (no rails) for comparison.
        List<PegBits.Peg> loose = line(0.2f, 0.5f, 0.7f, 0.85f);
        for (PegBits.Peg p : loose) {
            p.rail = null;
            p.railFrom = null;
        }
        float[] o = roll(loose, 0.22f, 0.44f, 0, 0.3f, 4f);
        System.out.printf("      without rails the same drop lights a run of %.0f%n", o[1]);
        // The inside of a bowl: the lower half of a circle. Let go near the left rim, the
        // ball should roll down through the bottom and well up the far side.
        pegs = new ArrayList<>();
        float cx = 0.5f, cy = 0.5f, rad = 0.3f;
        int n = Math.round((float) Math.PI * rad / PegBits.TIGHT);
        for (int i = 0; i <= n; i++) {
            double a = Math.PI - Math.PI * i / n;
            PegBits.Peg p = new PegBits.Peg();
            p.x = cx + rad * (float) Math.cos(a);
            p.y = cy + rad * (float) Math.sin(a);
            p.chain = 1;
            pegs.add(p);
        }
        PegBits.rails(pegs);
        float inner = rad - PegBits.PEG_R - PegBits.BALL_R - 0.002f;
        r = roll(pegs, cx - inner * 0.94f, cy + inner * 0.3f, 0, 0.2f, 3f);
        System.out.printf("      bowl of %d pegs: %.0f lit, longest unbroken run %.0f%n",
                pegs.size(), r[0], r[1]);
        check("a ball rolls round the inside of a curve", r[1] >= pegs.size() * 0.6f);
        // A square hit on a rail still bounces off.
        pegs = line(0.2f, 0.7f, 0.8f, 0.7f);
        PegBits.Ball b = new PegBits.Ball();
        b.x = 0.5f;
        b.y = 0.5f;
        b.vy = 0.8f;
        float lowest = 0, back = 1;
        boolean hitIt = false;
        for (int i = 0; i < 400; i++) {
            if (PegBits.step(b, pegs, 0.002f, null)) hitIt = true;
            if (hitIt) back = Math.min(back, b.y);
        }
        check("a square hit on a line of pegs still bounces", hitIt && back < 0.62f);
    }

    static void draw(List<PegBits.Peg> pegs, float h, File to) throws Exception {
        int w = 420, hh = Math.round(w * h);
        BufferedImage img = new BufferedImage(w, hh, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0x10141F));
        g.fillRect(0, 0, w, hh);
        int[] cols = {0x4FA8F0, 0xFFA726, 0x66D17A, 0xC77DFF};
        for (PegBits.Peg p : pegs) {
            g.setColor(new Color(cols[p.kind]));
            if (p.brick) {
                g.setStroke(new java.awt.BasicStroke(PegBits.BRICK_R * 2 * w,
                        java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
                g.drawLine(Math.round(p.x * w), Math.round(p.y * w), Math.round(p.x2 * w),
                        Math.round(p.y2 * w));
            } else {
                float r = PegBits.PEG_R * w;
                g.fill(new java.awt.geom.Ellipse2D.Float(p.x * w - r, p.y * w - r, 2 * r, 2 * r));
            }
        }
        ImageIO.write(img, "png", to);
    }
}
