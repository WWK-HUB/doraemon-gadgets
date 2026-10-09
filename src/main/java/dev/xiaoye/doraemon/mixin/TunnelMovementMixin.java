package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.throughring.TunnelMovement;
import net.minecraft.world.entity.*;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Entity.class)
public abstract class TunnelMovementMixin {
    @Unique private Vec3 doraemon$before;
    @Inject(method="move",at=@At("HEAD"))
    private void doraemon$beforeMove(MoverType type,Vec3 movement,CallbackInfo ci) {
        Entity self=(Entity)(Object)this;doraemon$before=self.position();TunnelMovement.beforeMove(self,type,movement);
    }
    @Inject(method="move",at=@At("RETURN"))
    private void doraemon$afterMove(MoverType type,Vec3 movement,CallbackInfo ci) {
        if(doraemon$before!=null)TunnelMovement.observed((Entity)(Object)this,doraemon$before);
    }
}
