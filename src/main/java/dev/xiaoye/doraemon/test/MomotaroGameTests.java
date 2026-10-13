package dev.xiaoye.doraemon.momotaro;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.scale.EntityScale;
import dev.xiaoye.doraemon.scale.ScaleService;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Squid;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Ghast;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MomotaroGameTests {
    private static Vec3 at(GameTestHelper h, double x, double y, double z) {
        return Vec3.atLowerCornerOf(h.absolutePos(BlockPos.ZERO)).add(x, y, z);
    }

    private static Player barePlayer(GameTestHelper h, double x, double z) {
        Player p = h.makeMockPlayer();
        p.setPos(at(h, x, 2, z));
        // 喂食必须真的消耗耐久，与生存模式一致
        p.getAbilities().instabuild = false;
        return p;
    }

    private static Player playerWithDumpling(GameTestHelper h) {
        h.killAllEntities();
        Player p = barePlayer(h, 3, 8);
        p.setItemInHand(InteractionHand.MAIN_HAND, dumpling());
        return p;
    }

    private static ItemStack dumpling() {
        return new ItemStack(GadgetRegistry.MOMOTARO_DUMPLING.get());
    }

    private static <T extends Mob> T mob(GameTestHelper h, EntityType<T> type, double x, double z) {
        T mob = type.create(h.getLevel());
        mob.setPos(at(h, x, 2, z));
        mob.setNoAi(true);
        mob.setNoGravity(true);
        mob.setOnGround(true);
        h.getLevel().addFreshEntity(mob);
        return mob;
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void feedingUsesOneDurabilityAndStoresOwner(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        p.interactOn(cow, InteractionHand.MAIN_HAND);
        h.assertTrue(MomotaroState.isTamed(cow), "Feeding must tame the cow");
        h.assertTrue(p.getUUID().equals(MomotaroState.ownerUuid(cow)), "Feeder becomes the owner");
        ItemStack rest = p.getMainHandItem();
        h.assertTrue(rest.getDamageValue() == 1, "One durability is used, got " + rest.getDamageValue());
        h.assertTrue(rest.getCount() == 1, "The dumpling is a durable tool, not consumed");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void repeatFeedingByOwnerIsFree(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        p.interactOn(cow, InteractionHand.MAIN_HAND);
        p.interactOn(cow, InteractionHand.MAIN_HAND);
        h.assertTrue(p.getMainHandItem().getDamageValue() == 1, "Greeting your own pet must be free");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void otherPlayersNeverStealTheBond(GameTestHelper h) {
        Player owner = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        owner.interactOn(cow, InteractionHand.MAIN_HAND);
        Player stranger = barePlayer(h, 5, 3);
        stranger.setItemInHand(InteractionHand.MAIN_HAND, dumpling());
        stranger.interactOn(cow, InteractionHand.MAIN_HAND);
        h.assertTrue(owner.getUUID().equals(MomotaroState.ownerUuid(cow)), "Owner must not change");
        h.assertTrue(stranger.getMainHandItem().getDamageValue() == 1, "Stranger's attempt consumes durability");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void dumplingBreaksAfterSixteenUses(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        for (int i = 0; i < 16; i++) {
            Cow cow = mob(h, EntityType.COW, 2 + (i % 12), 2 + (i % 12) * 0.5 + 5);
            p.interactOn(cow, InteractionHand.MAIN_HAND);
        }
        h.assertTrue(p.getMainHandItem().isEmpty(), "The dumpling breaks after 16 uses");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void projectileHitTamesTheTarget(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        Zombie zombie = mob(h, EntityType.ZOMBIE, 8, 8);
        MomotaroDumplingProjectile ball = new MomotaroDumplingProjectile(h.getLevel(), p);
        ball.setItem(dumpling());
        h.assertTrue(GadgetRegistry.MOMOTARO_PROJECTILE.get() == ball.getType(), "Projectile entity type is registered");
        // 命中后的驯服与直接喂食共用 apply；投掷物理由原版雪球机制承担
        MomotaroInteractions.TameResult result = MomotaroInteractions.apply((net.minecraft.server.level.ServerLevel) h.getLevel(), p, zombie);
        h.assertTrue(result == MomotaroInteractions.TameResult.NEW_TAME, "A hit creature is tamed by the thrower");
        h.assertTrue(MomotaroState.isTamed(zombie) && p.getUUID().equals(MomotaroState.ownerUuid(zombie)),
                "Tamed state written by the hit path");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void tamedStateSurvivesNbtRoundTrip(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        p.interactOn(cow, InteractionHand.MAIN_HAND);
        CompoundTag saved = cow.saveWithoutId(new CompoundTag());
        Cow restored = EntityType.COW.create(h.getLevel());
        restored.load(saved);
        h.assertTrue(MomotaroState.isTamed(restored), "Momotaro state must survive save/load");
        h.assertTrue(p.getUUID().equals(MomotaroState.ownerUuid(restored)), "Owner UUID must survive save/load");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void tamedZombieNeverTargetsItsOwner(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        Zombie zombie = mob(h, EntityType.ZOMBIE, 8, 8);
        p.interactOn(zombie, InteractionHand.MAIN_HAND);
        h.assertTrue(MomotaroState.isTamed(zombie), "Zombie can be tamed");
        zombie.setTarget(p);
        h.assertTrue(zombie.getTarget() == null, "A tamed zombie must not target its owner");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void tamedZombieMayStillTargetOthers(GameTestHelper h) {
        Player owner = playerWithDumpling(h);
        Zombie zombie = mob(h, EntityType.ZOMBIE, 8, 8);
        owner.interactOn(zombie, InteractionHand.MAIN_HAND);
        Player stranger = barePlayer(h, 5, 3);
        zombie.setTarget(stranger);
        h.assertTrue(zombie.getTarget() == stranger, "Taming only protects the owner, not everyone");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void onlyTheOwnerCanRide(GameTestHelper h) {
        Player owner = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        owner.interactOn(cow, InteractionHand.MAIN_HAND);
        h.assertTrue(MomotaroMount.tryMount(owner, cow) && owner.isPassenger(), "The owner can ride");
        h.assertTrue(MomotaroMount.serverRider(cow) == owner, "The owner is recognized as the rider");
        Player stranger = barePlayer(h, 5, 3);
        h.assertTrue(!MomotaroMount.canMount(stranger, cow), "Strangers cannot mount");
        owner.stopRiding();
        h.assertTrue(!owner.isPassenger() && MomotaroMount.serverRider(cow) == null,
                "Dismounting releases control");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void untamedOrOccupiedMobsRefuseRiding(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        Cow wild = mob(h, EntityType.COW, 6, 8);
        h.assertTrue(!MomotaroMount.canMount(p, wild), "Untamed mobs refuse riding");
        Cow cow = mob(h, EntityType.COW, 8, 8);
        p.interactOn(cow, InteractionHand.MAIN_HAND);
        Cow rider = mob(h, EntityType.COW, 10, 8);
        rider.startRiding(cow, true);
        h.assertTrue(!MomotaroMount.canMount(p, cow), "A mob with a passenger refuses a second rider");
        h.assertTrue(!MomotaroMount.canMount(p, rider), "A mob riding another mob is never a mount");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void ridingSteersTheMountFromRiderInput(GameTestHelper h) {
        Player owner = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        cow.setNoAi(false);
        owner.interactOn(cow, InteractionHand.MAIN_HAND);
        owner.startRiding(cow, true);
        owner.setYRot(0);   // 面朝 +Z
        owner.zza = 1.0F;   // 模拟按 W（服务端由 ServerboundPlayerInputPacket 写入同一字段）
        h.assertTrue(MomotaroMount.serverRider(cow) == owner, "serverRider recognized the owner");
        double before = cow.getZ();
        cow.aiStep();       // 第一 tick：骑乘 Goal 启动
        cow.aiStep();       // 原生控制器后应用骑手输入，再由 travel 前移
        double after = cow.getZ();
        h.assertTrue(cow.getSpeed() > 0.01, "steer set ride speed: " + cow.getSpeed());
        h.assertTrue(after > before + 0.01, "Riding forward must move the mount: before=" + before + " after=" + after);
        owner.zza = 0.0F;
        owner.stopRiding();
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void normalAiTickUsesCowPanicSpeedWhileRidden(GameTestHelper h) {
        Player owner = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        cow.setNoAi(false);
        owner.interactOn(cow, InteractionHand.MAIN_HAND);
        owner.startRiding(cow, true);
        owner.setYRot(0);
        owner.zza = 1.0F;
        double before = cow.getZ();
        cow.aiStep();       // 第一 tick：骑乘 Goal 启动
        cow.aiStep();       // 后续 tick 维持同一骑乘速度
        near(h, cow.getSpeed(), cow.getAttributeValue(Attributes.MOVEMENT_SPEED) * 2.0,
                "A normal AI tick must use the cow's panic speed while ridden");
        h.assertTrue(cow.getZ() > before + 0.01, "The cow must move during a normal AI tick");
        owner.stopRiding();
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void riderTurnsGroundMobWithoutPathRecalculation(GameTestHelper h) {
        Player owner = barePlayer(h, 3, 8);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        cow.setNoAi(false);
        MomotaroState.tame(cow, owner);
        owner.startRiding(cow, true);
        owner.zza = 1.0F;
        owner.setYRot(0);
        cow.aiStep();
        double south = cow.getZ();
        h.assertTrue(south > at(h, 8, 2, 8).z + 0.01D, "Cow moves south on the first ridden tick");
        owner.setYRot(90);
        double oldX = cow.getX();
        cow.aiStep();
        h.assertTrue(cow.getX() < oldX - 0.01D, "Cow turns west immediately with rider yaw");
        h.assertTrue(cow.getNavigation().isDone(), "Riding does not leave a short navigation path running");
        owner.stopRiding();
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void slimeWithCustomMoveControlStillTurns(GameTestHelper h) {
        Player owner = barePlayer(h, 3, 8);
        Slime slime = mob(h, EntityType.SLIME, 8, 8);
        slime.setNoAi(false);
        MomotaroState.tame(slime, owner);
        owner.startRiding(slime, true);
        owner.zza = 1.0F;
        owner.setYRot(90);
        double oldX = slime.getX();
        slime.aiStep();
        h.assertTrue(slime.getX() < oldX - 0.01D, "Rider input wins over SlimeMoveControl's old heading");
        owner.stopRiding();
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void ghastLaunchesWithSpaceAndChangesDirection(GameTestHelper h) {
        Player owner = barePlayer(h, 3, 8);
        Ghast ghast = mob(h, EntityType.GHAST, 8, 8);
        ghast.setNoAi(false);
        MomotaroState.tame(ghast, owner);
        owner.startRiding(ghast, true);
        owner.jumping = true;
        double oldY = ghast.getY();
        ghast.aiStep();
        h.assertTrue(ghast.getY() > oldY + 0.05D, "Space launches a flying mount from rest");
        owner.jumping = false;
        owner.zza = 1.0F;
        owner.setYRot(90);
        double oldX = ghast.getX();
        ghast.aiStep();
        h.assertTrue(ghast.getX() < oldX - 0.01D, "Ghast turns toward the rider's new direction");
        owner.stopRiding();
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena", timeoutTicks = 80)
    public static void squidSwimsWithRiderInWater(GameTestHelper h) {
        Player owner = barePlayer(h, 3, 8);
        for (int x = 6; x <= 11; x++) for (int y = 2; y <= 5; y++) for (int z = 6; z <= 12; z++)
            h.setBlock(new BlockPos(x, y, z), Blocks.WATER);
        Squid squid = EntityType.SQUID.create(h.getLevel());
        squid.setPos(at(h, 8, 3, 8));
        h.getLevel().addFreshEntity(squid);
        MomotaroState.tame(squid, owner);
        owner.startRiding(squid, true);
        owner.zza = 1.0F;
        owner.setYRot(0);
        double oldZ = squid.getZ();
        h.runAfterDelay(10, () -> {
            h.assertTrue(squid.isInWaterOrBubble(), "Squid remains in water while ridden");
            h.assertTrue(squid.getZ() > oldZ + 0.3D, "Squid responds without waiting for a tentacle pulse: " + (squid.getZ() - oldZ));
            owner.stopRiding();
            h.succeed();
        });
    }

    @GameTest(batch = "momotaro", template = "door_arena", timeoutTicks = 80)
    public static void riddenSpiderClimbsAWall(GameTestHelper h) {
        Player owner = barePlayer(h, 3, 8);
        for (int x = 5; x <= 11; x++) for (int z = 5; z <= 12; z++)
            h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        for (int x = 7; x <= 9; x++) for (int y = 2; y <= 5; y++)
            h.setBlock(new BlockPos(x, y, 10), Blocks.STONE);
        Spider spider = mob(h, EntityType.SPIDER, 8, 8);
        spider.setNoAi(false);
        spider.setNoGravity(false);
        MomotaroState.tame(spider, owner);
        owner.startRiding(spider, true);
        owner.zza = 1.0F;
        owner.setYRot(0);
        double oldY = spider.getY();
        h.runAfterDelay(25, () -> {
            h.assertTrue(spider.getY() > oldY + 0.3D, "Spider climbs through its vanilla wall collision ability: " + spider.position());
            owner.stopRiding();
            h.succeed();
        });
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void followUsesBoundedNavigationAndFreeRoamingStopsIt(GameTestHelper h) throws ReflectiveOperationException {
        Player owner = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 10, 8);
        cow.setNoAi(false);
        MomotaroState.tame(cow, owner);
        MomotaroFollowGoal follow = new MomotaroFollowGoal(cow);
        // GameTest's mock player is not in PlayerList, so provide the goal's owner directly.
        var ownerField = MomotaroFollowGoal.class.getDeclaredField("owner");
        ownerField.setAccessible(true);
        ownerField.set(follow, owner);
        follow.start();
        follow.tick();
        h.assertTrue(!cow.getNavigation().isDone(), "Following starts a real navigation path");
        cow.getNavigation().tick();
        h.assertTrue(cow.getMoveControl().getSpeedModifier() <= 2.0D
                        && cow.getMoveControl().getSpeedModifier() * cow.getAttributeValue(Attributes.MOVEMENT_SPEED) <= MomotaroFollowGoal.MAX_SPEED,
                "Following cannot reuse the riding/panic speed or exceed its cap");
        MomotaroState.setFollowing(cow, false);
        h.assertTrue(cow.getNavigation().isDone(), "Free roaming immediately clears the follow path");
        h.assertTrue(cow.goalSelector.getAvailableGoals().stream().noneMatch(g -> g.getGoal() instanceof MomotaroStayGoal),
                "Free roaming must not install a goal that blocks wandering");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void stayAndFollowTogglesPersist(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        p.interactOn(cow, InteractionHand.MAIN_HAND);
        h.assertTrue(!MomotaroState.isStaying(cow), "Tamed pets follow by default");
        h.assertTrue(MomotaroState.toggleStaying(cow), "First toggle switches to stay");
        h.assertTrue(MomotaroState.isStaying(cow), "Stay mode is active");
        CompoundTag saved = cow.saveWithoutId(new CompoundTag());
        Cow restored = EntityType.COW.create(h.getLevel());
        restored.load(saved);
        h.assertTrue(MomotaroState.isStaying(restored), "Stay mode must survive save/load");
        MomotaroState.toggleStaying(cow);
        h.assertTrue(!MomotaroState.isStaying(cow), "Follow mode is active again");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void freeRoamingKeepsRidingAvailable(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        p.interactOn(cow, InteractionHand.MAIN_HAND);
        MomotaroState.setStaying(cow, true);
        h.assertTrue(MomotaroMount.tryMount(p, cow) && p.isPassenger(), "The owner can still ride a staying pet");
        p.stopRiding();
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void tamedCowsCanStillBreed(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        p.interactOn(cow, InteractionHand.MAIN_HAND);
        h.assertTrue(MomotaroState.isTamed(cow), "Cow is tamed first");
        // 手持小麦喂食驯服过的牛：原版繁殖入口必须照常工作
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(net.minecraft.world.item.Items.WHEAT));
        p.interactOn(cow, InteractionHand.MAIN_HAND);
        h.assertTrue(cow.isInLove(), "Feeding wheat to a tamed cow must trigger vanilla love");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void creeperFuseIsCancelledByFeeding(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        Creeper creeper = mob(h, EntityType.CREEPER, 8, 8);
        creeper.setSwellDir(1);
        p.interactOn(creeper, InteractionHand.MAIN_HAND);
        h.assertTrue(creeper.getSwellDir() == -1, "Feeding must defuse the creeper");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void blacklistedEntitiesAreNotAffected(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        h.assertTrue(!MomotaroRules.canBeAffected(p), "Players are never affected");
        ArmorStand stand = EntityType.ARMOR_STAND.create(h.getLevel());
        h.assertTrue(!MomotaroRules.canBeAffected(stand), "Armor stands are never affected");
        Entity dragon = EntityType.ENDER_DRAGON.create(h.getLevel());
        h.assertTrue(!MomotaroRules.canBeAffected(dragon), "Bosses are never affected");
        Cow cow = mob(h, EntityType.COW, 8, 8);
        h.assertTrue(MomotaroRules.canBeAffected(cow), "Ordinary animals are affected");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void ridingJumpsWithTheSpaceKey(GameTestHelper h) {
        Player owner = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        cow.setNoAi(false);
        owner.interactOn(cow, InteractionHand.MAIN_HAND);
        owner.startRiding(cow, true);
        owner.jumping = true;   // 模拟按住空格（服务端由 ServerboundPlayerInputPacket 写入同一字段）
        cow.aiStep();           // 第一 tick：骑乘 Goal 启动
        cow.aiStep();           // 原生控制器后持续接收空格输入
        String info = "onGround=" + cow.onGround() + " pos=" + cow.position();
        h.assertTrue(cow.jumping, "The rider's space key must reach the mount's jump control: " + info);
        owner.jumping = false;
        owner.stopRiding();
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void riddenSpeedFollowsOwnAttribute(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        Zombie zombie = mob(h, EntityType.ZOMBIE, 10, 8);
        p.interactOn(cow, InteractionHand.MAIN_HAND);
        p.interactOn(zombie, InteractionHand.MAIN_HAND);
        float cowSpeed = (float) cow.getAttributeValue(Attributes.MOVEMENT_SPEED);
        float zombieSpeed = (float) zombie.getAttributeValue(Attributes.MOVEMENT_SPEED);
        // 牛有 PanicGoal(2.0)：骑乘取它的逃跑速度；僵尸只有 1.0 的攻击/游荡速度
        near(h, MomotaroState.rideSpeedMultiplier(cow), 2.0, "Cow rides at its own panic speed");
        near(h, MomotaroMount.riddenSpeed(cow), cowSpeed * 2.0F, "Cow ride speed = attribute × 2.0");
        near(h, MomotaroState.rideSpeedMultiplier(zombie), 1.0, "Zombie keeps its own 1.0 speed");
        near(h, MomotaroMount.riddenSpeed(zombie), zombieSpeed, "Zombie ride speed = attribute");
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void seatHeightFollowsTheScaledBoundingBox(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        p.interactOn(cow, InteractionHand.MAIN_HAND);
        double normalSeat = MomotaroMount.seatY(cow, p);
        h.assertTrue(normalSeat < cow.getY() + cow.getBbHeight() && normalSeat > cow.getY(),
                "Rider sits inside the top region");
        Player grower = barePlayer(h, 4, 3);
        grower.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(GadgetRegistry.ENLARGING_LIGHT.get()));
        ScaleService.enlarge(grower, cow);
        h.runAfterDelay(EntityScale.ANIMATION_TICKS + 2L, () -> {
            h.assertTrue(EntityScale.level(cow) == 2, "The cow was enlarged once");
            near(h, cow.getBbHeight(), 1.4D * 2, "2x cow is twice as tall");
            near(h, MomotaroMount.seatY(cow, p) - normalSeat, 1.4D, "The seat rises exactly with the grown height");
            h.succeed();
        });
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void scalingAfterTamingKeepsTheBond(GameTestHelper h) {
        Player p = playerWithDumpling(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        p.interactOn(cow, InteractionHand.MAIN_HAND);
        Player grower = barePlayer(h, 4, 3);
        grower.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(GadgetRegistry.ENLARGING_LIGHT.get()));
        ScaleService.enlarge(grower, cow);
        h.runAfterDelay(EntityScale.ANIMATION_TICKS + 2L, () -> {
            h.assertTrue(MomotaroState.isTamed(cow) && p.getUUID().equals(MomotaroState.ownerUuid(cow)),
                    "Enlarging a tamed cow keeps the momotaro bond");
            h.assertTrue(MomotaroMount.canMount(p, cow), "The owner can still ride the enlarged cow");
            h.succeed();
        });
    }

    private static void near(GameTestHelper h, double actual, double expected, String message) {
        h.assertTrue(Math.abs(actual - expected) < 0.001, message + ": expected=" + expected + " actual=" + actual);
    }

    private MomotaroGameTests() {}
}
