package app.easywake;

import java.util.Random;

/**
 * A pin-tumbler lock. With turning pressure on, only one pin binds at a time, in an order
 * you have to find. The binding pin is stiff; the others are springy. Lift the stiff pin
 * until it sits in the gap at the shear line, then either let go or hold it there a moment
 * and it sets. Push it well past the gap and it slips: that pin drops, and so does the last
 * one you set, but the rest stay.
 *
 * Heights run 0 (resting) to 1 (top of the chamber).
 */
final class LockPick {
    final int pins;
    final float[] target;
    final float[] lift;
    final boolean[] set;
    final int[] order;
    final float tol;
    int bound;
    boolean overset;
    /** True while the binding pin is inside its window: a click you can feel. */
    private boolean inWindow;
    static final float OVER = 0.15f;
    /** The stiff pin rises this much slower than the finger. */
    static final float STIFF = 0.9f;
    /** Seconds the stiff pin has to sit in the gap before it sets by itself. */
    static final float HOLD = 0.3f;
    private float held;

    LockPick(int pins, Random r) {
        this.pins = pins;
        target = new float[pins];
        lift = new float[pins];
        set = new boolean[pins];
        order = new int[pins];
        // More pins, tighter window.
        tol = Math.max(0.085f, 0.14f - (pins - 3) * 0.011f);
        for (int i = 0; i < pins; i++) {
            target[i] = 0.25f + r.nextFloat() * 0.35f;
            order[i] = i;
        }
        for (int i = pins - 1; i > 0; i--) {
            int j = r.nextInt(i + 1);
            int t = order[i];
            order[i] = order[j];
            order[j] = t;
        }
    }

    int binding() {
        return bound < pins ? order[bound] : -1;
    }

    boolean open() {
        return bound >= pins;
    }

    static final int NOTHING = 0, CLICK = 1, JAM = 2;

    /**
     * Pushes pin i to height h while your finger's on it. The binding pin is stiff: it rises
     * slower than your finger. Returns CLICK on entering the window, JAM on overset.
     */
    int push(int i, float h) {
        if (i < 0 || i >= pins || set[i] || overset) return NOTHING;
        h = Math.max(0, Math.min(1, h));
        if (i == binding()) {
            lift[i] = h * STIFF;
            if (lift[i] > target[i] + tol + OVER) {
                slip(i);
                return JAM;
            }
            boolean in = Math.abs(lift[i] - target[i]) <= tol;
            int ev = in && !inWindow ? CLICK : NOTHING;
            if (!in) held = 0;
            inWindow = in;
            return ev;
        }
        lift[i] = h;
        return NOTHING;
    }

    /** True while pin i is the stiff one and is sitting in the gap. */
    boolean inGap(int i) {
        return i == binding() && inWindow;
    }

    /**
     * The stiff pin went too far: it drops, and the last pin set drops with it. Everything
     * else stays put, so one slip costs a step, not the whole lock.
     */
    private void slip(int i) {
        lift[i] = 0;
        inWindow = false;
        held = 0;
        if (bound > 0) {
            bound--;
            int back = order[bound];
            set[back] = false;
            lift[back] = 0;
        }
    }

    /**
     * Call while the finger rests on pin i. Returns true the moment the stiff pin has sat in
     * the gap for HOLD seconds and sets by itself.
     */
    boolean hold(int i, float dt) {
        if (i < 0 || i >= pins || set[i] || !inGap(i)) {
            held = 0;
            return false;
        }
        held += dt;
        if (held < HOLD) return false;
        set[i] = true;
        lift[i] = target[i];
        bound++;
        inWindow = false;
        held = 0;
        return true;
    }

    /** How far through the hold the stiff pin is, 0 to 1. */
    float holdProgress() {
        return Math.min(1, held / HOLD);
    }

    /** Finger off pin i. Returns true if it set. */
    boolean release(int i) {
        if (i < 0 || i >= pins || set[i]) return false;
        inWindow = false;
        held = 0;
        if (i == binding() && Math.abs(lift[i] - target[i]) <= tol) {
            set[i] = true;
            lift[i] = target[i];
            bound++;
            return true;
        }
        lift[i] = 0;
        return false;
    }

    /** Lets off the pressure: every pin drops. */
    void reset() {
        for (int i = 0; i < pins; i++) {
            lift[i] = 0;
            set[i] = false;
        }
        bound = 0;
        overset = false;
        inWindow = false;
        held = 0;
    }
}
