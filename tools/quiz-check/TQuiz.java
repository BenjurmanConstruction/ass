package app.easywake;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;

import javax.imageio.ImageIO;

/**
 * Off-phone checks for Chart school: every question is well formed, the drawn patterns
 * really have the shape they are named for, and the right answer on the picture
 * questions is right. With an argument, also writes a sheet of sample pictures there.
 * Compile with TaQuiz.java, FullChart.java, a MarketData stub and ChartPreview.java
 * (for its pen).
 */
public class TQuiz {
    static int fails;

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
        if (!ok) fails++;
    }

    static double body(double[] b) { return Math.abs(b[3] - b[0]); }
    static double upper(double[] b) { return b[1] - Math.max(b[0], b[3]); }
    static double lower(double[] b) { return Math.min(b[0], b[3]) - b[2]; }
    static boolean green(double[] b) { return b[3] > b[0]; }

    /** Does the shaded part of the picture have the shape its name promises? */
    static boolean shapeOk(String name, double[][] c, int from) {
        double[] a = c[from], z = c[c.length - 1];
        int n = c.length - from;
        // What came before: a decline for bullish names, an advance for bearish ones.
        boolean fell = c[from - 1][3] < c[0][0], rose = c[from - 1][3] > c[0][0];
        switch (name) {
            case "Hammer": return fell && n == 1 && lower(a) >= 2 * body(a) && upper(a) < body(a);
            case "Hanging man": return rose && n == 1 && lower(a) >= 2 * body(a) && upper(a) < body(a);
            case "Inverted hammer": return fell && n == 1 && upper(a) >= 2 * body(a) && lower(a) < body(a);
            case "Shooting star": return rose && n == 1 && upper(a) >= 2 * body(a) && lower(a) < body(a);
            case "Dragonfly doji": return fell && n == 1 && body(a) < 0.05 && lower(a) > 0.6 && upper(a) < 0.1;
            case "Gravestone doji": return rose && n == 1 && body(a) < 0.05 && upper(a) > 0.6 && lower(a) < 0.1;
            case "Bullish engulfing": return fell && n == 2 && !green(a) && green(z)
                    && z[0] < a[3] && z[3] > a[0];
            case "Bearish engulfing": return rose && n == 2 && green(a) && !green(z)
                    && z[0] > a[3] && z[3] < a[0];
            case "Morning star": return fell && n == 3 && !green(a) && green(z) && body(c[from + 1]) < body(a) / 3
                    && Math.max(c[from + 1][0], c[from + 1][3]) < a[3] && z[3] > (a[0] + a[3]) / 2;
            case "Evening star": return rose && n == 3 && green(a) && !green(z) && body(c[from + 1]) < body(a) / 3
                    && Math.min(c[from + 1][0], c[from + 1][3]) > a[3] && z[3] < (a[0] + a[3]) / 2;
            case "Bullish harami": return fell && n == 2 && !green(a) && green(z) && z[0] > a[3] && z[3] < a[0]
                    && body(z) < body(a) / 2;
            case "Bearish harami": return rose && n == 2 && green(a) && !green(z) && z[0] < a[3] && z[3] > a[0]
                    && body(z) < body(a) / 2;
            case "Three white soldiers": return n == 3 && green(a) && green(c[from + 1]) && green(z)
                    && c[from + 1][3] > a[3] && z[3] > c[from + 1][3];
            case "Three black crows": return n == 3 && !green(a) && !green(c[from + 1]) && !green(z)
                    && c[from + 1][3] < a[3] && z[3] < c[from + 1][3];
            case "Piercing line": return fell && n == 2 && !green(a) && green(z) && z[0] < a[3]
                    && z[3] > (a[0] + a[3]) / 2 && z[3] < a[0];
            case "Dark cloud cover": return rose && n == 2 && green(a) && !green(z) && z[0] > a[3]
                    && z[3] < (a[0] + a[3]) / 2 && z[3] > a[0];
            case "Bullish marubozu": return n == 1 && green(a) && upper(a) < 1e-9 && lower(a) < 1e-9;
            case "Bearish marubozu": return n == 1 && !green(a) && upper(a) < 1e-9 && lower(a) < 1e-9;
            case "Doji": return n == 1 && body(a) < 0.05 && upper(a) > 0.3 && lower(a) > 0.3;
            default: return false;
        }
    }

    static int touches(double[][] c, double line, boolean fromAbove) {
        int t = 0;
        for (double[] b : c) {
            if (fromAbove ? Math.abs(b[2] - line) < 0.12 : Math.abs(b[1] - line) < 0.12) t++;
        }
        return t;
    }

    public static void main(String[] args) throws Exception {
        Random r = new Random(11);
        TaQuiz.Deck deck = new TaQuiz.Deck(r);

        // Every question, on every topic, is well formed.
        boolean formed = true, bars = true;
        int pictures = 0, total = 0;
        Set<String> names = new HashSet<>();
        for (int topic = 0; topic < TaQuiz.TOPICS.length; topic++) {
            for (int i = 0; i < 4000; i++) {
                TaQuiz.Q q = deck.next(topic);
                total++;
                Set<String> seen = new HashSet<>();
                for (String s : q.answers) seen.add(s);
                if (q.answers.length != 4 || seen.size() != 4 || q.right < 0 || q.right > 3
                        || q.text == null || q.text.isEmpty() || q.why == null || q.why.isEmpty()) {
                    formed = false;
                    System.out.println("      bad: " + q.text + " " + java.util.Arrays.toString(q.answers));
                }
                if (topic == TaQuiz.CONCEPTS && q.candles != null) formed = false;
                if (topic != TaQuiz.ALL && topic != TaQuiz.CONCEPTS && q.topic != topic
                        && !(q.candles != null && q.lines != null && q.lines.length == 2)) formed = false;
                if (q.candles != null) {
                    pictures++;
                    for (double[] b : q.candles) {
                        if (b[1] < Math.max(b[0], b[3]) - 1e-9 || b[2] > Math.min(b[0], b[3]) + 1e-9) bars = false;
                    }
                }
            }
        }
        check(total + " questions across all topics are well formed", formed);
        check("every candle's high and low contain its open and close", bars);
        System.out.println("      " + pictures + " of " + total + " came with a picture; "
                + TaQuiz.writtenCount() + " written questions in the bank");

        // The drawn patterns have the shape their name promises.
        int named = 0, shaped = 0;
        for (int i = 0; i < 6000; i++) {
            TaQuiz.Q q = i % 7 == 0 ? TaQuiz.doji(r) : TaQuiz.pattern(r);
            if (!q.text.startsWith("What is the shaded")) continue;
            named++;
            String name = q.answers[q.right];
            names.add(name);
            if (shapeOk(name, q.candles, q.markFrom)) shaped++;
            else if (named - shaped <= 5) System.out.println("      wrong shape: " + name);
        }
        check(named + " drawn patterns all have the shape they are named for (" + shaped + ")",
                named == shaped);
        check("all 19 pattern names come up (" + names.size() + ")", names.size() == 19);

        // "What does it hint at" has the right lean.
        boolean lean = true;
        for (int i = 0; i < 3000; i++) {
            TaQuiz.Q q = TaQuiz.pattern(r);
            if (!q.text.startsWith("The shaded pattern is")) continue;
            String ans = q.answers[q.right];
            boolean bear = q.text.contains("bearish") || q.text.contains("shooting star")
                    || q.text.contains("hanging man") || q.text.contains("gravestone")
                    || q.text.contains("evening star") || q.text.contains("black crows")
                    || q.text.contains("dark cloud");
            if (bear != (ans.contains("lower") || ans.contains("selling"))) lean = false;
        }
        check("bearish patterns hint lower and bullish ones higher", lean);

        // Which line: the right one is where price turned three times; the others aren't.
        boolean lineOk = true;
        Set<Integer> rightSpots = new HashSet<>();
        for (int i = 0; i < 3000; i++) {
            TaQuiz.Q q = TaQuiz.whichLine(r);
            boolean support = q.text.contains("support");
            rightSpots.add(q.right);
            for (int k = 0; k < 4; k++) {
                int t = touches(q.candles, q.lines[k], support);
                // A real level is touched and never closed through; a line through the
                // middle of the candles gets closed through, and one outside is never reached.
                boolean through = false;
                for (double[] b : q.candles) {
                    if (support ? b[3] < q.lines[k] : b[3] > q.lines[k]) through = true;
                }
                boolean level = t >= 3 && !through;
                if (level != (k == q.right)) lineOk = false;
                if (k > 0 && q.lines[k] >= q.lines[k - 1]) lineOk = false;
            }
        }
        check("which-line: only the right line has three turns, lines run top to bottom", lineOk);
        check("which-line: the answer isn't always the same letter " + rightSpots, rightSpots.size() >= 3);

        // Edge events match their description.
        boolean edge = true;
        for (int i = 0; i < 3000; i++) {
            TaQuiz.Q q = TaQuiz.edgeEvent(r);
            double ceiling = q.lines[0], floor = q.lines[1];
            double[] a = q.candles[q.markFrom], z = q.candles[q.candles.length - 1];
            boolean ok;
            switch (q.right) {
                case 0: ok = a[3] > ceiling && z[3] > a[3]; break;
                case 1: ok = a[3] < floor && z[3] < a[3]; break;
                case 2: ok = a[1] > ceiling && a[3] < ceiling && z[3] < a[3]; break;
                default: ok = a[2] < floor && a[3] > floor && z[3] > a[3]; break;
            }
            if (!ok) edge = false;
        }
        check("breakouts close beyond the edge; rejections wick beyond and close back", edge);

        // Role reversal: after the break, price comes back to the line, holds and leaves.
        boolean role = true;
        for (int i = 0; i < 3000; i++) {
            TaQuiz.Q q = TaQuiz.roleReversal(r);
            double line = q.lines[0];
            boolean support = q.answers[q.right].equals("Support");
            double[] z = q.candles[q.candles.length - 1];
            boolean touched = false, crossed = false;
            for (int k = q.markFrom; k < q.candles.length; k++) {
                double[] b = q.candles[k];
                if (support ? Math.abs(b[2] - line) < 0.1 : Math.abs(b[1] - line) < 0.1) touched = true;
                if (support ? b[3] < line : b[3] > line) crossed = true;
            }
            if (!touched || crossed || (support ? z[3] < line + 0.5 : z[3] > line - 0.5)) role = false;
        }
        check("role reversal: price returns to the line, never closes through it, and leaves", role);

        // Trends.
        boolean tr = true;
        for (int i = 0; i < 2000; i++) {
            TaQuiz.Q q = TaQuiz.trend(r);
            double first = q.candles[0][0], last = q.candles[q.candles.length - 1][3];
            double peak = -1e9;
            for (double[] b : q.candles) peak = Math.max(peak, b[1]);
            if (q.right == 0 && last < first + 1.5) tr = false;
            if (q.right == 1 && last > first - 1.5) tr = false;
            if (q.right == 2 && Math.abs(last - first) > 3) tr = false;
            if (q.right == 3 && !(peak > first + 1.5 && last < peak - 1.5)) tr = false;
        }
        check("trend pictures go the way their answer says", tr);

        // No repeats in the written bank until it has all been used.
        TaQuiz.Deck d2 = new TaQuiz.Deck(new Random(3));
        Set<String> asked = new HashSet<>();
        int beforeRepeat = 0;
        for (int i = 0; i < 500; i++) {
            if (!asked.add(d2.next(TaQuiz.CONCEPTS).text)) break;
            beforeRepeat++;
        }
        System.out.println("      " + beforeRepeat + " written questions before the first repeat");
        check("written questions don't repeat early", beforeRepeat >= 12);

        if (args.length > 0) {
            ChartPreview.J pen;
            int w = 900, h = 560, cols = 3, rows = 4;
            BufferedImage sheet = new BufferedImage(w * cols, (h + 70) * rows, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = sheet.createGraphics();
            Random rr = new Random(5);
            TaQuiz.Q[] qs = {TaQuiz.whichLine(rr), TaQuiz.edgeEvent(rr), TaQuiz.roleReversal(rr),
                    TaQuiz.trend(rr), TaQuiz.pattern(rr), TaQuiz.pattern(rr), TaQuiz.pattern(rr),
                    TaQuiz.pattern(rr), TaQuiz.pattern(rr), TaQuiz.doji(rr), TaQuiz.edgeEvent(rr),
                    TaQuiz.trend(rr)};
            for (int i = 0; i < qs.length; i++) {
                BufferedImage one = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                Graphics2D g1 = one.createGraphics();
                TaQuiz.draw(new ChartPreview.J(g1), qs[i], w, h, 2.6f);
                int x = i % cols * w, y = i / cols * (h + 70);
                g.drawImage(one, x, y, null);
                g.setColor(Color.WHITE);
                g.setFont(g.getFont().deriveFont(22f));
                g.drawString(qs[i].text.length() > 70 ? qs[i].text.substring(0, 70) + "..." : qs[i].text, x + 12, y + h + 28);
                g.setColor(new Color(0x22, 0xC5, 0x5E));
                g.drawString("-> " + qs[i].answers[qs[i].right], x + 12, y + h + 58);
            }
            ImageIO.write(sheet, "png", new File(args[0]));
        }
        System.out.println(fails == 0 ? "\nALL PASSED" : "\n" + fails + " FAILED");
        if (fails > 0) System.exit(1);
    }
}
