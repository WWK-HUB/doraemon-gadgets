package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.adaptationlight.AdaptationService;
import dev.xiaoye.doraemon.adaptationlight.AdaptationTuning;
import dev.xiaoye.doraemon.adaptationlight.EnvironmentalAdaptation;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.SmallFireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingBreatheEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** 适应灯的服务端验收：照射规则、持续时间与刷新、环境伤害范围、呼吸、冻结、存档。 */
@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AdaptationGameTests {
    private static Vec3 at(GameTestHelper h, double x, double y, double z) {
        return Vec3.atLowerCornerOf(h.absolutePos(BlockPos.ZERO)).add(x, y, z);
    }

    private static Player player(GameTestHelper h) {
        h.killAllEntities();
        Player p = h.makeMockPlayer();
        p.setPos(at(h, 8, 2, 3));
        p.setYRot(0);
        p.setXRot(0);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(GadgetRegistry.ADAPTATION_LIGHT.get()));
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

    /** 再次使用前清掉冷却：GameTest 里假玩家不会自己走冷却。 */
    private static void fire(Player p) {
        p.getCooldowns().removeCooldown(GadgetRegistry.ADAPTATION_LIGHT.get());
        AdaptationService.fire(p);
    }

    @GameTest(template = "empty")
    public static void buffIsRegisteredAsABeneficialEffect(GameTestHelper h) {
        ResourceLocation id = net.minecraftforge.registries.ForgeRegistries.MOB_EFFECTS.getKey(EnvironmentalAdaptation.effect());
        h.assertTrue(ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "environmental_adaptation").equals(id),
                "Buff registry id is doraemon_gadgets:environmental_adaptation, got " + id);
        h.assertTrue(EnvironmentalAdaptation.effect().getCategory() == MobEffectCategory.BENEFICIAL,
                "Environmental adaptation is a beneficial effect");
        h.assertTrue(EnvironmentalAdaptation.effect().isBeneficial(), "Beneficial effects show the good particle colour");
        h.assertTrue(EnvironmentalAdaptation.effect().getDisplayName().getString().length() > 0, "The buff has a display name");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void shiftHitAdaptsTheUserForTenMinutes(GameTestHelper h) {
        Player p = player(h);
        p.setShiftKeyDown(true);
        fire(p);
        MobEffectInstance effect = EnvironmentalAdaptation.instance(p);
        h.assertTrue(effect != null, "Shift + right-click gives the user the buff");
        h.assertTrue(effect.getDuration() == AdaptationTuning.DURATION_TICKS,
                "Full duration: expected " + AdaptationTuning.DURATION_TICKS + " got " + effect.getDuration());
        h.assertTrue(effect.getAmplifier() == 0, "One single level, never stacked");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void secondHitRefreshesInsteadOfStacking(GameTestHelper h) {
        Player p = player(h);
        p.setShiftKeyDown(true);
        // 先放一个快到期的适应状态，再照一次：应该恢复成完整 10 分钟，而不是叠成两条。
        p.addEffect(new MobEffectInstance(EnvironmentalAdaptation.effect(),
                AdaptationTuning.ENDING_WARNING_TICKS, 0, false, true, true));
        fire(p);
        MobEffectInstance effect = EnvironmentalAdaptation.instance(p);
        h.assertTrue(effect.getDuration() == AdaptationTuning.DURATION_TICKS,
                "A second hit restores the full duration, got " + effect.getDuration());
        h.assertTrue(p.getActiveEffects().size() == 1, "Only one instance exists, no stacking");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void theClockRunsDownOnALivingTarget(GameTestHelper h) {
        Cow cow = mob(h, EntityType.COW, 8, 8);
        EnvironmentalAdaptation.apply(cow);
        h.runAfterDelay(40L, () -> {
            int remaining = EnvironmentalAdaptation.instance(cow).getDuration();
            h.assertTrue(remaining < AdaptationTuning.DURATION_TICKS && remaining > 0,
                    "The duration counts down on a live entity, got " + remaining);
            h.succeed();
        });
    }

    @GameTest(template = "door_arena")
    public static void crosshairHitAdaptsTheTargetOnly(GameTestHelper h) {
        Player p = player(h);
        Cow cow = mob(h, EntityType.COW, 8, 8);
        fire(p);
        h.assertTrue(EnvironmentalAdaptation.isAdapted(cow), "The cow in the crosshair is adapted");
        h.assertTrue(!EnvironmentalAdaptation.isAdapted(p), "The user is not adapted by a normal hit");
        h.assertTrue(EnvironmentalAdaptation.instance(cow).getDuration() == AdaptationTuning.DURATION_TICKS,
                "Animals get the same full duration");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void nothingHappensWithoutARealHit(GameTestHelper h) {
        Player p = player(h);
        Cow far = mob(h, EntityType.COW, 8, 28);
        fire(p);
        h.assertTrue(!EnvironmentalAdaptation.isAdapted(far), "A target beyond " + AdaptationTuning.RANGE + " blocks is not adapted");
        h.assertTrue(!EnvironmentalAdaptation.isAdapted(p), "A missed hit does not adapt the user either");
        h.runAfterDelay(2L, () -> {
            h.assertTrue(!EnvironmentalAdaptation.isAdapted(p), "No hidden state appears later");
            h.succeed();
        });
    }

    @GameTest(template = "door_arena")
    public static void environmentDamageIsCancelledWhileAdapted(GameTestHelper h) {
        Cow cow = mob(h, EntityType.COW, 8, 8);
        EnvironmentalAdaptation.apply(cow);
        var sources = h.getLevel().damageSources();
        h.assertTrue(!cow.hurt(sources.lava(), 4.0F), "Lava does not hurt");
        h.assertTrue(!cow.hurt(sources.inFire(), 1.0F), "Fire blocks do not hurt");
        h.assertTrue(!cow.hurt(sources.onFire(), 1.0F), "Burning does not hurt");
        h.assertTrue(!cow.hurt(sources.hotFloor(), 1.0F), "Magma blocks do not hurt");
        h.assertTrue(!cow.hurt(sources.drown(), 2.0F), "Drowning does not hurt");
        h.assertTrue(!cow.hurt(sources.freeze(), 1.0F), "Freezing does not hurt");
        h.assertTrue(cow.getHealth() == cow.getMaxHealth(), "The cow is untouched");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void combatDamageStillLandsWhileAdapted(GameTestHelper h) {
        Cow cow = mob(h, EntityType.COW, 8, 8);
        Player attacker = h.makeMockPlayer();
        EnvironmentalAdaptation.apply(cow);
        SmallFireball fireball = EntityType.SMALL_FIREBALL.create(h.getLevel());
        h.getLevel().addFreshEntity(fireball);
        var sources = h.getLevel().damageSources();
        h.assertTrue(hit(cow, sources.fireball(fireball, attacker), 5.0F),
                "A fireball is combat damage, not environment damage");
        // 每种伤害都从满血开始，避免前一次把牛打死之后 hurt 直接返回 false。
        cow.setHealth(cow.getMaxHealth());
        h.assertTrue(hit(cow, sources.playerAttack(attacker), 5.0F), "Melee attacks are unaffected");
        cow.setHealth(cow.getMaxHealth());
        h.assertTrue(hit(cow, sources.explosion(fireball, attacker), 3.0F), "Explosions are unaffected");
        h.assertTrue(cow.getHealth() < cow.getMaxHealth(), "The cow did take damage");
        h.succeed();
    }

    /** 连续受击时原版有 10 tick 无敌帧，这里手动清掉，保证每次验证的都是伤害本身。 */
    private static boolean hit(LivingEntity entity, DamageSource source, float amount) {
        entity.invulnerableTime = 0;
        return entity.hurt(source, amount);
    }

    @GameTest(template = "door_arena")
    public static void adaptedTargetsStopConsumingAir(GameTestHelper h) {
        Cow cow = mob(h, EntityType.COW, 8, 8);
        LivingBreatheEvent plain = new LivingBreatheEvent(cow, false, 1, 0, false);
        MinecraftForge.EVENT_BUS.post(plain);
        h.assertTrue(!plain.canBreathe(), "An underwater cow normally cannot breathe");
        EnvironmentalAdaptation.apply(cow);
        LivingBreatheEvent adapted = new LivingBreatheEvent(cow, false, 1, 0, false);
        MinecraftForge.EVENT_BUS.post(adapted);
        h.assertTrue(adapted.canBreathe(), "Adapted targets can breathe in water");
        h.assertTrue(adapted.canRefillAir(), "Adapted targets refill their air supply");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void adaptedTargetKeepsFullAirUnderwater(GameTestHelper h) {
        Cow adapted = mob(h, EntityType.COW, 8, 8);
        Cow control = mob(h, EntityType.COW, 8, 5);
        EnvironmentalAdaptation.apply(adapted);
        // 一块把两只牛都泡进去的水池。
        for (int x = 6; x <= 10; x++) {
            for (int z = 4; z <= 9; z++) {
                for (int y = 2; y <= 5; y++) h.setBlock(x, y, z, Blocks.WATER.defaultBlockState());
            }
        }
        h.runAfterDelay(40L, () -> {
            h.assertTrue(control.isEyeInFluid(FluidTags.WATER), "The control cow is underwater for the whole check");
            h.assertTrue(control.getAirSupply() < control.getMaxAirSupply(),
                    "Without adaptation the air bar drains, got " + control.getAirSupply());
            h.assertTrue(adapted.getAirSupply() == adapted.getMaxAirSupply(),
                    "Air stays full while adapted, got " + adapted.getAirSupply());
            h.assertTrue(adapted.getHealth() == adapted.getMaxHealth(), "No drowning damage");
            h.succeed();
        });
    }

    @GameTest(template = "door_arena")
    public static void frostRecoversFastWhileAdapted(GameTestHelper h) {
        Cow cow = mob(h, EntityType.COW, 8, 8);
        EnvironmentalAdaptation.apply(cow);
        cow.setTicksFrozen(cow.getTicksRequiredToFreeze());
        h.runAfterDelay(40L, () -> {
            h.assertTrue(cow.getTicksFrozen() == 0, "Frozen progress falls back to 0, got " + cow.getTicksFrozen());
            h.assertTrue(cow.getHealth() == cow.getMaxHealth(), "No freezing damage on the way");
            h.succeed();
        });
    }

    @GameTest(template = "door_arena")
    public static void adaptationFollowsTheBuffExactly(GameTestHelper h) {
        Cow cow = mob(h, EntityType.COW, 8, 8);
        EnvironmentalAdaptation.apply(cow);
        h.assertTrue(EnvironmentalAdaptation.isAdapted(cow), "Adapted while the buff is there");
        cow.removeEffect(EnvironmentalAdaptation.effect());
        h.assertTrue(!EnvironmentalAdaptation.isAdapted(cow), "The state ends together with the buff");
        h.assertTrue(cow.hurt(h.getLevel().damageSources().lava(), 4.0F), "Lava hurts again once the buff is gone");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void adaptationSurvivesSaveAndLoad(GameTestHelper h) {
        Cow cow = mob(h, EntityType.COW, 8, 8);
        EnvironmentalAdaptation.apply(cow);
        cow.setAirSupply(137);
        CompoundTag saved = cow.saveWithoutId(new CompoundTag());
        Cow loaded = EntityType.COW.create(h.getLevel());
        loaded.load(saved);
        h.assertTrue(EnvironmentalAdaptation.isAdapted(loaded), "A reloaded entity is still adapted");
        h.assertTrue(EnvironmentalAdaptation.instance(loaded).getDuration() == AdaptationTuning.DURATION_TICKS,
                "Remaining duration survives the round trip");
        h.assertTrue(!loaded.hurt(loaded.level().damageSources().lava(), 4.0F), "The reloaded entity is still protected");
        h.succeed();
    }
}
