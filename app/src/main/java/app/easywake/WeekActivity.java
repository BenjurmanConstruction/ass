package app.easywake;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Calendar;
import java.util.List;

/**
 * Week ahead: this week's market-moving reports day by day, what a strong or weak
 * number usually means for rates, what traders expect from the next Fed decision, and
 * the switches for the Sunday and before-the-report heads-ups.
 */
public class WeekActivity extends Activity {
    private LinearLayout root;
    private LinearLayout oddsCard;
    private boolean alive = true;
    private int loadId;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Tree.owned(this, "m_econ")) {
            Toast.makeText(this, "Unlock the Economic calendar in the skill tree first.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 18);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        Bg.apply(this, scroll);
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        WeekAlerts.schedule(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Rebuilt each time so events added on the Calendar screen show up on return.
        if (root != null) paint();
    }

    @Override
    protected void onDestroy() {
        alive = false;
        super.onDestroy();
    }

    private LinearLayout card() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this, 18));
        card.setPadding(Ui.dp(this, 18), Ui.dp(this, 12), Ui.dp(this, 18), Ui.dp(this, 14));
        return card;
    }

    private void paint() {
        root.removeAllViews();
        root.addView(Ui.topBar(this, "Week ahead"), Ui.full(this, 0));

        Calendar now = Calendar.getInstance();
        long nowMs = now.getTimeInMillis();
        int today = Econ.ymd(now);
        int mon = Econ.weekStart(now);
        int fri = Econ.addDays(mon, 4);
        List<Econ.Ev> week = Econ.between(mon, fri);
        List<Econ.Ev> next = Econ.between(Econ.addDays(mon, 7), Econ.addDays(mon, 11));

        // The verdict for the week.
        LinearLayout head = card();
        TextView rating = Ui.text(this, Econ.rating(Econ.level(week)), 26, Ui.ACCENT);
        rating.setTypeface(Ui.medium());
        head.addView(rating);
        head.addView(Ui.text(this, Econ.dayLong(mon) + " to " + Econ.dayLong(fri)
                + (today < mon ? "  •  the coming week" : ""), 13, Ui.SUB), Ui.full(this, 2));
        String movers = Econ.names(week, 2);
        head.addView(Ui.text(this, movers.isEmpty()
                ? "No big scheduled reports. One-off news can still move things."
                : "Market movers: " + movers + ".", 15, Ui.TEXT), Ui.full(this, 8));
        String after = Econ.nextLine(next);
        if (!after.isEmpty()) {
            head.addView(Ui.text(this, after, 15, Ui.TEXT), Ui.full(this, 4));
        }
        root.addView(head, Ui.full(this, 16));

        // What traders expect from the Fed.
        root.addView(Ui.heading(this, "Rate odds"), Ui.full(this, 24));
        oddsCard = card();
        root.addView(oddsCard, Ui.full(this, 10));
        paintOdds(null);
        loadOdds();

        // Day by day.
        List<Events.Event> mine = Events.load(this);
        boolean anyDay = false;
        for (int i = 0; i < 5; i++) {
            int day = Econ.addDays(mon, i);
            List<Econ.Ev> evs = Econ.on(day);
            List<Events.Event> own = Events.on(mine, Events.dayOf(Econ.cal(day)));
            if (evs.isEmpty() && own.isEmpty()) continue;
            anyDay = true;
            root.addView(Ui.heading(this, Econ.dayLong(day)
                    + (day == today ? "  •  today" : "")), Ui.full(this, 24));
            for (Econ.Ev e : evs) root.addView(eventCard(e, nowMs), Ui.full(this, 10));
            if (!own.isEmpty()) {
                LinearLayout c = card();
                c.addView(Ui.text(this, "From your calendar", 12, Ui.SUB));
                for (Events.Event o : own) {
                    c.addView(Ui.text(this, "• " + Events.line(this, o), 15, Ui.TEXT),
                            Ui.full(this, 4));
                }
                root.addView(c, Ui.full(this, 10));
            }
        }
        if (!anyDay) {
            root.addView(Ui.text(this, "Nothing scheduled this week.", 15, Ui.TEXT),
                    Ui.full(this, 24));
        }
        root.addView(Ui.text(this, "Every Thursday morning the weekly jobless claims "
                + "number also comes out. It is a quick read on layoffs.", 13, Ui.SUB),
                Ui.full(this, 14));

        // The week after.
        root.addView(Ui.heading(this, "Next week"), Ui.full(this, 24));
        LinearLayout nextCard = card();
        if (next.isEmpty()) {
            nextCard.addView(Ui.text(this, "Nothing major scheduled.", 15, Ui.TEXT));
        }
        for (int i = 0; i < next.size(); i++) {
            Econ.Ev e = next.get(i);
            nextCard.addView(Ui.text(this, Econ.dayLong(e.day) + "  •  "
                    + Econ.clock(Econ.at(e)), 12, Ui.ACCENT), Ui.full(this, i == 0 ? 0 : 10));
            nextCard.addView(Ui.text(this, Econ.NAMES[e.type] + "  •  Impact: "
                    + Econ.IMPACT[e.type], 15, Ui.TEXT));
        }
        root.addView(nextCard, Ui.full(this, 10));

        // Heads-ups.
        root.addView(Ui.heading(this, "Heads-up notifications"), Ui.full(this, 24));
        root.addView(toggle("Sunday 6 PM: the week ahead", "weekSun"), Ui.full(this, 10));
        root.addView(toggle("1 hour before big reports", "weekMorn"), Ui.full(this, 10));

        Button econ = Ui.button(this, "Latest numbers and all dates", false);
        econ.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(WeekActivity.this, EconActivity.class));
            }
        });
        root.addView(econ, Ui.full(this, 24));
        Button add = Ui.button(this, "+  Add my own event", false);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(WeekActivity.this, CalendarActivity.class));
            }
        });
        root.addView(add, Ui.full(this, 10));
        root.addView(Ui.text(this, "Add hearings, earnings or anything else to the "
                + "Calendar and it shows up here on its day. Times are in your phone's "
                + "time zone. Report dates are built into the app and can change. "
                + "\"Usually\" is not \"always\": markets often react to the details, "
                + "or to what was already expected. This is information, not advice.",
                12, Ui.SUB), Ui.full(this, 14));
    }

    private View eventCard(Econ.Ev e, long nowMs) {
        LinearLayout c = card();
        if (Econ.LEVEL[e.type] >= 3) {
            android.graphics.drawable.GradientDrawable bg = Ui.card(this, 18);
            bg.setStroke(Ui.dp(this, 2), Ui.ACCENT);
            c.setBackground(bg);
        }
        TextView name = Ui.text(this, Econ.NAMES[e.type], 17, Ui.TEXT);
        name.setTypeface(Ui.medium());
        c.addView(name);
        long at = Econ.at(e);
        c.addView(Ui.text(this, Econ.clock(at) + (at <= nowMs ? "  •  released" : "")
                + "  •  Impact: " + Econ.IMPACT[e.type], 13, Ui.ACCENT), Ui.full(this, 4));
        c.addView(Ui.text(this, Econ.HAWK[e.type], 13, Ui.TEXT), Ui.full(this, 8));
        c.addView(Ui.text(this, Econ.DOVE[e.type], 13, Ui.TEXT), Ui.full(this, 6));
        return c;
    }

    private View toggle(String title, final String key) {
        final Ui.Row row = Ui.row(this, title, Prefs.getInt(this, key, 1) == 1 ? "On" : "Off");
        row.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int now = Prefs.getInt(WeekActivity.this, key, 1) == 1 ? 0 : 1;
                Prefs.putInt(WeekActivity.this, key, now);
                row.value.setText(now == 1 ? "On" : "Off");
                WeekAlerts.schedule(WeekActivity.this);
            }
        });
        return row.view;
    }

    private void paintOdds(RateOdds.Result r) {
        oddsCard.removeAllViews();
        if (r == null) {
            oddsCard.addView(Ui.text(this, MarketData.netOff
                    ? "Internet is switched off in Settings, so rate odds can't be loaded."
                    : "Loading what traders expect from the Fed...", 14, Ui.SUB));
            return;
        }
        if (r.fedDay == 0) {
            oddsCard.addView(Ui.text(this, "The Fed dates built into this version have "
                    + "all passed. Update the app for the new schedule.", 14, Ui.SUB));
            return;
        }
        long days = Math.round((Econ.cal(r.fedDay).getTimeInMillis()
                - Econ.cal(Econ.ymd(Calendar.getInstance())).getTimeInMillis()) / 86400000.0);
        String when = days <= 0 ? "today" : (days == 1 ? "tomorrow" : "in " + days + " days");
        oddsCard.addView(Ui.text(this, "Next Fed decision: " + Econ.dayLong(r.fedDay)
                + ", " + when, 13, Ui.ACCENT));
        if (!r.ok) {
            oddsCard.addView(Ui.text(this, "Couldn't work out the odds right now. Check "
                    + "your internet, or use the official tool:", 14, Ui.SUB),
                    Ui.full(this, 6));
            oddsCard.addView(fedWatchLink(), Ui.full(this, 8));
            return;
        }
        TextView main = Ui.text(this, r.text, 16, Ui.TEXT);
        main.setTypeface(Ui.medium());
        oddsCard.addView(main, Ui.full(this, 6));
        oddsCard.addView(Ui.text(this, r.detail, 12, Ui.SUB), Ui.full(this, 6));
        oddsCard.addView(fedWatchLink(), Ui.full(this, 8));
    }

    /** Opens CME's own FedWatch page in the browser. */
    private View fedWatchLink() {
        TextView link = Ui.text(this, "Open CME FedWatch  \u2197", 14, Ui.ACCENT);
        link.setTypeface(Ui.medium());
        link.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        link.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                            "https://www.cmegroup.com/markets/interest-rates/"
                                    + "cme-fedwatch-tool.html")));
                } catch (Exception e) {
                    Toast.makeText(WeekActivity.this, "No browser found to open it.",
                            Toast.LENGTH_LONG).show();
                }
            }
        });
        return link;
    }

    private void loadOdds() {
        if (MarketData.netOff) return;
        final int id = ++loadId;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final RateOdds.Result r = RateOdds.load(System.currentTimeMillis());
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (!alive || isFinishing() || id != loadId) return;
                        paintOdds(r);
                    }
                });
            }
        }).start();
    }
}
