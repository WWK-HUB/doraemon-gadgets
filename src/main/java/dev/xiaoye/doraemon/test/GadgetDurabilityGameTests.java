package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.equipment.GadgetDurability;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.scale.EntityScale;
import dev.xiaoye.doraemon.scale.ScaleService;
import dev.xiaoye.doraemon.adaptationlight.AdaptationService;
import dev.xiaoye.doraemon.stonehat.StoneHatState;
import dev.xiaoye.doraemon.takecopter.TakeCopterData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GadgetDurabilityGameTests {
    private static Player player(GameTestHelper h) {
        Player p = new Player(h.getLevel(), h.absolutePos(net.minecraft.core.BlockPos.ZERO), 0,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "durability-test")) {
            @Override public boolean isSpectator() { return false; }
            @Override public boolean isCreative() { return false; }
        };
        p.getAbilities().instabuild = false; p.getAbilities().invulnerable = false;
        p.setPos(net.minecraft.world.phys.Vec3.atLowerCornerOf(h.absolutePos(net.minecraft.core.BlockPos.ZERO)).add(4, 2, 4));
        return p;
    }
    private static void outfit(Player p) {
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(GadgetRegistry.DORAEMON_HOOD.get()));
        p.setItemSlot(EquipmentSlot.CHEST, new ItemStack(GadgetRegistry.DORAEMON_CHESTPLATE.get()));
        p.setItemSlot(EquipmentSlot.LEGS, new ItemStack(GadgetRegistry.DORAEMON_LEGGINGS.get()));
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(GadgetRegistry.DORAEMON_BOOTS.get()));
    }
    private static boolean use(ItemStack stack, Player p) { return GadgetDurability.use(stack, p, 1, broken -> {}); }

    @GameTest(template = "empty")
    public static void sevenGadgetsExposeVanillaDurabilityBarsAndIronHatProperties(GameTestHelper h) {
        Item[] items = {GadgetRegistry.TAKE_COPTER.get(), GadgetRegistry.STONE_HAT.get(), GadgetRegistry.AIR_CANNON.get(),
                GadgetRegistry.THROUGH_RING.get(), GadgetRegistry.ENLARGING_LIGHT.get(), GadgetRegistry.SHRINKING_LIGHT.get(), GadgetRegistry.ADAPTATION_LIGHT.get()};
        int[] limits = {1200, 165, 512, 256, 256, 256, 256};
        for (int i = 0; i < items.length; i++) {
            ItemStack stack = new ItemStack(items[i]);
            h.assertTrue(stack.getMaxDamage() == limits[i] && stack.isDamageableItem(), "Wrong durability: " + items[i]);
            stack.setDamageValue(1);
            h.assertTrue(items[i].isBarVisible(stack) && items[i].getBarWidth(stack) > 0, "Vanilla durability bar missing");
            ItemStack loaded = ItemStack.of(stack.save(new CompoundTag()));
            h.assertTrue(loaded.getDamageValue() == 1, "Durability must survive save/load");
        }
        h.assertTrue(GadgetRegistry.STONE_HAT.get().getDefaultAttributeModifiers(EquipmentSlot.HEAD)
                .equals(Items.IRON_HELMET.getDefaultAttributeModifiers(EquipmentSlot.HEAD)), "Stone Hat must match iron helmet armor");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void fullOutfitDiscountIsExactAndCannotResetOnSaveOrArmorChanges(GameTestHelper h) {
        Player p = player(h); outfit(p);
        ItemStack stack = new ItemStack(GadgetRegistry.AIR_CANNON.get());
        use(stack, p); h.assertTrue(stack.getDamageValue() == 0, "One discounted use is half a durability point");
        stack = ItemStack.of(stack.save(new CompoundTag()));
        use(stack, p); h.assertTrue(stack.getDamageValue() == 1, "Two discounted uses must cost exactly one point after reload");
        use(stack, p);
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
        use(stack, p); h.assertTrue(stack.getDamageValue() == 2 && !GadgetDurability.fullOutfit(p), "Missing piece must disable the discount");
        p.setItemSlot(EquipmentSlot.FEET, new ItemStack(GadgetRegistry.DORAEMON_BOOTS.get()));
        use(stack, p); h.assertTrue(stack.getDamageValue() == 3, "Removing armor cannot erase the saved half point");
        for (int i = 0; i < 20; i++) use(stack, p);
        h.assertTrue(stack.getDamageValue() == 13, "Discount cannot accumulate extra multipliers");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void discountIncludesExistingDumplingAndPaintButNeverConsumesCreativeItems(GameTestHelper h) {
        Player p = player(h); outfit(p);
        for (Item item : new Item[]{GadgetRegistry.MOMOTARO_DUMPLING.get(), GadgetRegistry.GRAVITY_PAINT.get()}) {
            ItemStack stack = new ItemStack(item); use(stack, p); use(stack, p);
            h.assertTrue(stack.getDamageValue() == 1, "Existing durable gadget missing the discount");
        }
        ItemStack cannon = new ItemStack(GadgetRegistry.AIR_CANNON.get());
        p.getAbilities().instabuild = true;
        CompoundTag before = cannon.save(new CompoundTag());
        for (int i = 0; i < 30; i++) use(cannon, p);
        h.assertTrue(before.equals(cannon.save(new CompoundTag())), "Creative use must not change durability or fractional costs");
        p.getAbilities().instabuild = false; cannon.getOrCreateTag().putBoolean("Unbreakable", true);
        before = cannon.save(new CompoundTag()); use(cannon, p);
        h.assertTrue(before.equals(cannon.save(new CompoundTag())), "Vanilla Unbreakable NBT must be respected");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void finalDiscountedUseBreaksExactlyOnce(GameTestHelper h) {
        Player p = player(h); outfit(p);
        ItemStack cannon = new ItemStack(GadgetRegistry.AIR_CANNON.get()); cannon.setDamageValue(511);
        h.assertTrue(!use(cannon, p) && !cannon.isEmpty(), "Half of the final point cannot break the gadget early");
        h.assertTrue(use(cannon, p) && cannon.isEmpty(), "The next half must break the gadget");
        h.assertTrue(!use(cannon, p), "An empty stack cannot break twice");
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void cannonChargesAcceptedShotsButNotCooldownOrWaterRejections(GameTestHelper h) {
        Player p = player(h); outfit(p); p.setXRot(-90);
        ItemStack cannon = new ItemStack(GadgetRegistry.AIR_CANNON.get()); p.setItemInHand(InteractionHand.MAIN_HAND, cannon);
        for (int i = 0; i < 2; i++) {
            p.getCooldowns().removeCooldown(cannon.getItem()); cannon.getItem().use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        }
        h.assertTrue(cannon.getDamageValue() == 1, "Two accepted shots with the outfit must cost one point");
        cannon.getItem().use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        h.assertTrue(cannon.getDamageValue() == 1, "A cooldown rejection cannot cost durability");
        p.getCooldowns().removeCooldown(cannon.getItem()); p.setSwimming(true);
        cannon.getItem().use(h.getLevel(), p, InteractionHand.MAIN_HAND);
        h.assertTrue(cannon.getDamageValue() == 1, "A water rejection cannot cost durability");
        for (var entity : h.getLevel().getAllEntities()) if (entity instanceof dev.xiaoye.doraemon.aircannon.AirProjectile shot
                && shot.getOwner() == p) shot.discard();
        h.succeed();
    }

    @GameTest(template = "door_arena")
    public static void lightsChargeOnlySuccessfulEffectsAndFinishTheFinalUse(GameTestHelper h) {
        Player p = player(h); var cow = EntityType.COW.create(h.getLevel()); cow.setPos(p.position().add(3, 0, 0));
        ItemStack grow = new ItemStack(GadgetRegistry.ENLARGING_LIGHT.get()); grow.setDamageValue(255);
        p.setItemInHand(InteractionHand.MAIN_HAND, grow); ScaleService.enlarge(p, cow);
        h.assertTrue(EntityScale.level(cow) == 2 && grow.isEmpty(), "Last enlarging use must apply before breaking");
        grow = new ItemStack(GadgetRegistry.ENLARGING_LIGHT.get()); p.setItemInHand(InteractionHand.MAIN_HAND, grow);
        p.getCooldowns().removeCooldown(grow.getItem()); EntityScale.setLevel(cow, EntityScale.MAX_LEVEL); ScaleService.enlarge(p, cow);
        h.assertTrue(grow.getDamageValue() == 0, "Maximum-size rejection must be free");
        ItemStack shrink = new ItemStack(GadgetRegistry.SHRINKING_LIGHT.get()); p.setItemInHand(InteractionHand.MAIN_HAND, shrink);
        EntityScale.setLevel(cow, EntityScale.MIN_SHRINK_LEVEL); ScaleService.shrink(p, cow);
        h.assertTrue(shrink.getDamageValue() == 0, "Minimum-size rejection must be free");
        EntityScale.setLevel(cow, 1); ScaleService.shrink(p, cow);
        h.assertTrue(shrink.getDamageValue() == 1 && EntityScale.level(cow) == 0, "Successful shrinking must cost one point");
        ItemStack adapt = new ItemStack(GadgetRegistry.ADAPTATION_LIGHT.get()); adapt.setDamageValue(255);
        p.setItemInHand(InteractionHand.MAIN_HAND, adapt); AdaptationService.adapt(p, p);
        h.assertTrue(adapt.isEmpty() && p.hasEffect(GadgetRegistry.ENVIRONMENTAL_ADAPTATION.get()), "Last adaptation use must apply before breaking");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void copterPartialSecondsPersistAndBreakingPreservesHelmetAndOtherAttachment(GameTestHelper h) {
        Player p = player(h);
        ItemStack helmet = new ItemStack(Items.IRON_HELMET); helmet.setDamageValue(7); helmet.getOrCreateTag().putString("other_mod:data", "retained");
        ItemStack copter = new ItemStack(GadgetRegistry.TAKE_COPTER.get()); copter.setDamageValue(1199);
        HeadAttachments.install(helmet, copter); HeadAttachments.install(helmet, new ItemStack(GadgetRegistry.STONE_HAT.get()));
        p.setItemSlot(EquipmentSlot.HEAD, helmet);
        for (int i = 0; i < 19; i++) h.assertTrue(!GadgetDurability.flightTick(p), "Copter cannot break before one powered second");
        ItemStack recovered = HeadAttachments.remove(helmet, HeadAttachments.Type.TAKE_COPTER);
        recovered = ItemStack.of(recovered.save(new CompoundTag()));
        HeadAttachments.install(helmet, recovered);
        h.assertTrue(GadgetDurability.flightTick(p), "Reinstalling/reloading cannot reset powered seconds");
        h.assertTrue(!TakeCopterData.isEquipped(p) && StoneHatState.isActive(p), "Only the broken copter is removed");
        h.assertTrue(helmet.getDamageValue() == 7 && "retained".equals(helmet.getTag().getString("other_mod:data")), "Host helmet data was damaged");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void fullOutfitDoublesInstalledCopterUseWithoutChangingArmorDurability(GameTestHelper h) {
        Player p = player(h); outfit(p); ItemStack hood = p.getItemBySlot(EquipmentSlot.HEAD);
        HeadAttachments.install(hood, new ItemStack(GadgetRegistry.TAKE_COPTER.get()));
        for (int i = 0; i < 40; i++) GadgetDurability.flightTick(p);
        h.assertTrue(HeadAttachments.get(hood, HeadAttachments.Type.TAKE_COPTER).getDamageValue() == 1
                && hood.getDamageValue() == 0, "Two powered seconds cost one gadget point, never hood durability");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void attachedStoneHatArmorDoesNotStackAndBreaksWithoutDestroyingHelmetOrCopter(GameTestHelper h) {
        Player p = player(h); ItemStack helmet = new ItemStack(Items.IRON_HELMET); helmet.setDamageValue(9);
        ItemStack hat = new ItemStack(GadgetRegistry.STONE_HAT.get()); hat.setDamageValue(164);
        HeadAttachments.install(helmet, hat); HeadAttachments.install(helmet, new ItemStack(GadgetRegistry.TAKE_COPTER.get()));
        p.setItemSlot(EquipmentSlot.HEAD, helmet); double before = p.getAttributeValue(Attributes.ARMOR);
        for (int i = 0; i < 100; i++) StoneHatState.updateArmor(p);
        h.assertTrue(p.getAttributeValue(Attributes.ARMOR) == before + 2, "Installed hat must add exactly two armor points");
        StoneHatState.damageArmor(p, 4);
        h.assertTrue(!StoneHatState.isActive(p) && TakeCopterData.isEquipped(p) && helmet.getDamageValue() == 9,
                "Breaking the installed hat cannot consume the host helmet or copter");
        h.assertTrue(p.getAttributeValue(Attributes.ARMOR) == before, "Broken hat leaves a stale armor modifier");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void nativeArmorDamageWearsHatOnceAndFullOutfitDoesNotDiscountArmorHits(GameTestHelper h) {
        Player nativeWearer = player(h); ItemStack nativeHat = new ItemStack(GadgetRegistry.STONE_HAT.get());
        var attack = h.getLevel().damageSources().playerAttack(player(h));
        nativeWearer.setItemSlot(EquipmentSlot.HEAD, nativeHat); nativeWearer.hurt(attack, 8);
        h.assertTrue(nativeHat.getDamageValue() == 2, "Standalone Stone Hat must use vanilla iron helmet wear, exactly once: " + nativeHat.getDamageValue());
        Player p = player(h); outfit(p); ItemStack hood = p.getItemBySlot(EquipmentSlot.HEAD);
        HeadAttachments.install(hood, new ItemStack(GadgetRegistry.STONE_HAT.get())); StoneHatState.updateArmor(p);
        p.hurt(attack, 8);
        h.assertTrue(hood.getDamageValue() == 2 && HeadAttachments.get(hood, HeadAttachments.Type.STONE_HAT).getDamageValue() == 2,
                "Armor wear must remain undiscounted even with all four outfit pieces");
        p.invulnerableTime = 0; p.hurt(h.getLevel().damageSources().fall(), 2);
        h.assertTrue(HeadAttachments.get(hood, HeadAttachments.Type.STONE_HAT).getDamageValue() == 2,
                "Armor-bypassing fall damage cannot wear the hat");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void quickSlotReturnsActualWearAndKeepsConfigurationChecksExact(GameTestHelper h) {
        Player p = player(h); ItemStack bag = new ItemStack(GadgetRegistry.BAG.get());
        dev.xiaoye.doraemon.bag.BagData.ensureId(bag);
        ItemStack cannon = new ItemStack(GadgetRegistry.AIR_CANNON.get());
        cannon.setHoverName(net.minecraft.network.chat.Component.literal("Bound cannon"));
        cannon.enchant(net.minecraft.world.item.enchantment.Enchantments.SHARPNESS, 2);
        var storage = net.minecraft.core.NonNullList.withSize(dev.xiaoye.doraemon.bag.BagTuning.STORAGE_SIZE, ItemStack.EMPTY);
        var bindings = net.minecraft.core.NonNullList.withSize(dev.xiaoye.doraemon.bag.BagTuning.BINDING_COUNT, ItemStack.EMPTY);
        storage.set(0, cannon.copy()); bindings.set(0, cannon.copy());
        dev.xiaoye.doraemon.bag.BagData.writeStorage(bag, storage); dev.xiaoye.doraemon.bag.BagData.writeBindings(bag, bindings);
        p.getInventory().setItem(20, bag); dev.xiaoye.doraemon.bag.BagQuickSlots.use(p, 1);
        use(p.getMainHandItem(), p); ItemStack worn = p.getMainHandItem().copy();
        h.assertTrue(!dev.xiaoye.doraemon.bag.BagRules.matches(cannon, worn), "Stored bindings must remain full-NBT references");
        dev.xiaoye.doraemon.bag.BagQuickSlots.use(p, 1);
        h.assertTrue(p.getMainHandItem().isEmpty(), "Used gadget did not return to the bag");
        dev.xiaoye.doraemon.bag.BagData.readBindings(bag, bindings);
        h.assertTrue(ItemStack.isSameItemSameTags(bindings.get(0), worn), "Return must refresh this slot to the actual complete data");
        dev.xiaoye.doraemon.bag.BagQuickSlots.use(p, 1);
        h.assertTrue(ItemStack.isSameItemSameTags(p.getMainHandItem(), worn), "Bag round trip repaired or changed the gadget");
        p.getMainHandItem().setHoverName(net.minecraft.network.chat.Component.literal("Changed name"));
        dev.xiaoye.doraemon.bag.BagQuickSlots.use(p, 1);
        h.assertTrue(!p.getMainHandItem().isEmpty(), "A changed name must not pass the use-wear exception");
        ItemStack ring = new ItemStack(GadgetRegistry.THROUGH_RING.get());
        ItemStack other = ring.copy(); dev.xiaoye.doraemon.throughring.RingSettings.setDepth(other, 30);
        h.assertTrue(!GadgetDurability.sameAfterUse(ring, other), "Different penetration settings must remain distinct");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void flightControllerChargesOnlyPoweredTicksAndStopsWhenCopterBreaks(GameTestHelper h) {
        var p = CompatGameTests.player(h); p.getAbilities().instabuild = false;
        ItemStack copter = new ItemStack(GadgetRegistry.TAKE_COPTER.get()); copter.setDamageValue(1199);
        p.setItemSlot(EquipmentSlot.HEAD, copter); p.setOnGround(true);
        try {
            for (int i = 0; i < 20; i++) {
                p.tickCount++;
                dev.xiaoye.doraemon.takecopter.FlightController.tick(new net.minecraftforge.event.TickEvent.PlayerTickEvent(
                        net.minecraftforge.event.TickEvent.Phase.END, p));
            }
            h.assertTrue(copter.getDamageValue() == 1199, "Idle wearing cannot consume flight durability");
            for (int i = 0; i < 20; i++) {
                p.tickCount++; dev.xiaoye.doraemon.takecopter.FlightController.input(p, true, 0, 0);
                dev.xiaoye.doraemon.takecopter.FlightController.tick(new net.minecraftforge.event.TickEvent.PlayerTickEvent(
                        net.minecraftforge.event.TickEvent.Phase.END, p));
            }
            h.assertTrue(p.getItemBySlot(EquipmentSlot.HEAD).isEmpty()
                    && !dev.xiaoye.doraemon.takecopter.FlightController.isThrusting(p), "Breaking must remove the copter and immediately end thrust");
        } finally {
            dev.xiaoye.doraemon.takecopter.FlightController.logout(new net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent(p));
        }
        h.succeed();
    }
}
