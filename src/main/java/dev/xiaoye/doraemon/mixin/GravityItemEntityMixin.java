package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.gravitypaint.GravityManager;
import net.minecraft.world.entity.item.ItemEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** 掉落物主观重力的入口：重力油漆状态下换成主观坐标系的 tick。 */
@Mixin(ItemEntity.class)
public abstract class GravityItemEntityMixin {
    @Inject(method = "tick", at = @At("HEAD"), cancellable = true)
    private void doraemon$gravityTick(CallbackInfo ci) {
        if (GravityManager.itemTick((ItemEntity) (Object) this)) ci.cancel();
    }
}
