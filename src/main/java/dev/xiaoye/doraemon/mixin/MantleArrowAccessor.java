package dev.xiaoye.doraemon.mixin;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import net.minecraft.world.entity.projectile.AbstractArrow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(AbstractArrow.class)
public interface MantleArrowAccessor {
    @Accessor(value = "ignoredEntities", remap = false) IntOpenHashSet doraemon$ignoredEntities();
    @Invoker("resetPiercedEntities") void doraemon$resetPiercedEntities();
}
