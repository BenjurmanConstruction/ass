package app.easywake;

/** Off-phone checks for the heat map's layout and sums. */
public class TTreemap {
    static int fails, n;

    static void check(String what, boolean ok) {
        n++;
        if (!ok) {
            fails++;
            System.out.println("FAIL  " + what);
        }
    }

    public static void main(String[] a) {
        double[] w = {6, 6, 4, 3, 2, 2, 1, 0};
        float[][] r = Treemap.layout(w, 10, 20, 600, 400);
        double area = 0, total = 24;
        boolean inside = true, sized = true;
        for (int i = 0; i < w.length; i++) {
            double ar = (r[i][2] - r[i][0]) * (double) (r[i][3] - r[i][1]);
            area += ar;
            if (w[i] > 0 && (r[i][0] < 10 - 0.01 || r[i][1] < 20 - 0.01 || r[i][2] > 610.01 || r[i][3] > 420.01)) inside = false;
            if (Math.abs(ar - w[i] / total * 240000) > 2) sized = false;
        }
        check("tiles fill the box exactly", Math.abs(area - 240000) < 5);
        check("tiles stay inside the box", inside);
        check("each tile's area matches its weight", sized);
        check("zero weight gets no tile", r[7][2] - r[7][0] == 0);
        boolean overlap = false;
        for (int i = 0; i < 7; i++) for (int j = i + 1; j < 7; j++) {
            float ox = Math.min(r[i][2], r[j][2]) - Math.max(r[i][0], r[j][0]);
            float oy = Math.min(r[i][3], r[j][3]) - Math.max(r[i][1], r[j][1]);
            if (ox > 0.01 && oy > 0.01) overlap = true;
        }
        check("no two tiles overlap", !overlap);
        double[] eq = new double[76];
        java.util.Arrays.fill(eq, 1);
        float[][] e = Treemap.layout(eq, 0, 0, 400, 300);
        double worst = 1;
        for (float[] t : e) {
            double tw = t[2] - t[0], th = t[3] - t[1];
            worst = Math.max(worst, Math.max(tw / th, th / tw));
        }
        check("76 equal tiles come out near square (worst " + String.format("%.2f", worst) + ")", worst < 2.2);
        check("nothing to lay out: no crash", Treemap.layout(new double[0], 0, 0, 10, 10).length == 0
                && Treemap.layout(new double[]{0, 0}, 0, 0, 10, 10)[0][2] == 0);

        check("503 companies, 11 sectors, no repeats", Sp500.ALL.length == 503
                && Sp500.SECTOR.length == 11
                && new java.util.HashSet<>(java.util.Arrays.asList(Sp500.ALL)).size() == 503);
        int tech = 0;
        boolean nvda = false, brk = false;
        for (int i = 0; i < Sp500.ALL.length; i++) {
            if (Sp500.SECTOR_OF[i] == 0) tech++;
            if (Sp500.ALL[i].equals("NVDA") && Sp500.SECTOR_OF[i] == 0) nvda = true;
            if (Sp500.ALL[i].equals("BRK-B") && Sp500.SECTOR_OF[i] == 3) brk = true;
        }
        check("NVDA is in tech, BRK-B in finance with a dash", nvda && brk && tech == 76);

        double[] c = new double[30];
        for (int i = 0; i < 30; i++) c[i] = 100 + i;
        check("changes", Math.abs(Heat.change(c, Heat.DAY) - (129.0 / 128 - 1) * 100) < 1e-9
                && Math.abs(Heat.change(c, Heat.WEEK) - (129.0 / 124 - 1) * 100) < 1e-9
                && Math.abs(Heat.change(c, Heat.MONTH) - (129.0 / 108 - 1) * 100) < 1e-9
                && Double.isNaN(Heat.change(null, 0)) && Double.isNaN(Heat.change(new double[1], 0)));
        check("colours: grey flat, green up, red down, capped", Heat.color(0, 0) == 0xFF2D333B
                && Heat.color(3, 0) == 0xFF1FB35A && Heat.color(99, 0) == 0xFF1FB35A
                && Heat.color(-3, 0) == 0xFFE03B3B && Heat.color(Double.NaN, 0) == 0xFF21262D);
        double[][] all = new double[Sp500.ALL.length][];
        for (int i = 0; i < all.length; i++) {
            all[i] = Sp500.SECTOR_OF[i] == 7 ? new double[]{100, 102} : new double[]{100, 99};
        }
        all[0] = null;
        int[] cnt = Heat.count(all, Heat.DAY);
        check("counts", cnt[0] == 21 && cnt[1] == 503 - 21 - 1 && cnt[3] == 502);
        double[] sec = Heat.sectors(all, Heat.DAY);
        check("sector averages", Math.abs(sec[7] - 2) < 1e-9 && Math.abs(sec[0] + 1) < 1e-9);
        System.out.println(fails == 0 ? "ALL PASSED (" + n + " checks)" : fails + " FAILED");
    }
}
