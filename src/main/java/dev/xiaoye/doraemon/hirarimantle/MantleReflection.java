package dev.xiaoye.doraemon.hirarimantle;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.mixin.MantleArrowAccessor;
import dev.xiaoye.doraemon.mixin.MantleProjectileAccessor;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.phys.Vec3;

public final class MantleReflection {
    public static final String DATA = "doraemon_gadgets:mantle_reflection";
    public static final TagKey<EntityType<?>> DENY = tag("mantle_reflect_deny");
    public static final TagKey<EntityType<?>> ALLOW = tag("mantle_reflect_allow");
    public static final TagKey<EntityType<?>> NO_SIDE_PUSH = tag("mantle_side_push_immune");
    private static TagKey<EntityType<?>> tag(String name) {
        return TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, name));
    }

    /** Standard arrow subclasses are supported. Unknown homing/energy/thrown entities require opt-in. */
    public static boolean standard(Projectile shot) {
        return shot instanceof AbstractArrow || shot.getClass() == LargeFireball.class || shot.getClass() == SmallFireball.class
                || shot.getClass() == ThrownPotion.class || shot.getClass() == Snowball.class || shot.getClass() == ThrownEgg.class
                || shot.getType().is(ALLOW);
    }

    public static Vec3 returningVelocity(Projectile shot, Player defender) {
        Entity owner = shot.getOwner();
        Vec3 direction = owner != null && owner != defender && owner.isAlive() && !owner.isRemoved()
                && owner.level() == shot.level() ? owner.getBoundingBox().getCenter().subtract(shot.position())
                : shot.getDeltaMovement().scale(-1);
        // A near-zero or degenerate target never produces NaN or an unbounded acceleration.
        if (direction.lengthSqr() < 1.0E-8) direction = defender.getLookAngle();
        return direction.normalize().scale(Math.min(shot.getDeltaMovement().length(), 4));
    }

    public static boolean reflect(Projectile shot, Player defender, Vec3 velocity) {
        if (shot.isRemoved() || velocity.lengthSqr() < 1.0E-8 || !Double.isFinite(velocity.lengthSqr())) return false;
        if (shot instanceof ThrownTrident && !shot.getPersistentData().getCompound(DATA).hasUUID("ReturnOwner")) {
            var owner = ((MantleProjectileAccessor)shot).doraemon$ownerUuid();
            if (owner != null) data(shot).putUUID("ReturnOwner", owner);
        }
        var pickup = shot instanceof AbstractArrow arrow ? arrow.pickup : null;
        shot.setOwner(defender);
        // setOwner(Player) can change pickup policy; reflection must preserve creative/non-pickup tridents.
        if (shot instanceof AbstractArrow arrow) {
            arrow.pickup = pickup;
            ((MantleArrowAccessor) arrow).doraemon$resetPiercedEntities();
            ((MantleArrowAccessor) arrow).doraemon$ignoredEntities().clear();
        }
        ((MantleProjectileAccessor) shot).doraemon$setLeftOwner(true);
        shot.setDeltaMovement(velocity);
        if (shot instanceof AbstractHurtingProjectile fireball) {
            Vec3 power = velocity.normalize().scale(.1);
            fireball.xPower = power.x; fireball.yPower = power.y; fireball.zPower = power.z;
        }
        shot.hasImpulse = true;
        return true;
    }

    public static CompoundTag data(Projectile shot) {
        CompoundTag persistent = shot.getPersistentData();
        if (!persistent.contains(DATA)) persistent.put(DATA, new CompoundTag());
        return persistent.getCompound(DATA);
    }
    public static void mark(Projectile shot, Player defender, Entity originalOwner) {
        CompoundTag data = data(shot);
        data.putInt("Reflections", data.getInt("Reflections") + 1);
        if (!data.hasUUID("OriginalOwner") && originalOwner != null) {
            data.putUUID("OriginalOwner", originalOwner.getUUID());
            data.putBoolean("OriginalPlayer", originalOwner instanceof Player);
        }
        data.putUUID("Reflector", defender.getUUID());
        data.putLong("At", shot.level().getGameTime());
        // One velocity update per accepted reflection; vanilla tracking continues position updates.
        if (shot.level() instanceof ServerLevel level) {
            // Vanilla's velocity packet omits fireball acceleration, which would keep clients curving the old way.
            if (shot instanceof AbstractHurtingProjectile fireball)
                dev.xiaoye.doraemon.network.MantleNetwork.redirect(fireball);
            else level.getChunkSource().broadcast(shot, new ClientboundSetEntityMotionPacket(shot));
        }
    }
    public static boolean recentlyReflected(Projectile shot) {
        CompoundTag data = shot.getPersistentData().getCompound(DATA);
        return data.hasUUID("Reflector") && data.getLong("At") == shot.level().getGameTime();
    }
    public static int revision(Projectile shot) { return shot.getPersistentData().getCompound(DATA).getInt("Reflections"); }
    public static boolean protectedFrom(Projectile shot, Entity target) {
        CompoundTag data = shot.getPersistentData().getCompound(DATA);
        long age = shot.level().getGameTime() - data.getLong("At");
        return data.hasUUID("Reflector") && target.getUUID().equals(data.getUUID("Reflector")) && age >= 0 && age < 3;
    }
    public static void restoreTridentOwner(ThrownTrident trident) {
        CompoundTag data = trident.getPersistentData().getCompound(DATA);
        if (!data.hasUUID("ReturnOwner") || !(trident.level() instanceof ServerLevel level)) return;
        Entity owner = level.getEntity(data.getUUID("ReturnOwner"));
        // Keep the UUID even across unload/death. setOwner(null) does not clear vanilla's cached owner.
        var pickup = trident.pickup;
        var access = (MantleProjectileAccessor)trident;
        access.doraemon$setOwnerUuid(data.getUUID("ReturnOwner"));
        access.doraemon$setCachedOwner(owner);
        trident.pickup = pickup;
        data.remove("ReturnOwner");
    }
    private MantleReflection() {}
}
