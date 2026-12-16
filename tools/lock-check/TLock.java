package app.easywake;

import java.util.Random;

/** Off-phone checks for the lock. javac LockPick.java TLock.java, then java app.easywake.TLock */
public class TLock {
    static int fails, n;

    static void check(String what, boolean ok) {
        n++;
        if (!ok) {
            fails++;
            System.out.println("FAIL  " + what);
        }
    }

    /** The finger height that puts the stiff pin on its target. */
    static float aim(LockPick k, int pin) {
        return k.target[pin] / LockPick.STIFF;
    }

    public static void main(String[] a) {
        for (int pins = 3; pins <= 7; pins++) {
            LockPick k = new LockPick(pins, new Random(pins));
            check(pins + " pins: the gap is at least 0.17 tall", k.tol * 2 >= 0.17f - 1e-6f);
            // A springy pin never sets.
            int stiff = k.binding();
            int other = (stiff + 1) % pins;
            k.push(other, 0.6f);
            check(pins + " pins: a springy pin springs back", !k.release(other)
                    && k.lift[other] == 0 && k.bound == 0);
            // Let go in the gap: sets.
            check(pins + " pins: entering the gap clicks", k.push(stiff, aim(k, stiff))
                    == LockPick.CLICK && k.inGap(stiff));
            check(pins + " pins: letting go in the gap sets it", k.release(stiff)
                    && k.bound == 1 && k.set[stiff]);
            // Hold in the gap: sets by itself after HOLD seconds.
            int next = k.binding();
            k.push(next, aim(k, next));
            check(pins + " pins: not set before the hold is up", !k.hold(next, 0.2f)
                    && k.holdProgress() > 0.5f);
            check(pins + " pins: holding in the gap sets it", k.hold(next, 0.2f) && k.bound == 2);
            // Too far: this pin drops and the last one set drops, nothing else.
            int third = k.binding();
            check(pins + " pins: pushing far past the gap slips", k.push(third, 1f)
                    == LockPick.JAM);
            if (!(k.bound == 1 && k.set[stiff] && !k.set[next] && k.lift[third] == 0)) {
                System.out.println("      bound " + k.bound + " set " + k.set[stiff] + " "
                        + k.set[next] + " lift " + k.lift[third] + " third " + third);
            }
            check(pins + " pins: a slip costs one set pin, not the lock", k.bound == 1
                    && k.set[stiff] && !k.set[next] && k.lift[third] == 0 && !k.overset);
            // The whole lock can be picked.
            int guard = 0;
            while (!k.open() && guard++ < 50) {
                int b = k.binding();
                k.push(b, aim(k, b));
                k.release(b);
            }
            check(pins + " pins: opens when every pin is set in order", k.open());
            k.reset();
            check(pins + " pins: start over drops everything", k.bound == 0 && !k.open());
        }
        LockPick k = new LockPick(4, new Random(1));
        int b = k.binding();
        k.push(b, aim(k, b));
        k.push(b, 0.05f);
        check("leaving the gap restarts the hold", !k.hold(b, 1f) && k.holdProgress() == 0);
        System.out.println(fails == 0 ? "ALL PASSED (" + n + " checks)" : fails + " FAILED");
    }
}
