package dev.xiaoye.doraemon.bag;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Server-side memory only: which bag each player opened last. It is an intent hint,
 * never an authorization — every use re-resolves the bag from the live inventory.
 */
public final class BagState {
    private static final Map<UUID, UUID> LAST_OPENED = new HashMap<>();

    public static void opened(UUID player, UUID bagId) {
        if (player == null || bagId == null) return;
        LAST_OPENED.put(player, bagId);
    }

    public static UUID lastOpened(UUID player) {
        return player == null ? null : LAST_OPENED.get(player);
    }

    public static void forget(UUID player) {
        LAST_OPENED.remove(player);
    }

    public static void clear() {
        LAST_OPENED.clear();
    }

    private BagState() {}
}
