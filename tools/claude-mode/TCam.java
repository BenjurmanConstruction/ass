package app.easywake;

/**
 * Walks the player through open doorways and watches the camera. The camera should glide:
 * any frame where its distance from the player jumps by more than 0.5 m is a pop, which on
 * the phone reads as a flicker in the doorway.
 *
 * args: none. Prints the pops per doorway and the closest the camera got.
 */
public class TCam {
    public static void main(String[] a) {
        CasinoWorld w = new CasinoWorld(5);
        for (int i = 0; i < 30; i++) w.update(0.033f, 0, 0);
        // {name, x0, z0, x1, z1}: straight walks through openings that have no door.
        Object[][] walks = {
                {"casino front door, going out", 0f, 9f, 0f, 19f},
                {"casino front door, coming in", 0f, 19f, 0f, 9f},
                {"casino front door, at an angle", -1.0f, 10f, 1.0f, 18f},
                {"bar door, going in", 37f, 17f, 37f, 9f},
        };
        int total = 0;
        for (Object[] wk : walks) {
            float x0 = (Float) wk[1], z0 = (Float) wk[2], x1 = (Float) wk[3], z1 = (Float) wk[4];
            float len = (float) Math.hypot(x1 - x0, z1 - z0);
            for (int pass = 0; pass < 3; pass++) {
                float pitch = pass == 0 ? 0.18f : pass == 1 ? 0.35f : 0.05f;
                w.camYaw = (float) Math.atan2(x1 - x0, -(z1 - z0));
                w.camPitch = pitch;
                w.camDistNow = 0;
                float[] view = new float[16], proj = new float[16], eye = new float[3];
                float last = -1, closest = 99;
                int pops = 0;
                String where = "";
                for (float t = 0; t <= len; t += 0.07f) {
                    w.player.x = x0 + (x1 - x0) * t / len;
                    w.player.z = z0 + (z1 - z0) * t / len;
                    w.time += 0.033f;
                    w.camera(1.9f, view, proj, eye);
                    float d = (float) Math.sqrt(Math.pow(eye[0] - w.player.x, 2)
                            + Math.pow(eye[1] - 1.45f, 2) + Math.pow(eye[2] - w.player.z, 2));
                    if (last >= 0 && Math.abs(d - last) > 0.5f) {
                        pops++;
                        where += String.format(" z%.1f(%.1f>%.1f)", w.player.z, last, d);
                    }
                    closest = Math.min(closest, d);
                    last = d;
                }
                total += pops;
                System.out.printf("%-34s pitch %.2f: %d pops, closest %.2f m%s%n", wk[0], pitch,
                        pops, closest, where);
            }
        }
        System.out.println(total == 0 ? "ALL SMOOTH" : total + " POPS");
    }
}
