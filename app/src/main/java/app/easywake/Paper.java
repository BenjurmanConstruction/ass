package app.easywake;

import android.content.Context;

/** Loads and saves the replay trainer's book of trades (PaperBook has the rules). */
final class Paper {
    private static final String KEY = "replayBook";

    private Paper() {
    }

    static PaperBook load(Context c) {
        String raw = Prefs.getString(c, KEY);
        // v61 briefly kept practice trades under another name: don't lose them.
        if (raw == null) raw = Prefs.getString(c, "paperBook");
        return PaperBook.load(raw);
    }

    static void save(Context c, PaperBook b) {
        Prefs.putString(c, KEY, b.save());
    }
}
