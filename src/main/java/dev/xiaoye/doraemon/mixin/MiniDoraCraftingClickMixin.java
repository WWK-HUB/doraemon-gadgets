package dev.xiaoye.doraemon.mixin;
import dev.xiaoye.doraemon.minidora.MiniDoraCrafting;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(AbstractContainerMenu.class)
public abstract class MiniDoraCraftingClickMixin {
 @Inject(method="clicked",at=@At("HEAD"),cancellable=true)
 private void doraemon$miniCraft(int slot,int button,ClickType type,Player player,CallbackInfo ci){
  var menu=(AbstractContainerMenu)(Object)this;
  if(player instanceof ServerPlayer server&&MiniDoraCrafting.handles(menu,slot,button,type,server)){
   MiniDoraCrafting.click(menu,slot,button,type,server);ci.cancel();
  }
 }
}
