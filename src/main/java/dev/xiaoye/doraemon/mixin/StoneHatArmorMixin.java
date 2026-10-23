package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.stonehat.StoneHatState;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.damagesource.DamageSource;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Player.class)
public abstract class StoneHatArmorMixin {
    @Inject(method = "hurtArmor", at = @At("HEAD"))
    private void doraemon$wearStoneHat(DamageSource source, float amount, CallbackInfo ci) {
        StoneHatState.damageArmor((Player) (Object) this, amount);
    }
}
