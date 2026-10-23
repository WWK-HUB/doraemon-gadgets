package dev.xiaoye.doraemon.test;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.capabilities.ICapabilitySerializable;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fluids.FluidType;
import net.minecraftforge.fluids.ForgeFlowingFluid;
import net.minecraftforge.items.ItemStackHandler;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Foreign-namespace fixtures exist only in the GameTest process, never in normal games. */
public final class CompatTestContent {
    private static final String ID = "doraemon_compat_test";
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, ID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, ID);
    private static final DeferredRegister<Fluid> FLUIDS = DeferredRegister.create(ForgeRegistries.FLUIDS, ID);
    private static final DeferredRegister<FluidType> FLUID_TYPES = DeferredRegister.create(ForgeRegistries.Keys.FLUID_TYPES, ID);
    private static final DeferredRegister<net.minecraft.world.effect.MobEffect> EFFECTS = DeferredRegister.create(ForgeRegistries.MOB_EFFECTS, ID);
    public static final RegistryObject<net.minecraft.world.effect.MobEffect> EXTRA_EFFECT = EFFECTS.register("effect", () -> new net.minecraft.world.effect.MobEffect(net.minecraft.world.effect.MobEffectCategory.BENEFICIAL,0) {});
    public static final RegistryObject<Block> SOLID = BLOCKS.register("solid", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1)));
    public static final RegistryObject<Item> SOLID_ITEM = ITEMS.register("solid", () -> new BlockItem(SOLID.get(), new Item.Properties()));
    public static final RegistryObject<Item> HEAD = ITEMS.register("head", () -> new Item(new Item.Properties().stacksTo(1)) {
        @Override public EquipmentSlot getEquipmentSlot(ItemStack stack) { return EquipmentSlot.HEAD; }
    });
    public static final RegistryObject<Item> CAP_HEAD = ITEMS.register("cap_head", () -> new Item(new Item.Properties().durability(300)) {
        @Override public EquipmentSlot getEquipmentSlot(ItemStack stack) { return EquipmentSlot.HEAD; }
        @Override public com.google.common.collect.Multimap<net.minecraft.world.entity.ai.attributes.Attribute,
                net.minecraft.world.entity.ai.attributes.AttributeModifier> getDefaultAttributeModifiers(EquipmentSlot slot) {
            return slot == EquipmentSlot.HEAD ? com.google.common.collect.ImmutableMultimap.of(
                    net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,
                    new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            java.util.UUID.fromString("fa90e87c-a3cf-45ca-8004-b1449b96943b"), "Foreign armor", 4,
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADDITION)) : super.getDefaultAttributeModifiers(slot);
        }
        @Override public net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(ItemStack stack, CompoundTag nbt) {
            return CAP_ITEM.get().initCapabilities(stack, nbt);
        }
    });
    public static final RegistryObject<Item> NONSTANDARD_HEAD = ITEMS.register("nonstandard_head", () -> new Item(new Item.Properties().stacksTo(1)) {
        @Override public boolean canEquip(ItemStack stack, EquipmentSlot slot, net.minecraft.world.entity.Entity entity) {
            return slot == EquipmentSlot.HEAD;
        }
    });
    public static final RegistryObject<Item> CHEST = ITEMS.register("chest", () -> new Item(new Item.Properties().stacksTo(1)) {
        @Override public EquipmentSlot getEquipmentSlot(ItemStack stack) { return EquipmentSlot.CHEST; }
    });
    public static final RegistryObject<Item> CAP_CHEST = ITEMS.register("cap_chest", () -> new Item(new Item.Properties().durability(300)) {
        @Override public EquipmentSlot getEquipmentSlot(ItemStack stack) { return EquipmentSlot.CHEST; }
        @Override public net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(ItemStack stack, CompoundTag nbt) {
            return CAP_ITEM.get().initCapabilities(stack, nbt);
        }
    });
    public static final RegistryObject<Item> CAP_ITEM = ITEMS.register("cap_item", () -> new Item(new Item.Properties().stacksTo(16)) {
        @Override public net.minecraftforge.common.capabilities.ICapabilityProvider initCapabilities(ItemStack stack, CompoundTag nbt) {
            return new ICapabilitySerializable<CompoundTag>() {
                private final ItemStackHandler inventory = new ItemStackHandler(2);
                private final LazyOptional<IItemHandler> capability = LazyOptional.of(() -> inventory);
                @Override public <T> LazyOptional<T> getCapability(Capability<T> cap, net.minecraft.core.Direction side) {
                    return cap == ForgeCapabilities.ITEM_HANDLER ? capability.cast() : LazyOptional.empty();
                }
                @Override public CompoundTag serializeNBT() { return inventory.serializeNBT(); }
                @Override public void deserializeNBT(CompoundTag data) { inventory.deserializeNBT(data); }
            };
        }
    });
    public static final RegistryObject<EntityType<Cow>> MOB = ENTITIES.register("mob", () -> EntityType.Builder.of(Cow::new, MobCategory.CREATURE).sized(.9F, 1.4F).build(ID + ":mob"));
    public static final RegistryObject<EntityType<Cow>> NATIVE_MOB = ENTITIES.register("native_mob", () -> EntityType.Builder.<Cow>of((type, level) -> new Cow(type,level) {
        @Override public net.minecraft.world.entity.LivingEntity getControllingPassenger() {
            return getFirstPassenger() instanceof net.minecraft.world.entity.LivingEntity passenger ? passenger : null;
        }
    }, MobCategory.CREATURE).sized(.9F,1.4F).build(ID+":native_mob"));
    public static final RegistryObject<Block> STORAGE = BLOCKS.register("storage", () -> new BaseEntityBlock(BlockBehaviour.Properties.of().strength(1)) {
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Storage(pos, state); }
        @Override public RenderShape getRenderShape(BlockState state) { return RenderShape.MODEL; }
    });
    public static final RegistryObject<BlockEntityType<Storage>> STORAGE_ENTITY = BLOCK_ENTITIES.register("storage", () -> BlockEntityType.Builder.of(Storage::new, STORAGE.get()).build(null));
    public static final RegistryObject<FluidType> FLUID_TYPE = FLUID_TYPES.register("fluid", () -> new FluidType(FluidType.Properties.create()) {});
    public static final RegistryObject<ForgeFlowingFluid.Source> SOURCE = FLUIDS.register("fluid", () -> new ForgeFlowingFluid.Source(fluidProperties()));
    public static final RegistryObject<ForgeFlowingFluid.Flowing> FLOWING = FLUIDS.register("flowing_fluid", () -> new ForgeFlowingFluid.Flowing(fluidProperties()));
    public static final RegistryObject<LiquidBlock> LIQUID_BLOCK = BLOCKS.register("fluid", () -> new LiquidBlock(SOURCE, BlockBehaviour.Properties.of().noCollission().strength(100).noLootTable().liquid()));
    public static final RegistryObject<Item> BUCKET = ITEMS.register("bucket", () -> new BucketItem(SOURCE, new Item.Properties().stacksTo(1)));
    private static ForgeFlowingFluid.Properties fluidProperties() {
        return new ForgeFlowingFluid.Properties(FLUID_TYPE, SOURCE, FLOWING).bucket(BUCKET).block(LIQUID_BLOCK);
    }
    public static void register(IEventBus bus) {
        if (!System.getProperty("forge.enabledGameTestNamespaces", "").contains("doraemon_gadgets")) return;
        BLOCKS.register(bus); ITEMS.register(bus); ENTITIES.register(bus); BLOCK_ENTITIES.register(bus);
        FLUIDS.register(bus); FLUID_TYPES.register(bus); EFFECTS.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(MOB.get(), Cow.createAttributes().build()); event.put(NATIVE_MOB.get(), Cow.createAttributes().build());
        });
    }
    public static final class Storage extends BlockEntity implements net.minecraft.world.Container {
        public final ItemStackHandler inventory = new ItemStackHandler(2) {
            @Override public ItemStack extractItem(int slot, int amount, boolean simulate) {
                return slot == 0 ? ItemStack.EMPTY : super.extractItem(slot, Math.min(3, amount), simulate);
            }
            @Override public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) { return stack; }
            @Override protected void onContentsChanged(int slot) { setChanged(); }
        };
        private final LazyOptional<IItemHandler> capability = LazyOptional.of(() -> inventory);
        public Storage(BlockPos pos, BlockState state) { super(STORAGE_ENTITY.get(), pos, state); }
        @Override public <T> LazyOptional<T> getCapability(Capability<T> cap, net.minecraft.core.Direction side) {
            return cap == ForgeCapabilities.ITEM_HANDLER ? capability.cast() : super.getCapability(cap, side);
        }
        @Override public void invalidateCaps() { super.invalidateCaps(); capability.invalidate(); }
        @Override protected void saveAdditional(CompoundTag tag) { super.saveAdditional(tag); tag.put("Inventory", inventory.serializeNBT()); }
        @Override public void load(CompoundTag tag) { super.load(tag); inventory.deserializeNBT(tag.getCompound("Inventory")); }
        @Override public int getContainerSize() { return 2; }
        @Override public boolean isEmpty() { return inventory.getStackInSlot(0).isEmpty() && inventory.getStackInSlot(1).isEmpty(); }
        @Override public ItemStack getItem(int slot) { return inventory.getStackInSlot(slot); }
        @Override public ItemStack removeItem(int slot, int amount) {
            ItemStack result = inventory.getStackInSlot(slot).split(amount); setChanged(); return result;
        }
        @Override public ItemStack removeItemNoUpdate(int slot) { ItemStack result = getItem(slot); setItem(slot, ItemStack.EMPTY); return result; }
        @Override public void setItem(int slot, ItemStack stack) { inventory.setStackInSlot(slot, stack); }
        @Override public boolean stillValid(net.minecraft.world.entity.player.Player player) { return true; }
        @Override public void clearContent() { setItem(0, ItemStack.EMPTY); setItem(1, ItemStack.EMPTY); }
    }
    private CompatTestContent() {}
}
