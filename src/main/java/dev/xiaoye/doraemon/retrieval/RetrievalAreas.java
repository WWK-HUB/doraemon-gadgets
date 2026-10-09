package dev.xiaoye.doraemon.retrieval;

import dev.xiaoye.doraemon.retrieval.RetrievalBagData.AreaBinding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.BlockSnapshot;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraft.world.level.material.FluidState;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Bounded live scans; area bindings never snapshot world contents. */
public final class RetrievalAreas {
    private static final Set<Block> FORBIDDEN = Set.of(Blocks.BEDROCK, Blocks.BARRIER, Blocks.END_PORTAL,
            Blocks.END_GATEWAY, Blocks.NETHER_PORTAL, Blocks.COMMAND_BLOCK, Blocks.CHAIN_COMMAND_BLOCK,
            Blocks.REPEATING_COMMAND_BLOCK, Blocks.STRUCTURE_BLOCK, Blocks.STRUCTURE_VOID, Blocks.JIGSAW,
            Blocks.LIGHT, Blocks.MOVING_PISTON, Blocks.PISTON_HEAD);
    public static ServerLevel level(ServerPlayer player, AreaBinding area) {
        return player.server.getLevel(ResourceKey.create(Registries.DIMENSION, area.dimension));
    }
    public static boolean validSize(BlockPos a, BlockPos b) {
        return Math.abs(a.getX() - b.getX()) < 8 && Math.abs(a.getY() - b.getY()) < 8
                && Math.abs(a.getZ() - b.getZ()) < 8;
    }
    public static BlockPos min(BlockPos a, BlockPos b) {
        return new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()), Math.min(a.getZ(), b.getZ()));
    }
    public static BlockPos max(BlockPos a, BlockPos b) {
        return new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()), Math.max(a.getZ(), b.getZ()));
    }
    public static boolean canRetrieve(ServerLevel level, BlockPos pos, BlockState state) {
        Block block = state.getBlock();
        ResourceLocation key = ForgeRegistries.BLOCKS.getKey(block);
        return key != null && !state.is(dev.xiaoye.doraemon.compat.CompatTags.RETRIEVAL_DENIED) && block.asItem() instanceof BlockItem
                && Block.byItem(block.asItem()) == block
                && !FORBIDDEN.contains(block) && !(block instanceof BedBlock)
                && !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && !state.hasBlockEntity() && state.getFluidState().isEmpty()
                && state.getDestroySpeed(level, pos) >= 0;
    }
    public static String source(FluidState state) {
        if (!state.isSource()) return "";
        var id = ForgeRegistries.FLUIDS.getKey(state.getType());
        return id != null && worldFluid(id.toString()) != null ? id.toString() : "";
    }
    /** Only source fluids represented by a real LiquidBlock and a registered bucket can be moved. */
    public static net.minecraft.world.level.material.Fluid worldFluid(String name) {
        var id = ResourceLocation.tryParse(name);
        var fluid = id == null ? null : ForgeRegistries.FLUIDS.getValue(id);
        if (!(fluid instanceof net.minecraft.world.level.material.FlowingFluid flowing)
                || flowing.getSource() != fluid || fluid.getBucket() == net.minecraft.world.item.Items.AIR) return null;
        BlockState state = fluid.defaultFluidState().createLegacyBlock();
        return state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock
                && state.getFluidState().isSource() && state.getFluidState().getType() == fluid ? fluid : null;
    }
    public static ItemStack fluidIcon(String name) {
        var fluid = worldFluid(name);
        return fluid == null ? ItemStack.EMPTY : new ItemStack(fluid.getBucket());
    }
    public static net.minecraft.network.chat.Component fluidName(String name) {
        var fluid = worldFluid(name);
        return fluid == null ? net.minecraft.network.chat.Component.literal(name) : fluid.getFluidType().getDescription();
    }
    /** Quantity represented by a single world position, without changing block-item semantics. */
    public static int itemCount(BlockState state) {
        if (state.hasProperty(BlockStateProperties.SLAB_TYPE) && state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) return 2;
        if (state.hasProperty(BlockStateProperties.CANDLES)) return state.getValue(BlockStateProperties.CANDLES);
        if (state.hasProperty(BlockStateProperties.PICKLES)) return state.getValue(BlockStateProperties.PICKLES);
        if (state.hasProperty(BlockStateProperties.LAYERS)) return state.getValue(BlockStateProperties.LAYERS);
        if (state.hasProperty(BlockStateProperties.EGGS)) return state.getValue(BlockStateProperties.EGGS);
        return 1;
    }
    private static boolean mayRemove(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state) {
        return player.isAlive() && !player.isSpectator() && player.getAbilities().mayBuild && level.mayInteract(player, pos)
                && !MinecraftForge.EVENT_BUS.post(new BlockEvent.BreakEvent(level, pos, state, player))
                && level.getBlockState(pos).equals(state);
    }
    public static String sourceAt(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)
                || state.is(dev.xiaoye.doraemon.compat.CompatTags.RETRIEVAL_DENIED)) return "";
        return source(state.getFluidState());
    }
    /** A world position is indivisible: never remove a double slab for only one item. */
    public static ItemStack extractBlock(ServerPlayer player, AreaBinding area, BlockPos pos,
                                         ItemStack expected, int capacity) {
        ServerLevel level = level(player, area);
        if (level == null || !validSize(area.min, area.max) || !new net.minecraft.world.phys.AABB(area.min,
                area.max.offset(1, 1, 1)).contains(net.minecraft.world.phys.Vec3.atCenterOf(pos))) return ItemStack.EMPTY;
        try (RetrievalChunks ignored = new RetrievalChunks(level, pos, pos)) {
            BlockState state = level.getBlockState(pos);
            ItemStack item = new ItemStack(state.getBlock());
            if (!canRetrieve(level, pos, state) || !ItemStack.isSameItemSameTags(item, expected)) return ItemStack.EMPTY;
            int amount = itemCount(state);
            if (capacity < amount || !mayRemove(player, level, pos, state)) return ItemStack.EMPTY;
            if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3)) return ItemStack.EMPTY;
            return item.copyWithCount(amount);
        }
    }
    public static final class Contents {
        public final Map<ResourceLocation, Integer> blocks = new HashMap<>();
        public final Map<String, Integer> fluids = new HashMap<>();
        public CompoundTag save() {
            CompoundTag tag = new CompoundTag();
            net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
            blocks.forEach((id, count) -> {
                CompoundTag row = new CompoundTag(); row.putString("Block", id.toString()); row.putInt("Count", count); list.add(row);
            });
            tag.put("Blocks", list);
            net.minecraft.nbt.ListTag fluidList = new net.minecraft.nbt.ListTag();
            fluids.forEach((id, count) -> {
                CompoundTag row = new CompoundTag(); row.putString("Fluid", id); row.putInt("Count", count); fluidList.add(row);
            });
            tag.put("Fluids", fluidList); return tag;
        }
    }
    public static Contents scan(ServerPlayer player, AreaBinding area) {
        Contents result = new Contents();
        ServerLevel level = level(player, area);
        if (level == null || !validSize(area.min, area.max) || !player.isAlive() || player.isSpectator()
                || !player.getAbilities().mayBuild) return result;
        try (RetrievalChunks ignored = new RetrievalChunks(level, area.min, area.max)) {
            for (BlockPos pos : BlockPos.betweenClosed(area.min, area.max)) {
                if (!level.mayInteract(player, pos)) continue;
                String fluid = sourceAt(level, pos);
                if (!fluid.isEmpty()) result.fluids.merge(fluid, 1, Integer::sum);
                BlockState state = level.getBlockState(pos);
                if (canRetrieve(level, pos, state))
                    result.blocks.merge(ForgeRegistries.BLOCKS.getKey(state.getBlock()), itemCount(state), Integer::sum);
            }
        }
        return result;
    }
    private static List<BlockPos> positions(AreaBinding area) {
        List<BlockPos> list = new ArrayList<>();
        for (BlockPos pos : BlockPos.betweenClosed(area.min, area.max)) list.add(pos.immutable());
        list.sort(Comparator.comparingInt((BlockPos pos) -> pos.getY()).reversed()
                .thenComparingInt(BlockPos::getX).thenComparingInt(BlockPos::getZ));
        return list;
    }
    public static int retrieveBlocks(ServerPlayer player, AreaBinding area, ResourceLocation id, int mode) {
        ServerLevel level = level(player, area); Block block = ForgeRegistries.BLOCKS.getValue(id);
        if (level == null || block == null || !validSize(area.min, area.max)) return 0;
        ItemStack item = new ItemStack(block);
        if (item.isEmpty()) return 0;
        int limit = mode == 1 ? 1 : mode == 2 ? Integer.MAX_VALUE : item.getMaxStackSize();
        int moved = 0;
        try (RetrievalChunks ignored = new RetrievalChunks(level, area.min, area.max)) {
            for (BlockPos pos : positions(area)) {
                if (moved >= limit || RetrievalContainers.capacity(player, item) <= 0) break;
                BlockState state = level.getBlockState(pos);
                if (state.getBlock() != block || !canRetrieve(level, pos, state)) continue;
                int amount = itemCount(state);
                if ((mode != 1 && amount > limit - moved) || RetrievalContainers.capacity(player, item) < amount
                        || !mayRemove(player, level, pos, state) || RetrievalContainers.capacity(player, item) < amount) continue;
                List<ItemStack> before = player.getInventory().items.stream().map(ItemStack::copy).toList();
                if (!level.setBlock(pos, Blocks.AIR.defaultBlockState(), 3)) continue;
                ItemStack one = item.copyWithCount(amount);
                player.getInventory().add(one);
                if (!one.isEmpty()) {
                    for (int i = 0; i < before.size(); i++) player.getInventory().items.set(i, before.get(i));
                    level.setBlock(pos, state, 3);
                } else moved += amount;
                if (mode == 1 && moved > 0) break;
            }
        }
        player.containerMenu.broadcastChanges(); return moved;
    }
    public static int countFluid(ServerPlayer player, AreaBinding area, String fluid) {
        return scan(player, area).fluids.getOrDefault(fluid, 0);
    }
    private static BlockPos placement(ServerLevel level, BlockPos clicked, Direction face) {
        BlockState state = level.getBlockState(clicked);
        return state.canBeReplaced() ? clicked : clicked.relative(face);
    }
    public static boolean moveFluid(ServerPlayer player, AreaBinding area, String fluid, BlockPos clicked, Direction face) {
        var sourceFluid = worldFluid(fluid);
        if (sourceFluid == null) return false;
        ServerLevel sourceLevel = level(player, area); ServerLevel destination = player.serverLevel();
        if (sourceLevel == null || face == null || player.getEyePosition().distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(clicked)) > 64
                || !destination.hasChunkAt(clicked) || !validSize(area.min, area.max) || !player.isAlive() || player.isSpectator()
                || !player.getAbilities().mayBuild
                || sourceFluid.getFluidType().isVaporizedOnPlacement(destination, clicked,
                new net.minecraftforge.fluids.FluidStack(sourceFluid, 1000))) return false;
        BlockPos target = placement(destination, clicked, face);
        if (!destination.getWorldBorder().isWithinBounds(target) || destination.isOutsideBuildHeight(target)
                || !destination.mayInteract(player, target) || !player.mayUseItemAt(target, face, player.getMainHandItem())) return false;
        BlockState original = destination.getBlockState(target);
        if (!original.canBeReplaced() || !original.getFluidState().isEmpty() || original.hasBlockEntity()) return false;
        BlockState placed = sourceFluid.defaultFluidState().createLegacyBlock();
        try (RetrievalChunks ignored = new RetrievalChunks(sourceLevel, area.min, area.max)) {
            for (BlockPos pos : positions(area)) {
                if (!sourceAt(sourceLevel, pos).equals(fluid) || sourceLevel == destination && pos.equals(target)) continue;
                BlockState remoteOriginal = sourceLevel.getBlockState(pos);
                if (!mayRemove(player, sourceLevel, pos, remoteOriginal)) continue;
                BlockSnapshot snapshot = BlockSnapshot.create(destination.dimension(), destination, target);
                if (!destination.getBlockState(target).equals(original)) return false;
                // Forge placement events must observe the proposed state. The source is
                // untouched until permission and callback revalidation both succeed.
                if (!destination.setBlock(target, placed, 2)) return false;
                if (ForgeEventFactory.onBlockPlace(player, snapshot, face)
                        || !sourceLevel.getBlockState(pos).equals(remoteOriginal)
                        || !destination.getBlockState(target).equals(placed)) {
                    snapshot.restore(true, false);
                    return false;
                }
                if (!sourceLevel.setBlock(pos, Blocks.AIR.defaultBlockState(), 3)) {
                    snapshot.restore(true, false); return false;
                }
                destination.blockUpdated(target, placed.getBlock());
                return true;
            }
        }
        return false;
    }
    private RetrievalAreas() {}
}
