package dev.xiaoye.doraemon.bag;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import dev.xiaoye.doraemon.equipment.GadgetEquipment;

/**
 * One concrete place a bag lives. Direct bags are the live inventory stacks, so a
 * mutation is already the change; installed bags are nested inside a chestplate and
 * must be deserialised and written back.
 */
public interface BagSource {
    /** The bag stack to read or mutate. Fresh copy per call for installed bags. */
    ItemStack bag();

    /** Persists a stack previously returned by {@link #bag()}. */
    void commit(ItemStack bag);

    static BagSource direct(ItemStack stack) {
        return new Direct(stack);
    }

    static BagSource installed(ItemStack chestplate) {
        return new Installed(chestplate);
    }

    static BagSource accessory(GadgetEquipment.Equipped equipped) {
        return new BagSource() {
            @Override public ItemStack bag() { return equipped.stack(); }
            @Override public void commit(ItemStack bag) { equipped.commit().accept(bag); }
        };
    }

    final class Direct implements BagSource {
        private final ItemStack stack;
        private Direct(ItemStack stack) { this.stack = stack; }
        @Override public ItemStack bag() { return stack; }
        @Override public void commit(ItemStack bag) { }
    }

    final class Installed implements BagSource {
        private final ItemStack chestplate;
        private Installed(ItemStack chestplate) { this.chestplate = chestplate; }
        @Override public ItemStack bag() { return BagData.installedBag(chestplate); }
        @Override public void commit(ItemStack bag) {
            if (bag.isEmpty() || !BagData.hasInstalledBag(chestplate)) return;
            chestplate.getOrCreateTag().put(BagData.INSTALLED_KEY, bag.save(new CompoundTag()));
        }
    }
}
