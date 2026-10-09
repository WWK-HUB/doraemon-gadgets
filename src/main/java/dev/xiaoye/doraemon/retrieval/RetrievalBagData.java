package dev.xiaoye.doraemon.retrieval;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** World data is keyed by the UUID on the actual bag stack, not by a player. */
public final class RetrievalBagData extends SavedData {
    public static final String BAG_ID = "RetrievalBagId";
    public static final String CONTAINER_ID = "RetrievalContainerId";
    public static final String ENTITY_BAG_ID = "RetrievalEntityBagId";
    public static final String ENTITY_BINDING_ID = "RetrievalEntityBindingId";
    private final Map<UUID, Bag> bags = new HashMap<>();

    public static RetrievalBagData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RetrievalBagData::load,
                RetrievalBagData::new, "doraemon_gadgets_retrieval_bags");
    }

    public Bag bag(UUID id) { return bags.computeIfAbsent(id, ignored -> { setDirty(); return new Bag(); }); }
    public Bag findBag(UUID id) { return bags.get(id); }
    public void changed() { setDirty(); }

    public static final class Bag {
        public final List<ContainerBinding> containers = new ArrayList<>();
        public final List<EntityBinding> entities = new ArrayList<>();
        public final List<AreaBinding> areas = new ArrayList<>();
        public UUID selectedArea;
        public UUID selectedEntity;
        public String selectedFluid = "";
        public int selectedCount;

        public ContainerBinding container(UUID id) { return containers.stream().filter(b -> b.id.equals(id)).findFirst().orElse(null); }
        public EntityBinding entity(UUID id) { return entities.stream().filter(b -> b.id.equals(id)).findFirst().orElse(null); }
        public AreaBinding area(UUID id) { return areas.stream().filter(b -> b.id.equals(id)).findFirst().orElse(null); }
    }

    public static final class ContainerBinding {
        public final UUID id;
        public String name;
        public final ResourceLocation dimension;
        public final BlockPos first;
        public final BlockPos second;
        public final ResourceLocation blockType;
        public final UUID identity;
        /** Last verified size, used only to map pages; live size is checked before access. */
        public int slots;

        public ContainerBinding(UUID id, String name, ResourceLocation dimension, BlockPos first,
                                BlockPos second, ResourceLocation blockType, UUID identity) {
            this.id = id; this.name = name; this.dimension = dimension; this.first = first;
            this.second = second; this.blockType = blockType; this.identity = identity;
        }
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag(); tag.putUUID("Id", id); tag.putString("Name", name);
            tag.putString("Dimension", dimension.toString()); tag.putLong("First", first.asLong());
            if (second != null) tag.putLong("Second", second.asLong());
            tag.putString("Block", blockType.toString()); tag.putUUID("Identity", identity); tag.putInt("Slots", slots); return tag;
        }
        public static ContainerBinding load(CompoundTag tag) {
            ResourceLocation dim = ResourceLocation.tryParse(tag.getString("Dimension"));
            ResourceLocation block = ResourceLocation.tryParse(tag.getString("Block"));
            if (!tag.hasUUID("Id") || !tag.hasUUID("Identity") || dim == null || block == null) return null;
            ContainerBinding binding = new ContainerBinding(tag.getUUID("Id"), tag.getString("Name"), dim,
                    BlockPos.of(tag.getLong("First")), tag.contains("Second") ? BlockPos.of(tag.getLong("Second")) : null,
                    block, tag.getUUID("Identity"));
            binding.slots = Math.max(0, tag.getInt("Slots"));
            return binding;
        }
    }

    public static final class EntityBinding {
        public final UUID id;
        public UUID entityId;
        public final ResourceLocation type;
        public String name;
        public ResourceLocation dimension;
        public BlockPos lastPos;
        public String status = "NORMAL";
        public boolean customName;
        /** A bag alias must not be overwritten by the world's entity name. */
        public boolean renamed;
        public float health;
        public float maxHealth;
        /** Null for legacy world bindings; full entity NBT while physically stored. */
        public CompoundTag storedEntity;
        public boolean stored() { return storedEntity != null; }

        public EntityBinding(UUID id, UUID entityId, ResourceLocation type, String name,
                             ResourceLocation dimension, BlockPos lastPos, float health, float maxHealth) {
            this.id = id; this.entityId = entityId; this.type = type; this.name = name;
            this.dimension = dimension; this.lastPos = lastPos; this.health = health; this.maxHealth = maxHealth;
        }
        public CompoundTag summary() {
            CompoundTag tag = new CompoundTag(); tag.putUUID("Id", id); tag.putUUID("Entity", entityId);
            tag.putString("Type", type.toString()); tag.putString("Name", name);
            tag.putString("Dimension", dimension.toString()); tag.putLong("Position", lastPos.asLong());
            tag.putString("Status", status); tag.putFloat("Health", health); tag.putFloat("MaxHealth", maxHealth);
            tag.putBoolean("CustomName", customName);
            tag.putBoolean("Renamed", renamed);
            return tag;
        }
        public CompoundTag save() {
            CompoundTag tag = summary();
            if (storedEntity != null) tag.put("StoredEntity", storedEntity.copy());
            return tag;
        }
        public static EntityBinding load(CompoundTag tag) {
            ResourceLocation type = ResourceLocation.tryParse(tag.getString("Type"));
            ResourceLocation dim = ResourceLocation.tryParse(tag.getString("Dimension"));
            if (!tag.hasUUID("Id") || !tag.hasUUID("Entity") || type == null || dim == null) return null;
            EntityBinding binding = new EntityBinding(tag.getUUID("Id"), tag.getUUID("Entity"), type,
                    tag.getString("Name"), dim, BlockPos.of(tag.getLong("Position")),
                    tag.getFloat("Health"), tag.getFloat("MaxHealth"));
            binding.status = tag.getString("Status"); binding.customName = tag.getBoolean("CustomName");
            binding.renamed = tag.getBoolean("Renamed");
            if (tag.contains("StoredEntity", Tag.TAG_COMPOUND)) binding.storedEntity = tag.getCompound("StoredEntity").copy();
            return binding;
        }
    }

    public static final class AreaBinding {
        public final UUID id;
        public String name;
        public final ResourceLocation dimension;
        public final BlockPos min;
        public final BlockPos max;

        public AreaBinding(UUID id, String name, ResourceLocation dimension, BlockPos min, BlockPos max) {
            this.id = id; this.name = name; this.dimension = dimension; this.min = min; this.max = max;
        }
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag(); tag.putUUID("Id", id); tag.putString("Name", name);
            tag.putString("Dimension", dimension.toString()); tag.putLong("Min", min.asLong());
            tag.putLong("Max", max.asLong()); return tag;
        }
        public static AreaBinding load(CompoundTag tag) {
            ResourceLocation dim = ResourceLocation.tryParse(tag.getString("Dimension"));
            if (!tag.hasUUID("Id") || dim == null) return null;
            return new AreaBinding(tag.getUUID("Id"), tag.getString("Name"), dim,
                    BlockPos.of(tag.getLong("Min")), BlockPos.of(tag.getLong("Max")));
        }
    }

    @Override public CompoundTag save(CompoundTag tag) {
        ListTag list = new ListTag();
        bags.forEach((id, bag) -> {
            CompoundTag entry = new CompoundTag(); entry.putUUID("Bag", id);
            ListTag containers = new ListTag(); bag.containers.forEach(b -> containers.add(b.save())); entry.put("Containers", containers);
            ListTag entities = new ListTag(); bag.entities.forEach(b -> entities.add(b.save())); entry.put("Entities", entities);
            ListTag areas = new ListTag(); bag.areas.forEach(b -> areas.add(b.save())); entry.put("Areas", areas);
            if (bag.selectedArea != null) entry.putUUID("SelectedArea", bag.selectedArea);
            if (bag.selectedEntity != null) entry.putUUID("SelectedEntity", bag.selectedEntity);
            entry.putString("SelectedFluid", bag.selectedFluid);
            entry.putInt("SelectedCount", bag.selectedCount); list.add(entry);
        });
        tag.put("Bags", list); return tag;
    }
    public static RetrievalBagData load(CompoundTag tag) {
        RetrievalBagData data = new RetrievalBagData();
        for (Tag raw : tag.getList("Bags", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) raw; if (!entry.hasUUID("Bag")) continue;
            Bag bag = new Bag();
            for (Tag t : entry.getList("Containers", Tag.TAG_COMPOUND)) {
                ContainerBinding b = ContainerBinding.load((CompoundTag)t); if (b != null) bag.containers.add(b);
            }
            for (Tag t : entry.getList("Entities", Tag.TAG_COMPOUND)) {
                EntityBinding b = EntityBinding.load((CompoundTag)t); if (b != null) bag.entities.add(b);
            }
            for (Tag t : entry.getList("Areas", Tag.TAG_COMPOUND)) {
                AreaBinding b = AreaBinding.load((CompoundTag)t); if (b != null) bag.areas.add(b);
            }
            if (entry.hasUUID("SelectedArea")) bag.selectedArea = entry.getUUID("SelectedArea");
            if (entry.hasUUID("SelectedEntity")) bag.selectedEntity = entry.getUUID("SelectedEntity");
            bag.selectedFluid = entry.getString("SelectedFluid"); data.bags.put(entry.getUUID("Bag"), bag);
            bag.selectedCount = entry.getInt("SelectedCount");
        }
        return data;
    }
}
