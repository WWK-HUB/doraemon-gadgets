package dev.xiaoye.doraemon.test;

import com.mojang.authlib.GameProfile;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.hirarimantle.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.alchemy.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.gametest.*;
import java.util.*;
import java.util.function.Consumer;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HirariMantleGameTests {
    private static ItemStack mantle() { return new ItemStack(GadgetRegistry.HIRARI_MANTLE.get()); }
    private static Vec3 at(GameTestHelper h, double x, double y, double z) {
        return Vec3.atLowerCornerOf(h.absolutePos(BlockPos.ZERO)).add(x,y,z);
    }
    private static Player player(GameTestHelper h) {
        Player player = h.makeMockPlayer();
        player.getAbilities().invulnerable = false; player.getAbilities().instabuild = false;
        player.setPos(at(h,8,2,4)); player.setYRot(0); player.setXRot(0);
        player.setItemInHand(InteractionHand.MAIN_HAND,mantle()); return player;
    }
    private static <T extends Mob> T mob(GameTestHelper h, EntityType<T> type, double z) {
        T mob = type.create(h.getLevel()); mob.setPos(at(h,8,2,z)); mob.setNoAi(true); mob.setNoGravity(true);
        mob.setOnGround(true); h.getLevel().addFreshEntity(mob); return mob;
    }
    private static void start(GameTestHelper h, Player p) {
        h.assertTrue(GadgetRegistry.HIRARI_MANTLE.get().use(h.getLevel(),p,InteractionHand.MAIN_HAND).getResult().consumesAction(),"Swing must start");
    }
    private static <T extends Projectile> T front(Player player, T shot, Entity owner) {
        shot.setOwner(owner); shot.setPos(player.getBoundingBox().getCenter().add(0,0,1)); shot.setDeltaMovement(0,0,-1); return shot;
    }
    private static Arrow arrow(GameTestHelper h, Player player, Entity owner) { return front(player,new Arrow(h.getLevel(),player),owner); }
    private static ProjectileImpactEvent impact(Projectile shot, Entity target) {
        var event = new ProjectileImpactEvent(shot,new EntityHitResult(target,target.getBoundingBox().getCenter()));
        MinecraftForge.EVENT_BUS.post(event); return event;
    }
    private static LivingAttackEvent attack(Player p, LivingEntity attacker) {
        var event = new LivingAttackEvent(p,p.damageSources().mobAttack(attacker),5);
        MinecraftForge.EVENT_BUS.post(event); return event;
    }
    @GameTest(template="door_arena",batch="mantle") public static void registrationCreativeRecipeAndNbt(GameTestHelper h) {
        ItemStack stack=mantle();
        h.assertTrue(stack.getMaxStackSize()==1 && stack.getMaxDamage()==384,"One item, 384 durability");
        stack.setDamageValue(29);stack.getOrCreateTag().putString("foreign:note","keep");
        ItemStack saved=ItemStack.of(stack.save(new CompoundTag()));
        h.assertTrue(saved.getDamageValue()==29 && saved.getTag().getString("foreign:note").equals("keep"),"Standard saved stack retains wear and foreign data");
        var recipe=(ShapedRecipe)h.getLevel().getRecipeManager().byKey(net.minecraft.resources.ResourceLocation.parse("doraemon_gadgets:hirari_mantle")).orElseThrow();
        Player p=player(h);var grid=new TransientCraftingContainer(new CraftingMenu(0,p.getInventory()),3,3);
        Item[] items={Items.RED_WOOL,Items.AMETHYST_SHARD,Items.BLUE_WOOL,Items.STRING,GadgetRegistry.FUTURE_TECHNOLOGY_CORE.get(),Items.STRING,Items.LEATHER,Items.SHIELD,Items.LEATHER};
        for(int i=0;i<9;i++)grid.setItem(i,new ItemStack(items[i]));
        h.assertTrue(recipe.getWidth()==3 && recipe.getHeight()==3 && recipe.matches(grid,h.getLevel()),"Exact fixed 3x3 pattern must load");
        ItemStack out=recipe.assemble(grid,h.getLevel().registryAccess());
        h.assertTrue(out.is(GadgetRegistry.HIRARI_MANTLE.get()) && out.getCount()==1 && out.getDamageValue()==0,"Recipe produces one fresh usable mantle");
        grid.setItem(0,new ItemStack(Items.GREEN_WOOL));h.assertTrue(!recipe.matches(grid,h.getLevel()),"Wrong color must reject recipe");
        var tab=GadgetRegistry.GADGET_TAB.get();
        tab.buildContents(new net.minecraft.world.item.CreativeModeTab.ItemDisplayParameters(net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS,true,h.getLevel().registryAccess()));
        h.assertTrue(tab.getDisplayItems().stream().anyMatch(s->s.is(GadgetRegistry.HIRARI_MANTLE.get())),"Mantle must appear in creative tab");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void emptySwingAndCooldownReplay(GameTestHelper h) {
        Player p=player(h);start(h,p);h.assertTrue(p.getMainHandItem().getDamageValue()==0 && !p.isUsingItem(),"Tap does not enter shield hold or wear on miss");
        p.setItemInHand(InteractionHand.OFF_HAND,mantle());
        p.getCooldowns().removeCooldown(GadgetRegistry.HIRARI_MANTLE.get());
        h.assertTrue(!MantleDefense.start(p,InteractionHand.OFF_HAND),"Both hands share independent server cooldown even after vanilla cooldown reset");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void exactlyTwoOfThreeSimultaneousProjectiles(GameTestHelper h) {
        Player p=player(h);start(h,p);var owner=mob(h,EntityType.SKELETON,10);
        var first=arrow(h,p,owner);var second=arrow(h,p,owner);var third=arrow(h,p,owner);
        h.assertTrue(impact(first,p).isCanceled() && impact(second,p).isCanceled(),"First two attacks must be reflected");
        h.assertTrue(!impact(third,p).isCanceled(),"Third attack in the same tick must pass");
        h.assertTrue(p.getMainHandItem().getDamageValue()==2,"Two accepted defenses cost exactly two");
        h.assertTrue(first.getOwner()==p && first.getDeltaMovement().z>0 && !first.isRemoved(),"Reuse original arrow, change owner and return direction");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void duplicateProjectileCostsOne(GameTestHelper h) {
        Player p=player(h);start(h,p);var arrow=arrow(h,p,mob(h,EntityType.SKELETON,10));
        for(int i=0;i<6;i++)h.assertTrue(impact(arrow,p).isCanceled(),"Duplicate impact must never damage the defender");
        h.assertTrue(p.getMainHandItem().getDamageValue()==1,"Same attack wears only once");
        h.assertTrue(impact(arrow(h,p,null),p).isCanceled(),"Duplicate did not spend second allowance");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void frontalMeleeCancelsBeforeHealthAndPushesSideways(GameTestHelper h) {
        Player p=player(h);start(h,p);var zombie=mob(h,EntityType.ZOMBIE,5.3);var velocity=zombie.getDeltaMovement();
        float hp=p.getHealth();p.hurt(p.damageSources().mobAttack(zombie),5);
        h.assertTrue(p.getHealth()==hp && p.getAbsorptionAmount()==0,"Actual damage path is canceled before health changes");
        h.assertTrue(Math.abs(zombie.getDeltaMovement().x-velocity.x)>.1 && Math.abs(zombie.getDeltaMovement().z-velocity.z)<.001,"Sideways, not frontal knockback");
        h.assertTrue(p.getMainHandItem().getDamageValue()==1,"Melee wears exactly one");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void mixedMeleeAndArrowShareTwoCharges(GameTestHelper h) {
        Player p=player(h);start(h,p);var zombie=mob(h,EntityType.ZOMBIE,6);var spider=mob(h,EntityType.SPIDER,7);
        var first=attack(p,zombie);
        h.assertTrue(first.isCanceled() && impact(arrow(h,p,zombie),p).isCanceled(),"Melee and projectile share budget");
        h.assertTrue(!attack(p,spider).isCanceled(),"Third distinct attack passes");
        first.setCanceled(false);MantleDefense.melee(first);
        h.assertTrue(first.isCanceled(),"Duplicate first melee remains blocked after budget is exhausted");
        h.assertTrue(p.getMainHandItem().getDamageValue()==2,"Duplicate melee must not charge a third time");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void distinctMeleeEventsFromOneAttackerShareTheSameTickBudget(GameTestHelper h) {
        Player p=player(h);start(h,p);var zombie=mob(h,EntityType.ZOMBIE,6);
        h.assertTrue(attack(p,zombie).isCanceled() && attack(p,zombie).isCanceled(),"Two distinct same-tick melee attacks consume two charges");
        h.assertTrue(!attack(p,zombie).isCanceled() && p.getMainHandItem().getDamageValue()==2,"Third distinct melee passes even from the same attacker");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void rearSideOutgoingAndUnknownSourcesAreConservative(GameTestHelper h) {
        Player p=player(h);start(h,p);var zombie=mob(h,EntityType.ZOMBIE,2);
        h.assertTrue(!attack(p,zombie).isCanceled(),"Rear melee passes");
        var a=arrow(h,p,zombie);a.setPos(p.getBoundingBox().getCenter().add(0,0,-1));a.setDeltaMovement(0,0,1);
        h.assertTrue(!impact(a,p).isCanceled(),"Rear incoming arrow passes");
        a=arrow(h,p,zombie);a.setDeltaMovement(0,0,1);h.assertTrue(!impact(a,p).isCanceled(),"Arrow moving away is not incoming");
        a=arrow(h,p,zombie);a.setDeltaMovement(Vec3.ZERO);h.assertTrue(!impact(a,p).isCanceled(),"Zero velocity is not reliable incoming attack");
        a=arrow(h,p,zombie);a.setPos(p.getBoundingBox().getCenter().add(1,0,0));a.setDeltaMovement(-1,0,0);
        h.assertTrue(!impact(a,p).isCanceled(),"Side arrow outside 120 degree cone passes");
        h.assertTrue(p.getMainHandItem().getDamageValue()==0,"Rejected directions have no cost");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void carriedOnlySwitchingAndStackReplacementEndDefense(GameTestHelper h) {
        Player p=player(h);var attacker=mob(h,EntityType.ZOMBIE,6);
        h.assertTrue(!attack(p,attacker).isCanceled(),"Inventory possession alone grants no parry");
        start(h,p);ItemStack old=p.getMainHandItem();p.setItemInHand(InteractionHand.MAIN_HAND,mantle());
        h.assertTrue(!attack(p,attacker).isCanceled(),"Even identical replacement stack ends original instance");
        p.setItemInHand(InteractionHand.MAIN_HAND,old);
        h.assertTrue(!attack(p,attacker).isCanceled(),"Switching back cannot revive old defense");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void offhandWorksAndHotbarSwitchEndsMainHand(GameTestHelper h) {
        Player p=player(h);p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);p.setItemInHand(InteractionHand.OFF_HAND,mantle());
        h.assertTrue(MantleDefense.start(p,InteractionHand.OFF_HAND),"Offhand may start");
        h.assertTrue(attack(p,mob(h,EntityType.ZOMBIE,6)).isCanceled() && p.getOffhandItem().getDamageValue()==1,"Offhand charges its own stack");
        Player q=player(h);start(h,q);q.getInventory().selected=1;MantleDefense.equipmentChanged(q);q.getInventory().selected=0;
        h.assertTrue(!attack(q,mob(h,EntityType.ZOMBIE,7)).isCanceled(),"Rapid switch away/back ends window");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void windowEndsAtEightAndCooldownEndsAtTwenty(GameTestHelper h) {
        Player p=player(h);start(h,p);var owner=mob(h,EntityType.ZOMBIE,7);
        h.runAfterDelay(7,()->h.assertTrue(impact(arrow(h,p,owner),p).isCanceled(),"Tick seven still protected"));
        h.runAfterDelay(8,()->h.assertTrue(!impact(arrow(h,p,owner),p).isCanceled(),"Tick eight immediately expires"));
        h.runAfterDelay(19,()->{p.getCooldowns().removeCooldown(GadgetRegistry.HIRARI_MANTLE.get());h.assertTrue(!MantleDefense.start(p,InteractionHand.MAIN_HAND),"Tick nineteen still cooling down");});
        h.runAfterDelay(20,()->{p.getCooldowns().removeCooldown(GadgetRegistry.HIRARI_MANTLE.get());h.assertTrue(MantleDefense.start(p,InteractionHand.MAIN_HAND),"Ready at twenty from swing start");h.succeed();});
    }
    @GameTest(template="door_arena",batch="mantle") public static void lastDurabilityBreaksAndCannotProtectAgain(GameTestHelper h) {
        Player p=player(h);p.getMainHandItem().setDamageValue(383);start(h,p);var z=mob(h,EntityType.ZOMBIE,6);
        h.assertTrue(attack(p,z).isCanceled() && p.getMainHandItem().isEmpty(),"Last successful defense breaks cloth");
        h.assertTrue(!attack(p,mob(h,EntityType.ZOMBIE,7)).isCanceled(),"Broken mantle has no remaining defense");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void suitDoesNotDiscountFixedDefenseCost(GameTestHelper h) {
        Player p=player(h);p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(GadgetRegistry.DORAEMON_HOOD.get()));
        p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(GadgetRegistry.DORAEMON_CHESTPLATE.get()));p.setItemSlot(EquipmentSlot.LEGS,new ItemStack(GadgetRegistry.DORAEMON_LEGGINGS.get()));p.setItemSlot(EquipmentSlot.FEET,new ItemStack(GadgetRegistry.DORAEMON_BOOTS.get()));
        start(h,p);attack(p,mob(h,EntityType.ZOMBIE,6));attack(p,mob(h,EntityType.SPIDER,7));
        h.assertTrue(p.getMainHandItem().getDamageValue()==2,"Fixed one per defense even with full suit");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void unsupportedEnvironmentalDamagePasses(GameTestHelper h) {
        Player p=player(h);start(h,p);var d=p.damageSources();
        for(DamageSource source:new DamageSource[]{d.fall(),d.fellOutOfWorld(),d.starve(),d.lava(),d.onFire(),d.magic(),d.explosion(null,null)}){
            var event=new LivingAttackEvent(p,source,3);MinecraftForge.EVENT_BUS.post(event);
            h.assertTrue(!event.isCanceled(),"Environmental damage must pass: "+source.getMsgId());
        }
        h.assertTrue(p.getMainHandItem().getDamageValue()==0,"No cost on unsupported damage");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void spectralArrowPreservesDataAndHitsOriginalShooter(GameTestHelper h) {
        Player p=player(h);start(h,p);var skeleton=mob(h,EntityType.SKELETON,9);
        var arrow=front(p,new SpectralArrow(h.getLevel(),p),skeleton);arrow.setBaseDamage(3);arrow.getPersistentData().putString("foreign:key","keep");h.getLevel().addFreshEntity(arrow);
        h.assertTrue(impact(arrow,p).isCanceled(),"Spectral arrow reflected");
        h.assertTrue(arrow.getBaseDamage()==3 && arrow.getPersistentData().getString("foreign:key").equals("keep"),"Arrow payload preserved");
        for(int i=0;i<6 && !arrow.isRemoved();i++)arrow.tick();
        h.assertTrue(skeleton.getHealth()<skeleton.getMaxHealth(),"Reflected arrow must fly and collide normally with shooter: hp="+skeleton.getHealth()+" arrow="+arrow.position()+" target="+skeleton.position()+" removed="+arrow.isRemoved()+" motion="+arrow.getDeltaMovement());h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void fastArrowCannotSkipNearbyShooterDuringReflectionTick(GameTestHelper h) {
        Player p=player(h);p.setNoGravity(true);h.getLevel().addFreshEntity(p);
        try {
            var shooter=mob(h,EntityType.SKELETON,7);var shot=arrow(h,p,shooter);shot.setDeltaMovement(0,0,-3);h.getLevel().addFreshEntity(shot);start(h,p);
            shot.tick();h.assertTrue(shot.getOwner()==p && p.getMainHandItem().getDamageValue()==1,"Actual collision must reflect once");
            shot.tick();h.assertTrue(shooter.getHealth()<shooter.getMaxHealth(),"Reflected high-speed arrow must sweep the new path instead of skipping a nearby shooter: "+shot.position());
        } finally {p.discard();}h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void fastFireballUsesFreshCollisionAfterReflection(GameTestHelper h) {
        Player p=player(h);p.setNoGravity(true);h.getLevel().addFreshEntity(p);
        try {
            var shooter=mob(h,EntityType.SKELETON,7);var shot=front(p,new SmallFireball(h.getLevel(),shooter,0,0,-1),shooter);
            shot.setDeltaMovement(0,0,-3);h.getLevel().addFreshEntity(shot);start(h,p);shot.tick();
            h.assertTrue(shot.getOwner()==p && p.getHealth()==20 && !p.isOnFire(),"Incoming fireball stops before direct damage and fire");
            shot.tick();h.assertTrue(shooter.getHealth()<shooter.getMaxHealth(),"Returned fast fireball must collide normally with nearby shooter");
        } finally {p.discard();}h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void fastPotionUsesFreshCollisionAfterReflection(GameTestHelper h) {
        Player p=player(h);p.setNoGravity(true);h.getLevel().addFreshEntity(p);
        try {
            var shooter=mob(h,EntityType.COW,7);var shot=front(p,new ThrownPotion(h.getLevel(),shooter),shooter);
            shot.setItem(PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION),Potions.HARMING));shot.setDeltaMovement(0,0,-3);h.getLevel().addFreshEntity(shot);start(h,p);shot.tick();
            h.assertTrue(!shot.isRemoved() && p.getHealth()==20,"Incoming potion reflects before splashing");
            shot.tick();h.assertTrue(shot.isRemoved() && shooter.getHealth()<shooter.getMaxHealth(),"Returned potion splashes normally against nearby shooter");
        } finally {p.discard();}h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void fireballsReflectWithoutPrematureExplosionOrFire(GameTestHelper h) {
        Player p=player(h);start(h,p);var owner=mob(h,EntityType.BLAZE,10);
        var large=front(p,new LargeFireball(h.getLevel(),owner,0,0,-1,1),owner);
        var small=front(p,new SmallFireball(h.getLevel(),owner,0,0,-1),owner);
        float health=p.getHealth();h.assertTrue(impact(large,p).isCanceled() && impact(small,p).isCanceled(),"Both vanilla fireballs reflect");
        h.assertTrue(!large.isRemoved() && !small.isRemoved() && large.getDeltaMovement().z>0 && large.zPower>0 && small.zPower>0,"Velocity and acceleration both reverse without exploding");
        h.assertTrue(p.getHealth()==health && !p.isOnFire() && p.getMainHandItem().getDamageValue()==2,"No blocked fire damage or repeated wear");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void potionKeepsContentsAndOtherEntitiesEffects(GameTestHelper h) {
        Player p=player(h);start(h,p);var owner=mob(h,EntityType.WITCH,10);var bystander=mob(h,EntityType.COW,7);
        bystander.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED,200));
        var potion=front(p,new ThrownPotion(h.getLevel(),owner),owner);potion.setItem(PotionUtils.setPotion(new ItemStack(Items.SPLASH_POTION),Potions.HARMING));
        var before=potion.getItem().save(new CompoundTag());h.assertTrue(impact(potion,p).isCanceled(),"Potion bottle safely reflected before splash");
        h.assertTrue(before.equals(potion.getItem().save(new CompoundTag())) && !potion.isRemoved(),"Potion payload preserved");
        h.assertTrue(bystander.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED),"No clearing anyone's legitimate effects");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void tridentKeepsEquipmentAndReturnsToOriginalOwner(GameTestHelper h) {
        Player p=player(h);start(h,p);var owner=mob(h,EntityType.DROWNED,9);
        var item=new ItemStack(Items.TRIDENT);item.setDamageValue(17);item.enchant(Enchantments.LOYALTY,3);item.getOrCreateTag().putString("foreign:key","keep");
        var trident=front(p,new ThrownTrident(h.getLevel(),owner,item),owner);trident.pickup=AbstractArrow.Pickup.CREATIVE_ONLY;
        CompoundTag before=new CompoundTag();trident.saveWithoutId(before);h.getLevel().addFreshEntity(trident);
        h.assertTrue(impact(trident,p).isCanceled() && trident.getOwner()==p,"Damage initially credited to reflector");
        CompoundTag after=new CompoundTag();trident.saveWithoutId(after);
        h.assertTrue(before.getCompound("Trident").equals(after.getCompound("Trident")) && trident.pickup==AbstractArrow.Pickup.CREATIVE_ONLY,"Full equipment NBT, Loyalty and pickup policy unchanged");
        for(int i=0;i<6;i++)trident.tick();
        h.assertTrue(owner.getHealth()<owner.getMaxHealth(),"Trident flies back and hits original shooter");
        h.assertTrue(trident.getOwner()==owner,"Loyalty returns to original equipment owner");
        h.assertTrue(h.getLevel().getEntitiesOfClass(ThrownTrident.class,new AABB(p.position(),owner.position()).inflate(3)).stream().filter(t->t.getUUID().equals(trident.getUUID())).count()==1,"Exactly one original entity");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void missingShooterAndExtremeSpeedStaySafe(GameTestHelper h) {
        Player p=player(h);start(h,p);var arrow=arrow(h,p,null);arrow.setDeltaMovement(0,0,-1000);
        h.assertTrue(impact(arrow,p).isCanceled() && arrow.getDeltaMovement().length()<=4 && arrow.getDeltaMovement().z>0,"Ownerless shot safely returns at bounded speed");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void missingTridentOwnerRetainsReturnUuidWithoutStealingEquipment(GameTestHelper h) {
        Player p=player(h);start(h,p);var owner=mob(h,EntityType.DROWNED,9);
        var id=owner.getUUID();var trident=front(p,new ThrownTrident(h.getLevel(),owner,new ItemStack(Items.TRIDENT)),owner);
        h.assertTrue(impact(trident,p).isCanceled(),"Trident reflects before owner disappears");owner.discard();
        MantleReflection.restoreTridentOwner(trident);
        CompoundTag saved=new CompoundTag();trident.saveWithoutId(saved);
        h.assertTrue(trident.getOwner()==null && saved.hasUUID("Owner") && saved.getUUID("Owner").equals(id),"Unloaded owner UUID survives, reflector cannot inherit equipment return ownership");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void thirdPartySubclassUsesGenericArrowPath(GameTestHelper h) {
        Player p=player(h);start(h,p);var arrow=front(p,new Arrow(h.getLevel(),p){},mob(h,EntityType.SKELETON,9));
        h.assertTrue(impact(arrow,p).isCanceled() && arrow.getOwner()==p,"Generic subclass path, without hardcoded entity IDs");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void unsafeHomingProjectileIsNotClaimedAsSupported(GameTestHelper h) {
        Player p=player(h);start(h,p);var bullet=front(p,new ShulkerBullet(EntityType.SHULKER_BULLET,h.getLevel()),mob(h,EntityType.SHULKER,9));
        h.assertTrue(!impact(bullet,p).isCanceled() && p.getMainHandItem().getDamageValue()==0,"Unknown homing/teleport projectiles require explicit adapter");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void protectionVetoPrecedesWearAndReflection(GameTestHelper h) {
        Player p=player(h);start(h,p);var arrow=arrow(h,p,mob(h,EntityType.SKELETON,9));
        Consumer<ReflectCompatEvent> veto=e->{if(e.getDefender()==p)e.setCanceled(true);};
        MinecraftForge.EVENT_BUS.addListener(EventPriority.HIGH,false,ReflectCompatEvent.class,veto);
        try{h.assertTrue(!impact(arrow,p).isCanceled() && arrow.getOwner()!=p && p.getMainHandItem().getDamageValue()==0,"Compatibility veto leaves projectile and durability alone");}
        finally{MinecraftForge.EVENT_BUS.unregister(veto);}h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void knockbackResistanceAndPassengersAreRespected(GameTestHelper h) {
        Player p=player(h);start(h,p);var zombie=mob(h,EntityType.ZOMBIE,6);
        zombie.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        h.assertTrue(attack(p,zombie).isCanceled() && zombie.getDeltaMovement().horizontalDistanceSqr()==0,"Immune target is blocked without forcing movement");
        var cow=mob(h,EntityType.COW,7);var rider=mob(h,EntityType.ZOMBIE,7);rider.startRiding(cow,true);
        h.assertTrue(attack(p,rider).isCanceled() && rider.getVehicle()==cow && cow.getPassengers().contains(rider),"Passenger relationship remains intact");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void logoutDimensionDeathAndLoginDoNotRestoreWindow(GameTestHelper h) {
        Player p=player(h);start(h,p);MantleDefense.logout(new PlayerEvent.PlayerLoggedOutEvent(p));
        h.assertTrue(!attack(p,mob(h,EntityType.ZOMBIE,6)).isCanceled(),"Logout clears defense");
        h.assertTrue(!MantleDefense.start(p,InteractionHand.MAIN_HAND),"Logout does not reset cooldown");
        Player q=player(h);start(h,q);MantleDefense.dimension(new PlayerEvent.PlayerChangedDimensionEvent(q,net.minecraft.world.level.Level.OVERWORLD,net.minecraft.world.level.Level.NETHER));
        h.assertTrue(!attack(q,mob(h,EntityType.ZOMBIE,7)).isCanceled(),"Dimension event clears window");
        Player dead=player(h);start(h,dead);dead.setHealth(0);
        h.assertTrue(!impact(arrow(h,dead,null),dead).isCanceled(),"Dead player cannot defend");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void twoPlayersCanReflectOnLaterTicksButNotLoopSameTick(GameTestHelper h) {
        Player a=player(h),b=player(h);b.setPos(a.position().add(0,0,3));b.setYRot(180);start(h,a);start(h,b);
        var arrow=arrow(h,a,b);boolean pvp=h.getLevel().getServer().isPvpAllowed();h.getLevel().getServer().setPvpAllowed(true);
        try { h.assertTrue(impact(arrow,a).isCanceled(),"First player reflects"); }
        finally { h.getLevel().getServer().setPvpAllowed(pvp); }
        front(b,arrow,a);arrow.setPos(b.getBoundingBox().getCenter().add(0,0,-1));arrow.setDeltaMovement(0,0,1);
        h.getLevel().getServer().setPvpAllowed(true);
        try { h.assertTrue(!impact(arrow,b).isCanceled(),"Same tick cannot loop reflection back and forth"); }
        finally { h.getLevel().getServer().setPvpAllowed(pvp); }
        h.runAfterDelay(1,()->{
            h.getLevel().getServer().setPvpAllowed(true);
            try { h.assertTrue(impact(arrow,b).isCanceled() && arrow.getOwner()==b,"Other player may reflect on following tick"); }
            finally { h.getLevel().getServer().setPvpAllowed(pvp); }
            h.assertTrue(a.getMainHandItem().getDamageValue()==1 && b.getMainHandItem().getDamageValue()==1,"Each participant charged once");h.succeed();
        });
    }
    @GameTest(template="door_arena",batch="mantle") public static void pvpDisabledNeverGrantsReflectedAttackOwnership(GameTestHelper h) {
        Player p=player(h),attacker=player(h);attacker.setPos(p.position().add(0,0,3));start(h,p);
        boolean pvp=h.getLevel().getServer().isPvpAllowed();h.getLevel().getServer().setPvpAllowed(false);
        try {
            var arrow=arrow(h,p,attacker);
            h.assertTrue(!impact(arrow,p).isCanceled() && arrow.getOwner()==attacker,"PvP disabled: no ownership conversion or defense cost");
            h.assertTrue(p.getMainHandItem().getDamageValue()==0,"Denied PvP has zero cost");
        } finally { h.getLevel().getServer().setPvpAllowed(pvp); }h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void disconnectedReflectorCannotCreateAnonymousPvpDamage(GameTestHelper h) {
        Player p=player(h),target=player(h);start(h,p);var shot=arrow(h,p,mob(h,EntityType.SKELETON,9));
        h.assertTrue(impact(shot,p).isCanceled(),"Initial mob arrow reflects");p.discard();
        h.assertTrue(impact(shot,target).isCanceled(),"Missing reflector cannot bypass player combat protections");h.succeed();
    }
    @GameTest(template="door_arena",batch="mantle") public static void installedGuardVillagerMeleeUsesRealModAttackPath(GameTestHelper h) {
        if (!net.minecraftforge.fml.ModList.get().isLoaded("guardvillagers")) { h.succeed(); return; }
        var type=net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getValue(net.minecraft.resources.ResourceLocation.parse("guardvillagers:guard"));
        h.assertTrue(type!=null,"Installed Guard Villagers must expose guard entity");
        var guard=(Mob)type.create(h.getLevel());Player p=player(h);guard.setPos(p.position().add(0,0,1.5));
        guard.setItemSlot(EquipmentSlot.MAINHAND,new ItemStack(Items.IRON_SWORD));guard.setOnGround(true);h.getLevel().addFreshEntity(guard);
        float before=p.getHealth();start(h,p);guard.doHurtTarget(p);
        h.assertTrue(p.getHealth()==before && p.getMainHandItem().getDamageValue()==1,"Real guard melee must be blocked once");
        h.assertTrue(Math.abs(guard.getDeltaMovement().x)>.01,"Real third-party mob receives sideways knockback");h.succeed();
    }
    private HirariMantleGameTests() {}
}
