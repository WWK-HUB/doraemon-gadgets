package dev.xiaoye.doraemon.mixin;

import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.Entity;
import java.util.UUID;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Projectile.class)
public interface MantleProjectileAccessor {
    @Accessor("leftOwner") void doraemon$setLeftOwner(boolean value);
    @Accessor("ownerUUID") UUID doraemon$ownerUuid();
    @Accessor("ownerUUID") void doraemon$setOwnerUuid(UUID value);
    @Accessor("cachedOwner") void doraemon$setCachedOwner(Entity value);
}
