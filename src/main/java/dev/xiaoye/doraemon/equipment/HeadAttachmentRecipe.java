package dev.xiaoye.doraemon.equipment;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.NonNullList;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.Tags;

/** Copy the whole helmet, including ForgeCaps. Only taking the result consumes inputs. */
public final class HeadAttachmentRecipe extends CustomRecipe {
    private final boolean removing;
    private record Inputs(int head, int tool) {}
    public HeadAttachmentRecipe(ResourceLocation id, CraftingBookCategory category, boolean removing) {
        super(id, category); this.removing = removing;
    }

    private Inputs inputs(CraftingContainer grid) {
        int head = -1, tool = -1;
        for (int i = 0; i < grid.getContainerSize(); i++) {
            ItemStack stack = grid.getItem(i);
            if (stack.isEmpty()) continue;
            if (HeadAttachments.isHeadEquipment(stack) && head < 0 && HeadAttachments.canModify(stack)) head = i;
            else if (tool < 0 && (removing ? stack.is(Tags.Items.SHEARS) : HeadAttachments.Type.of(stack) != null)) tool = i;
            else return null;
        }
        if (head < 0 || tool < 0) return null;
        ItemStack helmet = grid.getItem(head);
        if (removing ? HeadAttachments.last(helmet) == null
                : HeadAttachments.has(helmet, HeadAttachments.Type.of(grid.getItem(tool)))) return null;
        return new Inputs(head, tool);
    }

    @Override public boolean matches(CraftingContainer grid, Level level) { return inputs(grid) != null; }
    @Override public ItemStack assemble(CraftingContainer grid, RegistryAccess registry) {
        Inputs inputs = inputs(grid);
        if (inputs == null) return ItemStack.EMPTY;
        ItemStack result = grid.getItem(inputs.head()).copyWithCount(1);
        if (removing) HeadAttachments.remove(result, HeadAttachments.last(result));
        else HeadAttachments.install(result, grid.getItem(inputs.tool()).copyWithCount(1));
        return result;
    }

    @Override public NonNullList<ItemStack> getRemainingItems(CraftingContainer grid) {
        NonNullList<ItemStack> remaining = NonNullList.withSize(grid.getContainerSize(), ItemStack.EMPTY);
        Inputs inputs = inputs(grid);
        if (inputs == null || !removing) return remaining;
        ItemStack helmet = grid.getItem(inputs.head()).copyWithCount(1);
        remaining.set(inputs.head(), HeadAttachments.remove(helmet, HeadAttachments.last(helmet)));
        ItemStack shears = grid.getItem(inputs.tool()).copyWithCount(1);
        if (!shears.isDamageableItem() || !shears.hurt(1, RandomSource.create(), null)) remaining.set(inputs.tool(), shears);
        return remaining;
    }
    @Override public boolean canCraftInDimensions(int width, int height) { return width * height >= 2; }
    @Override public RecipeSerializer<?> getSerializer() {
        return removing ? GadgetRegistry.HEAD_ATTACHMENT_REMOVE.get() : GadgetRegistry.HEAD_ATTACHMENT_INSTALL.get();
    }
}
