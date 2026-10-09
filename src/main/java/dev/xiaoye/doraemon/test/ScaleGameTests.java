package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.scale.EntityScale;
import dev.xiaoye.doraemon.scale.ScaleAttributes;
import dev.xiaoye.doraemon.scale.ScaleService;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ScaleGameTests {
    private static Vec3 at(GameTestHelper h, double x, double y, double z) {
        return Vec3.atLowerCornerOf(h.absolutePos(BlockPos.ZERO)).add(x, y, z);
    }
    private static Player player(GameTestHelper h) {
        h.killAllEntities();
        Player p = h.makeMockPlayer();
        p.setPos(at(h, 8, 2, 3)); p.setYRot(0); p.setXRot(0);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(GadgetRegistry.ENLARGING_LIGHT.get()));
        return p;
    }
    private static <T extends Mob> T mob(GameTestHelper h, EntityType<T> type, double x, double z) {
        T mob = type.create(h.getLevel()); mob.setPos(at(h, x, 2, z));
        mob.setNoAi(true); mob.setNoGravity(true); mob.setOnGround(true); h.getLevel().addFreshEntity(mob); return mob;
    }
    private static void near(GameTestHelper h, double actual, double expected, String message) {
        h.assertTrue(Math.abs(actual - expected) < .001, message + ": expected=" + expected + " actual=" + actual);
    }
    private static void nearTol(GameTestHelper h, double actual, double expected, double tolerance, String message) {
        h.assertTrue(Math.abs(actual - expected) < tolerance, message + ": expected=" + expected + " actual=" + actual);
    }

    @GameTest(template = "door_arena")
    public static void eachPulseAddsExactlyOneStepOfTheOriginalSize(GameTestHelper h) {
        Player p = player(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        cow.refreshDimensions();
        float original = cow.getBbHeight();
        ScaleService.enlarge(p, cow);
        near(h, EntityScale.level(cow), 2, "The first pulse is 2x");
        h.runAfterDelay(EntityScale.ANIMATION_TICKS + 2L, () -> {
            near(h, cow.getBbHeight(), original * 2, "2x is twice the original height once the ramp ends");
            near(h, cow.getBbWidth(), .9 * 2, "2x is twice the original width");
            // Mock players do not tick their item cooldown automatically in GameTests.
            p.getCooldowns().removeCooldown(GadgetRegistry.ENLARGING_LIGHT.get());
            ScaleService.enlarge(p, cow);
            near(h, EntityScale.level(cow), 3, "The second pulse is 3x, not 4x");
            h.runAfterDelay(EntityScale.ANIMATION_TICKS + 2L, () -> {
                near(h, cow.getBbHeight(), original * 3, "3x is three times the original height, not four");
                h.succeed();
            });
        });
    }

    @GameTest(template = "door_arena")
    public static void growthStopsAtEightAndIgnoredPulsesChangeNothing(GameTestHelper h) {
        Player p = player(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        for (int expected = 2; expected <= EntityScale.MAX_LEVEL; expected++) {
            p.getCooldowns().removeCooldown(GadgetRegistry.ENLARGING_LIGHT.get());
            ScaleService.enlarge(p, cow);
            near(h, EntityScale.level(cow), expected, "Pulse " + expected);
        }
        float before = cow.getBbHeight();
        for (int i = 0; i < 5; i++) ScaleService.enlarge(p, cow);
        near(h, EntityScale.level(cow), EntityScale.MAX_LEVEL, "8x is the ceiling");
        near(h, cow.getBbHeight(), before, "An over-limit pulse leaves the body untouched");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void boxAndEyeHeightFollowTheLevel(GameTestHelper h) {
        Cow cow = mob(h, EntityType.COW, 8, 8);
        cow.refreshDimensions();
        float height = cow.getBbHeight(), width = cow.getBbWidth(), eye = cow.getEyeHeight();
        EntityScale.setLevel(cow, 3);
        cow.refreshDimensions();
        near(h, cow.getBbHeight(), height * 3, "3x height comes from the original size");
        near(h, cow.getBbWidth(), width * 3, "3x width comes from the original size");
        near(h, cow.getEyeHeight(), eye * 3, "Eye height scales with the body");
        EntityScale.setLevel(cow, EntityScale.MAX_LEVEL);
        cow.refreshDimensions();
        near(h, cow.getBbHeight(), height * EntityScale.MAX_LEVEL, "The largest body is eight times the original");
        EntityScale.setLevel(cow, 1);
        cow.refreshDimensions();
        near(h, cow.getBbHeight(), height, "Back at the original size");
        near(h, cow.getEyeHeight(), eye, "Eye height returns to vanilla");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void levelSurvivesSaveAndLoad(GameTestHelper h) {
        Cow cow = mob(h, EntityType.COW, 8, 8);
        cow.refreshDimensions();
        float original = cow.getBbHeight();
        EntityScale.setLevel(cow, 5);
        CompoundTag saved = cow.saveWithoutId(new CompoundTag());
        Cow loaded = EntityType.COW.create(h.getLevel());
        loaded.load(saved);
        near(h, EntityScale.level(loaded), 5, "The stored level is part of the entity data");
        loaded.refreshDimensions();
        near(h, loaded.getBbHeight(), original * 5, "A reloaded entity comes back at its stored size");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void playerKeepsLevelWhenCloned(GameTestHelper h) {
        Player original = player(h), respawned = h.makeMockPlayer();
        float originalHeight = respawned.getBbHeight();
        EntityScale.setLevel(original, 4);
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.Clone(respawned, original, true));
        near(h, EntityScale.level(respawned), 4, "Respawn keeps the player's size");
        respawned.refreshDimensions();
        near(h, respawned.getBbHeight(), originalHeight * 4, "The respawned body is 4x the vanilla size");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void lowCeilingRefusesGrowthWithoutBreakingBlocks(GameTestHelper h) {
        Player p = player(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        for (int x = 7; x <= 9; x++)
            for (int z = 7; z <= 9; z++)
                h.getLevel().setBlockAndUpdate(h.absolutePos(new BlockPos(x, 4, z)), Blocks.STONE.defaultBlockState());
        h.assertTrue(ScaleService.hasRoom(cow, 1), "The vanilla box still fits under the roof");
        h.assertTrue(!ScaleService.hasRoom(cow, 2), "A 2x box would hit the ceiling");
        ScaleService.enlarge(p, cow);
        near(h, EntityScale.level(cow), 1, "A cramped space refuses the pulse");
        h.assertTrue(h.getLevel().getBlockState(h.absolutePos(new BlockPos(8, 4, 8))).is(Blocks.STONE),
                "Blocks are never removed to make room");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void unheldLightIsIgnored(GameTestHelper h) {
        Player p = player(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        ScaleService.enlarge(p, cow);
        near(h, EntityScale.level(cow), 1, "Without the light in hand nothing is scaled");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(GadgetRegistry.ENLARGING_LIGHT.get()));
        ScaleService.enlarge(p, cow);
        near(h, EntityScale.level(cow), 2, "The light in the main hand is accepted");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void shrinkingAndEnlargingReverseEachOther(GameTestHelper h) {
        Player p = player(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        float original = cow.getBbHeight();
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(GadgetRegistry.SHRINKING_LIGHT.get()));
        ScaleService.shrink(p, cow);
        near(h, EntityScale.level(cow), 0, "First shrinking pulse stores 1/2x");
        p.getCooldowns().removeCooldown(GadgetRegistry.SHRINKING_LIGHT.get());
        ScaleService.shrink(p, cow);
        near(h, EntityScale.level(cow), -1, "Second shrinking pulse stores 1/3x");
        h.runAfterDelay(EntityScale.ANIMATION_TICKS + 2L, () -> {
            near(h, cow.getBbHeight(), original / 3, "The body reaches 1/3 of its original height");
            p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(GadgetRegistry.ENLARGING_LIGHT.get()));
            ScaleService.enlarge(p, cow);
            near(h, EntityScale.level(cow), 0, "Enlarging reverses one shrinking step");
            p.getCooldowns().removeCooldown(GadgetRegistry.ENLARGING_LIGHT.get());
            ScaleService.enlarge(p, cow);
            near(h, EntityScale.level(cow), 1, "The next step restores 1x");
            h.runAfterDelay(EntityScale.ANIMATION_TICKS + 2L, () -> {
                near(h, cow.getBbHeight(), original, "The original hitbox is restored");
                h.succeed();
            });
        });
    }

    @GameTest(template = "door_arena")
    public static void shrinkingStopsAtOneEighthAndSurvivesSave(GameTestHelper h) {
        Player p = player(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(GadgetRegistry.SHRINKING_LIGHT.get()));
        for (int expected = 0; expected >= EntityScale.MIN_SHRINK_LEVEL; expected--) {
            p.getCooldowns().removeCooldown(GadgetRegistry.SHRINKING_LIGHT.get());
            ScaleService.shrink(p, cow);
            near(h, EntityScale.level(cow), expected, "Shrinking pulse " + expected);
        }
        p.getCooldowns().removeCooldown(GadgetRegistry.SHRINKING_LIGHT.get());
        ScaleService.shrink(p, cow);
        near(h, EntityScale.level(cow), EntityScale.MIN_SHRINK_LEVEL, "1/8x is the floor");
        CompoundTag saved = cow.saveWithoutId(new CompoundTag());
        Cow loaded = EntityType.COW.create(h.getLevel());
        loaded.load(saved);
        near(h, EntityScale.level(loaded), EntityScale.MIN_SHRINK_LEVEL, "Shrunken size persists");
        near(h, EntityScale.multiplier(EntityScale.level(loaded)), .125, "Saved step resolves to 1/8x");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void cooldownPreventsRepeatedPulses(GameTestHelper h) {
        Player p = player(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        ScaleService.enlarge(p, cow);
        ScaleService.enlarge(p, cow);
        near(h, EntityScale.level(cow), 2, "Two calls during cooldown yield one pulse");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void rightClickRayRespectsWallsAndShiftTargetsSelf(GameTestHelper h) {
        Player p = player(h);
        p.setXRot(5);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        for (int x = 7; x <= 9; x++)
            for (int y = 2; y <= 5; y++)
                h.getLevel().setBlockAndUpdate(h.absolutePos(new BlockPos(x, y, 5)), Blocks.STONE.defaultBlockState());
        h.assertTrue(ScaleService.pick(p) == null, "A block stops the light before the cow");
        for (int x = 7; x <= 9; x++)
            for (int y = 2; y <= 5; y++)
                h.getLevel().setBlockAndUpdate(h.absolutePos(new BlockPos(x, y, 5)), Blocks.AIR.defaultBlockState());
        h.assertTrue(ScaleService.pick(p) == cow, "The same ray reaches the visible cow");
        ScaleService.fire(p);
        near(h, EntityScale.level(cow), 2, "An ordinary click scales the visible target");
        p.getCooldowns().removeCooldown(GadgetRegistry.ENLARGING_LIGHT.get());
        p.setShiftKeyDown(true);
        ScaleService.fire(p);
        near(h, EntityScale.level(p), 2, "Shift makes the light affect its user");
        h.succeed();
    }

    // ---------- 体型属性联动 ----------
    // 同一批次的门竞技场测试共用一处结构摆放，因此这些测试不杀全场、把生物放在自己独占的位置，
    // 并在结束时 discard()，避免给同批次的其他测试留下残留实体。

    /** 独占位置上的测试生物，避开其他测试使用的射线与行走通道。 */
    private static Cow cleanCow(GameTestHelper h) {
        Cow cow = EntityType.COW.create(h.getLevel());
        cow.setPos(at(h, 4, 2, 7));
        cow.setNoAi(true);
        cow.setNoGravity(true);
        cow.setOnGround(true);
        h.getLevel().addFreshEntity(cow);
        return cow;
    }

    @GameTest(template = "door_arena")
    public static void movementSpeedAndStepHeightFollowTheStoredSize(GameTestHelper h) {
        Cow cow = cleanCow(h);
        double baseSpeed = cow.getAttributeValue(Attributes.MOVEMENT_SPEED);
        double baseStep = cow.getStepHeight();
        EntityScale.setLevel(cow, 2);
        ScaleAttributes.apply(cow);
        near(h, cow.getAttributeValue(Attributes.MOVEMENT_SPEED), baseSpeed * 1.1, "2x body moves 10 percent faster");
        near(h, cow.getStepHeight(), baseStep * 2, "2x body steps twice as high");
        EntityScale.setLevel(cow, -2);
        ScaleAttributes.apply(cow);
        near(h, cow.getAttributeValue(Attributes.MOVEMENT_SPEED), baseSpeed * .925, "1/4x body retains 92.5 percent speed");
        near(h, cow.getStepHeight(), baseStep * .25, "1/4x body steps a quarter as high");
        EntityScale.setLevel(cow, EntityScale.MAX_LEVEL);
        ScaleAttributes.apply(cow);
        near(h, cow.getAttributeValue(Attributes.MOVEMENT_SPEED), baseSpeed * 1.7, "8x body moves 70 percent faster");
        near(h, cow.getStepHeight(), baseStep * ScaleAttributes.STEP_MULTIPLIER_CAP, "Step height stops growing at 4x");
        cow.discard();
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void pulsesApplyAndRemoveTheSizeAttributes(GameTestHelper h) {
        Player p = player(h);
        Cow cow = cleanCow(h);
        double baseSpeed = cow.getAttributeValue(Attributes.MOVEMENT_SPEED);
        ScaleService.enlarge(p, cow);
        near(h, cow.getAttributeValue(Attributes.MOVEMENT_SPEED), baseSpeed * 1.1, "A pulse applies the size speed");
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(GadgetRegistry.SHRINKING_LIGHT.get()));
        p.getCooldowns().removeCooldown(GadgetRegistry.SHRINKING_LIGHT.get());
        ScaleService.shrink(p, cow);
        near(h, EntityScale.level(cow), 1, "Shrinking back reaches the original stored size");
        near(h, cow.getAttributeValue(Attributes.MOVEMENT_SPEED), baseSpeed, "The original size restores the vanilla speed exactly");
        near(h, cow.getStepHeight(), cow.maxUpStep(), "The original size restores the vanilla step height");
        h.assertTrue(cow.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers().isEmpty(), "No size modifier is left behind");
        cow.discard();
        p.discard();
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void sizeAttributesSurviveSaveAndLoad(GameTestHelper h) {
        Cow cow = cleanCow(h);
        double baseSpeed = cow.getAttributeValue(Attributes.MOVEMENT_SPEED);
        EntityScale.setLevel(cow, -2);
        ScaleAttributes.apply(cow);
        CompoundTag saved = cow.saveWithoutId(new CompoundTag());
        Cow loaded = EntityType.COW.create(h.getLevel());
        loaded.load(saved);
        loaded.setPos(at(h, 6, 2, 7));
        h.getLevel().addFreshEntity(loaded);
        near(h, loaded.getAttributeValue(Attributes.MOVEMENT_SPEED), baseSpeed * .925, "A reloaded entity regains its size speed");
        near(h, loaded.getStepHeight(), loaded.maxUpStep() * .25, "A reloaded entity regains its step height");
        loaded.discard();
        cow.discard();
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void playerKeepsSizeAttributesWhenCloned(GameTestHelper h) {
        Player original = player(h), respawned = h.makeMockPlayer();
        double baseSpeed = respawned.getAttributeValue(Attributes.MOVEMENT_SPEED);
        EntityScale.setLevel(original, 4);
        MinecraftForge.EVENT_BUS.post(new PlayerEvent.Clone(respawned, original, true));
        near(h, ScaleAttributes.scale(respawned), 4, "Respawn keeps the 4x size");
        near(h, respawned.getAttributeValue(Attributes.MOVEMENT_SPEED), baseSpeed * 1.3, "Respawn keeps the compressed movement speed");
        near(h, respawned.getStepHeight(), respawned.maxUpStep() * 4, "Respawn keeps the 4x step height");
        respawned.discard();
        original.discard();
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void realJumpHeightMatchesTheScaledTarget(GameTestHelper h) {
        Player p = h.makeMockPlayer();
        p.setPos(at(h, 3, 2, 3));
        p.setNoGravity(false);
        double vanilla = apex(h, p, .42D);
        nearTol(h, vanilla, 1.2522D, .02D, "Reference: a vanilla 0.42 jump reaches 1.2522 blocks");
        for (float scale : new float[] {.125F, .5F, 2.0F, 4.0F, 8.0F}) {
            p.setDeltaMovement(0, .42D, 0);
            ScaleAttributes.adjustJump(p, scale);
            double height = apex(h, p, p.getDeltaMovement().y);
            nearTol(h, height, vanilla * (1 + (scale - 1) * .08D), .02D, "Jump height remains playable at scale " + scale);
        }
        p.discard();
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void realWalkingDistanceScalesWithTheBody(GameTestHelper h) {
        Player p = h.makeMockPlayer();
        p.setPos(at(h, 3, 2, 9));
        p.setNoGravity(false);
        double normal = walkedDistance(h, p);
        EntityScale.setLevel(p, 2);
        ScaleAttributes.apply(p);
        double enlarged = walkedDistance(h, p);
        EntityScale.setLevel(p, -2);
        ScaleAttributes.apply(p);
        double shrunk = walkedDistance(h, p);
        nearTol(h, enlarged / normal, 1.1D, .05D, "2x body walks only slightly faster");
        nearTol(h, shrunk / normal, .925D, .05D, "1/4x body keeps a playable walking speed");
        p.discard();
        h.succeed();
    }

    /** Real physics: give the entity a vertical velocity, tick it and record the highest point. */
    private static double apex(GameTestHelper h, Player p, double velocity) {
        for (int y = 2; y <= 16; y++)
            h.getLevel().setBlockAndUpdate(h.absolutePos(new BlockPos(3, y, 3)), Blocks.AIR.defaultBlockState());
        p.setPos(at(h, 3, 2, 3));
        p.setDeltaMovement(0, velocity, 0);
        double start = p.getY(), top = start;
        for (int tick = 0; tick < 80; tick++) {
            p.tick();
            top = Math.max(top, p.getY());
            if (tick > 1 && p.onGround()) break;
        }
        return top - start;
    }

    /** Real physics: same walking input for the same number of ticks, measured as ground distance. */
    private static double walkedDistance(GameTestHelper h, Player p) {
        p.setPos(at(h, 3, 2, 9));
        p.setYRot(180.0F);
        p.setDeltaMovement(Vec3.ZERO);
        p.setOnGround(true);
        double from = p.getZ();
        for (int tick = 0; tick < 12; tick++) p.travel(new Vec3(0, 0, 1));
        return Math.abs(p.getZ() - from);
    }
}
