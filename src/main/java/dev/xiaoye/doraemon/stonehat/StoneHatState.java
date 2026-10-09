package dev.xiaoye.doraemon.stonehat;

import dev.xiaoye.doraemon.equipment.GadgetEquipment;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The attachment lives on the original helmet; exposure lives only in server memory. */
public final class StoneHatState {
    public static final String KEY = "doraemon_gadgets:stone_hat";
    public static final int REVEAL_TICKS = 100;
    private static final Map<UUID, Integer> REVEALED = new HashMap<>();

    public static boolean isInstalled(ItemStack helmet) {
        return HeadAttachments.has(helmet, HeadAttachments.Type.STONE_HAT);
    }

    public static boolean isActive(Player player) {
        return player.isAlive() && !player.isSpectator()
                && GadgetEquipment.head(player, HeadAttachments.Type.STONE_HAT) != null;
    }

    public static boolean isIgnored(Player player) {
        return isActive(player) && !REVEALED.containsKey(player.getUUID());
    }

    public static boolean install(ItemStack helmet, ItemStack hat) {
        return HeadAttachments.Type.of(hat) == HeadAttachments.Type.STONE_HAT && HeadAttachments.install(helmet, hat);
    }

    public static ItemStack uninstall(ItemStack helmet) {
        return HeadAttachments.remove(helmet, HeadAttachments.Type.STONE_HAT);
    }

    public static void reveal(Player player) { REVEALED.put(player.getUUID(), REVEAL_TICKS); }
    public static boolean isRevealed(Player player) { return REVEALED.containsKey(player.getUUID()); }
    /** Returns true precisely when an exposure expires. */
    public static boolean tick(Player player) {
        UUID id = player.getUUID();
        Integer left = REVEALED.get(id);
        if (left == null) return false;
        if (left <= 1) { REVEALED.remove(id); return true; }
        REVEALED.put(id, left - 1);
        return false;
    }
    public static void clear(Player player) { REVEALED.remove(player.getUUID()); }
    public static void clearAll() { REVEALED.clear(); }
    private StoneHatState() {}
}
