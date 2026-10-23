package dev.xiaoye.doraemon.momotaro;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Saddleable;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import java.util.ArrayList;
import java.util.List;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MomotaroRidingGameTests {
    private static Vec3 at(GameTestHelper h) {
        return Vec3.atLowerCornerOf(h.absolutePos(new BlockPos(8, 3, 8)));
    }

    private static Mob mount(GameTestHelper h, EntityType<?> type, Player rider) {
        Mob mob = (Mob) type.create(h.getLevel());
        mob.setPos(at(h));
        if (mob instanceof Camel camel) camel.standUpInstantly();
        mob.setOnGround(true);
        h.getLevel().addFreshEntity(mob);
        MomotaroState.tame(mob, rider);
        rider.startRiding(mob, true);
        return mob;
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void allVanillaLandMountsRespondToFourHeadings(GameTestHelper h) {
        Player rider = h.makeMockPlayer();
        List<String> failures = new ArrayList<>();
        int checked = 0;
        for (EntityType<?> type : BuiltInRegistries.ENTITY_TYPE) {
            if (!BuiltInRegistries.ENTITY_TYPE.getKey(type).getNamespace().equals("minecraft")
                    || MomotaroTuning.UNAFFECTABLE.contains(type) || type == EntityType.PLAYER) continue;
            Entity candidate = type.create(h.getLevel());
            if (!(candidate instanceof Mob mob)) {
                if (candidate != null) candidate.discard();
                continue;
            }
            mob.setPos(at(h));
            if (mob instanceof Camel camel) camel.standUpInstantly();
            mob.setNoGravity(true);
            h.getLevel().addFreshEntity(mob);
            MomotaroState.tame(mob, rider);
            rider.startRiding(mob, true);
            rider.zza = 1;
            for (int yaw : new int[]{0, 90, 180, -90}) {
                rider.setYRot(yaw);
                mob.setDeltaMovement(Vec3.ZERO);
                mob.setOnGround(true);
                Vec3 before = mob.position();
                mob.aiStep();
                Vec3 expected = new Vec3(-Math.sin(Math.toRadians(yaw)), 0, Math.cos(Math.toRadians(yaw)));
                if (mob.position().subtract(before).dot(expected) < 0.005D) {
                    failures.add(BuiltInRegistries.ENTITY_TYPE.getKey(type) + " yaw=" + yaw
                            + " moved=" + mob.position().subtract(before) + " motion=" + mob.getDeltaMovement()
                            + " rider=" + (MomotaroMount.serverRider(mob)==rider) + " alive=" + rider.isAlive()
                            + " target=" + mob.getTarget() + " input=" + mob.xxa + "," + mob.zza);
                    break;
                }
            }
            checked++;
            rider.stopRiding();
            mob.discard();
        }
        h.assertTrue(checked >= 60, "The matrix must cover the full vanilla Mob registry");
        h.assertTrue(failures.isEmpty(), "Mounts that ignored rider direction (" + checked + " checked): " + failures);
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void endermanRidingStartsAcrossAiRandomSeeds(GameTestHelper h) {
        Player rider=h.makeMockPlayer();
        for(int seed=0;seed<32;seed++) {
            Mob mob=mount(h,EntityType.ENDERMAN,rider);mob.getRandom().setSeed(seed);mob.setNoGravity(true);
            rider.zza=1;rider.setYRot(0);mob.setDeltaMovement(Vec3.ZERO);
            Vec3 before=mob.position();mob.aiStep();
            h.assertTrue(mob.getZ()-before.z>.005,"Enderman first riding step seed="+seed+" movement="+mob.position().subtract(before)
                    +" motion="+mob.getDeltaMovement()+" rider="+(MomotaroMount.serverRider(mob)==rider)+" input="+mob.zza);
            rider.stopRiding();
            var unmounted=new net.minecraftforge.event.entity.EntityTeleportEvent.EnderEntity(mob,mob.getX()+4,mob.getY(),mob.getZ());
            MomotaroEvents.riddenEndermanTeleport(unmounted);
            h.assertTrue(!unmounted.isCanceled(),"Dismounting must restore the enderman's native teleport behavior");
            mob.discard();
        }
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void everyVanillaFlyerLaunchesAndStrafes(GameTestHelper h) {
        Player rider = h.makeMockPlayer();
        List<String> failures = new ArrayList<>();
        for (EntityType<?> type : List.of(EntityType.GHAST, EntityType.PHANTOM, EntityType.BAT,
                EntityType.BLAZE, EntityType.VEX, EntityType.BEE, EntityType.PARROT, EntityType.ALLAY)) {
            Mob mob = mount(h, type, rider);
            rider.zza = 0;
            rider.xxa = 0;
            rider.jumping = true;
            double y = mob.getY();
            mob.aiStep();
            if (mob.getY() < y + 0.04) failures.add(type + " launch");
            rider.jumping = false;
            rider.xxa = 1;
            rider.setYRot(90);
            mob.setDeltaMovement(Vec3.ZERO);
            double z = mob.getZ();
            mob.aiStep();
            if (mob.getZ() < z + 0.01) failures.add(type + " strafe");
            rider.xxa = 0;
            // Without input a hovering mount must not resume random flight.
            for (int i = 0; i < 15; i++) mob.aiStep();
            if (mob.getDeltaMovement().length() > 0.015) failures.add(type + " idle drift");
            rider.stopRiding();
            h.assertTrue(!mob.saveWithoutId(new CompoundTag()).getBoolean("NoGravity"),
                    "Riding must not persist a gravity override for " + type);
            mob.discard();
        }
        h.assertTrue(failures.isEmpty(), "Flying control failures: " + failures);
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void aquaticMountsTurnAndDive(GameTestHelper h) {
        for (int x = 5; x <= 12; x++) for (int y = 1; y <= 7; y++) for (int z = 5; z <= 12; z++)
            h.setBlock(new BlockPos(x, y, z), Blocks.WATER);
        Player rider = h.makeMockPlayer();
        List<String> failures = new ArrayList<>();
        for (EntityType<?> type : List.of(EntityType.SQUID, EntityType.GLOW_SQUID, EntityType.DOLPHIN,
                EntityType.COD, EntityType.SALMON, EntityType.PUFFERFISH, EntityType.TROPICAL_FISH,
                EntityType.AXOLOTL, EntityType.GUARDIAN, EntityType.ELDER_GUARDIAN,
                EntityType.TURTLE, EntityType.DROWNED)) {
            Mob mob = mount(h, type, rider);
            rider.zza = 1;
            rider.setYRot(90);
            rider.setXRot(35);
            mob.baseTick(); // Refresh the actual fluid contact before travel.
            Vec3 before = mob.position();
            for (int i = 0; i < 4; i++) mob.aiStep();
            Vec3 moved = mob.position().subtract(before);
            if (moved.x >= -0.02 || moved.y >= -0.01) failures.add(type + " " + moved);
            rider.stopRiding();
            mob.discard();
        }
        h.assertTrue(failures.isEmpty(), "Swimming control failures: " + failures);
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void nativeSaddlesKeepDirectionalInputAndHorseJump(GameTestHelper h) throws ReflectiveOperationException {
        Player rider = h.makeMockPlayer();
        for (EntityType<?> type : List.of(EntityType.PIG, EntityType.STRIDER)) {
            Mob mob = mount(h, type, rider);
            ((Saddleable) mob).equipSaddle(null);
            rider.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(type == EntityType.PIG
                    ? Items.CARROT_ON_A_STICK : Items.WARPED_FUNGUS_ON_A_STICK));
            h.assertTrue(mob.getControllingPassenger() == rider, "Vanilla saddle control remains available");
            var inputMethod = mob.getClass().getDeclaredMethod("getRiddenInput", Player.class, Vec3.class);
            inputMethod.setAccessible(true);
            rider.zza = 0;
            rider.xxa = 0;
            h.assertTrue(((Vec3) inputMethod.invoke(mob, rider, Vec3.ZERO)).lengthSqr() == 0,
                    "Holding a steering item must not force a tamed mount forward");
            rider.zza = -1;
            rider.xxa = 1;
            Vec3 input = (Vec3) inputMethod.invoke(mob, rider, Vec3.ZERO);
            h.assertTrue(input.x > 0 && input.z < 0, "Native saddle control accepts strafing and reversing");
            rider.stopRiding();
            mob.discard();
        }
        Horse horse = (Horse) mount(h, EntityType.HORSE, rider);
        horse.equipSaddle(null);
        h.assertTrue(horse.getControllingPassenger() == rider && horse.canJump(),
                "Saddled horses retain native control and charged jumping");
        rider.stopRiding();
        horse.discard();
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void sittingCamelStandsForRiderAndDismountReleasesFlight(GameTestHelper h) {
        Player rider = h.makeMockPlayer();
        Camel camel = (Camel) mount(h, EntityType.CAMEL, rider);
        camel.sitDown();
        rider.zza = 1;
        camel.aiStep();
        h.assertTrue(!camel.isCamelSitting(), "An unsaddled camel starts standing when its rider moves");
        rider.stopRiding();
        camel.discard();
        Mob bat = mount(h, EntityType.BAT, rider);
        rider.zza = 0;
        rider.jumping = true;
        bat.aiStep();
        h.assertTrue(bat.isNoGravity(), "Flying rider input enables lift");
        rider.stopRiding();
        h.assertTrue(!bat.isNoGravity(), "Gravity resumes immediately when the rider dismounts");
        bat.discard();
        h.succeed();
    }

    @GameTest(batch = "momotaro", template = "door_arena")
    public static void hoppingMountsRetainTheirNativeJump(GameTestHelper h) {
        Player rider = h.makeMockPlayer();
        rider.zza = 1;
        for (EntityType<?> type : List.of(EntityType.SLIME, EntityType.MAGMA_CUBE, EntityType.RABBIT)) {
            Mob mob = mount(h, type, rider);
            double before = mob.getY();
            mob.aiStep();
            h.assertTrue(mob.getY() > before + 0.05, type + " hops while moving instead of sliding");
            rider.stopRiding();
            mob.discard();
        }
        h.succeed();
    }
}
