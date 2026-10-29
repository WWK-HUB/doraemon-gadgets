package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil;
import dev.xiaoye.doraemon.gravitypaint.GravityManager;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintCache;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintData;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintRules;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintTuning;
import dev.xiaoye.doraemon.gravitypaint.GravityPlayerPhysics;
import dev.xiaoye.doraemon.gravitypaint.GravityPlayerGeometry;
import dev.xiaoye.doraemon.scale.EntityScale;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.MoverType;
import dev.xiaoye.doraemon.gravitypaint.GravityState;
import dev.xiaoye.doraemon.gravitypaint.PaintSurface;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import java.util.HashMap;
import java.util.Map;

/** 重力油漆：面数据、存档、几何判断、方向数学、客户端副本与掉落物吸附。 */
@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GravityPaintGameTests {

    // ------------------------------------------------------------------ 面数据

    @GameTest(template = "empty")
    public static void facesOnOneBlockAreIndependent(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(1, 3, 1));
        GravityPaintData data = GravityPaintData.get(level);
        int before = data.mask(pos);
        data.setFace(pos, Direction.EAST, true);
        data.setFace(pos, Direction.UP, true);
        helper.assertTrue(data.isPainted(pos, Direction.EAST), "east face should be painted");
        helper.assertTrue(data.isPainted(pos, Direction.UP), "up face should be painted");
        helper.assertTrue(!data.isPainted(pos, Direction.NORTH), "north face must stay clean");
        helper.assertTrue(!data.isPainted(pos, Direction.WEST), "west face must stay clean");
        int both = data.mask(pos) & ~before;
        helper.assertTrue(both == (GravityPaintData.bit(Direction.EAST) | GravityPaintData.bit(Direction.UP)),
                "mask should hold exactly the two painted faces: " + both);
        // 只清除一个面，另一个面必须保留
        data.setFace(pos, Direction.EAST, false);
        helper.assertTrue(!data.isPainted(pos, Direction.EAST), "east face should be cleared");
        helper.assertTrue(data.isPainted(pos, Direction.UP), "up face must survive");
        data.clearBlock(pos);
        helper.assertTrue((data.mask(pos) & ~before) == 0, "clearBlock must remove every face");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void paintDataSurvivesSaveAndLoad(GameTestHelper helper) {
        BlockPos first = new BlockPos(120, 64, -240);
        BlockPos second = new BlockPos(-31, 70, 15);
        GravityPaintData data = new GravityPaintData();
        data.setFace(first, Direction.DOWN, true);
        data.setFace(first, Direction.NORTH, true);
        data.setFace(second, Direction.WEST, true);
        CompoundTag tag = data.save(new CompoundTag());
        GravityPaintData loaded = GravityPaintData.load(tag);
        helper.assertTrue(loaded.isPainted(first, Direction.DOWN), "down face survives the round trip");
        helper.assertTrue(loaded.isPainted(first, Direction.NORTH), "north face survives the round trip");
        helper.assertTrue(loaded.isPainted(second, Direction.WEST), "second block survives the round trip");
        helper.assertTrue(!loaded.isPainted(first, Direction.UP), "unpainted faces stay clean");
        helper.assertTrue(!loaded.isPainted(second, Direction.WEST.getOpposite()), "faces stay per-direction");
        // 空数据与清除后的数据都不该复活
        helper.assertTrue(GravityPaintData.load(new GravityPaintData().save(new CompoundTag())).isEmpty(),
                "empty data loads empty");
        data.setFace(first, Direction.DOWN, false);
        helper.assertTrue(!GravityPaintData.load(data.save(new CompoundTag())).isPainted(first, Direction.DOWN),
                "cleared face stays cleared after reload");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void replacedOrMissingBlocksLoseTheirPaint(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 3, 3));
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        GravityPaintData.get(level).setFace(pos, Direction.UP, true);
        helper.assertTrue(GravityPaintRules.maskAt(level, pos) != 0, "a full block keeps its paint");
        helper.assertTrue(GravityPaintRules.isPainted(level, pos, Direction.UP), "the painted face reads back");

        level.setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        helper.assertTrue(GravityPaintRules.maskAt(level, pos) == 0, "air must not expose stale paint");

        level.setBlockAndUpdate(pos, Blocks.OAK_SLAB.defaultBlockState());
        helper.assertTrue(GravityPaintRules.maskAt(level, pos) == 0, "non-full shapes must not expose paint");
        GravityPaintData.get(level).clearBlock(pos);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void replacingOneFullBlockWithAnotherClearsItsPaint(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos pos = helper.absolutePos(new BlockPos(3, 3, 3));
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        GravityPaintData data = GravityPaintData.get(level);
        data.setFace(pos, Direction.EAST, true, level.getBlockState(pos));
        helper.assertTrue(GravityPaintRules.isPainted(level, pos, Direction.EAST), "stone is painted");
        GravityPaintData loaded = GravityPaintData.load(data.save(new CompoundTag()));
        helper.assertTrue(loaded.matchesBlock(pos, Blocks.STONE.defaultBlockState()), "block identity survives saving");
        helper.assertTrue(!loaded.matchesBlock(pos, Blocks.DIRT.defaultBlockState()), "dirt cannot inherit stone paint");
        level.setBlockAndUpdate(pos, Blocks.DIRT.defaultBlockState());
        helper.assertTrue(GravityPaintRules.maskAt(level, pos) == 0, "a different full block cannot inherit paint");
        data.clearBlock(pos);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void canPaintAcceptsOnlyStableFullBlocks(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos full = helper.absolutePos(new BlockPos(5, 3, 5));
        BlockPos slab = helper.absolutePos(new BlockPos(6, 3, 5));
        level.setBlockAndUpdate(full, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(slab, Blocks.OAK_SLAB.defaultBlockState());
        for (Direction face : GravityDirectionUtil.ORDER) {
            helper.assertTrue(GravityPaintRules.canPaint(level, full, face), "stone face " + face + " is paintable");
        }
        helper.assertTrue(!GravityPaintRules.canPaint(level, slab, Direction.UP), "slabs are not paintable yet");
        helper.assertTrue(!GravityPaintRules.canPaint(level, full.offset(0, 6, 0), Direction.UP), "air is not paintable");
        helper.succeed();
    }

    // ------------------------------------------------------------------ 几何

    @GameTest(template = "empty")
    public static void surfaceGeometryMeasuresGapAndOverlap(GameTestHelper helper) {
        PaintSurface top = PaintSurface.of(new BlockPos(0, 0, 0), Direction.UP);
        AABB touching = new AABB(0.2D, 1.0D, 0.2D, 0.8D, 2.0D, 0.8D);
        AABB floating = new AABB(0.2D, 1.5D, 0.2D, 0.8D, 2.5D, 0.8D);
        AABB buried = new AABB(0.2D, 0.9D, 0.2D, 0.8D, 1.9D, 0.8D);
        helper.assertTrue(Math.abs(top.gap(touching)) < 1.0E-9D, "a box sitting on the face has zero gap");
        helper.assertTrue(Math.abs(top.gap(floating) - 0.5D) < 1.0E-9D, "a floating box reports its height");
        helper.assertTrue(Math.abs(top.gap(buried) + 0.1D) < 1.0E-9D, "a buried box reports a negative gap");
        helper.assertTrue(top.overlaps(touching, 0.0D), "the box is inside the face rectangle");
        helper.assertTrue(!top.overlaps(new AABB(1.2D, 1.0D, 0.2D, 1.8D, 2.0D, 0.8D), 0.05D),
                "a box past the edge does not overlap");
        helper.assertTrue(top.overlaps(new AABB(1.2D, 1.0D, 0.2D, 1.8D, 2.0D, 0.8D), 0.6D),
                "the keep margin lets a box just past the edge stay supported");

        PaintSurface ceiling = PaintSurface.of(new BlockPos(0, 3, 0), Direction.DOWN);
        AABB below = new AABB(0.2D, 1.2D, 0.2D, 0.8D, 3.0D, 0.8D);
        helper.assertTrue(Math.abs(ceiling.gap(below)) < 1.0E-9D, "a box under a ceiling has zero gap");
        helper.assertTrue(GravityDirectionUtil.forFace(Direction.DOWN) == Direction.UP,
                "a painted ceiling pulls objects upward");
        helper.assertTrue(ceiling.gravity() == Direction.UP, "surface gravity is the face opposite");
        helper.succeed();
    }

    // ------------------------------------------------------------------ 方向数学

    @GameTest(template = "empty")
    public static void inputMatchesVanillaOnNormalGround(GameTestHelper helper) {
        checkInput(helper, 0.0F, new Vec3(0.0D, 0.0D, 1.0D), new Vec3(0.0D, 0.0D, 1.0D));
        checkInput(helper, 0.0F, new Vec3(1.0D, 0.0D, 0.0D), new Vec3(1.0D, 0.0D, 0.0D));
        checkInput(helper, 90.0F, new Vec3(0.0D, 0.0D, 1.0D), new Vec3(-1.0D, 0.0D, 0.0D));
        checkInput(helper, 180.0F, new Vec3(0.0D, 0.0D, -1.0D), new Vec3(0.0D, 0.0D, 1.0D));
        checkInput(helper, 180.0F, new Vec3(0.0D, 0.0D, 1.0D), new Vec3(0.0D, 0.0D, -1.0D));
        helper.succeed();
    }

    private static void checkInput(GameTestHelper helper, float yaw, Vec3 raw, Vec3 expected) {
        Vec3 actual = GravityDirectionUtil.inputDirection(Direction.DOWN, yaw, raw);
        helper.assertTrue(actual.distanceToSqr(expected) < 1.0E-6D,
                "input " + raw + " at yaw " + yaw + " should map to " + expected + " but was " + actual);
    }

    @GameTest(template = "empty")
    public static void wallGravityKeepsInputOnTheWallPlane(GameTestHelper helper) {
        for (float yaw = 0.0F; yaw < 360.0F; yaw += 45.0F) {
            Vec3 forward = GravityDirectionUtil.inputDirection(Direction.WEST, yaw, new Vec3(0.0D, 0.0D, 1.0D));
            helper.assertTrue(Math.abs(forward.x) < 1.0E-6D, "WASD input never points into a west wall: " + forward);
            helper.assertTrue(forward.lengthSqr() > 0.99D, "a non-degenerate input stays unit length: " + forward);
        }
        // 与墙面平行时（朝北），主观前方就是世界北方
        Vec3 north = GravityDirectionUtil.inputDirection(Direction.WEST, 180.0F, new Vec3(0.0D, 0.0D, 1.0D));
        helper.assertTrue(north.distanceToSqr(new Vec3(0.0D, 0.0D, -1.0D)) < 1.0E-6D, "north stays north: " + north);
        // 视线正对墙面时（朝西）退化，退回世界竖直方向，保证 W 仍沿墙面向上
        Vec3 degenerate = GravityDirectionUtil.inputDirection(Direction.WEST, 90.0F, new Vec3(0.0D, 0.0D, 1.0D));
        helper.assertTrue(Math.abs(degenerate.x) < 1.0E-6D && degenerate.lengthSqr() > 0.99D,
                "looking into the wall still yields a usable direction: " + degenerate);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void cameraRollPutsTheSubjectiveGroundBelow(GameTestHelper helper) {
        Vec3 worldUp = new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 facingNorthUp = new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 facingNorthRight = new Vec3(1.0D, 0.0D, 0.0D);
        helper.assertTrue(Math.abs(GravityDirectionUtil.cameraRoll(worldUp, facingNorthUp, facingNorthRight)) < 1.0E-3D,
                "normal ground needs no roll");
        float wall = GravityDirectionUtil.cameraRoll(new Vec3(1.0D, 0.0D, 0.0D), facingNorthUp, facingNorthRight);
        helper.assertTrue(Math.abs(Math.abs(wall) - 90.0F) < 1.0E-3F, "a wall rolls the camera by 90 degrees: " + wall);
        float ceiling = GravityDirectionUtil.cameraRoll(new Vec3(0.0D, -1.0D, 0.0D), facingNorthUp, facingNorthRight);
        helper.assertTrue(Math.abs(Math.abs(ceiling) - 180.0F) < 1.0E-3F, "a ceiling rolls the camera upside down: " + ceiling);
        // 平滑过渡应当单调逼近目标且不越过
        Vec3 start = new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 target = new Vec3(1.0D, 0.0D, 0.0D);
        Vec3 step = GravityDirectionUtil.approach(start, target, 0.5F);
        helper.assertTrue(step.lengthSqr() > 0.99D && step.lengthSqr() < 1.01D, "approach keeps unit length: " + step);
        helper.assertTrue(step.x > 0.4D && step.y > 0.4D, "approach moves along the shortest arc: " + step);
        helper.assertTrue(GravityDirectionUtil.approach(start, target, 1.0F).distanceToSqr(target) < 1.0E-9D,
                "full amount reaches the target");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void gravityFollowsTheFaceNormal(GameTestHelper helper) {
        Map<Direction, Direction> expected = new HashMap<>();
        expected.put(Direction.UP, Direction.DOWN);
        expected.put(Direction.DOWN, Direction.UP);
        expected.put(Direction.EAST, Direction.WEST);
        expected.put(Direction.WEST, Direction.EAST);
        expected.put(Direction.NORTH, Direction.SOUTH);
        expected.put(Direction.SOUTH, Direction.NORTH);
        for (Map.Entry<Direction, Direction> entry : expected.entrySet()) {
            Direction gravity = GravityDirectionUtil.forFace(entry.getKey());
            helper.assertTrue(gravity == entry.getValue(),
                    "painting the " + entry.getKey() + " face should pull objects " + entry.getValue());
            helper.assertTrue(GravityDirectionUtil.surfaceFace(gravity) == entry.getKey(),
                    "gravity " + gravity + " maps back to the " + entry.getKey() + " face");
            helper.assertTrue(GravityDirectionUtil.byOrdinal(gravity.ordinal()) == gravity,
                    "network ordinals follow the Direction order");
        }
        helper.assertTrue(GravityDirectionUtil.down(Direction.DOWN).distanceToSqr(new Vec3(0.0D, -1.0D, 0.0D)) < 1.0E-9D,
                "down gravity pulls along -Y");
        helper.assertTrue(GravityDirectionUtil.up(Direction.UP).distanceToSqr(new Vec3(0.0D, -1.0D, 0.0D)) < 1.0E-9D,
                "up gravity points the subjective up along -Y");
        helper.succeed();
    }

    // ------------------------------------------------------------------ 客户端副本

    @GameTest(template = "empty")
    public static void clientCacheMirrorsTheServerMask(GameTestHelper helper) {
        ResourceLocation overworld = ResourceLocation.withDefaultNamespace("overworld");
        ResourceLocation nether = ResourceLocation.withDefaultNamespace("the_nether");
        GravityPaintCache.clear();
        BlockPos pos = new BlockPos(37, 70, -12);
        long chunkKey = net.minecraft.world.level.ChunkPos.asLong(pos);
        int mask = GravityPaintData.bit(Direction.NORTH) | GravityPaintData.bit(Direction.UP);
        GravityPaintCache.putChunk(overworld, chunkKey, new long[]{pos.asLong(), mask});
        helper.assertTrue(GravityPaintCache.isPainted(overworld, pos, Direction.NORTH), "chunk sync paints the face");
        helper.assertTrue(GravityPaintCache.isPainted(overworld, pos, Direction.UP), "chunk sync keeps both faces");
        helper.assertTrue(!GravityPaintCache.isPainted(overworld, pos, Direction.EAST), "other faces stay clean");
        GravityPaintCache.setMask(overworld, pos, GravityPaintData.bit(Direction.EAST));
        helper.assertTrue(GravityPaintCache.isPainted(overworld, pos, Direction.EAST), "updates replace the mask");
        helper.assertTrue(!GravityPaintCache.isPainted(overworld, pos, Direction.NORTH), "cleared faces are gone");
        helper.assertTrue(!GravityPaintCache.isPainted(nether, pos, Direction.EAST), "another dimension is untouched");
        GravityPaintCache.putChunk(overworld, chunkKey, new long[0]);
        helper.assertTrue(GravityPaintCache.mask(overworld, pos) == 0, "an empty chunk payload clears the chunk");
        GravityPaintCache.clear();
        helper.assertTrue(GravityPaintCache.mask(overworld, pos) == 0, "logout clears the cache");
        helper.succeed();
    }

    // ------------------------------------------------------------------ 掉落物

    @GameTest(template = "empty")
    public static void paintedWallHoldsDroppedItems(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos wall = helper.absolutePos(new BlockPos(2, 3, 2));
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        GravityPaintData.get(level).setFace(wall, Direction.EAST, true);
        // 即使物品初速度为零，接触油漆面也要被吸附。
        double x = wall.getX() + 1.0D + 0.13D;
        double y = wall.getY() + 0.4D;
        double z = wall.getZ() + 0.5D;
        ItemEntity item = new ItemEntity(level, x, y, z, new ItemStack(Items.DIAMOND));
        item.setDeltaMovement(Vec3.ZERO);
        level.addFreshEntity(item);
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(item.isAlive(), "the dropped item should still exist");
            Direction gravity = GravityManager.gravityOf(item);
            helper.assertTrue(gravity == Direction.WEST,
                    "the painted wall should become the item's floor, but gravity was " + gravity
                            + " position=" + item.position() + " ticks=" + item.tickCount
                            + " paint=" + GravityPaintRules.maskAt(level, wall) + " wall=" + level.getBlockState(wall));
            helper.assertTrue(Math.abs(item.getY() - y) < 0.35D,
                    "the item must not fall towards the world floor, y moved from " + y + " to " + item.getY());
            helper.assertTrue(item.getX() - wall.getX() - 1.0D < 0.2D,
                    "the item should rest against the painted face, x = " + item.getX());
            GravityPaintData.get(level).clearBlock(wall);
            item.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "gravity_arena")
    public static void allPaintFacesAcquireFromStationaryContactAndJumpKeepsGravity(GameTestHelper helper) {
        BlockPos block = helper.absolutePos(new BlockPos(8, 6, 8));
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) for (int y = -4; y <= 4; y++)
            helper.getLevel().setBlockAndUpdate(block.offset(x, y, z), Blocks.AIR.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(block, Blocks.STONE.defaultBlockState());
        var data = GravityPaintData.get(helper.getLevel());
        for (Direction face : Direction.values()) {
            data.setFace(block, face, true);
            Player player = helper.makeMockPlayer();
            double x = block.getX() + .5D, y = block.getY() + .2D, z = block.getZ() + .5D;
            switch (face) {
                case UP -> y = block.getY() + 1.001D;
                case DOWN -> y = block.getY() - player.getBbHeight() - .001D;
                case EAST -> x = block.getX() + 1 + player.getBbWidth() / 2 + .001D;
                case WEST -> x = block.getX() - player.getBbWidth() / 2 - .001D;
                case SOUTH -> z = block.getZ() + 1 + player.getBbWidth() / 2 + .001D;
                case NORTH -> z = block.getZ() - player.getBbWidth() / 2 - .001D;
            }
            player.setPos(x, y, z); player.setDeltaMovement(Vec3.ZERO);
            GravityManager.serverPlayerTick(player);
            var state = GravityManager.state(player);
            helper.assertTrue(state.locked() && state.gravity() == face.getOpposite(), "Stationary contact failed for " + face
                    + "; box=" + player.getBoundingBox() + "; gap=" + PaintSurface.of(block, face).gap(player.getBoundingBox())
                    + "; mask=" + GravityPaintRules.maskAt(helper.getLevel(), block)
                    + "; fits=" + GravityPlayerGeometry.fits(player, GravityPlayerGeometry.feetOnSurface(player, PaintSurface.of(block, face)), face.getOpposite()));
            if (state.tilted()) {
                player.setOnGround(true);
                GravityPlayerPhysics.jump(player);
                double farthest = 0;
                for (int tick = 0; tick < 24; tick++) {
                    GravityPlayerPhysics.apply(player, state, Vec3.ZERO);
                    GravityManager.serverPlayerTick(player);
                    helper.assertTrue(state.gravity() == face.getOpposite(), "Jump prematurely released paint on " + face + " at " + tick);
                    farthest = Math.max(farthest, state.surface().gap(player.getBoundingBox()));
                }
                helper.assertTrue(farthest > 1.0D && player.onGround(), "Jump must leave and return to " + face);
            }
            Vec3 outside = Vec3.atCenterOf(block).add(5, 5, 0);
            player.setPos(outside.x, outside.y, outside.z);
            GravityManager.serverPlayerTick(player);
            helper.assertTrue(!GravityManager.state(player).locked(), "Leaving paint must clear state for " + face);
            GravityManager.forget(player); player.discard(); data.clearBlock(block);
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void stationaryServerContactAcquiresPaintWithoutClientVelocity(GameTestHelper helper) {
        BlockPos wall = helper.absolutePos(new BlockPos(2, 3, 2));
        helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        GravityPaintData.get(helper.getLevel()).setFace(wall, Direction.EAST, true, helper.getLevel().getBlockState(wall));
        Player player = helper.makeMockPlayer();
        player.setPos(wall.getX() + 1.301D, wall.getY() + 0.2D, wall.getZ() + 0.5D);
        player.setDeltaMovement(Vec3.ZERO);
        player.horizontalCollision = false;
        GravityManager.serverPlayerTick(player);
        helper.assertTrue(GravityManager.gravityOf(player) == Direction.WEST,
                "actual server contact must acquire paint even after movement validation clips velocity and collision flags");
        GravityManager.forget(player);
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void serverLocksPlayersToPaintAndTurnsOntoCeiling(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos wall = helper.absolutePos(new BlockPos(2, 3, 2));
        BlockPos upperWall = wall.above();
        BlockPos ceiling = wall.offset(1, 2, 0);
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(upperWall, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(ceiling, Blocks.STONE.defaultBlockState());
        GravityPaintData data = GravityPaintData.get(level);
        data.setFace(wall, Direction.EAST, true, level.getBlockState(wall));
        data.setFace(upperWall, Direction.EAST, true, level.getBlockState(upperWall));
        data.setFace(ceiling, Direction.DOWN, true, level.getBlockState(ceiling));
        Player player = helper.makeMockPlayer();
        player.setPos(wall.getX() + 1.3D, wall.getY() + 0.2D, wall.getZ() + 0.5D);
        player.setDeltaMovement(-0.1D, 0.0D, 0.0D);
        GravityManager.serverPlayerTick(player);
        GravityState state = GravityManager.state(player);
        helper.assertTrue(state.gravity() == Direction.WEST, "server must acquire the painted wall");
        helper.assertTrue(Math.abs(player.getBoundingBox().getXsize() - player.getDimensions(player.getPose()).height) < 0.01D,
                "wall gravity turns the player's height onto the X axis");
        helper.assertTrue(player.getEyePosition(1.0F).x > player.getX() + 1.0D,
                "the eye follows subjective up, away from the wall");
        helper.assertTrue(player.getEyePosition().x > player.getX() + 1.0D,
                "non-interpolated interaction rays start at the subjective eye");
        player.setYRot(90.0F);
        player.setYHeadRot(90.0F);
        Vec3 look = player.getLookAngle();
        Vec3 view = player.getViewVector(1.0F);
        helper.assertTrue(look.y > 0.9D && view.y > 0.9D,
                "looking into the wall rotates the interaction ray up the wall: " + look + ", " + view);
        GravityManager.forget(player);
        state = GravityManager.state(player);
        helper.assertTrue(state.gravity() == Direction.WEST, "the player's surface survives state reload");
        player.setPos(player.getX(), upperWall.getY() + 0.7D, player.getZ());
        state.setBlockedMask(GravityPaintData.bit(Direction.DOWN));
        GravityManager.serverPlayerTick(player);
        helper.assertTrue(state.gravity() == Direction.UP, "a blocked ceiling becomes the new floor");
        helper.assertTrue(player.getEyePosition(1.0F).y < player.getY() - 1.0D,
                "ceiling gravity places the player's eye below the feet");
        state.setBlockedMask(0);
        GravityManager.serverPlayerTick(player);
        helper.assertTrue(state.gravity() == Direction.UP, "the new floor stays locked without oscillation");
        data.clearBlock(wall);
        data.clearBlock(upperWall);
        data.clearBlock(ceiling);
        GravityManager.serverPlayerTick(player);
        helper.assertTrue(state.gravity() == Direction.DOWN, "gravity returns to normal when the painted path ends");
        GravityManager.forget(player);
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void idlePlayerAcceleratesTowardsPaintedWall(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos wall = helper.absolutePos(new BlockPos(2, 3, 2));
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        Player player = helper.makeMockPlayer();
        player.setPos(wall.getX() + 1.3D + GravityPaintTuning.CONTACT_EPS,
                wall.getY() + 0.1D, wall.getZ() + 0.5D);
        player.setDeltaMovement(Vec3.ZERO);
        GravityState state = GravityManager.state(player);
        state.lock(PaintSurface.of(wall, Direction.EAST));
        GravityPlayerPhysics.apply(player, state, Vec3.ZERO);
        helper.assertTrue(player.getDeltaMovement().x < -0.06D,
                "subjective gravity must accelerate the idle player towards the west wall");
        GravityManager.forget(player);
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void serverCountsFallAlongTheWallGravityAxis(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos wall = helper.absolutePos(new BlockPos(2, 3, 2));
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        GravityPaintData data = GravityPaintData.get(level);
        data.setFace(wall, Direction.EAST, true, level.getBlockState(wall));
        Player player = helper.makeMockPlayer();
        GravityState state = GravityManager.state(player);
        state.lock(PaintSurface.of(wall, Direction.EAST));
        player.setPos(wall.getX() + 1.0D + 3.5D, wall.getY() + 0.5D, wall.getZ() + 0.5D);
        GravityManager.serverPlayerTick(player);
        player.setPos(wall.getX() + 1.0D + 1.0D, player.getY(), player.getZ());
        GravityManager.serverPlayerTick(player);
        helper.assertTrue(state.gravity() == Direction.WEST && state.fallDistance() > 2.4F,
                "horizontal world displacement accumulates subjective fall distance");
        player.setPos(wall.getX() + 1.001D, player.getY(), player.getZ());
        GravityManager.serverPlayerTick(player);
        helper.assertTrue(state.fallDistance() == 0.0F,
                "touching the painted wall settles the subjective fall");
        data.clearBlock(wall);
        GravityManager.forget(player);
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tossedItemKeepsItsPaintedSurfaceAcrossEntityReload(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos wall = helper.absolutePos(new BlockPos(2, 3, 2));
        level.setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        GravityPaintData data = GravityPaintData.get(level);
        data.setFace(wall, Direction.EAST, true, level.getBlockState(wall));
        Player player = helper.makeMockPlayer();
        player.setPos(wall.getX() + 1.3D, wall.getY(), wall.getZ() + 0.5D);
        GravityManager.state(player).lock(PaintSurface.of(wall, Direction.EAST));
        ItemEntity item = new ItemEntity(level, player.getX(), player.getY() + 1.0D, player.getZ(),
                new ItemStack(Items.DIAMOND));
        GravityManager.inheritToss(player, item);
        helper.assertTrue(GravityManager.gravityOf(item) == Direction.WEST, "toss inherits the player's floor");
        CompoundTag serialized = item.saveWithoutId(new CompoundTag());
        ItemEntity restored = new ItemEntity(level, item.getX(), item.getY(), item.getZ(), new ItemStack(Items.DIAMOND));
        restored.load(serialized);
        GravityManager.forget(item);
        helper.assertTrue(GravityManager.state(restored).surface().equals(PaintSurface.of(wall, Direction.EAST)),
                "entity save/load restores the same painted face");
        GravityManager.forget(player);
        GravityManager.forget(item);
        GravityManager.forget(restored);
        player.discard();
        item.discard();
        restored.discard();
        data.clearBlock(wall);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void wallWalkingKeepsGroundAndJumpLeavesTheSurface(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos wall = helper.absolutePos(new BlockPos(0, 2, 1));
        for (int z = 0; z < 3; z++) {
            BlockPos pos = wall.offset(0, 0, z);
            level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            GravityPaintData.get(level).setFace(pos, Direction.EAST, true, level.getBlockState(pos));
        }
        Player player = helper.makeMockPlayer();
        GravityManager.state(player).lock(PaintSurface.of(wall, Direction.EAST));
        player.setPos(wall.getX() + 1.001D, wall.getY() + 0.5D, wall.getZ() + 0.4D);
        player.setSpeed(0.1F);
        player.setYRot(0);
        player.setDeltaMovement(-0.08D, 0, 0);
        Vec3 start = player.position();
        for (int tick = 0; tick < 8; tick++) {
            GravityPlayerPhysics.pushOut(player);
            player.travel(new Vec3(0, 0, 1));
            helper.assertTrue(player.onGround(), "wall contact must remain subjective ground at tick " + tick);
            helper.assertTrue(!player.horizontalCollision, "support wall must not cancel sprint as a horizontal obstacle");
            helper.assertTrue(Math.abs(player.getX() - wall.getX() - 1) < 0.002D, "feet must not oscillate away from wall");
        }
        helper.assertTrue(player.getZ() - start.z > 0.8D, "normal walking must make substantial progress");
        player.jumpFromGround();
        helper.assertTrue(player.getDeltaMovement().x > 0.4D, "jump impulse must point away from wall");
        player.travel(Vec3.ZERO);
        helper.assertTrue(!player.onGround() && player.getX() > start.x + 0.3D, "jump must actually leave support");
        helper.assertTrue(level.noCollision(player), "walking and jumping must keep a collision-free body");
        GravityManager.forget(player);
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void ceilingGroundAndJumpUseOppositeWorldY(GameTestHelper helper) {
        BlockPos ceiling = helper.absolutePos(new BlockPos(2, 4, 2));
        for (int y = 1; y <= 3; y++) helper.getLevel().setBlockAndUpdate(ceiling.below(y), Blocks.AIR.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(ceiling, Blocks.STONE.defaultBlockState());
        Player player = helper.makeMockPlayer();
        GravityManager.state(player).lock(PaintSurface.of(ceiling, Direction.DOWN));
        player.setPos(ceiling.getX() + 0.5D, ceiling.getY() - 0.001D, ceiling.getZ() + 0.5D);
        player.setDeltaMovement(0, 0.08D, 0);
        GravityPlayerPhysics.apply(player, GravityManager.state(player), Vec3.ZERO);
        helper.assertTrue(player.onGround(), "ceiling collision must count as grounded");
        player.jumpFromGround();
        helper.assertTrue(player.getDeltaMovement().y < -0.4D, "ceiling jump points down in world space");
        GravityPlayerPhysics.apply(player, GravityManager.state(player), Vec3.ZERO);
        helper.assertTrue(!player.onGround() && player.getY() < ceiling.getY() - 0.3D,
                "ceiling jump moves the body: feet=" + player.position() + " ceiling=" + ceiling + " ground="
                        + player.onGround() + " box=" + player.getBoundingBox() + " motion=" + player.getDeltaMovement());
        GravityManager.forget(player);
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void creativeFlightAcquiresPaintAndAscendsAlongLocalUp(GameTestHelper helper) {
        BlockPos wall = helper.absolutePos(new BlockPos(0, 2, 1));
        helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        GravityPaintData.get(helper.getLevel()).setFace(wall, Direction.EAST, true);
        Player player = helper.makeMockPlayer();
        player.getAbilities().flying = true;
        player.setPos(wall.getX() + 1.3D, wall.getY(), wall.getZ() + 0.5D);
        player.setDeltaMovement(-0.1D, 0, 0);
        GravityManager.serverPlayerTick(player);
        helper.assertTrue(GravityManager.gravityOf(player) == Direction.WEST, "creative flight must acquire wall paint");
        Vec3 start = player.position();
        player.setDeltaMovement(GravityDirectionUtil.toWorld(new Vec3(0, 0.15D, 0), Direction.WEST));
        player.travel(Vec3.ZERO);
        helper.assertTrue(player.getX() > start.x + 0.14D && Math.abs(player.getY() - start.y) < 1.0E-6D,
                "creative ascent follows head direction without a world-Y wrapper");
        helper.assertTrue(player.getAbilities().flying && !player.onGround(), "attachment must preserve creative flight");
        GravityManager.forget(player);
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void jumpingAcrossPaintedTilesKeepsGravity(GameTestHelper helper) {
        BlockPos wall = helper.absolutePos(new BlockPos(0, 2, 1));
        for (int z = 0; z < 3; z++) {
            helper.getLevel().setBlockAndUpdate(wall.offset(0, 0, z), Blocks.STONE.defaultBlockState());
            GravityPaintData.get(helper.getLevel()).setFace(wall.offset(0, 0, z), Direction.EAST, true);
        }
        Player player = helper.makeMockPlayer();
        GravityManager.state(player).lock(PaintSurface.of(wall, Direction.EAST));
        player.setPos(wall.getX() + 2.2D, wall.getY() + 0.5D, wall.getZ() + 2.5D);
        Vec3 before = player.position();
        GravityManager.serverPlayerTick(player);
        helper.assertTrue(GravityManager.gravityOf(player) == Direction.WEST, "jump crossing tiles must not detach over continuous paint");
        helper.assertTrue(player.position().distanceToSqr(before) < 1.0E-12D, "support handover must not teleport airborne feet");
        GravityManager.forget(player);
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void tiltedPoseAndOverlayUseTheActualBody(GameTestHelper helper) {
        BlockPos wall = helper.absolutePos(new BlockPos(0, 2, 1));
        helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        GravityPaintData.get(helper.getLevel()).setFace(wall, Direction.EAST, true);
        Player player = helper.makeMockPlayer();
        GravityManager.state(player).lock(PaintSurface.of(wall, Direction.EAST));
        player.setPos(wall.getX() + 1.001D, wall.getY() + 0.5D, wall.getZ() + 0.5D);
        player.tick();
        helper.assertTrue(player.getPose() == Pose.STANDING && helper.getLevel().noCollision(player,
                        GravityPlayerGeometry.poseBox(player, Pose.CROUCHING, Direction.WEST)),
                "painted wall must not force swimming/crawling pose: " + player.getPose() + " gravity=" + GravityManager.gravityOf(player));
        Vec3 before = player.getDeltaMovement();
        GravityPlayerPhysics.pushOut(player);
        helper.assertTrue(player.getDeltaMovement().equals(before), "safe wall support must not trigger anti-suffocation push");
        helper.assertTrue(GravityPlayerGeometry.viewBlockingBlock(player, player.getEyePosition()) == null,
                "support wall must not create a false black overlay");
        BlockPos eyeBlock = BlockPos.containing(player.getEyePosition());
        helper.getLevel().setBlockAndUpdate(eyeBlock, Blocks.STONE.defaultBlockState());
        helper.assertTrue(GravityPlayerGeometry.viewBlockingBlock(player, player.getEyePosition()) != null,
                "real eye occlusion must still be detected");
        GravityManager.forget(player);
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "gravity_room")
    public static void unsafeReleasePreservesBodyUntilAnExitOpens(GameTestHelper helper) {
        BlockPos base = helper.absolutePos(new BlockPos(0, 1, 0));
        for (int x = 0; x < 7; x++) for (int y = 0; y < 7; y++) for (int z = 0; z < 7; z++)
            helper.getLevel().setBlockAndUpdate(base.offset(x, y, z), Blocks.STONE.defaultBlockState());
        for (int x = 2; x <= 4; x++) helper.getLevel().setBlockAndUpdate(base.offset(x, 3, 3), Blocks.AIR.defaultBlockState());
        Player player = helper.makeMockPlayer();
        GravityManager.state(player).lock(PaintSurface.of(base.offset(1, 3, 3), Direction.EAST));
        player.setPos(base.getX() + 2.001D, base.getY() + 3.5D, base.getZ() + 3.5D);
        helper.assertTrue(helper.getLevel().noCollision(player), "horizontal body fits test corridor");
        helper.assertTrue(GravityPlayerGeometry.safeOrdinaryFeet(player) == null, "there is no upright position in search radius");
        GravityManager.serverPlayerTick(player);
        helper.assertTrue(GravityManager.gravityOf(player) == Direction.WEST && helper.getLevel().noCollision(player),
                "failed release must preserve safe orientation rather than embed body");
        for (int x = 4; x <= 5; x++) for (int y = 2; y <= 4; y++)
            helper.getLevel().setBlockAndUpdate(base.offset(x, y, 3), Blocks.AIR.defaultBlockState());
        GravityManager.serverPlayerTick(player);
        helper.assertTrue(GravityManager.gravityOf(player) == Direction.DOWN && helper.getLevel().noCollision(player),
                "release retries and uses a safe sideways exit when one opens");
        GravityManager.forget(player);
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void scaledWallBodyUsesEffectiveDimensions(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        EntityScale.setLevel(player, 0);
        player.refreshDimensions();
        BlockPos wall = helper.absolutePos(new BlockPos(1, 2, 1));
        GravityManager.state(player).lock(PaintSurface.of(wall, Direction.EAST));
        player.setPos(wall.getX() + 1.001D, wall.getY() + 0.5D, wall.getZ() + 0.5D);
        helper.assertTrue(Math.abs(player.getBbHeight() - 0.9D) < 0.001D, "fixture has half-sized effective height");
        helper.assertTrue(Math.abs(player.getBoundingBox().getXsize() - 0.9D) < 0.001D,
                "wall body must retain shrink-ray size");
        AABB crouch = GravityPlayerGeometry.poseBox(player, Pose.CROUCHING, Direction.WEST);
        helper.assertTrue(Math.abs(crouch.getXsize() - 0.75D) < 0.001D, "candidate crouch shape must use same scale");
        helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        GravityPaintData.get(helper.getLevel()).setFace(wall, Direction.EAST, true);
        EntityScale.setLevel(player, 4);
        player.refreshDimensions();
        player.setPos(wall.getX() + 2.6D, wall.getY() + 0.5D, wall.getZ() + 0.5D);
        GravityManager.serverPlayerTick(player);
        helper.assertTrue(GravityManager.gravityOf(player) == Direction.WEST,
                "an enlarged player's higher jump must retain its painted floor");
        GravityManager.forget(player);
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void wallDropStartsAtEyeAndFollowsAim(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        BlockPos wall = helper.absolutePos(new BlockPos(0, 2, 1));
        GravityManager.state(player).lock(PaintSurface.of(wall, Direction.EAST));
        player.setPos(wall.getX() + 1.001D, wall.getY() + 0.5D, wall.getZ() + 0.5D);
        player.setYRot(90);
        player.setYHeadRot(90);
        player.setXRot(0);
        ItemEntity item = player.drop(new ItemStack(Items.DIAMOND), false, false);
        helper.assertTrue(item != null, "drop should create an entity");
        Vec3 expected = player.getEyePosition().subtract(GravityManager.state(player).up().scale(0.3D));
        helper.assertTrue(item.position().distanceToSqr(expected) < 1.0E-10D, "drop must start below oriented eye");
        // Vanilla adds an upward lob and random spread; its cone can reach about 34 degrees.
        helper.assertTrue(item.getDeltaMovement().normalize().dot(player.getLookAngle()) > 0.8D,
                "drop velocity must follow actual oriented aim");
        item.discard();
        GravityManager.forget(player);
        player.discard();
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void replacedBlockCannotRecoverOldPaintBeforePurge(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        ServerLevel level = helper.getLevel();
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        GravityPaintData data = GravityPaintData.get(level);
        data.setFace(pos, Direction.EAST, true, level.getBlockState(pos));
        level.setBlockAndUpdate(pos, Blocks.MOVING_PISTON.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        helper.assertTrue(data.mask(pos) == 0, "same-type replacement through piston state must lose old paint immediately");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void cardinalFramesPreservePrecisionAndRejectStaleSync(GameTestHelper helper) {
        Vec3 vector = new Vec3(30000000.125D, -63.375D, -29999999.875D);
        for (Direction direction : Direction.values()) {
            Vec3 transformed = GravityDirectionUtil.toLocal(GravityDirectionUtil.toWorld(vector, direction), direction);
            helper.assertTrue(transformed.distanceToSqr(vector) < 1.0E-18D, "cardinal transform must not round large coordinates: " + direction);
        }
        GravityState state = new GravityState();
        helper.assertTrue(state.acceptServerSequence(4) && !state.acceptServerSequence(3)
                && !state.acceptServerSequence(4) && state.acceptServerSequence(5), "stale state packets cannot undo server transitions");
        helper.succeed();
    }

    @GameTest(template = "gravity_arena")
    public static void descendingPaintedStepsKeepGravityInEveryFrame(GameTestHelper helper) {
        for (Direction face : Direction.values()) for (Direction along : Direction.values()) {
            if (face.getAxis() == along.getAxis()) continue;
            BlockPos start = clearTransitionArena(helper);
            Vec3 tangent = Vec3.atLowerCornerOf(along.getNormal());
            for (int i = 0; i < 4; i++) paint(helper, start.relative(along, i).relative(face.getOpposite(), i), face);
            Player player = attachedPlayer(helper, start, face);
            Vec3 before = player.position();
            double falling = .08D;
            for (int tick = 0; tick < 24; tick++) {
                player.move(MoverType.SELF, tangent.scale(.13D).add(GravityManager.state(player).down().scale(falling)));
                falling = player.onGround() ? .08D : (falling + .08D) * .98D;
                // Reproduce movement-packet validation clipping both input velocity and flags.
                player.setDeltaMovement(Vec3.ZERO);
                GravityManager.serverPlayerTick(player);
                helper.assertTrue(GravityManager.state(player).locked() && GravityManager.gravityOf(player) == face.getOpposite(),
                        "descending step lost paint: " + face + " tick=" + tick + " feet=" + player.position());
                helper.assertTrue(helper.getLevel().noCollision(player), "descending step embedded the body: " + face);
            }
            Vec3 moved = player.position().subtract(before);
            helper.assertTrue(moved.dot(tangent) > 2.8D && moved.dot(Vec3.atLowerCornerOf(face.getOpposite().getNormal())) > 1.5D,
                    "descent must physically move across and down the staircase: " + face + " moved=" + moved);
            discardPlayer(player);
        }
        helper.succeed();
    }

    @GameTest(template = "gravity_arena")
    public static void ascendingPaintedStepsMoveTheBodyInEveryFrame(GameTestHelper helper) {
        for (Direction face : Direction.values()) for (Direction along : Direction.values()) {
            if (face.getAxis() == along.getAxis()) continue;
            BlockPos start = clearTransitionArena(helper);
            Vec3 tangent = Vec3.atLowerCornerOf(along.getNormal());
            BlockPos next = start.relative(face).relative(along);
            paint(helper, start, face); paint(helper, next, face);
            Player player = attachedPlayer(helper, start, face);
            Vec3 before = player.position();
            for (int tick = 0; tick < 5; tick++) {
                player.move(MoverType.SELF, tangent.scale(.2D).add(GravityManager.state(player).down().scale(.08D)));
                GravityManager.serverPlayerTick(player);
                helper.assertTrue(GravityManager.gravityOf(player) == face.getOpposite() && helper.getLevel().noCollision(player),
                        "ascending step changed frame or embedded the body: " + face);
            }
            Vec3 moved = player.position().subtract(before);
            helper.assertTrue(moved.dot(tangent) > .9D && moved.dot(Vec3.atLowerCornerOf(face.getNormal())) > .99D,
                    "painted one-block step must be crossed with real collision movement: " + face + " moved=" + moved);
            helper.assertTrue(GravityManager.state(player).surface().pos().equals(next), "upper tread must become support: " + face);
            discardPlayer(player);
        }
        helper.succeed();
    }

    @GameTest(template = "gravity_arena")
    public static void serverValidatesCombinedPaintedStepDisplacementInEveryFrame(GameTestHelper helper) {
        for (Direction face : Direction.values()) for (Direction along : Direction.values()) {
            if (face.getAxis() == along.getAxis()) continue;
            BlockPos start = clearTransitionArena(helper);
            paint(helper, start, face); paint(helper, start.relative(face).relative(along), face);
            Player player = attachedPlayer(helper, start, face);
            Vec3 tangent = Vec3.atLowerCornerOf(along.getNormal());
            Vec3 nearEdge = player.position().add(tangent.scale(.19D));
            player.setPos(nearEdge.x, nearEdge.y, nearEdge.z);
            // The server receives the client's complete step: rise and walk in one move.
            Vec3 intended = tangent.scale(.3D).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.999D));
            player.move(MoverType.PLAYER, intended);
            Vec3 actual = player.position().subtract(nearEdge);
            helper.assertTrue(actual.distanceToSqr(intended) < 1.0E-10D && helper.getLevel().noCollision(player),
                    "server clipped a legal step packet: " + face + " along=" + along + " expected=" + intended + " actual=" + actual);
            discardPlayer(player);
        }
        helper.succeed();
    }

    @GameTest(template = "gravity_arena")
    public static void allPaintedConvexEdgesTurnBothWaysWithoutOscillation(GameTestHelper helper) {
        BlockPos block = clearTransitionArena(helper);
        for (Direction first : Direction.values()) for (Direction second : Direction.values()) {
            if (first.getAxis() == second.getAxis()) continue;
            GravityPaintData.get(helper.getLevel()).clearBlock(block);
            paint(helper, block, first); paint(helper, block, second);
            Player player = attachedPlayer(helper, block, first);
            Vec3 n1 = Vec3.atLowerCornerOf(first.getNormal()), n2 = Vec3.atLowerCornerOf(second.getNormal());
            Vec3 local = GravityDirectionUtil.toLocal(n2, first.getOpposite());
            player.setYRot((float) Math.toDegrees(Math.atan2(-local.x, local.z)));
            Vec3 past = player.position().add(n2.scale(.56D));
            player.setPos(past.x, past.y, past.z);
            player.setDeltaMovement(n2.scale(.12D).subtract(n1.scale(.08D)));
            GravityManager.serverPlayerTick(player);
            helper.assertTrue(GravityManager.gravityOf(player) == second.getOpposite() && helper.getLevel().noCollision(player),
                    "convex edge failed: " + first + " -> " + second);
            helper.assertTrue(player.getDeltaMovement().dot(n1) < -.11D,
                    "forward momentum must continue around the edge rather than fly away: " + first + " -> " + second);
            helper.assertTrue(GravityDirectionUtil.inputDirection(second.getOpposite(), player.getYRot(), new Vec3(0, 0, 1)).dot(n1) < -.99D,
                    "forward input must follow the same turn: " + first + " -> " + second);
            for (int tick = 0; tick < 8; tick++) {
                player.setDeltaMovement(Vec3.ZERO);
                GravityManager.serverPlayerTick(player);
                helper.assertTrue(GravityManager.gravityOf(player) == second.getOpposite(), "corner must not oscillate while idle");
            }
            past = player.position().add(n1.scale(.06D));
            player.setPos(past.x, past.y, past.z);
            player.setDeltaMovement(n1.scale(.12D).subtract(n2.scale(.08D)));
            GravityManager.serverPlayerTick(player);
            helper.assertTrue(GravityManager.gravityOf(player) == first.getOpposite() && helper.getLevel().noCollision(player),
                    "reverse edge failed: " + second + " -> " + first);
            discardPlayer(player);
        }
        helper.succeed();
    }

    @GameTest(template = "gravity_arena")
    public static void allPaintedConcaveCornersStillAcquireFromClippedContact(GameTestHelper helper) {
        for (Direction first : Direction.values()) for (Direction along : Direction.values()) {
            if (first.getAxis() == along.getAxis()) continue;
            BlockPos start = clearTransitionArena(helper);
            BlockPos obstacle = start.relative(first).relative(along);
            Direction target = along.getOpposite();
            paint(helper, start, first); paint(helper, obstacle, target);
            Player player = attachedPlayer(helper, start, first);
            Vec3 feet = player.position().add(Vec3.atLowerCornerOf(along.getNormal()).scale(.5D - player.getBbWidth() / 2D - .001D));
            player.setPos(feet.x, feet.y, feet.z);
            player.setDeltaMovement(Vec3.ZERO);
            player.horizontalCollision = false;
            GravityManager.serverPlayerTick(player);
            helper.assertTrue(GravityManager.gravityOf(player) == target.getOpposite() && helper.getLevel().noCollision(player),
                    "concave contact failed: " + first + " -> " + target);
            GravityManager.serverPlayerTick(player);
            helper.assertTrue(GravityManager.gravityOf(player) == target.getOpposite(), "concave corner must remain stable");
            discardPlayer(player);
        }
        helper.succeed();
    }

    @GameTest(template = "gravity_arena")
    public static void paintedContinuationWinsOverTheOldBlocksSide(GameTestHelper helper) {
        for (Direction face : Direction.values()) {
            BlockPos start = clearTransitionArena(helper);
            Direction along = face.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
            BlockPos next = start.relative(along);
            paint(helper, start, face); paint(helper, start, along); paint(helper, next, face);
            Player player = attachedPlayer(helper, start, face);
            Vec3 feet = player.position().add(Vec3.atLowerCornerOf(along.getNormal()).scale(.56D));
            player.setPos(feet.x, feet.y, feet.z);
            GravityManager.serverPlayerTick(player);
            helper.assertTrue(GravityManager.gravityOf(player) == face.getOpposite()
                    && GravityManager.state(player).surface().pos().equals(next), "continuous painted floor must win over an outside corner: " + face);
            helper.assertTrue(player.position().distanceToSqr(feet) < 1.0E-12D, "flat handover must never move feet");
            discardPlayer(player);
        }
        helper.succeed();
    }

    @GameTest(template = "gravity_arena")
    public static void cleanGapsLargeDropsAndRemovedPaintCannotBridgeSteps(GameTestHelper helper) {
        for (Direction face : Direction.values()) for (int scenario = 0; scenario < 3; scenario++) {
            BlockPos start = clearTransitionArena(helper);
            Direction along = face.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
            int across = scenario == 0 ? 2 : 1;
            int drop = scenario == 1 ? 2 : 1;
            paint(helper, start, face);
            paint(helper, start.relative(along, across).relative(face.getOpposite(), drop), face);
            Player player = attachedPlayer(helper, start, face);
            Vec3 feet = player.position().add(Vec3.atLowerCornerOf(along.getNormal()).scale(1.6D));
            player.setPos(feet.x, feet.y, feet.z);
            if (scenario == 2) GravityPaintData.get(helper.getLevel()).clearBlock(start);
            GravityManager.serverPlayerTick(player);
            helper.assertTrue(!GravityManager.state(player).locked(), "invalid step must release rather than extend paint: " + face + " scenario=" + scenario);
            discardPlayer(player);
        }
        helper.succeed();
    }

    @GameTest(template = "gravity_arena")
    public static void cleanAndObstructedUpStepsCannotIncreaseStepHeight(GameTestHelper helper) {
        for (Direction face : Direction.values()) for (boolean obstruction : new boolean[]{false, true}) {
            BlockPos start = clearTransitionArena(helper);
            Direction along = face.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
            BlockPos next = start.relative(face).relative(along);
            paint(helper, start, face);
            helper.getLevel().setBlockAndUpdate(next, Blocks.STONE.defaultBlockState());
            if (obstruction) {
                paint(helper, next, face);
                helper.getLevel().setBlockAndUpdate(start.relative(face, 3), Blocks.STONE.defaultBlockState());
            }
            Player player = attachedPlayer(helper, start, face);
            Vec3 before = player.position();
            player.move(MoverType.SELF, Vec3.atLowerCornerOf(along.getNormal()).scale(.5D).add(GravityManager.state(player).down().scale(.08D)));
            helper.assertTrue(player.position().subtract(before).dot(Vec3.atLowerCornerOf(face.getNormal())) < .99D,
                    "unpainted or obstructed full step must not be climbed: " + face + " obstruction=" + obstruction);
            helper.assertTrue(helper.getLevel().noCollision(player), "failed step must not embed body");
            discardPlayer(player);
        }
        helper.succeed();
    }

    @GameTest(template = "gravity_arena")
    public static void obstructedPaintedCornersPreserveTheSafeFrame(GameTestHelper helper) {
        for (Direction first : Direction.values()) for (Direction second : Direction.values()) {
            if (first.getAxis() == second.getAxis()) continue;
            BlockPos block = clearTransitionArena(helper);
            paint(helper, block, first); paint(helper, block, second);
            helper.getLevel().setBlockAndUpdate(block.relative(second), Blocks.STONE.defaultBlockState());
            Player player = attachedPlayer(helper, block, first);
            Vec3 past = player.position().add(Vec3.atLowerCornerOf(second.getNormal()).scale(.56D));
            player.setPos(past.x, past.y, past.z);
            GravityManager.serverPlayerTick(player);
            helper.assertTrue(GravityManager.gravityOf(player) == first.getOpposite() && helper.getLevel().noCollision(player),
                    "unsafe corner must preserve the existing safe body: " + first + " -> " + second);
            discardPlayer(player);
        }
        helper.succeed();
    }

    @GameTest(template = "gravity_arena")
    public static void jumpingPastPaintedEdgesDoesNotSnapToTheirSides(GameTestHelper helper) {
        for (Direction first : Direction.values()) for (double height : new double[]{.01D, .4D}) {
            BlockPos block = clearTransitionArena(helper);
            Direction second = first.getAxis() == Direction.Axis.Z ? Direction.EAST : Direction.SOUTH;
            paint(helper, block, first); paint(helper, block, second);
            Player player = attachedPlayer(helper, block, first);
            Vec3 past = player.position().add(Vec3.atLowerCornerOf(second.getNormal()).scale(.84D))
                    .add(Vec3.atLowerCornerOf(first.getNormal()).scale(height));
            player.setPos(past.x, past.y, past.z);
            player.setDeltaMovement(Vec3.atLowerCornerOf(first.getNormal()).scale(.3D));
            GravityManager.serverPlayerTick(player);
            helper.assertTrue(GravityManager.gravityOf(player) == first.getOpposite() && player.position().distanceToSqr(past) < 1.0E-12D,
                    "airborne edge crossing must keep the jump and must not wrap: " + first);
            discardPlayer(player);
        }
        helper.succeed();
    }

    private static BlockPos clearTransitionArena(GameTestHelper helper) {
        BlockPos center = helper.absolutePos(new BlockPos(8, 7, 8));
        for (int x = -4; x <= 4; x++) for (int y = -4; y <= 4; y++) for (int z = -4; z <= 4; z++) {
            BlockPos pos = center.offset(x, y, z);
            GravityPaintData.get(helper.getLevel()).clearBlock(pos);
            helper.getLevel().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
        }
        return center;
    }

    private static void paint(GameTestHelper helper, BlockPos pos, Direction face) {
        helper.getLevel().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        GravityPaintData.get(helper.getLevel()).setFace(pos, face, true);
    }

    private static Player attachedPlayer(GameTestHelper helper, BlockPos pos, Direction face) {
        Player player = helper.makeMockPlayer();
        player.getAbilities().flying = false;
        GravityManager.state(player).lock(PaintSurface.of(pos, face));
        Vec3 feet = Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.501D));
        player.setPos(feet.x, feet.y, feet.z);
        player.setDeltaMovement(Vec3.ZERO);
        player.setOnGround(true);
        return player;
    }

    private static void discardPlayer(Player player) {
        GravityManager.forget(player);
        player.discard();
    }

    @GameTest(template = "empty")
    public static void freshPaintAndErasureApplyWithinTheSameTick(GameTestHelper helper) {
        BlockPos wall = helper.absolutePos(new BlockPos(3, 3, 3));
        helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        GravityPaintData data = GravityPaintData.get(helper.getLevel());
        data.clearBlock(wall);
        ItemEntity item = new ItemEntity(helper.getLevel(), wall.getX() + 1.126D, wall.getY() + .2D,
                wall.getZ() + .5D, new ItemStack(Items.DIAMOND));
        GravityState state = new GravityState();
        GravityManager.update(item, state);
        helper.assertTrue(!state.locked(), "ordinary items remain ordinary before painting");
        data.setFace(wall, Direction.EAST, true);
        GravityManager.update(item, state);
        helper.assertTrue(state.locked() && state.gravity() == Direction.WEST, "fresh paint attaches immediately");
        data.clearBlock(wall);
        GravityManager.update(item, state);
        helper.assertTrue(!state.locked() && state.gravity() == Direction.DOWN, "erasing the last face releases immediately");
        data.setFace(wall, Direction.EAST, true);
        GravityManager.update(item, state);
        helper.assertTrue(state.locked(), "painting again in the same tick cannot use a stale negative result");
        data.clearBlock(wall);
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void itemFindsPaintAcrossChunkBoundary(GameTestHelper helper) {
        BlockPos base = helper.absolutePos(new BlockPos(3, 3, 3));
        for (int x : new int[]{(base.getX() >> 4) * 16 + 15, -17}) {
            BlockPos wall = new BlockPos(x, helper.getLevel().getMaxBuildHeight() - 32, base.getZ());
            helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            GravityPaintData data = GravityPaintData.get(helper.getLevel());
            data.setFace(wall, Direction.EAST, true);
            ItemEntity item = new ItemEntity(helper.getLevel(), wall.getX() + 1.126D, wall.getY() + .2D,
                    wall.getZ() + .5D, new ItemStack(Items.DIAMOND));
            GravityState state = new GravityState();
            GravityManager.update(item, state);
            helper.assertTrue(state.locked() && state.surface().pos().equals(wall),
                    "an item entirely in the next chunk must find paint at positive and negative boundaries");
            data.clearBlock(wall);
            helper.getLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void wideItemSearchIncludesItsWholeBoundingBox(GameTestHelper helper) {
        BlockPos wall = helper.absolutePos(new BlockPos(3, 3, 3)).atY(helper.getLevel().getMaxBuildHeight() - 16);
        helper.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        GravityPaintData data = GravityPaintData.get(helper.getLevel());
        data.setFace(wall, Direction.EAST, true);
        ItemEntity item = new ItemEntity(helper.getLevel(), wall.getX() + 25, wall.getY() + .2D,
                wall.getZ() + .5D, new ItemStack(Items.DIAMOND));
        item.setBoundingBox(new AABB(wall.getX() + 1.001D, wall.getY() + .2D, wall.getZ() + .375D,
                wall.getX() + 49, wall.getY() + .45D, wall.getZ() + .625D));
        GravityState state = new GravityState();
        GravityManager.update(item, state);
        helper.assertTrue(state.locked() && state.surface().pos().equals(wall),
                "large entities must search every intersecting chunk, including far from their centre");
        data.clearBlock(wall);
        helper.getLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void paintChunkHintsFollowClientUpdatesAndDimensionChanges(GameTestHelper helper) {
        var dimension = net.minecraft.resources.ResourceLocation.parse("doraemon_gadgets:paint_test");
        var other = net.minecraft.resources.ResourceLocation.parse("doraemon_gadgets:other_paint_test");
        BlockPos pos = new BlockPos(-1, 80, -17);
        long chunk = net.minecraft.world.level.ChunkPos.asLong(pos);
        GravityPaintCache.clear();
        try {
            GravityPaintCache.setDimension(dimension);
            helper.assertTrue(!GravityPaintCache.hasPaintInChunk(dimension, chunk), "empty negative chunk has no paint");
            GravityPaintCache.setMask(dimension, pos, GravityPaintData.bit(Direction.EAST));
            helper.assertTrue(GravityPaintCache.hasPaintInChunk(dimension, chunk), "single paint update is visible immediately");
            GravityPaintCache.setMask(dimension, pos, 0);
            helper.assertTrue(!GravityPaintCache.hasPaintInChunk(dimension, chunk), "erasing last paint clears the hint");
            GravityPaintCache.putChunk(dimension, chunk, new long[]{pos.asLong(), GravityPaintData.bit(Direction.UP)});
            helper.assertTrue(GravityPaintCache.hasPaintInChunk(dimension, chunk), "full chunk packet restores the hint");
            GravityPaintCache.putChunk(dimension, chunk, new long[0]);
            helper.assertTrue(!GravityPaintCache.hasPaintInChunk(dimension, chunk), "empty replacement clears the hint");
            GravityPaintCache.setMask(dimension, pos, GravityPaintData.bit(Direction.UP));
            GravityPaintCache.dropChunk(chunk);
            helper.assertTrue(!GravityPaintCache.hasPaintInChunk(dimension, chunk), "unwatch clears the hint");
            GravityPaintCache.setMask(dimension, pos, GravityPaintData.bit(Direction.UP));
            GravityPaintCache.setDimension(other);
            helper.assertTrue(!GravityPaintCache.hasPaintInChunk(dimension, chunk)
                    && !GravityPaintCache.hasPaintInChunk(other, chunk), "dimension transfer cannot reuse old paint");
        } finally {
            GravityPaintCache.clear();
        }
        helper.succeed();
    }

    private GravityPaintGameTests() {}
}
