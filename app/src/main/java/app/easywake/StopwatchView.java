package app.easywake;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The Stopwatch screen, drawn by hand: a row of types along the top and one face per type.
 * All the timing lives in Watches; this draws it, takes the taps and says when to beep.
 */
class StopwatchView extends View {
    /** What the screen around the view does for it. */
    interface Host {
        long now();

        /** Something changed that should be kept and, for countdowns, rescheduled. */
        void saved();

        void sound(int kind);

        /** Open a dialog: one of the ASK_ numbers, with a list position where it matters. */
        void ask(int what, int arg);

        void back();
    }

    static final int S_TAP = 0, S_PHASE = 1, S_DONE = 2, S_TICK = 3;
    static final int ASK_TIMER = 0, ASK_INTERVALS = 1, ASK_FOCUS = 2, ASK_BREATH = 3,
            ASK_GAME = 4, ASK_RENAME = 5, ASK_KITCHEN = 6;

    private static final int A_MODE = 1, A_MAIN = 2, A_LEFT = 3, A_RIGHT = 4, A_PRESET = 5,
            A_TOGGLE = 6, A_CLEAR = 7, A_NAME = 8, A_ADD = 9, A_ALL_GO = 10, A_ALL_STOP = 11,
            A_SIDE = 12, A_BACK = 13, A_ALL_RESET = 14;

    private static final int BG_TOP = 0xFF101626, BG_BOTTOM = 0xFF06080F, CARD = 0xFF171D2E,
            LINE = 0x22FFFFFF, DIM = 0xFF7F8798, RED = 0xFFFF5A4E, GREEN = 0xFF58D68A;

    final Watches.All all;
    private final Host host;
    private final int accent, text;
    private final float d;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();
    private final Typeface light = Typeface.create("sans-serif-light", Typeface.NORMAL),
            medium = Typeface.create("sans-serif-medium", Typeface.NORMAL),
            regular = Typeface.create("sans-serif", Typeface.NORMAL);

    private static final class Hit {
        final RectF r = new RectF();
        int action, arg;
    }

    private final List<Hit> hits = new ArrayList<>();
    private int hitN;
    private float chipScroll, listScroll, listMax, chipMax;
    private float downX, downY, lastX, lastY;
    private boolean dragging, dragChips;
    private Hit pressed;
    // What was last announced, so each change beeps once.
    private final long[] lastPhase = {-1, -1, -1};
    private long lastTick = -1;
    private int lastFlag = -1;
    private boolean shownOnce;

    StopwatchView(Context c, Watches.All all, Host host, int accent, int text) {
        super(c);
        this.all = all;
        this.host = host;
        this.accent = accent;
        this.text = text;
        d = getResources().getDisplayMetrics().density;
    }

    // ================================================================== the model's side

    private Watches.Watch seqWatch(int mode) {
        return mode == Watches.INTERVALS ? all.intWatch
                : mode == Watches.POMODORO ? all.pomoWatch : all.breathWatch;
    }

    private Watches.Seq seq(int mode) {
        return mode == Watches.INTERVALS ? all.intervals()
                : mode == Watches.POMODORO ? all.pomodoro() : all.breathing();
    }

    /** Whether anything at all is counting, so the screen keeps redrawing. */
    boolean anyRunning() {
        if (all.classic.running() || all.timer.w.running() || all.intWatch.running()
                || all.pomoWatch.running() || all.breathWatch.running() || all.chess.active >= 0) {
            return true;
        }
        for (Watches.Watch w : all.multi) if (w.running()) return true;
        for (Watches.Countdown c : all.kitchen) if (c.w.running()) return true;
        return false;
    }

    /** Things that end or change on their own: say so once, whichever type is showing. */
    private void poll(long now) {
        boolean save = false;
        if (all.timer.done(now) && !all.timer.rang) {
            all.timer.rang = true;
            all.timer.w.pause(now);
            host.sound(S_DONE);
            save = true;
        }
        for (Watches.Countdown c : all.kitchen) {
            if (c.done(now) && !c.rang) {
                c.rang = true;
                c.w.pause(now);
                host.sound(S_DONE);
                save = true;
            }
        }
        int[] modes = {Watches.INTERVALS, Watches.POMODORO, Watches.BREATHE};
        for (int i = 0; i < 3; i++) {
            Watches.Watch w = seqWatch(modes[i]);
            if (!w.running()) {
                lastPhase[i] = -1;
                continue;
            }
            Watches.Seq q = seq(modes[i]);
            long el = w.elapsed(now);
            if (q.done(el)) {
                w.pause(now);
                w.acc = q.total();
                host.sound(S_DONE);
                lastPhase[i] = -1;
                save = true;
                continue;
            }
            long[] at = q.at(el);
            long sig = at[0] * 100000 + at[1];
            if (lastPhase[i] >= 0 && sig != lastPhase[i]) {
                // Breathing only makes a sound if it is the one on screen.
                if (modes[i] != Watches.BREATHE || all.mode == Watches.BREATHE) {
                    host.sound(S_PHASE);
                }
            }
            lastPhase[i] = sig;
            // Three, two, one before an interval changes.
            if (modes[i] == Watches.INTERVALS && all.mode == Watches.INTERVALS) {
                long secLeft = (at[2] + 999) / 1000;
                if (secLeft <= 3 && secLeft >= 1 && secLeft != lastTick && at[3] > 4000) {
                    host.sound(S_TICK);
                }
                lastTick = secLeft;
            }
        }
        int flag = all.chess.flagged(now);
        if (flag >= 0 && lastFlag < 0 && all.chess.active >= 0) {
            all.chess.pause(now);
            host.sound(S_DONE);
            save = true;
        }
        lastFlag = flag;
        if (save) host.saved();
    }

    // ---- answers from the dialogs

    void setTimer(int seconds) {
        all.timer.total = Math.max(1, seconds) * 1000L;
        all.timer.reset();
        changed();
    }

    void setIntervals(int set, int work, int rest, int rounds) {
        all.intSet = set;
        if (set < 0) {
            all.intCustom[0] = Math.max(1, work);
            all.intCustom[1] = Math.max(0, rest);
            all.intCustom[2] = Math.max(1, rounds);
        }
        all.intWatch.reset();
        changed();
    }

    void setFocus(int set) {
        all.pomoSet = set;
        all.pomoWatch.reset();
        changed();
    }

    void setBreath(int set) {
        all.breathSet = set;
        all.breathWatch.reset();
        changed();
    }

    void setGame(int minutes, int bonusSeconds) {
        all.chess = new Watches.Chess(minutes * 60000L, bonusSeconds * 1000L);
        changed();
    }

    void rename(int i, String name) {
        if (all.mode == Watches.MULTI && i < all.multi.size()) all.multi.get(i).name = Watches.clean(name);
        if (all.mode == Watches.KITCHEN && i < all.kitchen.size()) {
            all.kitchen.get(i).w.name = Watches.clean(name);
        }
        changed();
    }

    void addKitchen(String name, int seconds) {
        if (all.kitchen.size() >= Watches.MAX_LIST) return;
        Watches.Countdown c = new Watches.Countdown(name, Math.max(1, seconds) * 1000L);
        c.toggle(host.now());
        all.kitchen.add(c);
        changed();
    }

    private void changed() {
        host.saved();
        invalidate();
    }

    // ================================================================== taps

    private void act(int action, int arg) {
        long now = host.now();
        performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        int mode = all.mode;
        switch (action) {
            case A_BACK:
                host.back();
                return;
            case A_MODE:
                all.mode = arg;
                listScroll = 0;
                showChip(arg);
                break;
            case A_MAIN:
                host.sound(S_TAP);
                if (mode == Watches.STOPWATCH) {
                    all.classic.toggle(now);
                } else if (mode == Watches.TIMER) {
                    if (all.timer.done(now)) all.timer.reset();
                    else all.timer.toggle(now);
                } else if (mode == Watches.CHESS) {
                    if (all.chess.active >= 0) all.chess.pause(now);
                    else all.chess.resume(now);
                } else {
                    Watches.Watch w = seqWatch(mode);
                    if (seq(mode).done(w.elapsed(now))) w.reset();
                    w.toggle(now);
                }
                break;
            case A_LEFT:
                host.sound(S_TAP);
                if (mode == Watches.STOPWATCH) {
                    if (all.classic.running()) all.classic.lap(now);
                    else all.classic.reset();
                } else if (mode == Watches.TIMER) {
                    all.timer.reset();
                } else if (mode == Watches.CHESS) {
                    all.chess = new Watches.Chess(all.chess.each, all.chess.bonus);
                } else {
                    seqWatch(mode).reset();
                }
                break;
            case A_RIGHT:
                host.ask(mode == Watches.TIMER ? ASK_TIMER : mode == Watches.INTERVALS ? ASK_INTERVALS
                        : mode == Watches.POMODORO ? ASK_FOCUS : mode == Watches.BREATHE ? ASK_BREATH
                        : ASK_GAME, 0);
                return;
            case A_PRESET:
                all.timer.total = arg * 1000L;
                all.timer.reset();
                break;
            case A_SIDE:
                if (all.chess.tap(arg, now)) host.sound(S_TAP);
                break;
            case A_TOGGLE:
                host.sound(S_TAP);
                if (mode == Watches.MULTI) {
                    all.multi.get(arg).toggle(now);
                } else {
                    Watches.Countdown c = all.kitchen.get(arg);
                    if (c.done(now)) c.reset();
                    else c.toggle(now);
                }
                break;
            case A_CLEAR:
                if (mode == Watches.MULTI) {
                    Watches.Watch w = all.multi.get(arg);
                    if (w.elapsed(now) == 0 && all.multi.size() > 1) all.multi.remove(arg);
                    else w.reset();
                } else {
                    Watches.Countdown c = all.kitchen.get(arg);
                    if (c.w.elapsed(now) == 0 || c.done(now)) all.kitchen.remove(arg);
                    else c.reset();
                }
                break;
            case A_NAME:
                host.ask(ASK_RENAME, arg);
                return;
            case A_ADD:
                if (mode == Watches.MULTI) {
                    if (all.multi.size() < Watches.MAX_LIST) {
                        all.multi.add(Watches.named("Watch " + (all.multi.size() + 1)));
                    }
                } else {
                    host.ask(ASK_KITCHEN, 0);
                    return;
                }
                break;
            case A_ALL_GO:
                host.sound(S_TAP);
                for (Watches.Watch w : all.multi) w.start(now);
                break;
            case A_ALL_STOP:
                host.sound(S_TAP);
                for (Watches.Watch w : all.multi) w.pause(now);
                break;
            case A_ALL_RESET:
                for (Watches.Watch w : all.multi) w.reset();
                break;
            default:
                break;
        }
        changed();
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        float x = e.getX(), y = e.getY();
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = lastX = x;
                downY = lastY = y;
                dragging = false;
                dragChips = y < chipBottom;
                pressed = find(x, y);
                // The game clock answers on the way down: speed matters there.
                if (pressed != null && pressed.action == A_SIDE) {
                    act(A_SIDE, pressed.arg);
                    pressed = null;
                }
                invalidate();
                return true;
            case MotionEvent.ACTION_MOVE:
                if (!dragging && Math.hypot(x - downX, y - downY) > 10 * d) {
                    dragging = true;
                    pressed = null;
                }
                if (dragging) {
                    if (dragChips) {
                        chipScroll = Math.max(0, Math.min(chipMax, chipScroll - (x - lastX)));
                    } else {
                        listScroll = Math.max(0, Math.min(listMax, listScroll - (y - lastY)));
                    }
                    invalidate();
                }
                lastX = x;
                lastY = y;
                return true;
            case MotionEvent.ACTION_UP:
                if (!dragging && pressed != null && pressed.r.contains(x, y)) {
                    act(pressed.action, pressed.arg);
                }
                pressed = null;
                invalidate();
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = null;
                invalidate();
                return true;
            default:
                return true;
        }
    }

    private Hit find(float x, float y) {
        // Later ones were drawn on top.
        for (int i = hitN - 1; i >= 0; i--) {
            if (hits.get(i).r.contains(x, y)) return hits.get(i);
        }
        return null;
    }

    private Hit hit(float l, float t, float rr, float b, int action, int arg) {
        if (hitN == hits.size()) hits.add(new Hit());
        Hit h = hits.get(hitN++);
        h.r.set(l, t, rr, b);
        h.action = action;
        h.arg = arg;
        return h;
    }

    private boolean isPressed(int action, int arg) {
        return pressed != null && pressed.action == action && pressed.arg == arg;
    }

    // ================================================================== drawing

    private float chipBottom;
    private final float[] chipX = new float[Watches.MODES], chipW = new float[Watches.MODES];

    /** Slides the row of types so the chosen one is fully on screen. */
    private void showChip(int i) {
        if (chipW[i] <= 0 || getWidth() <= 0) return;
        float left = chipX[i] - 14 * d, right = chipX[i] + chipW[i] + 14 * d;
        if (left < chipScroll) chipScroll = Math.max(0, left);
        if (right > chipScroll + getWidth()) chipScroll = Math.min(chipMax, right - getWidth());
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        long now = host.now();
        poll(now);
        hitN = 0;
        p.setShader(new LinearGradient(0, 0, 0, h, BG_TOP, BG_BOTTOM, Shader.TileMode.CLAMP));
        p.setStyle(Paint.Style.FILL);
        c.drawRect(0, 0, w, h, p);
        p.setShader(null);

        // Title.
        float top = 14 * d;
        p.setTypeface(light);
        p.setTextAlign(Paint.Align.LEFT);
        p.setColor(text);
        p.setTextSize(34 * d);
        c.drawText("‹", 18 * d, top + 30 * d, p);
        hit(0, 0, 56 * d, top + 44 * d, A_BACK, 0);
        p.setTextSize(24 * d);
        c.drawText(Watches.MODE_NAMES[all.mode], 56 * d, top + 28 * d, p);

        // The types.
        float cy = top + 52 * d, ch = 36 * d;
        p.setTypeface(medium);
        p.setTextSize(14 * d);
        float x = 14 * d - chipScroll;
        for (int i = 0; i < Watches.MODES; i++) {
            float tw = p.measureText(Watches.MODE_NAMES[i]) + 28 * d;
            chipX[i] = x + chipScroll;
            chipW[i] = tw;
            r.set(x, cy, x + tw, cy + ch);
            boolean on = i == all.mode;
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? accent : (isPressed(A_MODE, i) ? 0xFF232B40 : CARD));
            c.drawRoundRect(r, ch / 2, ch / 2, p);
            p.setColor(on ? 0xFF14100A : text);
            p.setTextAlign(Paint.Align.CENTER);
            c.drawText(Watches.MODE_NAMES[i], x + tw / 2, cy + ch / 2 + 5 * d, p);
            if (runningDot(i, now) && !on) {
                p.setColor(GREEN);
                c.drawCircle(x + tw - 9 * d, cy + 9 * d, 3 * d, p);
            }
            hit(x, cy - 4 * d, x + tw, cy + ch + 4 * d, A_MODE, i);
            x += tw + 8 * d;
        }
        chipMax = Math.max(0, x + chipScroll + 6 * d - w);
        chipBottom = cy + ch + 6 * d;
        if (!shownOnce) {
            shownOnce = true;
            showChip(all.mode);
            if (chipScroll > 0) invalidate();
        }
        float faceTop = chipBottom + 8 * d;

        switch (all.mode) {
            case Watches.STOPWATCH:
                drawStopwatch(c, w, h, faceTop, now);
                break;
            case Watches.TIMER:
                drawTimer(c, w, h, faceTop, now);
                break;
            case Watches.CHESS:
                drawGame(c, w, h, faceTop, now);
                break;
            case Watches.MULTI:
            case Watches.KITCHEN:
                drawList(c, w, h, faceTop, now);
                break;
            default:
                drawSeq(c, w, h, faceTop, now);
                break;
        }
        if (anyRunning()) postInvalidateOnAnimation();
    }

    private boolean runningDot(int mode, long now) {
        switch (mode) {
            case Watches.STOPWATCH:
                return all.classic.running();
            case Watches.TIMER:
                return all.timer.w.running();
            case Watches.CHESS:
                return all.chess.active >= 0;
            case Watches.MULTI:
                for (Watches.Watch w : all.multi) if (w.running()) return true;
                return false;
            case Watches.KITCHEN:
                for (Watches.Countdown k : all.kitchen) if (k.w.running()) return true;
                return false;
            default:
                return seqWatch(mode).running();
        }
    }

    /** Digits in fixed-width cells so the time does not shiver as it counts. */
    private void mono(Canvas c, String s, float cx, float y, float size, int color, Typeface tf) {
        p.setTypeface(tf);
        p.setTextSize(size);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(Paint.Align.CENTER);
        float cell = p.measureText("0") * 1.04f, thin = cell * 0.46f;
        float total = 0;
        for (int i = 0; i < s.length(); i++) total += Character.isDigit(s.charAt(i)) ? cell : thin;
        float x = cx - total / 2;
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            float cw = Character.isDigit(ch) ? cell : thin;
            c.drawText(String.valueOf(ch), x + cw / 2, y, p);
            x += cw;
        }
    }

    private float monoWidth(String s, float size, Typeface tf) {
        p.setTypeface(tf);
        p.setTextSize(size);
        float cell = p.measureText("0") * 1.04f, thin = cell * 0.46f, total = 0;
        for (int i = 0; i < s.length(); i++) total += Character.isDigit(s.charAt(i)) ? cell : thin;
        return total;
    }

    private void label(Canvas c, String s, float x, float y, float size, int color, Typeface tf,
                       Paint.Align align) {
        p.setTypeface(tf);
        p.setTextSize(size);
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        p.setTextAlign(align);
        c.drawText(s, x, y, p);
    }

    private static int alpha(int color, int a) {
        return (color & 0x00FFFFFF) | (a << 24);
    }

    private static int mix(int a, int b, float t) {
        int o = 0;
        for (int sh = 0; sh <= 24; sh += 8) {
            int x = (a >> sh) & 255, y = (b >> sh) & 255;
            o |= (Math.round(x + (y - x) * t) & 255) << sh;
        }
        return o;
    }

    // ---- buttons

    private static final int I_PLAY = 0, I_PAUSE = 1, I_RESET = 2, I_CLOSE = 3, I_PLUS = 4;

    private void icon(Canvas c, int kind, float cx, float cy, float s, int color) {
        p.setColor(color);
        p.setStyle(Paint.Style.FILL);
        switch (kind) {
            case I_PLAY:
                path.rewind();
                path.moveTo(cx - s * 0.32f, cy - s * 0.46f);
                path.lineTo(cx + s * 0.5f, cy);
                path.lineTo(cx - s * 0.32f, cy + s * 0.46f);
                path.close();
                c.drawPath(path, p);
                break;
            case I_PAUSE:
                r.set(cx - s * 0.4f, cy - s * 0.44f, cx - s * 0.1f, cy + s * 0.44f);
                c.drawRoundRect(r, s * 0.06f, s * 0.06f, p);
                r.set(cx + s * 0.1f, cy - s * 0.44f, cx + s * 0.4f, cy + s * 0.44f);
                c.drawRoundRect(r, s * 0.06f, s * 0.06f, p);
                break;
            case I_RESET: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.14f);
                p.setStrokeCap(Paint.Cap.ROUND);
                r.set(cx - s * 0.42f, cy - s * 0.42f, cx + s * 0.42f, cy + s * 0.42f);
                c.drawArc(r, -50, 290, false, p);
                p.setStyle(Paint.Style.FILL);
                float ax = cx + s * 0.42f * (float) Math.cos(Math.toRadians(-50));
                float ay = cy + s * 0.42f * (float) Math.sin(Math.toRadians(-50));
                path.rewind();
                path.moveTo(ax - s * 0.26f, ay - s * 0.12f);
                path.lineTo(ax + s * 0.1f, ay - s * 0.3f);
                path.lineTo(ax + s * 0.12f, ay + s * 0.12f);
                path.close();
                c.drawPath(path, p);
                break;
            }
            default: {
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(s * 0.14f);
                p.setStrokeCap(Paint.Cap.ROUND);
                float k = s * 0.34f;
                if (kind == I_CLOSE) {
                    c.drawLine(cx - k, cy - k, cx + k, cy + k, p);
                    c.drawLine(cx - k, cy + k, cx + k, cy - k, p);
                } else {
                    c.drawLine(cx - k * 1.2f, cy, cx + k * 1.2f, cy, p);
                    c.drawLine(cx, cy - k * 1.2f, cx, cy + k * 1.2f, p);
                }
                p.setStyle(Paint.Style.FILL);
                break;
            }
        }
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    /** The big round one in the middle. */
    private void mainButton(Canvas c, float cx, float cy, float rad, boolean running, int color,
                            int action, int arg) {
        boolean down = isPressed(action, arg);
        p.setStyle(Paint.Style.FILL);
        p.setColor(alpha(color, 0x30));
        c.drawCircle(cx, cy, rad * 1.22f, p);
        p.setShader(new LinearGradient(cx, cy - rad, cx, cy + rad, mix(color, 0xFFFFFFFF, 0.22f),
                mix(color, 0xFF000000, down ? 0.35f : 0.12f), Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, down ? rad * 0.96f : rad, p);
        p.setShader(null);
        icon(c, running ? I_PAUSE : I_PLAY, cx, cy, rad * 0.8f, 0xFF14100A);
        hit(cx - rad * 1.2f, cy - rad * 1.2f, cx + rad * 1.2f, cy + rad * 1.2f, action, arg);
    }

    /** A quiet pill with a word on it. */
    private void pill(Canvas c, String s, float cx, float cy, float pw, int action, int arg,
                      boolean enabled) {
        float ph = 44 * d;
        r.set(cx - pw / 2, cy - ph / 2, cx + pw / 2, cy + ph / 2);
        p.setStyle(Paint.Style.FILL);
        p.setColor(isPressed(action, arg) ? 0xFF2A3350 : CARD);
        c.drawRoundRect(r, ph / 2, ph / 2, p);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1 * d);
        p.setColor(LINE);
        c.drawRoundRect(r, ph / 2, ph / 2, p);
        label(c, s, cx, cy + 5 * d, 15 * d, enabled ? text : DIM, medium, Paint.Align.CENTER);
        if (enabled) hit(r.left, r.top - 6 * d, r.right, r.bottom + 6 * d, action, arg);
    }

    private void smallButton(Canvas c, int kind, float cx, float cy, float rad, int fill, int ink,
                             int action, int arg) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(isPressed(action, arg) ? mix(fill, 0xFFFFFFFF, 0.2f) : fill);
        c.drawCircle(cx, cy, rad, p);
        icon(c, kind, cx, cy, rad * 0.8f, ink);
        hit(cx - rad * 1.25f, cy - rad * 1.25f, cx + rad * 1.25f, cy + rad * 1.25f, action, arg);
    }

    // ---- the ring most faces share

    private void ring(Canvas c, float cx, float cy, float rad, float frac, int color,
                      boolean glow) {
        float sw = rad * 0.075f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(sw);
        p.setColor(0x16FFFFFF);
        c.drawCircle(cx, cy, rad, p);
        frac = Math.max(0, Math.min(1, frac));
        if (frac > 0.001f) {
            r.set(cx - rad, cy - rad, cx + rad, cy + rad);
            p.setStrokeCap(Paint.Cap.ROUND);
            if (glow) {
                p.setColor(alpha(color, 0x38));
                p.setStrokeWidth(sw * 2.6f);
                c.drawArc(r, -90, 360 * frac, false, p);
            }
            p.setColor(color);
            p.setStrokeWidth(sw);
            c.drawArc(r, -90, 360 * frac, false, p);
            p.setStrokeCap(Paint.Cap.BUTT);
            double a = Math.toRadians(-90 + 360 * frac);
            p.setStyle(Paint.Style.FILL);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(cx + rad * (float) Math.cos(a), cy + rad * (float) Math.sin(a), sw * 0.62f, p);
        }
        p.setStyle(Paint.Style.FILL);
    }

    private float faceRadius(int w, int h, float faceTop, float below) {
        return Math.max(60 * d, Math.min(w * 0.40f, (h - faceTop - below) / 2));
    }

    // ---- stopwatch: a dial with a sweeping hand, and laps

    private void drawStopwatch(Canvas c, int w, int h, float faceTop, long now) {
        Watches.Watch sw = all.classic;
        long el = sw.elapsed(now);
        float rad = faceRadius(w, h, faceTop, 250 * d);
        float cx = w / 2f, cy = faceTop + rad + 8 * d;

        // Face.
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(cx, cy - rad, cx, cy + rad, 0xFF1C2338, 0xFF0C101C,
                Shader.TileMode.CLAMP));
        c.drawCircle(cx, cy, rad, p);
        p.setShader(null);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.5f * d);
        p.setColor(0x30FFFFFF);
        c.drawCircle(cx, cy, rad, p);
        // The part of the minute already swept.
        float secs = (el % 60000) / 1000f;
        r.set(cx - rad * 0.955f, cy - rad * 0.955f, cx + rad * 0.955f, cy + rad * 0.955f);
        p.setStrokeWidth(rad * 0.035f);
        p.setColor(alpha(accent, 0x50));
        if (el > 0) c.drawArc(r, -90, secs * 6, false, p);
        // Ticks: every fifth of a second faintly, every second, every five bold.
        for (int i = 0; i < 300; i++) {
            boolean sec = i % 5 == 0, five = i % 25 == 0;
            if (!sec && rad < 110 * d) continue;
            double a = Math.toRadians(i * 1.2 - 90);
            float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
            float r0 = rad * (five ? 0.86f : sec ? 0.9f : 0.925f), r1 = rad * 0.945f;
            p.setStrokeWidth((five ? 2.2f : sec ? 1.3f : 0.8f) * d);
            p.setColor(five ? text : sec ? 0x99FFFFFF : 0x38FFFFFF);
            c.drawLine(cx + cs * r0, cy + sn * r0, cx + cs * r1, cy + sn * r1, p);
        }
        p.setStyle(Paint.Style.FILL);
        for (int n = 5; n <= 60; n += 5) {
            double a = Math.toRadians(n * 6 - 90);
            label(c, String.valueOf(n), cx + (float) Math.cos(a) * rad * 0.74f,
                    cy + (float) Math.sin(a) * rad * 0.74f + rad * 0.04f, rad * 0.105f,
                    n % 15 == 0 ? text : 0xAAFFFFFF, regular, Paint.Align.CENTER);
        }
        // Minutes, on a small dial of thirty.
        float mx = cx, my = cy - rad * 0.36f, mr = rad * 0.17f;
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1 * d);
        p.setColor(0x40FFFFFF);
        c.drawCircle(mx, my, mr, p);
        for (int i = 0; i < 30; i++) {
            double a = Math.toRadians(i * 12 - 90);
            float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
            float r0 = mr * (i % 5 == 0 ? 0.74f : 0.86f);
            p.setColor(i % 5 == 0 ? 0xAAFFFFFF : 0x44FFFFFF);
            c.drawLine(mx + cs * r0, my + sn * r0, mx + cs * mr * 0.96f, my + sn * mr * 0.96f, p);
        }
        double ma = Math.toRadians((el / 60000f % 30) * 12 - 90);
        p.setStrokeWidth(1.6f * d);
        p.setColor(text);
        p.setStrokeCap(Paint.Cap.ROUND);
        c.drawLine(mx, my, mx + (float) Math.cos(ma) * mr * 0.78f, my + (float) Math.sin(ma) * mr * 0.78f, p);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(mx, my, 2 * d, p);
        // Digital.
        mono(c, Watches.fmt(el, true), cx, cy + rad * 0.46f, rad * 0.215f, text, light);
        if (!sw.laps.isEmpty()) {
            long cur = el - sw.laps.get(sw.laps.size() - 1);
            mono(c, Watches.fmt(cur, true), cx, cy + rad * 0.63f, rad * 0.1f, accent, regular);
        }
        // The hand.
        double a = Math.toRadians(secs * 6 - 90);
        float cs = (float) Math.cos(a), sn = (float) Math.sin(a);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeWidth(5 * d);
        p.setColor(alpha(accent, 0x30));
        c.drawLine(cx - cs * rad * 0.16f, cy - sn * rad * 0.16f, cx + cs * rad * 0.9f, cy + sn * rad * 0.9f, p);
        p.setStrokeWidth(2 * d);
        p.setColor(accent);
        c.drawLine(cx - cs * rad * 0.18f, cy - sn * rad * 0.18f, cx + cs * rad * 0.92f, cy + sn * rad * 0.92f, p);
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        c.drawCircle(cx, cy, 6 * d, p);
        p.setColor(0xFF0C101C);
        c.drawCircle(cx, cy, 2.4f * d, p);

        // Buttons.
        float by = cy + rad + 54 * d;
        boolean fresh = el == 0;
        pill(c, sw.running() ? "Lap" : "Reset", cx - 112 * d, by, 96 * d, A_LEFT, 0,
                sw.running() || !fresh);
        mainButton(c, cx, by, 36 * d, sw.running(), accent, A_MAIN, 0);
        String sum = sw.laps.isEmpty() ? "" : sw.laps.size() + (sw.laps.size() == 1 ? " lap" : " laps");
        label(c, sum, cx + 112 * d, by + 5 * d, 14 * d, DIM, regular, Paint.Align.CENTER);

        // Laps, newest first.
        float listTop = by + 54 * d, rowH = 40 * d;
        listMax = Math.max(0, sw.laps.size() * rowH + 12 * d - (h - listTop));
        listScroll = Math.min(listScroll, listMax);
        c.save();
        c.clipRect(0, listTop, w, h);
        int best = sw.extreme(true), worst = sw.extreme(false);
        for (int k = 0; k < sw.laps.size(); k++) {
            int i = sw.laps.size() - 1 - k;
            float y = listTop + k * rowH - listScroll;
            if (y > h || y + rowH < listTop) continue;
            int col = i == best ? GREEN : i == worst ? RED : text;
            label(c, String.format(Locale.US, "Lap %02d", i + 1), 28 * d, y + 26 * d, 15 * d,
                    i == best || i == worst ? col : DIM, regular, Paint.Align.LEFT);
            String lt = Watches.fmt(sw.lapTime(i), true);
            mono(c, lt, w / 2f + 6 * d, y + 26 * d, 17 * d, col, regular);
            String tt = Watches.fmt(sw.laps.get(i), true);
            mono(c, tt, w - 28 * d - monoWidth(tt, 15 * d, regular) / 2, y + 26 * d, 15 * d, DIM, regular);
            p.setColor(0x12FFFFFF);
            c.drawRect(24 * d, y + rowH - 1, w - 24 * d, y + rowH, p);
        }
        c.restore();
    }

    // ---- timer: a ring that empties

    private void drawTimer(Canvas c, int w, int h, float faceTop, long now) {
        Watches.Countdown t = all.timer;
        long left = t.left(now);
        boolean done = t.done(now);
        float rad = faceRadius(w, h, faceTop, 230 * d);
        float cx = w / 2f, cy = faceTop + rad + 14 * d;
        int color = done ? RED : (left <= 10000 && t.w.running() ? RED : accent);
        float frac = t.total > 0 ? left / (float) t.total : 0;
        ring(c, cx, cy, rad, done ? 1 : frac, done ? alpha(RED, pulse(now)) : color, t.w.running());
        if (done) {
            label(c, "Time's up", cx, cy + rad * 0.08f, rad * 0.24f, RED, light, Paint.Align.CENTER);
        } else {
            mono(c, Watches.left(left), cx, cy + rad * 0.14f, rad * 0.42f, text, light);
        }
        label(c, "of " + Watches.fmt(t.total, false), cx, cy + rad * 0.42f, rad * 0.11f, DIM, regular,
                Paint.Align.CENTER);
        if (t.w.running()) {
            java.util.Calendar cal = java.util.Calendar.getInstance();
            cal.setTimeInMillis(t.endsAt(now));
            int hr = cal.get(java.util.Calendar.HOUR), mn = cal.get(java.util.Calendar.MINUTE);
            label(c, String.format(Locale.US, "ends %d:%02d %s", hr == 0 ? 12 : hr, mn,
                            cal.get(java.util.Calendar.AM_PM) == 0 ? "AM" : "PM"), cx, cy - rad * 0.42f,
                    rad * 0.1f, DIM, regular, Paint.Align.CENTER);
        }
        float by = cy + rad + 58 * d;
        pill(c, "Reset", cx - 112 * d, by, 96 * d, A_LEFT, 0, t.w.elapsed(now) > 0);
        mainButton(c, cx, by, 36 * d, t.w.running(), accent, A_MAIN, 0);
        pill(c, "Custom", cx + 112 * d, by, 96 * d, A_RIGHT, 0, true);

        // Quick lengths.
        float py = by + 66 * d;
        int n = Watches.TIMER_PRESETS.length;
        float gap = 8 * d, pw = (w - 28 * d - gap * (n - 1)) / n;
        for (int i = 0; i < n; i++) {
            int s = Watches.TIMER_PRESETS[i];
            float x = 14 * d + i * (pw + gap);
            boolean on = t.total == s * 1000L;
            r.set(x, py, x + pw, py + 40 * d);
            p.setStyle(Paint.Style.FILL);
            p.setColor(on ? alpha(accent, 0x38) : (isPressed(A_PRESET, s) ? 0xFF232B40 : CARD));
            c.drawRoundRect(r, 12 * d, 12 * d, p);
            label(c, s >= 3600 ? "1 h" : (s / 60) + " m", x + pw / 2, py + 25 * d, 14 * d,
                    on ? accent : text, medium, Paint.Align.CENTER);
            hit(x, py - 4 * d, x + pw, py + 44 * d, A_PRESET, s);
        }
    }

    private static int pulse(long now) {
        return (int) (150 + 105 * Math.sin(now / 160.0));
    }

    // ---- intervals, focus, breathing: one phase after another

    private void drawSeq(Canvas c, int w, int h, float faceTop, long now) {
        int mode = all.mode;
        Watches.Watch sw = seqWatch(mode);
        Watches.Seq q = seq(mode);
        long el = sw.elapsed(now);
        boolean done = q.done(el);
        long[] at = q.at(el);
        int seg = (int) at[0];
        int color = q.color[seg];
        float rad = faceRadius(w, h, faceTop, 240 * d);
        float cx = w / 2f, cy = faceTop + rad + 14 * d;
        float into = at[3] > 0 ? 1 - at[2] / (float) at[3] : 1;
        boolean fresh = el == 0;

        if (mode == Watches.BREATHE) {
            // A disc that fills as you breathe in and empties as you breathe out.
            String name = q.label[seg];
            float size = name.startsWith("Breathe in") ? into
                    : name.startsWith("Breathe out") ? 1 - into : (seg > 0 && q.label[seg - 1].startsWith("Breathe in") ? 1 : 0);
            if (fresh) size = 0;
            size = size * size * (3 - 2 * size);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(1.5f * d);
            p.setColor(0x26FFFFFF);
            c.drawCircle(cx, cy, rad, p);
            p.setStyle(Paint.Style.FILL);
            float rr = rad * (0.42f + 0.56f * size);
            p.setColor(alpha(color, 0x22));
            c.drawCircle(cx, cy, Math.min(rad, rr * 1.12f), p);
            p.setShader(new LinearGradient(cx, cy - rr, cx, cy + rr, alpha(color, 0xCC),
                    alpha(mix(color, 0xFF000000, 0.45f), 0xCC), Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, rr, p);
            p.setShader(null);
            label(c, fresh ? "Ready" : name, cx, cy - rad * 0.02f, rad * 0.17f, 0xFFFFFFFF, light,
                    Paint.Align.CENTER);
            if (!fresh) {
                label(c, String.valueOf((at[2] + 999) / 1000), cx, cy + rad * 0.24f, rad * 0.2f,
                        0xDDFFFFFF, light, Paint.Align.CENTER);
            }
        } else {
            ring(c, cx, cy, rad, done ? 1 : (fresh ? 0 : into), color, sw.running());
            if (mode == Watches.INTERVALS) {
                // One short mark for each round around the inside, filled as they pass.
                int rounds = q.loops;
                for (int i = 0; i < rounds && rounds <= 40; i++) {
                    float a0 = -90 + i * 360f / rounds + 1.5f, sweep = 360f / rounds - 3;
                    r.set(cx - rad * 0.86f, cy - rad * 0.86f, cx + rad * 0.86f, cy + rad * 0.86f);
                    p.setStyle(Paint.Style.STROKE);
                    p.setStrokeWidth(rad * 0.028f);
                    boolean past = done || at[1] > i + 1, cur = !done && at[1] == i + 1;
                    p.setColor(past ? Watches.C_WORK : cur ? 0xFFFFFFFF : 0x22FFFFFF);
                    c.drawArc(r, a0, sweep, false, p);
                }
                p.setStyle(Paint.Style.FILL);
            } else {
                // Four dots: which focus session of the four this is.
                int session = done ? 4 : seg / 2;
                for (int i = 0; i < 4; i++) {
                    p.setStyle(Paint.Style.FILL);
                    p.setColor(i < session ? Watches.C_FOCUS : (i == session && !fresh ? 0xFFFFFFFF : 0x30FFFFFF));
                    c.drawCircle(cx + (i - 1.5f) * rad * 0.13f, cy + rad * 0.58f, rad * 0.028f, p);
                }
            }
            String name = done ? "Done" : fresh ? "Ready" : q.label[seg];
            label(c, name, cx, cy - rad * 0.3f, rad * 0.15f, done ? GREEN : color, medium, Paint.Align.CENTER);
            mono(c, done ? Watches.fmt(q.total(), false) : Watches.left(fresh ? q.ms[seg] : at[2]), cx,
                    cy + rad * 0.14f, rad * 0.42f, text, light);
            String sub;
            if (mode == Watches.INTERVALS) {
                sub = done ? q.loops + " rounds" : at[1] == 0 ? q.loops + " rounds to go"
                        : "Round " + at[1] + " of " + q.loops;
            } else {
                sub = "Session " + (seg / 2 + 1) + " of 4" + (at[1] > 1 ? "  •  set " + at[1] : "");
            }
            label(c, sub, cx, cy + rad * 0.4f, rad * 0.105f, DIM, regular, Paint.Align.CENTER);
        }

        float by = cy + rad + 58 * d;
        pill(c, "Reset", cx - 112 * d, by, 96 * d, A_LEFT, 0, !fresh);
        mainButton(c, cx, by, 36 * d, sw.running(), done ? GREEN : color, A_MAIN, 0);
        pill(c, "Change", cx + 112 * d, by, 96 * d, A_RIGHT, 0, true);

        // What is set.
        String title, line;
        if (mode == Watches.INTERVALS) {
            int[] s = all.intervalSet();
            title = all.intSet >= 0 && all.intSet < Watches.INT_NAMES.length ? Watches.INT_NAMES[all.intSet] : "Custom";
            line = s[0] + " s work" + (s[1] > 0 ? "  •  " + s[1] + " s rest" : "") + "  •  " + s[2]
                    + " rounds  •  " + Watches.fmt(q.total(), false) + " in all";
        } else if (mode == Watches.POMODORO) {
            int[] s = Watches.POMO_SETS[Math.max(0, Math.min(Watches.POMO_SETS.length - 1, all.pomoSet))];
            title = Watches.POMO_NAMES[Math.max(0, Math.min(Watches.POMO_NAMES.length - 1, all.pomoSet))];
            line = s[0] + " min focus  •  " + s[1] + " min break  •  " + s[2] + " min after four";
        } else {
            title = Watches.BREATH_NAMES[Math.max(0, Math.min(Watches.BREATH_NAMES.length - 1, all.breathSet))];
            long breaths = q.cycleMs() > 0 ? el / q.cycleMs() : 0;
            line = fresh ? "Follow the circle. In through the nose." : breaths + (breaths == 1 ? " breath" : " breaths")
                    + "  •  " + Watches.fmt(el, false);
        }
        float ty = by + 62 * d;
        r.set(14 * d, ty, w - 14 * d, ty + 64 * d);
        p.setStyle(Paint.Style.FILL);
        p.setColor(CARD);
        c.drawRoundRect(r, 16 * d, 16 * d, p);
        label(c, title, 30 * d, ty + 27 * d, 16 * d, text, medium, Paint.Align.LEFT);
        label(c, line, 30 * d, ty + 48 * d, 13 * d, DIM, regular, Paint.Align.LEFT);
        hit(r.left, r.top, r.right, r.bottom, A_RIGHT, 0);
    }

    // ---- game clock: two halves, the far one upside down

    private void drawGame(Canvas c, int w, int h, float faceTop, long now) {
        Watches.Chess g = all.chess;
        float mid = 64 * d, gap = 10 * d;
        float ph = (h - faceTop - mid - gap * 2 - 14 * d) / 2;
        int flag = g.flagged(now);
        for (int side = 1; side >= 0; side--) {
            float topY = side == 1 ? faceTop : faceTop + ph + gap * 2 + mid;
            r.set(14 * d, topY, w - 14 * d, topY + ph);
            boolean on = g.active == side, lost = flag == side;
            p.setStyle(Paint.Style.FILL);
            if (on) {
                p.setShader(new LinearGradient(0, topY, 0, topY + ph, mix(accent, 0xFFFFFFFF, 0.15f),
                        mix(accent, 0xFF000000, 0.18f), Shader.TileMode.CLAMP));
            } else {
                p.setColor(lost ? 0xFF4A1A1A : CARD);
            }
            c.drawRoundRect(r, 22 * d, 22 * d, p);
            p.setShader(null);
            hit(r.left, r.top, r.right, r.bottom, A_SIDE, side);
            c.save();
            float pcx = w / 2f, pcy = topY + ph / 2;
            if (side == 1) c.rotate(180, pcx, pcy);
            long left = g.left(side, now);
            int ink = on ? 0xFF14100A : lost ? RED : text;
            String ts = left < 20000 && left > 0 ? Watches.fmt(left, true).substring(2) : Watches.left(left);
            mono(c, lost ? "0:00" : ts, pcx, pcy + ph * 0.1f, Math.min(ph * 0.34f, w * 0.2f), ink, light);
            String sub = lost ? "Out of time" : on ? "Your move" : !g.started() ? "Tap when you're ready: the other side starts"
                    : g.moves[side] + (g.moves[side] == 1 ? " move" : " moves");
            label(c, sub, pcx, pcy + ph * 0.32f, 13 * d, on ? 0xAA14100A : DIM, regular, Paint.Align.CENTER);
            c.restore();
        }
        float my = faceTop + ph + gap + mid / 2;
        float cx = w / 2f;
        boolean canGo = g.active >= 0 || g.paused >= 0;
        pill(c, "New game", cx - 116 * d, my, 104 * d, A_LEFT, 0, g.started());
        if (canGo && flag < 0) {
            mainButton(c, cx, my, 26 * d, g.active >= 0, accent, A_MAIN, 0);
        } else {
            label(c, Watches.fmt(g.each, false) + (g.bonus > 0 ? " +" + g.bonus / 1000 : ""), cx, my + 6 * d,
                    17 * d, text, medium, Paint.Align.CENTER);
        }
        pill(c, "Time", cx + 116 * d, my, 104 * d, A_RIGHT, 0, true);
    }

    // ---- several at once: stopwatches, or kitchen countdowns

    private void drawList(Canvas c, int w, int h, float faceTop, long now) {
        boolean multi = all.mode == Watches.MULTI;
        int n = multi ? all.multi.size() : all.kitchen.size();
        float barH = 76 * d;
        float listTop = faceTop, listBottom = h - barH;
        float cardH = 84 * d, gap = 10 * d;
        float content = n * (cardH + gap) + (n == 0 ? 150 * d : 0);
        listMax = Math.max(0, content - (listBottom - listTop));
        listScroll = Math.min(listScroll, listMax);
        c.save();
        c.clipRect(0, listTop, w, listBottom);
        if (n == 0) {
            label(c, "No timers going", w / 2f, listTop + 70 * d, 20 * d, text, light, Paint.Align.CENTER);
            label(c, "Add one for each pan. They all run at once.", w / 2f, listTop + 98 * d, 14 * d, DIM,
                    regular, Paint.Align.CENTER);
        }
        for (int i = 0; i < n; i++) {
            float y = listTop + i * (cardH + gap) - listScroll;
            if (y > listBottom || y + cardH < listTop) continue;
            Watches.Watch sw = multi ? all.multi.get(i) : all.kitchen.get(i).w;
            Watches.Countdown k = multi ? null : all.kitchen.get(i);
            boolean done = k != null && k.done(now);
            long el = sw.elapsed(now);
            r.set(14 * d, y, w - 14 * d, y + cardH);
            p.setStyle(Paint.Style.FILL);
            p.setColor(done ? mix(CARD, RED, 0.18f + 0.14f * (float) Math.sin(now / 200.0)) : CARD);
            c.drawRoundRect(r, 18 * d, 18 * d, p);
            if (sw.running()) {
                p.setColor(accent);
                r.set(14 * d, y + 20 * d, 17.5f * d, y + cardH - 20 * d);
                c.drawRoundRect(r, 2 * d, 2 * d, p);
            }
            String name = sw.name.isEmpty() ? (multi ? "Watch " + (i + 1) : "Timer") : sw.name;
            label(c, name, 32 * d, y + 28 * d, 14 * d, done ? RED : DIM, medium, Paint.Align.LEFT);
            hit(14 * d, y, w - 150 * d, y + 38 * d, A_NAME, i);
            String ts = multi ? Watches.fmt(el, true) : done ? "Done" : Watches.left(k.left(now));
            p.setTypeface(light);
            float size = 30 * d;
            if (done) {
                label(c, ts, 32 * d, y + 64 * d, size, RED, light, Paint.Align.LEFT);
            } else {
                mono(c, ts, 32 * d + monoWidth(ts, size, light) / 2, y + 64 * d, size, text, light);
            }
            if (k != null && !done) {
                label(c, "of " + Watches.fmt(k.total, false), 44 * d + monoWidth(ts, size, light), y + 64 * d,
                        13 * d, DIM, regular, Paint.Align.LEFT);
                // How far through, along the bottom edge.
                float bx0 = 32 * d, bx1 = w - 32 * d, byy = y + cardH - 9 * d;
                p.setColor(0x18FFFFFF);
                r.set(bx0, byy, bx1, byy + 3 * d);
                c.drawRoundRect(r, 2 * d, 2 * d, p);
                float f = k.total > 0 ? 1 - k.left(now) / (float) k.total : 0;
                p.setColor(k.left(now) < 10000 && sw.running() ? RED : accent);
                r.set(bx0, byy, bx0 + (bx1 - bx0) * f, byy + 3 * d);
                c.drawRoundRect(r, 2 * d, 2 * d, p);
            }
            float bx = w - 48 * d, bcy = y + cardH / 2 - (k != null ? 4 * d : 0);
            if (done) {
                smallButton(c, I_RESET, bx, bcy, 22 * d, RED, 0xFF14100A, A_TOGGLE, i);
            } else {
                smallButton(c, sw.running() ? I_PAUSE : I_PLAY, bx, bcy, 22 * d, accent, 0xFF14100A,
                        A_TOGGLE, i);
            }
            boolean remove = multi ? el == 0 && n > 1 : el == 0 || done;
            if (multi ? (el > 0 || n > 1) : true) {
                smallButton(c, remove ? I_CLOSE : I_RESET, bx - 56 * d, bcy, 17 * d, 0xFF232B40, text,
                        A_CLEAR, i);
            }
        }
        c.restore();
        // Bottom bar.
        p.setShader(new LinearGradient(0, listBottom - 18 * d, 0, listBottom, 0x0006080F, BG_BOTTOM,
                Shader.TileMode.CLAMP));
        c.drawRect(0, listBottom - 18 * d, w, listBottom, p);
        p.setShader(null);
        float by = h - barH / 2 - 4 * d;
        boolean room = n < Watches.MAX_LIST;
        if (multi) {
            boolean any = false, anyTime = false;
            for (Watches.Watch sw : all.multi) {
                any |= sw.running();
                anyTime |= sw.elapsed(now) > 0;
            }
            float pw = (w - 28 * d - 16 * d) / 3;
            pill(c, "+ Add", 14 * d + pw / 2, by, pw, A_ADD, 0, room);
            pill(c, any ? "Stop all" : "Start all", w / 2f, by, pw, any ? A_ALL_STOP : A_ALL_GO, 0, true);
            pill(c, "Reset all", w - 14 * d - pw / 2, by, pw, A_ALL_RESET, 0, anyTime && !any);
        } else {
            pill(c, room ? "+ Add a kitchen timer" : "Eight is the most at once", w / 2f, by, w - 28 * d,
                    A_ADD, 0, room);
        }
    }
}
