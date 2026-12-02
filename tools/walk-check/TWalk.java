package app.easywake;

/** Walks the player from the front door to every game with the "walk me to" helper. */
public class TWalk {
    public static void main(String[] a) {
        int bad = 0, n = 0;
        CasinoWorld probe = new CasinoWorld(7);
        for (int k = 0; k < probe.spots.size(); k++) {
            if (probe.spots.get(k).type != CasinoWorld.GAME) continue;
            CasinoWorld w = new CasinoWorld(7);
            CasinoWorld.Spot s = w.spots.get(k);
            if (Math.abs(s.x) > 18 || Math.abs(s.z) > 14) continue; // other rooms: skipped here
            w.player.x = 0;
            w.player.z = 12.5f;
            w.walkTo(s);
            float t = 0;
            while (w.autoSpot != null && t < 60) {
                w.update(1 / 30f, 0, 0);
                t += 1 / 30f;
            }
            n++;
            boolean ok = w.autoArrived == s;
            if (!ok) bad++;
            System.out.printf("%-22s %-10s %5.1fs  %s%n", s.label, s.key, t,
                    ok ? "ok" : "FAILED at " + w.player.x + "," + w.player.z + " toast " + w.toast);
        }
        System.out.println(bad == 0 ? "ALL " + n + " REACHED" : bad + " FAILED");
        if (bad > 0) System.exit(1);
    }
}
