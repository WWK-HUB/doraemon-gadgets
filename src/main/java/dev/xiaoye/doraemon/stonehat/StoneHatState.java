package dev.xiaoye.doraemon.stonehat;

import dev.xiaoye.doraemon.equipment.GadgetEquipment;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import dev.xiaoye.doraemon.equipment.GadgetDurability;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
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
    private static final UUID ARMOR_ID = UUID.fromString("787f5b77-a7d8-4d44-a1a3-cba9e01c0424");

    /** Native head-slot armor already supplies two points; only attachments/accessories need a bonus. */
    public static void updateArmor(Player player) {
        if (player.level().isClientSide) return;
        var attribute = player.getAttribute(Attributes.ARMOR);
        var source = player.isAlive() && !player.isSpectator() ? GadgetEquipment.head(player, HeadAttachments.Type.STONE_HAT) : null;
        boolean bonus = source != null && !(source.source() == GadgetEquipment.Source.ARMOR
                && source.stack().is(HeadAttachments.Type.STONE_HAT.item()));
        var existing = attribute.getModifier(ARMOR_ID);
        if (!bonus) { if (existing != null) attribute.removeModifier(ARMOR_ID); }
        else if (existing == null) attribute.addTransientModifier(new AttributeModifier(ARMOR_ID,
                "doraemon_gadgets:stone_hat_armor", 2.0D, AttributeModifier.Operation.ADDITION));
    }

    /** Called at the vanilla armor-wear point, after shield/cancellation/bypass checks. */
    public static void damageArmor(Player player, float amount) {
        if (player.level().isClientSide || player.getAbilities().instabuild || amount <= 0) return;
        var type = HeadAttachments.Type.STONE_HAT;
        var source = GadgetEquipment.head(player, type);
        if (source == null || source.source() == GadgetEquipment.Source.ARMOR && source.stack().is(type.item())) return;
        ItemStack stack = GadgetDurability.headStack(source, type);
        stack.hurtAndBreak(Math.max(1, (int) (amount / 4.0F)), player, p -> p.broadcastBreakEvent(EquipmentSlot.HEAD));
        GadgetDurability.saveHead(source, type, stack);
        updateArmor(player);
    }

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
