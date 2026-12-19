package app.easywake;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * Street life and something to do in the open world. Pure Java, driven from
 * CasinoWorld.update; checked off the phone by tools/claude-mode/TLife.
 *
 * Odd jobs turn up by themselves while you're out and about, and you can ignore them:
 *   - a package to carry from one place to another against the clock,
 *   - fares to pick up and drop off whenever you're driving a taxi,
 *   - a dropped wallet to hand back (or keep).
 * Each one pays coupons and builds your standing in the city, which raises what jobs pay
 * and changes how people on the street greet you. Besides that, people stop and talk to
 * each other, and say hello as you pass.
 */
final class CasinoLife {
    static final int NONE = 0, COURIER = 1, FARE = 2, WALLET = 3;

    /** Places a job can start or end: name, x, z (all on a pavement). */
    static final Object[][] STOPS = {
            {"the casino", 0f, 16.2f}, {"The Last Call", 37f, 16.2f},
            {"Lucky Pawn", -33f, 28f}, {"Gold Rush Jewelers", -44f, 28f},
            {"the Midnight Diner", -14f, 28f}, {"Threads", -3f, 28f},
            {"the Starlite Motel", 14f, 28f}, {"Bullseye Range", 41f, 28f},
            {"the Spray Shop", -70f, 28f}, {"Burger Barn", -39f, -41.5f},
            {"Pixel Palace", -22f, -41.5f}, {"Suds Laundromat", -7f, -41.5f},
            {"Gas 'N Go", -72f, 14f}, {"Founders Park", 64f, 32f},
            {"Police HQ", 49f, -7f}, {"Harbor Road", -20f, 54.5f},
            {"the harbor end", 30f, 54.5f}, {"Back Street", 30f, -30.4f},
            {"West Avenue", -49f, -20f}, {"the lock-ups", -70f, -30.4f}};

    static final String[] RANKS = {"Stranger", "Familiar face", "Regular", "Local hero",
            "Big shot", "Legend of the Strip"};
    static final int[] RANK_AT = {0, 10, 30, 70, 150, 300};

    static final String[] CHAT = {"Did you see the game last night?", "Rent went up again.",
            "I'm telling you, the slots are loose on Tuesdays.", "No way. Really?",
            "That's what I heard.", "You want to get a burger?", "My feet are killing me.",
            "He still owes me twenty.", "Ha! Good one.", "It's going to rain, I can feel it.",
            "They never fix this road.", "I won forty coupons yesterday.", "And then I lost them.",
            "Tell your mother I said hi.", "Same time tomorrow?", "You look tired.",
            "Parking here is a joke.", "I'm thinking of getting a dog."};
    static final String[] HELLO = {"Evening.", "Nice night.", "Hey there.", "How's it going?",
            "Watch your step.", "Hi."};
    static final String[] HELLO_KNOWN = {"Hey, it's you!", "Good to see you again.",
            "You're the one who helps out, right?", "Looking sharp.", "Evening, friend.",
            "My cousin says you're all right."};
    static final String[] HELLO_FAMOUS = {"That's them! That's the legend!",
            "Can I shake your hand?", "This town owes you one.", "Respect.",
            "Everybody knows you round here."};
    static final String[] THANKS = {"My wallet! Thank you!", "You're a lifesaver.",
            "I thought it was gone for good.", "Honest people still exist!"};
    static final String[] TAXI = {"Taxi!", "Over here!", "Hey, cab!"};
    static final String[] RIDE_END = {"Keep the change.", "Smooth ride, thanks.",
            "Right on time.", "Cheers, driver."};

    private final CasinoWorld w;
    private final Random rnd;
    /** Indexes into STOPS that are open ground on the walk grid. */
    final List<Integer> stops = new ArrayList<>();

    // ---- what the screen shows
    /** A marker for the screen to point at, and the line of text that goes with it. */
    boolean goalOn;
    float goalX, goalZ;
    String goalLine;

    // ---- the job in hand
    int gig = NONE, stage;
    int from, to;
    float timer, total, offerLeft;
    boolean late;
    int pay;
    private float nextIn = 14;
    private CasinoWorld.Person rider, owner;
    private float carHealthAtPickup;
    private int walletCash;
    /** The package or wallet lying in the world, for drawing. */
    boolean itemOn;
    float itemX, itemZ;

    // ---- standing
    /** Standing in the city. The screen saves it. */
    int rep;
    int deliveries, fares, wallets;

    private float chatScan, helloCool = 6;
    private final float[] tmp = new float[16];

    CasinoLife(CasinoWorld world, long seed) {
        w = world;
        rnd = new Random(seed * 31 + 7);
        for (int i = 0; i < STOPS.length; i++) {
            float x = (Float) STOPS[i][1], z = (Float) STOPS[i][2];
            if (w.nav == null || w.nav.open(x, z)) stops.add(i);
        }
    }

    static int rank(int rep) {
        int r = 0;
        for (int i = 0; i < RANK_AT.length; i++) if (rep >= RANK_AT[i]) r = i;
        return r;
    }

    /** What a job pays at this standing: 8% more per rank. */
    int scaled(float base) {
        return Math.round(base * (1 + 0.08f * rank(rep)) / 5f) * 5;
    }

    String standing() {
        int r = rank(rep);
        String next = r + 1 < RANKS.length ? String.format(Locale.US, " (%d to %s)",
                RANK_AT[r + 1] - rep, RANKS[r + 1]) : "";
        return RANKS[r] + next;
    }

    private static float sx(int stop) {
        return (Float) STOPS[stop][1];
    }

    private static float sz(int stop) {
        return (Float) STOPS[stop][2];
    }

    private static String name(int stop) {
        return (String) STOPS[stop][0];
    }

    private float away(float x, float z) {
        return (float) Math.hypot(x - w.player.x, z - w.player.z);
    }

    /** True while nothing more pressing is going on. */
    private boolean quiet() {
        return w.escort <= 0 && !w.alarm && w.contract == null && !w.rangeOn
                && w.traffic.stars() == 0 && w.suspicion < 0.3f;
    }

    private boolean inTaxi() {
        return w.traffic.driving != null && w.traffic.driving.type == CasinoTraffic.TAXI;
    }

    /** At the marker: on foot within a step or two, or stopped beside it in a car. */
    private boolean arrived(float x, float z) {
        CasinoTraffic.Car c = w.traffic.driving;
        if (c != null) return away(x, z) < 8f && Math.abs(c.speed) < 1.5f;
        return away(x, z) < 2.2f;
    }

    void update(float dt) {
        chatter(dt);
        hello(dt);
        if (gig == NONE) {
            goalOn = false;
            goalLine = null;
            itemOn = false;
            if (!quiet()) return;
            nextIn -= dt;
            if (nextIn <= 0) offer();
            return;
        }
        // Trouble puts the job on hold rather than losing it.
        switch (gig) {
            case COURIER:
                courier(dt);
                break;
            case FARE:
                fare(dt);
                break;
            default:
                wallet(dt);
                break;
        }
    }

    private void end(float wait) {
        gig = NONE;
        stage = 0;
        goalOn = false;
        goalLine = null;
        itemOn = false;
        late = false;
        nextIn = wait;
        if (rider != null) {
            rider.active = false;
            w.people.remove(rider);
            rider = null;
        }
        owner = null;
    }

    private void offer() {
        if (stops.size() < 4) {
            nextIn = 60;
            return;
        }
        if (inTaxi()) {
            startFare();
        } else if (rnd.nextFloat() < 0.3f && startWallet()) {
            return;
        } else if (w.traffic.driving == null || true) {
            startCourier();
        }
    }

    /** A stop between near and far metres from (x, z), or -1. */
    private int pick(float x, float z, float near, float far, int not) {
        int best = -1, seen = 0;
        for (int s : stops) {
            if (s == not) continue;
            float d = (float) Math.hypot(sx(s) - x, sz(s) - z);
            if (d < near || d > far) continue;
            // Reservoir pick: every candidate equally likely.
            if (rnd.nextInt(++seen) == 0) best = s;
        }
        return best;
    }

    // ------------------------------------------------------------------ courier

    private void startCourier() {
        from = pick(w.player.x, w.player.z, 18, 110, -1);
        if (from < 0) from = pick(w.player.x, w.player.z, 0, 400, -1);
        to = pick(sx(from), sz(from), 45, 170, from);
        if (from < 0 || to < 0) {
            nextIn = 30;
            return;
        }
        gig = COURIER;
        stage = 0;
        offerLeft = 120;
        float d = (float) Math.hypot(sx(to) - sx(from), sz(to) - sz(from));
        pay = scaled(40 + d * 1.2f);
        itemOn = true;
        itemX = sx(from);
        itemZ = sz(from);
        w.toast = "Odd job: a package is waiting at " + name(from) + ". " + pay
                + " coupons to deliver it.";
    }

    private void courier(float dt) {
        if (stage == 0) {
            goalOn = true;
            goalX = sx(from);
            goalZ = sz(from);
            goalLine = String.format(Locale.US, "Odd job: pick up the package at %s  •  %d m",
                    name(from), Math.round(away(goalX, goalZ)));
            offerLeft -= dt;
            if (offerLeft <= 0) {
                end(35);
                return;
            }
            if (arrived(goalX, goalZ)) {
                stage = 1;
                itemOn = false;
                float d = (float) Math.hypot(sx(to) - sx(from), sz(to) - sz(from));
                // Time to run it comfortably on foot; a car makes it easy.
                total = timer = 25 + d / 2.6f;
                late = false;
                w.toast = String.format(Locale.US, "Got it. Deliver to %s within %s.", name(to),
                        clock(timer));
            }
            return;
        }
        goalOn = true;
        goalX = sx(to);
        goalZ = sz(to);
        timer -= dt;
        if (!late && timer <= 0) {
            late = true;
            w.toast = "Running late: the package is still wanted, but for half pay.";
        }
        // Nobody waits for ever: long after the deadline the job is quietly dropped.
        if (late && timer < -150) {
            w.toast = "Too late: they stopped waiting for that package.";
            end(30);
            return;
        }
        goalLine = String.format(Locale.US, "Deliver to %s  •  %d m  •  %s", name(to),
                Math.round(away(goalX, goalZ)), late ? "late" : clock(timer));
        if (arrived(goalX, goalZ)) {
            int got = late ? pay / 2 : pay;
            boolean fast = !late && timer > total * 0.4f;
            if (fast) got += pay / 4;
            w.cashDue += got;
            deliveries++;
            rep += late ? 1 : 2;
            w.toast = String.format(Locale.US, "Delivered%s: +%d coupons. Standing: %s.",
                    fast ? ", and fast" : "", got, standing());
            end(18 + rnd.nextFloat() * 14);
        }
    }

    static String clock(float secs) {
        int s = Math.max(0, (int) Math.ceil(secs));
        return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
    }

    // ------------------------------------------------------------------ taxi fares

    private void startFare() {
        from = pick(w.player.x, w.player.z, 25, 140, -1);
        if (from < 0) from = pick(w.player.x, w.player.z, 0, 400, -1);
        to = pick(sx(from), sz(from), 60, 220, from);
        if (from < 0 || to < 0) {
            nextIn = 20;
            return;
        }
        gig = FARE;
        stage = 0;
        offerLeft = 150;
        float d = (float) Math.hypot(sx(to) - sx(from), sz(to) - sz(from));
        pay = scaled(30 + d * 0.9f);
        rider = w.newPerson(CasinoWorld.STAFF);
        rider.x = rider.homeX = sx(from);
        rider.z = rider.homeZ = sz(from);
        rider.tough = false;
        w.toast = "Fare waiting at " + name(from) + ".";
    }

    private void fare(float dt) {
        if (!inTaxi()) {
            w.toast = stage == 1 ? "Your fare got out and found another cab."
                    : "The fare's gone to someone else.";
            end(25);
            return;
        }
        if (stage == 0) {
            goalOn = true;
            goalX = sx(from);
            goalZ = sz(from);
            goalLine = String.format(Locale.US, "Fare: pick up at %s  •  %d m", name(from),
                    Math.round(away(goalX, goalZ)));
            offerLeft -= dt;
            if (rider != null && away(goalX, goalZ) < 30) {
                rider.yaw = (float) Math.atan2(w.player.x - rider.x, -(w.player.z - rider.z));
                if (rider.bubbleT <= 0 && rnd.nextFloat() < dt * 0.4f) {
                    rider.bubble = TAXI[rnd.nextInt(TAXI.length)];
                    rider.bubbleT = 2.5f;
                }
            }
            if (offerLeft <= 0) {
                end(15);
                return;
            }
            if (arrived(goalX, goalZ)) {
                stage = 1;
                if (rider != null) {
                    rider.active = false;
                    w.people.remove(rider);
                    rider = null;
                }
                carHealthAtPickup = w.traffic.driving.health;
                w.toast = "\"" + name(to).substring(0, 1).toUpperCase(Locale.US)
                        + name(to).substring(1) + ", please.\"  " + pay + " coupons on the meter.";
            }
            return;
        }
        goalOn = true;
        goalX = sx(to);
        goalZ = sz(to);
        goalLine = String.format(Locale.US, "Fare: drop off at %s  •  %d m  •  %d coupons",
                name(to), Math.round(away(goalX, goalZ)), pay);
        if (arrived(goalX, goalZ)) {
            boolean rough = carHealthAtPickup - w.traffic.driving.health > 12;
            int tip = rough ? 0 : pay / 5;
            w.cashDue += pay + tip;
            fares++;
            rep += rough ? 1 : 2;
            w.toast = String.format(Locale.US, "%s  +%d coupons%s. Standing: %s.", rough
                    ? "\"Never again.\"" : "\"" + RIDE_END[rnd.nextInt(RIDE_END.length)] + "\"",
                    pay + tip, rough ? " (no tip: rough ride)" : " with the tip", standing());
            // The next fare comes quickly while you stay in the cab.
            end(6 + rnd.nextFloat() * 6);
        }
    }

    // ------------------------------------------------------------------ the dropped wallet

    private boolean startWallet() {
        if (w.traffic.driving != null) return false;
        CasinoWorld.Person best = null;
        for (CasinoWorld.Person p : w.people) {
            if (!p.active || p.kind != CasinoWorld.WANDER || p.ko || p.dead || p.flee > 0
                    || p.fighter || p.angry > 0 || p.chatT > 0) {
                continue;
            }
            if (w.regionAt(p.x, p.z) >= 0) continue;
            float d = away(p.x, p.z);
            if (d < 6 || d > 30) continue;
            if (best == null || rnd.nextBoolean()) best = p;
        }
        if (best == null) return false;
        gig = WALLET;
        stage = 0;
        owner = best;
        itemOn = true;
        itemX = best.x;
        itemZ = best.z;
        offerLeft = 75;
        walletCash = 90 + rnd.nextInt(16) * 10;
        w.toast = "Somebody just dropped their wallet.";
        return true;
    }

    private void wallet(float dt) {
        boolean gone = owner == null || !owner.active || owner.dead;
        if (stage == 0) {
            goalOn = true;
            goalX = itemX;
            goalZ = itemZ;
            goalLine = String.format(Locale.US, "A dropped wallet  •  %d m",
                    Math.round(away(goalX, goalZ)));
            offerLeft -= dt;
            if (offerLeft <= 0) {
                end(30);
                return;
            }
            if (w.traffic.driving == null && away(itemX, itemZ) < 1.6f) {
                stage = 1;
                itemOn = false;
                timer = 80;
                w.toast = walletCash + " coupons inside. Hand it back to its owner, or hold "
                        + "on to it.";
            }
            return;
        }
        timer -= dt;
        if (gone || timer <= 0) {
            w.cashDue += walletCash;
            rep = Math.max(0, rep - 2);
            w.toast = "You kept the wallet: +" + walletCash + " coupons. People notice that "
                    + "sort of thing. Standing: " + standing() + ".";
            end(40);
            return;
        }
        goalOn = true;
        goalX = owner.x;
        goalZ = owner.z;
        goalLine = String.format(Locale.US, "Give the wallet back  •  %d m  •  %s",
                Math.round(away(goalX, goalZ)), clock(timer));
        if (w.traffic.driving == null && away(owner.x, owner.z) < 2.0f) {
            int tip = scaled(walletCash * 0.45f);
            w.cashDue += tip;
            wallets++;
            rep += 3;
            owner.bubble = THANKS[rnd.nextInt(THANKS.length)];
            owner.bubbleT = 3.5f;
            owner.yaw = (float) Math.atan2(w.player.x - owner.x, -(w.player.z - owner.z));
            owner.idle = Math.max(owner.idle, 3);
            w.toast = "Wallet returned: +" + tip + " coupons as thanks. Standing: " + standing()
                    + ".";
            end(30 + rnd.nextFloat() * 20);
        }
    }

    // ------------------------------------------------------------------ people being people

    private static boolean free(CasinoWorld.Person p) {
        return p.active && p.kind == CasinoWorld.WANDER && !p.ko && !p.dead && p.down <= 0
                && p.fall <= 0 && p.flee <= 0 && p.cower <= 0 && !p.fighter && p.angry <= 0
                && p.challengeT <= 0 && p.act == CasinoFight.NONE;
    }

    /** Two passers-by who meet stop for a word. */
    private void chatter(float dt) {
        for (CasinoWorld.Person p : w.people) {
            if (p.chatCool > 0) p.chatCool -= dt;
            if (p.chatT <= 0) continue;
            CasinoWorld.Person o = p.chatWith;
            if (o == null || !free(p) || !free(o) || o.chatT <= 0) {
                p.chatT = 0;
                p.chatWith = null;
                p.chatCool = 25;
                continue;
            }
            p.chatT -= dt;
            p.idle = Math.max(p.idle, 0.5f);
            p.walk = 0;
            p.yaw = CasinoWorld.turn(p.yaw, (float) Math.atan2(o.x - p.x, -(o.z - p.z)), dt * 6);
            p.chatLine -= dt;
            if (p.chatLine <= 0 && o.bubbleT <= 0.4f && away(p.x, p.z) < 16) {
                p.bubble = CHAT[rnd.nextInt(CHAT.length)];
                p.bubbleT = 2.6f;
                p.chatLine = 4.4f + rnd.nextFloat() * 1.5f;
                o.chatLine = Math.max(o.chatLine, 2.3f);
            }
            if (p.chatT <= 0) {
                p.chatWith = null;
                p.chatCool = 30 + rnd.nextFloat() * 30;
            }
        }
        chatScan -= dt;
        if (chatScan > 0) return;
        chatScan = 0.7f;
        List<CasinoWorld.Person> ps = w.people;
        for (int i = 0; i < ps.size(); i++) {
            CasinoWorld.Person a = ps.get(i);
            if (a.chatT > 0 || a.chatCool > 0 || !free(a) || away(a.x, a.z) > 45) continue;
            for (int j = i + 1; j < ps.size(); j++) {
                CasinoWorld.Person b = ps.get(j);
                if (b.chatT > 0 || b.chatCool > 0 || !free(b)) continue;
                float d = (float) Math.hypot(a.x - b.x, a.z - b.z);
                if (d > 2.2f || d < 0.7f) continue;
                float len = 6 + rnd.nextFloat() * 7;
                a.chatT = b.chatT = len;
                a.chatWith = b;
                b.chatWith = a;
                a.chatLine = 0.3f;
                b.chatLine = 2.4f;
                break;
            }
        }
    }

    /** Someone you pass says hello; what they say depends on your standing. */
    private void hello(float dt) {
        helloCool -= dt;
        if (helloCool > 0 || !quiet() || w.traffic.driving != null || w.aiming) return;
        helloCool = 1.2f;
        CasinoWorld.Person me = w.player;
        for (CasinoWorld.Person p : w.people) {
            if (!free(p) || p.chatT > 0 || p.helloAt > w.time || p.bubbleT > 0) continue;
            float d = away(p.x, p.z);
            if (d > 2.8f || d < 0.5f) continue;
            // Only someone who's facing you.
            float fx = (float) Math.sin(p.yaw), fz = (float) -Math.cos(p.yaw);
            if (fx * (me.x - p.x) + fz * (me.z - p.z) < d * 0.3f) continue;
            p.helloAt = w.time + 90;
            int r = rank(rep);
            // Strangers are greeted now and then; well-known faces nearly always.
            if (rnd.nextFloat() > 0.3f + 0.15f * r) continue;
            String[] lines = r >= 4 ? HELLO_FAMOUS : r >= 1 ? HELLO_KNOWN : HELLO;
            p.bubble = lines[rnd.nextInt(lines.length)];
            p.bubbleT = 2.8f;
            helloCool = 9 + rnd.nextFloat() * 8;
            return;
        }
    }

    // ------------------------------------------------------------------ drawing

    /** The package or wallet on the ground, and a beam of light over the place to go. */
    void draw(CasinoWorld.PartSink s) {
        if (itemOn && !w.far(itemX, itemZ)) {
            float bob = (float) Math.sin(w.time * 2.4f) * 0.05f;
            CasinoWorld.Mat.identity(tmp);
            CasinoWorld.Mat.translate(tmp, itemX, (gig == WALLET ? 0.16f : 0.34f) + bob, itemZ);
            CasinoWorld.Mat.rotY(tmp, w.time * 1.4f);
            if (gig == WALLET) {
                CasinoWorld.Mat.scale(tmp, 0.22f, 0.05f, 0.14f);
                s.part(tmp, 0xFF6A3A1E, 0.35f);
            } else {
                CasinoWorld.Mat.scale(tmp, 0.42f, 0.34f, 0.42f);
                s.part(tmp, 0xFFB98A52, 0.25f);
                CasinoWorld.Mat.identity(tmp);
                CasinoWorld.Mat.translate(tmp, itemX, 0.34f + bob, itemZ);
                CasinoWorld.Mat.rotY(tmp, w.time * 1.4f);
                CasinoWorld.Mat.scale(tmp, 0.44f, 0.36f, 0.08f);
                s.part(tmp, 0xFFE8E0D0, 0.3f);
            }
        }
        if (goalOn && !w.far(goalX, goalZ)) {
            // A gold plate on the ground that turns, and a see-through column of light
            // over it, so the place can be found by eye from down the street.
            float pulse = 0.85f + 0.15f * (float) Math.sin(w.time * 3);
            CasinoWorld.Mat.identity(tmp);
            CasinoWorld.Mat.translate(tmp, goalX, 0.04f, goalZ);
            CasinoWorld.Mat.rotY(tmp, w.time * 0.9f);
            CasinoWorld.Mat.scale(tmp, 1.1f * pulse, 0.03f, 1.1f * pulse);
            s.part(tmp, 0xFFFFC83A, 0.9f);
            if (away(goalX, goalZ) > 3) {
                CasinoWorld.Mat.identity(tmp);
                CasinoWorld.Mat.translate(tmp, goalX, 5f, goalZ);
                CasinoWorld.Mat.scale(tmp, 0.32f * pulse, 10f, 0.32f * pulse);
                s.part(tmp, 0xA0FFD45A, 1f);
            }
        }
    }
}
