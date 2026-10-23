package dev.xiaoye.doraemon.timecloth;

import dev.xiaoye.doraemon.compat.*;
import dev.xiaoye.doraemon.equipment.GadgetDurability;
import dev.xiaoye.doraemon.network.TimeClothNetwork;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.NetworkHooks;
import org.jetbrains.annotations.Nullable;
import java.util.List;

public final class TimeClothItem extends Item {
    private static final String FORWARD = "doraemon_gadgets:time_forward";
    public TimeClothItem() { super(new Properties().stacksTo(1).durability(256)); }
    public static boolean forward(ItemStack cloth) { return cloth.hasTag() && cloth.getTag().getBoolean(FORWARD); }
    public static void setForward(ItemStack cloth, boolean forward) {
        if (forward) cloth.getOrCreateTag().putBoolean(FORWARD, true); else cloth.removeTagKey(FORWARD);
    }
    public static Component mode(boolean forward) { return Component.translatable("time_cloth.mode." + (forward ? "forward" : "backward")); }
    public static void tell(Player player, TimeClothChanges.Reason reason) {
        player.displayClientMessage(Component.translatable("time_cloth.reason." + reason.name().toLowerCase(java.util.Locale.ROOT)), true);
    }
    public static void pay(Player player, ItemStack cloth, int cost, InteractionHand hand) {
        GadgetDurability.use(cloth, player, cost, p -> p.broadcastBreakEvent(hand));
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack cloth = player.getItemInHand(hand);
        if (player.isSpectator() || !player.isAlive() || player.getCooldowns().isOnCooldown(this)) return InteractionResultHolder.fail(cloth);
        if (player instanceof ServerPlayer server) {
            if (player.isShiftKeyDown()) {
                setForward(cloth, !forward(cloth));
                player.displayClientMessage(mode(forward(cloth)), true);
            } else {
                int slot = hand == InteractionHand.MAIN_HAND ? player.getInventory().selected : 40;
                NetworkHooks.openScreen(server, new SimpleMenuProvider((id, inventory, owner) -> new TimeClothMenu(id, inventory, slot),
                        getDescription()), buffer -> buffer.writeVarInt(slot));
            }
            player.getCooldowns().addCooldown(this, 4);
        }
        return InteractionResultHolder.sidedSuccess(cloth, level.isClientSide);
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        Player player = context.getPlayer();
        if (player == null || !player.isAlive() || player.isSpectator()) return InteractionResult.FAIL;
        // Sneaking on a target neither flips mode nor accidentally opens the equipment menu.
        if (player.isShiftKeyDown()) return InteractionResult.FAIL;
        if (context.getLevel().isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer server) || player.getCooldowns().isOnCooldown(this)) return InteractionResult.FAIL;
        var level = server.serverLevel(); var pos = context.getClickedPos();
        if (!player.mayUseItemAt(pos, context.getClickedFace(), context.getItemInHand())
                || !CompatRules.mayAccess(server, level, pos, CompatAccessEvent.Action.TIME_CHANGE)) {
            tell(player, TimeClothChanges.Reason.BLOCKED); return InteractionResult.FAIL;
        }
        ItemStack cloth = context.getItemInHand(); boolean forward = forward(cloth);
        var before = level.getBlockState(pos); var plan = TimeClothChanges.block(before, forward);
        if (!plan.ready()) { tell(player, plan.reason()); return InteractionResult.FAIL; }
        if (!TimeClothChanges.canPay(cloth, player, plan.cost())) { tell(player, TimeClothChanges.Reason.DURABILITY); return InteractionResult.FAIL; }
        if (level.getBlockEntity(pos) != null || !plan.state().canSurvive(level, pos) || !level.getBlockState(pos).equals(before)) return InteractionResult.FAIL;
        if (!level.setBlock(pos, plan.state(), 3)) return InteractionResult.FAIL;
        pay(player, cloth, plan.cost(), context.getHand());
        player.getCooldowns().addCooldown(this, 8);
        var shape = plan.state().getShape(level, pos);
        double top = shape.isEmpty() ? 1 : shape.max(net.minecraft.core.Direction.Axis.Y);
        TimeClothNetwork.animate(level, net.minecraft.world.phys.Vec3.atBottomCenterOf(pos).add(0, top + .15, 0), 1.2F, forward);
        return InteractionResult.CONSUME;
    }
    @Override public InteractionResult interactLivingEntity(ItemStack cloth, Player player, LivingEntity target, InteractionHand hand) {
        if (!player.isAlive() || player.isSpectator() || player.isShiftKeyDown()) return InteractionResult.FAIL;
        if (!(target instanceof Animal animal)) {
            if (!player.level().isClientSide) tell(player, TimeClothChanges.Reason.UNSUPPORTED);
            return InteractionResult.FAIL;
        }
        if (player.level().isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer server) || player.getCooldowns().isOnCooldown(this)) return InteractionResult.FAIL;
        if (animal.level() != player.level() || player.distanceToSqr(animal) > 64) return InteractionResult.FAIL;
        if (!CompatRules.mayAccess(server, server.serverLevel(), animal.blockPosition(), CompatAccessEvent.Action.TIME_CHANGE)) {
            tell(player, TimeClothChanges.Reason.BLOCKED); return InteractionResult.FAIL;
        }
        var owner = dev.xiaoye.doraemon.momotaro.MomotaroState.ownerUuid(animal);
        var vanillaOwner = animal instanceof net.minecraft.world.entity.OwnableEntity pet ? pet.getOwnerUUID() : null;
        if (owner != null && !owner.equals(player.getUUID()) || vanillaOwner != null && !vanillaOwner.equals(player.getUUID())) {
            tell(player, TimeClothChanges.Reason.BLOCKED); return InteractionResult.FAIL;
        }
        boolean forward = forward(cloth); var reason = TimeClothChanges.animal(animal, forward);
        if (reason != TimeClothChanges.Reason.READY) { tell(player, reason); return InteractionResult.FAIL; }
        if (!TimeClothChanges.canPay(cloth, player, 8)) { tell(player, TimeClothChanges.Reason.DURABILITY); return InteractionResult.FAIL; }
        TimeClothChanges.age(animal, forward);
        pay(player, cloth, 8, hand); player.getCooldowns().addCooldown(this, 8);
        TimeClothNetwork.animate(server.serverLevel(), animal.position().add(0, animal.getBbHeight() + .1, 0), Math.max(.7F, animal.getBbWidth() + .4F), forward);
        return InteractionResult.CONSUME;
    }
    @Override public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flags) {
        lines.add(mode(forward(stack)).copy().withStyle(forward(stack) ? net.minecraft.ChatFormatting.BLUE : net.minecraft.ChatFormatting.RED));
        lines.add(Component.translatable("tooltip.doraemon_gadgets.time_cloth").withStyle(net.minecraft.ChatFormatting.GRAY));
    }
}
