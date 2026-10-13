package dev.xiaoye.doraemon.momotaro;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.scale.EntityScale;
import dev.xiaoye.doraemon.scale.ScaleAttributes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MomotaroFollowGameTests {
    @GameTest(template = "follow_arena", batch = "follow")
    public static void actualDisplacementIsCappedOnlyForActiveSelfFollowing(GameTestHelper h) throws ReflectiveOperationException {
        floor(h, 32); Player owner = owner(h); Cow cow = cow(h, owner, 16);
        MomotaroFollowGoal follow = goal(cow, owner);
        cow.goalSelector.getAvailableGoals().stream().filter(w -> w.getGoal() == follow).findFirst().orElseThrow().start();
        Vec3 before = cow.position(); cow.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(2, 0, 0));
        h.assertTrue(Math.abs(cow.position().distanceTo(before) - MomotaroFollowGoal.MAX_SPEED) < 1.0E-6, "Actual follow displacement must respect the cap");
        before = cow.position(); cow.move(net.minecraft.world.entity.MoverType.SHULKER, new Vec3(1, 0, 0));
        h.assertTrue(cow.position().distanceTo(before) > 0.99, "External movement cannot be limited by follow AI");
        MomotaroState.setFollowing(cow, false);
        before = cow.position(); cow.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(1, 0, 0));
        h.assertTrue(cow.position().distanceTo(before) > 0.99, "Free roaming cannot inherit the cap");
        MomotaroState.setFollowing(cow, true); owner.startRiding(cow, true);
        before = cow.position(); cow.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(1, 0, 0));
        h.assertTrue(cow.position().distanceTo(before) > 0.99, "Riding cannot inherit the follow cap");
        owner.stopRiding(); h.succeed();
    }

    @GameTest(template = "follow_arena", batch = "follow", timeoutTicks = 220)
    public static void batFollowsWithoutReplacingItsSpecialFlightAi(GameTestHelper h) throws ReflectiveOperationException { specialFlight(h, EntityType.BAT); }
    @GameTest(template = "follow_arena", batch = "follow", timeoutTicks = 220)
    public static void phantomFollowsWithoutReplacingItsSpecialFlightAi(GameTestHelper h) throws ReflectiveOperationException { specialFlight(h, EntityType.PHANTOM); }

    private static void specialFlight(GameTestHelper h, EntityType<? extends Mob> type) throws ReflectiveOperationException {
        floor(h, 32);
        Player owner = owner(h); owner.setPos(owner.position().add(4, 4, 8));
        Mob mob = type.create(h.getLevel()); mob.setPos(owner.position().add(14, 0, 0));
        if (mob instanceof net.minecraft.world.entity.ambient.Bat bat) bat.setResting(false);
        h.getLevel().addFreshEntity(mob); MomotaroState.tame(mob, owner); MomotaroFollowGoal follow = goal(mob, owner);
        Object controller = mob.getMoveControl();
        h.succeedWhen(() -> {
            h.assertTrue(mob.distanceTo(owner) < 7 && mob.getY() > owner.getY() - 2 && mob.getMoveControl() == controller,
                    "Special flyer failed to follow naturally: " + type + " distance=" + mob.distanceTo(owner) + " position=" + mob.position()
                            + " target=" + mob.getTarget() + " active=" + MomotaroFollowGoal.controlsMovement(mob));
        });
    }

    @GameTest(template = "follow_arena", batch = "follow", timeoutTicks = 160)
    public static void ghastFollowsInTheAirWithItsNativeController(GameTestHelper h) throws ReflectiveOperationException {
        floor(h, 32);
        Player owner = owner(h); owner.setPos(owner.position().add(4, 4, 8));
        var ghast = EntityType.GHAST.create(h.getLevel());
        ghast.setPos(owner.position().add(15, 0, 0));
        h.getLevel().addFreshEntity(ghast); MomotaroState.tame(ghast, owner); goal(ghast, owner);
        Object controller = ghast.getMoveControl(), navigation = ghast.getNavigation();
        h.succeedWhen(() -> {
            h.assertTrue(ghast.distanceTo(owner) < MomotaroFollowGoal.stopDistance(ghast, owner) + 1.5,
                    "Native flyer failed to approach: " + ghast.distanceTo(owner));
            h.assertTrue(ghast.getY() > owner.getY() - 2 && ghast.getMoveControl() == controller && ghast.getNavigation() == navigation,
                    "Flying follow cannot replace the controller or force a landing");
        });
    }

    @GameTest(template = "follow_arena", batch = "follow", timeoutTicks = 180)
    public static void squidFollowsInWaterAndCannotSeekALandTarget(GameTestHelper h) throws ReflectiveOperationException {
        floor(h, 32);
        for (int x = 0; x < 32; x++) for (int z = 0; z < 32; z++) for (int y = 2; y <= 6; y++)
            h.setBlock(new BlockPos(x, y, z), Blocks.WATER);
        Player owner = owner(h); owner.setPos(owner.position().add(4, 2, 8));
        var squid = EntityType.SQUID.create(h.getLevel());
        squid.setPos(owner.position().add(12, 0, 0));
        h.getLevel().addFreshEntity(squid); MomotaroState.tame(squid, owner);
        MomotaroFollowGoal follow = goal(squid, owner);
        Object controller = squid.getMoveControl();
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(squid.distanceTo(owner) < 7 && squid.isInWaterOrBubble() && squid.getMoveControl() == controller,
                    "Squid must approach by swimming: " + squid.distanceTo(owner) + " position=" + squid.position());
        }).thenExecute(() -> {
            owner.setPos(owner.position().add(0, 10, 0)); follow.tick();
            h.assertTrue(squid.getNavigation().isDone(), "Aquatic follow cannot create a path to dry land");
        }).thenSucceed();
    }

    private static Player owner(GameTestHelper h) {
        Player player = h.makeMockPlayer();
        player.setPos(Vec3.atLowerCornerOf(h.absolutePos(BlockPos.ZERO)).add(4, 2, 8));
        return player;
    }
    private static Cow cow(GameTestHelper h, Player owner, double x) {
        Cow cow = EntityType.COW.create(h.getLevel());
        cow.setPos(Vec3.atLowerCornerOf(h.absolutePos(BlockPos.ZERO)).add(x, 2, 8));
        cow.setNoGravity(true); cow.setOnGround(true);
        h.getLevel().addFreshEntity(cow);
        MomotaroState.tame(cow, owner);
        return cow;
    }
    private static MomotaroFollowGoal goal(Mob mob, Player owner) throws ReflectiveOperationException {
        MomotaroFollowGoal goal = (MomotaroFollowGoal) mob.goalSelector.getAvailableGoals().stream()
                .map(g -> g.getGoal()).filter(g -> g instanceof MomotaroFollowGoal).findFirst().orElseThrow();
        var field = MomotaroFollowGoal.class.getDeclaredField("owner");
        field.setAccessible(true); field.set(goal, owner);
        field = MomotaroFollowGoal.class.getDeclaredField("scanCooldown");
        field.setAccessible(true); field.setInt(goal, 10000);
        return goal;
    }
    private static void floor(GameTestHelper h) {
        floor(h, 16);
    }
    private static void floor(GameTestHelper h, int width) {
        for (int x = 0; x < width; x++) for (int z = 0; z < width; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    }

    @GameTest(template = "follow_arena", batch = "follow", timeoutTicks = 180)
    public static void twoTimesCowActuallyFollows(GameTestHelper h) throws ReflectiveOperationException { scaledFollow(h, 2, 1); }
    @GameTest(template = "follow_arena", batch = "follow", timeoutTicks = 180)
    public static void threeTimesCowActuallyFollows(GameTestHelper h) throws ReflectiveOperationException { scaledFollow(h, 3, 1); }
    @GameTest(template = "follow_arena", batch = "follow", timeoutTicks = 180)
    public static void eightTimesCowActuallyFollows(GameTestHelper h) throws ReflectiveOperationException { scaledFollow(h, 8, 1); }
    @GameTest(template = "follow_arena", batch = "follow", timeoutTicks = 180)
    public static void bothLargeBodiesActuallyFollow(GameTestHelper h) throws ReflectiveOperationException { scaledFollow(h, 3, 3); }
    @GameTest(template = "follow_arena", batch = "follow", timeoutTicks = 180)
    public static void smallCowActuallyFollows(GameTestHelper h) throws ReflectiveOperationException { scaledFollow(h, 0, 1); }

    private static void scaledFollow(GameTestHelper h, int size, int ownerSize) throws ReflectiveOperationException {
        floor(h, 32);
        Player owner = owner(h); owner.setPos(owner.position().add(4, 0, 8));
        EntityScale.setLevel(owner, ownerSize); ScaleAttributes.apply(owner); owner.refreshDimensions();
        Cow cow = cow(h, owner, 24); cow.setPos(cow.position().add(0, 0, 8)); cow.setNoGravity(false);
        EntityScale.setLevel(cow, size); ScaleAttributes.apply(cow); cow.refreshDimensions();
        goal(cow, owner);
        h.succeedWhen(() -> {
            double distance = cow.distanceTo(owner), stop = MomotaroFollowGoal.stopDistance(cow, owner);
            h.assertTrue(distance < stop + 1.25 && distance > stop - 1.25 && !cow.getBoundingBox().intersects(owner.getBoundingBox()),
                    "Size " + size + " did not follow to its collision-sized ring: distance=" + distance + " stop=" + stop
                            + " position=" + cow.position() + " owner=" + owner.position() + " width=" + cow.getBbWidth()
                            + " onGround=" + cow.onGround() + " path=" + cow.getNavigation().getPath()
                            + " ground=" + cow.level().getBlockState(cow.blockPosition().below())
                            + " ownerGround=" + owner.level().getBlockState(owner.blockPosition().below())
                            + " goals=" + cow.goalSelector.getAvailableGoals().stream().filter(g -> g.isRunning())
                                    .map(g -> g.getGoal().getClass().getSimpleName()).toList());
        });
    }

    @GameTest(template = "follow_arena", batch = "follow", timeoutTicks = 120)
    public static void movingOwnerIsFollowedAtWalkingAndSprintPace(GameTestHelper h) throws ReflectiveOperationException {
        floor(h, 32);
        Player owner = owner(h); owner.setPos(owner.position().add(12, 0, 8));
        Cow cow = cow(h, owner, 28); cow.setPos(cow.position().add(0, 0, 8)); cow.setNoGravity(false); goal(cow, owner);
        h.onEachTick(() -> {
            if (h.getTick() < 25) owner.setPos(owner.position().add(-0.215, 0, 0));
            else if (h.getTick() < 45) { owner.setSprinting(true); owner.setPos(owner.position().add(0, 0, -0.28)); }
        });
        h.succeedWhen(() -> {
            h.assertTrue(h.getTick() >= 45, "The owner must finish walking, sprinting and turning before checking arrival");
            h.assertTrue(cow.distanceTo(owner) < MomotaroFollowGoal.stopDistance(cow, owner) + 1.25,
                    "Follower cannot catch a walking/sprinting owner after a turn: " + cow.distanceTo(owner)
                            + " position=" + cow.position() + " owner=" + owner.position()
                            + " path=" + cow.getNavigation().getPath() + " alive=" + cow.isAlive()
                            + " ticks=" + cow.tickCount + " entityTicking=" + h.getLevel().isPositionEntityTicking(cow.blockPosition())
                            + " loaded=" + (h.getLevel().getEntity(cow.getId()) == cow)
                            + " goals=" + cow.goalSelector.getAvailableGoals().stream().filter(g -> g.isRunning())
                                    .map(g -> g.getGoal().getClass().getSimpleName()).toList());
            h.assertTrue(!cow.getBoundingBox().intersects(owner.getBoundingBox()), "Moving follower overlaps its owner");
        });
    }

    @GameTest(template = "door_arena", batch = "follow", timeoutTicks = 120)
    public static void nativeTicksApproachWithoutTeleportOrOverlap(GameTestHelper h) throws ReflectiveOperationException {
        floor(h); Player owner = owner(h); Cow cow = cow(h, owner, 12);
        cow.setNoGravity(false);
        goal(cow, owner);
        Vec3[] previous = {cow.position()};
        h.onEachTick(() -> {
            h.assertTrue(cow.position().distanceTo(previous[0]) < 0.65, "Following cannot teleport or suddenly sprint");
            previous[0] = cow.position();
        });
        h.succeedWhen(() -> {
            double distance = cow.distanceTo(owner);
            h.assertTrue(distance < 7 && distance >= 3, "Native AI must approach and stop at a safe distance: " + distance
                    + " position=" + cow.position() + " owner=" + owner.position() + " onGround=" + cow.onGround()
                    + " path=" + cow.getNavigation().getPath());
            h.assertTrue(!cow.getBoundingBox().intersects(owner.getBoundingBox()), "Follower overlaps its owner");
        });
    }

    @GameTest(template = "door_arena", batch = "follow")
    public static void sizeAndSpeedUseCurrentBodiesWithoutAttributeAccumulation(GameTestHelper h) {
        Player owner = owner(h); Cow cow = cow(h, owner, 12);
        double normal = MomotaroFollowGoal.stopDistance(cow, owner);
        for (int size : new int[]{2, 3, 8, 0, -2, 1}) {
            EntityScale.setLevel(cow, size); ScaleAttributes.apply(cow); cow.refreshDimensions();
            double attribute = cow.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            owner.setSprinting(true);
            h.assertTrue(attribute * MomotaroFollowGoal.speedModifier(cow, owner) <= MomotaroFollowGoal.MAX_SPEED + 1.0E-7,
                    "Scaled sprint speed exceeds the cap at size " + size);
            double first = MomotaroFollowGoal.stopDistance(cow, owner);
            h.assertTrue(first >= 3.5 && (size <= 1 || first > normal), "Size-aware stand-off is invalid at " + size);
            ScaleAttributes.apply(cow);
            h.assertTrue(attribute == cow.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED), "Scale modifier accumulated");
        }
        EntityScale.setLevel(owner, 3); ScaleAttributes.apply(owner); owner.refreshDimensions();
        h.assertTrue(MomotaroFollowGoal.stopDistance(cow, owner) > normal, "The owner's current body must also contribute");
        h.succeed();
    }

    @GameTest(template = "door_arena", batch = "follow")
    public static void resizingInvalidatesAnOldFollowPath(GameTestHelper h) throws ReflectiveOperationException {
        floor(h); Player owner = owner(h); Cow cow = cow(h, owner, 12);
        MomotaroFollowGoal follow = goal(cow, owner); follow.start(); follow.tick();
        var path = cow.getNavigation().getPath();
        h.assertTrue(path != null, "Normal follow path missing");
        EntityScale.setLevel(cow, 3); ScaleAttributes.apply(cow); cow.refreshDimensions(); follow.tick();
        h.assertTrue(cow.getNavigation().getPath() != path, "Resizing must invalidate the old collision-sized path");
        MomotaroState.setFollowing(cow, false);
        EntityScale.setLevel(cow, 0); ScaleAttributes.apply(cow); cow.refreshDimensions();
        h.assertTrue(!follow.canContinueToUse() && cow.getNavigation().isDone(), "Resizing in free mode cannot resume following");
        h.succeed();
    }

    @GameTest(template = "door_arena", batch = "follow")
    public static void impassableTerrainNeverTriggersTeleportOrUnboundedRetries(GameTestHelper h) throws ReflectiveOperationException {
        floor(h); Player owner = owner(h); Cow cow = cow(h, owner, 12);
        for (int y = 2; y <= 5; y++) for (int z = 0; z < 16; z++) h.setBlock(new BlockPos(9, y, z), Blocks.STONE);
        MomotaroFollowGoal follow = goal(cow, owner); follow.start(); Vec3 before = cow.position();
        for (int i = 0; i < 160; i++) follow.tick();
        h.assertTrue(cow.position().equals(before), "Blocked following must not teleport");
        h.assertTrue(!follow.canContinueToUse(), "Stuck following must release movement until conditions change");
        MomotaroState.setFollowing(cow, false); MomotaroState.setFollowing(cow, true);
        h.assertTrue(follow.canUse(), "Explicitly re-enabling follow must allow one new bounded attempt");
        h.succeed();
    }

    @GameTest(template = "door_arena", batch = "follow")
    public static void freeModeAndLegacySaveKeepOwnerAndNativeGoals(GameTestHelper h) {
        Player owner = owner(h); Cow cow = cow(h, owner, 6);
        int nativeGoals = cow.goalSelector.getAvailableGoals().size();
        MomotaroState.setFollowing(cow, false);
        CompoundTag saved = cow.saveWithoutId(new CompoundTag());
        Cow restored = EntityType.COW.create(h.getLevel()); restored.load(saved); MomotaroAi.attachGoals(restored);
        h.assertTrue(!MomotaroState.isFollowing(restored) && MomotaroState.isOwner(restored, owner), "Free mode/owner lost after save-load");
        h.assertTrue(restored.goalSelector.getAvailableGoals().size() == nativeGoals
                        && restored.goalSelector.getAvailableGoals().stream().noneMatch(g -> g.getGoal() instanceof MomotaroStayGoal),
                "Free mode must preserve native AI without a stay lock");
        CompoundTag tag = restored.getPersistentData().getCompound("doraemon_gadgets_momotaro");
        tag.remove("Following"); tag.putBoolean("Staying", true);
        h.assertTrue(!MomotaroState.isFollowing(restored), "Legacy Staying=true migrates to free mode");
        tag.putBoolean("Staying", false);
        h.assertTrue(MomotaroState.isFollowing(restored), "Old default-follow saves still follow");
        h.succeed();
    }

    @GameTest(template = "door_arena", batch = "follow")
    public static void onlyOwnerWithBothHandsEmptyMayToggle(GameTestHelper h) {
        Player owner = owner(h); Cow cow = cow(h, owner, 6);
        owner.setShiftKeyDown(true);
        var event = new PlayerInteractEvent.EntityInteract(owner, InteractionHand.MAIN_HAND, cow);
        MomotaroEvents.onEntityInteract(event);
        h.assertTrue(event.isCanceled() && !MomotaroState.isFollowing(cow) && !owner.isPassenger(), "Sneak-empty must toggle without mounting");
        owner.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.TORCH));
        event = new PlayerInteractEvent.EntityInteract(owner, InteractionHand.MAIN_HAND, cow);
        MomotaroEvents.onEntityInteract(event);
        h.assertTrue(!event.isCanceled() && !MomotaroState.isFollowing(cow), "Occupied offhand must not toggle");
        Player stranger = owner(h); stranger.setShiftKeyDown(true);
        event = new PlayerInteractEvent.EntityInteract(stranger, InteractionHand.MAIN_HAND, cow);
        MomotaroEvents.onEntityInteract(event);
        h.assertTrue(!event.isCanceled() && MomotaroState.isOwner(cow, owner), "Another player cannot change the mode");
        h.succeed();
    }

    @GameTest(template = "door_arena", batch = "follow")
    public static void villagerKeepsTradingAndRidingWithNonConsumingToggle(GameTestHelper h) {
        Player owner = owner(h);
        var villager = EntityType.VILLAGER.create(h.getLevel()); villager.setPos(owner.position().add(2, 0, 0));
        MomotaroState.tame(villager, owner);
        var event = new PlayerInteractEvent.EntityInteract(owner, InteractionHand.MAIN_HAND, villager);
        MomotaroEvents.onEntityInteract(event); h.assertTrue(!event.isCanceled(), "Ordinary trade is preserved");
        owner.setShiftKeyDown(true);
        event = new PlayerInteractEvent.EntityInteract(owner, InteractionHand.MAIN_HAND, villager);
        MomotaroEvents.onEntityInteract(event); h.assertTrue(owner.isPassenger(), "Sneak-empty still rides the villager");
        owner.stopRiding();
        ItemStack dumpling = new ItemStack(GadgetRegistry.MOMOTARO_DUMPLING.get()); owner.setItemInHand(InteractionHand.MAIN_HAND, dumpling);
        event = new PlayerInteractEvent.EntityInteract(owner, InteractionHand.MAIN_HAND, villager);
        MomotaroEvents.onEntityInteract(event);
        h.assertTrue(!MomotaroState.isFollowing(villager) && dumpling.getCount() == 1 && dumpling.getDamageValue() == 0,
                "The alternate toggle must preserve riding and consume no food/durability");
        h.succeed();
    }
}
