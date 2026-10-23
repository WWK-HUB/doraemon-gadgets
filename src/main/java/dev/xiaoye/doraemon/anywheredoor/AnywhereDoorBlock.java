package dev.xiaoye.doraemon.anywheredoor;

import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.material.*;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import java.util.List;

public final class AnywhereDoorBlock extends BaseEntityBlock {
    public static final DirectionProperty FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final EnumProperty<DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;
    public static final BooleanProperty OPEN = BlockStateProperties.OPEN;
    public AnywhereDoorBlock() {
        super(Properties.of().mapColor(MapColor.COLOR_PINK).strength(0.8F).noOcclusion().sound(SoundType.WOOD).pushReaction(PushReaction.BLOCK));
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, DoubleBlockHalf.LOWER).setValue(OPEN,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) { b.add(FACING, HALF, OPEN); }
    public static BlockPos bottom(BlockState state, BlockPos pos) { return state.getValue(HALF) == DoubleBlockHalf.UPPER ? pos.below() : pos; }
    public static AnywhereDoorBlockEntity at(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof AnywhereDoorBlock)) return null;
        return level.getBlockEntity(bottom(state, pos)) instanceof AnywhereDoorBlockEntity door ? door : null;
    }
    public static boolean complete(Level level, BlockPos pos) {
        BlockState low = level.getBlockState(pos), high = level.getBlockState(pos.above());
        return low.getBlock() instanceof AnywhereDoorBlock && low.getValue(HALF) == DoubleBlockHalf.LOWER
                && high.is(low.getBlock()) && high.getValue(HALF) == DoubleBlockHalf.UPPER && high.getValue(FACING) == low.getValue(FACING);
    }
    @Override public BlockState getStateForPlacement(BlockPlaceContext c) {
        BlockPos pos = c.getClickedPos();
        if (c.getClickedFace() != Direction.UP || pos.getY() >= c.getLevel().getMaxBuildHeight() - 1
                || !c.getLevel().getBlockState(pos.above()).isAir() || !c.getLevel().getFluidState(pos).isEmpty()
                || !c.getLevel().getEntities(null, new AABB(pos).expandTowards(0, 1, 0)).isEmpty()) return null;
        return defaultBlockState().setValue(FACING, c.getHorizontalDirection().getOpposite());
    }
    @Override public boolean canSurvive(BlockState s, LevelReader l, BlockPos p) {
        return s.getValue(HALF) == DoubleBlockHalf.UPPER ? l.getBlockState(p.below()).is(this)
                : l.getBlockState(p.below()).isFaceSturdy(l, p.below(), Direction.UP);
    }
    @Override public void setPlacedBy(Level l, BlockPos p, BlockState s, LivingEntity e, ItemStack stack) {
        l.setBlock(p.above(), s.setValue(HALF, DoubleBlockHalf.UPPER), 3);
        if (!l.isClientSide && l.getBlockEntity(p) instanceof AnywhereDoorBlockEntity d) d.placed(e.getUUID(), stack);
    }
    @Override public BlockEntity newBlockEntity(BlockPos p, BlockState s) { return s.getValue(HALF) == DoubleBlockHalf.LOWER ? new AnywhereDoorBlockEntity(p, s) : null; }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l, BlockState s, BlockEntityType<T> type) {
        return l.isClientSide ? null : createTickerHelper(type, dev.xiaoye.doraemon.registry.GadgetRegistry.ANYWHERE_DOOR_ENTITY.get(),
                (world, pos, state, d) -> {
                    if (world.getGameTime() % 40 == 0) {
                        tick(state, (ServerLevel) world, pos, world.random);
                        if (!d.isRemoved()) DoorPairService.validate((ServerLevel) world, pos, d);
                    }
                });
    }
    @Override public RenderShape getRenderShape(BlockState s) { return RenderShape.MODEL; }
    @Override public VoxelShape getShape(BlockState s, BlockGetter l, BlockPos p, CollisionContext c) {
        if(s.getValue(OPEN)) {
            VoxelShape shape=s.getValue(FACING).getAxis()==Direction.Axis.Z
                    ?Shapes.or(box(.8,0,6,2.8,16,10),box(13.2,0,6,15.2,16,10))
                    :Shapes.or(box(6,0,.8,10,16,2.8),box(6,0,13.2,10,16,15.2));
            double low=s.getValue(HALF)==DoubleBlockHalf.LOWER?0:13.9,high=s.getValue(HALF)==DoubleBlockHalf.LOWER?2:16;
            return Shapes.or(shape,s.getValue(FACING).getAxis()==Direction.Axis.Z?box(0,low,6,16,high,10):box(6,low,0,10,high,16));
        }
        return s.getValue(FACING).getAxis() == Direction.Axis.Z ? box(0, 0, 6, 16, 16, 10) : box(6, 0, 0, 10, 16, 16);
    }
    @Override public VoxelShape getCollisionShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c) {
        if(!s.getValue(OPEN))return getShape(s,l,p,c);
        // The bottom sill is visual only, so ordinary walking needs no jump.
        return s.getValue(FACING).getAxis()==Direction.Axis.Z
                ?Shapes.or(box(.8,0,6,2.8,16,10),box(13.2,0,6,15.2,16,10))
                :Shapes.or(box(6,0,.8,10,16,2.8),box(6,0,13.2,10,16,15.2));
    }
    @Override public void entityInside(BlockState state,Level level,BlockPos pos,net.minecraft.world.entity.Entity entity) {
        if(state.getValue(OPEN)&&entity instanceof net.minecraft.server.level.ServerPlayer p) {
            var door=at(level,pos);if(door!=null)DoorTravelService.walk(p,door);
        }
    }
    @Override public BlockState updateShape(BlockState s, Direction dir, BlockState other, LevelAccessor l, BlockPos p, BlockPos q) {
        if (!l.isClientSide()) l.scheduleTick(p, this, 1);
        return s; // Delay integrity checks until both halves of a placement have been installed.
    }
    @Override public void onPlace(BlockState s, Level l, BlockPos p, BlockState old, boolean moving) {
        if (!l.isClientSide) l.scheduleTick(p, this, 1);
    }
    @Override public void tick(BlockState s, ServerLevel l, BlockPos p, RandomSource random) {
        BlockPos base = bottom(s, p);
        if (!complete(l, base) || !l.getBlockState(base).canSurvive(l, base)) {
            if (l.getBlockState(base).is(this)) l.destroyBlock(base, true);
            if (l.getBlockState(p).is(this)) l.removeBlock(p, false);
        }
    }
    @Override public void playerWillDestroy(Level l, BlockPos p, BlockState s, Player player) {
        if (!l.isClientSide && s.getValue(HALF) == DoubleBlockHalf.UPPER) l.destroyBlock(p.below(), !player.isCreative(), player);
        super.playerWillDestroy(l, p, s, player);
    }
    @Override public List<ItemStack> getDrops(BlockState s, LootParams.Builder params) {
        if (s.getValue(HALF) == DoubleBlockHalf.UPPER) return List.of();
        BlockEntity be = params.getOptionalParameter(LootContextParams.BLOCK_ENTITY);
        if (be instanceof AnywhereDoorBlockEntity d && d.pairId != null && d.getLevel() instanceof ServerLevel server) {
            var ledger = DoorLinkData.get(server.getServer());
            if (ledger.isRetired(d.pairId) && !d.refundOnRemoval) return List.of();
            var link = ledger.find(d.pairId);
            if (link != null && link.other(d) == null) return List.of();
        }
        return be instanceof AnywhereDoorBlockEntity d && !d.suppressDrop ? List.of(d.item()) : List.of();
    }
    @Override public void onRemove(BlockState s, Level l, BlockPos p, BlockState next, boolean moving) {
        if (!s.is(next.getBlock()) && !l.isClientSide) {
            if (l.getBlockEntity(p) instanceof AnywhereDoorBlockEntity d) DoorPairService.removed(d);
            BlockPos other = s.getValue(HALF) == DoubleBlockHalf.LOWER ? p.above() : p.below();
            // Remove this BE first, so recursive other-half notifications cannot refund or recurse.
            super.onRemove(s, l, p, next, moving);
            if (l.getBlockState(other).is(this)) l.removeBlock(other, false);
            return;
        }
        super.onRemove(s, l, p, next, moving);
    }
    @Override public void onBlockExploded(BlockState s, Level l, BlockPos p, Explosion explosion) {
        if (s.getValue(HALF) == DoubleBlockHalf.UPPER && !l.isClientSide) l.destroyBlock(p.below(), true);
        super.onBlockExploded(s, l, p, explosion);
    }
    @Override public ItemStack getCloneItemStack(BlockState s, HitResult hit, BlockGetter l, BlockPos p, Player player) {
        return asItem().getDefaultInstance(); // Never copy Pair or another player's binding through pick-block.
    }
    @Override public InteractionResult use(BlockState s, Level l, BlockPos p, Player player, InteractionHand hand, BlockHitResult hit) {
        if (!l.isClientSide && hand == InteractionHand.MAIN_HAND && player instanceof net.minecraft.server.level.ServerPlayer sp) {
            AnywhereDoorBlockEntity door = at(l, p);
            if (door != null && player.isShiftKeyDown()) DoorConfigService.open(sp, door);
            else if (door != null) DoorTravelService.use(sp, door);
        }
        return InteractionResult.sidedSuccess(l.isClientSide);
    }
}
