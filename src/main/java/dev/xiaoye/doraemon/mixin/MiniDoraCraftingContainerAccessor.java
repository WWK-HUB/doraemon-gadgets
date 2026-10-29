package dev.xiaoye.doraemon.mixin;
import net.minecraft.world.inventory.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
@Mixin(TransientCraftingContainer.class)
public interface MiniDoraCraftingContainerAccessor {
 @Accessor("menu") AbstractContainerMenu doraemon$miniCraftMenu();
}
