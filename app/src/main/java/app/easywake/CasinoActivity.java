package app.easywake;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Walk around the casino and the strip in 3D. Joystick on the left, drag on the right to
 * look, buttons for whatever's nearby. Pick locks, find secrets, take contracts.
 */
public class CasinoActivity extends Activity {
    private CasinoWorld world;
    private GLSurfaceView gl;
    private Overlay overlay;
    private FrameLayout root;
    private LockView lockView;
    private final float[] viewProj = new float[16];
    private int glW = 1, glH = 1;
    private volatile float stickX, stickY;
    private final Random rnd = new Random();

    static final String GARAGE = "casinoGarage";
    private String lastGarage = "";
    private int garageTick;
    /** Standing in the city as last saved (CasinoLife.rep). */
    private int lastRep;
    static final String FLAGS = "casinoFlags", PICKS = "lockpicks", STYLE = "casinoStyle",
            WEAPON = "casinoWeapon";
    private MapView mapView;
    private volatile boolean sprayAsked;

    /** Parked in the spray booth: pay to repaint, repair and lose the cops. */
    // ---------------------------------------------------------------- the garage

    private static final int GARAGE_PRICE = 5000;

    private void garage() {
        stickX = stickY = 0;
        boolean owned;
        synchronized (world) {
            owned = world.flags.contains("own:garage");
        }
        if (owned) {
            new AlertDialog.Builder(this).setTitle("Your lock-up garages")
                    .setMessage("Four bays, all yours. Park a car inside one and get out: it'll "
                            + "be waiting there next time, paint and mods and all. Hop in any "
                            + "time to take it out.")
                    .setPositiveButton("Nice", null).show();
            return;
        }
        new AlertDialog.Builder(this).setTitle("Lock-up garages: for sale")
                .setMessage(String.format(Locale.US, "Four bays to keep your rides in. Cars "
                        + "you park inside stay there, even after you close the game. "
                        + "%,d FC. You have %,d.", GARAGE_PRICE, Wallet.coupons(this)))
                .setPositiveButton("Buy it", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        if (!pay(GARAGE_PRICE)) return;
                        synchronized (world) {
                            world.flags.add("own:garage");
                            lastGarage = world.garageSave();
                        }
                        saveFlags();
                        Prefs.putString(CasinoActivity.this, GARAGE, lastGarage);
                        overlay.show("The garages are yours. Park something nice in there.");
                    }
                }).setNegativeButton("Not now", null).show();
    }

    // ---------------------------------------------------------------- Spray Shop Customs

    private static final String[] PAINT_NAMES = {"Candy Red", "Midnight Blue", "Lime Green",
            "Hot Pink", "Gold Flake", "Pearl White", "Matte Black", "Royal Purple",
            "Sunset Orange", "Teal", "Gunmetal", "Sky Blue"};
    private static final int[] PAINTS = {0xFFC81E2A, 0xFF1A2A6A, 0xFF7AD82A, 0xFFF04AA8,
            0xFFD8A830, 0xFFF2F0EA, 0xFF141416, 0xFF5A2A8A, 0xFFF07A1E, 0xFF1E8A8A, 0xFF4A4E56,
            0xFF6AB8F0};
    private static final String[] RIM_NAMES = {"Steel", "Five-spoke alloy", "Chrome",
            "Gold mesh", "Black & red", "Spinners"};
    private static final int[] RIM_PRICES = {100, 400, 800, 1200, 700, 1500};
    private static final String[] NEON_NAMES = {"None", "Ice blue", "Hot pink", "Toxic green",
            "Purple", "Red", "Gold"};
    private static final int[] NEONS = {0, 0xFF30E0FF, 0xFFFF40C0, 0xFF60FF40, 0xFFA040FF,
            0xFFFF3030, 0xFFFFC030};
    private static final String[] STRIPE_NAMES = {"None", "White", "Black", "Red", "Gold",
            "Blue"};
    private static final int[] STRIPES = {0, 0xFFF2F2F2, 0xFF141416, 0xFFC81E2A, 0xFFD8A830,
            0xFF2A5AD8};

    /** The custom shop menu; it comes back after each job until you drive off. */
    private void offerSpray() {
        stickX = stickY = 0;
        final CasinoTraffic.Car car;
        synchronized (world) {
            car = world.traffic.driving;
        }
        if (car == null) return;
        final String[] items = {
                String.format(Locale.US, "Hide from the cops: respray & fix (%,d FC)",
                        CasinoTraffic.SPRAY_COST),
                "Repair the body and engine (100 FC)",
                "Paint (150 FC)",
                "Rims",
                "Neon underglow (600 FC)",
                "Window tint (200-400 FC)",
                car.spoiler ? "Remove spoiler" : "Spoiler (500 FC)",
                "Racing stripes (300 FC)",
                car.lowered ? "Raise it back up" : "Lower it (400 FC)",
                car.engine < 3 ? String.format(Locale.US, "Engine stage %d (%,d FC)",
                        car.engine + 1, ENGINE_PRICES[car.engine]) : "Engine: maxed out",
                car.armor < 3 ? String.format(Locale.US, "Armor level %d (%,d FC)",
                        car.armor + 1, ARMOR_PRICES[car.armor]) : "Armor: maxed out",
                "Drive away"};
        new AlertDialog.Builder(this)
                .setTitle(String.format(Locale.US, "Spray Shop Customs  (%,d FC)",
                        Wallet.coupons(this)))
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        customize(car, which);
                    }
                })
                .setCancelable(false).show();
    }

    private static final int[] ENGINE_PRICES = {1000, 2500, 5000};
    private static final int[] ARMOR_PRICES = {1500, 3000, 6000};

    private void customize(final CasinoTraffic.Car car, int which) {
        switch (which) {
            case 0:
                if (pay(CasinoTraffic.SPRAY_COST)) {
                    synchronized (world) {
                        world.traffic.respray();
                    }
                    overlay.show("Fresh paint. Nobody's looking for you.");
                }
                break;
            case 1:
                if (pay(100)) {
                    synchronized (world) {
                        car.health = 100;
                        world.traffic.fix(car);
                    }
                    overlay.show("Good as new.");
                }
                break;
            case 2:
                pick("Paint", PAINT_NAMES, null, new Pick() {
                    @Override
                    public void chose(int i) {
                        if (pay(150)) set(new Runnable() {
                            @Override
                            public void run() {
                                car.color = PAINTS[i];
                            }
                        });
                    }
                });
                return;
            case 3:
                pick("Rims", RIM_NAMES, RIM_PRICES, new Pick() {
                    @Override
                    public void chose(final int i) {
                        if (pay(RIM_PRICES[i])) set(new Runnable() {
                            @Override
                            public void run() {
                                car.rim = i;
                            }
                        });
                    }
                });
                return;
            case 4:
                pick("Neon underglow", NEON_NAMES, null, new Pick() {
                    @Override
                    public void chose(final int i) {
                        if (i == 0 || pay(600)) set(new Runnable() {
                            @Override
                            public void run() {
                                car.neon = NEONS[i];
                            }
                        });
                    }
                });
                return;
            case 5:
                pick("Window tint", new String[]{"Clear", "Dark (200 FC)", "Limo (400 FC)"},
                        null, new Pick() {
                            @Override
                            public void chose(final int i) {
                                if (i == 0 || pay(i == 1 ? 200 : 400)) set(new Runnable() {
                                    @Override
                                    public void run() {
                                        car.tint = i;
                                    }
                                });
                            }
                        });
                return;
            case 6:
                if (car.spoiler || pay(500)) {
                    synchronized (world) {
                        car.spoiler = !car.spoiler;
                    }
                }
                break;
            case 7:
                pick("Racing stripes", STRIPE_NAMES, null, new Pick() {
                    @Override
                    public void chose(final int i) {
                        if (i == 0 || pay(300)) set(new Runnable() {
                            @Override
                            public void run() {
                                car.stripes = STRIPES[i];
                            }
                        });
                    }
                });
                return;
            case 8:
                if (car.lowered || pay(400)) {
                    synchronized (world) {
                        car.lowered = !car.lowered;
                    }
                }
                break;
            case 9:
                if (car.engine < 3 && pay(ENGINE_PRICES[car.engine])) {
                    synchronized (world) {
                        car.engine++;
                    }
                    overlay.show("Engine stage " + car.engine + ": faster off the line, higher top end.");
                }
                break;
            case 10:
                if (car.armor < 3 && pay(ARMOR_PRICES[car.armor])) {
                    synchronized (world) {
                        car.armor++;
                    }
                    overlay.show("Armor level " + car.armor + ": takes a lot more punishment.");
                }
                break;
            default:
                synchronized (world) {
                    world.traffic.skipSpray();
                }
                return;
        }
        offerSpray();
    }

    private interface Pick {
        void chose(int i);
    }

    private void pick(String title, String[] names, int[] prices, final Pick p) {
        String[] items = names.clone();
        if (prices != null) {
            for (int i = 0; i < items.length; i++) {
                items[i] = String.format(Locale.US, "%s (%,d FC)", names[i], prices[i]);
            }
        }
        new AlertDialog.Builder(this).setTitle(title)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        p.chose(which);
                        offerSpray();
                    }
                })
                .setNegativeButton("Back", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        offerSpray();
                    }
                }).setCancelable(false).show();
    }

    private void set(Runnable r) {
        synchronized (world) {
            r.run();
        }
        Sfx.play(this, Sfx.CLICK);
    }

    private void oldSpray() {
        stickX = stickY = 0;
        final int cost = CasinoTraffic.SPRAY_COST;
        new AlertDialog.Builder(this).setTitle("Spray Shop")
                .setMessage(String.format(Locale.US, "New paint, fixed engine, and the cops "
                        + "won't recognize you. %,d coupons? You have %,d.", cost,
                        Wallet.coupons(this)))
                .setPositiveButton("Do it", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        if (!pay(cost)) {
                            synchronized (world) {
                                world.traffic.skipSpray();
                            }
                            return;
                        }
                        synchronized (world) {
                            world.traffic.respray();
                        }
                        overlay.show("Fresh paint. Nobody's looking for you.");
                    }
                }).setNegativeButton("No", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        synchronized (world) {
                            world.traffic.skipSpray();
                        }
                    }
                }).setCancelable(false).show();
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_FULLSCREEN);
        CasinoWorld.today = Progress.today();
        world = new CasinoWorld(System.nanoTime());
        world.life.rep = lastRep = Math.max(0, Prefs.getInt(this, "cityRep", 0));
        String saved = Prefs.getString(this, FLAGS);
        if (saved != null) {
            String day = "@" + CasinoWorld.today;
            for (String f : saved.split(",")) {
                // Yesterday's motel rooms are locked and restocked again.
                if (f.indexOf('@') >= 0 && !f.endsWith(day)) continue;
                if (!f.isEmpty()) world.flags.add(f);
            }
        }
        if (Prefs.getInt(this, "picksGift53", 0) == 0) {
            Prefs.putInt(this, "picksGift53", 1);
            Prefs.putInt(this, PICKS, Math.max(0, Prefs.getInt(this, PICKS, 5)) + 15);
        }
        world.applyFlags();
        world.hasPistol = world.flags.contains("item:pistol");
        if (world.hasPistol) world.flags.add("own:pistol");
        world.silencer = world.flags.contains("own:" + CasinoWeapons.SILENCER);
        CasinoWeapons.Gun eq = CasinoWeapons.find(Prefs.getString(this, WEAPON));
        if (eq != null && world.flags.contains("own:" + eq.id)) world.equip(eq);
        world.worn = CasinoShop.parseWorn(Prefs.getString(this, STYLE));
        if (world.flags.contains("own:garage")) {
            world.loadGarage(Prefs.getString(this, GARAGE));
            lastGarage = world.garageSave();
        }
        world.ownClothes();
        if (Prefs.getInt(this, PICKS, -1) < 0) Prefs.putInt(this, PICKS, 5);

        root = new FrameLayout(this);
        gl = new GLSurfaceView(this);
        gl.setEGLContextClientVersion(2);
        gl.setEGLConfigChooser(new DepthChooser());
        gl.setPreserveEGLContextOnPause(true);
        gl.setRenderer(new Renderer());
        root.addView(gl);
        overlay = new Overlay(this);
        root.addView(overlay);
        setContentView(root);
        hideBars();
    }

    private void hideBars() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideBars();
    }

    @Override
    protected void onResume() {
        super.onResume();
        gl.onResume();
        overlay.refreshJackpots = true;
    }

    private long skidAt;

    @Override
    protected void onPause() {
        Sfx.engine(this, false, 0, 0);
        gl.onPause();
        super.onPause();
    }

    @Override
    public void onBackPressed() {
        if (lockView != null) {
            closeLock();
            return;
        }
        if (mapView != null) {
            closeMap();
            return;
        }
        super.onBackPressed();
    }

    // ================================================================== saving

    private void saveFlags() {
        StringBuilder sb = new StringBuilder();
        synchronized (world) {
            for (String f : world.flags) {
                if (sb.length() > 0) sb.append(',');
                sb.append(f);
            }
        }
        Prefs.putString(this, FLAGS, sb.toString());
    }

    private int picks() {
        return Math.max(0, Prefs.getInt(this, PICKS, 5));
    }

    private int chipsFound() {
        int n = 0;
        for (String c : CasinoPlaces.CHIPS) {
            if (world.flags.contains("chip:" + c)) n++;
        }
        return n;
    }

    private void foundChip(String id) {
        synchronized (world) {
            world.flags.add("chip:" + id);
        }
        int n = chipsFound();
        Sfx.play(this, Sfx.BIG_WIN);
        overlay.show(String.format(Locale.US, "Lucky chip: %s  (%d of %d)",
                CasinoPlaces.chipName(id), n, CasinoPlaces.CHIPS.length));
        if (n == CasinoPlaces.CHIPS.length && !world.flags.contains("allchips")) {
            world.flags.add("allchips");
            Wallet.addCoupons(this, 2500);
            info("All twelve lucky chips",
                    "You found every lucky chip in town. The house pays out: 2,500 coupons.");
        }
        saveFlags();
    }

    // ================================================================== actions

    private void doAction(CasinoWorld.Action a) {
        switch (a.type) {
            case CasinoWorld.A_SPOT:
                useSpot((CasinoWorld.Spot) a.ref);
                break;
            case CasinoWorld.A_DOOR:
                useDoor((CasinoWorld.Door) a.ref);
                break;
            default:
                synchronized (world) {
                    world.doWorldAction(a);
                }
                if (a.type == CasinoWorld.A_TAKEDOWN) Sfx.play(this, Sfx.PUNCH);
                break;
        }
    }

    private void useDoor(final CasinoWorld.Door d) {
        if (d.master != null && world.flags.contains("key:" + d.master)) {
            synchronized (world) {
                world.unlockDoor(d);
            }
            Sfx.play(this, Sfx.CLICK);
            saveFlags();
            overlay.show(d.label + ": opened with the master key.");
            return;
        }
        if (d.key != null) {
            if (world.flags.contains("key:" + d.key)) {
                synchronized (world) {
                    world.unlockDoor(d);
                }
                Sfx.play(this, Sfx.CLICK);
                saveFlags();
                overlay.show(d.label + ": unlocked.");
            } else {
                overlay.show("Needs a key card. Somebody here keeps one in a desk.");
            }
            return;
        }
        startPick(d.label, d.pins, new Runnable() {
            @Override
            public void run() {
                synchronized (world) {
                    world.unlockDoor(d);
                }
                saveFlags();
                overlay.show(d.label + ": unlocked.");
            }
        });
    }

    private void useSpot(final CasinoWorld.Spot s) {
        switch (s.type) {
            case CasinoWorld.GAME:
                play(s);
                break;
            case CasinoWorld.LOOT:
                if (s.daily && !roomFor(s)) break;
                if (s.pins > 0) {
                    startPick(s.label, s.pins, new Runnable() {
                        @Override
                        public void run() {
                            takeLoot(s);
                        }
                    });
                } else {
                    takeLoot(s);
                }
                break;
            case CasinoWorld.NOTE:
                synchronized (world) {
                    world.flags.add("note:" + s.id);
                }
                saveFlags();
                info(CasinoPlaces.noteTitle(s.id), s.text);
                break;
            case CasinoWorld.CHIP:
                foundChip(s.id);
                break;
            case CasinoWorld.KEY:
                synchronized (world) {
                    world.flags.add("key:" + s.id);
                }
                saveFlags();
                Sfx.play(this, Sfx.CLICK);
                overlay.show("You took " + s.label + ".");
                break;
            case CasinoWorld.SHOP:
                if (CasinoShop.PAWN.equals(s.id)) shop();
                else if ("range".equals(s.id)) gunShop();
                else store(s.id);
                break;
            case CasinoWorld.RANGE_START:
                if (world.weapon == null || world.weapon.melee) {
                    overlay.show("Get a gun at the counter first, then pick it with the gun button.");
                    break;
                }
                synchronized (world) {
                    world.startRound();
                    world.aiming = true;
                    world.camYaw = (float) Math.PI;
                    world.aimPitch = 0.08f;
                }
                overlay.show("Targets pop up for 40 seconds. Heads are worth more.");
                break;
            default:
                break;
        }
    }

    // ---- stolen things

    static final String BAG = "casinoBag";

    private java.util.LinkedHashMap<String, Integer> stolen() {
        return CasinoLoot.parse(Prefs.getString(this, BAG));
    }

    private int bagSlots() {
        return owns("duffel") ? CasinoLoot.BIG_SLOTS : CasinoLoot.SLOTS;
    }

    /** Whether what is in there would fit; says so if not. */
    private boolean roomFor(CasinoWorld.Spot s) {
        int n = CasinoLoot.roll(s.id, s.tier).items.size();
        int have = CasinoLoot.count(stolen());
        if (n == 0 || have + n <= bagSlots()) return true;
        overlay.show(String.format(Locale.US, "No room: you're carrying %d of %d things. "
                + "Sell some at Lucky Pawn first.", have, bagSlots()));
        return false;
    }

    private void takeDaily(CasinoWorld.Spot s) {
        CasinoLoot.Haul h = CasinoLoot.roll(s.id, s.tier);
        StringBuilder got = new StringBuilder();
        if (h.coupons > 0) {
            Wallet.addCoupons(this, h.coupons);
            got.append(String.format(Locale.US, "%,d coupons", h.coupons));
        }
        if (!h.items.isEmpty()) {
            java.util.LinkedHashMap<String, Integer> bag = stolen();
            for (CasinoLoot.Item it : h.items) {
                Integer n = bag.get(it.id);
                bag.put(it.id, n == null ? 1 : n + 1);
                if (got.length() > 0) got.append(", ");
                got.append(it.name);
            }
            Prefs.putString(this, BAG, CasinoLoot.format(bag));
        }
        if (h.picks > 0) {
            Prefs.putInt(this, PICKS, picks() + h.picks);
            if (got.length() > 0) got.append(", ");
            got.append(h.picks).append(" lockpicks");
        }
        Sfx.play(this, Sfx.WIN);
        overlay.show("From " + s.label + ": " + got + ".");
    }

    /** Lucky Pawn buys what you bring in, no questions. */
    private void fence() {
        final java.util.LinkedHashMap<String, Integer> bag = stolen();
        if (bag.isEmpty()) {
            overlay.show("You've got nothing to sell. Motel rooms are a start.");
            return;
        }
        final List<String> items = new ArrayList<>();
        final List<String> ids = new ArrayList<>();
        items.add(String.format(Locale.US, "Sell everything  \u2022  %,d coupons",
                CasinoLoot.value(bag)));
        ids.add(null);
        for (java.util.Map.Entry<String, Integer> e : bag.entrySet()) {
            CasinoLoot.Item it = CasinoLoot.find(e.getKey());
            items.add(String.format(Locale.US, "%s%s  \u2022  %,d each", it.name,
                    e.getValue() > 1 ? " \u00d7" + e.getValue() : "", it.value));
            ids.add(it.id);
        }
        new AlertDialog.Builder(this).setTitle("Sell to Lucky Pawn")
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        String id = ids.get(which);
                        int paid;
                        if (id == null) {
                            paid = CasinoLoot.value(bag);
                            bag.clear();
                        } else {
                            paid = CasinoLoot.find(id).value;
                            int n = bag.get(id) - 1;
                            if (n <= 0) bag.remove(id);
                            else bag.put(id, n);
                        }
                        Prefs.putString(CasinoActivity.this, BAG, CasinoLoot.format(bag));
                        Wallet.addCoupons(CasinoActivity.this, paid);
                        Sfx.play(CasinoActivity.this, Sfx.CHIPS);
                        overlay.show(String.format(Locale.US, "Sold for %,d coupons.", paid));
                        if (!bag.isEmpty()) fence();
                    }
                }).setNegativeButton("Done", null).show();
    }

    private void takeLoot(CasinoWorld.Spot s) {
        synchronized (world) {
            world.flags.add("loot:" + s.id);
        }
        saveFlags();
        if (s.daily) {
            takeDaily(s);
            return;
        }
        if (s.reward > 0) {
            Wallet.addCoupons(this, s.reward);
            Sfx.play(this, Sfx.WIN);
            overlay.show(String.format(Locale.US, "Found %,d coupons in %s.", s.reward,
                    s.label));
        }
        if (s.chip != null) foundChip(s.chip);
    }

    /** Opens the game for a spot, or says what it takes to unlock it. */
    private void play(CasinoWorld.Spot s) {
        boolean open;
        if (s.unlock == null) open = true;
        else if ("parlor".equals(s.unlock)) open = ParlorActivity.owned(this);
        else open = Tree.owned(this, s.unlock);
        if (!open) {
            String where = "parlor".equals(s.unlock)
                    ? "Unlock the Slot Parlor in My tools (" + ParlorActivity.COST + " KP)."
                    : "Unlock " + s.label + " on the skill tree first.";
            overlay.show(where);
            return;
        }
        Intent i;
        switch (s.key) {
            case "penny":
                i = new Intent(this, PennyActivity.class).putExtra("machine", s.extra);
                break;
            case "machine":
                i = new Intent(this, MachineActivity.class).putExtra("machine", s.extra);
                break;
            case "vip":
                i = new Intent(this, MachineActivity.class).putExtra("machine", s.extra)
                        .putExtra("vip", true);
                break;
            case "cashier":
                i = new Intent(this, WalletActivity.class);
                break;
            case "garage":
                garage();
                return;
            case "burger":
            case "snack": {
                int cost = s.extra;
                if (Wallet.coupons(this) < cost) {
                    overlay.show("You need " + cost + " FC for that.");
                    return;
                }
                Wallet.addCoupons(this, -cost);
                synchronized (world) {
                    world.health = Math.min(100, world.health + ("burger".equals(s.key) ? 100 : 35));
                }
                Sfx.play(this, Sfx.CHIPS);
                overlay.show("burger".equals(s.key)
                        ? "Double cheeseburger. Health topped up."
                        : "Gas station hot dog. Questionable, but you feel better.");
                return;
            }
            case "arcade":
                i = new Intent(this, BlocksActivity.class).putExtra("arcade", true);
                break;
            case "themeslot":
                i = new Intent(this, ThemeSlotActivity.class).putExtra("theme", s.extra);
                break;
            case "classics":
                i = new Intent(this, ClassicSlotActivity.class).putExtra("machine", s.extra);
                break;
            case "pool":
                i = new Intent(this, PoolActivity.class)
                        .putExtra("venue", s.extra == 1 ? "casino" : "bar");
                break;
            default:
                Class<?> c = Tree.screen(s.key);
                if (c == null) return;
                i = new Intent(this, c);
                break;
        }
        synchronized (world) {
            world.player.x = s.x + (float) Math.sin(s.yaw + Math.PI) * 0.3f;
            world.player.z = s.z - (float) Math.cos(s.yaw + Math.PI) * 0.3f;
        }
        stickX = stickY = 0;
        startActivity(i);
    }

    /** A list of every game, nearest first: pick one and you are walked there and seated. */
    private void games() {
        final List<CasinoWorld.Spot> list = new ArrayList<>();
        final float px, pz;
        synchronized (world) {
            px = world.player.x;
            pz = world.player.z;
            if (world.traffic.driving != null) {
                overlay.show("Get out of the car first.");
                return;
            }
            for (CasinoWorld.Spot s : world.spots) {
                if (s.type == CasinoWorld.GAME && world.available(s)) list.add(s);
            }
        }
        java.util.Collections.sort(list, new java.util.Comparator<CasinoWorld.Spot>() {
            @Override
            public int compare(CasinoWorld.Spot a, CasinoWorld.Spot b) {
                return Double.compare(Math.hypot(a.x - px, a.z - pz),
                        Math.hypot(b.x - px, b.z - pz));
            }
        });
        if (list.isEmpty()) {
            overlay.show("Nothing is open right now.");
            return;
        }
        String[] names = new String[list.size()];
        for (int i = 0; i < names.length; i++) {
            CasinoWorld.Spot s = list.get(i);
            names[i] = String.format(Locale.US, "%s  \u2022  %.0f m", s.label,
                    Math.hypot(s.x - px, s.z - pz));
        }
        new AlertDialog.Builder(this).setTitle("Walk me to...")
                .setItems(names, new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dlg, int which) {
                        CasinoWorld.Spot s = list.get(which);
                        stickX = stickY = 0;
                        synchronized (world) {
                            world.walkTo(s);
                        }
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void info(String title, String text) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(text)
                .setPositiveButton("OK", null).show();
    }

    private boolean owns(String id) {
        return world.flags.contains("own:" + id);
    }

    private boolean pay(int price) {
        if (Wallet.coupons(this) < price) {
            overlay.show(String.format(Locale.US, "Not enough coupons. You need %,d.", price));
            return false;
        }
        Wallet.addCoupons(this, -price);
        Sfx.play(this, Sfx.CHIPS);
        return true;
    }

    /** Lucky Pawn: lockpicks, the pistol, and gear. */
    private void shop() {
        final boolean gun = world.flags.contains("item:pistol");
        final List<String> items = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        items.add("5 lockpicks — 25  (you have " + picks() + ")");
        acts.add(new Runnable() {
            @Override
            public void run() {
                if (!pay(25)) return;
                Prefs.putInt(CasinoActivity.this, PICKS, picks() + 5);
                overlay.show("Five lockpicks. Don't tell me what for.");
            }
        });
        items.add("25 lockpicks — 100");
        acts.add(new Runnable() {
            @Override
            public void run() {
                if (!pay(100)) return;
                Prefs.putInt(CasinoActivity.this, PICKS, picks() + 25);
                overlay.show("Twenty-five. Busy night ahead, huh.");
            }
        });
        final int goods = CasinoLoot.count(stolen());
        items.add(goods == 0 ? "Sell stolen goods  (you have none)"
                : String.format(Locale.US, "Sell stolen goods  (%d things, %,d coupons)", goods,
                CasinoLoot.value(stolen())));
        acts.add(new Runnable() {
            @Override
            public void run() {
                fence();
            }
        });
        if (false) {
            items.add("A quiet pistol — 750");
            acts.add(new Runnable() {
                @Override
                public void run() {
                    if (!pay(750)) return;
                    synchronized (world) {
                        world.flags.add("item:pistol");
                        world.hasPistol = true;
                    }
                    saveFlags();
                    overlay.show("A quiet pistol. Aim with the camera, then Shoot.");
                }
            });
        }
        addStoreItems(CasinoShop.PAWN, items, acts);
        new AlertDialog.Builder(this).setTitle(String.format(Locale.US,
                        "Lucky Pawn  •  %,d coupons", Wallet.coupons(this)))
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        acts.get(which).run();
                    }
                }).setNegativeButton("Leave", null).show();
    }

    /** The Bullseye Range counter: guns, the silencer, and what you're carrying. */
    private void gunShop() {
        final List<String> items = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        for (final CasinoWeapons.Gun g : CasinoWeapons.ALL) {
            boolean own = owns(g.id);
            String tag = g.concealable ? "hidden carry" : "open carry";
            items.add(g.name + " (" + tag + ") — " + (own ? (g == world.weapon ? "in hand"
                    : "owned: equip") : String.format(Locale.US, "%,d", g.price)));
            acts.add(new Runnable() {
                @Override
                public void run() {
                    if (owns(g.id)) {
                        equip(g);
                        return;
                    }
                    confirmBuy(g.name, g.price, new Runnable() {
                        @Override
                        public void run() {
                            synchronized (world) {
                                world.flags.add("own:" + g.id);
                                if (g == CasinoWeapons.PISTOL) {
                                    world.flags.add("item:pistol");
                                    world.hasPistol = true;
                                }
                            }
                            saveFlags();
                            equip(g);
                        }
                    });
                }
            });
        }
        if (!owns(CasinoWeapons.SILENCER)) {
            items.add(String.format(Locale.US, "Silencer for the pistol — %,d",
                    CasinoWeapons.SILENCER_PRICE));
            acts.add(new Runnable() {
                @Override
                public void run() {
                    confirmBuy("Silencer", CasinoWeapons.SILENCER_PRICE, new Runnable() {
                        @Override
                        public void run() {
                            synchronized (world) {
                                world.flags.add("own:" + CasinoWeapons.SILENCER);
                                world.silencer = true;
                            }
                            saveFlags();
                            overlay.show("Silencer on. Pistol shots barely make a sound now.");
                        }
                    });
                }
            });
        }
        int best = Prefs.getInt(this, "rangeBest", 0);
        new AlertDialog.Builder(this).setTitle(String.format(Locale.US,
                        "Bullseye Range  •  %,d coupons  •  best %d", Wallet.coupons(this), best))
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        acts.get(which).run();
                    }
                }).setNegativeButton("Leave", null).show();
    }

    private void confirmBuy(String name, final int price, final Runnable then) {
        new AlertDialog.Builder(this).setTitle(name)
                .setMessage(String.format(Locale.US, "Buy for %,d coupons? You have %,d.",
                        price, Wallet.coupons(this)))
                .setPositiveButton("Buy", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        if (pay(price)) then.run();
                    }
                }).setNegativeButton("No", null).show();
    }

    private void equip(CasinoWeapons.Gun g) {
        synchronized (world) {
            world.equip(g);
        }
        Prefs.putString(this, WEAPON, g == null ? "" : g.id);
        overlay.show(g == null ? "Fists." : "In hand: " + g.name
                + (g.concealable ? " (hidden until you aim)" : " (people can see it)"));
    }

    /** Fists, then each gun you own, in order. */
    private void nextWeapon() {
        CasinoWeapons.Gun cur = world.weapon;
        List<CasinoWeapons.Gun> mine = new ArrayList<>();
        mine.add(null);
        for (CasinoWeapons.Gun g : CasinoWeapons.ALL) {
            if (owns(g.id)) mine.add(g);
        }
        if (mine.size() == 1) {
            overlay.show("No weapons yet. The Bullseye Range across the street sells them.");
            return;
        }
        int i = mine.indexOf(cur);
        equip(mine.get((i + 1) % mine.size()));
    }

    private void rangeFinished() {
        int score, hits, heads;
        synchronized (world) {
            if (!world.rangeDone) return;
            world.rangeDone = false;
            world.aiming = false;
            score = world.rangeScore;
            hits = world.rangeHits;
            heads = world.rangeHeads;
        }
        int best = Prefs.getInt(this, "rangeBest", 0);
        int pay = score / 4;
        if (pay > 0) Wallet.addCoupons(this, pay);
        if (score > best) Prefs.putInt(this, "rangeBest", score);
        Sfx.play(this, score > best ? Sfx.BIG_WIN : Sfx.WIN);
        info(score > best ? "New best!" : "Round over", String.format(Locale.US,
                "Score: %d\nTargets hit: %d (%d headshots)\nBest: %d\n\nPrize: %,d coupons",
                score, hits, heads, Math.max(best, score), pay));
    }

    /** Threads or Gold Rush. */
    private void store(String id) {
        List<String> items = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        addStoreItems(id, items, acts);
        String title = CasinoShop.TAILOR.equals(id) ? "Threads" : "Gold Rush Jewelers";
        new AlertDialog.Builder(this).setTitle(String.format(Locale.US, "%s  •  %,d coupons",
                        title, Wallet.coupons(this)))
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        acts.get(which).run();
                    }
                }).setNegativeButton("Leave", null).show();
    }

    private void addStoreItems(String store, List<String> items, List<Runnable> acts) {
        for (final CasinoShop.Item it : CasinoShop.ALL) {
            if (!it.store.equals(store)) continue;
            boolean own = owns(it.id);
            // Gear (lockpicks and the like) is owned, not worn: it has no place in worn[].
            boolean wearing = it.slot < world.worn.length && it.id.equals(world.worn[it.slot]);
            String state = !own ? String.format(Locale.US, "%,d", it.price)
                    : (it.slot == CasinoShop.GEAR ? "owned" : (wearing ? "wearing" : "owned: wear"));
            items.add(it.name + " — " + state);
            acts.add(new Runnable() {
                @Override
                public void run() {
                    buyOrWear(it);
                }
            });
        }
    }

    private void buyOrWear(final CasinoShop.Item it) {
        if (owns(it.id)) {
            if (it.slot != CasinoShop.GEAR) wear(it, !it.id.equals(world.worn[it.slot]));
            return;
        }
        new AlertDialog.Builder(this).setTitle(it.name)
                .setMessage(String.format(Locale.US, "Buy for %,d coupons? You have %,d.",
                        it.price, Wallet.coupons(this)))
                .setPositiveButton("Buy", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        if (!pay(it.price)) return;
                        synchronized (world) {
                            world.flags.add("own:" + it.id);
                        }
                        saveFlags();
                        if (it.slot != CasinoShop.GEAR) wear(it, true);
                        else overlay.show("Bought: " + it.name + ".");
                    }
                }).setNegativeButton("No", null).show();
    }

    private void wear(CasinoShop.Item it, boolean on) {
        synchronized (world) {
            world.worn[it.slot] = on ? it.id : null;
            // A jacket and a suit share the slot; nothing else conflicts.
            world.restyle();
        }
        Prefs.putString(this, STYLE, CasinoShop.saveWorn(world.worn));
        overlay.show(on ? "Wearing: " + it.name + "." : "Took off: " + it.name + ".");
    }

    /** Everything you're carrying and own. */
    /** One line of the inventory: a name, a detail on the right, and what tapping does. */
    private void invRow(android.widget.LinearLayout box, final AlertDialog[] dlg, String name,
                        String detail, int color, final Runnable act) {
        float d = getResources().getDisplayMetrics().density;
        android.widget.LinearLayout row = new android.widget.LinearLayout(this);
        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        row.setPadding((int) (14 * d), (int) (11 * d), (int) (14 * d), (int) (11 * d));
        android.graphics.drawable.GradientDrawable bg = new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xFF1E1E26);
        bg.setCornerRadius(10 * d);
        row.setBackground(bg);
        android.widget.TextView a = new android.widget.TextView(this);
        a.setText(name);
        a.setTextColor(color);
        a.setTextSize(15);
        row.addView(a, new android.widget.LinearLayout.LayoutParams(0,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        android.widget.TextView b = new android.widget.TextView(this);
        b.setText(detail);
        b.setTextColor(act != null ? 0xFFE6B869 : 0xFF9A9AA6);
        b.setTextSize(13);
        row.addView(b);
        if (act != null) {
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (dlg[0] != null) dlg[0].dismiss();
                    act.run();
                }
            });
        }
        android.widget.LinearLayout.LayoutParams lp = new android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = (int) (6 * d);
        box.addView(row, lp);
    }

    private void invHead(android.widget.LinearLayout box, String text) {
        float d = getResources().getDisplayMetrics().density;
        android.widget.TextView t = new android.widget.TextView(this);
        t.setText(text.toUpperCase(Locale.US));
        t.setTextColor(0xFFE6B869);
        t.setTextSize(12);
        t.setLetterSpacing(0.08f);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setPadding((int) (4 * d), (int) (16 * d), 0, (int) (2 * d));
        box.addView(t);
    }

    /** The inventory: money, tools, weapons, what you're wearing, and what you've stolen. */
    private void bag() {
        float d = getResources().getDisplayMetrics().density;
        final AlertDialog[] dlg = new AlertDialog[1];
        android.widget.LinearLayout box = new android.widget.LinearLayout(this);
        box.setOrientation(android.widget.LinearLayout.VERTICAL);
        box.setPadding((int) (16 * d), (int) (4 * d), (int) (16 * d), (int) (16 * d));
        box.setBackgroundColor(0xFF121218);
        int white = 0xFFF0F0F4;

        invHead(box, "Money");
        invRow(box, dlg, "Fun Coupons", String.format(Locale.US, "%,d", Wallet.coupons(this)),
                white, null);

        invHead(box, "Tools");
        invRow(box, dlg, "Lockpicks", picks() + (owns("propicks") ? "  •  pro set, never snap"
                : ""), white, null);
        if (owns("duffel")) invRow(box, dlg, "Big duffel bag", "carries 30", white, null);
        if (world.flags.contains("key:hlkey")) {
            invRow(box, dlg, "High Limit key card", "opens the High Limit room", white, null);
        }
        if (world.flags.contains("key:motelkey")) {
            invRow(box, dlg, "Starlite master key", "opens rooms 3 to 6", white, null);
        }
        invRow(box, dlg, world.sneaking ? "Sneaking" : "Walking normally",
                world.sneaking ? "tap to stand up" : "tap to sneak", white, new Runnable() {
                    @Override
                    public void run() {
                        toggleSneak();
                    }
                });

        boolean anyGun = false;
        for (final CasinoWeapons.Gun g : CasinoWeapons.ALL) {
            if (!owns(g.id)) continue;
            if (!anyGun) invHead(box, "Weapons");
            anyGun = true;
            invRow(box, dlg, g.name + (g == CasinoWeapons.PISTOL && world.silencer
                            ? " + silencer" : ""), g == world.weapon ? "in hand" : "tap to hold",
                    g == world.weapon ? 0xFF6CFF8A : white, new Runnable() {
                        @Override
                        public void run() {
                            equip(g);
                        }
                    });
        }

        invHead(box, "Wearing");
        invRow(box, dlg, CasinoWorld.OUTFIT_NAMES[world.player.outfit],
                world.player.outfit == CasinoWorld.CIVILIAN ? "your own clothes"
                        : "tap to change back",
                white, world.player.outfit == CasinoWorld.CIVILIAN ? null : new Runnable() {
                    @Override
                    public void run() {
                        synchronized (world) {
                            world.ownClothes();
                        }
                        overlay.show("Back in your own clothes.");
                    }
                });
        invRow(box, dlg, "Wardrobe and bling", "open", white, new Runnable() {
            @Override
            public void run() {
                wardrobe();
            }
        });

        java.util.LinkedHashMap<String, Integer> bag = stolen();
        invHead(box, String.format(Locale.US, "Stolen goods  •  %d of %d",
                CasinoLoot.count(bag), bagSlots()));
        if (bag.isEmpty()) {
            invRow(box, dlg, "Nothing yet", "try the Starlite Motel", 0xFF9A9AA6, null);
        }
        for (java.util.Map.Entry<String, Integer> e : bag.entrySet()) {
            CasinoLoot.Item it = CasinoLoot.find(e.getKey());
            invRow(box, dlg, it.name + (e.getValue() > 1 ? "  ×" + e.getValue() : ""),
                    String.format(Locale.US, "%,d", it.value * e.getValue()), white, null);
        }
        if (!bag.isEmpty()) {
            invRow(box, dlg, "Worth at Lucky Pawn", String.format(Locale.US, "%,d coupons",
                    CasinoLoot.value(bag)), 0xFFE6B869, null);
        }

        invHead(box, "Collection");
        invRow(box, dlg, "Lucky chips", String.format(Locale.US, "%d of %d", chipsFound(),
                CasinoPlaces.CHIPS.length), white, new Runnable() {
            @Override
            public void run() {
                chipList();
            }
        });

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(box);
        dlg[0] = new AlertDialog.Builder(this).setTitle("Inventory").setView(scroll)
                .setNegativeButton("Close", null).show();
    }

    private void toggleSneak() {
        boolean on;
        synchronized (world) {
            if (world.traffic.driving != null) {
                overlay.show("Not from inside a car.");
                return;
            }
            world.sneaking = !world.sneaking;
            on = world.sneaking;
        }
        overlay.show(on ? "Sneaking: slow and quiet. People have to be closer to notice you."
                : "Standing up.");
    }

    private void wardrobe() {
        final List<CasinoShop.Item> mine = new ArrayList<>();
        List<String> names = new ArrayList<>();
        for (CasinoShop.Item it : CasinoShop.ALL) {
            if (!owns(it.id) || it.slot == CasinoShop.GEAR) continue;
            mine.add(it);
            boolean on = it.slot < world.worn.length && it.id.equals(world.worn[it.slot]);
            names.add((on ? "✓ " : "    ") + it.name + "  (" + CasinoShop.SLOT_NAMES[it.slot]
                    + ")");
        }
        if (mine.isEmpty()) {
            info("Wardrobe", "Nothing yet. Threads (clothes) and Gold Rush (bling) are across "
                    + "the street from the casino.");
            return;
        }
        new AlertDialog.Builder(this).setTitle("Wardrobe: tap to wear or take off")
                .setItems(names.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        CasinoShop.Item it = mine.get(which);
                        wear(it, !it.id.equals(world.worn[it.slot]));
                        wardrobe();
                    }
                }).setNegativeButton("Done", null).show();
    }

    /** The contracts screen: the active job, or the list to pick from. */
    private void jobs() {
        final CasinoMissions.Contract c = world.contract;
        if (c == null) {
            contracts();
            return;
        }
        String where = "";
        int meters = 0;
        synchronized (world) {
            if (world.targetP != null) {
                where = CasinoPlaces.placeName(world.targetP.x, world.targetP.z);
                meters = Math.round(CasinoWorld.dist(world.targetP, world.player));
            }
        }
        new AlertDialog.Builder(this).setTitle(c.title + ": " + c.name)
                .setMessage(String.format(Locale.US, "Last seen: %s, %d m away.\n\n%s\n\n%s"
                                + "\n\nFee: %,d coupons. Clean job: %,d.", where, meters,
                        c.brief, c.tips, CasinoMissions.payout(c, timesDone(c), false, false, 0),
                        CasinoMissions.payout(c, timesDone(c), true, false, 0)))
                .setPositiveButton("OK", null)
                .setNegativeButton("Abort job", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        synchronized (world) {
                            world.abortContract();
                        }
                        overlay.show("Contract dropped.");
                    }
                }).show();
    }

    // ================================================================== the phone

    private void phone() {
        List<String> items = new ArrayList<>();
        final List<Runnable> acts = new ArrayList<>();
        if (world.contract != null) {
            items.add("Abort contract: " + world.contract.name);
            acts.add(new Runnable() {
                @Override
                public void run() {
                    synchronized (world) {
                        world.abortContract();
                    }
                    overlay.show("Contract dropped.");
                }
            });
        } else {
            items.add("Contracts");
            acts.add(new Runnable() {
                @Override
                public void run() {
                    contracts();
                }
            });
        }
        items.add(String.format(Locale.US, "Lucky chips (%d of %d)", chipsFound(),
                CasinoPlaces.CHIPS.length));
        acts.add(new Runnable() {
            @Override
            public void run() {
                chipList();
            }
        });
        items.add("Notes you've found");
        acts.add(new Runnable() {
            @Override
            public void run() {
                notesList();
            }
        });
        if (world.player.outfit != CasinoWorld.CIVILIAN) {
            items.add("Change back into your own clothes");
            acts.add(new Runnable() {
                @Override
                public void run() {
                    synchronized (world) {
                        world.ownClothes();
                    }
                }
            });
        }
        items.add("How it works");
        acts.add(new Runnable() {
            @Override
            public void run() {
                info("How it works", HOW);
            }
        });
        new AlertDialog.Builder(this).setTitle(String.format(Locale.US,
                        "Burner phone  •  %d lockpicks", picks()))
                .setItems(items.toArray(new String[0]), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        acts.get(which).run();
                    }
                }).show();
    }

    private static final String HOW = "Contracts pay Fun Coupons. Pick one on the phone and "
            + "the target shows up with a red marker. Learn their walk.\n\n"
            + "TAKEDOWN: sneak up behind someone who isn't on alert. Targets go down for "
            + "good; anyone else is just out cold.\n\n"
            + "BODIES: drag them out of sight and hide them in a closet, dumpster, freezer or "
            + "trunk. If someone finds one, security comes.\n\n"
            + "DISGUISES: take a uniform off someone you knocked out. Staff and cooks can "
            + "walk staff areas; security can go almost anywhere. The eye at the top fills "
            + "when people notice you somewhere you shouldn't be.\n\n"
            + "PAY: clean jobs (never spotted, no bodies found, nobody else killed) pay 50% "
            + "extra. Accidents pay 25% extra. Every bystander killed cuts the fee. Repeat "
            + "jobs pay less.\n\n"
            + "LOCKS: press on a pin and slide up. The stiff one is binding: lift it till it "
            + "clicks, then let go. Push too far and it jams; let off the pressure and try "
            + "again. Picks can snap. The pawn shop sells more.";

    private int timesDone(CasinoMissions.Contract c) {
        return Prefs.getInt(this, "hitDone_" + c.id, 0);
    }

    private void contracts() {
        final CasinoMissions.Contract[] all = CasinoMissions.ALL;
        String[] items = new String[all.length];
        for (int i = 0; i < all.length; i++) {
            int fee = CasinoMissions.payout(all[i], timesDone(all[i]), false, false, 0);
            String best = Prefs.getString(this, "hitBest_" + all[i].id);
            items[i] = String.format(Locale.US, "%s%s — %s\n%,d coupons%s",
                    timesDone(all[i]) > 0 ? "✓ " : "", all[i].title, all[i].name, fee,
                    timesDone(all[i]) > 0 ? "  •  done " + timesDone(all[i]) + "x, best: "
                            + (best == null ? "?" : best) : "");
        }
        String standing;
        synchronized (world) {
            standing = world.life.standing();
        }
        new AlertDialog.Builder(this).setTitle("Contracts  •  Standing: " + standing)
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        brief(all[which]);
                    }
                }).show();
    }

    private void brief(final CasinoMissions.Contract c) {
        int fee = CasinoMissions.payout(c, timesDone(c), false, false, 0);
        new AlertDialog.Builder(this).setTitle(c.title + ": " + c.name)
                .setMessage(c.brief + "\n\n" + c.tips + String.format(Locale.US,
                        "\n\nFee: %,d coupons. Clean job: %,d.", fee,
                        CasinoMissions.payout(c, timesDone(c), true, false, 0)))
                .setPositiveButton("Take the job", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        synchronized (world) {
                            world.startContract(c);
                        }
                        overlay.show("Target: " + c.name + ". Find the red marker.");
                    }
                }).setNegativeButton("Not now", null).show();
    }

    private void chipList() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < CasinoPlaces.CHIPS.length; i++) {
            boolean got = world.flags.contains("chip:" + CasinoPlaces.CHIPS[i]);
            sb.append(got ? "✓  " + CasinoPlaces.CHIP_NAMES[i]
                    : "?  " + CasinoPlaces.CHIP_HINTS[i]).append('\n');
        }
        sb.append("\nFind all twelve for a 2,500 coupon payout.");
        info(String.format(Locale.US, "Lucky chips: %d of %d", chipsFound(),
                CasinoPlaces.CHIPS.length), sb.toString());
    }

    private void notesList() {
        final List<String> ids = new ArrayList<>();
        for (String n : CasinoPlaces.NOTES) {
            if (world.flags.contains("note:" + n)) ids.add(n);
        }
        if (ids.isEmpty()) {
            info("Notes", "Nothing yet. Read things lying around: desks, walls, tables.");
            return;
        }
        String[] titles = new String[ids.size()];
        for (int i = 0; i < ids.size(); i++) titles[i] = CasinoPlaces.noteTitle(ids.get(i));
        new AlertDialog.Builder(this).setTitle("Notes")
                .setItems(titles, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        info(CasinoPlaces.noteTitle(ids.get(which)),
                                CasinoPlaces.noteText(ids.get(which)));
                    }
                }).show();
    }

    /** Pays out a finished contract and shows how it went. */
    private void contractFinished() {
        CasinoMissions.Contract c;
        boolean silent, accident, spotted;
        int bystanders;
        synchronized (world) {
            c = world.contract;
            if (c == null || !world.contractDone) return;
            silent = world.silentAssassin();
            accident = CasinoMissions.accident(world.killedHow);
            spotted = world.spotted;
            bystanders = world.civKills;
            world.contract = null;
            world.contractDone = false;
        }
        int done = timesDone(c);
        int pay = CasinoMissions.payout(c, done, silent, accident, bystanders);
        Prefs.putInt(this, "hitDone_" + c.id, done + 1);
        Wallet.addCoupons(this, pay);
        Sfx.play(this, Sfx.JACKPOT);
        String rating = CasinoMissions.rating(silent, spotted, bystanders);
        String[] order = {"Bloodbath", "Messy", "Loud", "Professional", "Silent Assassin"};
        String best = Prefs.getString(this, "hitBest_" + c.id);
        int bi = -1, ri = 0;
        for (int k = 0; k < order.length; k++) {
            if (order[k].equals(best)) bi = k;
            if (order[k].equals(rating)) ri = k;
        }
        if (ri > bi) Prefs.putString(this, "hitBest_" + c.id, rating);
        StringBuilder sb = new StringBuilder();
        sb.append(c.name).append(" is done.\n\nRating: ").append(rating).append('\n');
        if (accident) sb.append("Made it look like an accident: +25%\n");
        if (silent) sb.append("Never seen, nothing found: +50%\n");
        if (bystanders > 0) sb.append(bystanders).append(" bystander")
                .append(bystanders == 1 ? "" : "s").append(" killed: -")
                .append(20 * bystanders).append("%\n");
        sb.append(String.format(Locale.US, "\nPaid: %,d coupons", pay));
        info("Contract complete", sb.toString());
    }

    // ================================================================== the map

    /** Map pixels per metre. */
    static final int MAP_PX = 4;
    private Bitmap mapBmp;

    /** Draws the town from above once: ground, rooms, walls. */
    private Bitmap mapBitmap() {
        if (mapBmp != null) return mapBmp;
        int w = (int) ((CasinoWorld.WX1 - CasinoWorld.WX0) * MAP_PX);
        int h = (int) ((CasinoWorld.WZ1 - CasinoWorld.WZ0) * MAP_PX);
        Bitmap b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint();
        c.drawColor(0xFF0B0D12);
        for (float[] g : CasinoCity.GROUND) {
            p.setColor(g[4] == CasinoCity.ASPHALT ? 0xFF26262C : 0xFF3A3834);
            c.drawRect(mx(g[0]), mz(g[1]), mx(g[2]), mz(g[3]), p);
        }
        float[][] ground = {{-48, 14, 48, 18, 0xFF46433F}, {-48, 26, 48, 30, 0xFF46433F},
                {-48, 18, 48, 26, 0xFF26262C}, {-48, -14, -18, 14, 0xFF1E2028},
                {18, -28, 26, 14, 0xFF2A2624}, {34, 30, 48, 42, 0xFF24221E}};
        for (float[] g : ground) {
            p.setColor((int) g[4]);
            c.drawRect(mx(g[0]), mz(g[1]), mx(g[2]), mz(g[3]), p);
        }
        p.setColor(0xFFB89A30);
        for (float x = -47; x < 48; x += 3.2f) c.drawRect(mx(x), mz(21.9f), mx(x + 1.6f), mz(22.1f), p);
        for (int i = 0; i < world.regions.size(); i++) {
            float[] r = world.regions.get(i);
            p.setColor(i == 0 ? 0xFF4A1E26 : 0xFF3A2C24);
            c.drawRect(mx(r[0]), mz(r[1]), mx(r[2]), mz(r[3]), p);
        }
        for (float[] wl : world.walls) {
            if (wl.length > 5) continue;
            p.setColor(wl[4] >= 1.7f ? 0xFFC8B48A : 0xFF6A5E50);
            c.drawRect(mx(wl[0]), mz(wl[1]), Math.max(mx(wl[2]), mx(wl[0]) + 1),
                    Math.max(mz(wl[3]), mz(wl[1]) + 1), p);
        }
        mapBmp = b;
        return b;
    }

    private static float mx(float x) {
        return (x - CasinoWorld.WX0) * MAP_PX;
    }

    private static float mz(float z) {
        return (z - CasinoWorld.WZ0) * MAP_PX;
    }

    private void openMap() {
        if (mapView != null) return;
        mapView = new MapView(this);
        root.addView(mapView);
    }

    private void closeMap() {
        if (mapView == null) return;
        root.removeView(mapView);
        mapView = null;
    }

    /** The whole town with place names, you, your target, security and locked doors. */
    private final class MapView extends View {
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;

        MapView(Context c) {
            super(c);
            d = getResources().getDisplayMetrics().density;
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            c.drawColor(0xF2050608);
            Bitmap map = mapBitmap();
            float top = 44 * d;
            float sc = Math.min((w - 24 * d) / map.getWidth(), (h - top - 12 * d) / map.getHeight());
            float ox = (w - map.getWidth() * sc) / 2, oy = top;
            c.save();
            c.translate(ox, oy);
            c.scale(sc, sc);
            c.drawBitmap(map, 0, 0, new Paint(Paint.FILTER_BITMAP_FLAG));
            c.restore();
            float k = sc * MAP_PX;
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(16 * d);
            p.setColor(0xFFE6B869);
            c.drawText("Map  •  tap anywhere to close", w / 2f, 28 * d, p);
            p.setTextSize(10 * d);
            // Place names, nudged apart so none sit on top of each other.
            java.util.List<RectF> placed = new java.util.ArrayList<>();
            float lh = 12 * d;
            float[] tries = {0, -1, 1, -2, 2, -3, 3};
            for (Object[] pl : CasinoPlaces.PLACES) {
                float x = ((Float) pl[1] + (Float) pl[3]) / 2, z = ((Float) pl[2] + (Float) pl[4]) / 2;
                if (pl[0].equals("The Strip")) z = 22;
                String name = (String) pl[0];
                float boxW = ((Float) pl[3] - (Float) pl[1]) * k;
                String[] lines = {name};
                int sp = name.indexOf(' ');
                if (sp > 0 && p.measureText(name) > Math.max(boxW * 1.2f, 40 * d)) {
                    lines = new String[]{name.substring(0, sp), name.substring(sp + 1)};
                }
                float tw = 0;
                for (String l : lines) tw = Math.max(tw, p.measureText(l));
                float sx = ox + (x - CasinoWorld.WX0) * k, sy = oy + (z - CasinoWorld.WZ0) * k;
                float bh = lines.length * lh;
                RectF r = null;
                for (float t : tries) {
                    RectF cand = new RectF(sx - tw / 2 - 3 * d, sy - bh / 2 + t * lh - 2 * d,
                            sx + tw / 2 + 3 * d, sy + bh / 2 + t * lh + 2 * d);
                    boolean hit = false;
                    for (RectF o : placed) {
                        if (RectF.intersects(o, cand)) {
                            hit = true;
                            break;
                        }
                    }
                    if (!hit) {
                        r = cand;
                        break;
                    }
                }
                if (r == null) continue;
                placed.add(r);
                p.setColor(0x99000000);
                c.drawRoundRect(r, 4 * d, 4 * d, p);
                p.setColor(0xEEFFFFFF);
                for (int i = 0; i < lines.length; i++) {
                    c.drawText(lines[i], r.centerX(), r.top + 2 * d + (i + 1) * lh - 3 * d, p);
                }
            }
            p.setColor(0x99E6B869);
            for (int i = 0; i < CasinoCity.ST_Z.length; i++) {
                c.drawText(CasinoCity.ST_NAMES[i], ox + (70 - CasinoWorld.WX0) * k,
                        oy + (CasinoCity.ST_Z[i] + 1.2f - CasinoWorld.WZ0) * k, p);
            }
            for (int i = 0; i < CasinoCity.AVE_X.length; i++) {
                c.save();
                float ax = ox + (CasinoCity.AVE_X[i] - CasinoWorld.WX0) * k;
                float az = oy + (-50 - CasinoWorld.WZ0) * k;
                c.rotate(-90, ax, az);
                c.drawText(CasinoCity.AVE_NAMES[i], ax, az + 4 * d, p);
                c.restore();
            }
            synchronized (world) {
                for (CasinoTraffic.Car pc : world.traffic.cars) {
                    if (pc.role != CasinoTraffic.COP || pc.wrecked) continue;
                    p.setColor(0xFF3A6AFF);
                    float x = ox + (pc.x - CasinoWorld.WX0) * k, y = oy + (pc.z - CasinoWorld.WZ0) * k;
                    c.drawRect(x - 4 * d, y - 4 * d, x + 4 * d, y + 4 * d, p);
                }
                for (CasinoWorld.Door dr : world.doors) {
                    if (dr.unlocked || world.canOpen(dr)) continue;
                    p.setColor(0xFFFF9A30);
                    float x = ox + (dr.x - CasinoWorld.WX0) * k, y = oy + (dr.z - CasinoWorld.WZ0) * k;
                    c.drawRect(x - 3 * d, y - 3 * d, x + 3 * d, y + 3 * d, p);
                    if (dr.key == null) c.drawText(dr.pins + "", x, y - 5 * d, p);
                }
                for (CasinoWorld.Spot sp : world.spots) {
                    if (sp.type != CasinoWorld.SHOP) continue;
                    p.setColor(0xFFFFD24A);
                    c.drawCircle(ox + (sp.x - CasinoWorld.WX0) * k, oy + (sp.z - CasinoWorld.WZ0) * k,
                            4 * d, p);
                }
                for (CasinoWorld.Person g : world.guards) {
                    if (!g.active || g.ko || g.dead) continue;
                    p.setColor(world.alarm ? 0xFFFF3030 : 0xFF5AA8FF);
                    c.drawCircle(ox + (g.x - CasinoWorld.WX0) * k, oy + (g.z - CasinoWorld.WZ0) * k,
                            4 * d, p);
                }
                CasinoWorld.Person t = world.targetP;
                if (t != null && t.active && !t.dead) {
                    p.setColor(0xFFFF2A2A);
                    float x = ox + (t.x - CasinoWorld.WX0) * k, y = oy + (t.z - CasinoWorld.WZ0) * k;
                    c.drawCircle(x, y, 6 * d, p);
                    p.setTextSize(12 * d);
                    c.drawText(t.name, x, y - 9 * d, p);
                    p.setTextSize(10 * d);
                }
                if (world.life.goalOn) {
                    p.setColor(0xFFFFC83A);
                    c.drawCircle(ox + (world.life.goalX - CasinoWorld.WX0) * k,
                            oy + (world.life.goalZ - CasinoWorld.WZ0) * k, 6 * d, p);
                }
                CasinoWorld.Person me = world.player;
                float x = ox + (me.x - CasinoWorld.WX0) * k, y = oy + (me.z - CasinoWorld.WZ0) * k;
                Path a = new Path();
                float ax = (float) Math.sin(me.yaw), az = (float) -Math.cos(me.yaw);
                a.moveTo(x + ax * 9 * d, y + az * 9 * d);
                a.lineTo(x - az * 6 * d - ax * 6 * d, y + ax * 6 * d - az * 6 * d);
                a.lineTo(x + az * 6 * d - ax * 6 * d, y - ax * 6 * d - az * 6 * d);
                a.close();
                p.setColor(0xFFFFFFFF);
                c.drawPath(a, p);
            }
            // Legend.
            p.setTextAlign(Paint.Align.LEFT);
            p.setTextSize(11 * d);
            float lx = 14 * d, ly = h - 14 * d;
            Object[][] legend = {{0xFFFFFFFF, "You"}, {0xFFFF2A2A, "Target"},
                    {0xFF5AA8FF, "Security"}, {0xFF3A6AFF, "Police"}, {0xFFFFD24A, "Store"},
                    {0xFFFF9A30, "Locked (pins)"}};
            for (Object[] l : legend) {
                p.setColor((Integer) l[0]);
                c.drawCircle(lx + 4 * d, ly - 4 * d, 4 * d, p);
                c.drawText((String) l[1], lx + 12 * d, ly, p);
                lx += p.measureText((String) l[1]) + 30 * d;
            }
            postInvalidateDelayed(250);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) closeMap();
            return true;
        }
    }

    // ================================================================== lock picking

    private void startPick(String label, int pins, final Runnable done) {
        if (picks() <= 0) {
            overlay.show("No lockpicks left. The pawn shop across the street sells them.");
            return;
        }
        if (lockView != null) return;
        stickX = stickY = 0;
        synchronized (world) {
            world.picking = true;
        }
        lockView = new LockView(this, label, new LockPick(pins, rnd), done);
        root.addView(lockView);
    }

    private void closeLock() {
        if (lockView == null) return;
        root.removeView(lockView);
        lockView = null;
        synchronized (world) {
            world.picking = false;
        }
    }

    private final class LockView extends View {
        private final LockPick lock;
        private final String label;
        private final Runnable done;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float d;
        private int active = -1;
        private float downY;
        private final RectF resetBtn = new RectF(), quitBtn = new RectF();
        private String msg = "Slide a pin up. The stiff one turns amber: lift it into the gap.";
        private boolean finished;
        private float left, colW, range;
        private long lastTick;
        /** Pins that sprang back when let go, so a springy one can be told from the stiff one. */
        private final boolean[] springy = new boolean[8];

        LockView(Context c, String label, LockPick lock, Runnable done) {
            super(c);
            this.label = label;
            this.lock = lock;
            this.done = done;
            d = getResources().getDisplayMetrics().density;
            setClickable(true);
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            p.setColor(0xE0080808);
            c.drawRect(0, 0, w, h, p);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(18 * d);
            p.setColor(0xFFE6B869);
            c.drawText(label + "  •  " + lock.pins + " pins", w / 2f, 34 * d, p);
            p.setTypeface(Typeface.DEFAULT);
            p.setTextSize(13 * d);
            p.setColor(0xFFCCCCCC);
            c.drawText(msg, w / 2f, 58 * d, p);
            c.drawText(picks() + " lockpicks", w / 2f, h - 16 * d, p);
            float sus;
            boolean watched, alarm;
            String who = null;
            synchronized (world) {
                sus = world.suspicion;
                watched = world.watched;
                alarm = world.alarm;
                if (world.watcher != null) {
                    who = world.watcher.kind == CasinoWorld.GUARD ? "a guard"
                            : (world.watcher.name != null ? world.watcher.name : "someone");
                }
            }
            if (alarm && !finished) {
                finished = true;
                post(new Runnable() {
                    @Override
                    public void run() {
                        closeLock();
                        overlay.show("You got caught picking the lock!");
                    }
                });
            }
            // How noticed you are, right in the lock screen.
            float ex = w - 70 * d, ey = 34 * d;
            p.setColor(sus > 0.5f ? 0xFFFF9A30 : 0xFFFFFFFF);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2 * d);
            c.drawOval(new RectF(ex - 26 * d, ey - 10 * d, ex + 26 * d, ey + 10 * d), p);
            p.setStyle(Paint.Style.FILL);
            c.save();
            c.clipRect(ex - 26 * d, ey + 10 * d - 20 * d * Math.min(1, sus), ex + 26 * d,
                    ey + 10 * d);
            c.drawOval(new RectF(ex - 26 * d, ey - 10 * d, ex + 26 * d, ey + 10 * d), p);
            c.restore();
            if (watched) {
                p.setColor(0xFFFF5A4A);
                p.setTypeface(Typeface.DEFAULT_BOLD);
                p.setTextSize(14 * d);
                c.drawText("Careful: " + who + " can see you. Stop and wait.", w / 2f,
                        78 * d, p);
                p.setTypeface(Typeface.DEFAULT);
            }
            // While a finger rests on the stiff pin in the gap, it sets itself after a moment.
            long nowMs = android.os.SystemClock.uptimeMillis();
            float tick = lastTick == 0 ? 0 : Math.min(0.1f, (nowMs - lastTick) / 1000f);
            lastTick = nowMs;
            if (active >= 0 && !finished && lock.hold(active, tick)) {
                active = -1;
                pinSet();
            }
            postInvalidateDelayed(active >= 0 ? 30 : 120);

            float lockW = Math.min(w * 0.78f, lock.pins * 84 * d);
            left = (w - lockW) / 2;
            colW = lockW / lock.pins;
            float top = 80 * d;
            float bottom = h - 70 * d;
            float shear = top + (bottom - top) * 0.52f;
            range = (bottom - top) * 0.36f;
            p.setColor(0xFF6A5A30);
            c.drawRoundRect(new RectF(left - 14 * d, top, left + lockW + 14 * d, bottom),
                    14 * d, 14 * d, p);
            float turn = lock.open() ? 1 : lock.bound / (float) lock.pins;
            p.setColor(lock.open() ? 0xFF4CAF50 : 0xFFB89A50);
            c.save();
            c.rotate(turn * 3, w / 2f, (shear + bottom) / 2);
            c.drawRect(left - 6 * d, shear, left + lockW + 6 * d, bottom - 10 * d, p);
            c.restore();
            // The shear line, drawn bright: a pin is right when its join sits on this line.
            p.setColor(0xFFFFF2C0);
            c.drawRect(left - 14 * d, shear - 1.5f * d, left + lockW + 14 * d, shear + 1.5f * d,
                    p);
            float keyBase = bottom - 22 * d;
            for (int i = 0; i < lock.pins; i++) {
                float cx = left + colW * (i + 0.5f);
                float pw = colW * 0.36f;
                p.setColor(0xFF1A1610);
                c.drawRect(cx - pw / 2 - 3 * d, top + 10 * d, cx + pw / 2 + 3 * d,
                        keyBase + 4 * d, p);
                float lift = lock.lift[i] * range * 1.25f;
                // Key pin, sized so that at the right height its top meets the shear line.
                float keyLen = (keyBase - shear) - lock.target[i] * range * 1.25f;
                float kb = keyBase - lift;
                float kt = kb - keyLen;
                boolean stiff = i == active && i == lock.binding() && lock.lift[i] > 0.04f;
                boolean gap = lock.inGap(i);
                if (gap) {
                    // In the gap: a green glow that fills as the hold counts down.
                    p.setColor(0x556FD08A);
                    c.drawRoundRect(new RectF(cx - pw, kt - 8 * d, cx + pw, kb + 8 * d), 10 * d,
                            10 * d, p);
                    p.setColor(0xFF6FD08A);
                    c.drawRect(cx - pw, shear - 3 * d, cx - pw + 2 * pw * lock.holdProgress(),
                            shear + 3 * d, p);
                }
                p.setColor(lock.set[i] || gap ? 0xFF6FD08A : stiff ? 0xFFFF9A30
                        : i < springy.length && springy[i] && !lock.set[i] ? 0xFF8F7A3A
                        : 0xFFD8B04A);
                c.drawRoundRect(new RectF(cx - pw / 2, kt, cx + pw / 2, kb), 6 * d, 6 * d, p);
                float driverLen = range * 0.9f;
                p.setColor(lock.overset && i == lock.binding() ? 0xFFE05050 : 0xFFC8CCD4);
                c.drawRect(cx - pw / 2, kt - driverLen, cx + pw / 2, kt - 1 * d, p);
                p.setColor(0xFF8A8A90);
                p.setStrokeWidth(2 * d);
                float sTop = top + 12 * d, sBot = kt - driverLen;
                Path path = new Path();
                path.moveTo(cx, sTop);
                int coils = 6;
                for (int k = 1; k <= coils; k++) {
                    float y = sTop + (sBot - sTop) * k / coils;
                    path.lineTo(cx + (k % 2 == 0 ? -pw / 2 : pw / 2), y);
                }
                p.setStyle(Paint.Style.STROKE);
                c.drawPath(path, p);
                p.setStyle(Paint.Style.FILL);
                if (i == active) {
                    p.setColor(0xFFE6E6EA);
                    p.setStrokeWidth(5 * d);
                    c.drawLine(left - 20 * d, bottom - 4 * d, cx, kb + 4 * d, p);
                }
            }
            p.setTextSize(14 * d);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            resetBtn.set(16 * d, h - 60 * d, 196 * d, h - 20 * d);
            quitBtn.set(w - 136 * d, h - 60 * d, w - 16 * d, h - 20 * d);
            p.setColor(0x55FFFFFF);
            c.drawRoundRect(resetBtn, 20 * d, 20 * d, p);
            p.setColor(0xFFFFFFFF);
            c.drawText("Start over", resetBtn.centerX(), resetBtn.centerY() + 5 * d, p);
            p.setColor(0x55FFFFFF);
            c.drawRoundRect(quitBtn, 20 * d, 20 * d, p);
            p.setColor(0xFFFFFFFF);
            c.drawText("Give up", quitBtn.centerX(), quitBtn.centerY() + 5 * d, p);
        }

        /** A pin just set: say so, and open the lock if it was the last one. */
        private void pinSet() {
            performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            Sfx.play(CasinoActivity.this, Sfx.CLICK);
            // What was springy before may be the stiff one now.
            java.util.Arrays.fill(springy, false);
            msg = lock.open() ? "Open." : "Set. " + (lock.pins - lock.bound) + " to go. Find "
                    + "the next stiff one.";
            invalidate();
            if (lock.open() && !finished) {
                finished = true;
                Sfx.play(CasinoActivity.this, Sfx.WIN);
                postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        closeLock();
                        done.run();
                    }
                }, 500);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            if (finished) return true;
            float x = e.getX(), y = e.getY();
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (resetBtn.contains(x, y)) {
                        lock.reset();
                        java.util.Arrays.fill(springy, false);
                        msg = "All pins dropped. Start again.";
                        invalidate();
                        return true;
                    }
                    if (quitBtn.contains(x, y)) {
                        closeLock();
                        return true;
                    }
                    int i = (int) Math.floor((x - left) / colW);
                    if (i < 0 || i >= lock.pins || lock.set[i]) {
                        active = -1;
                        return true;
                    }
                    active = i;
                    downY = y;
                    invalidate();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (active < 0) return true;
                    // A long, gentle slide: twice the finger travel for the same lift, so the
                    // gap is easy to stop in.
                    float h = (downY - y) / (range * 2.2f);
                    int ev = lock.push(active, h);
                    if (ev == LockPick.CLICK) {
                        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                        Sfx.play(CasinoActivity.this, Sfx.CLICK);
                        msg = "In the gap. Hold it there, or let go.";
                    } else if (ev == LockPick.JAM) {
                        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
                        active = -1;
                        if (!owns("propicks") && rnd.nextFloat() < 0.15f) {
                            Prefs.putInt(CasinoActivity.this, PICKS, picks() - 1);
                            Sfx.play(CasinoActivity.this, Sfx.LOSE);
                            msg = "Pushed too far and the pick snapped. One pin slipped back.";
                            if (picks() <= 0) {
                                closeLock();
                                overlay.show("Out of lockpicks. The pawn shop sells them.");
                                return true;
                            }
                        } else {
                            msg = "Too far: it slipped, and the last pin dropped with it. "
                                    + "The rest held.";
                        }
                    } else if (active == lock.binding() && !lock.inGap(active)
                            && lock.lift[active] > 0.04f) {
                        msg = "This one's stiff. Ease it up to the bright line.";
                    }
                    invalidate();
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (active >= 0) {
                        int was = active;
                        boolean wasStiff = was == lock.binding();
                        boolean set = lock.release(active);
                        active = -1;
                        if (set) {
                            pinSet();
                        } else if (!wasStiff && was < springy.length) {
                            springy[was] = true;
                            msg = "Springy: not that one yet. Try another.";
                        }
                        invalidate();
                    }
                    return true;
                default:
                    return true;
            }
        }
    }

    // ================================================================== drawing in 3D

    private static final String VERTEX =
            "uniform mat4 uVP; uniform mat4 uModel; uniform vec3 uTint; uniform float uGlow;\n"
                    + "attribute vec3 aPos; attribute vec3 aNormal; attribute vec3 aColor;\n"
                    + "attribute vec2 aUv; attribute float aEmit; attribute float aTex;\n"
                    + "varying vec3 vWorld; varying vec3 vNormal; varying vec3 vColor;\n"
                    + "varying vec2 vUv; varying float vEmit; varying float vTex;\n"
                    + "void main() {\n"
                    + "  vec4 w = uModel * vec4(aPos, 1.0);\n"
                    + "  vWorld = w.xyz;\n"
                    + "  vNormal = mat3(uModel) * aNormal;\n"
                    + "  vColor = aColor * uTint; vUv = aUv; vEmit = max(aEmit, uGlow);\n"
                    + "  vTex = aTex;\n"
                    + "  gl_Position = uVP * w;\n"
                    // Signs, screens and lit windows sit a hair in front of what they're on.
                    + "  if ((aTex > 0.5 && aTex < 1.5) || aEmit > 0.3)\n"
                    + "    gl_Position.z -= 0.0003 * gl_Position.w;\n"
                    + "}\n";

    /** Must match Preview.shade on the desktop. */
    private static final String FRAGMENT =
            "precision mediump float;\n"
                    + "uniform sampler2D uAtlas; uniform sampler2D uCarpet;\n"
                    + "uniform sampler2D uLight; uniform vec4 uLightBox;\n"
                    + "uniform vec3 uEye; uniform float uTime; uniform float uAlpha;\n"
                    + "varying vec3 vWorld; varying vec3 vNormal; varying vec3 vColor;\n"
                    + "varying vec2 vUv; varying float vEmit; varying float vTex;\n"
                    + "void main() {\n"
                    + "  vec3 base = vColor;\n"
                    + "  if (vTex > 1.5) base *= texture2D(uCarpet, vUv).rgb;\n"
                    + "  else if (vTex > 0.5) base *= texture2D(uAtlas, vUv).rgb;\n"
                    + "  vec3 n = normalize(vNormal);\n"
                    + "  vec4 L = texture2D(uLight, vec2((vWorld.x - uLightBox.x) * uLightBox.z,\n"
                    + "      (vWorld.z - uLightBox.y) * uLightBox.w));\n"
                    + "  float inside = L.a;\n"
                    + "  vec3 pool = L.rgb * 2.0;\n"
                    + "  float h = n.y * 0.5 + 0.5;\n"
                    + "  vec3 amb = mix(mix(vec3(0.05, 0.055, 0.08), vec3(0.12, 0.13, 0.2), h),\n"
                    + "      mix(vec3(0.16, 0.12, 0.11), vec3(0.36, 0.30, 0.26), h), inside);\n"
                    + "  float dif = max(0.0, dot(n, normalize(vec3(0.25, 0.9, 0.35))));\n"
                    + "  vec3 difCol = mix(vec3(0.16, 0.18, 0.28), vec3(0.62, 0.54, 0.44), inside);\n"
                    + "  vec3 lit = amb + dif * difCol + pool * (0.35 + 0.65 * h);\n"
                    + "  float flick = 1.0 + 0.04 * sin(uTime * 6.0 + vWorld.x * 3.0) * vEmit;\n"
                    + "  vec3 col = base * lit * (1.0 - vEmit) + base * vEmit * 1.1 * flick;\n"
                    + "  float d = distance(vWorld, uEye);\n"
                    + "  float fog = clamp((d - mix(14.0, 10.0, inside)) / mix(45.0, 30.0, inside),\n"
                    + "      0.0, 1.0) * 0.8;\n"
                    + "  vec3 fogCol = mix(vec3(0.02, 0.025, 0.045), vec3(0.035, 0.028, 0.026), inside);\n"
                    + "  gl_FragColor = vec4(mix(col, fogCol, fog), uAlpha);\n"
                    + "}\n";

    private static final String SHADOW_VERTEX =
            "uniform mat4 uVP; uniform vec3 uAt;\n"
                    + "attribute vec3 aPos;\n"
                    + "varying float vK;\n"
                    + "void main() {\n"
                    + "  vK = aPos.y;\n"
                    + "  gl_Position = uVP * vec4(uAt.x + aPos.x * uAt.z, 0.025, uAt.y + aPos.z * uAt.z, 1.0);\n"
                    + "}\n";
    private static final String SHADOW_FRAGMENT =
            "precision mediump float; varying float vK;\n"
                    + "uniform vec4 uCol;\n"
                    + "void main() { gl_FragColor = vec4(uCol.rgb, uCol.a * pow(vK, 0.8)); }\n";

    private final class Renderer implements GLSurfaceView.Renderer {
        private int prog, shadowProg;
        private int staticVbo, cubeVbo, diskVbo, staticCount, cubeCount, diskCount, groundStart;
        private static final int SEE_MAX = 512;
        private final float[] seeM = new float[SEE_MAX * 16], seeG = new float[SEE_MAX];
        private final int[] seeC = new int[SEE_MAX];
        private int seeN;
        private int atlasTex, carpetTex, lightTex;
        private final float[] view = new float[16], proj = new float[16], vp = new float[16],
                ident = new float[16], eye = new float[3];
        private long last;
        private float jackpotTimer;
        private Bitmap board;

        @Override
        public void onSurfaceCreated(GL10 unused, EGLConfig config) {
            prog = program(VERTEX, FRAGMENT);
            shadowProg = program(SHADOW_VERTEX, SHADOW_FRAGMENT);
            int[] light;
            synchronized (world) {
                CasinoWorld.Mesh m = world.mesh;
                staticVbo = upload(m.data, m.floats);
                staticCount = m.vertices();
                groundStart = world.groundStart;
                light = world.bakeLight();
            }
            CasinoWorld.Mesh cube = new CasinoWorld.Mesh();
            cube.box(0, 0, (float) Math.PI, 0.5f, 0.5f, -0.5f, 0.5f, 0xFFFFFFFF, 0);
            cube.quad(new float[]{-0.5f, -0.5f, -0.5f}, new float[]{0.5f, -0.5f, -0.5f},
                    new float[]{0.5f, -0.5f, 0.5f}, new float[]{-0.5f, -0.5f, 0.5f},
                    0xFFFFFFFF, 0);
            cubeVbo = upload(cube.data, cube.floats);
            cubeCount = cube.vertices();
            int segs = 20;
            float[] disk = new float[segs * 9];
            for (int i = 0; i < segs; i++) {
                double a0 = 2 * Math.PI * i / segs, a1 = 2 * Math.PI * (i + 1) / segs;
                float[] t = {0, 1, 0, (float) Math.cos(a0), 0, (float) Math.sin(a0),
                        (float) Math.cos(a1), 0, (float) Math.sin(a1)};
                System.arraycopy(t, 0, disk, i * 9, 9);
            }
            diskVbo = upload(disk, disk.length);
            diskCount = segs * 3;

            Bitmap atlas = Bitmap.createBitmap(CasinoArt.ATLAS, CasinoArt.ATLAS_H,
                    Bitmap.Config.ARGB_8888);
            CasinoArt.paintAtlas(new CanvasPainter(new Canvas(atlas)), jackpots());
            atlasTex = texture(atlas, false);
            atlas.recycle();
            Bitmap carpet = Bitmap.createBitmap(CasinoArt.CARPET, CasinoArt.CARPET,
                    Bitmap.Config.ARGB_8888);
            CasinoArt.paintCarpet(new CanvasPainter(new Canvas(carpet)));
            carpetTex = texture(carpet, true);
            carpet.recycle();
            lightTex = lightTexture(light);
            CasinoWorld.Mat.identity(ident);
            last = SystemClock.uptimeMillis();
        }

        @Override
        public void onSurfaceChanged(GL10 unused, int w, int h) {
            GLES20.glViewport(0, 0, w, h);
            glW = w;
            glH = h;
        }

        @Override
        public void onDrawFrame(GL10 unused) {
            long now = SystemClock.uptimeMillis();
            float dt = (now - last) / 1000f;
            last = now;
            final int sounds;
            final boolean finished, rangeOver;
            final int fine;
            final boolean spray;
            final String flash;
            synchronized (world) {
                float sy = stickY;
                if (world.traffic.driving != null) {
                    // Pedals drive; the stick only counts for gas/brake if pushed hard.
                    sy = overlay.gasPointer >= 0 ? -1 : (overlay.brakePointer >= 0 ? 1
                            : (Math.abs(stickY) > 0.7f ? stickY : 0));
                }
                world.update(dt, stickX, sy);
                fine = world.traffic.fineDue - world.cashDue;
                world.traffic.fineDue = 0;
                world.cashDue = 0;
                spray = world.traffic.sprayReady && !sprayAsked;
                if (spray) sprayAsked = true;
                if (!world.traffic.sprayReady) sprayAsked = false;
                flash = world.traffic.flash;
                world.traffic.flash = null;
                sounds = world.sounds;
                // The engine: revs climb through the gears and drop at each shift.
                CasinoTraffic.Car ride = world.traffic.driving;
                if (ride != null && !ride.wrecked && ride.fire < 0) {
                    float v = Math.abs(ride.speed);
                    float[] gears = {0, 7, 13, 19, 25, 40};
                    int g = 0;
                    while (g < gears.length - 2 && v > gears[g + 1]) g++;
                    float rpm = 0.15f + 0.85f * (v - gears[g]) / (gears[g + 1] - gears[g]);
                    if (v < 0.5f) rpm = overlay.gasPointer >= 0 ? 0.55f : 0.12f;
                    float load = overlay.gasPointer >= 0 ? 0.6f : 0.35f;
                    Sfx.engine(CasinoActivity.this, true, rpm, load);
                    ride.handbrake = overlay.hbPointer >= 0;
                } else {
                    Sfx.engine(CasinoActivity.this, false, 0, 0);
                }
                // Standing in the city is kept as it changes.
                if (world.life.rep != lastRep) {
                    final int r = lastRep = world.life.rep;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Prefs.putInt(CasinoActivity.this, "cityRep", r);
                        }
                    });
                }
                // Keep the garage's contents saved as cars come and go.
                if (++garageTick % 90 == 0 && world.flags.contains("own:garage")) {
                    final String gs = world.garageSave();
                    if (!gs.equals(lastGarage)) {
                        lastGarage = gs;
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                Prefs.putString(CasinoActivity.this, GARAGE, gs);
                            }
                        });
                    }
                }
                finished = world.contractDone;
                rangeOver = world.rangeDone;
                world.camera(glW / (float) Math.max(1, glH), view, proj, eye);
                CasinoWorld.Mat.mul(vp, proj, view);
                System.arraycopy(vp, 0, viewProj, 0, 16);
            }
            if (fine != 0 || spray || flash != null) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (fine > 0) {
                            int pay = Math.min(fine, Wallet.coupons(CasinoActivity.this));
                            if (pay > 0) Wallet.addCoupons(CasinoActivity.this, -pay);
                        } else if (fine < 0) {
                            Wallet.addCoupons(CasinoActivity.this, -fine);
                        }
                        if (flash != null) overlay.show(flash);
                        if (spray) offerSpray();
                    }
                });
            }
            if (sounds != 0 || finished || rangeOver) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if ((sounds & 32) != 0) Sfx.play(CasinoActivity.this, Sfx.PEG);
                        if ((sounds & 64) != 0) Sfx.play(CasinoActivity.this, Sfx.CLICK);
                        if ((sounds & 8) != 0) Sfx.play(CasinoActivity.this, Sfx.SILENCED);
                        if ((sounds & 16) != 0) Sfx.play(CasinoActivity.this, Sfx.SHOT);
                        if ((sounds & 4) != 0) Sfx.play(CasinoActivity.this, Sfx.SHOT);
                        if ((sounds & 128) != 0) Sfx.play(CasinoActivity.this, Sfx.BOOM);
                        else if ((sounds & 1) != 0) Sfx.play(CasinoActivity.this, Sfx.PUNCH);
                        else if ((sounds & 256) != 0) Sfx.play(CasinoActivity.this, Sfx.BLOCK);
                        long now = System.currentTimeMillis();
                        if ((sounds & 512) != 0 && now - skidAt > 320) {
                            skidAt = now;
                            Sfx.play(CasinoActivity.this, Sfx.SKID, 0.7f);
                        }
                        else if ((sounds & 2) != 0) Sfx.play(CasinoActivity.this, Sfx.WHOOSH);
                        if (finished) contractFinished();
                        if (rangeOver) rangeFinished();
                    }
                });
            }
            jackpotTimer -= dt;
            if (jackpotTimer <= 0 || overlay.refreshJackpots) {
                jackpotTimer = 2;
                overlay.refreshJackpots = false;
                refreshBoard();
            }

            GLES20.glClearColor(0.02f, 0.025f, 0.045f, 1);
            GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
            GLES20.glEnable(GLES20.GL_DEPTH_TEST);
            GLES20.glDisable(GLES20.GL_CULL_FACE);
            GLES20.glDisable(GLES20.GL_BLEND);
            GLES20.glDepthMask(true);

            GLES20.glUseProgram(prog);
            GLES20.glUniformMatrix4fv(loc(prog, "uVP"), 1, false, vp, 0);
            GLES20.glUniform3f(loc(prog, "uEye"), eye[0], eye[1], eye[2]);
            GLES20.glUniform1f(loc(prog, "uTime"), (now % 100000) / 1000f);
            GLES20.glUniform4f(loc(prog, "uLightBox"), CasinoWorld.WX0, CasinoWorld.WZ0,
                    1f / (CasinoWorld.WX1 - CasinoWorld.WX0),
                    1f / (CasinoWorld.WZ1 - CasinoWorld.WZ0));
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, atlasTex);
            GLES20.glUniform1i(loc(prog, "uAtlas"), 0);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE1);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, carpetTex);
            GLES20.glUniform1i(loc(prog, "uCarpet"), 1);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE2);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, lightTex);
            GLES20.glUniform1i(loc(prog, "uLight"), 2);
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);

            final int uModel = loc(prog, "uModel"), uTint = loc(prog, "uTint"),
                    uGlow = loc(prog, "uGlow"), uAlpha = loc(prog, "uAlpha");
            GLES20.glUniform1f(uAlpha, 1);
            seeN = 0;
            GLES20.glUniformMatrix4fv(uModel, 1, false, ident, 0);
            GLES20.glUniform3f(uTint, 1, 1, 1);
            GLES20.glUniform1f(uGlow, 0);
            bindMain(staticVbo);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, groundStart);
            // Ground layers last, bottom to top, painted in order: no fighting between them.
            GLES20.glDepthMask(false);
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, groundStart, staticCount - groundStart);
            GLES20.glDepthMask(true);

            bindMain(cubeVbo);
            final float[] shadows = new float[3 * 256];
            final int[] shadowCount = {0};
            synchronized (world) {
                world.drawPeople(new CasinoWorld.PartSink() {
                    @Override
                    public void part(float[] model, int color, float glow) {
                        if ((color >>> 24) < 255) {
                            // See-through (car glass): drawn after everything solid.
                            if (seeN < SEE_MAX) {
                                System.arraycopy(model, 0, seeM, seeN * 16, 16);
                                seeC[seeN] = color;
                                seeG[seeN] = glow;
                                seeN++;
                            }
                            return;
                        }
                        GLES20.glUniformMatrix4fv(uModel, 1, false, model, 0);
                        GLES20.glUniform3f(uTint, ((color >> 16) & 255) / 255f,
                                ((color >> 8) & 255) / 255f, (color & 255) / 255f);
                        GLES20.glUniform1f(uGlow, glow);
                        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, cubeCount);
                    }

                    @Override
                    public void shadow(float x, float z, float r) {
                        int i = shadowCount[0];
                        if (i >= 256) return;
                        shadows[i * 3] = x;
                        shadows[i * 3 + 1] = z;
                        shadows[i * 3 + 2] = r;
                        shadowCount[0] = i + 1;
                    }
                });
            }
            if (seeN > 0) {
                GLES20.glEnable(GLES20.GL_BLEND);
                GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
                GLES20.glDepthMask(false);
                for (int i = 0; i < seeN; i++) {
                    int color = seeC[i];
                    GLES20.glUniformMatrix4fv(uModel, 1, false, seeM, i * 16);
                    GLES20.glUniform3f(uTint, ((color >> 16) & 255) / 255f,
                            ((color >> 8) & 255) / 255f, (color & 255) / 255f);
                    GLES20.glUniform1f(uGlow, seeG[i]);
                    GLES20.glUniform1f(uAlpha, (color >>> 24) / 255f);
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, cubeCount);
                }
                GLES20.glUniform1f(uAlpha, 1);
                GLES20.glDepthMask(true);
                GLES20.glDisable(GLES20.GL_BLEND);
            }
            GLES20.glUniform1f(uGlow, 0);

            GLES20.glUseProgram(shadowProg);
            GLES20.glEnable(GLES20.GL_BLEND);
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            GLES20.glDepthMask(false);
            GLES20.glUniformMatrix4fv(loc(shadowProg, "uVP"), 1, false, vp, 0);
            int aPos = GLES20.glGetAttribLocation(shadowProg, "aPos");
            for (int k = 0; k < 6; k++) GLES20.glDisableVertexAttribArray(k);
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, diskVbo);
            GLES20.glEnableVertexAttribArray(aPos);
            GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 12, 0);
            int uAt = loc(shadowProg, "uAt"), uCol = loc(shadowProg, "uCol");
            for (int pass = 0; pass < 2; pass++) {
                // Shadows darken; headlight pools (negative radius) add warm light.
                if (pass == 0) {
                    GLES20.glUniform4f(uCol, 0, 0, 0, 0.55f);
                } else {
                    GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE);
                    GLES20.glUniform4f(uCol, 1.0f, 0.9f, 0.65f, 0.35f);
                }
                for (int i = 0; i < shadowCount[0]; i++) {
                    float r = shadows[i * 3 + 2];
                    if ((r < 0) != (pass == 1)) continue;
                    GLES20.glUniform3f(uAt, shadows[i * 3], shadows[i * 3 + 1], Math.abs(r));
                    GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, diskCount);
                }
            }
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
            GLES20.glDisableVertexAttribArray(aPos);
            GLES20.glDepthMask(true);
            GLES20.glDisable(GLES20.GL_BLEND);
            overlay.postInvalidate();
        }

        private void refreshBoard() {
            CasinoArt.Region r = CasinoArt.JACKPOT_BOARD;
            if (board == null) board = Bitmap.createBitmap(r.w, r.h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(board);
            c.translate(-r.x, -r.y);
            CasinoArt.paintJackpots(new CanvasPainter(c), jackpots());
            GLES20.glActiveTexture(GLES20.GL_TEXTURE0);
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, atlasTex);
            GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, r.x, r.y, board);
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
        }

        private void bindMain(int vbo) {
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo);
            int stride = CasinoWorld.Mesh.STRIDE * 4;
            attr("aPos", 3, stride, 0);
            attr("aNormal", 3, stride, 3);
            attr("aColor", 3, stride, 6);
            attr("aUv", 2, stride, 9);
            attr("aEmit", 1, stride, 11);
            attr("aTex", 1, stride, 12);
        }

        private void attr(String name, int size, int stride, int offsetFloats) {
            int a = GLES20.glGetAttribLocation(prog, name);
            if (a < 0) return;
            GLES20.glEnableVertexAttribArray(a);
            GLES20.glVertexAttribPointer(a, size, GLES20.GL_FLOAT, false, stride,
                    offsetFloats * 4);
        }
    }

    private double[] jackpots() {
        JackpotBank bank = JackpotBank.load(Prefs.getString(this, PennyActivity.BANK),
                new Random());
        return bank.meter.clone();
    }

    private static int loc(int prog, String name) {
        return GLES20.glGetUniformLocation(prog, name);
    }

    private static int program(String vs, String fs) {
        int v = shader(GLES20.GL_VERTEX_SHADER, vs);
        int f = shader(GLES20.GL_FRAGMENT_SHADER, fs);
        int p = GLES20.glCreateProgram();
        GLES20.glAttachShader(p, v);
        GLES20.glAttachShader(p, f);
        GLES20.glLinkProgram(p);
        int[] ok = new int[1];
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0);
        if (ok[0] == 0) {
            throw new RuntimeException("Casino shader link: " + GLES20.glGetProgramInfoLog(p));
        }
        return p;
    }

    private static int shader(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        int[] ok = new int[1];
        GLES20.glGetShaderiv(s, GLES20.GL_COMPILE_STATUS, ok, 0);
        if (ok[0] == 0) {
            throw new RuntimeException("Casino shader: " + GLES20.glGetShaderInfoLog(s));
        }
        return s;
    }

    private static int upload(float[] data, int floats) {
        FloatBuffer fb = ByteBuffer.allocateDirect(floats * 4).order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        fb.put(data, 0, floats).position(0);
        int[] id = new int[1];
        GLES20.glGenBuffers(1, id, 0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id[0]);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, floats * 4, fb, GLES20.GL_STATIC_DRAW);
        return id[0];
    }

    private static int texture(Bitmap b, boolean repeat) {
        int[] id = new int[1];
        GLES20.glGenTextures(1, id, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0]);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER,
                GLES20.GL_LINEAR_MIPMAP_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER,
                GLES20.GL_LINEAR);
        int wrap = repeat ? GLES20.GL_REPEAT : GLES20.GL_CLAMP_TO_EDGE;
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, wrap);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, wrap);
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0);
        GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D);
        return id[0];
    }

    /** The baked light map: not a power of two, so no mipmaps and clamped edges. */
    private static int lightTexture(int[] argb) {
        int w = CasinoWorld.LM_W, h = CasinoWorld.LM_H;
        ByteBuffer bb = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder());
        for (int c : argb) {
            bb.put((byte) ((c >> 16) & 255));
            bb.put((byte) ((c >> 8) & 255));
            bb.put((byte) (c & 255));
            bb.put((byte) ((c >>> 24) & 255));
        }
        bb.position(0);
        int[] id = new int[1];
        GLES20.glGenTextures(1, id, 0);
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0]);
        GLES20.glPixelStorei(GLES20.GL_UNPACK_ALIGNMENT, 1);
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA,
                GLES20.GL_UNSIGNED_BYTE, bb);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER,
                GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER,
                GLES20.GL_LINEAR);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S,
                GLES20.GL_CLAMP_TO_EDGE);
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T,
                GLES20.GL_CLAMP_TO_EDGE);
        return id[0];
    }

    /**
     * Picks a 24-bit depth buffer when the phone has one (no flicker where surfaces meet),
     * falling back to 16-bit.
     */
    private static final class DepthChooser implements GLSurfaceView.EGLConfigChooser {
        @Override
        public EGLConfig chooseConfig(javax.microedition.khronos.egl.EGL10 egl,
                                      javax.microedition.khronos.egl.EGLDisplay display) {
            int[] depths = {24, 16};
            for (int depth : depths) {
                int[] attrs = {javax.microedition.khronos.egl.EGL10.EGL_RED_SIZE, 8,
                        javax.microedition.khronos.egl.EGL10.EGL_GREEN_SIZE, 8,
                        javax.microedition.khronos.egl.EGL10.EGL_BLUE_SIZE, 8,
                        javax.microedition.khronos.egl.EGL10.EGL_DEPTH_SIZE, depth,
                        javax.microedition.khronos.egl.EGL10.EGL_RENDERABLE_TYPE, 4,
                        javax.microedition.khronos.egl.EGL10.EGL_NONE};
                int[] count = new int[1];
                EGLConfig[] configs = new EGLConfig[1];
                if (egl.eglChooseConfig(display, attrs, configs, 1, count) && count[0] > 0) {
                    return configs[0];
                }
            }
            int[] attrs = {javax.microedition.khronos.egl.EGL10.EGL_DEPTH_SIZE, 16,
                    javax.microedition.khronos.egl.EGL10.EGL_RENDERABLE_TYPE, 4,
                    javax.microedition.khronos.egl.EGL10.EGL_NONE};
            int[] count = new int[1];
            EGLConfig[] configs = new EGLConfig[1];
            egl.eglChooseConfig(display, attrs, configs, 1, count);
            return configs[0];
        }
    }

    /** CasinoArt's painter on an Android Canvas. */
    static final class CanvasPainter implements CasinoArt.Painter {
        private final Canvas c;
        private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF();

        CanvasPainter(Canvas c) {
            this.c = c;
        }

        @Override
        public void rect(float x, float y, float w, float h, int color) {
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            c.drawRect(x, y, x + w, y + h, p);
        }

        @Override
        public void roundRect(float x, float y, float w, float h, float rad, int color) {
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            r.set(x, y, x + w, y + h);
            c.drawRoundRect(r, rad, rad, p);
        }

        @Override
        public void oval(float cx, float cy, float rx, float ry, int color) {
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            r.set(cx - rx, cy - ry, cx + rx, cy + ry);
            c.drawOval(r, p);
        }

        @Override
        public void line(float x1, float y1, float x2, float y2, float width, int color) {
            p.setShader(null);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(width);
            p.setColor(color);
            c.drawLine(x1, y1, x2, y2, p);
            p.setStyle(Paint.Style.FILL);
        }

        @Override
        public void vgradient(float x, float y, float w, float h, int top, int bottom) {
            p.setStyle(Paint.Style.FILL);
            p.setShader(new LinearGradient(x, y, x, y + h, top, bottom, Shader.TileMode.CLAMP));
            c.drawRect(x, y, x + w, y + h, p);
            p.setShader(null);
        }

        @Override
        public void text(String s, float x, float y, float size, int color, boolean bold,
                         int align) {
            p.setShader(null);
            p.setStyle(Paint.Style.FILL);
            p.setColor(color);
            p.setTextSize(size);
            p.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            p.setTextAlign(align == 0 ? Paint.Align.LEFT
                    : (align == 1 ? Paint.Align.CENTER : Paint.Align.RIGHT));
            Paint.FontMetrics fm = p.getFontMetrics();
            c.drawText(s, x, y - (fm.ascent + fm.descent) / 2, p);
        }

        @Override
        public float measure(String s, float size, boolean bold) {
            p.setTextSize(size);
            p.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            return p.measureText(s);
        }
    }

    // ================================================================== controls on top

    private final class Overlay extends View {
        volatile boolean refreshJackpots;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] scratch = new float[3];
        private final float[] vpCopy = new float[16];
        private int stickId = -1, lookId = -1;
        private float stickCx, stickCy, stickPx, stickPy, lookX, lookY;
        private final RectF fireBtn = new RectF(), aimBtn = new RectF(), reloadBtn = new RectF(),
                gunBtn = new RectF();
        private int firePointer = -1, blockPointer = -1, gasPointer = -1, brakePointer = -1,
                hbPointer = -1;
        private final RectF gasBtn = new RectF(), brakeBtn = new RectF(), hbBtn = new RectF();
        private final RectF kickBtn = new RectF(), blockBtn = new RectF(), dodgeBtn = new RectF();
        private final RectF punchBtn = new RectF(), shootBtn = new RectF(),
                backBtn = new RectF(), phoneBtn = new RectF(), jobsBtn = new RectF(),
                bagBtn = new RectF(), miniBtn = new RectF(), gamesBtn = new RectF(),
                sneakBtn = new RectF();
        private final List<RectF> actionBtns = new ArrayList<>();
        private int coupons = -1, shownGain;
        private long couponsAt, gainUntil;
        private String targetLine;
        /** The odd job in hand (CasinoLife): its line of text and where its marker is. */
        private String goalLine;
        private float goalX, goalZ;
        private List<CasinoWorld.Action> actions = new ArrayList<>();
        private String message;
        private long messageUntil;
        private final float d;

        Overlay(Context c) {
            super(c);
            d = getResources().getDisplayMetrics().density;
        }

        void show(String s) {
            message = s;
            messageUntil = SystemClock.uptimeMillis() + 3800;
            postInvalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            float escort, suspicion;
            boolean alarm, watched, trespass, pistol;
            String toast, target = null, walking;
            CasinoWorld.Spot arrived;
            synchronized (world) {
                System.arraycopy(viewProj, 0, vpCopy, 0, 16);
                actions = world.actions();
                escort = world.escort;
                toast = world.toast;
                world.toast = null;
                arrived = world.autoArrived;
                world.autoArrived = null;
                walking = world.autoSpot == null ? null : world.autoSpot.label;
                suspicion = world.suspicion;
                alarm = world.alarm;
                watched = world.watched;
                trespass = world.trespassing();
                pistol = world.hasPistol;
                if (world.contract != null) target = world.contract.name;
                targetLine = null;
                if (world.targetP != null && world.targetP.active && !world.targetP.dead) {
                    targetLine = String.format(Locale.US, "Target: %s  •  %s  •  %d m",
                            world.contract.name, CasinoPlaces.placeName(world.targetP.x,
                                    world.targetP.z),
                            Math.round(CasinoWorld.dist(world.targetP, world.player)));
                    tracker(c, w, h, world.targetP.x, CasinoWorld.headY(world.targetP) + 0.35f,
                            world.targetP.z, 0xFFFF2A2A);
                }
                goalLine = world.life.goalOn ? world.life.goalLine : null;
                if (goalLine != null) {
                    goalX = world.life.goalX;
                    goalZ = world.life.goalZ;
                    // The contract's marker comes first; a job's shows when there's none.
                    if (targetLine == null) tracker(c, w, h, goalX, 2.2f, goalZ, 0xFFFFC83A);
                }
                drawMinimap(c);
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                paint.setTextSize(13 * d);
                paint.setTextAlign(Paint.Align.CENTER);
                for (CasinoWorld.Person p : world.people) {
                    if (!p.active) continue;
                    float y = CasinoWorld.headY(p);
                    if (!CasinoWorld.Mat.project(vpCopy, p.x, y, p.z, w, h, scratch)) continue;
                    if (scratch[2] > 18) continue;
                    if ((p.fighter || p.act != 0) && !p.dead && !p.ko && scratch[2] < 14) {
                        float max = p.style == CasinoFight.BRUISER ? 150 : 100;
                        float bw = 46 * d, bx = scratch[0] - bw / 2, byy = scratch[1] - 22 * d;
                        paint.setColor(0xAA000000);
                        c.drawRect(bx - 2 * d, byy - 2 * d, bx + bw + 2 * d, byy + 7 * d, paint);
                        paint.setColor(CasinoFight.attacking(p) && p.actT < p.actWind
                                ? 0xFFFFE070 : 0xFFE03030);
                        c.drawRect(bx, byy, bx + bw * Math.max(0, Math.min(1, p.health / max)),
                                byy + 5 * d, paint);
                    }
                    if (p.bubble != null && p.bubbleT > 0) {
                        bubble(c, p.bubble, scratch[0], scratch[1],
                                Math.min(1, p.bubbleT * 3));
                    } else if (p.name != null && scratch[2] < 7 && !p.dead && !p.ko) {
                        paint.setTextSize(11 * d);
                        paint.setColor(p.target ? 0xDDFF6A6A : 0xB3FFFFFF);
                        c.drawText(p.name, scratch[0], scratch[1], paint);
                        paint.setTextSize(13 * d);
                    }
                }
            }
            if (toast != null) show(toast);

            backBtn.set(12 * d, 12 * d, 56 * d, 56 * d);
            paint.setColor(0x88000000);
            c.drawRoundRect(backBtn, 22 * d, 22 * d, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setTextSize(20 * d);
            c.drawText("‹", backBtn.centerX(), backBtn.centerY() + 7 * d, paint);
            phoneBtn.set(w - 84 * d, 12 * d, w - 12 * d, 52 * d);
            bagBtn.set(w - 156 * d, 12 * d, w - 92 * d, 52 * d);
            jobsBtn.set(w - 228 * d, 12 * d, w - 164 * d, 52 * d);
            topButton(c, phoneBtn, "Phone", 0xFFE6B869);
            topButton(c, bagBtn, "Bag", 0xFFE6B869);
            topButton(c, jobsBtn, "Jobs", target != null ? 0xFFFF6A6A : 0xFFE6B869);
            gamesBtn.set(w - 308 * d, 12 * d, w - 236 * d, 52 * d);
            topButton(c, gamesBtn, "Games", walking != null ? 0xFF6CFF8A : 0xFFE6B869);
            sneakBtn.set(w - 388 * d, 12 * d, w - 316 * d, 52 * d);
            topButton(c, sneakBtn, "Sneak", world.sneaking ? 0xFF6CFF8A : 0xFFE6B869);
            if (walking != null) {
                paint.setTextAlign(Paint.Align.CENTER);
                paint.setTextSize(13 * d);
                bubble(c, "Walking to " + walking + ". Move the stick to stop.", w / 2f,
                        h * 0.22f, 1);
            }
            if (arrived != null) {
                final CasinoWorld.Spot seat = arrived;
                post(new Runnable() {
                    @Override
                    public void run() {
                        useSpot(seat);
                    }
                });
            }

            // Your coupons, always on screen.
            long now = SystemClock.uptimeMillis();
            if (now - couponsAt > 400) {
                int cNow = Wallet.coupons(getContext());
                if (coupons >= 0 && cNow > coupons) {
                    shownGain = cNow - coupons;
                    gainUntil = now + 2500;
                }
                coupons = cNow;
                couponsAt = now;
            }
            paint.setTextSize(15 * d);
            String money = String.format(Locale.US, "%,d", Math.max(0, coupons));
            float mw = paint.measureText(money) + 44 * d;
            RectF pill = new RectF(64 * d, 14 * d, 64 * d + mw, 50 * d);
            paint.setColor(0xAA000000);
            c.drawRoundRect(pill, 18 * d, 18 * d, paint);
            paint.setColor(0xFFE6B869);
            c.drawCircle(pill.left + 18 * d, pill.centerY(), 9 * d, paint);
            paint.setColor(0xFF1A120C);
            paint.setTextSize(12 * d);
            c.drawText("C", pill.left + 18 * d, pill.centerY() + 4 * d, paint);
            paint.setTextSize(15 * d);
            paint.setColor(0xFFFFE8A8);
            paint.setTextAlign(Paint.Align.LEFT);
            c.drawText(money, pill.left + 32 * d, pill.centerY() + 5 * d, paint);
            if (now < gainUntil) {
                paint.setColor(((int) (Math.min(1, (gainUntil - now) / 800f) * 255) << 24)
                        | 0x6CFF8A);
                c.drawText(String.format(Locale.US, "+%,d", shownGain), pill.right + 8 * d,
                        pill.centerY() + 5 * d, paint);
            }
            paint.setTextAlign(Paint.Align.CENTER);

            if (targetLine != null) {
                paint.setTextSize(13 * d);
                paint.setColor(0xFFFF6A6A);
                c.drawText(targetLine, w / 2f, 22 * d, paint);
            } else if (goalLine != null) {
                paint.setTextSize(13 * d);
                float tw = paint.measureText(goalLine);
                paint.setColor(0x99000000);
                c.drawRoundRect(new RectF(w / 2f - tw / 2 - 8 * d, 8 * d, w / 2f + tw / 2 + 8 * d,
                        28 * d), 10 * d, 10 * d, paint);
                paint.setColor(0xFFFFD45A);
                c.drawText(goalLine, w / 2f, 22 * d, paint);
            }
            if (suspicion > 0.01f || alarm || trespass) {
                float cx = w / 2f, cy = (target != null ? 52 : 34) * d;
                float rw = 30 * d, rh = 12 * d;
                int col = alarm ? 0xFFFF3030 : (suspicion > 0.5f ? 0xFFFF9A30 : 0xFFFFFFFF);
                paint.setColor(0x88000000);
                c.drawOval(new RectF(cx - rw - 4 * d, cy - rh - 4 * d, cx + rw + 4 * d,
                        cy + rh + 4 * d), paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2 * d);
                paint.setColor(col);
                c.drawOval(new RectF(cx - rw, cy - rh, cx + rw, cy + rh), paint);
                paint.setStyle(Paint.Style.FILL);
                float fill = Math.min(1, suspicion);
                c.save();
                c.clipRect(cx - rw, cy + rh - 2 * rh * fill, cx + rw, cy + rh);
                c.drawOval(new RectF(cx - rw, cy - rh, cx + rw, cy + rh), paint);
                c.restore();
                paint.setColor(0xFF000000);
                c.drawCircle(cx, cy, 5 * d, paint);
                paint.setTextSize(11 * d);
                paint.setColor(col);
                String label = alarm ? "SECURITY ALERTED" : (watched ? "BEING WATCHED"
                        : (trespass ? "TRESPASSING" : ""));
                if (!label.isEmpty()) c.drawText(label, cx, cy + rh + 16 * d, paint);
            }

            // The stick sits low in the bottom-left corner. Its ring is big, but full speed
            // (and running) comes well inside it, so your thumb never has to climb.
            stickCx = STICK_RING * d + 14 * d;
            stickCy = h - STICK_RING * d - 12 * d;
            boolean inCar;
            synchronized (world) {
                inCar = world.traffic.driving != null;
            }
            paint.setColor(stickId >= 0 ? 0x33FFFFFF : 0x22FFFFFF);
            c.drawCircle(stickCx, stickCy, STICK_RING * d, paint);
            // The inner ring: push to here for full speed.
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.5f * d);
            paint.setColor(0x33FFFFFF);
            c.drawCircle(stickCx, stickCy, STICK_FULL * d, paint);
            paint.setStyle(Paint.Style.FILL);
            if (inCar) {
                // Steering only: a left/right bar.
                paint.setColor(0x22FFFFFF);
                c.drawRect(stickCx - STICK_RING * d, stickCy - 6 * d, stickCx + STICK_RING * d,
                        stickCy + 6 * d, paint);
            }
            paint.setColor(stickId >= 0 ? 0x99FFFFFF : 0x44FFFFFF);
            c.drawCircle(stickId >= 0 ? stickPx : stickCx,
                    stickId >= 0 ? (inCar ? stickCy : stickPy) : stickCy, 26 * d, paint);
            if (stickId < 0) {
                paint.setTextSize(10 * d);
                paint.setColor(0x66FFFFFF);
                c.drawText(inCar ? "STEER" : "MOVE", stickCx, stickCy + 4 * d, paint);
            }

            combatHud(c, w, h);

            actionBtns.clear();
            float by = h - 84 * d;
            paint.setTextSize(15 * d);
            for (CasinoWorld.Action a : actions) {
                float tw = paint.measureText(a.label);
                RectF r = new RectF(w / 2f - tw / 2 - 22 * d, by, w / 2f + tw / 2 + 22 * d,
                        by + 46 * d);
                boolean kill = a.type == CasinoWorld.A_TAKEDOWN;
                paint.setColor(kill ? 0xE6B71C1C : 0xE6E6B869);
                c.drawRoundRect(r, 23 * d, 23 * d, paint);
                paint.setColor(kill ? 0xFFFFFFFF : 0xFF1A120C);
                c.drawText(a.label, r.centerX(), r.centerY() + 5 * d, paint);
                actionBtns.add(r);
                by -= 56 * d;
            }

            if (message != null && SystemClock.uptimeMillis() < messageUntil) {
                paint.setTextSize(15 * d);
                float tw = paint.measureText(message);
                float top = (target != null ? 90 : 70) * d;
                RectF m = new RectF(w / 2f - tw / 2 - 16 * d, top, w / 2f + tw / 2 + 16 * d,
                        top + 40 * d);
                paint.setColor(0xDD000000);
                c.drawRoundRect(m, 20 * d, 20 * d, paint);
                paint.setColor(0xFFFFFFFF);
                c.drawText(message, m.centerX(), m.centerY() + 5 * d, paint);
            }

            String big;
            float bigT;
            synchronized (world) {
                big = world.fight.bigText;
                bigT = world.fight.bigT;
            }
            if (big != null && bigT > 0) {
                float k = Math.min(1, bigT * 4);
                float sc = 1 + Math.max(0, bigT - 0.7f) * 2.5f;
                paint.setTypeface(Typeface.DEFAULT_BOLD);
                paint.setTextSize(54 * d * sc);
                paint.setColor(((int) (k * 200) << 24));
                c.drawText(big, w / 2f + 3 * d, h * 0.36f + 3 * d, paint);
                paint.setColor(((int) (k * 255) << 24) | (big.startsWith("K") ? 0xFF3A3A : 0xFFE070));
                c.drawText(big, w / 2f, h * 0.36f, paint);
            }
            if (escort > 0) {
                float k = escort > 0.6f ? (1.4f - escort) / 0.8f : escort / 0.6f;
                paint.setColor(((int) (Math.max(0, Math.min(1, k)) * 255) << 24));
                c.drawRect(0, 0, w, h, paint);
            }
        }

        /** Punch / fire / aim / reload / weapon buttons, crosshair, health and range score. */
        private void combatHud(Canvas c, int w, int h) {
            CasinoWeapons.Gun g;
            boolean aiming, reloading, rangeOn;
            int ammo, score, markKind;
            float health, hurtT, bloom, markAge, rangeTime;
            synchronized (world) {
                g = world.weapon;
                aiming = world.aiming;
                reloading = world.reloadT > 0;
                ammo = world.ammoLeft();
                health = world.health;
                hurtT = world.hurtT;
                bloom = world.bloom;
                markAge = world.time - world.markT;
                markKind = world.markKind;
                rangeOn = world.rangeOn;
                rangeTime = world.rangeTime;
                score = world.rangeScore;
            }
            drawStars(c, w);
            CasinoTraffic.Car car;
            float carSpeed = 0, carHealth = 0;
            synchronized (world) {
                car = world.traffic.driving;
                if (car != null) {
                    carSpeed = Math.abs(car.speed);
                    carHealth = car.health;
                }
            }
            if (car != null) {
                fireBtn.setEmpty();
                punchBtn.setEmpty();
                kickBtn.setEmpty();
                blockBtn.setEmpty();
                dodgeBtn.setEmpty();
                aimBtn.setEmpty();
                reloadBtn.setEmpty();
                gunBtn.setEmpty();
                // Pedals: big GAS in the corner, BRAKE / REVERSE beside it.
                gasBtn.set(w - 20 * d - 92 * d, h - 24 * d - 120 * d, w - 20 * d, h - 24 * d);
                brakeBtn.set(gasBtn.left - 16 * d - 86 * d, h - 24 * d - 86 * d,
                        gasBtn.left - 16 * d, h - 24 * d);
                paint.setColor(gasPointer >= 0 ? 0xDD3FBF5A : 0x8830803F);
                c.drawRoundRect(gasBtn, 18 * d, 18 * d, paint);
                paint.setColor(brakePointer >= 0 ? 0xDDE0403A : 0x88902A26);
                c.drawRoundRect(brakeBtn, 18 * d, 18 * d, paint);
                // Handbrake: hold it into a corner to swing the back end round.
                hbBtn.set(brakeBtn.left, brakeBtn.top - 14 * d - 54 * d, brakeBtn.right,
                        brakeBtn.top - 14 * d);
                paint.setColor(hbPointer >= 0 ? 0xDDFFB020 : 0x887A5A10);
                c.drawRoundRect(hbBtn, 16 * d, 16 * d, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(11 * d);
                c.drawText("DRIFT", hbBtn.centerX(), hbBtn.centerY() + 4 * d, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(16 * d);
                c.drawText("GAS", gasBtn.centerX(), gasBtn.centerY() + 6 * d, paint);
                paint.setTextSize(12 * d);
                c.drawText(carSpeed < 0.5f ? "REVERSE" : "BRAKE", brakeBtn.centerX(),
                        brakeBtn.centerY() + 5 * d, paint);
                float cx = w - 66 * d, cy = gasBtn.top - 70 * d;
                paint.setColor(0x99000000);
                c.drawCircle(cx, cy, 52 * d, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(30 * d);
                c.drawText(String.valueOf(Math.round(carSpeed * 2.237f)), cx, cy + 8 * d, paint);
                paint.setTextSize(11 * d);
                paint.setColor(0xAAFFFFFF);
                c.drawText("MPH", cx, cy + 26 * d, paint);
                RectF bar = new RectF(cx - 46 * d, cy + 34 * d, cx + 46 * d, cy + 40 * d);
                paint.setColor(0x66000000);
                c.drawRect(bar, paint);
                paint.setColor(carHealth > 50 ? 0xFF6CFF8A : (carHealth > 25 ? 0xFFFFC040 : 0xFFFF3030));
                c.drawRect(bar.left, bar.top, bar.left + bar.width() * Math.max(0, carHealth) / 100,
                        bar.bottom, paint);
                paint.setTextSize(11 * d);
                paint.setColor(0x99FFFFFF);
                c.drawText("steer with the stick, hold GAS / BRAKE", w / 2f, h - 10 * d, paint);
                return;
            }
            gasBtn.setEmpty();
            brakeBtn.setEmpty();
            hbBtn.setEmpty();
            float pr = (g != null && !g.melee ? 44 : 36) * d;
            boolean armed = g != null;
            // The big button: punch with fists, fire with a weapon.
            fireBtn.set(w - 20 * d - 2 * pr, h - 34 * d - 2 * pr, w - 20 * d, h - 34 * d);
            paint.setColor(armed ? (firePointer >= 0 ? 0xDDFF4A3A : 0x99B71C1C) : 0x99B71C1C);
            c.drawOval(fireBtn, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setTextSize(13 * d);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            c.drawText(!armed ? "PUNCH" : (g.melee ? "STAB" : "FIRE"), fireBtn.centerX(),
                    fireBtn.centerY() + 5 * d, paint);
            punchBtn.setEmpty();
            float sr = 26 * d;
            kickBtn.setEmpty();
            blockBtn.setEmpty();
            dodgeBtn.setEmpty();
            if (!armed) {
                // Fists: kick above-left, block left, dodge above.
                float kr = 28 * d;
                kickBtn.set(fireBtn.left - 14 * d - 2 * kr, fireBtn.top - 10 * d - 2 * kr,
                        fireBtn.left - 14 * d, fireBtn.top - 10 * d);
                blockBtn.set(fireBtn.left - 16 * d - 2 * kr, fireBtn.bottom - 2 * kr + 6 * d,
                        fireBtn.left - 16 * d, fireBtn.bottom + 6 * d);
                dodgeBtn.set(fireBtn.centerX() - kr * 0.85f, fireBtn.top - 16 * d - 1.7f * kr,
                        fireBtn.centerX() + kr * 0.85f, fireBtn.top - 16 * d);
                paint.setTextSize(11 * d);
                paint.setColor(0x99D0601C);
                c.drawOval(kickBtn, paint);
                paint.setColor(blockPointer >= 0 ? 0xDD3A7BFF : 0x88264A8C);
                c.drawOval(blockBtn, paint);
                paint.setColor(0x88000000);
                c.drawOval(dodgeBtn, paint);
                paint.setColor(0xFFFFFFFF);
                c.drawText("KICK", kickBtn.centerX(), kickBtn.centerY() + 4 * d, paint);
                c.drawText("BLOCK", blockBtn.centerX(), blockBtn.centerY() + 4 * d, paint);
                paint.setTextSize(10 * d);
                c.drawText("DODGE", dodgeBtn.centerX(), dodgeBtn.centerY() + 4 * d, paint);
            }
            if (armed && !g.melee) {
                // Punch still works next to it; aim above it; reload beside aim.
                punchBtn.set(fireBtn.left - 12 * d - 2 * sr, h - 30 * d - 2 * sr,
                        fireBtn.left - 12 * d, h - 30 * d);
                paint.setColor(0x77B71C1C);
                c.drawOval(punchBtn, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(11 * d);
                c.drawText("PUNCH", punchBtn.centerX(), punchBtn.centerY() + 4 * d, paint);
                aimBtn.set(fireBtn.centerX() - sr, fireBtn.top - 14 * d - 2 * sr,
                        fireBtn.centerX() + sr, fireBtn.top - 14 * d);
                paint.setColor(aiming ? 0xDDE6B869 : 0x88000000);
                c.drawOval(aimBtn, paint);
                paint.setColor(aiming ? 0xFF1A120C : 0xFFFFFFFF);
                c.drawText(aiming ? "LOWER" : "AIM", aimBtn.centerX(), aimBtn.centerY() + 4 * d,
                        paint);
                reloadBtn.set(aimBtn.left - 12 * d - 2 * sr * 0.8f, aimBtn.top + sr * 0.4f,
                        aimBtn.left - 12 * d, aimBtn.top + sr * 0.4f + 2 * sr * 0.8f);
                paint.setColor(0x88000000);
                c.drawOval(reloadBtn, paint);
                paint.setColor(0xFFFFFFFF);
                paint.setTextSize(10 * d);
                c.drawText("RELOAD", reloadBtn.centerX(), reloadBtn.centerY() + 4 * d, paint);
            } else {
                aimBtn.setEmpty();
                reloadBtn.setEmpty();
            }
            // Weapon switch with the ammo count.
            String label = !armed ? "Fists" : g.name + (g.melee ? "" : (reloading
                    ? "  reloading…" : "  " + ammo + "/" + g.mag));
            paint.setTextSize(12 * d);
            float tw = paint.measureText(label) + 34 * d;
            float gy = armed && !g.melee ? aimBtn.top - 46 * d
                    : (!armed ? dodgeBtn.top - 44 * d : fireBtn.top - 46 * d);
            gunBtn.set(w - 24 * d - tw, gy, w - 24 * d, gy + 34 * d);
            paint.setColor(0x99000000);
            c.drawRoundRect(gunBtn, 17 * d, 17 * d, paint);
            paint.setColor(ammo == 0 && armed && !g.melee ? 0xFFFF6A5A : 0xFFE6B869);
            c.drawText("⇄ " + label, gunBtn.centerX(), gunBtn.centerY() + 4 * d, paint);

            // Crosshair, scope, hit marker, and brackets on whoever you're locked onto.
            float cx = w / 2f, cy = h / 2f;
            float[] lp = null;
            synchronized (world) {
                CasinoWorld.Person lk = world.lock;
                if (lk != null && aiming) {
                    float[] o = new float[3];
                    if (CasinoWorld.Mat.project(vpCopy, lk.x, 1.25f * lk.scale, lk.z, w, h, o)) lp = o;
                }
            }
            if (lp != null && g.fov >= 25) {
                float bs = Math.max(14 * d, 60 * d / Math.max(1, lp[2] * 0.25f));
                paint.setColor(0xEEFF3030);
                paint.setStrokeWidth(3 * d);
                float bl = bs * 0.45f;
                float[][] corners = {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}};
                for (float[] k : corners) {
                    float x0 = lp[0] + k[0] * bs, y0 = lp[1] + k[1] * bs * 1.4f;
                    c.drawLine(x0, y0, x0 - k[0] * bl, y0, paint);
                    c.drawLine(x0, y0, x0, y0 - k[1] * bl, paint);
                }
            }
            if (aiming && armed && !g.melee) {
                if (g.fov < 25) {
                    float r = Math.min(w, h) * 0.46f;
                    Path p = new Path();
                    p.setFillType(Path.FillType.EVEN_ODD);
                    p.addRect(0, 0, w, h, Path.Direction.CW);
                    p.addCircle(cx, cy, r, Path.Direction.CW);
                    paint.setColor(0xF0000000);
                    c.drawPath(p, paint);
                    paint.setColor(0xCC000000);
                    c.drawRect(cx - r, cy - 0.7f * d, cx + r, cy + 0.7f * d, paint);
                    c.drawRect(cx - 0.7f * d, cy - r, cx + 0.7f * d, cy + r, paint);
                    paint.setColor(0xFFFF3030);
                    c.drawCircle(cx, cy, 2 * d, paint);
                } else {
                    float gap = (6 + bloom * 8 + g.spread * 300) * d, len = 8 * d;
                    paint.setColor(0xEEFFFFFF);
                    c.drawRect(cx - gap - len, cy - d, cx - gap, cy + d, paint);
                    c.drawRect(cx + gap, cy - d, cx + gap + len, cy + d, paint);
                    c.drawRect(cx - d, cy - gap - len, cx + d, cy - gap, paint);
                    c.drawRect(cx - d, cy + gap, cx + d, cy + gap + len, paint);
                    paint.setColor(0xFFFF3030);
                    c.drawCircle(cx, cy, 1.5f * d, paint);
                }
            }
            if (markAge < 0.35f && markKind > 0) {
                int col = markKind == 1 ? 0xFFFFFFFF : 0xFFFF3030;
                paint.setColor(col);
                paint.setStrokeWidth(2.5f * d);
                float m1 = 7 * d, m2 = 14 * d;
                c.drawLine(cx - m2, cy - m2, cx - m1, cy - m1, paint);
                c.drawLine(cx + m2, cy - m2, cx + m1, cy - m1, paint);
                c.drawLine(cx - m2, cy + m2, cx - m1, cy + m1, paint);
                c.drawLine(cx + m2, cy + m2, cx + m1, cy + m1, paint);
                if (markKind == 3) {
                    paint.setTextSize(13 * d);
                    c.drawText("HEADSHOT", cx, cy - 22 * d, paint);
                }
            }
            // Health: a bar under your coupons, and red edges when you're hit.
            if (health < 99.5f) {
                RectF bar = new RectF(64 * d, 54 * d, 184 * d, 60 * d);
                paint.setColor(0x88000000);
                c.drawRect(bar, paint);
                paint.setColor(health > 50 ? 0xFF6CFF8A : (health > 25 ? 0xFFFFC040 : 0xFFFF3030));
                c.drawRect(bar.left, bar.top, bar.left + bar.width() * health / 100, bar.bottom,
                        paint);
            }
            if (hurtT < 0.6f || health < 30) {
                int a = (int) (Math.max(health < 30 ? 0.35f : 0, 0.5f * (1 - hurtT / 0.6f)) * 255);
                paint.setShader(new android.graphics.RadialGradient(cx, cy, Math.max(w, h) * 0.6f,
                        0x00000000, (a << 24) | 0xB00000, Shader.TileMode.CLAMP));
                c.drawRect(0, 0, w, h, paint);
                paint.setShader(null);
            }
            if (rangeOn) {
                paint.setTextSize(22 * d);
                paint.setColor(0xFFFFE8A8);
                c.drawText(String.format(Locale.US, "0:%02d   •   %d pts", (int) Math.ceil(rangeTime),
                        score), cx, 92 * d, paint);
            }
        }

        /** Wanted stars under the top-right buttons; they flash while cops can see you. */
        private void drawStars(Canvas c, int w) {
            int stars;
            boolean seen;
            synchronized (world) {
                stars = world.traffic.stars();
                seen = stars > 0 && world.traffic.unseen < 0.5f;
            }
            if (stars == 0) return;
            float r = 9 * d, gap = 22 * d;
            float x0 = w - 12 * d - 5 * gap + gap / 2, y = 70 * d;
            boolean blink = seen && (SystemClock.uptimeMillis() / 250) % 2 == 0;
            for (int i = 0; i < 5; i++) {
                Path p = new Path();
                float cx = x0 + i * gap;
                for (int k = 0; k < 10; k++) {
                    double a = -Math.PI / 2 + k * Math.PI / 5;
                    float rr = k % 2 == 0 ? r : r * 0.45f;
                    float px = cx + (float) Math.cos(a) * rr, py = y + (float) Math.sin(a) * rr;
                    if (k == 0) p.moveTo(px, py);
                    else p.lineTo(px, py);
                }
                p.close();
                paint.setColor(i < stars ? (blink ? 0xFFFFFFFF : 0xFFFFC94A) : 0x55FFFFFF);
                c.drawPath(p, paint);
            }
        }

        private void topButton(Canvas c, RectF r, String label, int color) {
            paint.setColor(0x88000000);
            c.drawRoundRect(r, 20 * d, 20 * d, paint);
            paint.setColor(color);
            paint.setTextSize(14 * d);
            paint.setTypeface(Typeface.DEFAULT_BOLD);
            c.drawText(label, r.centerX(), r.centerY() + 5 * d, paint);
        }

        /** Turns a world offset into minimap pixels, with your view direction up. */
        private void toMini(float dx, float dz, float yaw, float k, float[] out) {
            float cs = (float) Math.cos(yaw), sn = (float) Math.sin(yaw);
            out[0] = (dx * cs + dz * sn) * k;
            out[1] = (-dx * sn + dz * cs) * k;
        }

        /** A round map in the corner that turns with the camera. Call with the world locked. */
        /** The stick's ring, and how far your thumb moves for full speed (dp). */
        static final float STICK_RING = 74, STICK_FULL = 40;

        private void moveStick(float px, float py) {
            float dx = px - stickCx, dy = py - stickCy;
            float max = STICK_FULL * d;
            float l = (float) Math.hypot(dx, dy);
            if (l > max) {
                dx *= max / l;
                dy *= max / l;
                l = max;
            }
            stickPx = stickCx + dx;
            stickPy = stickCy + dy;
            // A small dead zone, then a gentle curve so walking slowly is easy too.
            float m = l / max;
            float out = m < 0.08f ? 0 : (float) Math.pow((m - 0.08f) / 0.92f, 0.85f);
            stickX = l > 0 ? dx / l * out : 0;
            stickY = l > 0 ? dy / l * out : 0;
        }

        private void drawMinimap(Canvas c) {
            Bitmap map = mapBitmap();
            float r = 60 * d, cx = 12 * d + r, cy = 64 * d + r;
            miniBtn.set(cx - r, cy - r, cx + r, cy + r);
            float view = world.traffic.driving != null
                    ? 30 + Math.min(25, Math.abs(world.traffic.driving.speed) * 1.2f) : 24;
            float k = r / view;
            CasinoWorld.Person me = world.player;
            float yaw = world.camYaw;
            paint.setColor(0xCC07080C);
            c.drawCircle(cx, cy, r + 3 * d, paint);
            c.save();
            Path clip = new Path();
            clip.addCircle(cx, cy, r, Path.Direction.CW);
            c.clipPath(clip);
            c.translate(cx, cy);
            c.rotate((float) -Math.toDegrees(yaw));
            c.scale(k / MAP_PX, k / MAP_PX);
            c.translate(-(me.x - CasinoWorld.WX0) * MAP_PX, -(me.z - CasinoWorld.WZ0) * MAP_PX);
            Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG);
            c.drawBitmap(map, 0, 0, bp);
            c.restore();
            float[] o = new float[2];
            // Locked doors.
            for (CasinoWorld.Door dr : world.doors) {
                if (dr.unlocked || world.canOpen(dr)) continue;
                toMini(dr.x - me.x, dr.z - me.z, yaw, k, o);
                if (o[0] * o[0] + o[1] * o[1] > (r - 4 * d) * (r - 4 * d)) continue;
                paint.setColor(0xFFFF9A30);
                c.drawRect(cx + o[0] - 2.5f * d, cy + o[1] - 2.5f * d, cx + o[0] + 2.5f * d,
                        cy + o[1] + 2.5f * d, paint);
            }
            // Stores.
            for (CasinoWorld.Spot sp : world.spots) {
                if (sp.type != CasinoWorld.SHOP) continue;
                toMini(sp.x - me.x, sp.z - me.z, yaw, k, o);
                if (o[0] * o[0] + o[1] * o[1] > (r - 4 * d) * (r - 4 * d)) continue;
                paint.setColor(0xFFFFD24A);
                c.drawCircle(cx + o[0], cy + o[1], 3 * d, paint);
            }
            // Police: cruisers and cops on foot, flashing red and blue.
            boolean blink = ((int) (world.time * 4)) % 2 == 0;
            for (CasinoTraffic.Car pc : world.traffic.cars) {
                if (pc.role != CasinoTraffic.COP || pc.wrecked) continue;
                toMini(pc.x - me.x, pc.z - me.z, yaw, k, o);
                if (o[0] * o[0] + o[1] * o[1] > (r - 4 * d) * (r - 4 * d)) continue;
                paint.setColor(blink ? 0xFFFF3030 : 0xFF3A6AFF);
                c.drawRect(cx + o[0] - 4 * d, cy + o[1] - 4 * d, cx + o[0] + 4 * d, cy + o[1] + 4 * d,
                        paint);
            }
            for (CasinoWorld.Person cp : world.traffic.cops) {
                if (!cp.active || cp.dead) continue;
                toMini(cp.x - me.x, cp.z - me.z, yaw, k, o);
                if (o[0] * o[0] + o[1] * o[1] > (r - 4 * d) * (r - 4 * d)) continue;
                paint.setColor(blink ? 0xFF3A6AFF : 0xFFFF3030);
                c.drawCircle(cx + o[0], cy + o[1], 3 * d, paint);
            }
            // Security.
            for (CasinoWorld.Person g : world.guards) {
                if (!g.active || g.ko || g.dead) continue;
                toMini(g.x - me.x, g.z - me.z, yaw, k, o);
                if (o[0] * o[0] + o[1] * o[1] > (r - 4 * d) * (r - 4 * d)) continue;
                paint.setColor(world.alarm ? 0xFFFF3030 : 0xFF5AA8FF);
                c.drawCircle(cx + o[0], cy + o[1], 3.2f * d, paint);
            }
            // The target: pinned to the edge when it's off the map.
            CasinoWorld.Person t = world.targetP;
            if (t != null && t.active && !t.dead) {
                toMini(t.x - me.x, t.z - me.z, yaw, k, o);
                float l = (float) Math.hypot(o[0], o[1]);
                float max = r - 6 * d;
                if (l > max) {
                    o[0] *= max / l;
                    o[1] *= max / l;
                }
                float pulse = 4 * d + (float) Math.abs(Math.sin(world.time * 4)) * 2 * d;
                paint.setColor(0xFFFF2A2A);
                c.drawCircle(cx + o[0], cy + o[1], pulse, paint);
            }
            // An odd job's marker, in gold, pinned to the edge the same way.
            if (world.life.goalOn) {
                toMini(world.life.goalX - me.x, world.life.goalZ - me.z, yaw, k, o);
                float l = (float) Math.hypot(o[0], o[1]);
                float max = r - 6 * d;
                if (l > max) {
                    o[0] *= max / l;
                    o[1] *= max / l;
                }
                paint.setColor(0xFFFFC83A);
                c.drawCircle(cx + o[0], cy + o[1],
                        3.5f * d + (float) Math.abs(Math.sin(world.time * 3)) * 1.5f * d, paint);
            }
            // You.
            float rel = me.yaw - yaw;
            Path arrow = new Path();
            float ax = (float) Math.sin(rel), az = (float) -Math.cos(rel);
            arrow.moveTo(cx + ax * 7 * d, cy + az * 7 * d);
            arrow.lineTo(cx - az * 5 * d - ax * 5 * d, cy + ax * 5 * d - az * 5 * d);
            arrow.lineTo(cx + az * 5 * d - ax * 5 * d, cy - ax * 5 * d - az * 5 * d);
            arrow.close();
            paint.setColor(0xFFFFFFFF);
            c.drawPath(arrow, paint);
            paint.setTextSize(10 * d);
            paint.setColor(0xAAFFFFFF);
            c.drawText(CasinoPlaces.placeName(me.x, me.z), cx, cy + r + 15 * d, paint);
        }

        /**
         * A marker over a place or person (red for a contract's target, gold for an odd
         * job), or an arrow at the screen edge pointing the way.
         */
        private void tracker(Canvas c, int w, int h, float tx, float ty, float tz, int color) {
            float[] o = new float[3];
            int meters = Math.round((float) Math.hypot(tx - world.player.x, tz - world.player.z));
            boolean on = CasinoWorld.Mat.project(vpCopy, tx, ty, tz,
                    w, h, o) && o[0] > 30 * d && o[0] < w - 30 * d && o[1] > 70 * d
                    && o[1] < h - 30 * d;
            paint.setTextSize(12 * d);
            if (on) {
                Path dia = new Path();
                float sz = 8 * d;
                dia.moveTo(o[0], o[1] - sz);
                dia.lineTo(o[0] + sz * 0.7f, o[1]);
                dia.lineTo(o[0], o[1] + sz);
                dia.lineTo(o[0] - sz * 0.7f, o[1]);
                dia.close();
                paint.setColor(color);
                c.drawPath(dia, paint);
                paint.setColor(0xFFFFFFFF);
                c.drawText(meters + " m", o[0], o[1] - sz - 4 * d, paint);
                return;
            }
            float[] m = new float[2];
            toMini(tx - world.player.x, tz - world.player.z, world.camYaw, 1, m);
            float ang = (float) Math.atan2(m[0], -m[1]);
            float rx = w * 0.42f, ry = h * 0.36f;
            float px = w / 2f + (float) Math.sin(ang) * rx;
            float py = h * 0.52f - (float) Math.cos(ang) * ry;
            float sx = (float) Math.sin(ang), sy = (float) -Math.cos(ang);
            Path a = new Path();
            float L = 14 * d;
            a.moveTo(px + sx * L, py + sy * L);
            a.lineTo(px - sy * L * 0.6f, py + sx * L * 0.6f);
            a.lineTo(px + sy * L * 0.6f, py - sx * L * 0.6f);
            a.close();
            paint.setColor((color & 0x00FFFFFF) | 0xEE000000);
            c.drawPath(a, paint);
            paint.setColor(0xFFFFFFFF);
            c.drawText(meters + " m", px - sx * 12 * d, py - sy * 12 * d + 4 * d, paint);
        }

        private void bubble(Canvas c, String s, float x, float y, float alpha) {
            float tw = paint.measureText(s);
            RectF r = new RectF(x - tw / 2 - 10 * d, y - 34 * d, x + tw / 2 + 10 * d, y - 8 * d);
            paint.setColor(((int) (alpha * 0xEE) << 24) | 0x111111);
            c.drawRoundRect(r, 12 * d, 12 * d, paint);
            paint.setColor(((int) (alpha * 255) << 24) | 0xFFFFFF);
            c.drawText(s, x, r.centerY() + 5 * d, paint);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            int idx = e.getActionIndex();
            int id = e.getPointerId(idx);
            float x = e.getX(idx), y = e.getY(idx);
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN:
                    if (backBtn.contains(x, y)) {
                        finish();
                        return true;
                    }
                    if (phoneBtn.contains(x, y) || bagBtn.contains(x, y)
                            || jobsBtn.contains(x, y) || miniBtn.contains(x, y)
                            || gamesBtn.contains(x, y) || sneakBtn.contains(x, y)) {
                        stickX = stickY = 0;
                        stickId = -1;
                        if (phoneBtn.contains(x, y)) phone();
                        else if (bagBtn.contains(x, y)) bag();
                        else if (jobsBtn.contains(x, y)) jobs();
                        else if (gamesBtn.contains(x, y)) games();
                        else if (sneakBtn.contains(x, y)) toggleSneak();
                        else openMap();
                        return true;
                    }
                    if (!gasBtn.isEmpty() && gasBtn.contains(x, y)) {
                        gasPointer = id;
                        return true;
                    }
                    if (!brakeBtn.isEmpty() && brakeBtn.contains(x, y)) {
                        brakePointer = id;
                        return true;
                    }
                    if (!hbBtn.isEmpty() && hbBtn.contains(x, y)) {
                        hbPointer = id;
                        return true;
                    }
                    if (fireBtn.contains(x, y)) {
                        synchronized (world) {
                            if (world.weapon == null) world.punch();
                            else {
                                world.triggerHeld = true;
                                world.fire();
                            }
                        }
                        firePointer = id;
                        return true;
                    }
                    if (!kickBtn.isEmpty() && kickBtn.contains(x, y)) {
                        synchronized (world) {
                            world.fight.kickPressed();
                        }
                        return true;
                    }
                    if (!blockBtn.isEmpty() && blockBtn.contains(x, y)) {
                        synchronized (world) {
                            world.fight.block(true);
                        }
                        blockPointer = id;
                        return true;
                    }
                    if (!dodgeBtn.isEmpty() && dodgeBtn.contains(x, y)) {
                        synchronized (world) {
                            world.fight.dodge(stickX, stickY);
                        }
                        return true;
                    }
                    if (!punchBtn.isEmpty() && punchBtn.contains(x, y)) {
                        synchronized (world) {
                            world.punch();
                        }
                        return true;
                    }
                    if (!aimBtn.isEmpty() && aimBtn.contains(x, y)) {
                        synchronized (world) {
                            world.aiming = !world.aiming;
                            if (world.aiming) world.aimPitch = 0.05f;
                        }
                        return true;
                    }
                    if (!reloadBtn.isEmpty() && reloadBtn.contains(x, y)) {
                        synchronized (world) {
                            world.reload();
                        }
                        return true;
                    }
                    if (gunBtn.contains(x, y)) {
                        nextWeapon();
                        return true;
                    }
                    for (int i = 0; i < actionBtns.size() && i < actions.size(); i++) {
                        if (actionBtns.get(i).contains(x, y)) {
                            CasinoWorld.Action a = actions.get(i);
                            if (a.type == CasinoWorld.A_SPOT || a.type == CasinoWorld.A_DOOR) {
                                stickX = stickY = 0;
                                stickId = -1;
                            }
                            doAction(a);
                            return true;
                        }
                    }
                    if (x < getWidth() * 0.42f && y > getHeight() * 0.42f
                            && y > miniBtn.bottom + 24 * d && stickId < 0) {
                        // Grab the fixed stick from anywhere down there.
                        stickId = id;
                        moveStick(x, y);
                    } else if (lookId < 0) {
                        lookId = id;
                        lookX = x;
                        lookY = y;
                    }
                    return true;
                case MotionEvent.ACTION_MOVE:
                    for (int i = 0; i < e.getPointerCount(); i++) {
                        int pid = e.getPointerId(i);
                        float px = e.getX(i), py = e.getY(i);
                        if (pid == stickId) {
                            moveStick(px, py);
                        } else if (pid == lookId) {
                            float dx = px - lookX, dy = py - lookY;
                            lookX = px;
                            lookY = py;
                            synchronized (world) {
                                if (world.aiming) world.aimLook(dx * 0.005f, dy * 0.004f);
                                else world.orbit(dx * 0.006f, dy * 0.004f);
                            }
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    stickId = -1;
                    lookId = -1;
                    stickX = stickY = 0;
                    firePointer = -1;
                    blockPointer = -1;
                    gasPointer = brakePointer = hbPointer = -1;
                    synchronized (world) {
                        world.triggerHeld = false;
                        world.fight.block(false);
                    }
                    return true;
                case MotionEvent.ACTION_POINTER_UP:
                    if (id == firePointer) {
                        firePointer = -1;
                        synchronized (world) {
                            world.triggerHeld = false;
                        }
                    }
                    if (id == gasPointer) gasPointer = -1;
                    if (id == hbPointer) hbPointer = -1;
                    if (id == brakePointer) brakePointer = -1;
                    if (id == blockPointer) {
                        blockPointer = -1;
                        synchronized (world) {
                            world.fight.block(false);
                        }
                    }
                    if (id == stickId) {
                        stickId = -1;
                        stickX = stickY = 0;
                    }
                    if (id == lookId) lookId = -1;
                    return true;
                default:
                    return true;
            }
        }
    }
}
