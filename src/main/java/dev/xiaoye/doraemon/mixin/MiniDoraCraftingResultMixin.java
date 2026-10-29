package dev.xiaoye.doraemon.mixin;
import dev.xiaoye.doraemon.minidora.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.RecipeType;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(ResultSlot.class)
public abstract class MiniDoraCraftingResultMixin {
 @Shadow @Final private CraftingContainer craftSlots;
 @Unique private MiniDoraMaintenanceRecipe.Change doraemon$miniChange;
 @Inject(method="onTake",at=@At("HEAD"))
 private void doraemon$miniPrepare(Player player,ItemStack stack,CallbackInfo ci){
  doraemon$miniChange=null;
  if(player instanceof ServerPlayer server&&MiniDoraCrafting.inClick(server)){
   var recipe=player.level().getRecipeManager().getRecipeFor(RecipeType.CRAFTING,craftSlots,player.level()).orElse(null);
   if(recipe instanceof MiniDoraMaintenanceRecipe maintenance)doraemon$miniChange=maintenance.change(craftSlots,player.level());
  }
 }
 @Inject(method="onTake",at=@At("TAIL"))
 private void doraemon$miniFinish(Player player,ItemStack stack,CallbackInfo ci){
  if(player instanceof ServerPlayer server)MiniDoraCrafting.finish(server,doraemon$miniChange);doraemon$miniChange=null;
 }
}
