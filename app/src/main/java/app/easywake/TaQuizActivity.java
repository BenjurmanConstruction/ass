package app.easywake;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;
import java.util.Random;

/**
 * Chart school: a never-ending quiz on support and resistance, trends, breakouts and
 * candlestick patterns, many of them with a small candlestick chart to read. TaQuiz
 * makes the questions and draws the pictures.
 */
public class TaQuizActivity extends Activity {
    /** One Knowledge Point for every this many right answers, up to a daily limit. */
    private static final int RIGHT_PER_KP = 5;
    private static final int DAILY_KP = 10;

    private final TaQuiz.Deck deck = new TaQuiz.Deck(new Random());
    private int topic;
    private TaQuiz.Q q;
    private boolean answered;
    private int sessionRight, sessionTotal, streak;

    private Ui.Row topicRow;
    private TextView scoreText, questionText, whyText;
    private PictureView picture;
    private final Button[] answerBtn = new Button[4];
    private Button nextBtn;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Tree.owned(this, "m_school")) {
            Toast.makeText(this, "Unlock Chart school in the skill tree first.",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        topic = Math.max(0, Math.min(TaQuiz.TOPICS.length - 1, Prefs.getInt(this, "taTopic", 0)));
        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 18);
        root.setPadding(pad, pad, pad, pad);
        scroll.addView(root, new ScrollView.LayoutParams(
                ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);
        Bg.apply(this, scroll);

        root.addView(Ui.topBar(this, "Chart school"), Ui.full(this, 0));
        topicRow = Ui.row(this, "Topic", TaQuiz.TOPICS[topic]);
        topicRow.view.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickTopic();
            }
        });
        root.addView(topicRow.view, Ui.full(this, 14));
        scoreText = Ui.text(this, "", 13, Ui.SUB);
        root.addView(scoreText, Ui.full(this, 10));

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.card(this, 18));
        card.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 16));
        picture = new PictureView(this);
        card.addView(picture, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 210)));
        questionText = Ui.text(this, "", 17, Ui.TEXT);
        questionText.setTypeface(Ui.medium());
        card.addView(questionText, Ui.full(this, 12));
        root.addView(card, Ui.full(this, 12));

        for (int i = 0; i < 4; i++) {
            final int k = i;
            answerBtn[i] = Ui.button(this, "", false);
            // Some answers run to two or three lines.
            answerBtn[i].setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15);
            answerBtn[i].setPadding(Ui.dp(this, 16), Ui.dp(this, 10), Ui.dp(this, 16),
                    Ui.dp(this, 10));
            answerBtn[i].setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    answer(k);
                }
            });
            root.addView(answerBtn[i], Ui.full(this, 10));
        }
        whyText = Ui.text(this, "", 14, Ui.TEXT);
        root.addView(whyText, Ui.full(this, 14));
        nextBtn = Ui.button(this, "Next question", true);
        nextBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                next();
            }
        });
        root.addView(nextBtn, Ui.full(this, 14));
        root.addView(Ui.text(this, "The charts are made up for practice, so no two are the "
                + "same. Patterns and levels shift the odds; they don't guarantee what comes "
                + "next. This is education, not advice.", 12, Ui.SUB), Ui.full(this, 18));
        next();
    }

    private void pickTopic() {
        new AlertDialog.Builder(this).setTitle("Topic")
                .setSingleChoiceItems(TaQuiz.TOPICS, topic, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dlg, int which) {
                        topic = which;
                        Prefs.putInt(TaQuizActivity.this, "taTopic", which);
                        topicRow.value.setText(TaQuiz.TOPICS[which]);
                        dlg.dismiss();
                        next();
                    }
                }).show();
    }

    private void next() {
        q = deck.next(topic);
        answered = false;
        picture.setVisibility(q.candles == null ? View.GONE : View.VISIBLE);
        picture.invalidate();
        questionText.setText(q.text);
        for (int i = 0; i < 4; i++) {
            answerBtn[i].setText(q.answers[i]);
            answerBtn[i].setTextColor(Ui.TEXT);
            answerBtn[i].setAlpha(1f);
        }
        whyText.setVisibility(View.GONE);
        nextBtn.setVisibility(View.GONE);
        paintScore();
    }

    private void answer(int k) {
        if (answered || q == null) return;
        answered = true;
        boolean ok = k == q.right;
        sessionTotal++;
        Stats.add(this, "taTotal", 1);
        if (ok) {
            sessionRight++;
            streak++;
            Stats.add(this, "taRight", 1);
            Stats.max(this, "taStreak", streak);
            reward();
        } else {
            streak = 0;
        }
        for (int i = 0; i < 4; i++) {
            if (i == q.right) {
                answerBtn[i].setText("✓  " + q.answers[i]);
                answerBtn[i].setTextColor(FullChart.UP);
            } else if (i == k) {
                answerBtn[i].setText("✗  " + q.answers[i]);
                answerBtn[i].setTextColor(FullChart.DOWN);
            } else {
                answerBtn[i].setAlpha(0.45f);
            }
        }
        whyText.setText((ok ? "Right. " : "Not quite. ") + q.why);
        whyText.setVisibility(View.VISIBLE);
        nextBtn.setVisibility(View.VISIBLE);
        paintScore();
    }

    /** Every fifth right answer earns a Knowledge Point, until today's limit is reached. */
    private void reward() {
        int bank = Prefs.getInt(this, "taBank", 0) + 1;
        if (bank >= RIGHT_PER_KP) {
            bank = 0;
            int today = Progress.today();
            int earned = Prefs.getInt(this, "taKpDay", 0) == today
                    ? Prefs.getInt(this, "taKp", 0) : 0;
            if (earned < DAILY_KP) {
                Scores.addPoints(this, 1);
                Prefs.putInt(this, "taKpDay", today);
                Prefs.putInt(this, "taKp", earned + 1);
                Toast.makeText(this, "+1 Knowledge Point", Toast.LENGTH_SHORT).show();
            }
        }
        Prefs.putInt(this, "taBank", bank);
    }

    private void paintScore() {
        int total = Stats.get(this, "taTotal"), right = Stats.get(this, "taRight");
        String all = total == 0 ? "No answers yet"
                : String.format(Locale.US, "All time %d of %d (%d%%)", right, total,
                Math.round(100f * right / total));
        scoreText.setText(String.format(Locale.US,
                "This sitting %d of %d  •  streak %d (best %d)\n%s  •  1 Knowledge "
                        + "Point per %d right, up to %d a day", sessionRight, sessionTotal,
                streak, Stats.get(this, "taStreak"), all, RIGHT_PER_KP, DAILY_KP));
    }

    /** Draws the question's candlestick chart. */
    final class PictureView extends View implements FullChart.Pen {
        private final Paint fill = new Paint(), stroke = new Paint(Paint.ANTI_ALIAS_FLAG),
                text = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Canvas canvas;

        PictureView(Context c) {
            super(c);
            stroke.setStyle(Paint.Style.STROKE);
            text.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));
        }

        @Override
        protected void onDraw(Canvas c) {
            canvas = c;
            TaQuiz.draw(this, q, getWidth(), getHeight(),
                    getResources().getDisplayMetrics().density);
        }

        @Override
        public void rect(float x0, float y0, float x1, float y1, int color) {
            fill.setColor(color);
            canvas.drawRect(x0, y0, x1, y1, fill);
        }

        @Override
        public void line(float x0, float y0, float x1, float y1, float width, int color) {
            stroke.setColor(color);
            stroke.setStrokeWidth(width);
            canvas.drawLine(x0, y0, x1, y1, stroke);
        }

        @Override
        public void poly(float[] xs, float[] ys, int n, float width, int color) {
            for (int i = 1; i < n; i++) line(xs[i - 1], ys[i - 1], xs[i], ys[i], width, color);
        }

        @Override
        public void area(float[] xs, float[] ys, int n, float baseY, int top, int bottom) {
            // The quiz pictures have no filled areas.
        }

        @Override
        public void text(String s, float x, float y, float size, int color, int align,
                         boolean bold) {
            text.setTextSize(size);
            text.setColor(color);
            text.setFakeBoldText(bold);
            text.setTextAlign(align == 0 ? Paint.Align.LEFT : align == 1 ? Paint.Align.CENTER
                    : Paint.Align.RIGHT);
            canvas.drawText(s, x, y, text);
        }

        @Override
        public float textWidth(String s, float size, boolean bold) {
            text.setTextSize(size);
            text.setFakeBoldText(bold);
            return text.measureText(s);
        }
    }
}
