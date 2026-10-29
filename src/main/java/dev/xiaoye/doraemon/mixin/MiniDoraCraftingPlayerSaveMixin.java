package dev.xiaoye.doraemon.mixin;
import dev.xiaoye.doraemon.minidora.MiniDoraCrafting;
import net.minecraft.world.level.storage.PlayerDataStorage;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(PlayerDataStorage.class)
public abstract class MiniDoraCraftingPlayerSaveMixin {
 @Inject(method="save",at=@At("HEAD"))
 private void doraemon$miniGrid(Player player,CallbackInfo ci){if(player instanceof ServerPlayer server)MiniDoraCrafting.mirror(server);}
}
