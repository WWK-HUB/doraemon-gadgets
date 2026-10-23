package dev.xiaoye.doraemon.shockgun;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.equipment.GadgetDurability;
import dev.xiaoye.doraemon.network.GadgetNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.entity.PartEntity;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/** 休克枪：右键瞬间发射一道 16 格射线，让目标短暂失去行动能力。 */
public class ShockGunItem extends Item {
    public ShockGunItem() {
        super(new Properties().stacksTo(1).durability(ShockGunTuning.MAX_DURABILITY));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (hand != InteractionHand.MAIN_HAND || !player.isAlive() || player.isSpectator()) {
            return InteractionResultHolder.pass(stack);
        }
        if (ShockState.isShocked(player) || player.getCooldowns().isOnCooldown(this)) {
            return InteractionResultHolder.fail(stack);
        }
        if (level.isClientSide) {
            return InteractionResultHolder.consume(stack);
        }
        Player shooter = player;

        Vec3 start = shooter.getEyePosition();
        Vec3 direction = shooter.getViewVector(1.0F);
        Vec3 end = start.add(direction.scale(ShockGunTuning.RANGE));

        BlockHitResult blockHit = level.clip(new ClipContext(start, end,
                ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, shooter));
        if (blockHit.getType() != HitResult.Type.MISS) {
            end = blockHit.getLocation();
        }

        AABB search = new AABB(start, end).inflate(0.3D);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(level, shooter, start, end, search,
                entity -> canHit(shooter, entity));

        LivingEntity target = null;
        boolean applied = false;
        if (entityHit != null) {
            // This ProjectileUtil overload returns the entity's position, not the ray intersection.
            // Reuse its 0.3-block hit padding so the cosmetic endpoint matches the actual accepted ray.
            var hitBox = entityHit.getEntity().getBoundingBox().inflate(0.3D);
            end = hitBox.contains(start) ? start : hitBox.clip(start, end).orElse(end);
            target = asLiving(entityHit.getEntity());
            if (target != null) {
                applied = tryShock(shooter, target);
            }
        }

        shooter.getCooldowns().addCooldown(this, ShockGunTuning.COOLDOWN_TICKS);
        GadgetDurability.use(stack, shooter, 1, broken -> broken.broadcastBreakEvent(hand));
        shooter.awardStat(Stats.ITEM_USED.get(this));
        level.playSound(null, shooter.getX(), shooter.getY(), shooter.getZ(),
                SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 0.45F, 1.7F);
        if (target != null) {
            if (applied) {
                level.playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.65F, 1.9F);
            } else {
                level.playSound(null, target.getX(), target.getY(), target.getZ(),
                        SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 0.35F, 1.8F);
            }
        }
        GadgetNetwork.shockGunShot(shooter, start, end, applied);
        return InteractionResultHolder.consume(stack);
    }

    /** 多部件生物（末影龙、第三方多部件实体）统一映射到本体。 */
    private static LivingEntity asLiving(Entity entity) {
        Entity resolved = entity instanceof PartEntity<?> part ? part.getParent() : entity;
        if (!(resolved instanceof LivingEntity living)) {
            return null;
        }
        if (!living.isAlive() || living.isRemoved() || living.isSpectator() || !living.isPickable()
                || living instanceof ArmorStand) {
            return null;
        }
        return living;
    }

    private static boolean canHit(Player shooter, Entity entity) {
        LivingEntity living = asLiving(entity);
        if (living == null || living == shooter) {
            return false;
        }
        return !shooter.isAlliedTo(living) && !living.isAlliedTo(shooter);
    }

    private static boolean tryShock(Player shooter, LivingEntity target) {
        if (ShockTags.isImmune(target.getType()) || target.isInvulnerable()) {
            return false;
        }
        if (target instanceof Player other) {
            return tryShockPlayer(shooter, other);
        }
        if (net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.event.entity.player.AttackEntityEvent(shooter, target))) return false;
        return ShockState.apply(target, ShockGunTuning.MOB_SHOCK_TICKS);
    }

    private static boolean tryShockPlayer(Player shooter, Player target) {
        if (!ShockGunConfig.pvpEnabled() || target.isCreative() || target.isSpectator() || target.isInvulnerable()) {
            return false;
        }
        var server = shooter.getServer();
        if (server != null && !server.isPvpAllowed()) {
            return false;
        }
        if (!shooter.canHarmPlayer(target)) {
            return false;
        }
        if (net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                new net.minecraftforge.event.entity.player.AttackEntityEvent(shooter, target))) return false;
        return ShockState.apply(target, ShockGunTuning.PLAYER_SHOCK_TICKS);
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip." + DoraemonGadgets.MOD_ID + ".shock_gun")
                .withStyle(ChatFormatting.GRAY));
    }
}
