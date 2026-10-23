package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.hirarimantle.MantleDefense;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerGamePacketListenerImpl.class)
public abstract class MantleInventoryPacketMixin {
    @Shadow public ServerPlayer player;
    @Inject(method = "handleSetCarriedItem", at = @At("TAIL"))
    private void doraemon$slotChanged(ServerboundSetCarriedItemPacket packet, CallbackInfo ci) { MantleDefense.equipmentChanged(player); }
    @Inject(method = "handlePlayerAction", at = @At("TAIL"))
    private void doraemon$handChanged(ServerboundPlayerActionPacket packet, CallbackInfo ci) { MantleDefense.equipmentChanged(player); }
}
