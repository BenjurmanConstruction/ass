package app.easywake;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.text.DecimalFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Locale;

/** Downloads prices for the Market screens. Runs on background threads only. */
final class MarketData {
    static final String[] RANGE_LABELS = {"1D", "5D", "1M", "6M", "1Y", "5Y"};
    private static final String[] RANGE_Q = {
            "range=1d&interval=5m", "range=5d&interval=30m", "range=1mo&interval=1d",
            "range=6mo&interval=1d", "range=1y&interval=1d", "range=5y&interval=1wk"
    };
    private static final int[] FRED_DAYS = {12, 12, 35, 190, 370, 1830};
    private static final String AGENT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36";

    /** Set from Settings. When true the app makes no network connections at all. */
    static volatile boolean netOff = false;

    static final int UP = 0xFF66D19E;
    static final int DOWN = 0xFFFF7A7A;

    static final String[] LINE_NAMES = {
            "Auto", "Accent", "White", "Blue", "Purple", "Orange", "Pink", "Teal"
    };
    private static final int[] LINE_COLORS = {
            0, 0, 0xFFFFFFFF, 0xFF5AA0FF, 0xFFB39DDB, 0xFFFF9F45, 0xFFFF7EB6, 0xFF4FD1C5
    };

    /**
     * The color to draw a chart line in. "Auto" keeps green for up and red for down;
     * anything else is the color the user picked.
     */
    static int lineColor(Context c, int autoColor) {
        int i = Prefs.getInt(c, "chartLine", 0);
        if (i <= 0 || i >= LINE_COLORS.length) return autoColor;
        return i == 1 ? Ui.ACCENT : LINE_COLORS[i];
    }

    /** Swatch color for the picker (Auto shows green). */
    static int lineSwatch(int i) {
        if (i <= 0 || i >= LINE_COLORS.length) return UP;
        return i == 1 ? Ui.ACCENT : LINE_COLORS[i];
    }

    /** Something that can be charted. */
    static final class Sym {
        final String symbol;
        final String name;
        /** Matching series at the St. Louis Fed, used when the live source fails. */
        final String fred;

        Sym(String symbol, String name, String fred) {
            this.symbol = symbol;
            this.name = name;
            this.fred = fred;
        }
    }

    static final Sym[] INDEXES = {
            new Sym("^GSPC", "S&P 500", "SP500"),
            new Sym("^DJI", "Dow Jones", "DJIA"),
            new Sym("^IXIC", "Nasdaq", "NASDAQCOM"),
    };

    static final Sym[] EXTRAS = {
            new Sym("GC=F", "Gold", null),
            new Sym("CL=F", "Crude oil", null),
            new Sym("BTC-USD", "Bitcoin", null),
            new Sym("^TNX", "10-year Treasury yield", null),
            new Sym("^VIX", "VIX (fear gauge)", null),
            new Sym("DX-Y.NYB", "US dollar index", null),
            new Sym("^RUT", "Russell 2000", null),
            new Sym("ES=F", "S&P 500 futures", null),
            new Sym("NQ=F", "Nasdaq futures", null),
            new Sym("YM=F", "Dow futures", null),
            new Sym("SI=F", "Silver", null),
            new Sym("NG=F", "Natural gas", null),
    };

    static final String DEFAULT_EXTRAS = "GC=F,CL=F,BTC-USD";

    /** Result of loading one symbol. */
    static final class Series {
        double[] values = new double[0];
        /** Time of each value (epoch ms), same length as values. */
        long[] times = new long[0];
        /** Volume for each value, same length as values; zeros when unknown. */
        double[] volume = new double[0];
        /** Open / high / low for each bar (for candles). Empty when the source has none. */
        double[] open = new double[0];
        double[] hi = new double[0];
        double[] lo = new double[0];
        double last = Double.NaN;
        double prev = Double.NaN;
        double high = Double.NaN;
        double low = Double.NaN;
        /** True when from the live source; false when it is daily closes from the Fed. */
        boolean live;
        String error = "";
        /** Start and end of the regular trading session (epoch ms), or 0 if unknown. */
        long regStart;
        long regEnd;
        /** The exchange's offset from UTC (seconds), and its regular session as minutes after
         * local midnight (both -1 when it trades round the clock or it's unknown). */
        int gmtOffset;
        int sesStart = -1, sesEnd = -1;

        boolean ok() {
            return values.length >= 2 && !Double.isNaN(last);
        }

        double change() {
            return last - prev;
        }

        double pct() {
            return prev == 0 || Double.isNaN(prev) ? Double.NaN : (last - prev) / prev * 100;
        }
    }

    private MarketData() {}

    static String fmt(double v) {
        return new DecimalFormat("#,##0.00").format(v);
    }

    /** "+12.30 (+0.45%)" with an arrow. */
    static String changeText(Series s) {
        if (Double.isNaN(s.prev) || s.prev == 0) return "";
        double d = s.change();
        return (d >= 0 ? "▲ +" : "▼ ") + fmt(d) + "  (" + (d >= 0 ? "+" : "")
                + fmt(s.pct()) + "%)";
    }

    /** Cleans up a typed ticker, or returns null if it can't be one. */
    static String clean(String typed) {
        if (typed == null) return null;
        String t = typed.trim().toUpperCase(Locale.US);
        if (t.isEmpty() || t.length() > 12) return null;
        for (int i = 0; i < t.length(); i++) {
            char ch = t.charAt(i);
            boolean ok = (ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9')
                    || ch == '.' || ch == '-' || ch == '=' || ch == '^';
            if (!ok) return null;
        }
        return t;
    }

    static List<String> list(Context c, String key, String def) {
        String raw = Prefs.getString(c, key);
        if (raw == null) raw = def;
        List<String> out = new ArrayList<>();
        for (String part : raw.split(",")) {
            String t = part.trim();
            if (!t.isEmpty() && !out.contains(t)) out.add(t);
        }
        return out;
    }

    static void saveList(Context c, String key, List<String> items) {
        StringBuilder sb = new StringBuilder();
        for (String s : items) {
            if (sb.length() > 0) sb.append(',');
            sb.append(s);
        }
        Prefs.putString(c, key, sb.toString());
    }

    static Series fetch(Sym sym, int range) {
        return fetch(sym, range, false);
    }

    /** @param extended include pre-market and after-hours trades (1D and 5D only) */
    static Series fetch(Sym sym, int range, boolean extended) {
        if (range < 0 || range >= RANGE_Q.length) range = 0;
        Series s = fetchYahoo(sym, range, extended && range <= 1);
        if (s.ok() || sym.fred == null) return s;
        Series f = fetchFred(sym, range);
        if (f.ok()) return f;
        s.error = "Yahoo: " + s.error + "; Fed: " + f.error;
        return s;
    }

    /**
     * Finds tickers by symbol or company name. Each result is {symbol, name}.
     * Returns an empty list if the search service can't be reached.
     */
    static List<String[]> search(String query) {
        List<String[]> out = new ArrayList<>();
        try {
            String body = http("https://query1.finance.yahoo.com/v1/finance/search?q="
                    + URLEncoder.encode(query.trim(), "UTF-8")
                    + "&quotesCount=8&newsCount=0");
            JSONArray quotes = new JSONObject(body).optJSONArray("quotes");
            if (quotes == null) return out;
            for (int i = 0; i < quotes.length(); i++) {
                JSONObject q = quotes.getJSONObject(i);
                String symbol = q.optString("symbol", "");
                if (clean(symbol) == null) continue;
                String name = q.optString("shortname", q.optString("longname", symbol));
                String kind = q.optString("quoteType", "");
                out.add(new String[]{symbol, name + (kind.isEmpty() ? "" : "  (" + kind
                        .toLowerCase(Locale.US) + ")")});
            }
        } catch (Exception e) {
            out.clear();
        }
        return out;
    }

    private static void finish(Series s) {
        double hi = -Double.MAX_VALUE;
        double lo = Double.MAX_VALUE;
        for (double v : s.values) {
            if (v > hi) hi = v;
            if (v < lo) lo = v;
        }
        if (!Double.isNaN(s.last)) {
            if (s.last > hi) hi = s.last;
            if (s.last < lo) lo = s.last;
        }
        s.high = hi;
        s.low = lo;
    }

    /** The full chart's bar sizes, and how much history each loads (enough for a 200 MA). */
    static final String[] BAR_LABELS = {"1m", "5m", "15m", "30m", "1h", "D", "W", "M"};
    private static final String[] BAR_IV = {"1m", "5m", "15m", "30m", "60m", "1d", "1wk",
            "1mo"};
    private static final String[] BAR_RANGE = {"5d", "1mo", "1mo", "1mo", "6mo", "5y", "10y",
            "max"};
    /** Where the daily and monthly bars sit in the lists above. */
    static final int BAR_D = 5, BAR_M = 7;

    static boolean intraday(int bar) {
        return bar < BAR_D;
    }

    /**
     * Bars for the full chart. extended adds pre-market and after-hours (intraday bars only).
     * Fills the session hours so the chart can shade the extended part.
     */
    static Series fetchBars(String symbol, int bar, boolean extended) {
        if (bar < 0 || bar >= BAR_IV.length) bar = 2;
        String q = "range=" + BAR_RANGE[bar] + "&interval=" + BAR_IV[bar];
        return fetchQuery(new Sym(symbol, symbol, null), q, extended && intraday(bar), true);
    }

    /**
     * Regular-hours bars at any interval the source offers (like "2m" over "5d"), for
     * the setup rating, which reads more timeframes than the chart has buttons for.
     */
    static Series fetchInterval(String symbol, String interval, String range) {
        return fetchQuery(new Sym(symbol, symbol, null),
                "range=" + range + "&interval=" + interval, false, true);
    }

    private static Series fetchYahoo(Sym sym, int r, boolean extended) {
        return fetchQuery(sym, RANGE_Q[r], extended, r == 0);
    }

    private static Series fetchQuery(Sym sym, String query, boolean extended, boolean keepPrev) {
        Series s = new Series();
        s.live = true;
        String[] hosts = {"query1.finance.yahoo.com", "query2.finance.yahoo.com"};
        for (String host : hosts) {
            try {
                String body = http("https://" + host + "/v8/finance/chart/"
                        + URLEncoder.encode(sym.symbol, "UTF-8") + "?" + query
                        + (extended ? "&includePrePost=true" : ""));
                JSONObject res = new JSONObject(body).getJSONObject("chart")
                        .getJSONArray("result").getJSONObject(0);
                JSONObject meta = res.getJSONObject("meta");
                JSONArray closes = res.getJSONObject("indicators").getJSONArray("quote")
                        .getJSONObject(0).getJSONArray("close");
                JSONArray stamps = res.optJSONArray("timestamp");
                JSONArray vols = res.getJSONObject("indicators").getJSONArray("quote")
                        .getJSONObject(0).optJSONArray("volume");
                JSONObject quote = res.getJSONObject("indicators").getJSONArray("quote")
                        .getJSONObject(0);
                JSONArray opens = quote.optJSONArray("open");
                JSONArray highs = quote.optJSONArray("high");
                JSONArray lows = quote.optJSONArray("low");
                List<Double> vals = new ArrayList<>();
                List<Double> volList = new ArrayList<>();
                List<Double> openList = new ArrayList<>();
                List<Double> hiList = new ArrayList<>();
                List<Double> loList = new ArrayList<>();
                List<Long> timeList = new ArrayList<>();
                for (int i = 0; i < closes.length(); i++) {
                    if (closes.isNull(i)) continue;
                    double close = closes.getDouble(i);
                    vals.add(close);
                    openList.add(pick(opens, i, close));
                    hiList.add(pick(highs, i, close));
                    loList.add(pick(lows, i, close));
                    timeList.add(stamps != null && i < stamps.length()
                            ? stamps.optLong(i, 0) * 1000L : 0L);
                    volList.add(vols != null && i < vols.length() && !vols.isNull(i)
                            ? vols.optDouble(i, 0) : 0.0);
                }
                if (vals.size() < 2) {
                    s.error = "no prices returned";
                    continue;
                }
                s.values = toArray(vals);
                s.volume = toArray(volList);
                s.open = toArray(openList);
                s.hi = toArray(hiList);
                s.lo = toArray(loList);
                s.times = new long[timeList.size()];
                for (int i = 0; i < s.times.length; i++) s.times[i] = timeList.get(i);
                s.last = meta.optDouble("regularMarketPrice", s.values[s.values.length - 1]);
                s.prev = meta.optDouble("chartPreviousClose",
                        meta.optDouble("previousClose", Double.NaN));
                if (!keepPrev || Double.isNaN(s.prev)) s.prev = s.values[0];
                s.gmtOffset = meta.optInt("gmtoffset", 0);
                JSONObject period = meta.optJSONObject("currentTradingPeriod");
                JSONObject regular = period == null ? null : period.optJSONObject("regular");
                if (regular != null) {
                    s.regStart = regular.optLong("start", 0) * 1000L;
                    s.regEnd = regular.optLong("end", 0) * 1000L;
                    long a = regular.optLong("start", 0) + s.gmtOffset;
                    long b = regular.optLong("end", 0) + s.gmtOffset;
                    int sa = (int) (((a % 86400) + 86400) % 86400 / 60);
                    int sb = (int) (((b % 86400) + 86400) % 86400 / 60);
                    if (b - a < 23 * 3600 && sa != sb) {
                        s.sesStart = sa;
                        s.sesEnd = sb;
                    }
                }
                finish(s);
                s.error = "";
                return s;
            } catch (Exception e) {
                s.error = String.valueOf(e.getMessage());
            }
        }
        s.values = new double[0];
        return s;
    }

    private static Series fetchFred(Sym sym, int r) {
        Series s = new Series();
        s.live = false;
        try {
            Calendar c = Calendar.getInstance();
            c.add(Calendar.DAY_OF_YEAR, -FRED_DAYS[r]);
            String start = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(c.getTime());
            String body = http("https://fred.stlouisfed.org/graph/fredgraph.csv?id="
                    + sym.fred + "&cosd=" + start);
            List<Double> vals = new ArrayList<>();
            List<Long> timeList = new ArrayList<>();
            SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            String[] lines = body.split("\n");
            for (int i = 1; i < lines.length; i++) {
                String[] parts = lines[i].trim().split(",");
                if (parts.length < 2) continue;
                try {
                    double v = Double.parseDouble(parts[1]);
                    long t = 0;
                    try {
                        t = day.parse(parts[0]).getTime();
                    } catch (Exception e) {
                        t = 0;
                    }
                    vals.add(v);
                    timeList.add(t);
                } catch (NumberFormatException e) {
                    // Holidays are listed with a "." instead of a number.
                }
            }
            if (vals.size() >= 2) {
                s.values = toArray(vals);
                s.volume = new double[s.values.length];
                s.times = new long[timeList.size()];
                for (int i = 0; i < s.times.length; i++) s.times[i] = timeList.get(i);
                s.last = s.values[s.values.length - 1];
                s.prev = r <= 1 ? s.values[s.values.length - 2] : s.values[0];
                finish(s);
            } else {
                s.error = "no prices returned";
            }
        } catch (Exception e) {
            s.error = String.valueOf(e.getMessage());
        }
        return s;
    }

    private static double pick(JSONArray arr, int i, double fallback) {
        if (arr == null || i >= arr.length() || arr.isNull(i)) return fallback;
        return arr.optDouble(i, fallback);
    }

    private static double[] toArray(List<Double> list) {
        double[] out = new double[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = list.get(i);
        return out;
    }

    // ------------------------------------------------------------------ the quote line

    /** The newest price outside regular hours (pre-market, after hours or overnight). */
    static final class Quote {
        double price = Double.NaN, change = Double.NaN, pct = Double.NaN;
        double bid = Double.NaN, ask = Double.NaN;
        /** When it traded (epoch ms) and which session: "Pre-market", "After hours", "Overnight". */
        long time;
        String session = "";

        boolean ok() {
            return !Double.isNaN(price) && time > 0;
        }
    }

    private static String yCookie, yCrumb;

    /** Yahoo's quote line needs a cookie and a matching "crumb"; fetched once and kept. */
    private static synchronized boolean handshake(boolean fresh) {
        if (!fresh && yCookie != null && yCrumb != null) return true;
        yCookie = yCrumb = null;
        try {
            HttpURLConnection con = (HttpURLConnection) new URL("https://fc.yahoo.com")
                    .openConnection();
            con.setConnectTimeout(8000);
            con.setReadTimeout(8000);
            con.setInstanceFollowRedirects(false);
            con.setRequestProperty("User-Agent", AGENT);
            con.getResponseCode(); // 404 is normal here; the cookie still comes back
            StringBuilder ck = new StringBuilder();
            List<String> set = con.getHeaderFields().get("Set-Cookie");
            if (set == null) set = con.getHeaderFields().get("set-cookie");
            if (set != null) {
                for (String c : set) {
                    int semi = c.indexOf(';');
                    if (ck.length() > 0) ck.append("; ");
                    ck.append(semi > 0 ? c.substring(0, semi) : c);
                }
            }
            con.disconnect();
            if (ck.length() == 0) return false;
            String crumb = httpWith("https://query1.finance.yahoo.com/v1/test/getcrumb",
                    ck.toString()).trim();
            if (crumb.isEmpty() || crumb.length() > 40 || crumb.contains("<")
                    || crumb.contains("{")) return false;
            yCookie = ck.toString();
            yCrumb = crumb;
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * The latest pre-market, after-hours or overnight trade from Yahoo's quote line (the
     * number its website shows beside the close). Null if there isn't one or it can't be
     * reached; the chart itself never needs this.
     */
    static Quote extendedQuote(String symbol) {
        if (netOff) return null;
        for (int attempt = 0; attempt < 2; attempt++) {
            if (!handshake(attempt > 0)) continue;
            try {
                String body = httpWith("https://query1.finance.yahoo.com/v7/finance/quote?symbols="
                        + URLEncoder.encode(symbol, "UTF-8") + "&crumb="
                        + URLEncoder.encode(yCrumb, "UTF-8"), yCookie);
                JSONArray arr = new JSONObject(body).getJSONObject("quoteResponse")
                        .getJSONArray("result");
                if (arr.length() == 0) return null;
                return parseQuote(arr.getJSONObject(0));
            } catch (Exception e) {
                // Most likely a stale crumb: get a new one and try once more.
            }
        }
        return null;
    }

    /**
     * Picks the newest "...MarketPrice" that isn't the regular one (preMarketPrice,
     * postMarketPrice, overnightMarketPrice, whatever Yahoo names the next one).
     */
    static Quote parseQuote(JSONObject q) {
        long regTime = q.optLong("regularMarketTime", 0);
        Quote best = null;
        java.util.Iterator<String> keys = q.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            if (!k.endsWith("MarketPrice") || k.startsWith("regular")) continue;
            String stem = k.substring(0, k.length() - "Price".length());
            long t = q.optLong(stem + "Time", 0);
            double p = q.optDouble(k, Double.NaN);
            if (Double.isNaN(p) || t <= regTime) continue;
            if (best != null && t * 1000L <= best.time) continue;
            best = new Quote();
            best.price = p;
            best.time = t * 1000L;
            best.change = q.optDouble(stem + "Change", Double.NaN);
            best.pct = q.optDouble(stem + "ChangePercent", Double.NaN);
            String name = stem.substring(0, stem.length() - "Market".length());
            best.session = name.equals("pre") ? "Pre-market" : name.equals("post")
                    ? "After hours" : name.isEmpty() ? "Extended"
                    : Character.toUpperCase(name.charAt(0)) + name.substring(1);
        }
        if (best != null) {
            best.bid = q.optDouble("bid", Double.NaN);
            best.ask = q.optDouble("ask", Double.NaN);
        }
        return best;
    }

    private static String httpWith(String url, String cookie) throws Exception {
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        try {
            con.setConnectTimeout(8000);
            con.setReadTimeout(10000);
            con.setRequestProperty("User-Agent", AGENT);
            con.setRequestProperty("Accept", "application/json,text/plain,*/*");
            con.setRequestProperty("Cookie", cookie);
            int code = con.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code);
            try (InputStream in = con.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0 && out.size() < 1000000) out.write(buf, 0, n);
                return out.toString("UTF-8");
            }
        } finally {
            con.disconnect();
        }
    }

    /**
     * Daily closes over three months for up to 20 tickers in one request (Yahoo's "spark"
     * feed). One array per ticker, in the order asked; null where a ticker didn't come back.
     */
    static double[][] spark(String[] symbols) {
        return spark(symbols, "3mo", "1d");
    }

    /** The same feed for any span: "1d" with "5m" gives the latest session's 5-minute closes. */
    static double[][] spark(String[] symbols, String range, String interval) {
        double[][] out = new double[symbols.length][];
        if (netOff) return out;
        try {
            StringBuilder q = new StringBuilder();
            for (int i = 0; i < symbols.length; i++) {
                q.append(i == 0 ? "" : ",").append(URLEncoder.encode(symbols[i], "UTF-8"));
            }
            JSONObject root = new JSONObject(http(
                    "https://query1.finance.yahoo.com/v8/finance/spark?symbols=" + q
                            + "&range=" + range + "&interval=" + interval));
            for (int i = 0; i < symbols.length; i++) {
                JSONArray close = null;
                // Newer shape: {"AAPL": {"close": [...]}}
                JSONObject one = root.optJSONObject(symbols[i]);
                if (one != null) close = one.optJSONArray("close");
                // Older shape: {"spark": {"result": [{"symbol", "response": [chart]}]}}
                JSONObject spark = root.optJSONObject("spark");
                JSONArray res = spark == null ? null : spark.optJSONArray("result");
                for (int k = 0; close == null && res != null && k < res.length(); k++) {
                    JSONObject r = res.getJSONObject(k);
                    if (!symbols[i].equalsIgnoreCase(r.optString("symbol"))) continue;
                    close = r.getJSONArray("response").getJSONObject(0)
                            .getJSONObject("indicators").getJSONArray("quote")
                            .getJSONObject(0).optJSONArray("close");
                }
                if (close == null) continue;
                List<Double> v = new ArrayList<>();
                for (int k = 0; k < close.length(); k++) {
                    double x = close.optDouble(k, Double.NaN);
                    if (!Double.isNaN(x)) v.add(x);
                }
                out[i] = new double[v.size()];
                for (int k = 0; k < out[i].length; k++) out[i][k] = v.get(k);
            }
        } catch (Exception e) {
            // Leave what didn't load as null.
        }
        return out;
    }

    /** When each ticker reports earnings next (epoch ms, 0 unknown), or null if it failed. */
    /**
     * Per symbol: {today's volume, today's percent change, the latest earnings time in ms
     * (0 unknown)}, or null if the quote feed can't be had. A row is null where a symbol
     * didn't come back.
     */
    static double[][] quotes(String[] symbols) {
        if (netOff) return null;
        for (int attempt = 0; attempt < 2; attempt++) {
            if (!handshake(attempt > 0)) continue;
            try {
                StringBuilder q = new StringBuilder();
                for (int i = 0; i < symbols.length; i++) {
                    q.append(i == 0 ? "" : ",").append(symbols[i]);
                }
                String body = httpWith("https://query1.finance.yahoo.com/v7/finance/quote?symbols="
                        + URLEncoder.encode(q.toString(), "UTF-8") + "&crumb="
                        + URLEncoder.encode(yCrumb, "UTF-8"), yCookie);
                JSONArray arr = new JSONObject(body).getJSONObject("quoteResponse")
                        .getJSONArray("result");
                double[][] out = new double[symbols.length][];
                for (int k = 0; k < arr.length(); k++) {
                    JSONObject o = arr.getJSONObject(k);
                    for (int i = 0; i < symbols.length; i++) {
                        if (!symbols[i].equalsIgnoreCase(o.optString("symbol"))) continue;
                        out[i] = new double[]{o.optDouble("regularMarketVolume", 0),
                                o.optDouble("regularMarketChangePercent", Double.NaN),
                                o.optLong("earningsTimestamp", 0) * 1000.0};
                    }
                }
                return out;
            } catch (Exception e) {
                // Most likely a stale crumb: get a new one and try once more.
            }
        }
        return null;
    }

    static long[] earnings(String[] symbols) {
        if (netOff) return null;
        for (int attempt = 0; attempt < 2; attempt++) {
            if (!handshake(attempt > 0)) continue;
            try {
                StringBuilder q = new StringBuilder();
                for (int i = 0; i < symbols.length; i++) {
                    q.append(i == 0 ? "" : ",").append(symbols[i]);
                }
                String body = httpWith("https://query1.finance.yahoo.com/v7/finance/quote?symbols="
                        + URLEncoder.encode(q.toString(), "UTF-8") + "&crumb="
                        + URLEncoder.encode(yCrumb, "UTF-8"), yCookie);
                JSONArray arr = new JSONObject(body).getJSONObject("quoteResponse")
                        .getJSONArray("result");
                long[] out = new long[symbols.length];
                long now = System.currentTimeMillis();
                for (int k = 0; k < arr.length(); k++) {
                    JSONObject o = arr.getJSONObject(k);
                    for (int i = 0; i < symbols.length; i++) {
                        if (!symbols[i].equalsIgnoreCase(o.optString("symbol"))) continue;
                        long t = o.optLong("earningsTimestamp", 0) * 1000L;
                        long start = o.optLong("earningsTimestampStart", 0) * 1000L;
                        // A date already gone means the next one is the "start" estimate.
                        out[i] = t > now - 86400000L ? t : start;
                    }
                }
                return out;
            } catch (Exception e) {
                // Most likely a stale crumb: get a new one and try once more.
            }
        }
        return null;
    }

    /** Each ticker's market value in dollars (0 unknown), or null if the request failed. */
    static double[] caps(String[] symbols) {
        if (netOff) return null;
        for (int attempt = 0; attempt < 2; attempt++) {
            if (!handshake(attempt > 0)) continue;
            try {
                StringBuilder q = new StringBuilder();
                for (int i = 0; i < symbols.length; i++) {
                    q.append(i == 0 ? "" : ",").append(symbols[i]);
                }
                String body = httpWith("https://query1.finance.yahoo.com/v7/finance/quote?symbols="
                        + URLEncoder.encode(q.toString(), "UTF-8") + "&fields=marketCap&crumb="
                        + URLEncoder.encode(yCrumb, "UTF-8"), yCookie);
                JSONArray arr = new JSONObject(body).getJSONObject("quoteResponse")
                        .getJSONArray("result");
                double[] out = new double[symbols.length];
                for (int k = 0; k < arr.length(); k++) {
                    JSONObject o = arr.getJSONObject(k);
                    for (int i = 0; i < symbols.length; i++) {
                        if (symbols[i].equalsIgnoreCase(o.optString("symbol"))) {
                            out[i] = o.optDouble("marketCap", 0);
                        }
                    }
                }
                return out;
            } catch (Exception e) {
                // Most likely a stale crumb: get a new one and try once more.
            }
        }
        return null;
    }

    /** Like http(), for one big file: reads up to max bytes. */
    static String httpBig(String url, int max) throws Exception {
        if (netOff) throw new Exception("internet is switched off in Settings");
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        try {
            con.setConnectTimeout(10000);
            con.setReadTimeout(20000);
            con.setRequestProperty("User-Agent", AGENT);
            con.setRequestProperty("Accept", "application/json,*/*");
            int code = con.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code);
            try (InputStream in = con.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream(1 << 20);
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0 && out.size() < max) out.write(buf, 0, n);
                return out.toString("UTF-8");
            }
        } finally {
            con.disconnect();
        }
    }

    static String http(String url) throws Exception {
        if (netOff) throw new Exception("internet is switched off in Settings");
        HttpURLConnection con = (HttpURLConnection) new URL(url).openConnection();
        try {
            con.setConnectTimeout(10000);
            con.setReadTimeout(12000);
            con.setRequestProperty("User-Agent", AGENT);
            con.setRequestProperty("Accept", "application/json,text/csv,*/*");
            int code = con.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code);
            try (InputStream in = con.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    if (out.size() > 4000000) break;
                }
                return out.toString("UTF-8");
            }
        } finally {
            con.disconnect();
        }
    }
}
