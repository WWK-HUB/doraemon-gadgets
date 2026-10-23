package dev.xiaoye.doraemon.takecopter;

import net.minecraft.world.entity.player.Player;

public final class FlightConditions {
    public static boolean canThrust(Player player) {
        return TakeCopterData.isEquipped(player) && player.isAlive() && !player.isSpectator()
                && !player.getAbilities().flying && !player.isPassenger() && !player.isSleeping()
                && !player.isInWaterOrBubble() && !player.isInLava() && !player.isFallFlying()
                && !player.onClimbable() && !dev.xiaoye.doraemon.shockgun.ShockState.isShocked(player);
    }
    private FlightConditions() {}
}
