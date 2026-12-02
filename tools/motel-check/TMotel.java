package app.easywake;

import java.util.Map;

/** The motel rooms: reachable once unlocked, guests placed as intended, loot and bag rules. */
public class TMotel {
    static int bad;

    static void check(String what, boolean ok) {
        System.out.println((ok ? "ok    " : "FAIL  ") + what);
        if (!ok) bad++;
    }

    public static void main(String[] a) {
        // A day on which room 3 has a guest and one on which it does not.
        int with = -1, without = -1;
        for (int d = 20000; d < 20100; d++) {
            if (CasinoLoot.occupied(d, 3) && with < 0) with = d;
            if (!CasinoLoot.occupied(d, 3) && without < 0) without = d;
        }
        int occ = 0;
        for (int d = 20000; d < 20400; d++) {
            for (int r = 3; r <= 6; r++) if (CasinoLoot.occupied(d, r)) occ++;
        }
        check("about half the rooms are occupied (" + occ + " of 1600)", occ > 650 && occ < 950);

        CasinoWorld.today = with;
        CasinoWorld w = new CasinoWorld(3);
        int rooms = 0, dailies = 0;
        for (CasinoWorld.Door d : w.doors) {
            if (d.id.startsWith("room") && d.id.endsWith("@" + with)) rooms++;
        }
        for (CasinoWorld.Spot s : w.spots) if (s.daily) dailies++;
        check("four new room doors carry today's stamp", rooms == 4);
        check("thirteen daily containers (3 a room, and the till)", dailies == 13);

        // Locked: no way in. Unlocked: every container can be walked to from the walkway.
        CasinoWorld.Spot safe = null;
        for (CasinoWorld.Spot s : w.spots) if (s.daily && s.id.startsWith("m3safe")) safe = s;
        w.player.x = 3;
        w.player.z = 28.8f;
        w.camYaw = (float) Math.PI;
        for (int i = 0; i < 90; i++) w.update(1 / 30f, 0, -1);
        check("a locked room door keeps you out (stopped at z " + w.player.z + ")",
                w.player.z < 30 && w.player.z > 29.2f);
        for (CasinoWorld.Door d : w.doors) w.unlockDoor(d);
        for (int i = 0; i < 60; i++) w.update(1 / 30f, 0, 0);
        for (CasinoWorld.Spot s : w.spots) {
            if (!s.daily && !"motelkey".equals(s.id)) continue;
            // Stand a step toward the middle of the room from the container.
            float cx = s.x < 21 ? (float) (Math.floor((s.x - 0.5f) / 5) * 5 + 0.5f + 2.2f) : 29.4f;
            float cz = s.x < 21 ? 33f : 32f;
            boolean path = w.nav.clear(15, 28.5f, cx, cz) || w.nav.find(15, 28.5f, cx, cz, 9000) != null;
            w.player.x = cx;
            w.player.z = cz;
            boolean near = Math.hypot(s.x - cx, s.z - cz) < 6;
            check(s.id + ": a way in from the walkway", path && near);
        }

        // The guest in room 3: does not see you at the door or the suitcase, sees you at the safe.
        CasinoWorld.Person guest = null;
        for (CasinoWorld.Person p : w.people) {
            if (p.sitting && p.x > 0.5f && p.x < 5.5f && p.z > 30 && p.z < 38) guest = p;
        }
        check("room 3 has a guest on the bed on an occupied day", guest != null);
        if (guest != null) {
            check("guest does not see the doorway", !w.canSee(guest, 3.0f, 30.6f, 9));
            check("guest does not see you at the suitcase", !w.canSee(guest, 4.4f, 31.6f, 9));
            check("guest does not see you at the nightstand", !w.canSee(guest, 4.9f, 36.6f, 9));
            check("guest sees you at the safe", w.canSee(guest, 1.9f, 35.1f, 9));
        }
        // Sneaking past is slower to raise suspicion than walking in front of them.
        float walkS = suspicionAfter(with, false), sneakS = suspicionAfter(with, true);
        System.out.printf("      2 seconds in front of the guest: walking %.2f, sneaking %.2f%n",
                walkS, sneakS);
        check("standing in the guest's view raises suspicion", walkS > 0.2f);
        check("sneaking raises it more slowly", sneakS < walkS * 0.75f);
        // Running behind their back is heard; creeping is not.
        check("running behind the guest is heard", heard(with, 1f, false) > 0.05f);
        check("creeping behind the guest is not", heard(with, 0.5f, true) == 0);

        CasinoWorld.today = without;
        CasinoWorld w2 = new CasinoWorld(3);
        boolean any = false;
        for (CasinoWorld.Person p : w2.people) {
            if (p.sitting && p.x > 0.5f && p.x < 5.5f && p.z > 30 && p.z < 38) any = true;
        }
        check("room 3 is empty on an unoccupied day", !any);

        // Loot rolls and the bag.
        long total = 0;
        int n = 0;
        for (int d = 0; d < 300; d++) {
            for (int r = 3; r <= 6; r++) {
                for (int t = 0; t < 3; t++) {
                    String id = "m" + r + new String[]{"stand", "case", "safe"}[t] + "@" + d;
                    CasinoLoot.Haul h = CasinoLoot.roll(id, t);
                    CasinoLoot.Haul again = CasinoLoot.roll(id, t);
                    if (h.coupons != again.coupons || h.items.size() != again.items.size()) bad++;
                    total += h.coupons;
                    for (CasinoLoot.Item it : h.items) total += it.value;
                }
                n++;
            }
        }
        System.out.printf("      an average room is worth %,d coupons%n", total / n);
        check("a room is worth robbing but not a jackpot (800 to 3,500)",
                total / n > 800 && total / n < 3500);
        Map<String, Integer> bag = CasinoLoot.parse("watch:2,laptop:1,junk:4,ring:x");
        check("bag reads back what it should, and drops rubbish",
                CasinoLoot.count(bag) == 3 && CasinoLoot.value(bag) == 260 * 2 + 620
                        && CasinoLoot.format(bag).equals("watch:2,laptop:1"));
        System.out.println(bad == 0 ? "ALL PASSED" : bad + " FAILED");
        if (bad > 0) System.exit(1);
    }

    static float suspicionAfter(int day, boolean sneak) {
        CasinoWorld.today = day;
        CasinoWorld w = new CasinoWorld(3);
        for (CasinoWorld.Door d : w.doors) w.unlockDoor(d);
        w.player.x = 1.7f;
        w.player.z = 34.8f;
        w.sneaking = sneak;
        for (int i = 0; i < 60; i++) w.update(1 / 30f, 0, 0);
        return w.suspicion;
    }

    static float heard(int day, float stick, boolean sneak) {
        CasinoWorld.today = day;
        CasinoWorld w = new CasinoWorld(3);
        for (CasinoWorld.Door d : w.doors) w.unlockDoor(d);
        w.player.x = 4.9f;
        w.player.z = 36.4f;
        w.camYaw = 0;
        w.sneaking = sneak;
        float max = 0;
        // Jog up and down behind them for a second.
        for (int i = 0; i < 30; i++) {
            w.update(1 / 30f, 0, (i / 8) % 2 == 0 ? stick : -stick);
            max = Math.max(max, w.suspicion);
        }
        return max;
    }
}
