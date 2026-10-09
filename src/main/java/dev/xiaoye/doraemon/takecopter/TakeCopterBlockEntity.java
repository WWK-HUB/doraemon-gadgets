package dev.xiaoye.doraemon.takecopter;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Keeps custom names/other item NBT when placing and recovering. No ticking. */
public final class TakeCopterBlockEntity extends BlockEntity {
    private ItemStack stored = ItemStack.EMPTY;
    public TakeCopterBlockEntity(BlockPos pos, BlockState state) {
        super(GadgetRegistry.TAKE_COPTER_ENTITY.get(), pos, state);
    }
    public void store(ItemStack stack) { stored = stack.copyWithCount(1); setChanged(); }
    public ItemStack item() { return stored.isEmpty() ? GadgetRegistry.TAKE_COPTER.get().getDefaultInstance() : stored.copy(); }
    @Override protected void saveAdditional(CompoundTag tag) { super.saveAdditional(tag); tag.put("Item", item().save(new CompoundTag())); }
    @Override public void load(CompoundTag tag) { super.load(tag); stored = ItemStack.of(tag.getCompound("Item")); }
}
