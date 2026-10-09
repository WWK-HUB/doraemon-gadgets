package dev.xiaoye.doraemon.stonehat;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.takecopter.TakeCopterData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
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
        return TakeCopterData.isHelmet(helmet) && helmet.hasTag()
                && helmet.getTag().contains(KEY, Tag.TAG_COMPOUND)
                && ItemStack.of(helmet.getTag().getCompound(KEY)).is(GadgetRegistry.STONE_HAT.get());
    }

    public static boolean isActive(Player player) {
        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        return head.is(GadgetRegistry.STONE_HAT.get()) || isInstalled(head);
    }

    public static boolean isIgnored(Player player) {
        return isActive(player) && !REVEALED.containsKey(player.getUUID());
    }

    public static boolean install(ItemStack helmet, ItemStack hat) {
        if (!TakeCopterData.isHelmet(helmet) || !hat.is(GadgetRegistry.STONE_HAT.get())
                || helmet.hasTag() && helmet.getTag().contains(KEY)) return false;
        helmet.getOrCreateTag().put(KEY, hat.copyWithCount(1).save(new CompoundTag()));
        hat.shrink(1);
        return true;
    }

    public static ItemStack uninstall(ItemStack helmet) {
        if (!isInstalled(helmet)) return ItemStack.EMPTY;
        ItemStack result = ItemStack.of(helmet.getTag().getCompound(KEY));
        result.setCount(1);
        helmet.removeTagKey(KEY);
        return result;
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
    private StoneHatState() {}
}
