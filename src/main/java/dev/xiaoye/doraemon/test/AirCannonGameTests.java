package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.aircannon.*;
import dev.xiaoye.doraemon.bag.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Spider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.item.*;
import net.minecraft.world.item.enchantment.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LootingLevelEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import java.util.List;
import java.util.UUID;
import static dev.xiaoye.doraemon.aircannon.AirCannonTuning.*;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AirCannonGameTests {
    private static ItemStack cannon() { return new ItemStack(GadgetRegistry.AIR_CANNON.get()); }
    private static Vec3 at(GameTestHelper h, double x, double y, double z) {
        return Vec3.atLowerCornerOf(h.absolutePos(BlockPos.ZERO)).add(x, y, z);
    }
    private static Player player(GameTestHelper h) {
        h.killAllEntities();
        Player p = h.makeMockPlayer(); p.getAbilities().invulnerable = false;
        p.setPos(at(h, 8, 2, 3)); p.setYRot(0); p.setXRot(0);
        p.setItemInHand(InteractionHand.MAIN_HAND, cannon()); return p;
    }
    private static <T extends Mob> T mob(GameTestHelper h, EntityType<T> type, double x, double z) {
        T mob = type.create(h.getLevel()); mob.setPos(at(h, x, 2, z));
        mob.setNoAi(true); mob.setNoGravity(true); mob.setOnGround(true); h.getLevel().addFreshEntity(mob); return mob;
    }
    private static AirProjectile shot(GameTestHelper h, Player p, ItemStack weapon) {
        AirProjectile shot = AirProjectile.firedBy(h.getLevel(), p, weapon);
        shot.setPos(at(h, 8, 2.7, 5)); shot.setDeltaMovement(0, 0, AIR_PROJECTILE_SPEED);
        h.getLevel().addFreshEntity(shot); return shot;
    }
    private static void hit(AirProjectile shot) { for (int i = 0; i < 5 && !shot.isRemoved(); i++) shot.tick(); }
    private static void near(GameTestHelper h, double actual, double expected, String message) {
        h.assertTrue(Math.abs(actual - expected) < .001, message + ": expected=" + expected + " actual=" + actual);
    }

    private static AirProjectile fireAt(GameTestHelper h, Player player, LivingEntity target) {
        Vec3 aim = target.getBoundingBox().getCenter().subtract(player.getEyePosition());
        player.setYRot((float) Math.toDegrees(Math.atan2(-aim.x, aim.z)));
        player.setXRot((float) -Math.toDegrees(Math.atan2(aim.y, aim.horizontalDistance())));
        h.assertTrue(GadgetRegistry.AIR_CANNON.get().use(h.getLevel(), player, InteractionHand.MAIN_HAND).getResult()
                == InteractionResult.CONSUME, "Normal item use must accept the shot");
        var shots = h.getLevel().getEntitiesOfClass(AirProjectile.class, player.getBoundingBox().inflate(2),
                projectile -> projectile.getOwner() == player);
        h.assertTrue(shots.size() == 1, "Normal item use must spawn exactly one projectile");
        return shots.get(0);
    }

    @GameTest(template = "door_arena")
    public static void normalUseHitsCrosshairTargetFromActualMuzzle(GameTestHelper h) {
        Player p = player(h);
        Cow target = mob(h, EntityType.COW, 8, 8);
        AirProjectile projectile = fireAt(h, p, target);
        hit(projectile);
        near(h, target.getHealth(), 4, "A normally aimed shot must deal damage without repositioning the projectile");
        h.assertTrue(projectile.isRemoved(), "The aimed projectile must stop at its target");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void normalUseHitsSmallTargetBelowEyeLevel(GameTestHelper h) {
        Player p = player(h);
        var target = mob(h, EntityType.CHICKEN, 8, 8);
        hit(fireAt(h, p, target));
        h.assertTrue(target.getHealth() == 0, "The actual muzzle trajectory must hit a chicken below the player's eyes");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void normalUseHitsPointBlankTarget(GameTestHelper h) {
        Player p = player(h);
        Cow target = mob(h, EntityType.COW, 8, 3.9);
        hit(fireAt(h, p, target));
        near(h, target.getHealth(), 4, "A point-blank shot from the actual muzzle must damage the aimed target");
        h.succeed();
    }

    @GameTest(template = "door_arena", timeoutTicks = 30)
    public static void normalUseHitsDuringServerTicks(GameTestHelper h) {
        Player p = player(h);
        Cow target = mob(h, EntityType.COW, 8, 8);
        AirProjectile projectile = fireAt(h, p, target);
        h.runAfterDelay(8, () -> {
            near(h, target.getHealth(), 4, "The real server must advance the fired projectile and apply its damage");
            h.assertTrue(projectile.isRemoved(), "The server-ticked projectile must stop at its target");
            h.succeed();
        });
    }

    @GameTest(template = "door_arena")
    public static void normalUseHitsAcrossAimingAnglesAndHands(GameTestHelper h) {
        for (HumanoidArm arm : HumanoidArm.values()) {
            for (int angle = 0; angle < 360; angle += 45) {
                for (double range : new double[]{1, 3, 6}) {
                    Player p = player(h);
                    p.setMainArm(arm);
                    p.setPos(at(h, 8, 2, 8));
                    double yaw = Math.toRadians(angle);
                    Cow target = mob(h, EntityType.COW, 8 - Math.sin(yaw) * range, 8 + Math.cos(yaw) * range);
                    hit(fireAt(h, p, target));
                    near(h, target.getHealth(), 4, "Aimed shot must hit: arm=" + arm + " yaw=" + angle + " range=" + range);
                }
            }
        }
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void visibleAirWaveEdgeDamagesTarget(GameTestHelper h) {
        Player p = player(h);
        // The outer ring has radius .20: a .17-block gap visibly intersects the cow.
        Cow target = mob(h, EntityType.COW, 8.62, 8);
        hit(shot(h, p, cannon()));
        near(h, target.getHealth(), 4, "A target intersecting the visible air wave must receive the direct hit");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void targetOutsideVisibleAirWaveIsNotHit(GameTestHelper h) {
        Player p = player(h);
        // A .23-block gap clears the outer ring and must not become an assisted hit.
        Cow target = mob(h, EntityType.COW, 8.68, 8);
        hit(shot(h, p, cannon()));
        near(h, target.getHealth(), 10, "A target outside the visible air wave must remain unharmed");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void vanillaIronSwordAndPrimaryDamage(GameTestHelper h) {
        Player p = player(h); p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
        // Attribute modifiers from the actual vanilla item plus the vanilla player base.
        double sword = Player.createAttributes().build().getBaseValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)
                + Items.IRON_SWORD.getDefaultAttributeModifiers(EquipmentSlot.MAINHAND)
                .get(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE).stream().mapToDouble(m -> m.getAmount()).sum();
        near(h, AIR_CANNON_BASE_DAMAGE, sword, "Cannon must match the actual vanilla iron sword");
        near(h, sword, 6, "1.20.1 ordinary full iron sword attack");
        Cow target = mob(h, EntityType.COW, 8, 8);
        AirProjectile shot = shot(h, p, cannon()); hit(shot);
        near(h, target.getHealth(), 4, "A direct hit must damage exactly once");
        h.assertTrue(shot.isRemoved(), "The projectile is consumed by its first target");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void aoeUsesOneBlockAndNeverDoubleHitsPrimary(GameTestHelper h) {
        Player p = player(h); Cow main = mob(h, EntityType.COW, 8, 8);
        Cow left = mob(h, EntityType.COW, 6.6, 8), right = mob(h, EntityType.COW, 9.4, 8);
        Cow outside = mob(h, EntityType.COW, 9.5, 8), behind = mob(h, EntityType.COW, 8, 10);
        hit(shot(h, p, cannon()));
        near(h, main.getHealth(), 4, "Primary excludes itself from AoE");
        near(h, left.getHealth(), 5.5, "Left secondary keeps fractional damage");
        near(h, right.getHealth(), 5.5, "Right secondary keeps fractional damage");
        near(h, outside.getHealth(), 10, "A body beyond the one-block blast sphere is excluded");
        near(h, behind.getHealth(), 10, "Projectile does not pierce");
        h.assertTrue(left.getDeltaMovement().x < 0 && right.getDeltaMovement().x > 0, "Secondary targets move radially outward");
        near(h, main.getDeltaMovement().z, AIR_CANNON_BASE_KNOCKBACK, "Primary uses flight direction and one knockback only");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void aoeSphereExcludesDistantDiagonalBodies(GameTestHelper h) {
        Player p = player(h); mob(h, EntityType.COW, 8, 8);
        Cow touching = mob(h, EntityType.COW, 9.1, 9.1);
        Cow outside = mob(h, EntityType.COW, 9.3, 9.3);
        hit(shot(h, p, cannon()));
        near(h, touching.getHealth(), 5.5, "A diagonal body intersecting the sphere receives secondary damage");
        near(h, outside.getHealth(), 10, "A broad-phase corner outside the sphere is excluded");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void aoeReachesBodiesAboveTheBlast(GameTestHelper h) {
        Player p = player(h); mob(h, EntityType.COW, 8, 8);
        Cow above = mob(h, EntityType.COW, 8.8, 8);
        above.setPos(at(h, 8.8, 3.2, 8));
        Cow outside = mob(h, EntityType.COW, 8.8, 8);
        outside.setPos(at(h, 8.8, 3.8, 8));
        hit(shot(h, p, cannon()));
        near(h, above.getHealth(), 5.5, "An elevated body inside the sphere receives secondary damage");
        near(h, outside.getHealth(), 10, "An elevated body outside the sphere is excluded");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void expandedAoeStillRespectsSolidObstructions(GameTestHelper h) {
        Player p = player(h);
        var main = mob(h, EntityType.CHICKEN, 8, 8.5);
        Cow sheltered = mob(h, EntityType.COW, 9.2, 8.5);
        h.getLevel().setBlockAndUpdate(h.absolutePos(new BlockPos(8, 2, 8)), Blocks.IRON_BARS.defaultBlockState());
        hit(shot(h, p, cannon()));
        near(h, main.getHealth(), 0, "The primary target is directly hit beside the bars");
        near(h, sheltered.getHealth(), 10, "A nearby body behind a solid collision shape is protected");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void smiteDoesNotLeakToOtherMobTypes(GameTestHelper h) {
        Player p = player(h); Skeleton main = mob(h, EntityType.SKELETON, 8, 8);
        Spider spider = mob(h, EntityType.SPIDER, 8, 8.95);
        ItemStack weapon = cannon(); weapon.enchant(Enchantments.SMITE, 2);
        hit(shot(h, p, weapon));
        near(h, main.getHealth(), 9, "Undead receives the vanilla Smite bonus");
        near(h, spider.getHealth(), 11.5, "Non-undead AoE does not inherit Smite"); h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void secondaryUndeadGetsItsOwnSmiteBonus(GameTestHelper h) {
        Player p = player(h); Cow main = mob(h, EntityType.COW, 8, 8);
        Skeleton other = mob(h, EntityType.SKELETON, 8.8, 8);
        ItemStack weapon = cannon(); weapon.enchant(Enchantments.SMITE, 2);
        hit(shot(h, p, weapon));
        near(h, main.getHealth(), 4, "Main is not undead");
        near(h, other.getHealth(), 11.75, "Secondary gets (6+5)*.75"); h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void sharpnessBaneFireAndKnockback(GameTestHelper h) {
        Player p = player(h); Spider main = mob(h, EntityType.SPIDER, 8, 8);
        ItemStack weapon = cannon(); weapon.enchant(Enchantments.BANE_OF_ARTHROPODS, 2);
        weapon.enchant(Enchantments.FIRE_ASPECT, 1); weapon.enchant(Enchantments.KNOCKBACK, 1);
        AirProjectile projectile = shot(h, p, weapon);
        ItemStack sharp = cannon(); sharp.enchant(Enchantments.SHARPNESS, 3);
        AirProjectile sharpShot = AirProjectile.firedBy(h.getLevel(), p, sharp);
        near(h, sharpShot.damageFor(main, false), 8, "Vanilla Sharpness III bonus is 2");
        hit(projectile);
        near(h, main.getHealth(), 5, "Bane damage follows vanilla");
        h.assertTrue(main.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "Bane preserves its vanilla slowness");
        h.assertTrue(main.isOnFire(), "Fire Aspect ignites damaged entities");
        near(h, main.getDeltaMovement().z, 1.1, "Knockback I adds .5"); h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void enchantmentsSurviveSwitchingAndNbt(GameTestHelper h) {
        Player p = player(h); ItemStack weapon = cannon(); weapon.enchant(Enchantments.SHARPNESS, 3);
        weapon.enchant(Enchantments.MOB_LOOTING, 3); p.setItemInHand(InteractionHand.MAIN_HAND, weapon);
        AirProjectile projectile = shot(h, p, weapon);
        weapon.setTag(null); p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        Cow target = mob(h, EntityType.COW, 8, 8);
        near(h, projectile.damageFor(target, false), 8, "In-flight enchantments are a snapshot");
        LootingLevelEvent event = new LootingLevelEvent(target, projectile.airDamageSource(), 0);
        MinecraftForge.EVENT_BUS.post(event);
        h.assertTrue(event.getLootingLevel() == 3, "Looting uses the fired weapon after a hand swap");
        CompoundTag saved = projectile.saveWithoutId(new CompoundTag());
        AirProjectile loaded = new AirProjectile(GadgetRegistry.AIR_PROJECTILE.get(), h.getLevel()); loaded.load(saved);
        h.assertTrue(ItemStack.isSameItemSameTags(loaded.weaponSnapshot(), projectile.weaponSnapshot()), "Projectile NBT keeps weapon enchantments");
        ItemStack restored = ItemStack.of(projectile.weaponSnapshot().save(new CompoundTag()));
        h.assertTrue(EnchantmentHelper.getItemEnchantmentLevel(Enchantments.SHARPNESS, restored) == 3, "Item NBT persists enchantments");
        projectile.discard(); h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void cooldownCannotBeBypassedWithOtherStacks(GameTestHelper h) {
        Player p = player(h); var item = GadgetRegistry.AIR_CANNON.get();
        h.assertTrue(item.use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult() == InteractionResult.CONSUME, "First shot accepted");
        for (int i = 0; i < 30; i++) {
            p.setItemInHand(InteractionHand.MAIN_HAND, cannon());
            h.assertTrue(item.use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult() == InteractionResult.FAIL, "Duplicate request rejected");
        }
        for (int i = 0; i < 7; i++) p.getCooldowns().tick();
        h.assertTrue(item.use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult() == InteractionResult.FAIL, "Seven ticks is too early");
        p.getCooldowns().tick();
        h.assertTrue(item.use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult() == InteractionResult.CONSUME, "Eight ticks permits the next shot");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void waterRejectsWithoutCooldownAndRainIsAllowed(GameTestHelper h) {
        Player p = player(h); var item = GadgetRegistry.AIR_CANNON.get();
        h.getLevel().setBlockAndUpdate(p.blockPosition(), Blocks.WATER.defaultBlockState());
        h.assertTrue(item.use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult() == InteractionResult.FAIL, "Body contact with water forbids firing");
        h.assertTrue(!p.getCooldowns().isOnCooldown(item), "Wet failure must not apply firing cooldown");
        h.getLevel().setBlockAndUpdate(p.blockPosition(), Blocks.AIR.defaultBlockState());
        boolean rain = h.getLevel().isRaining(), thunder = h.getLevel().isThundering();
        try {
            h.getLevel().setWeatherParameters(0, 100, true, false);
            h.assertTrue(!AirCannonItem.submerged(p), "Rain is not submersion");
            h.assertTrue(item.use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult() == InteractionResult.CONSUME, "Rain permits firing");
        } finally { h.getLevel().setWeatherParameters(0, 100, rain, thunder); }
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void wallStopsProjectileWithoutAoeOrDestruction(GameTestHelper h) {
        Player p = player(h); Cow target = mob(h, EntityType.COW, 8, 8);
        BlockPos wall = h.absolutePos(new BlockPos(8, 2, 7)); h.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        AirProjectile projectile = shot(h, p, cannon()); hit(projectile);
        h.assertTrue(projectile.isRemoved(), "Wall consumes shot");
        near(h, target.getHealth(), 10, "Block impact must not trigger AoE");
        h.assertTrue(h.getLevel().getBlockState(wall).is(Blocks.STONE), "Wall is intact"); h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void thinWaterCrossingStopsFastProjectile(GameTestHelper h) {
        Player p = player(h); Cow target = mob(h, EntityType.COW, 8, 8);
        h.getLevel().setBlockAndUpdate(h.absolutePos(new BlockPos(8, 2, 6)), Blocks.WATER.defaultBlockState());
        AirProjectile projectile = shot(h, p, cannon()); projectile.tick();
        h.assertTrue(projectile.isRemoved(), "Swept trace detects water crossed within a single tick");
        near(h, target.getHealth(), 10, "Water prevents damage behind it"); h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void pointBlankAndMuzzleObstruction(GameTestHelper h) {
        Player p = player(h); Cow target = mob(h, EntityType.COW, 8, 5);
        AirProjectile projectile = shot(h, p, cannon()); projectile.tick();
        near(h, target.getHealth(), 4, "Starting inside a target box still collides");
        h.assertTrue(projectile.isRemoved(), "Point blank consumes projectile");
        Player nearWall = player(h);
        BlockPos wall = h.absolutePos(new BlockPos(7, 3, 3)); h.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        AirProjectile obstructed = AirProjectile.firedBy(h.getLevel(), nearWall, cannon()); h.getLevel().addFreshEntity(obstructed); obstructed.tick();
        h.assertTrue(obstructed.isRemoved(), "Eye-to-muzzle obstruction cannot shoot through the wall"); h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void shooterPetsArmorStandsAndInvulnerableAreExcluded(GameTestHelper h) {
        Player p = player(h); AirProjectile projectile = shot(h, p, cannon());
        Wolf pet = mob(h, EntityType.WOLF, 8, 8); pet.tame(p);
        ArmorStand stand = new ArmorStand(h.getLevel(), p.getX(), p.getY(), p.getZ());
        Cow immune = mob(h, EntityType.COW, 9, 8); immune.setInvulnerable(true);
        h.assertTrue(!projectile.legalTarget(p), "Shooter excluded");
        h.assertTrue(!projectile.legalTarget(pet), "Own pet excluded");
        h.assertTrue(!projectile.legalTarget(stand), "Armor stand excluded");
        h.assertTrue(!projectile.legalTarget(immune), "Invulnerable entity excluded");
        projectile.discard(); h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void teamsAndServerPvpAreRespected(GameTestHelper h) {
        Player p = player(h), other = player(h); AirProjectile projectile = shot(h, p, cannon());
        var server = h.getLevel().getServer(); boolean pvp = server.isPvpAllowed();
        try { server.setPvpAllowed(false); h.assertTrue(!projectile.legalTarget(other), "Server PvP off wins"); }
        finally { server.setPvpAllowed(pvp); }
        var scoreboard = h.getLevel().getScoreboard(); var team = scoreboard.addPlayerTeam("air" + UUID.randomUUID().toString().substring(0, 8));
        Cow friend = mob(h, EntityType.COW, 8, 8);
        try {
            team.setAllowFriendlyFire(false);
            scoreboard.addPlayerToTeam(p.getScoreboardName(), team); scoreboard.addPlayerToTeam(friend.getScoreboardName(), team);
            h.assertTrue(!projectile.legalTarget(friend), "Team ally excluded");
        } finally { scoreboard.removePlayerTeam(team); projectile.discard(); }
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void anvilAllowsUsefulEnchantmentsAndRejectsSweeping(GameTestHelper h) {
        Player p = player(h);
        for (Enchantment enchant : List.of(Enchantments.SHARPNESS, Enchantments.SMITE, Enchantments.BANE_OF_ARTHROPODS,
                Enchantments.KNOCKBACK, Enchantments.FIRE_ASPECT, Enchantments.MOB_LOOTING, Enchantments.VANISHING_CURSE,
                Enchantments.UNBREAKING, Enchantments.MENDING)) {
            AnvilMenu anvil = new AnvilMenu(0, p.getInventory());
            anvil.getSlot(0).set(cannon()); anvil.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchant, 1))); anvil.createResult();
            h.assertTrue(!anvil.getSlot(2).getItem().isEmpty(), "Anvil must accept " + enchant.getDescriptionId());
        }
        for (Enchantment enchant : List.of(Enchantments.SWEEPING_EDGE, Enchantments.POWER_ARROWS)) {
            AnvilMenu anvil = new AnvilMenu(0, p.getInventory());
            anvil.getSlot(0).set(cannon()); anvil.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(enchant, 1))); anvil.createResult();
            h.assertTrue(anvil.getSlot(2).getItem().isEmpty(), "Anvil must reject meaningless enchantment " + enchant.getDescriptionId());
        }
        ItemStack sharp = cannon(); sharp.enchant(Enchantments.SHARPNESS, 1);
        AnvilMenu incompatible = new AnvilMenu(0, p.getInventory()); incompatible.getSlot(0).set(sharp);
        incompatible.getSlot(1).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(Enchantments.SMITE, 1))); incompatible.createResult();
        h.assertTrue(incompatible.getSlot(2).getItem().isEmpty(), "Vanilla damage-enchantment incompatibility preserved");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void bagRoundTripKeepsEnchantedCannonAndFlightVelocity(GameTestHelper h) {
        Player p = player(h); p.getInventory().clearContent();
        ItemStack weapon = cannon(); weapon.enchant(Enchantments.SHARPNESS, 2);
        ItemStack bag = new ItemStack(GadgetRegistry.BAG.get()); BagData.ensureId(bag);
        var storage = NonNullList.withSize(BagTuning.STORAGE_SIZE, ItemStack.EMPTY); storage.set(0, weapon.copy()); BagData.writeStorage(bag, storage);
        var bindings = NonNullList.withSize(BagTuning.BINDING_COUNT, ItemStack.EMPTY); bindings.set(1, weapon.copy()); BagData.writeBindings(bag, bindings);
        p.getInventory().setItem(20, bag); p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(GadgetRegistry.TAKE_COPTER.get()));
        BagQuickSlots.use(p, 2); h.assertTrue(ItemStack.isSameItemSameTags(p.getMainHandItem(), weapon), "Shift+2 takes out the exact enchanted cannon");
        Vec3 velocity = new Vec3(.42, .32, -.17); p.setDeltaMovement(velocity);
        GadgetRegistry.AIR_CANNON.get().use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        ItemStack usedWeapon = p.getMainHandItem().copy();
        h.assertTrue(usedWeapon.getDamageValue() == 1, "Firing consumes one durability point");
        h.assertTrue(p.getDeltaMovement().equals(velocity), "Firing cannot change take-copter velocity");
        BagQuickSlots.use(p, 2); h.assertTrue(p.getMainHandItem().isEmpty(), "Shift+2 immediately clears the hand used by rendering");
        BagQuickSlots.use(p, 2); h.assertTrue(ItemStack.isSameItemSameTags(p.getMainHandItem(), usedWeapon), "Round trip preserves enchantments and actual wear");
        h.assertTrue(p.getCooldowns().isOnCooldown(GadgetRegistry.AIR_CANNON.get()), "Bag switching cannot reset cooldown"); h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void distanceAndLifetimeBoundProjectile(GameTestHelper h) {
        Player p = player(h); AirProjectile projectile = shot(h, p, cannon());
        // Isolate the range check from terrain above the game-test structure.
        Vec3 column = at(h, 8, 0, 5);
        int launchY = h.getLevel().getMaxBuildHeight() - 34;
        BlockPos launchBlock = BlockPos.containing(column.x, launchY, column.z);
        for (int dy = 0; dy <= AIR_PROJECTILE_MAX_DISTANCE + 1; dy++)
            h.getLevel().setBlock(launchBlock.above(dy), Blocks.AIR.defaultBlockState(), 3);
        Vec3 skyOrigin = new Vec3(column.x, launchY + 0.5D, column.z);
        projectile.setPos(skyOrigin);
        projectile.setDeltaMovement(0, AIR_PROJECTILE_SPEED, 0); Vec3 origin = projectile.position();
        for (int i = 0; i < 30 && !projectile.isRemoved(); i++) projectile.tick();
        h.assertTrue(projectile.isRemoved(), "Projectile cannot live indefinitely");
        near(h, projectile.position().distanceTo(origin), AIR_PROJECTILE_MAX_DISTANCE,
                "Travel is capped at 32 blocks from " + origin + " to " + projectile.position());
        AirProjectile slow = shot(h, p, cannon()); slow.setPos(skyOrigin); slow.setDeltaMovement(0, .01, 0);
        for (int i = 0; i <= AIR_PROJECTILE_LIFE_TIME && !slow.isRemoved(); i++) slow.tick();
        h.assertTrue(slow.isRemoved(), "Slow projectile also expires"); h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void offhandCannotFire(GameTestHelper h) {
        Player p = player(h); p.setItemInHand(InteractionHand.OFF_HAND, cannon());
        h.assertTrue(GadgetRegistry.AIR_CANNON.get().use(h.getLevel(), p, InteractionHand.OFF_HAND).getResult() == InteractionResult.FAIL,
                "Only main hand may fire");
        h.assertTrue(!p.getCooldowns().isOnCooldown(GadgetRegistry.AIR_CANNON.get()), "Offhand rejection does not consume cooldown"); h.succeed();
    }
}
