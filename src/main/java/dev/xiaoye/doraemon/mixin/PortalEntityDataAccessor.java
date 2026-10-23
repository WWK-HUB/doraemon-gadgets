package dev.xiaoye.doraemon.mixin;

import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import net.minecraft.network.syncher.SynchedEntityData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Remote observers need a full snapshot, including fields that have returned to their default value. */
@Mixin(SynchedEntityData.class)
public interface PortalEntityDataAccessor {
    @Accessor("itemsById") Int2ObjectMap<SynchedEntityData.DataItem<?>> doraemon$portalItems();
}
