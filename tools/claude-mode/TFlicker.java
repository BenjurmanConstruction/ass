package app.easywake;

/**
 * Faces built lying exactly on other faces flicker. Mesh.settle lifts each one a few
 * millimetres when the world is built; this confirms it found some and left none behind.
 */
public class TFlicker {
    public static void main(String[] a) {
        CasinoWorld w = new CasinoWorld(5);
        int again = w.mesh.settle();
        System.out.println("faces lifted off others when the world was built: " + w.settled);
        System.out.println("still lying exactly on another face afterwards: " + again);
        System.out.println(w.settled > 0 && again == 0 ? "ALL PASSED" : "FAILED");
    }
}
