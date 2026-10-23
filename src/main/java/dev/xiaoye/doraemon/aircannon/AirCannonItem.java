package dev.xiaoye.doraemon.aircannon;

import dev.xiaoye.doraemon.client.aircannon.AirCannonClient;
import dev.xiaoye.doraemon.network.GadgetNetwork;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import java.util.List;
import java.util.function.Consumer;

public final class AirCannonItem extends Item {
    private static final String WATER_MESSAGE_TIME = "doraemon_gadgets:air_cannon_water_message";
    public AirCannonItem() { super(new Properties().durability(dev.xiaoye.doraemon.equipment.GadgetDurability.CANNON_DURABILITY)); }

    public static boolean submerged(Player player) {
        if (player.isInWater() || player.isUnderWater() || player.isSwimming()) return true;
        var box = player.getBoundingBox().deflate(.001);
        for (var pos : net.minecraft.core.BlockPos.betweenClosed(net.minecraft.core.BlockPos.containing(box.minX, box.minY, box.minZ),
                net.minecraft.core.BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
            var fluid = player.level().getFluidState(pos);
            if (fluid.is(FluidTags.WATER) && pos.getY() + fluid.getHeight(player.level(), pos) > box.minY) return true;
        }
        return false;
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !player.isAlive() || player.isSpectator())
            return InteractionResultHolder.fail(stack);
        if (submerged(player)) {
            if (!level.isClientSide) {
                var data = player.getPersistentData();
                long now = level.getGameTime();
                if (!data.contains(WATER_MESSAGE_TIME) || now >= data.getLong(WATER_MESSAGE_TIME)) {
                    player.displayClientMessage(Component.translatable("message.doraemon_gadgets.air_cannon_water"), true);
                    data.putLong(WATER_MESSAGE_TIME, now + 20);
                }
            }
            return InteractionResultHolder.fail(stack);
        }
        // The same item cooldown is shared by every cannon/stack and rechecked on the server.
        if (player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(stack);
        if (level instanceof ServerLevel server) {
            AirProjectile projectile = AirProjectile.firedBy(server, player, stack);
            if (!server.addFreshEntity(projectile)) return InteractionResultHolder.fail(stack);
            player.getCooldowns().addCooldown(this, AirCannonTuning.AIR_CANNON_COOLDOWN_TICKS);
            player.awardStat(Stats.ITEM_USED.get(this));
            server.playSound(null, projectile.getX(), projectile.getY(), projectile.getZ(),
                    SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.8F, 1.45F);
            if (player instanceof ServerPlayer sp) GadgetNetwork.airCannonShot(sp, projectile.position(), projectile.getDeltaMovement().normalize());
            dev.xiaoye.doraemon.equipment.GadgetDurability.use(stack, player, 1, p -> p.broadcastBreakEvent(hand));
        }
        // No vanilla swing, use pose or player velocity changes. Recoil starts only on server acceptance.
        return InteractionResultHolder.consume(stack);
    }

    public static boolean supports(Enchantment enchantment) {
        return enchantment == Enchantments.SHARPNESS || enchantment == Enchantments.SMITE
                || enchantment == Enchantments.BANE_OF_ARTHROPODS || enchantment == Enchantments.KNOCKBACK
                || enchantment == Enchantments.FIRE_ASPECT || enchantment == Enchantments.MOB_LOOTING
                || enchantment == Enchantments.VANISHING_CURSE || enchantment == Enchantments.UNBREAKING
                || enchantment == Enchantments.MENDING;
    }
    @Override public boolean isEnchantable(ItemStack stack) { return stack.getCount() == 1; }
    @Override public int getEnchantmentValue() { return Items.IRON_SWORD.getEnchantmentValue(); }
    @Override public boolean canApplyAtEnchantingTable(ItemStack stack, Enchantment enchantment) { return supports(enchantment); }
    @Override public boolean isBookEnchantable(ItemStack stack, ItemStack book) {
        return book.getAllEnchantments().keySet().stream().allMatch(AirCannonItem::supports);
    }
    @Override public void initializeClient(Consumer<IClientItemExtensions> consumer) { consumer.accept(AirCannonClient.extensions()); }
    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.doraemon_gadgets.air_cannon"));
    }
}
