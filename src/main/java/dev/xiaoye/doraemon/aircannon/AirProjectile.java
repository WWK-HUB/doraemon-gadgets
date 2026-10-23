package dev.xiaoye.doraemon.aircannon;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.*;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.entity.living.LootingLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkHooks;
import static dev.xiaoye.doraemon.aircannon.AirCannonTuning.*;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class AirProjectile extends Projectile {
    public static final ResourceKey<DamageType> DAMAGE_TYPE = ResourceKey.create(Registries.DAMAGE_TYPE,
            ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "air_cannon"));
    // Scope the replacement of vanilla hurt's shooter-to-victim knockback to this one damage call.
    private static final ThreadLocal<LivingEntity> HURTING = new ThreadLocal<>();
    private ItemStack weapon = ItemStack.EMPTY;
    private double distance;
    private int life;
    private HitResult muzzleObstruction;

    public AirProjectile(EntityType<? extends AirProjectile> type, Level level) { super(type, level); setNoGravity(true); }
    @Override protected void defineSynchedData() {}

    public static AirProjectile firedBy(ServerLevel level, Player player, ItemStack stack) {
        AirProjectile shot = new AirProjectile(GadgetRegistry.AIR_PROJECTILE.get(), level);
        shot.setOwner(player);
        shot.weapon = stack.copyWithCount(1);
        Vec3 eye = player.getEyePosition(), look = player.getLookAngle();
        double yaw = Math.toRadians(player.getYRot());
        double hand = player.getMainArm() == HumanoidArm.RIGHT ? 1 : -1;
        var gravity = dev.xiaoye.doraemon.gravitypaint.GravityManager.gravityOf(player);
        Vec3 side = dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil.toWorld(
                new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw)).scale(hand * MUZZLE_SIDE), gravity);
        Vec3 muzzle = eye.add(side).subtract(dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil.up(gravity).scale(MUZZLE_DOWN))
                .add(look.scale(MUZZLE_FORWARD));
        HitResult aim = shot.firstHit(eye, eye.add(look.scale(AIR_PROJECTILE_MAX_DISTANCE)));
        Vec3 destination = aim.getType() == HitResult.Type.MISS ? eye.add(look.scale(AIR_PROJECTILE_MAX_DISTANCE)) : aim.getLocation();
        HitResult obstruction = shot.firstHit(eye, muzzle);
        if (obstruction.getType() != HitResult.Type.MISS) {
            muzzle = obstruction.getLocation();
            shot.muzzleObstruction = obstruction;
        }
        shot.setPos(muzzle);
        Vec3 direction = destination.subtract(muzzle);
        shot.setDeltaMovement((direction.lengthSqr() < 1.0E-6 ? look : direction.normalize()).scale(AIR_PROJECTILE_SPEED));
        return shot;
    }

    public ItemStack weaponSnapshot() { return weapon.copy(); }
    public DamageSource airDamageSource() {
        return new DamageSource(level().registryAccess().registryOrThrow(Registries.DAMAGE_TYPE).getHolderOrThrow(DAMAGE_TYPE), this, getOwner());
    }
    public boolean legalTarget(Entity entity) {
        if (!(entity instanceof LivingEntity target) || entity == getOwner() || entity instanceof ArmorStand
                || !entity.isAlive() || entity.isSpectator() || !entity.isPickable() || target.isInvulnerableTo(airDamageSource())) return false;
        Entity shooter = getOwner();
        if (shooter == null || shooter.isAlliedTo(target) || target.isAlliedTo(shooter)) return false;
        if (shooter instanceof Player player) {
            var momotaroOwner = dev.xiaoye.doraemon.momotaro.MomotaroState.ownerUuid(target);
            if (momotaroOwner != null) {
                Player owner = level().getPlayerByUUID(momotaroOwner);
                if (player.getUUID().equals(momotaroOwner) || owner != null && (player.isAlliedTo(owner)
                        || !level().getServer().isPvpAllowed() || !player.canHarmPlayer(owner))) return false;
            }
            if (target instanceof Player other && (!level().getServer().isPvpAllowed() || !player.canHarmPlayer(other))) return false;
            if (target instanceof OwnableEntity pet && pet.getOwnerUUID() != null) {
                LivingEntity owner = pet.getOwner();
                if (player.getUUID().equals(pet.getOwnerUUID()) || owner != null && (player.isAlliedTo(owner)
                        || owner instanceof Player other && (!level().getServer().isPvpAllowed() || !player.canHarmPlayer(other)))) return false;
            }
        }
        return true;
    }

    /** Swept collision, including an entity whose box already contains the starting point. */
    private HitResult firstHit(Vec3 start, Vec3 end) {
        BlockHitResult block = level().clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, this) {
            @Override public VoxelShape getFluidShape(FluidState state, BlockGetter world, BlockPos pos) {
                return state.is(FluidTags.WATER) ? state.getShape(world, pos) : Shapes.empty();
            }
        });
        double nearest = start.distanceToSqr(block.getLocation());
        HitResult hit = block;
        for (Entity target : level().getEntities(this, new AABB(start, end).inflate(AIR_PROJECTILE_WIDTH / 2), this::legalTarget)) {
            AABB box = target.getBoundingBox().inflate(AIR_PROJECTILE_WIDTH / 2);
            Vec3 point = box.contains(start) ? start : box.clip(start, end).orElse(null);
            if (point != null && start.distanceToSqr(point) < nearest) {
                nearest = start.distanceToSqr(point);
                hit = new EntityHitResult(target, point);
            }
        }
        return hit;
    }

    @Override public void tick() {
        super.tick();
        if (++life > AIR_PROJECTILE_LIFE_TIME || distance >= AIR_PROJECTILE_MAX_DISTANCE) { discard(); return; }
        Vec3 start = position();
        Vec3 motion = getDeltaMovement();
        if (motion.lengthSqr() < 1.0E-8) { discard(); return; }
        Vec3 end = start.add(motion.normalize().scale(Math.min(motion.length(), AIR_PROJECTILE_MAX_DISTANCE - distance)));
        if (level().isClientSide) {
            for (int i = 0; i < 5; i++) {
                Vec3 p = start.lerp(end, i / 5.0);
                level().addParticle(ParticleTypes.END_ROD, p.x, p.y, p.z, 0, 0, 0);
            }
        } else {
            if (getOwner() == null || !level().hasChunkAt(blockPosition()) || !level().hasChunkAt(BlockPos.containing(end))) { discard(); return; }
            if (level().getFluidState(blockPosition()).is(FluidTags.WATER)) { burst(start, true, false); discard(); return; }
            HitResult hit = muzzleObstruction != null ? muzzleObstruction : firstHit(start, end);
            muzzleObstruction = null;
            if (hit.getType() != HitResult.Type.MISS && !ForgeEventFactory.onProjectileImpact(this, hit)) {
                setPos(hit.getLocation());
                if (hit instanceof EntityHitResult entityHit) hitTarget((LivingEntity) entityHit.getEntity());
                else burst(hit.getLocation(), level().getFluidState(((BlockHitResult) hit).getBlockPos()).is(FluidTags.WATER), false);
                discard();
                return;
            }
        }
        distance += start.distanceTo(end);
        setPos(end);
        updateRotation();
    }

    public float damageFor(LivingEntity target, boolean secondary) {
        float damage = AIR_CANNON_BASE_DAMAGE + EnchantmentHelper.getDamageBonus(weapon, target.getMobType());
        return damage * (secondary ? AIR_CANNON_SECONDARY_DAMAGE_MULTIPLIER : 1);
    }

    private void hitTarget(LivingEntity primary) {
        if (!legalTarget(primary)) return;
        Vec3 center = primary.getBoundingBox().getCenter();
        Vec3 push = getDeltaMovement().normalize();
        boolean accepted = damage(primary, push, false);
        if (accepted) {
            for (LivingEntity target : level().getEntitiesOfClass(LivingEntity.class, primary.getBoundingBox().inflate(AIR_CANNON_AOE_RADIUS),
                    target -> target != primary && legalTarget(target))) {
                // A body touching the blast sphere counts, even when its feet are outside it.
                AABB bounds = target.getBoundingBox();
                Vec3 nearest = new Vec3(Mth.clamp(center.x, bounds.minX, bounds.maxX),
                        Mth.clamp(center.y, bounds.minY, bounds.maxY), Mth.clamp(center.z, bounds.minZ, bounds.maxZ));
                if (nearest.distanceToSqr(center) > AIR_CANNON_AOE_RADIUS * AIR_CANNON_AOE_RADIUS) continue;
                Vec3 to = bounds.getCenter();
                if (level().clip(new ClipContext(center, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, this)).getType() != HitResult.Type.MISS) continue;
                Vec3 outward = to.subtract(center);
                damage(target, outward.horizontalDistanceSqr() < 1.0E-8 ? push : outward.normalize(), true);
            }
        }
        burst(center, false, accepted);
    }

    private boolean damage(LivingEntity target, Vec3 direction, boolean secondary) {
        LivingEntity previous = HURTING.get();
        boolean accepted;
        try { HURTING.set(target); accepted = target.hurt(airDamageSource(), damageFor(target, secondary)); }
        finally { if (previous == null) HURTING.remove(); else HURTING.set(previous); }
        if (!accepted) return false;
        int fire = EnchantmentHelper.getItemEnchantmentLevel(Enchantments.FIRE_ASPECT, weapon);
        if (fire > 0) target.setSecondsOnFire(fire * 4);
        if (getOwner() instanceof LivingEntity shooter) {
            weapon.getAllEnchantments().forEach((enchantment, level) -> {
                if (AirCannonItem.supports(enchantment)) enchantment.doPostAttack(shooter, target, level);
            });
        }
        double strength = AIR_CANNON_BASE_KNOCKBACK + 0.5 * EnchantmentHelper.getItemEnchantmentLevel(Enchantments.KNOCKBACK, weapon);
        if (secondary) strength *= AIR_CANNON_SECONDARY_KNOCKBACK_MULTIPLIER;
        if (direction.horizontalDistanceSqr() > 1.0E-8) target.knockback(strength, -direction.x, -direction.z);
        target.hurtMarked = true;
        return true;
    }

    private void burst(Vec3 center, boolean water, boolean area) {
        if (!(level() instanceof ServerLevel server)) return;
        if (water) { server.sendParticles(ParticleTypes.BUBBLE, center.x, center.y, center.z, 8, .12, .12, .12, .03); return; }
        int count = area ? 20 : 10;
        double radius = area ? AIR_CANNON_AOE_RADIUS : .2;
        for (int i = 0; i < count; i++) {
            double angle = 2 * Math.PI * i / count;
            server.sendParticles(ParticleTypes.CLOUD, center.x + Math.cos(angle) * radius, center.y, center.z + Math.sin(angle) * radius,
                    0, Math.cos(angle) * .1, .015, Math.sin(angle) * .1, 1);
        }
        server.playSound(null, center.x, center.y, center.z, SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, .35F, 1.6F);
    }

    @SubscribeEvent public static void replaceVanillaKnockback(LivingKnockBackEvent event) {
        if (HURTING.get() == event.getEntity()) event.setCanceled(true);
    }
    @SubscribeEvent public static void looting(LootingLevelEvent event) {
        if (event.getDamageSource() != null && event.getDamageSource().getDirectEntity() instanceof AirProjectile shot)
            event.setLootingLevel(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.MOB_LOOTING, shot.weapon));
    }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag); tag.put("Weapon", weapon.save(new CompoundTag())); tag.putDouble("Distance", distance); tag.putInt("Life", life);
        // An unresolved muzzle collision must never reload as a projectile beyond that obstruction.
        if (muzzleObstruction != null) tag.putInt("Life", AIR_PROJECTILE_LIFE_TIME);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag); weapon = ItemStack.of(tag.getCompound("Weapon")); distance = tag.getDouble("Distance"); life = tag.getInt("Life");
    }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
