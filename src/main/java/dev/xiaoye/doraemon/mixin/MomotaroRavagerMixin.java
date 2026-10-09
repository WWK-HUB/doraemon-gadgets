package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.momotaro.MomotaroMount;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Ravager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Ravager.class)
public abstract class MomotaroRavagerMixin {
    @Inject(method = "getControllingPassenger", at = @At("HEAD"), cancellable = true)
    private void doraemon$useServerRiderInput(CallbackInfoReturnable<LivingEntity> cir) {
        // 原版只实现了掠夺者 AI 骑手；返回玩家会误入没有输入实现的客户端骑乘分支。
        if (!((Entity)(Object)this).getType().is(dev.xiaoye.doraemon.compat.CompatTags.NATIVE_RIDING)
                && MomotaroMount.rider((Entity) (Object) this) != null) cir.setReturnValue(null);
    }
}
