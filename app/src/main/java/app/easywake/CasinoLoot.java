package app.easywake;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Things you can steal and carry: what they are, what the pawn shop pays, what a given
 * suitcase or safe holds today, and the bag they go in. Plain Java, no Android.
 */
final class CasinoLoot {
    private CasinoLoot() {}

    static final class Item {
        final String id, name;
        final int value;
        /** 0 small, 1 medium, 2 the good stuff. */
        final int tier;

        Item(String id, String name, int value, int tier) {
            this.id = id;
            this.name = name;
            this.value = value;
            this.tier = tier;
        }
    }

    static final Item[] ITEMS = {
            new Item("phone", "Smartphone", 180, 0),
            new Item("watch", "Wristwatch", 260, 0),
            new Item("shades", "Designer sunglasses", 150, 0),
            new Item("lighter", "Silver lighter", 120, 0),
            new Item("ring", "Gold ring", 420, 0),
            new Item("tablet", "Tablet", 300, 1),
            new Item("camera", "Camera", 340, 1),
            new Item("scotch", "30-year scotch", 380, 1),
            new Item("laptop", "Laptop", 620, 1),
            new Item("handbag", "Designer handbag", 700, 1),
            new Item("trophy", "Poker trophy", 500, 1),
            new Item("pearls", "Pearl necklace", 950, 2),
            new Item("coins", "Rare coin set", 1100, 2),
            new Item("earrings", "Diamond earrings", 1400, 2),
            new Item("goldbar", "Small gold bar", 2000, 2),
    };

    /** How many stolen things fit in your pockets, and in the big duffel. */
    static final int SLOTS = 12, BIG_SLOTS = 30;

    static Item find(String id) {
        for (Item it : ITEMS) {
            if (it.id.equals(id)) return it;
        }
        return null;
    }

    /** What one container gives up. */
    static final class Haul {
        int coupons, picks;
        final List<Item> items = new ArrayList<>();
    }

    private static Item pick(Random r, int tier) {
        List<Item> pool = new ArrayList<>();
        for (Item it : ITEMS) {
            if (it.tier == tier) pool.add(it);
        }
        return pool.get(r.nextInt(pool.size()));
    }

    /**
     * What is in a container. The same id always gives the same answer, and ids carry the
     * day, so it changes daily. Tier 0 is a nightstand or drawer, 1 a suitcase, 2 a safe.
     */
    static Haul roll(String id, int tier) {
        Random r = new Random(id.hashCode() * 2654435761L + tier);
        Haul h = new Haul();
        if (tier <= 0) {
            h.coupons = 40 + r.nextInt(13) * 10;
            if (r.nextFloat() < 0.4f) h.items.add(pick(r, 0));
        } else if (tier == 1) {
            h.items.add(pick(r, 1));
            if (r.nextFloat() < 0.5f) h.items.add(pick(r, 0));
            if (r.nextFloat() < 0.35f) h.picks = 2 + r.nextInt(3);
        } else {
            h.coupons = 300 + r.nextInt(11) * 50;
            h.items.add(pick(r, 2));
            if (r.nextFloat() < 0.3f) h.items.add(pick(r, 1));
        }
        return h;
    }

    // ---- the bag: "watch:2,laptop:1"

    static LinkedHashMap<String, Integer> parse(String s) {
        LinkedHashMap<String, Integer> out = new LinkedHashMap<>();
        if (s == null) return out;
        for (String part : s.split(",")) {
            int c = part.indexOf(':');
            if (c <= 0) continue;
            try {
                int n = Integer.parseInt(part.substring(c + 1));
                if (n > 0 && find(part.substring(0, c)) != null) out.put(part.substring(0, c), n);
            } catch (NumberFormatException e) {
                // A broken entry is just dropped.
            }
        }
        return out;
    }

    static String format(Map<String, Integer> bag) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Integer> e : bag.entrySet()) {
            if (e.getValue() <= 0) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(e.getKey()).append(':').append(e.getValue());
        }
        return sb.toString();
    }

    static int count(Map<String, Integer> bag) {
        int n = 0;
        for (int v : bag.values()) n += v;
        return n;
    }

    static int value(Map<String, Integer> bag) {
        int n = 0;
        for (Map.Entry<String, Integer> e : bag.entrySet()) {
            Item it = find(e.getKey());
            if (it != null) n += it.value * e.getValue();
        }
        return n;
    }

    /** Which motel rooms have someone in tonight: about half, different each day. */
    static boolean occupied(int day, int room) {
        return new Random(day * 31L + room * 7919L).nextInt(100) < 50;
    }
}
