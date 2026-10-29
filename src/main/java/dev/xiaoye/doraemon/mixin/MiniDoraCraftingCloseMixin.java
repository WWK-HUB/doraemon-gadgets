package dev.xiaoye.doraemon.mixin;
import dev.xiaoye.doraemon.minidora.MiniDoraCrafting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin({CraftingMenu.class,InventoryMenu.class})
public abstract class MiniDoraCraftingCloseMixin {
 @Inject(method="removed",at=@At("HEAD"))
 private void doraemon$miniClose(Player player,CallbackInfo ci){if(player instanceof ServerPlayer server)MiniDoraCrafting.close((AbstractContainerMenu)(Object)this,server);}
}
