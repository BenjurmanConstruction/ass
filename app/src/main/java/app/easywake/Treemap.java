package app.easywake;

/**
 * Lays weighted items out as rectangles that fill a box, keeping them as close to square as
 * it can (the "squarified" treemap). Pure Java (tools/rating-check/TTreemap).
 */
final class Treemap {
    private Treemap() {
    }

    /**
     * One {left, top, right, bottom} per weight, in the order given. Items with no weight
     * get an empty rectangle. Bigger weights are placed first, from the top-left.
     */
    static float[][] layout(double[] weight, float x, float y, float w, float h) {
        int n = weight.length;
        float[][] out = new float[n][4];
        Integer[] order = new Integer[n];
        double total = 0;
        int live = 0;
        for (int i = 0; i < n; i++) {
            order[i] = i;
            if (weight[i] > 0) {
                total += weight[i];
                live++;
            }
        }
        if (live == 0 || w <= 0 || h <= 0) return out;
        final double[] wt = weight;
        java.util.Arrays.sort(order, new java.util.Comparator<Integer>() {
            @Override
            public int compare(Integer a, Integer b) {
                return Double.compare(wt[b], wt[a]);
            }
        });
        double scale = (double) w * h / total;
        double[] area = new double[live];
        for (int i = 0; i < live; i++) area[i] = weight[order[i]] * scale;
        double bx = x, by = y, bw = w, bh = h;
        int at = 0;
        while (at < live) {
            double side = Math.min(bw, bh);
            // Grow the row while it keeps the worst tile closer to square.
            int end = at + 1;
            double sum = area[at];
            double worst = worst(area, at, end, sum, side);
            while (end < live) {
                double next = worst(area, at, end + 1, sum + area[end], side);
                if (next > worst) break;
                sum += area[end];
                worst = next;
                end++;
            }
            double thick = side <= 0 ? 0 : sum / side;
            double pos = 0;
            for (int i = at; i < end; i++) {
                double len = thick <= 0 ? 0 : area[i] / thick;
                float[] r = out[order[i]];
                if (bw >= bh) {
                    // A column down the left edge.
                    r[0] = (float) bx;
                    r[1] = (float) (by + pos);
                    r[2] = (float) (bx + thick);
                    r[3] = (float) (by + pos + len);
                } else {
                    // A row along the top edge.
                    r[0] = (float) (bx + pos);
                    r[1] = (float) by;
                    r[2] = (float) (bx + pos + len);
                    r[3] = (float) (by + thick);
                }
                pos += len;
            }
            if (bw >= bh) {
                bx += thick;
                bw -= thick;
            } else {
                by += thick;
                bh -= thick;
            }
            at = end;
        }
        return out;
    }

    /** The least square tile (largest long-side to short-side ratio) in a row. */
    private static double worst(double[] area, int from, int to, double sum, double side) {
        if (sum <= 0 || side <= 0) return Double.MAX_VALUE;
        double thick = sum / side, worst = 1;
        for (int i = from; i < to; i++) {
            double len = area[i] / thick;
            double ratio = len > thick ? len / thick : thick / len;
            if (ratio > worst) worst = ratio;
        }
        return worst;
    }
}
