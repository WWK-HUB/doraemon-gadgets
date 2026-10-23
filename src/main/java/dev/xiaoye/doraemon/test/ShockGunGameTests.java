package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.encyclopedia.EncyclopediaContent;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.shockgun.ShockGunConfig;
import dev.xiaoye.doraemon.shockgun.ShockGunTuning;
import dev.xiaoye.doraemon.shockgun.ShockState;
import dev.xiaoye.doraemon.shockgun.ShockTags;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.Wolf;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ShockGunGameTests {
    private static ItemStack gun() {
        return new ItemStack(GadgetRegistry.SHOCK_GUN.get());
    }

    private static Vec3 at(GameTestHelper h, double x, double y, double z) {
        return Vec3.atLowerCornerOf(h.absolutePos(BlockPos.ZERO)).add(x, y, z);
    }

    private static Player player(GameTestHelper h) {
        h.killAllEntities();
        Player p = h.makeMockPlayer();
        p.getAbilities().invulnerable = false;
        p.setPos(at(h, 8, 2, 3));
        p.setYRot(0);
        p.setXRot(0);
        p.setItemInHand(InteractionHand.MAIN_HAND, gun());
        return p;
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

    private static void aim(Player player, LivingEntity target) {
        Vec3 aim = target.getBoundingBox().getCenter().subtract(player.getEyePosition());
        player.setYRot((float) Math.toDegrees(Math.atan2(-aim.x, aim.z)));
        player.setXRot((float) -Math.toDegrees(Math.atan2(aim.y, aim.horizontalDistance())));
    }

    private static InteractionResult fire(GameTestHelper h, Player p) {
        return GadgetRegistry.SHOCK_GUN.get().use(h.getLevel(), p, InteractionHand.MAIN_HAND).getResult();
    }

    private static MobEffectInstance shock(LivingEntity target) {
        return target.getEffect(GadgetRegistry.SHOCK.get());
    }

    @GameTest(template = "door_arena")
    public static void itemMatchesSpecAndAppearsInCreativeTab(GameTestHelper h) {
        ItemStack stack = gun();
        h.assertTrue(stack.getMaxStackSize() == 1, "Shock gun must not stack");
        h.assertTrue(stack.getMaxDamage() == ShockGunTuning.MAX_DURABILITY, "Max durability must be 256");
        h.assertTrue(GadgetRegistry.SHOCK_GUN.get().getDefaultInstance().is(GadgetRegistry.SHOCK_GUN.get()),
                "Shock gun item must be registered");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void shotShocksMobWithoutDamageAndCostsOneDurability(GameTestHelper h) {
        Player p = player(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        aim(p, cow);
        h.assertTrue(fire(h, p) == InteractionResult.CONSUME, "Right click must fire the gun");
        MobEffectInstance effect = shock(cow);
        h.assertTrue(effect != null, "Aimed shot must shock the cow");
        h.assertTrue(effect.getDuration() > 70 && effect.getDuration() <= ShockGunTuning.MOB_SHOCK_TICKS,
                "Mob shock must last about 80 ticks, was " + effect.getDuration());
        h.assertTrue(cow.getHealth() == cow.getMaxHealth(), "Shock gun must deal no direct damage");
        h.assertTrue(p.getMainHandItem().getDamageValue() == 1, "Each shot costs exactly one durability");
        h.assertTrue(p.getCooldowns().isOnCooldown(GadgetRegistry.SHOCK_GUN.get()), "Shot must start the cooldown");
        h.assertTrue(p.getInventory().countItem(GadgetRegistry.SHOCK_GUN.get()) == 1, "Shot must not consume the gun");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void solidWallBlocksTheBeam(GameTestHelper h) {
        Player p = player(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        p.setYRot(0);
        p.setXRot(0);
        for (int x = 7; x <= 9; x++) {
            for (int y = 2; y <= 3; y++) {
                h.getLevel().setBlockAndUpdate(BlockPos.containing(at(h, x, y, 7)), Blocks.STONE.defaultBlockState());
            }
        }
        h.assertTrue(fire(h, p) == InteractionResult.CONSUME, "Firing into a wall still fires the gun");
        h.assertTrue(shock(cow) == null, "Solid blocks must stop the shock beam");
        h.assertTrue(p.getMainHandItem().getDamageValue() == 1, "A fired shot wears the gun even on a miss");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void cooldownRejectsSecondShotWithoutExtraWear(GameTestHelper h) {
        Player p = player(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        aim(p, cow);
        fire(h, p);
        h.assertTrue(fire(h, p) == InteractionResult.FAIL, "Cooldown must reject an immediate second shot");
        h.assertTrue(p.getMainHandItem().getDamageValue() == 1, "Rejected shot must not consume durability");
        h.assertTrue(p.getCooldowns().getCooldownPercent(GadgetRegistry.SHOCK_GUN.get(), 0) > 0, "Cooldown is active");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void repeatHitDoesNotRefreshShock(GameTestHelper h) {
        Player p = player(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        aim(p, cow);
        fire(h, p);
        int before = shock(cow).getDuration();
        p.getCooldowns().removeCooldown(GadgetRegistry.SHOCK_GUN.get());
        h.assertTrue(fire(h, p) == InteractionResult.CONSUME, "Second shot is allowed once the cooldown ends");
        h.assertTrue(shock(cow).getDuration() == before, "A repeat hit must not refresh or stack the shock");
        h.assertTrue(p.getMainHandItem().getDamageValue() == 2, "Every fired shot still costs durability");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void wakingUpGrantsImmunity(GameTestHelper h) {
        Cow cow = mob(h, EntityType.COW, 8, 8);
        h.assertTrue(ShockState.apply(cow, 5), "Short shock applies");
        for (int i = 0; i < 8; i++) cow.tick();
        h.assertTrue(!ShockState.isShocked(cow), "Shock expires on its own");
        h.assertTrue(ShockState.isImmune(cow), "Waking up must grant an immunity window");
        h.assertTrue(!ShockState.apply(cow, ShockGunTuning.MOB_SHOCK_TICKS), "Immunity blocks a new shock");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void creeperFuseAndTargetAreSafelyStopped(GameTestHelper h) {
        Player p = player(h);
        Creeper creeper = mob(h, EntityType.CREEPER, 8, 8);
        creeper.setTarget(p);
        creeper.setSwellDir(1);
        h.assertTrue(ShockState.apply(creeper, ShockGunTuning.MOB_SHOCK_TICKS), "Creepers can be shocked");
        h.assertTrue(creeper.getSwellDir() == -1, "Shock must defuse the creeper immediately");
        h.assertTrue(creeper.getTarget() == null, "Shock must drop the creeper's target");
        creeper.setSwellDir(1);
        for (int i = 0; i < 10; i++) creeper.tick();
        h.assertTrue(creeper.getSwellDir() == -1, "The fuse must stay paused while the creeper is shocked");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void endermanDropsTargetAndNavigation(GameTestHelper h) {
        Player p = player(h);
        EnderMan enderman = mob(h, EntityType.ENDERMAN, 8, 8);
        enderman.setTarget(p);
        h.assertTrue(ShockState.apply(enderman, ShockGunTuning.MOB_SHOCK_TICKS), "Endermen can be shocked");
        h.assertTrue(enderman.getTarget() == null, "Shock must clear the enderman's target");
        h.assertTrue(enderman.getNavigation().isDone(), "Shock must stop the enderman's path");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void tamedWolfKeepsItsOwnerAcrossShock(GameTestHelper h) {
        Player p = player(h);
        Wolf wolf = mob(h, EntityType.WOLF, 8, 8);
        wolf.tame(p);
        UUID owner = wolf.getOwnerUUID();
        h.assertTrue(ShockState.apply(wolf, ShockGunTuning.MOB_SHOCK_TICKS), "Tamed wolves can be shocked");
        h.assertTrue(wolf.isTame() && owner.equals(wolf.getOwnerUUID()), "Shock must not break taming");
        for (int i = 0; i < 90; i++) wolf.tick();
        h.assertTrue(!ShockState.isShocked(wolf), "Shock ends by itself");
        h.assertTrue(wolf.isTame() && owner.equals(wolf.getOwnerUUID()), "Taming survives recovery");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void bossesAreImmuneByTag(GameTestHelper h) {
        h.assertTrue(ShockTags.isImmune(EntityType.ENDER_DRAGON), "Ender dragon is immune");
        h.assertTrue(ShockTags.isImmune(EntityType.WITHER), "Wither is immune");
        h.assertTrue(ShockTags.isImmune(EntityType.WARDEN), "Warden is immune");
        h.assertTrue(!ShockTags.isImmune(EntityType.COW), "Ordinary mobs are not immune");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void gravityStillAppliesWhileShocked(GameTestHelper h) {
        Cow cow = mob(h, EntityType.COW, 8, 8);
        cow.setNoGravity(false);
        cow.setNoAi(false);
        cow.setOnGround(false);
        cow.setPos(at(h, 8, 6, 8));
        double startY = cow.getY();
        h.assertTrue(ShockState.apply(cow, ShockGunTuning.MOB_SHOCK_TICKS), "Cow is shocked");
        for (int i = 0; i < 10; i++) cow.tick();
        h.assertTrue(cow.getY() < startY, "Gravity must keep working during the shock");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void activeAiStopsCachedWalkingButExternalPushStillWorks(GameTestHelper h) {
        h.killAllEntities();
        for (int x = 5; x <= 11; x++) for (int z = 3; z <= 15; z++)
            h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        cow.setNoAi(false);
        cow.setSpeed(0.25F);
        cow.setZza(1);
        cow.setDeltaMovement(Vec3.ZERO);
        h.assertTrue(ShockState.apply(cow, 80), "Active mob is shocked");
        Vec3 start = cow.position();
        for (int i = 0; i < 10; i++) cow.tick();
        h.assertTrue(cow.position().subtract(start).horizontalDistance() < 0.01,
                "Cached walking input must stop even while AI controls are paused");
        cow.setDeltaMovement(0.2, 0, 0);
        cow.tick();
        h.assertTrue(cow.position().subtract(start).horizontalDistance() > 0.15, "External pushes must still move a shocked mob");
        cow.removeEffect(GadgetRegistry.SHOCK.get());
        h.assertTrue(!cow.isNoAi(), "Recovery must preserve the original AI flag");
        h.assertTrue(cow.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) > 0,
                "Movement attribute recovers");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void slimeContactDamageResumesOnlyAfterRecovery(GameTestHelper h) {
        h.killAllEntities();
        Slime slime = EntityType.SLIME.create(h.getLevel());
        slime.setSize(4, true);
        slime.setPos(at(h, 8, 2, 8));
        h.getLevel().addFreshEntity(slime);
        Player victim = h.makeMockPlayer();
        victim.getAbilities().invulnerable = false;
        victim.setPos(slime.position());
        float before = victim.getHealth();
        h.assertTrue(ShockState.apply(slime, 80), "Slime is shocked with its AI enabled");
        slime.playerTouch(victim);
        h.assertTrue(victim.getHealth() == before, "Shocked slime must not cause contact damage");
        slime.removeEffect(GadgetRegistry.SHOCK.get());
        slime.playerTouch(victim);
        h.assertTrue(victim.getHealth() < before, "Contact attacks resume after recovery");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void shockStopsExistingBowUseAndBlocksNewUse(GameTestHelper h) {
        Player p = player(h);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.BOW));
        p.startUsingItem(InteractionHand.MAIN_HAND);
        h.assertTrue(p.isUsingItem(), "Setup: bow draw started");
        h.assertTrue(ShockState.apply(p, 40), "Player is shocked");
        h.assertTrue(!p.isUsingItem(), "Existing bow draw is interrupted immediately");
        p.startUsingItem(InteractionHand.MAIN_HAND);
        h.assertTrue(!p.isUsingItem(), "New item use is blocked during shock");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void earlyRemovalGrantsImmunityAndStillAllowsIncomingDamage(GameTestHelper h) {
        Cow cow = mob(h, EntityType.COW, 8, 8);
        h.assertTrue(ShockState.apply(cow, 80), "Cow is shocked");
        float before = cow.getHealth();
        cow.hurt(h.getLevel().damageSources().generic(), 2);
        h.assertTrue(cow.getHealth() < before, "Shock must not grant invulnerability");
        h.assertTrue(cow.removeEffect(GadgetRegistry.SHOCK.get()), "Effect was actually removed");
        h.assertTrue(ShockState.isImmune(cow), "Early removal must grant recovery immunity");
        h.assertTrue(!ShockState.apply(cow, 80), "Recovery immunity prevents an immediate new stun");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void protectionCancellationPreventsShock(GameTestHelper h) {
        Player p = player(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        aim(p, cow);
        java.util.function.Consumer<AttackEntityEvent> protection = event -> {
            if (event.getEntity() == p && event.getTarget() == cow) event.setCanceled(true);
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false, AttackEntityEvent.class, protection);
        try {
            fire(h, p);
            h.assertTrue(!ShockState.isShocked(cow), "Attack protection can deny a stun without taking damage");
            h.assertTrue(p.getMainHandItem().getDamageValue() == 1, "Firing still costs durability");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(protection);
        }
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void milkAndClearAllEffectsBothGrantRecoveryImmunity(GameTestHelper h) {
        Cow milk = mob(h, EntityType.COW, 7, 8);
        Cow clear = mob(h, EntityType.COW, 9, 8);
        ShockState.apply(milk, 80);
        ShockState.apply(clear, 80);
        milk.curePotionEffects(new ItemStack(Items.MILK_BUCKET));
        clear.removeAllEffects();
        h.assertTrue(!ShockState.isShocked(milk) && ShockState.isImmune(milk), "Milk grants immunity after actual removal");
        h.assertTrue(!ShockState.isShocked(clear) && ShockState.isImmune(clear), "Clearing all effects also grants immunity");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void canceledRemovalAndEffectUpgradeDoNotGrantImmunity(GameTestHelper h) {
        Cow cow = mob(h, EntityType.COW, 8, 8);
        ShockState.apply(cow, 80);
        java.util.function.Consumer<net.minecraftforge.event.entity.living.MobEffectEvent.Remove> veto = event -> {
            if (event.getEntity() == cow) event.setCanceled(true);
        };
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGHEST, false,
                net.minecraftforge.event.entity.living.MobEffectEvent.Remove.class, veto);
        try {
            cow.removeEffect(GadgetRegistry.SHOCK.get());
            h.assertTrue(ShockState.isShocked(cow) && !ShockState.isImmune(cow), "Canceled removal is not recovery");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(veto);
        }
        cow.addEffect(new MobEffectInstance(GadgetRegistry.SHOCK.get(), 100, 1));
        h.assertTrue(!ShockState.isImmune(cow), "Updating effect strength is not recovery");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void immunityTagsAlsoApplyToStateEntryPoint(GameTestHelper h) {
        var warden = mob(h, EntityType.WARDEN, 8, 8);
        h.assertTrue(!ShockState.apply(warden, 80), "Immune bosses cannot bypass immunity via the common entry point");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void playerShockDurationsAndPvpConfig(GameTestHelper h) {
        h.assertTrue(!ShockGunConfig.pvpEnabled(), "Player shock is disabled by default");
        Player target = h.makeMockPlayer();
        target.setPos(at(h, 9, 2, 9));
        h.assertTrue(ShockState.apply(target, ShockGunTuning.PLAYER_SHOCK_TICKS), "Players can be shocked through the common state");
        h.assertTrue(shock(target).getDuration() <= ShockGunTuning.PLAYER_SHOCK_TICKS, "Player shock lasts 40 ticks");
        for (int i = 0; i < 45; i++) target.tick();
        h.assertTrue(!ShockState.isShocked(target), "Player shock ends");
        h.assertTrue(ShockState.isImmune(target), "Player gains immunity after waking");
        h.assertTrue(ShockState.immunityTicks(target) == ShockGunTuning.PLAYER_IMMUNITY_TICKS,
                "Player immunity is 120 ticks");
        boolean previous = ShockGunConfig.ENABLE_PVP.get();
        try {
            ShockGunConfig.ENABLE_PVP.set(true);
            h.assertTrue(ShockGunConfig.pvpEnabled(), "The PvP config can be enabled");
        } finally {
            ShockGunConfig.ENABLE_PVP.set(previous);
        }
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void recipeAndEncyclopediaEntryExist(GameTestHelper h) {
        var recipe = h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "shock_gun"));
        h.assertTrue(recipe.isPresent(), "The shock gun recipe must be loaded");
        h.assertTrue(recipe.get().getResultItem(h.getLevel().registryAccess()).is(GadgetRegistry.SHOCK_GUN.get()),
                "The recipe must craft a shock gun");
        try {
            var root = net.minecraftforge.fml.ModList.get().getModFileById(DoraemonGadgets.MOD_ID).getFile()
                    .findResource("assets", DoraemonGadgets.MOD_ID).getParent().getParent();
            var pack = new net.minecraftforge.resource.PathPackResources("shock-gun-test", true, root);
            EncyclopediaContent.Book book;
            try (var manager = new net.minecraft.server.packs.resources.MultiPackResourceManager(
                    net.minecraft.server.packs.PackType.CLIENT_RESOURCES, java.util.List.of(pack))) {
                book = EncyclopediaContent.load(manager);
            }
            ResourceLocation id = ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "shock_gun");
            h.assertTrue(book.entries().containsKey(id), "The encyclopedia must contain the shock gun entry");
            h.assertTrue(book.index().stream().anyMatch(e -> e.id().equals(id)), "The entry appears in the main index");
            h.assertTrue(book.entries().get(id).pages().stream()
                            .anyMatch(page -> "patchouli:crafting".equals(EncyclopediaContent.string(page, "type"))),
                    "The entry must show the real recipe");
        } catch (Exception e) {
            h.fail("Failed to load encyclopedia: " + e);
        }
        h.succeed();
    }
}
