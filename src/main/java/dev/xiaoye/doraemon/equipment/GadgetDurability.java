package dev.xiaoye.doraemon.equipment;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import java.util.function.Consumer;

/** Server-side use costs; fractional discounts travel with the original item stack. */
public final class GadgetDurability {
    public static final int COPTER_DURABILITY = 1200;
    public static final int CANNON_DURABILITY = 512;
    public static final int RING_DURABILITY = 256;
    public static final int LIGHT_DURABILITY = 256;
    private static final String HALF = "doraemon_gadgets:half_use";
    private static final String FLIGHT_TICKS = "doraemon_gadgets:flight_ticks";

    public static boolean fullOutfit(Player player) {
        return player.getItemBySlot(EquipmentSlot.HEAD).is(GadgetRegistry.DORAEMON_HOOD.get())
                && player.getItemBySlot(EquipmentSlot.CHEST).is(GadgetRegistry.DORAEMON_CHESTPLATE.get())
                && player.getItemBySlot(EquipmentSlot.LEGS).is(GadgetRegistry.DORAEMON_LEGGINGS.get())
                && player.getItemBySlot(EquipmentSlot.FEET).is(GadgetRegistry.DORAEMON_BOOTS.get());
    }

    public static boolean use(ItemStack stack, Player player, int amount, Consumer<Player> broken) {
        if (player.level().isClientSide || player.getAbilities().instabuild || stack.isEmpty()
                || !stack.isDamageableItem() || amount <= 0) return false;
        int cost = amount;
        if (fullOutfit(player)) {
            int halves = amount + (stack.hasTag() && stack.getTag().getBoolean(HALF) ? 1 : 0);
            cost = halves / 2;
            if ((halves & 1) != 0) stack.getOrCreateTag().putBoolean(HALF, true);
            else stack.removeTagKey(HALF);
        }
        if (cost > 0) stack.hurtAndBreak(cost, player, broken);
        return stack.isEmpty();
    }

    /** Worst-case use cost before Unbreaking, with the same carried fractional outfit discount. */
    public static int cost(ItemStack stack, Player player, int amount) {
        if (player.getAbilities().instabuild || amount <= 0) return 0;
        return fullOutfit(player) ? (amount + (stack.hasTag() && stack.getTag().getBoolean(HALF) ? 1 : 0)) / 2 : amount;
    }

    /** Partial powered seconds survive removing, reinstalling and saving the copter. */
    public static boolean flightTick(Player player) {
        if (player.level().isClientSide || player.getAbilities().instabuild) return false;
        var type = HeadAttachments.Type.TAKE_COPTER;
        var source = GadgetEquipment.head(player, type);
        if (source == null) return false;
        ItemStack stack = headStack(source, type);
        int ticks = Math.max(0, Math.min(19, stack.getOrCreateTag().getInt(FLIGHT_TICKS))) + 1;
        boolean broken = false;
        if (ticks == 20) {
            stack.removeTagKey(FLIGHT_TICKS);
            broken = use(stack, player, 1, p -> p.broadcastBreakEvent(EquipmentSlot.HEAD));
        } else stack.getOrCreateTag().putInt(FLIGHT_TICKS, ticks);
        saveHead(source, type, stack);
        return broken;
    }

    public static ItemStack headStack(GadgetEquipment.Equipped source, HeadAttachments.Type type) {
        return source.stack().is(type.item()) ? source.stack() : HeadAttachments.get(source.stack(), type);
    }

    public static void saveHead(GadgetEquipment.Equipped source, HeadAttachments.Type type, ItemStack stack) {
        if (!source.stack().is(type.item()) && !source.stack().isEmpty()) HeadAttachments.update(source.stack(), type, stack);
        source.commit().accept(source.stack());
    }

    /** Only use wear may differ when returning a gadget; configuration/enchantments still match exactly. */
    public static boolean sameAfterUse(ItemStack reference, ItemStack candidate) {
        return !reference.isEmpty() && !candidate.isEmpty() && reference.is(candidate.getItem())
                && ItemStack.isSameItemSameTags(useIdentity(reference), useIdentity(candidate));
    }

    private static ItemStack useIdentity(ItemStack original) {
        ItemStack stack = original.copyWithCount(1);
        var id = net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(stack.getItem());
        if (id != null && id.getNamespace().equals("doraemon_gadgets") && stack.getMaxDamage() > 0
                && (!(stack.getItem() instanceof net.minecraft.world.item.ArmorItem) || stack.is(GadgetRegistry.STONE_HAT.get()))) {
            stack.removeTagKey("Damage"); stack.removeTagKey(HALF); stack.removeTagKey(FLIGHT_TICKS);
        }
        if (HeadAttachments.canModify(stack)) for (var type : HeadAttachments.Type.values()) {
            ItemStack attachment = HeadAttachments.get(stack, type);
            if (!attachment.isEmpty()) HeadAttachments.update(stack, type, useIdentity(attachment));
        }
        return stack;
    }
    private GadgetDurability() {}
}
