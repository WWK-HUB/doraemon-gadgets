package dev.xiaoye.doraemon.client.minidora;

import dev.xiaoye.doraemon.minidora.MiniDoraEntity;
import net.minecraft.client.player.LocalPlayer;

/** Night-vision-style visual assistance only: no real light blocks, potion effects or saved gamma changes. */
public final class MiniDoraClient {
    public static boolean hasLamp(LocalPlayer player){
        return !player.level().getEntitiesOfClass(MiniDoraEntity.class,player.getBoundingBox().inflate(dev.xiaoye.doraemon.minidora.MiniDoraTuning.LIGHT_RADIUS),
                robot->robot.lit()&&!robot.isRemoved()&&player.distanceToSqr(robot)<=dev.xiaoye.doraemon.minidora.MiniDoraTuning.LIGHT_RADIUS*dev.xiaoye.doraemon.minidora.MiniDoraTuning.LIGHT_RADIUS).isEmpty();
    }
    private MiniDoraClient(){}
}
