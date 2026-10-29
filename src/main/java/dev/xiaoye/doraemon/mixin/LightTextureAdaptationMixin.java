package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.adaptationlight.EnvironmentalAdaptation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * 环境适应的黑暗视觉：借用原版夜视那一档亮度，只影响本地玩家的光照贴图。
 * <p>
 * 不改 Options 的 Gamma，不放置光源，也不改服务器上的实际光照等级：
 * 服务器照常按 Light Level 0 计算，只是拥有环境适应的玩家自己看得清。
 * Buff 一结束这两个钩子就不再生效，画面立刻回到原版。
 */
@Mixin(LightTexture.class)
public abstract class LightTextureAdaptationMixin {
    /**
     * 原版只有身上夜视时才走夜视亮度分支；适应期间把这一分支也打开。
     * 处理方法是实例方法，因为注入目标是实例方法 updateLightTexture。
     */
    @Redirect(method = "updateLightTexture", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;hasEffect(Lnet/minecraft/world/effect/MobEffect;)Z", ordinal = 0))
    private boolean doraemon$adaptedUsesNightVisionBranch(LocalPlayer player, MobEffect effect) {
        return player.hasEffect(effect) || EnvironmentalAdaptation.isAdapted(player)
                || dev.xiaoye.doraemon.client.minidora.MiniDoraClient.hasLamp(player);
    }

    /** 真正喝了夜视药水时照旧按原版淡入淡出，只有仅靠适应灯时才给满亮度。 */
    @Redirect(method = "updateLightTexture", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/GameRenderer;getNightVisionScale(Lnet/minecraft/world/entity/LivingEntity;F)F"))
    private float doraemon$adaptedNightVisionScale(LivingEntity entity, float partialTick) {
        if (entity.hasEffect(MobEffects.NIGHT_VISION)) return GameRenderer.getNightVisionScale(entity, partialTick);
        return 1.0F;
    }
}
