package app.easywake;

import java.util.Random;

/**
 * Off-phone checks for the classic slots: prints each machine's exact payback, hit rate
 * and top-award odds, checks them against long simulated play, and checks the pay rules.
 * Compile with ClassicSlotMath.java alone.
 */
public class TClassic {
    static int fails;

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
        if (!ok) fails++;
    }

    public static void main(String[] a) {
        Random r = new Random(7);
        for (ClassicSlotMath.Machine m : ClassicSlotMath.MACHINES) {
            m.solve();
            System.out.printf("%-20s %d line(s)  payback %.2f%% / %.2f%% / %.2f%%  hit %.1f%%  "
                            + "top 1 in %,.0f  bonus 1 in %,.0f%n", m.name, m.lines,
                    m.rtp[0] * 100, m.rtp[1] * 100, m.rtp[2] * 100, m.hit * 100, m.topOdds,
                    m.bonusOdds);
            check(m.name + ": payback at max coins is between 94% and 98%",
                    m.rtp[2] > 0.94 && m.rtp[2] < 0.98);
            check(m.name + ": fewer coins never pays back more", m.rtp[0] <= m.rtp[2] + 1e-9);
            check(m.name + ": hits often enough to be fun (over 12%)", m.hit > 0.12);
            for (int reel = 0; reel < 3; reel++) {
                check(m.name + ": reel " + (reel + 1) + " has a weight for every stop",
                        m.strip[reel].length == m.weight[reel].length);
            }
            // Play it for real, free spins and all, and compare with the worked-out figure.
            long bet = 0, won = 0;
            int spins = a.length > 0 ? 24000000 : 6000000;
            for (int i = 0; i < spins; i++) {
                bet += 3L * m.lines;
                ClassicSlotMath.Spin s = ClassicSlotMath.spin(m, r, m.lines, 3, 1);
                won += s.total;
                int free = s.bonus ? m.freeSpins : 0;
                while (free > 0) {
                    free--;
                    ClassicSlotMath.Spin f = ClassicSlotMath.spin(m, r, m.lines, 3, m.freeMult);
                    won += f.total;
                    if (f.bonus) free += m.freeSpins;
                }
            }
            double sim = won / (double) bet;
            System.out.printf("      simulated %.2f%% over %,d spins%n", sim * 100, spins);
            check(m.name + ": simulated play agrees with the worked-out payback",
                    Math.abs(sim - m.rtp[2]) < 0.02);
        }

        // ---- the pay rules, on the 3X machine
        ClassicSlotMath.Machine t = ClassicSlotMath.MACHINES[2];
        int W = ClassicSlotMath.WILD, B1 = ClassicSlotMath.BAR1, B2 = ClassicSlotMath.BAR2,
                B3 = ClassicSlotMath.BAR3, S = ClassicSlotMath.SEVEN, C = ClassicSlotMath.CHERRY,
                X = ClassicSlotMath.BLANK;
        check("three sevens pay 80 a coin", ClassicSlotMath.linePay(t, S, S, S, 1) == 80
                && ClassicSlotMath.linePay(t, S, S, S, 3) == 240);
        check("one wild triples it", ClassicSlotMath.linePay(t, S, W, S, 1) == 240);
        check("two wilds make it nine times", ClassicSlotMath.linePay(t, W, S, W, 1) == 720);
        check("three wilds pay the top award, bigger per coin at max bet",
                ClassicSlotMath.linePay(t, W, W, W, 1) == 1000
                        && ClassicSlotMath.linePay(t, W, W, W, 3) == 4000);
        check("mixed bars pay 5", ClassicSlotMath.linePay(t, B1, B3, B2, 1) == 5);
        check("mixed bars with a wild pay 15", ClassicSlotMath.linePay(t, B1, W, B2, 1) == 15);
        check("a blank breaks a bar line", ClassicSlotMath.linePay(t, B1, X, B1, 1) == 0);
        check("one cherry pays 2 even with blanks", ClassicSlotMath.linePay(t, X, C, X, 1) == 2);
        check("two cherries pay 5", ClassicSlotMath.linePay(t, C, X, C, 1) == 5);
        check("cherry and a wild: two cherries, tripled", ClassicSlotMath.linePay(t, C, W, X, 1) == 15);
        check("a lone wild pays 2, two pay 10", ClassicSlotMath.linePay(t, X, W, X, 1) == 2
                && ClassicSlotMath.linePay(t, W, X, W, 1) == 10);
        check("nothing pays nothing", ClassicSlotMath.linePay(t, B1, S, C + 14, 1) == 0
                && ClassicSlotMath.linePay(t, X, X, X, 1) == 0);
        ClassicSlotMath.Machine rwb = ClassicSlotMath.MACHINES[0];
        int SW = ClassicSlotMath.SEVEN_W, SB = ClassicSlotMath.SEVEN_B;
        check("red-white-blue in order is the top award", ClassicSlotMath.linePay(rwb, S, SW, SB, 3) == 10000);
        check("the same sevens out of order pay as mixed sevens",
                ClassicSlotMath.linePay(rwb, SB, SW, S, 1) == rwb.anySeven);
        System.out.println(fails == 0 ? "\nALL PASSED" : "\n" + fails + " FAILED");
        if (fails > 0) System.exit(1);
    }
}
