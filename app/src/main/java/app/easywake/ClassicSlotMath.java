package app.easywake;

import java.util.Random;

/**
 * Classic three-reel slot machines, the kind with physical-looking reels, one to five
 * paylines and one to three coins a line. Eight original machines share one engine.
 *
 * Each reel is a strip of stops in a fixed order. A spin picks one stop per reel, with
 * some stops likelier than others (the weights), and the window shows that stop on the
 * center row with its neighbors above and below. Because the reels are small, the exact
 * payback of every machine is worked out by going through every possible spin
 * ({@link Machine#rtp}); nothing here is estimated.
 *
 * No Android in here, so it can be checked off the phone (tools/classic-check).
 */
final class ClassicSlotMath {
    // ---- symbols
    static final int BLANK = 0, CHERRY = 1, BAR1 = 2, BAR2 = 3, BAR3 = 4, SEVEN = 5,
            SEVEN_W = 6, SEVEN_B = 7, WILD = 8, BELL = 9, STAR = 10, SHOE = 11, HEART = 12,
            SPADE = 13, DIAMOND = 14, LEMON = 15, ORANGE = 16, PLUM = 17, MELON = 18,
            BONUS = 19, SYMBOLS = 20;
    static final String[] SYMBOL_NAMES = {"blank", "Cherry", "Bar", "Double bar", "Triple bar",
            "Red seven", "White seven", "Blue seven", "Wild", "Bell", "Star", "Horseshoe",
            "Heart", "Spade", "Diamond", "Lemon", "Orange", "Plum", "Melon", "Free spins"};

    static boolean seven(int s) {
        return s == SEVEN || s == SEVEN_W || s == SEVEN_B;
    }

    static boolean bar(int s) {
        return s == BAR1 || s == BAR2 || s == BAR3;
    }

    /** The five paylines as a row (0 top, 1 center, 2 bottom) on each reel. */
    static final int[][] LINES = {{1, 1, 1}, {0, 0, 0}, {2, 2, 2}, {0, 1, 2}, {2, 1, 0}};
    static final int MAX_COINS = 3;
    /** What one coin can be worth, in Fun Coupons. */
    static final int[] DENOMS = {1, 5, 25, 100};

    /** How a cabinet is dressed. */
    static final int CHROME = 0, VINTAGE = 1, NEON = 2, GOLD = 3;

    static final class Machine {
        String name, blurb;
        int lines = 1;
        int look = CHROME;
        int accent = 0xFFFF3D3D;
        int[][] strip;
        int[][] weight;
        /** Three of a kind pays this many coins per coin bet. */
        final int[] pay3 = new int[SYMBOLS];
        int anySeven, anyBar;
        /** Any three symbols with no blank among them, when nothing better is made. */
        int anyThree;
        /** The symbol that pays for one or two on a line (a cherry, or a horseshoe). */
        int fruit = CHERRY;
        int fruit1, fruit2;
        /** Each wild on a winning line multiplies it by this; 0 means no wilds. */
        int wildMult;
        /** One or two wilds on a line that wins nothing else. */
        int wild1, wild2;
        /** The top award for one, two and three coins (total coins, not per coin). */
        int[] top = {0, 0, 0};
        /** What makes the top award: three wilds, three of topSym, or an exact order. */
        int topSym;
        int[] ordered;
        /** Free spins for a BONUS on every reel, and what they multiply wins by. */
        int freeSpins, freeMult = 1;

        // ---- worked out once, from every possible spin
        /** Payback at one, two and three coins a line with every line played (0..1). */
        final double[] rtp = new double[MAX_COINS];
        /** Chance a spin pays anything, all lines played. */
        double hit;
        /** One spin in this many hits the top award on some line, all lines played. */
        double topOdds;
        /** One spin in this many starts the free spins (0 if the machine has none). */
        double bonusOdds;
        private boolean solved;

        int total(int reel) {
            int t = 0;
            for (int w : weight[reel]) t += w;
            return t;
        }

        /** Forgets the worked-out odds, for the tuning tool after it changes a weight. */
        synchronized void unsolve() {
            solved = false;
        }

        /** Goes through every spin once to fill in the odds. */
        synchronized Machine solve() {
            if (solved) return this;
            double all = (double) total(0) * total(1) * total(2);
            double[] paid = new double[MAX_COINS];
            double hits = 0, tops = 0, bonuses = 0;
            int[][] grid = new int[3][3];
            int[] stop = new int[3];
            for (stop[0] = 0; stop[0] < strip[0].length; stop[0]++) {
                for (stop[1] = 0; stop[1] < strip[1].length; stop[1]++) {
                    for (stop[2] = 0; stop[2] < strip[2].length; stop[2]++) {
                        double w = (double) weight[0][stop[0]] * weight[1][stop[1]]
                                * weight[2][stop[2]];
                        if (w == 0) continue;
                        window(this, stop, grid);
                        boolean any = false, top = false;
                        for (int coins = 1; coins <= MAX_COINS; coins++) {
                            for (int l = 0; l < lines; l++) {
                                int pay = linePay(this, grid[0][LINES[l][0]],
                                        grid[1][LINES[l][1]], grid[2][LINES[l][2]], coins);
                                paid[coins - 1] += pay * w;
                                if (coins == 1 && pay > 0) any = true;
                                if (coins == 1 && pay == this.top[0] && this.top[0] > 0
                                        && isTop(this, grid[0][LINES[l][0]],
                                        grid[1][LINES[l][1]], grid[2][LINES[l][2]])) top = true;
                            }
                        }
                        if (any) hits += w;
                        if (top) tops += w;
                        if (freeSpins > 0 && bonus(grid)) bonuses += w;
                    }
                }
            }
            hit = hits / all;
            topOdds = tops > 0 ? all / tops : 0;
            double p = bonuses / all;
            bonusOdds = p > 0 ? 1 / p : 0;
            for (int coins = 1; coins <= MAX_COINS; coins++) {
                double base = paid[coins - 1] / all;
                // A round of free spins is worth its spins at the multiplier, plus the
                // chance each one has of starting another round.
                double round = freeSpins > 0 ? freeSpins * freeMult * base / (1 - freeSpins * p)
                        : 0;
                rtp[coins - 1] = (base + p * round) / (coins * lines);
            }
            solved = true;
            return this;
        }
    }

    /** Fills grid[reel][row] with what the window shows for these stops. */
    static void window(Machine m, int[] stop, int[][] grid) {
        for (int r = 0; r < 3; r++) {
            int n = m.strip[r].length;
            grid[r][0] = m.strip[r][(stop[r] + n - 1) % n];
            grid[r][1] = m.strip[r][stop[r]];
            grid[r][2] = m.strip[r][(stop[r] + 1) % n];
        }
    }

    /** A BONUS showing somewhere on every reel. */
    static boolean bonus(int[][] grid) {
        for (int r = 0; r < 3; r++) {
            if (grid[r][0] != BONUS && grid[r][1] != BONUS && grid[r][2] != BONUS) return false;
        }
        return true;
    }

    static boolean isTop(Machine m, int a, int b, int c) {
        if (m.ordered != null) return a == m.ordered[0] && b == m.ordered[1] && c == m.ordered[2];
        if (m.wildMult > 0) return a == WILD && b == WILD && c == WILD;
        return m.topSym > 0 && a == m.topSym && b == m.topSym && c == m.topSym;
    }

    /** What one line pays, in coins, with this many coins bet on it. */
    static int linePay(Machine m, int a, int b, int c, int coins) {
        if (isTop(m, a, b, c)) return m.top[coins - 1];
        int[] s = {a, b, c};
        int wilds = 0, mult = 1;
        int kind = -1;
        boolean same = true, sevens = true, bars = true, plain = true;
        int fruits = 0;
        for (int x : s) {
            if (x == WILD && m.wildMult > 0) {
                wilds++;
                mult *= m.wildMult;
                continue;
            }
            if (x == BLANK || x == BONUS) plain = false;
            if (x == m.fruit) fruits++;
            if (kind == -1) kind = x;
            else if (kind != x) same = false;
            if (!seven(x)) sevens = false;
            if (!bar(x)) bars = false;
        }
        int best = 0;
        if (plain && kind > 0) {
            if (same) best = m.pay3[kind] * mult;
            else if (sevens) best = m.anySeven * mult;
            else if (bars) best = m.anyBar * mult;
            else best = m.anyThree * mult;
        }
        // Cherries pay wherever they land on the line; wilds count as more of them.
        if (fruits > 0) {
            int n = fruits + wilds;
            int pay = n >= 3 ? m.pay3[m.fruit] : n == 2 ? m.fruit2 : m.fruit1;
            best = Math.max(best, pay * mult);
        }
        if (best == 0 && wilds == 1) best = m.wild1;
        if (best == 0 && wilds == 2) best = m.wild2;
        return best * coins;
    }

    /** One finished spin. */
    static final class Spin {
        final int[] stop = new int[3];
        final int[][] grid = new int[3][3];
        final int[] lineWin = new int[LINES.length];
        int total;
        boolean bonus, top;
    }

    private static int pick(Machine m, int reel, Random r) {
        int t = r.nextInt(m.total(reel));
        for (int i = 0; i < m.weight[reel].length; i++) {
            t -= m.weight[reel][i];
            if (t < 0) return i;
        }
        return 0;
    }

    /** Spins once. lines is how many lines are played, coins how many on each. */
    static Spin spin(Machine m, Random r, int lines, int coins, int mult) {
        Spin s = new Spin();
        for (int i = 0; i < 3; i++) s.stop[i] = pick(m, i, r);
        window(m, s.stop, s.grid);
        for (int l = 0; l < lines && l < m.lines; l++) {
            int x = s.grid[0][LINES[l][0]], y = s.grid[1][LINES[l][1]], z = s.grid[2][LINES[l][2]];
            int pay = linePay(m, x, y, z, coins);
            if (pay > 0 && isTop(m, x, y, z)) s.top = true;
            s.lineWin[l] = pay * mult;
            s.total += pay * mult;
        }
        s.bonus = m.freeSpins > 0 && bonus(s.grid);
        return s;
    }

    // ------------------------------------------------------------------ the machines

    private static final int E = BLANK;

    private static int[][] same(int[] strip) {
        return new int[][]{strip, strip, strip};
    }

    private static Machine tripleSevens() {
        Machine m = new Machine();
        m.name = "Triple Sevens";
        m.blurb = "Red, white and blue sevens on one line. Land them in that order for the "
                + "top award.";
        m.look = CHROME;
        m.accent = 0xFFE5262B;
        int[] s = {SEVEN, E, BAR1, E, SEVEN_W, E, BAR2, E, SEVEN_B, E, BAR3, E, BAR1, E,
                SEVEN_W, E, BAR2, E, SEVEN_B, E, BAR1, E};
        m.strip = same(s);
        m.weight = new int[][]{
                {2, 3, 8, 3, 2, 3, 5, 3, 2, 3, 4, 3, 7, 5, 2, 4, 4, 3, 4, 3, 5, 5},
                {3, 3, 6, 3, 2, 3, 6, 4, 3, 4, 4, 5, 7, 4, 2, 3, 5, 2, 2, 3, 6, 3},
                {2, 3, 7, 5, 2, 4, 7, 4, 2, 3, 4, 4, 7, 3, 1, 3, 6, 3, 2, 3, 8, 3}};
        m.ordered = new int[]{SEVEN, SEVEN_W, SEVEN_B};
        m.top = new int[]{2400, 4800, 10000};
        m.pay3[SEVEN] = 200;
        m.pay3[SEVEN_W] = 150;
        m.pay3[SEVEN_B] = 100;
        m.anySeven = 40;
        m.pay3[BAR3] = 40;
        m.pay3[BAR2] = 25;
        m.pay3[BAR1] = 10;
        m.anyBar = 5;
        m.anyThree = 2;
        return m;
    }

    /** The diamond-multiplier family: same reels, different multiplier and top award. */
    private static Machine multiplier(String name, String blurb, int look, int accent,
                                      int mult, int[] top, int[][] weight) {
        Machine m = new Machine();
        m.name = name;
        m.blurb = blurb;
        m.look = look;
        m.accent = accent;
        int[] s = {WILD, E, BAR1, E, CHERRY, E, BAR2, E, SEVEN, E, BAR1, E, BAR3, E, CHERRY,
                E, BAR2, E, BAR1, E, SEVEN, E};
        m.strip = same(s);
        m.weight = weight;
        m.wildMult = mult;
        m.top = top;
        m.pay3[SEVEN] = 80;
        m.pay3[BAR3] = 40;
        m.pay3[BAR2] = 25;
        m.pay3[BAR1] = 10;
        m.anyBar = 5;
        m.pay3[CHERRY] = 10;
        m.fruit2 = 5;
        m.fruit1 = 2;
        m.wild1 = 2;
        m.wild2 = 10;
        return m;
    }

    private static Machine libertyBell() {
        Machine m = new Machine();
        m.name = "Liberty Bell";
        m.blurb = "An old brass three-liner: bells, hearts, diamonds, spades, stars and "
                + "lucky horseshoes. No blanks, every row has a symbol.";
        m.look = VINTAGE;
        m.accent = 0xFFD9A441;
        m.lines = 3;
        m.strip = new int[][]{
                {BELL, SHOE, SPADE, STAR, HEART, SHOE, DIAMOND, SPADE, STAR, SHOE, HEART, SPADE,
                        STAR, DIAMOND, SHOE, SPADE, STAR, HEART, DIAMOND, STAR},
                {BELL, STAR, SHOE, SPADE, DIAMOND, STAR, HEART, SHOE, SPADE, STAR, DIAMOND, SHOE,
                        SPADE, HEART, STAR, SHOE, SPADE, DIAMOND, STAR, SPADE},
                {BELL, SPADE, STAR, SHOE, HEART, STAR, SPADE, DIAMOND, STAR, SHOE, SPADE, STAR,
                        HEART, SPADE, DIAMOND, STAR, SHOE, SPADE, STAR, DIAMOND}};
        m.weight = new int[][]{
                {1, 1, 2, 1, 3, 4, 1, 1, 4, 6, 1, 3, 1, 3, 1, 1, 2, 2, 2, 4},
                {2, 2, 1, 6, 1, 2, 1, 4, 1, 1, 1, 5, 2, 1, 7, 1, 4, 4, 3, 1},
                {3, 1, 2, 1, 3, 1, 3, 2, 1, 3, 2, 1, 7, 1, 3, 1, 1, 1, 1, 3}};
        m.topSym = BELL;
        m.top = new int[]{500, 1000, 2000};
        m.pay3[HEART] = 60;
        m.pay3[DIAMOND] = 40;
        m.pay3[SPADE] = 20;
        m.pay3[STAR] = 14;
        m.fruit = SHOE;
        m.pay3[SHOE] = 12;
        m.fruit2 = 3;
        return m;
    }

    private static Machine cherryBomb() {
        Machine m = new Machine();
        m.name = "Cherry Bomb";
        m.blurb = "A three-line fruit machine. Cherries pay for one, two or three, and "
                + "three sevens take the top award.";
        m.look = NEON;
        m.accent = 0xFFFF2E63;
        m.lines = 3;
        m.strip = new int[][]{
                {SEVEN, LEMON, CHERRY, PLUM, ORANGE, BELL, LEMON, MELON, CHERRY, ORANGE, BAR1,
                        LEMON, PLUM, ORANGE, CHERRY, MELON, LEMON, BELL, PLUM, ORANGE, LEMON, PLUM},
                {SEVEN, ORANGE, LEMON, PLUM, BELL, ORANGE, LEMON, MELON, PLUM, CHERRY, BAR1,
                        ORANGE, LEMON, PLUM, MELON, ORANGE, BELL, LEMON, PLUM, ORANGE, LEMON, MELON},
                {SEVEN, PLUM, LEMON, ORANGE, MELON, LEMON, BELL, PLUM, ORANGE, LEMON, BAR1, PLUM,
                        ORANGE, LEMON, MELON, PLUM, BELL, ORANGE, LEMON, PLUM, ORANGE, LEMON}};
        m.weight = new int[][]{
                {1, 4, 1, 4, 1, 1, 1, 1, 3, 1, 1, 1, 1, 4, 2, 1, 1, 1, 1, 1, 1, 1},
                {1, 1, 1, 3, 1, 2, 2, 1, 1, 1, 1, 1, 1, 2, 1, 1, 1, 3, 1, 3, 1, 1},
                {1, 3, 2, 2, 1, 1, 2, 3, 3, 1, 3, 2, 2, 2, 1, 1, 2, 1, 1, 2, 3, 1}};
        m.topSym = SEVEN;
        m.top = new int[]{300, 600, 1200};
        m.pay3[BAR1] = 100;
        m.pay3[BELL] = 50;
        m.pay3[MELON] = 30;
        m.pay3[PLUM] = 16;
        m.pay3[ORANGE] = 12;
        m.pay3[LEMON] = 8;
        m.pay3[CHERRY] = 20;
        m.fruit2 = 5;
        m.fruit1 = 2;
        return m;
    }

    private static Machine fiveAlarm() {
        Machine m = new Machine();
        m.name = "Five Alarm Sevens";
        m.blurb = "Five lines of sevens and bars. A FREE SPINS symbol on all three reels "
                + "starts 8 free spins where every win pays double.";
        m.look = NEON;
        m.accent = 0xFFFF7A1A;
        m.lines = 5;
        m.strip = new int[][]{
                {SEVEN, BAR1, CHERRY, BAR2, E, SEVEN_B, BAR1, BONUS, BAR3, CHERRY, BAR1, E, BAR2,
                        SEVEN_B, BAR1, CHERRY, BAR3, E, BAR2, BAR1, SEVEN_B, BAR1, E, BAR2},
                {SEVEN, BAR2, BAR1, E, CHERRY, BAR1, SEVEN_B, BAR3, E, BAR1, BONUS, BAR2, CHERRY,
                        BAR1, E, SEVEN_B, BAR2, BAR1, BAR3, E, BAR1, CHERRY, BAR2, BAR1},
                {SEVEN, BAR1, BAR2, CHERRY, E, BAR1, BAR3, SEVEN_B, BAR1, E, BAR2, BONUS, BAR1,
                        CHERRY, BAR2, E, BAR1, SEVEN_B, BAR3, BAR1, E, BAR2, BAR1, CHERRY}};
        m.weight = new int[][]{
                {1, 9, 1, 9, 6, 7, 7, 3, 6, 2, 7, 3, 8, 3, 8, 1, 2, 1, 6, 1, 3, 5, 3, 9},
                {1, 1, 2, 9, 1, 2, 2, 2, 9, 3, 9, 1, 1, 2, 9, 7, 1, 1, 4, 8, 1, 1, 1, 2},
                {1, 5, 1, 6, 2, 9, 1, 2, 2, 4, 9, 6, 5, 2, 1, 5, 2, 3, 1, 7, 9, 6, 1, 1}};
        m.topSym = SEVEN;
        m.top = new int[]{500, 1000, 2000};
        m.pay3[SEVEN_B] = 100;
        m.anySeven = 40;
        m.pay3[BAR3] = 40;
        m.pay3[BAR2] = 20;
        m.pay3[BAR1] = 10;
        m.anyBar = 4;
        m.pay3[CHERRY] = 12;
        m.fruit2 = 4;
        m.fruit1 = 1;
        m.freeSpins = 8;
        m.freeMult = 2;
        return m;
    }

    private static Machine diamondLine() {
        Machine m = new Machine();
        m.name = "Diamond Line 5X";
        m.blurb = "Five lines with a 5X diamond: it stands in for any symbol and multiplies "
                + "the win by 5, or by 25 with two.";
        m.look = CHROME;
        m.accent = 0xFF3EC7FF;
        m.lines = 5;
        m.strip = new int[][]{
                {WILD, BAR1, CHERRY, BAR2, E, SEVEN, BAR1, BAR3, E, CHERRY, BAR1, BAR2, E, SEVEN,
                        BAR1, CHERRY, BAR3, E, BAR2, BAR1, E, BAR1, BAR2, E},
                {WILD, BAR2, BAR1, E, CHERRY, BAR1, SEVEN, BAR3, E, BAR1, BAR2, E, CHERRY, BAR1,
                        E, SEVEN, BAR2, BAR1, BAR3, E, BAR1, CHERRY, BAR2, E},
                {WILD, BAR1, BAR2, CHERRY, E, BAR1, BAR3, SEVEN, BAR1, E, BAR2, E, BAR1, CHERRY,
                        BAR2, E, BAR1, SEVEN, BAR3, BAR1, E, BAR2, BAR1, E}};
        m.weight = new int[][]{
                {1, 1, 1, 1, 1, 9, 1, 9, 1, 9, 1, 9, 1, 9, 1, 1, 9, 1, 9, 9, 9, 9, 9, 1},
                {1, 1, 1, 9, 1, 1, 9, 1, 9, 1, 1, 9, 1, 1, 9, 9, 1, 1, 1, 9, 1, 1, 1, 1},
                {1, 1, 1, 9, 1, 9, 1, 1, 9, 1, 9, 1, 9, 1, 9, 1, 9, 1, 1, 9, 1, 9, 9, 1}};
        m.wildMult = 5;
        m.top = new int[]{1000, 2000, 5000};
        m.pay3[SEVEN] = 60;
        m.pay3[BAR3] = 30;
        m.pay3[BAR2] = 15;
        m.pay3[BAR1] = 8;
        m.anyBar = 3;
        m.pay3[CHERRY] = 8;
        m.fruit2 = 3;
        m.fruit1 = 1;
        m.wild1 = 1;
        m.wild2 = 5;
        return m;
    }

    /** Every machine, in the order they stand on the floor. */
    static final Machine[] MACHINES = {
            tripleSevens(),
            multiplier("Golden Doubler", "A gold 2X symbol stands in for anything and doubles "
                            + "the win; two of them pay four times.", GOLD, 0xFFFFC53D, 2,
                    new int[]{800, 1600, 2500}, new int[][]{
                            {2, 3, 1, 14, 2, 3, 2, 10, 10, 5, 3, 5, 5, 4, 5, 5, 10, 1, 5, 9, 4, 2},
                            {2, 4, 12, 9, 1, 1, 2, 2, 2, 1, 3, 4, 1, 10, 9, 4, 1, 7, 10, 6, 10, 9},
                            {1, 1, 1, 5, 3, 4, 1, 10, 11, 1, 1, 8, 1, 10, 2, 8, 1, 3, 1, 3, 1, 6}}),
            multiplier("Triple Brilliant", "A 3X diamond stands in for anything and triples "
                            + "the win; two of them pay nine times.", CHROME, 0xFF7C5CFF, 3,
                    new int[]{1000, 2000, 4000}, new int[][]{
                            {2, 5, 7, 10, 2, 6, 5, 9, 10, 5, 6, 8, 2, 5, 3, 1, 2, 4, 5, 2, 1, 10},
                            {2, 4, 3, 8, 1, 2, 4, 6, 1, 7, 13, 9, 5, 6, 8, 11, 3, 6, 4, 3, 2, 7},
                            {2, 5, 4, 4, 3, 4, 4, 9, 4, 7, 5, 1, 1, 3, 2, 1, 11, 5, 3, 9, 2, 5}}),
            multiplier("Tenfold Fortune", "The big swinger: a 10X symbol multiplies the win "
                            + "by ten, and two of them by a hundred.", GOLD, 0xFFFF4FD8, 10,
                    new int[]{1000, 2000, 5000}, new int[][]{
                            {1, 12, 1, 9, 3, 13, 10, 7, 2, 7, 4, 10, 3, 7, 3, 9, 1, 8, 3, 13, 4, 2},
                            {1, 4, 2, 14, 2, 12, 4, 2, 3, 10, 12, 1, 1, 8, 6, 8, 8, 6, 9, 10, 1, 5},
                            {1, 2, 7, 1, 1, 2, 4, 3, 2, 5, 1, 9, 1, 5, 3, 5, 7, 3, 2, 11, 8, 12}}),
            libertyBell(),
            cherryBomb(),
            fiveAlarm(),
            diamondLine()};

    private ClassicSlotMath() {}
}
