package dev.xiaoye.doraemon.mixin;

import net.minecraft.client.Camera;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** 让摄像机在主观眼睛位置重新计算第三人称的防穿墙距离。 */
@Mixin(Camera.class)
public interface GravityCameraAccessor {
    @Invoker("setPosition") void doraemon$setPosition(double x, double y, double z);

    @Invoker("setRotation") void doraemon$setRotation(float yaw, float pitch);

    @Invoker("getMaxZoom") double doraemon$getMaxZoom(double desired);

    @Invoker("move") void doraemon$move(double distance, double vertical, double horizontal);

    @Accessor("eyeHeight") float doraemon$getEyeHeight();

    @Accessor("eyeHeightOld") float doraemon$getEyeHeightOld();
}
