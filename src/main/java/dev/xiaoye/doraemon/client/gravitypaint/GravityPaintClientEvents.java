package dev.xiaoye.doraemon.client.gravitypaint;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 客户端表现的全部挂载点：摄像机滚转、第三人称姿态、品红覆盖层，以及缓存的生命周期。
 * 这些钩子在普通重力下不改变任何东西。
 */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT)
public final class GravityPaintClientEvents {
    /** 摄像机滚转：让当前主观地面始终位于画面下方。 */
    @SubscribeEvent public static void camera(ViewportEvent.ComputeCameraAngles event) {
        GravityPaintClient.frame();
        GravityPaintClient.cameraAngles(event);
    }

    /** 第三人称玩家模型：相对当前主观地面站立，手持物与护甲自动跟随同一套姿态。 */
    @SubscribeEvent public static void playerModel(RenderPlayerEvent.Pre event) {
        GravityPaintClient.rotatePlayerPose(event.getEntity(), event.getPoseStack());
    }

    @SubscribeEvent public static void stage(RenderLevelStageEvent event) {
        GravityPaintRenderer.render(event);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) GravityPaintClient.tick(Minecraft.getInstance());
    }

    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) GravityPaintClient.forget(event.getEntity());
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        GravityPaintClient.clear();
    }

    private GravityPaintClientEvents() {}
}
