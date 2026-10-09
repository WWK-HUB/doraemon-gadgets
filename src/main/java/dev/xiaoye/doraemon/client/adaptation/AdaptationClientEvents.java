package dev.xiaoye.doraemon.client.adaptation;

import com.mojang.blaze3d.shaders.FogShape;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.adaptationlight.EnvironmentalAdaptation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderBlockScreenEffectEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 环境适应的客户端视觉，全部挂在原版的雾渲染钩子上，每帧按当前状态现算：
 * <ul>
 *   <li>水、岩浆、细雪：把可视距离恢复到接近陆地，只留很淡的色调；</li>
 *   <li>黑暗：抑制 Darkness 的雾收缩（人为的失明 Blindness 保留原版处理）；</li>
 *   <li>亮度本身由 {@code LightTextureAdaptationMixin} 借用原版夜视通道处理，不改 Gamma、不改实际光照。</li>
 * </ul>
 * 判断只看本地玩家，所以照别人不会改变自己的画面，别人也不会看到我们的清晰视野。
 * Buff 一结束这些钩子就不再改动任何东西，视觉立即回到原版。
 */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT)
public final class AdaptationClientEvents {
    /** 水下的极浅青色调，只留一点「我在水里」的提示。 */
    private static final float[] WATER_TINT = {0.78F, 0.92F, 0.98F};
    /** 岩浆里的淡暖色，避免整屏橙色。 */
    private static final float[] LAVA_TINT = {0.96F, 0.74F, 0.50F};
    /** 色调混合比例：保留一部分原本的流体颜色。 */
    private static final float TINT_BLEND = 0.72F;

    private static boolean adapted() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && EnvironmentalAdaptation.isAdapted(mc.player);
    }

    @SubscribeEvent public static void fog(ViewportEvent.RenderFog event) {
        if (!adapted() || !(event.getCamera().getEntity() instanceof LocalPlayer)) return;
        boolean clear = switch (event.getType()) {
            // 水里、岩浆里、细雪里都按陆地的可视距离来，不再有雾墙。
            case WATER, LAVA, POWDER_SNOW -> true;
            // 空气里只有环境感知型的 Darkness 需要抑制，其他原版雾（含失明）保持不动。
            case NONE -> darknessFog();
        };
        if (!clear) return;
        float far = event.getRenderer().getRenderDistance();
        if (event.getMode() == FogRenderer.FogMode.FOG_SKY) {
            event.setNearPlaneDistance(0.0F);
            event.setFarPlaneDistance(far);
        } else {
            // 和原版陆地雾同一条公式：只有最远处一小段有雾，中间完全通透。
            float distance = Math.max(far, 32.0F);
            event.setNearPlaneDistance(distance - Mth.clamp(distance / 10.0F, 4.0F, 64.0F));
            event.setFarPlaneDistance(distance);
        }
        event.setFogShape(FogShape.CYLINDER);
        // Forge 只在事件被取消时才会应用上面这几个新的雾距离。
        event.setCanceled(true);
    }

    @SubscribeEvent public static void fogColor(ViewportEvent.ComputeFogColor event) {
        if (!adapted() || !(event.getCamera().getEntity() instanceof LocalPlayer)) return;
        switch (event.getCamera().getFluidInCamera()) {
            case WATER -> tint(event, WATER_TINT);
            case LAVA -> tint(event, LAVA_TINT);
            default -> { }
        }
    }

    /** 水下那层原版蓝色覆盖贴图（underwater.png）在适应期间去掉。 */
    @SubscribeEvent public static void overlay(RenderBlockScreenEffectEvent event) {
        if (event.getOverlayType() != RenderBlockScreenEffectEvent.OverlayType.WATER) return;
        if (!adapted() || !(event.getPlayer() instanceof LocalPlayer)) return;
        event.setCanceled(true);
    }

    /** 只处理 Darkness：有 Blindness 时原版优先，第一版不免疫人为失明。 */
    private static boolean darknessFog() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.hasEffect(MobEffects.DARKNESS)) return false;
        return !mc.player.hasEffect(MobEffects.BLINDNESS);
    }

    private static void tint(ViewportEvent.ComputeFogColor event, float[] target) {
        event.setRed(Mth.lerp(TINT_BLEND, event.getRed(), target[0]));
        event.setGreen(Mth.lerp(TINT_BLEND, event.getGreen(), target[1]));
        event.setBlue(Mth.lerp(TINT_BLEND, event.getBlue(), target[2]));
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) AdaptationClient.tick(Minecraft.getInstance());
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        AdaptationClient.clear();
    }

    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) AdaptationClient.forget(event.getEntity().getId());
    }

    private AdaptationClientEvents() {}
}
