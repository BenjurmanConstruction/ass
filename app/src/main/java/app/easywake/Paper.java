package app.easywake;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/** Loads, saves and brings up to date the practice-trading book (PaperBook has the rules). */
final class Paper {
    private static final String KEY = "paperBook";

    private Paper() {
    }

    static PaperBook load(Context c) {
        return PaperBook.load(Prefs.getString(c, KEY));
    }

    static void save(Context c, PaperBook b) {
        Prefs.putString(c, KEY, b.save());
    }

    /**
     * Runs a chart's bars past the book's live trades in that symbol. Every finished bar
     * counts with its high and low; the bar still forming only counts as its latest price,
     * since its high and low may be from before you got in. Returns what happened.
     */
    static List<PaperBook.Event> apply(PaperBook b, String symbol, MarketData.Series s) {
        List<PaperBook.Event> out = new ArrayList<>();
        if (s == null || !s.ok() || s.hi == null || s.hi.length != s.values.length
                || b.live(symbol).isEmpty()) return out;
        int n = s.values.length;
        long[] t = java.util.Arrays.copyOf(s.times, n - 1);
        b.process(symbol, t, s.open, s.hi, s.lo, s.values, out);
        b.onPrice(symbol, s.values[n - 1], System.currentTimeMillis(), out);
        return out;
    }

    /**
     * Downloads fresh bars for every symbol with a live trade and applies them: this is how
     * stops and targets get hit while the chart (or the app) was closed. Call off the main
     * thread. prices gets each symbol's latest price.
     */
    static List<PaperBook.Event> sync(PaperBook b, java.util.Map<String, Double> prices) {
        List<PaperBook.Event> out = new ArrayList<>();
        List<String> symbols = new ArrayList<>();
        long oldest = Long.MAX_VALUE;
        for (PaperBook.Trade t : b.live(null)) {
            if (!symbols.contains(t.symbol)) symbols.add(t.symbol);
            oldest = Math.min(oldest, t.seen);
        }
        for (String sym : symbols) {
            // One-minute bars reach back five days; beyond that, five-minute ones.
            boolean recent = System.currentTimeMillis() - oldest < 4L * 86400000L;
            MarketData.Series s = MarketData.fetchBars(sym, recent ? 0 : 1, true);
            if (!s.ok()) continue;
            if (prices != null) prices.put(sym, s.values[s.values.length - 1]);
            synchronized (b) {
                out.addAll(apply(b, sym, s));
            }
        }
        return out;
    }
}
