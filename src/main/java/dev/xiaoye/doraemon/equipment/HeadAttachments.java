package dev.xiaoye.doraemon.equipment;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import java.util.HashSet;
import java.util.function.Supplier;

/** Versioned, ordered attachments on the original head stack. Reads never migrate data. */
public final class HeadAttachments {
    public static final String KEY = "doraemon_gadgets:head_attachments";
    public enum Type {
        TAKE_COPTER("take_copter", "doraemon_gadgets:take_copter", () -> GadgetRegistry.TAKE_COPTER.get()),
        STONE_HAT("stone_hat", "doraemon_gadgets:stone_hat", () -> GadgetRegistry.STONE_HAT.get());
        public final String id;
        public final String legacyKey;
        private final Supplier<Item> item;
        Type(String id, String legacyKey, Supplier<Item> item) {
            this.id = id; this.legacyKey = legacyKey; this.item = item;
        }
        public Item item() { return item.get(); }
        public static Type of(ItemStack stack) {
            for (Type type : values()) if (stack.is(type.item())) return type;
            return null;
        }
        private static Type named(String id) {
            for (Type type : values()) if (type.id.equals(id)) return type;
            return null;
        }
    }

    public static boolean isHeadEquipment(ItemStack stack) {
        return !stack.isEmpty() && Type.of(stack) == null
                && Mob.getEquipmentSlotForItem(stack) == EquipmentSlot.HEAD;
    }

    /** Unknown schemas or damaged attachment payloads are preserved and refuse mutations. */
    public static boolean canModify(ItemStack head) {
        if (!isHeadEquipment(head) || head.getCount() != 1) return false;
        CompoundTag root = head.getTag();
        if (root == null) return true;
        var found = new HashSet<Type>();
        if (root.contains(KEY)) {
            if (!root.contains(KEY, Tag.TAG_COMPOUND)) return false;
            CompoundTag data = root.getCompound(KEY);
            if (data.getInt("version") != 1 || !data.contains("entries", Tag.TAG_LIST)) return false;
            ListTag entries = data.getList("entries", Tag.TAG_COMPOUND);
            if (entries.size() != ((ListTag)data.get("entries")).size()) return false;
            for (Tag tag : entries) {
                CompoundTag entry = (CompoundTag)tag;
                Type type = Type.named(entry.getString("type"));
                if (type == null || !found.add(type) || !entry.contains("stack", Tag.TAG_COMPOUND)
                        || !validStack(entry.getCompound("stack"), type)) return false;
            }
        }
        for (Type type : Type.values()) {
            if (root.contains(type.legacyKey) && (!root.contains(type.legacyKey, Tag.TAG_COMPOUND)
                    || found.contains(type) || !validStack(root.getCompound(type.legacyKey), type))) return false;
        }
        return true;
    }

    private static boolean validStack(CompoundTag data, Type type) {
        ItemStack stack = ItemStack.of(data);
        return stack.getCount() == 1 && stack.is(type.item());
    }

    public static ItemStack get(ItemStack head, Type type) {
        if (!isHeadEquipment(head) || !head.hasTag()) return ItemStack.EMPTY;
        CompoundTag root = head.getTag();
        if (root.contains(KEY)) {
            if (!canModify(head)) return ItemStack.EMPTY;
            for (Tag tag : root.getCompound(KEY).getList("entries", Tag.TAG_COMPOUND)) {
                CompoundTag entry = (CompoundTag)tag;
                if (type.id.equals(entry.getString("type"))) return ItemStack.of(entry.getCompound("stack"));
            }
        }
        if (root.contains(type.legacyKey, Tag.TAG_COMPOUND) && validStack(root.getCompound(type.legacyKey), type))
            return ItemStack.of(root.getCompound(type.legacyKey));
        return ItemStack.EMPTY;
    }

    public static boolean has(ItemStack head, Type type) { return !get(head, type).isEmpty(); }

    private static ListTag entries(ItemStack head) {
        ListTag entries = head.hasTag() && head.getTag().contains(KEY, Tag.TAG_COMPOUND)
                ? head.getTag().getCompound(KEY).getList("entries", Tag.TAG_COMPOUND).copy() : new ListTag();
        // Legacy saves did not record order. Keep the old copter-first removal convention.
        for (Type type : new Type[]{Type.STONE_HAT, Type.TAKE_COPTER}) {
            if (head.hasTag() && head.getTag().contains(type.legacyKey, Tag.TAG_COMPOUND))
                entries.add(entry(type, head.getTag().getCompound(type.legacyKey).copy()));
        }
        return entries;
    }

    private static CompoundTag entry(Type type, CompoundTag stack) {
        CompoundTag entry = new CompoundTag();
        entry.putString("type", type.id);
        entry.put("stack", stack);
        return entry;
    }

    private static void write(ItemStack head, ListTag entries) {
        if (entries.isEmpty()) head.removeTagKey(KEY);
        else {
            CompoundTag data = new CompoundTag();
            data.putInt("version", 1);
            data.put("entries", entries);
            head.getOrCreateTag().put(KEY, data);
        }
        for (Type type : Type.values()) head.removeTagKey(type.legacyKey);
    }

    public static boolean install(ItemStack head, ItemStack attachment) {
        Type type = Type.of(attachment);
        if (type == null || attachment.isEmpty() || !canModify(head) || has(head, type)) return false;
        ListTag entries = entries(head);
        entries.add(entry(type, attachment.copyWithCount(1).save(new CompoundTag())));
        write(head, entries);
        attachment.shrink(1);
        return true;
    }

    public static Type last(ItemStack head) {
        if (!canModify(head)) return null;
        ListTag entries = entries(head);
        return entries.isEmpty() ? null : Type.named(entries.getCompound(entries.size() - 1).getString("type"));
    }

    public static ItemStack remove(ItemStack head, Type type) {
        if (type == null || !canModify(head)) return ItemStack.EMPTY;
        ListTag entries = entries(head);
        for (int i = entries.size() - 1; i >= 0; i--) {
            CompoundTag entry = entries.getCompound(i);
            if (type.id.equals(entry.getString("type"))) {
                ItemStack result = ItemStack.of(entry.getCompound("stack"));
                entries.remove(i);
                write(head, entries);
                return result;
            }
        }
        return ItemStack.EMPTY;
    }

    public static boolean update(ItemStack head, Type type, ItemStack stack) {
        if (type == null || !canModify(head) || (!stack.isEmpty() && (stack.getCount() != 1 || !stack.is(type.item())))) return false;
        ListTag entries = entries(head);
        for (int i = 0; i < entries.size(); i++) {
            if (!type.id.equals(entries.getCompound(i).getString("type"))) continue;
            if (stack.isEmpty()) entries.remove(i);
            else entries.getCompound(i).put("stack", stack.save(new CompoundTag()));
            write(head, entries);
            return true;
        }
        return false;
    }
    private HeadAttachments() {}
}
