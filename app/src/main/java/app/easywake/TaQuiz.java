package app.easywake;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Chart school: questions on support and resistance, trends, breakouts and candlestick
 * patterns. Some are plain multiple choice from a written bank; the rest come with a
 * small candlestick chart that is made up fresh each time, so the pictures don't run out.
 *
 * No Android in here: the picture is drawn through FullChart.Pen, so it can be checked
 * and rendered off the phone (tools/quiz-check).
 */
final class TaQuiz {
    static final String[] TOPICS = {"Everything", "Support and resistance",
            "Candlestick patterns", "Trends and breakouts", "Concepts (no pictures)"};
    static final int ALL = 0, LEVELS = 1, CANDLES = 2, TRENDS = 3, CONCEPTS = 4;

    /** One question. With a picture, candles holds open, high, low, close per bar. */
    static final class Q {
        int topic;
        String text;
        String[] answers;
        int right;
        String why;
        double[][] candles;
        /** Horizontal lines to draw, and a letter for each (null for a plain dashed line). */
        double[] lines;
        String[] lineNames;
        /** First bar of the part to look at, shaded on the picture; -1 for none. */
        int markFrom = -1;
    }

    private TaQuiz() {}

    // ---------- the written bank: question, right answer, three wrong ones, why ----------

    private static final String[][] BANK_LEVELS = {
            {"What is a support level?",
                    "A price where falling prices have tended to stop and turn back up",
                    "The lowest price a stock has ever traded at",
                    "A price the company promises to buy its shares back at",
                    "The average price over the last 50 days",
                    "Support is an area where buyers have stepped in before. It is a tendency, "
                            + "not a guarantee."},
            {"What is a resistance level?",
                    "A price where rising prices have tended to stall and turn back down",
                    "The highest price allowed in one day",
                    "A price set by the exchange",
                    "The price where volume is lowest",
                    "Resistance is an area where sellers have shown up before."},
            {"A stock breaks above resistance and later pulls back to that same price and holds. "
                    + "What is that price acting as now?",
                    "Support", "Resistance", "A gap", "Nothing; old levels stop mattering",
                    "This is role reversal: a ceiling that gets broken often becomes the floor."},
            {"A stock breaks below support, then rallies back up to that price and gets turned "
                    + "away. What is that price acting as now?",
                    "Resistance", "Support", "A moving average", "A trendline",
                    "Role reversal works both ways: a broken floor often becomes the ceiling."},
            {"All else equal, which level is usually treated as stronger?",
                    "One that price has turned at several times",
                    "One that price has touched once",
                    "One drawn on a 1-minute chart",
                    "One that sits at an odd-looking number",
                    "More turns at a price means more traders are watching it."},
            {"Which timeframe's levels generally carry more weight?",
                    "A daily or weekly chart's", "A 1-minute chart's",
                    "They all carry the same weight", "Whichever chart was opened last",
                    "Levels from bigger timeframes took more trading to form, so more money "
                            + "is positioned around them."},
            {"Why do round numbers like 100 or 50 often act as support or resistance?",
                    "Many orders cluster at round prices",
                    "Exchanges pause trading at round numbers",
                    "Companies set them", "Charts are drawn to make it look that way",
                    "People place buy, sell and stop orders at round numbers, so a lot of "
                            + "trading happens there."},
            {"Is a support or resistance level best thought of as an exact price or a zone?",
                    "A zone: price often pokes a little past it before turning",
                    "An exact price, to the cent",
                    "Neither: it is a date", "An exact price that moves every minute",
                    "Treating levels as areas avoids being fooled by a small overshoot."},
            {"Each time price comes back to test the same support, what tends to happen to "
                    + "that support?",
                    "It can weaken, as the buyers there get used up",
                    "It always gets stronger", "Nothing changes",
                    "It turns into resistance straight away",
                    "Repeated tests can soak up the buy orders sitting at a level. Many "
                            + "traders see a fourth or fifth test as more likely to break."},
            {"Price falls to a known support on very light volume and drifts sideways. What is "
                    + "the most reasonable read?",
                    "Selling pressure is fading, but there's no sign of strong buying yet",
                    "A crash is certain", "A breakout up is certain",
                    "Volume never matters at support",
                    "Light volume means little conviction either way. It is a wait-and-see "
                            + "picture."},
            {"Price pushes through a level and quickly comes back to the side it started "
                    + "on. What is that called?",
                    "A false breakout (or fakeout)", "A golden cross", "A gap fill",
                    "A dead cat bounce",
                    "A move through a level that doesn't hold is a false breakout. They are "
                            + "common, which is why many traders wait for a close beyond "
                            + "the level."},
            {"Which of these can act as support or resistance that moves over time?",
                    "A moving average", "Yesterday's closing price", "A round number",
                    "The 52-week high",
                    "Averages like the 20, 50 and 200 move with price, and trends often lean "
                            + "on them. That's sometimes called dynamic support."},
            {"On an intraday chart, which line do many day traders watch as a fair-value "
                    + "reference that often acts as support or resistance?",
                    "VWAP", "The 200-week average", "The dividend yield", "The P/E ratio",
                    "VWAP is the session's average price weighted by volume. Price above it "
                            + "means buyers have had the better of the day."},
            {"Yesterday's high and low matter to intraday traders mainly because",
                    "they are levels many traders are watching today",
                    "the exchange won't let price past them",
                    "they predict today's close", "they reset the moving averages",
                    "Prior-day high and low are common reference points, so reactions often "
                            + "happen there."},
            {"A stock gaps up at the open, leaving empty space on the chart. How do traders "
                    + "often treat the edge of that gap?",
                    "As a possible support area", "As meaningless",
                    "As a guaranteed place price will return to today",
                    "As a signal to ignore volume",
                    "Gap edges often act as support (after a gap up) or resistance (after a "
                            + "gap down), though gaps can and do fill."},
            {"What does it mean when price 'respects' a level?",
                    "It reaches the level and reacts, turning or pausing there",
                    "It trades through it without slowing",
                    "It never comes near it", "It closes exactly on it every day",
                    "A level is useful only if price actually reacts to it."},
            {"Where does resistance come from, in terms of the people trading?",
                    "Holders who want to sell at that price, including those waiting to get "
                            + "out even",
                    "A rule set by regulators", "The company's earnings date",
                    "Random chance only",
                    "People who bought at a prior high and sat through a drop often sell "
                            + "when price gets back there, adding supply."},
            {"A level has held five times over six months on the daily chart. On a 5-minute "
                    + "chart, price dips slightly below it for two bars and then closes back "
                    + "above. What happened?",
                    "The daily level was tested and, so far, held",
                    "The daily level is broken for good",
                    "The level never existed", "The 5-minute chart is broken",
                    "A brief dip on a small timeframe isn't a daily break. What counts for a "
                            + "daily level is where the daily bar closes."},
    };

    private static final String[][] BANK_TRENDS = {
            {"What defines an uptrend?",
                    "Higher highs and higher lows", "Lower highs and lower lows",
                    "Equal highs and equal lows", "Any green candle",
                    "Each push goes further than the last and each pullback stops higher."},
            {"What defines a downtrend?",
                    "Lower highs and lower lows", "Higher highs and higher lows",
                    "A single big red candle", "Price below 100",
                    "Each bounce stops lower and each drop goes further."},
            {"What is a breakout?",
                    "Price moving beyond a level or range that had contained it",
                    "Any move of more than 1%", "A stock being halted",
                    "The first trade of the day",
                    "A breakout is price leaving a range or pushing through a known level."},
            {"What makes a breakout more convincing?",
                    "Clearly higher volume than usual", "Lower volume than usual",
                    "It happening at lunchtime", "A long wick back inside the range",
                    "Heavy volume shows many traders took part. A breakout on thin volume "
                            + "fails more often."},
            {"Price pokes above resistance during the day but closes back below it. That is "
                    + "best described as",
                    "a rejection, or failed breakout", "a confirmed breakout",
                    "a golden cross", "a new uptrend",
                    "The close matters. A long wick above a level with a close back under it "
                            + "shows sellers won that fight."},
            {"After a breakout, price often comes back to the level it broke. What is that "
                    + "called?",
                    "A retest", "A short squeeze", "A stock split", "A dividend",
                    "A retest that holds is seen as confirmation that the old ceiling is "
                            + "now the floor."},
            {"How is an uptrend line drawn?",
                    "Along the rising lows", "Along the highs", "Through the middle of every "
                    + "candle", "From the first candle to the last",
                    "An uptrend line connects higher lows. A downtrend line connects lower "
                            + "highs."},
            {"What is a range (or consolidation)?",
                    "Price moving sideways between a floor and a ceiling",
                    "A steady climb", "A gap down", "A day with no trades",
                    "In a range, neither buyers nor sellers are in control. Traders watch "
                            + "the edges for a break."},
            {"In an uptrend, where do pullbacks often find support?",
                    "At a prior high that was broken, or at a rising moving average",
                    "Only at zero", "At the all-time high", "Nowhere predictable at all",
                    "Old resistance and rising averages are the usual places a healthy "
                            + "trend pauses."},
            {"A stock makes a higher high, then fails to make another and breaks below its "
                    + "last higher low. What has changed?",
                    "The uptrend's pattern of higher lows is broken",
                    "Nothing has changed", "The uptrend got stronger",
                    "Resistance became support",
                    "A break of the last higher low is the first sign an uptrend may be "
                            + "over. It isn't proof of a downtrend yet."},
            {"What is a 'bull trap'?",
                    "A breakout above resistance that quickly reverses lower",
                    "A long, steady uptrend", "A stock that only goes up",
                    "A support level that holds",
                    "Buyers who chased the breakout are 'trapped' when price falls back "
                            + "into the range."},
            {"What is a 'bear trap'?",
                    "A break below support that quickly reverses higher",
                    "A long, steady downtrend", "A resistance level that holds",
                    "A gap up at the open",
                    "Sellers who shorted the breakdown are caught when price snaps back "
                            + "above support."},
            {"The longer a range lasts before price breaks out of it, the breakout is "
                    + "generally seen as",
                    "more significant", "less significant", "impossible", "unrelated",
                    "A long base means a lot of shares changed hands in that zone, so "
                            + "leaving it tends to matter more."},
            {"A 'golden cross' is",
                    "the 50-day average crossing above the 200-day",
                    "price touching a round number", "two dojis in a row",
                    "a gap that fills the same day",
                    "It's a widely watched sign of a longer-term trend turning up. The "
                            + "opposite, 50 under 200, is called a death cross."},
            {"RSI above 70 is commonly read as",
                    "overbought: the move is stretched", "a guaranteed sell signal",
                    "oversold", "a sign of low volume",
                    "Overbought means stretched, not finished. Strong trends can stay above "
                            + "70 for a long time."},
            {"Price makes a new high but RSI makes a lower high. That is called",
                    "bearish divergence", "bullish divergence", "a breakout", "a retest",
                    "Momentum is fading even though price went higher. It is a warning, "
                            + "not a signal on its own."},
            {"Which statement about any chart pattern or level is most accurate?",
                    "It shifts the odds; it never guarantees the outcome",
                    "It works every time if drawn correctly",
                    "It only works on stocks under $10", "It works only on Mondays",
                    "Technical analysis is about probabilities. That is why traders plan "
                            + "for being wrong."},
    };

    private static final String[][] BANK_CANDLES = {
            {"On a candlestick, what does the thick body show?",
                    "The range between the open and the close",
                    "The range between the high and the low",
                    "The volume traded", "The average price",
                    "The body runs from open to close. The thin wicks show how far price "
                            + "went beyond that."},
            {"What do the wicks (shadows) of a candle show?",
                    "The high and the low of the period", "The open and the close",
                    "The volume", "Yesterday's range",
                    "The top of the upper wick is the high; the bottom of the lower wick "
                            + "is the low."},
            {"A green (or hollow) candle means",
                    "the close was above the open", "the close was below the open",
                    "volume was high", "the stock hit a new high",
                    "Green means price finished the period higher than it started."},
            {"A long lower wick with a small body near the top tells you",
                    "sellers pushed price down but buyers brought it back",
                    "buyers pushed price up but sellers brought it back",
                    "nothing happened", "volume was zero",
                    "The wick is the rejected part of the move. A long lower wick shows "
                            + "buying into the dip."},
            {"A long upper wick with a small body near the bottom tells you",
                    "buyers pushed price up but sellers brought it back",
                    "sellers pushed price down but buyers brought it back",
                    "the stock gapped up", "the trend is certain to continue",
                    "A long upper wick shows selling into the rally."},
            {"A doji is a candle where",
                    "the open and close are almost the same",
                    "there are no wicks", "the body is very large", "volume is the highest "
                    + "of the day",
                    "A doji shows a standoff between buyers and sellers: indecision."},
            {"The same long-lower-wick candle is called a hammer after a decline. What is it "
                    + "called after an advance?",
                    "A hanging man", "A shooting star", "A morning star", "A marubozu",
                    "Context changes the meaning. After a rise, that shape warns the "
                            + "advance may be tiring."},
            {"Where does a candlestick reversal pattern carry the most weight?",
                    "At a known support or resistance level", "In the middle of a range",
                    "On the lowest-volume bar", "Anywhere; location doesn't matter",
                    "A hammer at support means more than a hammer in the middle of "
                            + "nowhere."},
            {"Most traders want what before acting on a single reversal candle?",
                    "Confirmation from the next candle", "Nothing more",
                    "A full moon", "Three weeks of waiting",
                    "One candle is a hint. A follow-through candle in the new direction "
                            + "makes it more credible."},
            {"A marubozu is a candle with",
                    "a full body and little or no wick", "no body at all",
                    "a gap on both sides", "equal upper and lower wicks only",
                    "It shows one side in control from open to close."},
            {"In a bullish engulfing pattern, the second candle",
                    "is green and its body covers the whole body of the red candle before it",
                    "is red and smaller than the first", "is a doji",
                    "gaps up and never trades lower",
                    "Buyers erased the prior candle's entire loss and more."},
            {"A morning star is made of",
                    "a big red candle, a small candle, then a big green candle",
                    "three green candles in a row", "a single doji",
                    "a big green candle then a big red one",
                    "The small middle candle is the pause; the third shows buyers taking "
                            + "over."},
    };

    // ---------- candlestick patterns ----------

    /** Bullish-leaning names; the bearish twin of each is the same chart turned over. */
    private static final String[] BULL = {"Hammer", "Inverted hammer", "Dragonfly doji",
            "Bullish engulfing", "Morning star", "Bullish harami", "Three white soldiers",
            "Piercing line", "Bullish marubozu"};
    private static final String[] BEAR = {"Shooting star", "Hanging man", "Gravestone doji",
            "Bearish engulfing", "Evening star", "Bearish harami", "Three black crows",
            "Dark cloud cover", "Bearish marubozu"};
    private static final String[] PATTERN_WHY = {
            "a small body at the top of the bar with a long wick below: sellers drove it "
                    + "down and buyers took it all back",
            "a small body at the bottom of the bar with a long wick above",
            "open and close at the same end of the bar, with one long wick",
            "a candle whose body swallows the whole body of the candle before it",
            "a big candle, then a small one that stalls, then a big one back the other way",
            "a small candle sitting inside the body of the big candle before it",
            "three solid candles in a row, each closing further than the last",
            "a candle that opens beyond the prior close and then closes past the middle "
                    + "of the prior body",
            "a full body with no wicks: one side in charge from open to close"};

    /** The two single-candle shapes read the other way up in their bearish form. */
    private static String shape(int k, boolean bear) {
        if (bear && k == 0) {
            return "a small body at the bottom of the bar with a long wick above: buyers "
                    + "drove it up and sellers took it all back";
        }
        if (bear && k == 1) return "a small body at the top of the bar with a long wick below";
        return PATTERN_WHY[k];
    }

    private static String a(String name) {
        String low = name.toLowerCase(java.util.Locale.US);
        return ("aeiou".indexOf(low.charAt(0)) >= 0 ? "an " : "a ") + low;
    }

    private static double[] bar(double o, double h, double l, double c) {
        return new double[]{o, Math.max(h, Math.max(o, c)), Math.min(l, Math.min(o, c)), c};
    }

    /** Adds n ordinary candles drifting by step each, and returns the last close. */
    private static double drift(List<double[]> out, Random r, double px, int n, double step,
                                double noise) {
        for (int i = 0; i < n; i++) {
            double o = px;
            double c = px + step + r.nextGaussian() * noise;
            if (Math.abs(c - o) < 0.08) c = o + (step >= 0 ? 0.12 : -0.12);
            out.add(bar(o, Math.max(o, c) + Math.abs(r.nextGaussian()) * noise * 0.7 + 0.03,
                    Math.min(o, c) - Math.abs(r.nextGaussian()) * noise * 0.7 - 0.03, c));
            px = c;
        }
        return px;
    }

    /** The bullish version of pattern k, added after a decline that ended at px. */
    private static int bullPattern(List<double[]> out, Random r, int k, double px) {
        double u = 0.85 + r.nextDouble() * 0.4;
        int from = out.size();
        switch (k) {
            case 0: // hammer
                out.add(bar(px, px + 0.28 * u + 0.04, px - 1.0 * u, px + 0.28 * u));
                break;
            case 1: // inverted hammer
                out.add(bar(px, px + 1.2 * u, px - 0.04, px + 0.26 * u));
                break;
            case 2: // dragonfly doji
                out.add(bar(px, px + 0.03, px - 1.0 * u, px + 0.02));
                break;
            case 3: { // bullish engulfing
                double c1 = px - 0.35 * u;
                out.add(bar(px, px + 0.08, c1 - 0.08, c1));
                out.add(bar(c1 - 0.12, px + 0.45 * u + 0.07, c1 - 0.2, px + 0.45 * u));
                break;
            }
            case 4: { // morning star
                double c1 = px - 1.0 * u;
                out.add(bar(px, px + 0.08, c1 - 0.08, c1));
                double o2 = c1 - 0.3 * u;
                out.add(bar(o2, o2 + 0.2, o2 - 0.18, o2 + 0.08));
                out.add(bar(o2 + 0.25, px - 0.2 * u + 0.08, o2 + 0.15, px - 0.2 * u));
                break;
            }
            case 5: { // bullish harami
                double c1 = px - 1.1 * u;
                out.add(bar(px, px + 0.08, c1 - 0.08, c1));
                out.add(bar(c1 + 0.3 * u, c1 + 0.68 * u, c1 + 0.24 * u, c1 + 0.6 * u));
                break;
            }
            case 6: { // three white soldiers
                double o = px;
                for (int i = 0; i < 3; i++) {
                    double c = o + 0.75 * u;
                    out.add(bar(o, c + 0.06, o - 0.06, c));
                    o = c - 0.25 * u;
                }
                break;
            }
            case 7: { // piercing line
                double c1 = px - 0.9 * u;
                out.add(bar(px, px + 0.07, c1 - 0.07, c1));
                out.add(bar(c1 - 0.28 * u, c1 + 0.66 * u, c1 - 0.34 * u, c1 + 0.6 * u));
                break;
            }
            default: // bullish marubozu
                out.add(bar(px, px + 1.1 * u, px, px + 1.1 * u));
                break;
        }
        return from;
    }

    private static void flip(List<double[]> bars, double around) {
        for (double[] b : bars) {
            double o = 2 * around - b[0], c = 2 * around - b[3];
            double h = 2 * around - b[2], l = 2 * around - b[1];
            b[0] = o;
            b[1] = h;
            b[2] = l;
            b[3] = c;
        }
    }

    private static double[][] array(List<double[]> bars) {
        return bars.toArray(new double[0][]);
    }

    private static Q choices(Q q, Random r, String right, List<String> wrong) {
        Collections.shuffle(wrong, r);
        List<String> all = new ArrayList<>();
        all.add(right);
        for (int i = 0; i < 3 && i < wrong.size(); i++) all.add(wrong.get(i));
        Collections.shuffle(all, r);
        q.answers = all.toArray(new String[0]);
        q.right = all.indexOf(right);
        return q;
    }

    /** A drawn pattern: either "name it" or "what does it hint at". */
    static Q pattern(Random r) {
        int k = r.nextInt(BULL.length);
        boolean bear = r.nextBoolean();
        List<double[]> bars = new ArrayList<>();
        double px = drift(bars, r, 100, 7 + r.nextInt(3), -0.34, 0.16);
        int from = bullPattern(bars, r, k, px);
        if (bear) flip(bars, 100);
        Q q = new Q();
        q.topic = CANDLES;
        q.candles = array(bars);
        q.markFrom = from;
        String name = bear ? BEAR[k] : BULL[k];
        String ctx = bear ? "an advance" : "a decline";
        boolean cont = k == 8;
        String hint = cont ? (bear ? "Strong selling: sellers were in charge the whole bar"
                : "Strong buying: buyers were in charge the whole bar")
                : (bear ? "A possible turn lower" : "A possible turn higher");
        if (r.nextInt(3) > 0) {
            q.text = "What is the shaded candlestick pattern called?";
            List<String> wrong = new ArrayList<>();
            for (int i = 0; i < BULL.length; i++) {
                if (i != k) {
                    wrong.add(BULL[i]);
                    wrong.add(BEAR[i]);
                } else {
                    wrong.add(bear ? BULL[i] : BEAR[i]);
                }
            }
            wrong.add("Doji");
            choices(q, r, name, wrong);
            q.why = name + ": " + shape(k, bear) + ". It shows up here after " + ctx
                    + ", which is what gives it this name. " + hint + ".";
        } else {
            q.text = "The shaded pattern is " + a(name)
                    + ". What does it usually hint at here?";
            List<String> wrong = new ArrayList<>();
            wrong.add(bear ? "A possible turn higher" : "A possible turn lower");
            wrong.add("Nothing: candles carry no information");
            wrong.add("That volume was zero");
            if (cont) wrong.add("Indecision: neither side won");
            else wrong.add("That the market was closed");
            choices(q, r, hint, wrong);
            q.why = name + " is " + shape(k, bear)
                    + ". After " + ctx + " it reads as: " + hint.toLowerCase(java.util.Locale.US)
                    + ". It is a hint, and traders usually wait for the next candle to "
                    + "confirm it.";
        }
        return q;
    }

    /** A plain doji in a drifting market. */
    static Q doji(Random r) {
        List<double[]> bars = new ArrayList<>();
        double px = drift(bars, r, 100, 8, r.nextBoolean() ? 0.3 : -0.3, 0.16);
        int from = bars.size();
        bars.add(bar(px, px + 0.55, px - 0.55, px + 0.02));
        Q q = new Q();
        q.topic = CANDLES;
        q.candles = array(bars);
        q.markFrom = from;
        q.text = "What is the shaded candle called?";
        List<String> wrong = new ArrayList<>();
        Collections.addAll(wrong, "Hammer", "Bullish marubozu", "Bearish engulfing",
                "Shooting star", "Three white soldiers");
        choices(q, r, "Doji", wrong);
        q.why = "Doji: the open and close are almost the same, with wicks on both sides. "
                + "Buyers and sellers fought to a draw, so it reads as indecision.";
        return q;
    }

    // ---------- support and resistance pictures ----------

    /**
     * A sideways market that turns at a floor and a ceiling. touches is how many turns
     * in all; returns the last close. The first leg heads for the ceiling.
     */
    private static double box(List<double[]> out, Random r, double floor, double ceiling,
                              int touches) {
        double px = (floor + ceiling) / 2;
        boolean up = true;
        for (int t = 0; t < touches; t++) {
            double target = up ? ceiling - 0.25 : floor + 0.25;
            int n = 3 + r.nextInt(3);
            double step = (target - px) / n;
            for (int i = 0; i < n; i++) {
                double o = px;
                double c = px + step + r.nextGaussian() * 0.12;
                c = Math.max(floor + 0.15, Math.min(ceiling - 0.15, c));
                double h = Math.min(ceiling - 0.05, Math.max(o, c) + Math.abs(r.nextGaussian()) * 0.14 + 0.03);
                double l = Math.max(floor + 0.05, Math.min(o, c) - Math.abs(r.nextGaussian()) * 0.14 - 0.03);
                // The last bar of the leg reaches the level itself.
                if (i == n - 1) {
                    if (up) h = ceiling + r.nextDouble() * 0.08;
                    else l = floor - r.nextDouble() * 0.08;
                }
                out.add(bar(o, h, l, c));
                px = c;
            }
            up = !up;
        }
        return px;
    }

    /** Four lettered lines over a ranging chart: which one is the support (or resistance)? */
    static Q whichLine(Random r) {
        double floor = 100, range = 4 + r.nextDouble() * 2, ceiling = floor + range;
        List<double[]> bars = new ArrayList<>();
        box(bars, r, floor, ceiling, 6);
        boolean askSupport = r.nextBoolean();
        // Five candidates; the one being asked about always stays in.
        double[] cand = {ceiling + range * 0.38, ceiling, floor + range * (0.4 + r.nextDouble() * 0.2),
                floor, floor - range * 0.38};
        int drop;
        do {
            drop = r.nextInt(5);
        } while (drop == (askSupport ? 3 : 1));
        double[] lines = new double[4];
        String[] names = {"A", "B", "C", "D"};
        int n = 0, rightAt = 0;
        for (int i = 0; i < 5; i++) {
            if (i == drop) continue;
            if (i == (askSupport ? 3 : 1)) rightAt = n;
            lines[n++] = cand[i];
        }
        Q q = new Q();
        q.topic = LEVELS;
        q.candles = array(bars);
        q.lines = lines;
        q.lineNames = names;
        q.text = "Which line marks the " + (askSupport ? "support" : "resistance") + "?";
        q.answers = new String[]{"Line A", "Line B", "Line C", "Line D"};
        q.right = rightAt;
        q.why = "Line " + names[rightAt] + ": price turned " + (askSupport ? "up" : "down")
                + " from it three times. A level is where price has actually reacted, "
                + "not just a line near the candles.";
        return q;
    }

    /** A range, then something happens at its edge. */
    static Q edgeEvent(Random r) {
        double floor = 100, range = 4 + r.nextDouble() * 1.5, ceiling = floor + range;
        List<double[]> bars = new ArrayList<>();
        int kind = r.nextInt(4);
        boolean top = kind == 0 || kind == 2;
        // End the range heading toward the edge where the event happens.
        double px = box(bars, r, floor, ceiling, top ? 5 : 4);
        int from = bars.size();
        double edge = top ? ceiling : floor;
        double s = top ? 1 : -1;
        if (kind == 0 || kind == 1) {
            // Breakout or breakdown: a big close beyond the edge, then follow-through.
            double c1 = edge + s * (1.1 + r.nextDouble() * 0.4);
            bars.add(top ? bar(px, c1 + 0.1, px - 0.08, c1) : bar(px, px + 0.08, c1 - 0.1, c1));
            double c2 = c1 + s * 0.45;
            bars.add(top ? bar(c1, c2 + 0.12, c1 - 0.15, c2) : bar(c1, c1 + 0.15, c2 - 0.12, c2));
        } else {
            // Rejection or bounce: a wick beyond the edge, a close back inside, then away.
            double tip = edge + s * (0.8 + r.nextDouble() * 0.3);
            double c1 = edge - s * 0.45;
            bars.add(top ? bar(px, tip, Math.min(px, c1) - 0.06, c1)
                    : bar(px, Math.max(px, c1) + 0.06, tip, c1));
            double c2 = c1 - s * 0.6;
            bars.add(top ? bar(c1, c1 + 0.1, c2 - 0.1, c2) : bar(c1, c2 + 0.1, c1 - 0.1, c2));
        }
        String[] all = {"A breakout above resistance", "A breakdown below support",
                "A rejection at resistance (a failed breakout)",
                "A bounce off support (a failed breakdown)"};
        String[] why = {
                "Price closed well above the ceiling of the range and kept going. A close "
                        + "beyond the level, with follow-through, is what separates a "
                        + "breakout from a poke.",
                "Price closed well below the floor of the range and kept going.",
                "The wick went above the ceiling but the candle closed back under it, and "
                        + "the next candle fell. Sellers defended the level.",
                "The wick went below the floor but the candle closed back above it, and "
                        + "the next candle rose. Buyers defended the level."};
        Q q = new Q();
        q.topic = r.nextBoolean() ? LEVELS : TRENDS;
        q.candles = array(bars);
        q.lines = new double[]{ceiling, floor};
        q.markFrom = from;
        q.text = "The dashed lines are the range's ceiling and floor. What do the shaded "
                + "candles show?";
        q.answers = all;
        q.right = kind;
        q.why = why[kind];
        return q;
    }

    /** Break of a level, a return to it, and a hold: what is the old level now? */
    static Q roleReversal(Random r) {
        double floor = 100, range = 4 + r.nextDouble(), ceiling = floor + range;
        boolean up = r.nextBoolean();
        List<double[]> bars = new ArrayList<>();
        double px = box(bars, r, floor, ceiling, up ? 5 : 4);
        double edge = up ? ceiling : floor;
        double s = up ? 1 : -1;
        // Out through the edge.
        double c = edge + s * 1.0;
        bars.add(up ? bar(px, c + 0.1, px - 0.08, c) : bar(px, px + 0.08, c - 0.1, c));
        double c2 = c + s * 0.7;
        bars.add(up ? bar(c, c2 + 0.1, c - 0.1, c2) : bar(c, c + 0.1, c2 - 0.1, c2));
        px = c2;
        // Back to the edge over three bars; the last one's wick touches it.
        int from = bars.size();
        for (int i = 0; i < 3; i++) {
            double o = px;
            double cl = px - s * 0.42;
            double reach = i == 2 ? edge + s * 0.04 : cl - s * 0.1;
            bars.add(up ? bar(o, o + 0.08, reach, cl) : bar(o, reach, o - 0.08, cl));
            px = cl;
        }
        // And away again.
        for (int i = 0; i < 2; i++) {
            double o = px;
            double cl = px + s * 0.6;
            bars.add(up ? bar(o, cl + 0.08, o - 0.06, cl) : bar(o, o + 0.06, cl - 0.08, cl));
            px = cl;
        }
        Q q = new Q();
        q.topic = LEVELS;
        q.candles = array(bars);
        q.lines = new double[]{edge};
        q.markFrom = from;
        q.text = "The dashed line was the " + (up ? "ceiling" : "floor") + " of the range. In "
                + "the shaded candles, what is it acting as?";
        List<String> wrong = new ArrayList<>();
        Collections.addAll(wrong, up ? "Resistance" : "Support", "Nothing: price ignored it",
                "A moving average");
        choices(q, r, up ? "Support" : "Resistance", wrong);
        q.why = up ? "Price broke above the old ceiling, came back to it, and held. Broken "
                + "resistance acting as support is called role reversal, and the return "
                + "trip is a retest."
                : "Price broke below the old floor, came back up to it, and was turned "
                + "away. Broken support acting as resistance is role reversal.";
        return q;
    }

    /** A zigzag: which way is it trending? */
    static Q trend(Random r) {
        int kind = r.nextInt(4);
        List<double[]> bars = new ArrayList<>();
        double px = 100;
        if (kind == 2) {
            box(bars, r, 100, 104.5, 6);
        } else {
            // Each leg: how many bars, and how far each one moves.
            double[][] legs = kind == 0
                    ? new double[][]{{4, 0.5}, {3, -0.24}, {4, 0.5}, {3, -0.24}, {4, 0.5}, {3, -0.24}}
                    : kind == 1
                    ? new double[][]{{4, -0.5}, {3, 0.24}, {4, -0.5}, {3, 0.24}, {4, -0.5}, {3, 0.24}}
                    // Up, a dip, up again; then a drop under that dip, a weak bounce, and lower.
                    : new double[][]{{4, 0.5}, {3, -0.24}, {4, 0.5}, {4, -0.55}, {3, 0.22}, {4, -0.55}};
            for (double[] leg : legs) px = drift(bars, r, px, (int) leg[0], leg[1], 0.1);
        }
        String[] all = {"An uptrend: higher highs and higher lows",
                "A downtrend: lower highs and lower lows",
                "A range: sideways between a floor and a ceiling",
                "A reversal: an uptrend that has rolled over into a decline"};
        String[] why = {
                "Each push up went further than the last, and each pullback stopped above "
                        + "the one before.",
                "Each bounce stopped lower than the last, and each drop went further.",
                "Price kept turning at about the same high and the same low. Neither side "
                        + "is in control.",
                "The first half made higher highs and higher lows; then price broke under "
                        + "its last pullback low and started making lower ones."};
        Q q = new Q();
        q.topic = TRENDS;
        q.candles = array(bars);
        q.text = "What is this chart doing?";
        q.answers = all;
        q.right = kind;
        q.why = why[kind];
        return q;
    }

    // ---------- dealing questions ----------

    /** Hands out the written questions in a shuffled order, without repeats until all are used. */
    static final class Deck {
        private final Random r;
        private final List<List<Integer>> left = new ArrayList<>();

        Deck(Random r) {
            this.r = r;
            for (int i = 0; i < 3; i++) left.add(new ArrayList<Integer>());
        }

        private Q written(int which) {
            String[][] bank = which == 0 ? BANK_LEVELS : which == 1 ? BANK_TRENDS : BANK_CANDLES;
            List<Integer> pile = left.get(which);
            if (pile.isEmpty()) {
                for (int i = 0; i < bank.length; i++) pile.add(i);
                Collections.shuffle(pile, r);
            }
            String[] row = bank[pile.remove(pile.size() - 1)];
            Q q = new Q();
            q.topic = which == 0 ? LEVELS : which == 1 ? TRENDS : CANDLES;
            q.text = row[0];
            List<String> wrong = new ArrayList<>();
            Collections.addAll(wrong, row[2], row[3], row[4]);
            choices(q, r, row[1], wrong);
            q.why = row[5];
            return q;
        }

        /** The next question for a topic. */
        Q next(int topic) {
            switch (topic) {
                case LEVELS: {
                    int k = r.nextInt(10);
                    return k < 3 ? whichLine(r) : k < 5 ? edgeEvent(r) : k < 7 ? roleReversal(r)
                            : written(0);
                }
                case CANDLES: {
                    int k = r.nextInt(10);
                    return k < 6 ? pattern(r) : k < 7 ? doji(r) : written(2);
                }
                case TRENDS: {
                    int k = r.nextInt(10);
                    return k < 3 ? trend(r) : k < 5 ? edgeEvent(r) : written(1);
                }
                case CONCEPTS:
                    return written(r.nextInt(3));
                default:
                    return next(1 + r.nextInt(3));
            }
        }
    }

    static int writtenCount() {
        return BANK_LEVELS.length + BANK_TRENDS.length + BANK_CANDLES.length;
    }

    // ---------- the picture ----------

    /** Draws a question's chart into w x h pixels; d is pixels per dp. */
    static void draw(FullChart.Pen p, Q q, float w, float h, float d) {
        p.rect(0, 0, w, h, FullChart.BG);
        if (q == null || q.candles == null) return;
        double[][] c = q.candles;
        int n = c.length;
        double max = -Double.MAX_VALUE, min = Double.MAX_VALUE;
        for (double[] b : c) {
            max = Math.max(max, b[1]);
            min = Math.min(min, b[2]);
        }
        if (q.lines != null) {
            for (double l : q.lines) {
                max = Math.max(max, l);
                min = Math.min(min, l);
            }
        }
        double pad = (max - min) * 0.09;
        max += pad;
        min -= pad;
        boolean named = q.lineNames != null;
        float left = 8 * d, right = w - (named ? 30 : 8) * d;
        float top = 8 * d, bottom = h - 8 * d;
        float sp = (right - left) / n;

        // The part to look at.
        if (q.markFrom >= 0 && q.markFrom < n) {
            p.rect(left + q.markFrom * sp - 2 * d, top, Math.min(right + 2 * d, left + n * sp + 2 * d),
                    bottom, 0x26FFFFFF);
        }
        // Lines: dashed, with a letter at the right when they are choices.
        if (q.lines != null) {
            for (int i = 0; i < q.lines.length; i++) {
                float y = y(q.lines[i], max, min, top, bottom);
                for (float x = left; x < right; x += 9 * d) {
                    p.line(x, y, Math.min(right, x + 5 * d), y, 1.4f * d, 0xFFFBBF24);
                }
                if (named && i < q.lineNames.length && q.lineNames[i] != null) {
                    p.text(q.lineNames[i], w - 15 * d, y + 5 * d, 14 * d, 0xFFFBBF24, 1, true);
                }
            }
        }
        float bw = Math.max(2, sp * 0.62f);
        float wick = Math.max(1, Math.min(2 * d, sp * 0.12f));
        for (int i = 0; i < n; i++) {
            float x = left + i * sp + sp / 2;
            boolean up = c[i][3] >= c[i][0];
            int col = up ? FullChart.UP : FullChart.DOWN;
            float yo = y(c[i][0], max, min, top, bottom), yc = y(c[i][3], max, min, top, bottom);
            float t = Math.min(yo, yc), b = Math.max(yo, yc);
            if (b - t < 1.5f * d) b = t + 1.5f * d;
            p.line(x, y(c[i][1], max, min, top, bottom), x, y(c[i][2], max, min, top, bottom),
                    wick, col);
            p.rect(x - bw / 2, t, x + bw / 2, b, col);
        }
    }

    private static float y(double v, double max, double min, float top, float bottom) {
        return top + (float) ((max - v) / (max - min)) * (bottom - top);
    }
}
