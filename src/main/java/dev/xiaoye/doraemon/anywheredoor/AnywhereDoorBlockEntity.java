package dev.xiaoye.doraemon.anywheredoor;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import java.util.UUID;

/** Only the lower half owns data. Item NBT never contains a pair or waypoint database. */
public final class AnywhereDoorBlockEntity extends BlockEntity {
    public static final String BINDING = "doraemon_gadgets:waypoint";
    public UUID doorId = UUID.randomUUID();
    public UUID owner, binding, pairId;
    public BlockPos peerPos;
    public String peerDimension = "";
    // Transient guard: a captured BE passed to the loot pipeline cannot refund a system deletion.
    public boolean suppressDrop;
    public boolean refundOnRemoval;
    public AnywhereDoorBlockEntity(BlockPos pos, BlockState state) {
        super(GadgetRegistry.ANYWHERE_DOOR_ENTITY.get(), pos, state);
    }
    public void placed(UUID player, ItemStack stack) {
        owner = player;
        binding = stack.hasTag() && stack.getTag().hasUUID(BINDING) ? stack.getTag().getUUID(BINDING) : null;
        setChanged();
    }
    public ItemStack item() {
        ItemStack stack = GadgetRegistry.ANYWHERE_DOOR.get().getDefaultInstance();
        if (binding != null) stack.getOrCreateTag().putUUID(BINDING, binding);
        return stack;
    }
    public void clearPair() { pairId = null; peerPos = null; peerDimension = ""; setChanged(); DoorPairService.setOpen(this,false); }
    @Override protected void saveAdditional(CompoundTag tag) {
        super.saveAdditional(tag);
        tag.putUUID("DoorId", doorId);
        if (owner != null) tag.putUUID("Owner", owner);
        if (binding != null) tag.putUUID("Binding", binding);
        if (pairId != null && peerPos != null) {
            tag.putUUID("PairId", pairId); tag.putLong("PeerPos", peerPos.asLong()); tag.putString("PeerDimension", peerDimension);
        }
    }
    @Override public void load(CompoundTag tag) {
        super.load(tag);
        doorId = tag.hasUUID("DoorId") ? tag.getUUID("DoorId") : UUID.randomUUID();
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        binding = tag.hasUUID("Binding") ? tag.getUUID("Binding") : null;
        pairId = tag.hasUUID("PairId") ? tag.getUUID("PairId") : null;
        peerPos = pairId != null ? BlockPos.of(tag.getLong("PeerPos")) : null;
        peerDimension = tag.getString("PeerDimension");
    }
}
