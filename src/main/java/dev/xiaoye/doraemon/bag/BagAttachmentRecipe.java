package dev.xiaoye.doraemon.bag;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.Tags;

/** Preview copies only; vanilla ResultSlot owns consumption and remainder delivery. */
public final class BagAttachmentRecipe extends CustomRecipe {
    private final boolean removing;
    private record Inputs(int chest, int extra) {}
    public BagAttachmentRecipe(ResourceLocation id, CraftingBookCategory category, boolean removing) {
        super(id, category); this.removing = removing;
    }
    private Inputs inputs(CraftingContainer grid) {
        int chest = -1, extra = -1;
        for (int i = 0; i < grid.getContainerSize(); i++) {
            ItemStack stack = grid.getItem(i);
            if (stack.isEmpty()) continue;
            if (chest < 0 && BagData.canModify(stack)) chest = i;
            else if (extra < 0 && (removing ? stack.is(Tags.Items.SHEARS) : BagData.isBag(stack))) extra = i;
            else return null;
        }
        if (chest < 0 || !removing && extra < 0) return null;
        if (BagData.hasInstalledBag(grid.getItem(chest)) != removing) return null;
        return new Inputs(chest, extra);
    }
    @Override public boolean matches(CraftingContainer grid, Level level) { return inputs(grid) != null; }
    @Override public ItemStack assemble(CraftingContainer grid, RegistryAccess registry) {
        Inputs inputs = inputs(grid);
        if (inputs == null) return ItemStack.EMPTY;
        ItemStack result = grid.getItem(inputs.chest()).copyWithCount(1);
        if (removing) BagData.uninstall(result);
        else BagData.install(result, grid.getItem(inputs.extra()).copyWithCount(1));
        return result;
    }
    @Override public NonNullList<ItemStack> getRemainingItems(CraftingContainer grid) {
        var remaining = NonNullList.withSize(grid.getContainerSize(), ItemStack.EMPTY);
        Inputs inputs = inputs(grid);
        if (inputs != null && removing) {
            remaining.set(inputs.chest(), BagData.uninstall(grid.getItem(inputs.chest()).copyWithCount(1)));
            if (inputs.extra() >= 0) remaining.set(inputs.extra(), grid.getItem(inputs.extra()).copyWithCount(1));
        }
        return remaining;
    }
    @Override public boolean canCraftInDimensions(int width, int height) { return width * height >= 2; }
    @Override public RecipeSerializer<?> getSerializer() {
        return removing ? GadgetRegistry.BAG_ATTACHMENT_REMOVE.get() : GadgetRegistry.BAG_ATTACHMENT_INSTALL.get();
    }
}
