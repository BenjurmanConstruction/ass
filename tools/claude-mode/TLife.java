package app.easywake;

import java.util.Random;

/**
 * Street life and odd jobs (CasinoLife), played off the phone.
 *  - every job stop is open ground and can be walked to from the casino's front door;
 *  - a player who goes where the marker says finishes packages and wallets, gets paid and
 *    gains standing; a taxi driver finishes fares;
 *  - a player who ignores everything loses nothing and the offers lapse;
 *  - passers-by stop to talk and move on again, and say hello.
 */
public class TLife {
    static int fails = 0;

    static void check(String what, boolean ok) {
        if (!ok) fails++;
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
    }

    /** Moves the player toward (x, z) along the walk grid at pace metres a second. */
    static void walk(CasinoWorld w, float x, float z, float pace, float dt) {
        float[] path = w.nav.clear(w.player.x, w.player.z, x, z) ? null
                : w.nav.find(w.player.x, w.player.z, x, z, 200000);
        float tx = x, tz = z;
        if (path != null && path.length >= 4) {
            int i = 0;
            while (i < path.length / 2 - 1 && Math.hypot(path[i * 2] - w.player.x,
                    path[i * 2 + 1] - w.player.z) < 0.6f) {
                i++;
            }
            tx = path[i * 2];
            tz = path[i * 2 + 1];
        }
        float dx = tx - w.player.x, dz = tz - w.player.z;
        float l = (float) Math.hypot(dx, dz);
        if (l < 1e-3f) return;
        float st = Math.min(l, pace * dt);
        w.player.x += dx / l * st;
        w.player.z += dz / l * st;
    }

    public static void main(String[] a) {
        CasinoWorld w = new CasinoWorld(5);
        CasinoLife life = w.life;
        check("all " + CasinoLife.STOPS.length + " job stops are open ground (" + life.stops.size()
                + ")", life.stops.size() == CasinoLife.STOPS.length);
        int reach = 0;
        for (Object[] s : CasinoLife.STOPS) {
            float x = (Float) s[1], z = (Float) s[2];
            float[] p = w.nav.find(0, 16.2f, x, z, 400000);
            if (p != null || Math.hypot(x, z - 16.2f) < 1) reach++;
            else System.out.println("      can't walk to " + s[0]);
        }
        check("every stop can be walked to from the casino door (" + reach + ")",
                reach == CasinoLife.STOPS.length);
        check("ranks rise with standing", CasinoLife.rank(0) == 0 && CasinoLife.rank(10) == 1
                && CasinoLife.rank(299) == 4 && CasinoLife.rank(300) == 5);

        // ---- on foot, doing what the marker says, for 25 minutes of game time
        // (The walker here follows the walk grid, which runs through locked doors; a real
        // player goes round. Unlock them so it doesn't stand pushing at one.)
        for (CasinoWorld.Door d : w.doors) d.unlocked = true;
        w.player.x = 0;
        w.player.z = 16.2f;
        float dt = 1 / 30f;
        int paid = 0, offers = 0, lastGig = 0, chats = 0, hellos = 0, longest = 0;
        float stuckFor = 0;
        String lastLine = "";
        java.util.Set<CasinoWorld.Person> chatting = new java.util.HashSet<>();
        for (int f = 0; f < 30 * 60 * 25; f++) {
            if (life.goalOn) walk(w, life.goalX, life.goalZ, 4.2f, dt);
            w.update(dt, 0, 0);
            w.suspicion = 0;
            paid += w.cashDue;
            w.cashDue = 0;
            w.toast = null;
            if (life.gig != lastGig) {
                if (life.gig != CasinoLife.NONE) offers++;
                lastGig = life.gig;
                stuckFor = 0;
            }
            if (life.gig != CasinoLife.NONE) {
                stuckFor += dt;
                longest = Math.max(longest, (int) stuckFor);
            }
            for (CasinoWorld.Person p : w.people) {
                if (p.chatT > 0 && chatting.add(p)) chats++;
                if (p.chatT <= 0) chatting.remove(p);
                if (p.bubble != null && p.bubbleT > 2.75f && p.bubbleT < 2.8f + dt
                        && java.util.Arrays.asList(CasinoLife.HELLO).contains(p.bubble)) {
                    hellos++;
                }
            }
        }
        System.out.printf("      25 min on foot: %d jobs offered, %d packages, %d wallets, "
                + "%d coupons, standing %d (%s), longest job %d s, %d chats, %d hellos%n", offers,
                life.deliveries, life.wallets, paid, life.rep, life.standing(), longest,
                chats / 2, hellos);
        check("packages get delivered", life.deliveries >= 4);
        check("wallets get handed back", life.wallets >= 1);
        check("jobs pay", paid > 500);
        check("standing goes up", life.rep >= 10);
        check("no job hangs about for more than four minutes", longest < 240);
        check("people stop to talk", chats >= 6);
        int frozen = 0;
        for (CasinoWorld.Person p : w.people) if (p.chatT > 20) frozen++;
        check("nobody is stuck talking", frozen == 0);

        // ---- ignoring everything: offers lapse, nothing is taken away
        CasinoWorld w2 = new CasinoWorld(6);
        w2.player.x = -30;
        w2.player.z = 0;
        int seen = 0, last2 = 0, cash2 = 0;
        for (int f = 0; f < 30 * 60 * 12; f++) {
            w2.update(dt, 0, 0);
            w2.suspicion = 0;
            cash2 += w2.cashDue;
            w2.cashDue = 0;
            if (w2.life.gig != last2) {
                if (w2.life.gig != CasinoLife.NONE) seen++;
                last2 = w2.life.gig;
            }
        }
        System.out.printf("      12 min standing still: %d offers came and went, %d coupons, "
                + "standing %d%n", seen, cash2, w2.life.rep);
        check("offers keep coming and lapse when ignored", seen >= 3);
        check("ignoring them costs nothing", cash2 >= 0 && w2.life.rep == 0);

        // ---- taxi fares: sit in a cab and stop where the marker says
        CasinoWorld w3 = new CasinoWorld(7);
        CasinoTraffic.Car cab = null;
        for (CasinoTraffic.Car c : w3.traffic.cars) {
            if (c.type == CasinoTraffic.TAXI && !c.wrecked) {
                cab = c;
                break;
            }
        }
        check("there's a taxi in town", cab != null);
        if (cab != null) {
            cab.driver = false;
            w3.traffic.driving = cab;
            int cash3 = 0;
            float hold = 0;
            for (int f = 0; f < 30 * 60 * 10; f++) {
                // "Drive" by sliding the cab toward the marker, then stopping there.
                if (w3.life.goalOn) {
                    float dx = w3.life.goalX - cab.x, dz = w3.life.goalZ - cab.z;
                    float l = (float) Math.hypot(dx, dz);
                    if (l > 5) {
                        cab.x += dx / l * 12 * dt;
                        cab.z += dz / l * 12 * dt;
                    }
                }
                cab.speed = 0;
                cab.health = 100;
                float cx = cab.x, cz = cab.z;
                w3.update(dt, 0, 0);
                cab.x = cx;
                cab.z = cz;
                w3.player.x = cx;
                w3.player.z = cz;
                w3.traffic.driving = cab;
                w3.suspicion = 0;
                cash3 += w3.cashDue;
                w3.cashDue = 0;
            }
            System.out.printf("      10 min in a cab: %d fares, %d coupons, standing %d%n",
                    w3.life.fares, cash3, w3.life.rep);
            check("fares get picked up and dropped off", w3.life.fares >= 4);
            check("fares pay", cash3 > 400);
            int riders = 0;
            for (CasinoWorld.Person p : w3.people) if (p.kind == CasinoWorld.STAFF && p.homeX == p.x && p.bubble != null && java.util.Arrays.asList(CasinoLife.TAXI).contains(p.bubble)) riders++;
            check("no more than one fare stands waiting", riders <= 1);
        }
        System.out.println(fails == 0 ? "ALL PASSED" : fails + " FAILED");
    }
}
