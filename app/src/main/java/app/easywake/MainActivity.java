package app.easywake;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.app.NotificationManager;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.CompoundButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Home screen: the list of alarms, plus the menu. */
public class MainActivity extends Activity {
    private LinearLayout root;
    private LinearLayout list;
    private TextView subtitle;
    private TextView joke;
    private LinearLayout strip;
    private LinearLayout theory;
    private int theoryGen;
    private TextView weather;
    private int builtTheme;
    private int stripGen;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);

        builtTheme = Ui.themeVersion;
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 18);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        TextView title = Ui.text(this, "Easy Wake", 30, Ui.TEXT);
        title.setTypeface(Ui.light());
        titles.addView(title);
        subtitle = Ui.text(this, "", 14, Ui.ACCENT);
        titles.addView(subtitle);
        header.addView(titles, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        ImageView menu = new ImageView(this);
        menu.setImageResource(R.drawable.ic_menu);
        menu.setScaleType(ImageView.ScaleType.CENTER);
        menu.setContentDescription("Menu");
        menu.setBackground(Ui.ripple(this, Ui.card(this, 24), 24));
        menu.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showMenu();
            }
        });
        header.addView(menu, new LinearLayout.LayoutParams(Ui.dp(this, 48), Ui.dp(this, 48)));
        root.addView(header, Ui.full(this, 0));

        // If the app crashed last time, say so and keep the reason to pass on for fixing.
        final String crash = CrashNote.read(this);
        if (crash != null) {
            final TextView note = Ui.text(this, "Easy Wake closed with an error last time. Tap "
                    + "here to see the details, so they can be passed on and fixed.", 13,
                    Ui.DANGER);
            note.setBackground(Ui.ripple(this, Ui.card(this, 14), 14));
            note.setPadding(Ui.dp(this, 14), Ui.dp(this, 10), Ui.dp(this, 14), Ui.dp(this, 10));
            note.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    new android.app.AlertDialog.Builder(MainActivity.this)
                            .setTitle("What went wrong")
                            .setMessage(crash)
                            .setPositiveButton("Copy", new android.content.DialogInterface
                                    .OnClickListener() {
                                @Override
                                public void onClick(android.content.DialogInterface d, int w) {
                                    android.content.ClipboardManager cm =
                                            (android.content.ClipboardManager) getSystemService(
                                                    CLIPBOARD_SERVICE);
                                    if (cm != null) {
                                        cm.setPrimaryClip(android.content.ClipData.newPlainText(
                                                "Easy Wake error", crash));
                                    }
                                    android.widget.Toast.makeText(MainActivity.this, "Copied. "
                                            + "Paste it to Claude.", android.widget.Toast
                                            .LENGTH_LONG).show();
                                }
                            })
                            .setNeutralButton("Clear it", new android.content.DialogInterface
                                    .OnClickListener() {
                                @Override
                                public void onClick(android.content.DialogInterface d, int w) {
                                    CrashNote.clear(MainActivity.this);
                                    note.setVisibility(View.GONE);
                                }
                            })
                            .setNegativeButton("Close", null).show();
                }
            });
            root.addView(note, Ui.full(this, 10));
        }

        // Today's weather for the chosen city. Tap to open the forecast.
        weather = Ui.text(this, "", 15, Ui.TEXT);
        weather.setBackground(Ui.ripple(this, Ui.card(this, 18), 18));
        weather.setPadding(Ui.dp(this, 16), Ui.dp(this, 11), Ui.dp(this, 16), Ui.dp(this, 11));
        weather.setMaxLines(1);
        weather.setEllipsize(android.text.TextUtils.TruncateAt.END);
        weather.setVisibility(View.GONE);
        weather.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, WeatherActivity.class));
            }
        });
        root.addView(weather, Ui.full(this, 14));

        // The three indexes at a glance. Tap to open the Market screen.
        strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setBackground(Ui.ripple(this, Ui.card(this, 18), 18));
        strip.setPadding(Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10));
        strip.setVisibility(View.GONE);
        strip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, MarketActivity.class));
            }
        });
        root.addView(strip, Ui.full(this, 10));

        // Market Theory at a glance: the score, the kind of market and day. Tap for all of it.
        theory = new LinearLayout(this);
        theory.setOrientation(LinearLayout.VERTICAL);
        theory.setBackground(Ui.ripple(this, Ui.card(this, 18), 18));
        theory.setPadding(Ui.dp(this, 16), Ui.dp(this, 11), Ui.dp(this, 16), Ui.dp(this, 12));
        theory.setVisibility(View.GONE);
        theory.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, TheoryActivity.class));
            }
        });
        root.addView(theory, Ui.full(this, 10));

        // Dad joke of the moment. Tap it for another.
        LinearLayout jokeCard = new LinearLayout(this);
        jokeCard.setOrientation(LinearLayout.VERTICAL);
        jokeCard.setBackground(Ui.ripple(this, Ui.card(this, 18), 18));
        jokeCard.setPadding(Ui.dp(this, 16), Ui.dp(this, 12), Ui.dp(this, 16), Ui.dp(this, 12));
        joke = Ui.text(this, "", 15, Ui.TEXT);
        jokeCard.addView(joke);
        TextView jokeHint = Ui.text(this, "Joke  \u2022  tap for another", 11, Ui.SUB);
        jokeCard.addView(jokeHint, Ui.full(this, 4));
        jokeCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                joke.setText(Jokes.next());
            }
        });
        root.addView(jokeCard, Ui.full(this, 10));

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        LinearLayout.LayoutParams sp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        sp.topMargin = Ui.dp(this, 12);
        root.addView(scroll, sp);

        Button add = Ui.button(this, "+  New alarm", true);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, EditActivity.class));
            }
        });
        root.addView(add, Ui.full(this, 12));

        // Small version stamp so it is easy to tell which build is installed.
        TextView version = Ui.text(this, "Version " + versionName(), 12, Ui.SUB);
        version.setGravity(Gravity.CENTER);
        root.addView(version, Ui.full(this, 8));

        setContentView(root);

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }
        Scheduler.rescheduleAll(this);
        Reminders.scheduleAll(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (builtTheme != Ui.themeVersion) {
            // Colors changed while another screen was open: rebuild with the new ones.
            recreate();
            return;
        }
        Bg.apply(this, root);
        joke.setText(Jokes.next());
        refresh();
        loadStrip();
        loadWeather();
        loadTheory();
    }

    /** Shows the saved Market Theory reading at once, then refreshes it if it's getting old. */
    private void loadTheory() {
        if (!Tree.owned(this, "m_rating") || Prefs.getInt(this, "marketHome", 1) != 1) {
            theory.setVisibility(View.GONE);
            return;
        }
        paintTheory();
        String[] saved = TheoryData.saved(this);
        long at = 0;
        try {
            if (saved != null) at = Long.parseLong(saved[0]);
        } catch (Exception e) {
            at = 0;
        }
        if (MarketData.netOff || System.currentTimeMillis() - at < 10 * 60000L) return;
        final int gen = ++theoryGen;
        new Thread(new Runnable() {
            @Override
            public void run() {
                TheoryData.get(MainActivity.this, 10 * 60000L);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (gen == theoryGen && !isFinishing()) paintTheory();
                    }
                });
            }
        }).start();
    }

    private void paintTheory() {
        String[] f = TheoryData.saved(this);
        theory.removeAllViews();
        LinearLayout head = new LinearLayout(this);
        head.setGravity(android.view.Gravity.CENTER_VERTICAL);
        head.addView(Ui.text(this, "Market Theory", 11, Ui.SUB),
                new LinearLayout.LayoutParams(0, -2, 1));
        theory.addView(head);
        theory.setVisibility(View.VISIBLE);
        if (f == null) {
            theory.addView(Ui.text(this, MarketData.netOff ? "Tap to open" : "Reading the "
                    + "market...", 14, Ui.SUB));
            return;
        }
        int score = 0;
        long at = 0;
        try {
            score = Integer.parseInt(f[1]);
            at = Long.parseLong(f[0]);
        } catch (Exception e) {
            score = 0;
        }
        int col = score >= 25 ? MarketData.UP : score <= -25 ? MarketData.DOWN : Ui.TEXT;
        head.addView(Ui.text(this, android.text.format.DateFormat.getTimeFormat(this).format(
                new java.util.Date(at)) + (System.currentTimeMillis() - at > 20 * 3600000L
                ? ", " + new java.text.SimpleDateFormat("EEE", java.util.Locale.US).format(
                new java.util.Date(at)) : ""), 11, Ui.SUB));
        // Newer readings carry the three scores and a one-line take.
        boolean three = f.length >= 7 && !f[5].isEmpty();
        TextView line = Ui.text(this, three ? f[5] : Rating.label(score) + " "
                + Rating.signed(score) + "   \u2022   " + f[2], three ? 14 : 16, col);
        theory.addView(line, Ui.full(this, 2));
        theory.addView(Ui.text(this, three ? f[2] + "  \u00b7  " + f[3] : f[3], 13, Ui.TEXT),
                Ui.full(this, 2));
        if (three && !f[6].isEmpty()) {
            theory.addView(Ui.text(this, f[6], 12, Ui.SUB), Ui.full(this, 4));
        }
        if (f.length >= 8 && !f[7].isEmpty()) {
            theory.addView(Ui.text(this, f[7], 12, Ui.SUB), Ui.full(this, 2));
        }
        if (!f[4].isEmpty()) {
            TextView play = Ui.text(this, f[4], 12, Ui.SUB);
            play.setMaxLines(3);
            play.setEllipsize(android.text.TextUtils.TruncateAt.END);
            theory.addView(play, Ui.full(this, 4));
        }
    }

    private void loadWeather() {
        if (!Tree.owned(this, "l_weather") || !Weather.hasCity(this) || MarketData.netOff
                || Prefs.getInt(this, "wxHome", 1) != 1) {
            weather.setVisibility(View.GONE);
            return;
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Weather.Report r = Weather.fetch(MainActivity.this);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        if (!r.ok) {
                            weather.setVisibility(View.GONE);
                            return;
                        }
                        String city = Weather.city(MainActivity.this);
                        int comma = city == null ? -1 : city.indexOf(',');
                        if (comma > 0) city = city.substring(0, comma);
                        String hiLo = r.hi.length > 0 ? "   H " + Weather.deg(r.hi[0]) + "  L "
                                + Weather.deg(r.lo[0]) : "";
                        weather.setText(Weather.icon(r.code) + "  " + Weather.deg(r.temp) + "  "
                                + Weather.describe(r.code) + hiLo + "   \u2022   " + city);
                        weather.setVisibility(View.VISIBLE);
                    }
                });
            }
        }).start();
    }

    /** Fetches the three indexes in the background and fills the strip. */
    private void loadStrip() {
        if (Prefs.getInt(this, "marketHome", 1) != 1 || MarketData.netOff) {
            strip.setVisibility(View.GONE);
            return;
        }
        final int gen = ++stripGen;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final MarketData.Series[] out = new MarketData.Series[MarketData.INDEXES.length];
                for (int i = 0; i < out.length; i++) {
                    out[i] = MarketData.fetch(MarketData.INDEXES[i], 0);
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (gen == stripGen && !isFinishing()) paintStrip(out);
                    }
                });
            }
        }).start();
    }

    private void paintStrip(MarketData.Series[] data) {
        strip.removeAllViews();
        boolean any = false;
        for (int i = 0; i < data.length; i++) {
            MarketData.Series s = data[i];
            LinearLayout col = new LinearLayout(this);
            col.setOrientation(LinearLayout.VERTICAL);
            col.setGravity(Gravity.CENTER_HORIZONTAL);
            col.addView(Ui.text(this, MarketData.INDEXES[i].name, 11, Ui.SUB));
            if (s.ok()) {
                any = true;
                TextView v = Ui.text(this, MarketData.fmt(s.last), 15, Ui.TEXT);
                v.setTypeface(Ui.medium());
                col.addView(v);
                double pct = s.pct();
                if (!Double.isNaN(pct)) {
                    col.addView(Ui.text(this, (pct >= 0 ? "\u25B2 +" : "\u25BC ")
                                    + MarketData.fmt(pct) + "%", 12,
                            pct >= 0 ? MarketData.UP : MarketData.DOWN));
                }
            } else {
                col.addView(Ui.text(this, "--", 15, Ui.SUB));
            }
            strip.addView(col, new LinearLayout.LayoutParams(0,
                    LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        }
        strip.setVisibility(any ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        refresh();
    }

    private void refresh() {
        list.removeAllViews();
        addWarnings();

        List<Alarm> alarms = Store.load(this);
        Collections.sort(alarms, new Comparator<Alarm>() {
            @Override
            public int compare(Alarm x, Alarm y) {
                return (x.hour * 60 + x.minute) - (y.hour * 60 + y.minute);
            }
        });
        paintSubtitle(alarms);

        if (alarms.isEmpty()) {
            TextView empty = Ui.text(this, "No alarms yet.\nTap \"New alarm\" to make one.",
                    17, Ui.SUB);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, Ui.dp(this, 70), 0, 0);
            list.addView(empty, Ui.full(this, 0));
            return;
        }
        for (Alarm a : alarms) {
            list.addView(row(a), rowParams());
        }
    }

    private void paintSubtitle(List<Alarm> alarms) {
        long now = System.currentTimeMillis();
        long next = Long.MAX_VALUE;
        for (Alarm a : alarms) {
            if (a.enabled) next = Math.min(next, a.nextTrigger(now));
            if (a.snoozeUntil > now) next = Math.min(next, a.snoozeUntil);
        }
        subtitle.setText(next == Long.MAX_VALUE ? "No alarm set"
                : "Next alarm in " + Ui.untilSpan(next));
    }

    private LinearLayout.LayoutParams rowParams() {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        p.bottomMargin = Ui.dp(this, 12);
        return p;
    }

    private View row(final Alarm a) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(Ui.ripple(this, Ui.card(this, 22), 22));
        row.setPadding(Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 16), Ui.dp(this, 16));

        LinearLayout left = new LinearLayout(this);
        left.setOrientation(LinearLayout.VERTICAL);

        final TextView time = Ui.text(this, Ui.timeText(this, a.hour, a.minute), 40,
                a.enabled ? Ui.TEXT : Ui.SUB);
        time.setTypeface(Ui.light());
        left.addView(time);

        StringBuilder sub = new StringBuilder();
        if (a.label != null && !a.label.isEmpty()) sub.append(a.label).append("  •  ");
        sub.append(Ui.daysText(a.days)).append("  •  ").append(a.soundText());
        if (a.snoozeUntil > System.currentTimeMillis()) sub.append("  •  Snoozed");
        left.addView(Ui.text(this, sub.toString(), 14, Ui.SUB));

        row.addView(left, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(a.enabled);
        Ui.tint(sw);
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton button, boolean on) {
                Alarm fresh = Store.get(MainActivity.this, a.id);
                if (fresh == null) return;
                fresh.enabled = on;
                if (!on) fresh.snoozeUntil = 0;
                Store.put(MainActivity.this, fresh);
                Scheduler.rescheduleAll(MainActivity.this);
                time.setTextColor(on ? Ui.TEXT : Ui.SUB);
                paintSubtitle(Store.load(MainActivity.this));
                if (on) {
                    Toast.makeText(MainActivity.this,
                            Ui.untilText(fresh.nextTrigger(System.currentTimeMillis())),
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
        row.addView(sw);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, EditActivity.class)
                        .putExtra("id", a.id));
            }
        });
        return row;
    }

    /** Slide-up menu sheet. */
    private void showMenu() {
        final Dialog d = new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xFF141A2B);
        float r = Ui.dp(this, 26);
        bg.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(bg);
        int pad = Ui.dp(this, 18);
        sheet.setPadding(pad, Ui.dp(this, 12), pad, Ui.dp(this, 26));

        View grip = new View(this);
        grip.setBackground(Ui.round(this, 0x55FFFFFF, 2));
        LinearLayout.LayoutParams gp = new LinearLayout.LayoutParams(Ui.dp(this, 44),
                Ui.dp(this, 4));
        gp.gravity = Gravity.CENTER_HORIZONTAL;
        gp.bottomMargin = Ui.dp(this, 14);
        sheet.addView(grip, gp);

        sheet.addView(Ui.heading(this, "Every day"), Ui.full(this, 4));
        sheet.addView(menuItem("Sleep sounds", "Fan, noise, or your own recording",
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(MainActivity.this, SleepActivity.class));
                    }
                }, d), Ui.full(this, 10));
        sheet.addView(menuItem("Calendar", "Month view with your alarm days marked",
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(MainActivity.this, CalendarActivity.class));
                    }
                }, d), Ui.full(this, 10));
        sheet.addView(menuItem("Memos", "Notes to self, optionally shown at wake-up",
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(MainActivity.this, MemoActivity.class));
                    }
                }, d), Ui.full(this, 10));
        sheet.addView(menuItem("Helper", "Ask for things in plain words",
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(MainActivity.this, AssistantActivity.class));
                    }
                }, d), Ui.full(this, 10));
        sheet.addView(Ui.heading(this, "Train and play"), Ui.full(this, 18));
        sheet.addView(menuItem("Brain gym", "24 tests, Sudoku, levels, streaks and high scores",
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(MainActivity.this, BrainActivity.class));
                    }
                }, d), Ui.full(this, 10));
        sheet.addView(menuItem("Games and tools", "Casino, arcade games, alerts, water, weather and more",
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(MainActivity.this, ToolsActivity.class));
                    }
                }, d), Ui.full(this, 10));
        sheet.addView(menuItem("Skill tree", "Spend Knowledge Points on games, lessons, perks",
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(MainActivity.this, TreeActivity.class));
                    }
                }, d), Ui.full(this, 10));
        sheet.addView(menuItem("My profile", "Your stats, your week, and what it says about you",
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(MainActivity.this, ProfileActivity.class));
                    }
                }, d), Ui.full(this, 10));
        sheet.addView(Ui.heading(this, "Money"), Ui.full(this, 18));
        sheet.addView(menuItem("Market", "Indexes, gold, oil, Bitcoin and your watchlist",
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(MainActivity.this, MarketActivity.class));
                    }
                }, d), Ui.full(this, 10));
        sheet.addView(Ui.heading(this, "Make it yours"), Ui.full(this, 18));
        sheet.addView(menuItem("Colors & night mode", "Accent color and dim modes for late nights",
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(MainActivity.this, ThemeActivity.class));
                    }
                }, d), Ui.full(this, 10));
        sheet.addView(menuItem("Background studio", "Color themes, your pictures, drawing",
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(MainActivity.this, BackgroundActivity.class));
                    }
                }, d), Ui.full(this, 10));
        sheet.addView(menuItem("Settings", "Internet switch, your name, about, uninstall",
                new Runnable() {
                    @Override
                    public void run() {
                        startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                    }
                }, d), Ui.full(this, 10));

        // Scrolls on small screens now that the menu is longer.
        ScrollView sheetScroll = new ScrollView(this);
        sheetScroll.addView(sheet);
        d.setContentView(sheetScroll);
        Window w = d.getWindow();
        if (w != null) {
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.BOTTOM);
        }
        d.show();
    }

    private View menuItem(String title, String sub, final Runnable action, final Dialog d) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setBackground(Ui.ripple(this, Ui.card(this, 18), 18));
        item.setPadding(Ui.dp(this, 18), Ui.dp(this, 14), Ui.dp(this, 18), Ui.dp(this, 14));
        TextView t = Ui.text(this, title, 18, Ui.TEXT);
        t.setTypeface(Ui.medium());
        item.addView(t);
        item.addView(Ui.text(this, sub, 13, Ui.SUB));
        item.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                d.dismiss();
                if (action != null) action.run();
            }
        });
        return item;
    }

    /** Opens Android's own "uninstall this app?" prompt. */
    private void uninstall() {
        try {
            startActivity(new Intent(Intent.ACTION_DELETE,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {
                Toast.makeText(this, "Hold the app icon on your home screen and tap Uninstall.",
                        Toast.LENGTH_LONG).show();
            }
        }
    }

    private String versionName() {
        try {
            return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception e) {
            return "";
        }
    }

    /** Shows a tappable notice for each phone setting that would stop alarms working. */
    private void addWarnings() {
        NotificationManager nm = getSystemService(NotificationManager.class);
        final Uri pkg = Uri.parse("package:" + getPackageName());

        if (nm != null && !nm.areNotificationsEnabled()) {
            addWarning("Notifications are off, so alarms can't show on screen. Tap to turn on.",
                    new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
        }
        if (Build.VERSION.SDK_INT >= 31 && !Scheduler.canExact(this)) {
            addWarning("Alarms may ring late until you allow \"Alarms & reminders\". Tap to allow.",
                    new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg));
        }
        if (Build.VERSION.SDK_INT >= 34 && nm != null && !nm.canUseFullScreenIntent()) {
            addWarning("Allow full-screen alarms so the Snooze and Stop buttons appear on the "
                            + "lock screen. Tap to allow.",
                    new Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg));
        }
    }

    private void addWarning(String msg, final Intent settings) {
        TextView t = Ui.text(this, msg, 15, Ui.TEXT);
        t.setBackground(Ui.round(this, Ui.WARN, 16));
        int pad = Ui.dp(this, 14);
        t.setPadding(pad, pad, pad, pad);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(settings);
                } catch (Exception e) {
                    try {
                        startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.parse("package:" + getPackageName())));
                    } catch (Exception ignored) {
                        // No settings screen available.
                    }
                }
            }
        });
        list.addView(t, rowParams());
    }
}
