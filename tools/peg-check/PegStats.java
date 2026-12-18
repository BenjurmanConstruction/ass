package app.easywake;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Plays whole three-ball games on every map with unaimed shots and reports where the ball
 * goes: how much of its time is spent near the walls, where it leaves, how many pegs and
 * reds a shot lights, and how often a map is cleared. For comparing physics changes.
 */
public class PegStats {
    static final int[] BIG = {85, 100, 115, 130};

    static int FROM = 1, TO = 30, STEP = 1;

    public static void main(String[] a) {
        if (a.length == 3) {
            FROM = Integer.parseInt(a[0]);
            TO = Integer.parseInt(a[1]);
            STEP = Integer.parseInt(a[2]);
        }
        float h = 3.0f;
        double side = 0, time = 0, pegsLit = 0, reds = 0, shots = 0, exitSide = 0, secs = 0;
        double redsAtStart = 0, redsLeft = 0;
        int games = 0, cleared = 0, stuckRules = 0, never = 0, pingPong = 0;
        int[] cols = new int[10];
        int[] big = new int[4];
        for (int lvl = FROM; lvl <= TO; lvl += STEP) {
            for (int g = 0; g < 6; g++) {
                List<PegBits.Peg> pegs = new ArrayList<>();
                PegBits.build(lvl, h, new Random(7 + g), pegs);
                Random r = new Random(100 + g * 31 + lvl);
                int start = 0;
                for (PegBits.Peg p : pegs) if (p.kind == 1) start++;
                redsAtStart += start;
                for (int shot = 0; shot < 3; shot++) {
                    float angle = (r.nextFloat() - 0.5f) * 2.2f;
                    PegBits.Ball b = new PegBits.Ball();
                    b.x = 0.5f + (float) Math.sin(angle) * 0.05f;
                    b.y = 0.1f + (float) Math.cos(angle) * 0.05f;
                    b.vx = (float) Math.sin(angle);
                    b.vy = (float) Math.cos(angle);
                    final int[] hits = {0, 0};
                    final float[] shotT = {0};
                    PegBits.rearm(pegs);
                    float quiet = 0, slow = 0;
                    boolean out = false;
                    for (int step = 0; step < 150000; step++) {
                        final int before = hits[0];
                        PegBits.animate(pegs, (float) secs);
                        shotT[0] += 0.002f;
                        PegBits.expire(pegs, shotT[0], null);
                        PegBits.step(b, pegs, 0.002f, new PegBits.Hits() {
                            public void hit(PegBits.Peg p) {
                                if (p.bumper) return;
                                p.hit = true;
                                p.litAt = shotT[0];
                                hits[0]++;
                                if (p.kind == 1) hits[1]++;
                            }
                        });
                        pingPong = Math.max(pingPong, b.bumperRun);
                        quiet = hits[0] > before ? 0 : quiet + 0.002f;
                        float sp = (float) Math.hypot(b.vx, b.vy);
                        slow = sp < 0.12f ? slow + 0.002f : 0;
                        if (quiet > PegBits.NOTHING_NEW_SECONDS || slow > 1.1f) {
                            PegBits.clear(pegs);
                            quiet = 0;
                            slow = 0;
                            stuckRules++;
                        }
                        time++;
                        secs += 0.002;
                        if (b.x < 0.12f || b.x > 0.88f) side++;
                        cols[Math.max(0, Math.min(9, (int) (b.x * 10)))]++;
                        if (b.y > h) {
                            out = true;
                            break;
                        }
                    }
                    if (!out) never++;
                    if (b.x < 0.15f || b.x > 0.85f) exitSide++;
                    pegsLit += hits[0];
                    for (int k = 0; k < 4; k++) if (hits[0] >= BIG[k]) big[k]++;
                    reds += hits[1];
                    shots++;
                    PegBits.clear(pegs);
                }
                int left = 0;
                for (PegBits.Peg p : pegs) if (p.kind == 1) left++;
                redsLeft += left;
                games++;
                if (left == 0) cleared++;
            }
        }
        System.out.printf("games %d, shots %.0f, never out %d, unstick rules %d%n", games, shots, never, stuckRules);
        System.out.printf("time within 12%% of a wall: %.1f%% (even spread would be 24%%)%n", 100 * side / time);
        System.out.printf("leaves within 15%% of a wall: %.1f%% (even would be 30%%)%n", 100 * exitSide / shots);
        StringBuilder sb = new StringBuilder("time by tenth of the width: ");
        for (int c : cols) sb.append(String.format("%.0f ", 100.0 * c / time));
        System.out.println(sb);
        System.out.printf("pegs a shot %.1f, reds a shot %.2f, seconds a shot %.1f%n", pegsLit / shots, reds / shots, secs / shots);
        System.out.printf("shots lighting 85 / 100 / 115 / 130 pegs or more: %.0f%% %.0f%% %.0f%% %.0f%%%n",
                100 * big[0] / shots, 100 * big[1] / shots, 100 * big[2] / shots, 100 * big[3] / shots);
        System.out.printf("most bumper kicks in a row: %d%n", pingPong);
        System.out.printf("reds at start %.1f, left after 3 balls %.1f, maps cleared %d of %d%n", redsAtStart / games, redsLeft / games, cleared, games);
    }
}
