package dev.xiaoye.doraemon.mixin;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(HumanoidModel.class)
public abstract class MantlePlayerPoseMixin {
 @Inject(method="setupAnim(Lnet/minecraft/world/entity/LivingEntity;FFFFF)V",at=@At("TAIL"))
 private void doraemon$mantleArm(LivingEntity entity,float walk,float amount,float age,float yaw,float pitch,CallbackInfo ci){
  dev.xiaoye.doraemon.client.hirarimantle.MantleClient.poseArms(entity,(HumanoidModel<?>)(Object)this);
 }
}
