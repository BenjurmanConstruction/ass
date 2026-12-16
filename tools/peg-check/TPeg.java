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
        return (float) Math.hypot(a.x - b.x, a.y - b.y) - 2 * PegBits.PEG_R;
    }

    public static void main(String[] args) throws Exception {
        String dir = args.length > 0 ? args[0] : null;
        check("26 patterns and ten whole-map designs", PegBits.BOARD_NAMES.length == 26
                && PegBits.MEGA_NAMES.length == 10);
        java.util.Set<String> titles = new java.util.HashSet<>();
        for (int lvl = 1; lvl <= 39; lvl++) titles.add(PegBits.title(lvl, 3f));
        check("36 different maps in the first 39 levels", titles.size() == 36);
        int megaSeen = 0;
        for (int lvl = 1; lvl <= 30; lvl++) {
            if (java.util.Arrays.asList(PegBits.MEGA_NAMES).contains(PegBits.title(lvl, 3f))) megaSeen++;
        }
        check("every third map is a whole-map design, all ten in 30 levels", megaSeen == 10);
        for (int lvl = 1; lvl <= 39; lvl++) {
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
                    float edge = PegBits.PEG_R + 0.004f;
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
                check(tag + ": 100 to 1100 pieces (" + pegs.size() + ")", pegs.size() >= 100
                        && pegs.size() <= 1100);
                check(tag + ": nothing overlaps", !overlap);
                check(tag + ": studs on the walls (" + studs + ")", h < 2.2f ? studs >= 5
                        : studs >= 12);
                check(tag + ": everything is on the board", !outside);
                check(tag + ": separate shapes leave room for the ball", !squeeze);
                check(tag + ": gold " + gold + ", green " + green + ", purple " + purple,
                        gold >= 6 && gold <= 20 && (green == 2 || green == 5) && purple == 1);
                if (h == 3.0f) {
                    // Fire 120 balls across the cannon's range; how many get through?
                    int through = 0, stuck = 0, touched = 0, redHit = 0;
                    int bigShots = 0;
                    float seconds = 0;
                    Random r = new Random(3);
                    for (int shot = 0; shot < 120; shot++) {
                        for (PegBits.Peg p : pegs) p.hit = false;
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
                            PegBits.step(b, pegs, 0.002f, new PegBits.Hits() {
                                public void hit(PegBits.Peg p) {
                                    p.hit = true;
                                    hits[0]++;
                                    if (p.kind == 1) redCount[0]++;
                                }
                            });
                            quiet = hits[0] > before ? 0 : quiet + 0.002f;
                            // The game's own rule: nothing new for a while pops what's lit.
                            if (quiet > PegBits.NOTHING_NEW_SECONDS) {
                                pegs.removeIf(p -> p.hit);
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
        System.out.printf("      red pegs lit per shot, averaged over every map: %.2f; shots "
                + "lighting 85 or more pegs: %.0f%%%n", reds / (39 * 120f), big / (39 * 1.2f));
        System.out.println(fails == 0 ? "ALL PASSED (" + n + " checks)" : fails + " FAILED");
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
