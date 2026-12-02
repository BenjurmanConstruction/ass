package app.easywake;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * Stopwatch: eight kinds of timing on one screen (stopwatch with laps, countdown, intervals,
 * focus sessions, a two-player game clock, several stopwatches at once, kitchen timers,
 * breathing). The view draws; Watches keeps time; this saves, beeps and asks.
 */
public class StopwatchActivity extends Activity implements StopwatchView.Host {
    /** True while the screen is in front, so the alarm does not double up on its beeps. */
    static volatile boolean visible;

    private StopwatchView view;
    private Watches.All all;
    private ToneGenerator tones;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Tree.owned(this, "l_stopwatch")) {
            Toast.makeText(this, "Unlock Stopwatch in the skill tree first.", Toast.LENGTH_LONG)
                    .show();
            finish();
            return;
        }
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        Ui.loadTheme(this);
        all = Watches.All.load(Prefs.getString(this, StopwatchAlerts.KEY));
        view = new StopwatchView(this, all, this, Ui.ACCENT, Ui.TEXT);
        setContentView(view);
    }

    @Override
    protected void onResume() {
        super.onResume();
        visible = true;
        if (view != null) {
            // The alarm may have marked things finished while the screen was shut.
            Watches.All saved = Watches.All.load(Prefs.getString(this, StopwatchAlerts.KEY));
            all.timer.rang |= saved.timer.rang && all.timer.done(now());
            for (int i = 0; i < all.kitchen.size() && i < saved.kitchen.size(); i++) {
                all.kitchen.get(i).rang |= saved.kitchen.get(i).rang && all.kitchen.get(i).done(now());
            }
            view.invalidate();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (view != null) saved();
        visible = false;
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (tones != null) {
            tones.release();
            tones = null;
        }
    }

    // ================================================================== what the view asks for

    @Override
    public long now() {
        return System.currentTimeMillis();
    }

    @Override
    public void saved() {
        Prefs.putString(this, StopwatchAlerts.KEY, all.save());
        StopwatchAlerts.schedule(this);
    }

    @Override
    public void back() {
        finish();
    }

    @Override
    public void sound(int kind) {
        try {
            if (kind == StopwatchView.S_TAP) {
                Sfx.play(this, Sfx.CLICK);
                return;
            }
            if (tones == null) tones = new ToneGenerator(AudioManager.STREAM_ALARM, 90);
            if (kind == StopwatchView.S_DONE) {
                tones.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 1400);
            } else if (kind == StopwatchView.S_PHASE) {
                tones.startTone(ToneGenerator.TONE_PROP_BEEP2, 350);
            } else {
                tones.startTone(ToneGenerator.TONE_PROP_BEEP, 120);
            }
        } catch (RuntimeException e) {
            // No sound is not worth stopping the clock for.
        }
    }

    @Override
    public void ask(int what, final int arg) {
        switch (what) {
            case StopwatchView.ASK_TIMER:
                askTime("Timer length", (int) (all.timer.total / 1000), null, new Got() {
                    @Override
                    public void got(String name, int seconds) {
                        view.setTimer(seconds);
                    }
                });
                break;
            case StopwatchView.ASK_INTERVALS:
                askIntervals();
                break;
            case StopwatchView.ASK_FOCUS:
                list("Focus sessions", Watches.POMO_NAMES, new Picked() {
                    @Override
                    public void picked(int i) {
                        view.setFocus(i);
                    }
                });
                break;
            case StopwatchView.ASK_BREATH:
                list("Breathing pattern", Watches.BREATH_NAMES, new Picked() {
                    @Override
                    public void picked(int i) {
                        view.setBreath(i);
                    }
                });
                break;
            case StopwatchView.ASK_GAME:
                askGame();
                break;
            case StopwatchView.ASK_RENAME:
                askName(arg);
                break;
            default:
                askKitchen();
                break;
        }
    }

    private interface Picked {
        void picked(int i);
    }

    private interface Got {
        void got(String name, int seconds);
    }

    private void list(String title, String[] items, final Picked then) {
        new AlertDialog.Builder(this).setTitle(title)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        then.picked(which);
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private NumberPicker picker(LinearLayout row, String label, int min, int max, int value) {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setGravity(Gravity.CENTER_HORIZONTAL);
        NumberPicker np = new NumberPicker(this);
        np.setMinValue(min);
        np.setMaxValue(max);
        np.setValue(Math.max(min, Math.min(max, value)));
        np.setWrapSelectorWheel(false);
        col.addView(np);
        TextView t = new TextView(this);
        t.setText(label);
        t.setGravity(Gravity.CENTER);
        col.addView(t);
        row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        return np;
    }

    /** Minutes and seconds, with a name box if one is wanted. */
    private void askTime(String title, int seconds, final String nameHint, final Got then) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);
        final EditText name = new EditText(this);
        if (nameHint != null) {
            name.setHint(nameHint);
            name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            name.setSingleLine(true);
            box.addView(name);
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        final NumberPicker min = picker(row, "minutes", 0, 180, seconds / 60);
        final NumberPicker sec = picker(row, "seconds", 0, 59, seconds % 60);
        box.addView(row);
        new AlertDialog.Builder(this).setTitle(title).setView(box)
                .setPositiveButton("Set", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        min.clearFocus();
                        sec.clearFocus();
                        int s = min.getValue() * 60 + sec.getValue();
                        if (s <= 0) return;
                        then.got(name.getText().toString(), s);
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void askIntervals() {
        String[] items = new String[Watches.INT_NAMES.length + 1];
        for (int i = 0; i < Watches.INT_NAMES.length; i++) {
            int[] s = Watches.INT_SETS[i];
            items[i] = String.format(Locale.US, "%s  •  %d s on, %d s off, %d rounds",
                    Watches.INT_NAMES[i], s[0], s[1], s[2]);
        }
        items[items.length - 1] = "Custom…";
        list("Intervals", items, new Picked() {
            @Override
            public void picked(int i) {
                if (i < Watches.INT_NAMES.length) {
                    view.setIntervals(i, 0, 0, 0);
                    return;
                }
                LinearLayout row = new LinearLayout(StopwatchActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                int pad = Ui.dp(StopwatchActivity.this, 20);
                row.setPadding(pad, Ui.dp(StopwatchActivity.this, 8), pad, 0);
                final NumberPicker work = picker(row, "work, s", 5, 600, all.intCustom[0]);
                final NumberPicker rest = picker(row, "rest, s", 0, 600, all.intCustom[1]);
                final NumberPicker rounds = picker(row, "rounds", 1, 50, all.intCustom[2]);
                new AlertDialog.Builder(StopwatchActivity.this).setTitle("Custom intervals")
                        .setView(row)
                        .setPositiveButton("Set", new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                work.clearFocus();
                                rest.clearFocus();
                                rounds.clearFocus();
                                view.setIntervals(-1, work.getValue(), rest.getValue(),
                                        rounds.getValue());
                            }
                        }).setNegativeButton("Cancel", null).show();
            }
        });
    }

    private void askGame() {
        final int[][] sets = {{1, 0}, {3, 0}, {3, 2}, {5, 0}, {5, 3}, {10, 0}, {15, 10}, {30, 0}};
        String[] items = new String[sets.length];
        for (int i = 0; i < sets.length; i++) {
            items[i] = sets[i][0] + " minutes each" + (sets[i][1] > 0
                    ? ", plus " + sets[i][1] + " seconds a move" : "");
        }
        list("Game clock", items, new Picked() {
            @Override
            public void picked(int i) {
                view.setGame(sets[i][0], sets[i][1]);
            }
        });
    }

    private void askName(final int index) {
        final EditText name = new EditText(this);
        name.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        name.setSingleLine(true);
        String cur = all.mode == Watches.MULTI ? all.multi.get(index).name
                : all.kitchen.get(index).w.name;
        name.setText(cur);
        name.setSelection(cur.length());
        LinearLayout box = new LinearLayout(this);
        int pad = Ui.dp(this, 20);
        box.setPadding(pad, Ui.dp(this, 8), pad, 0);
        box.addView(name, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this).setTitle("Name").setView(box)
                .setPositiveButton("OK", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        view.rename(index, name.getText().toString());
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void askKitchen() {
        final int n = Watches.KITCHEN_NAMES.length;
        String[] items = new String[n + 1];
        items[0] = "Custom…";
        for (int i = 0; i < n; i++) {
            items[i + 1] = Watches.KITCHEN_NAMES[i] + "  •  "
                    + Watches.fmt(Watches.KITCHEN_SECS[i] * 1000L, false);
        }
        list("Start a kitchen timer", items, new Picked() {
            @Override
            public void picked(int i) {
                if (i > 0) {
                    view.addKitchen(Watches.KITCHEN_NAMES[i - 1], Watches.KITCHEN_SECS[i - 1]);
                    return;
                }
                askTime("Kitchen timer", 300, "What's cooking", new Got() {
                    @Override
                    public void got(String name, int seconds) {
                        view.addKitchen(name, seconds);
                    }
                });
            }
        });
    }
}
