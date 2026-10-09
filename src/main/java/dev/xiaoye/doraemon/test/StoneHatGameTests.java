package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.bag.BagData;
import dev.xiaoye.doraemon.bag.BagInteractions;
import dev.xiaoye.doraemon.stonehat.StoneHatEvents;
import dev.xiaoye.doraemon.stonehat.StoneHatInteractions;
import dev.xiaoye.doraemon.stonehat.StoneHatState;
import dev.xiaoye.doraemon.takecopter.TakeCopterData;
import dev.xiaoye.doraemon.takecopter.TakeCopterInteractions;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class StoneHatGameTests {
    @GameTest(template = "empty")
    public static void bothAttachmentsPreserveHelmetAndItemData(GameTestHelper h) {
        ItemStack helmet = new ItemStack(Items.DIAMOND_HELMET);
        helmet.setDamageValue(37);
        helmet.setHoverName(Component.literal("Original helmet"));
        helmet.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 3);
        helmet.setRepairCost(11);
        helmet.getOrCreateTag().putString("other_mod:marker", "still_here");
        CompoundTag original = helmet.save(new CompoundTag());
        ItemStack hat = GadgetRegistry.STONE_HAT.get().getDefaultInstance();
        hat.setHoverName(Component.literal("Named hat"));
        CompoundTag hatBefore = hat.save(new CompoundTag());
        h.assertTrue(StoneHatState.install(helmet, hat) && hat.isEmpty(), "One hat is consumed");
        ItemStack copter = GadgetRegistry.TAKE_COPTER.get().getDefaultInstance();
        copter.setHoverName(Component.literal("Named copter"));
        CompoundTag copterBefore = copter.save(new CompoundTag());
        h.assertTrue(TakeCopterData.install(helmet, copter) && copter.isEmpty(), "Copter installs after Stone Hat");
        ItemStack extraHat = GadgetRegistry.STONE_HAT.get().getDefaultInstance();
        ItemStack extraCopter = GadgetRegistry.TAKE_COPTER.get().getDefaultInstance();
        h.assertTrue(!StoneHatState.install(helmet, extraHat) && extraHat.getCount() == 1,
                "Duplicate Stone Hat is refused without consuming it");
        h.assertTrue(!TakeCopterData.install(helmet, extraCopter) && extraCopter.getCount() == 1,
                "Duplicate copter is refused without consuming it");
        ItemStack loaded = ItemStack.of(helmet.save(new CompoundTag()));
        h.assertTrue(StoneHatState.isInstalled(loaded) && TakeCopterData.isInstalled(loaded),
                "Both attachments survive save and reload");
        var wearer = h.makeMockPlayer();
        wearer.setItemSlot(EquipmentSlot.HEAD, loaded);
        h.assertTrue(StoneHatState.isIgnored(wearer) && TakeCopterData.isEquipped(wearer),
                "Both equipped effects recognize the same helmet");
        ItemStack recoveredCopter = TakeCopterData.uninstall(loaded);
        h.assertTrue(!TakeCopterData.isInstalled(loaded) && StoneHatState.isInstalled(loaded),
                "Removing copter leaves Stone Hat intact");
        ItemStack recoveredHat = StoneHatState.uninstall(loaded);
        h.assertTrue(original.equals(loaded.save(new CompoundTag())), "Original helmet data is unchanged");
        h.assertTrue(hatBefore.equals(recoveredHat.save(new CompoundTag())), "Stone Hat data is unchanged");
        h.assertTrue(copterBefore.equals(recoveredCopter.save(new CompoundTag())), "Copter data is unchanged");
        StoneHatState.clear(wearer);
        h.succeed();
    }

    @GameTest(template = "empty", batch = "stoneHatCompatibility")
    public static void copterFirstAndHatFirstRemoval(GameTestHelper h) {
        ItemStack helmet = new ItemStack(Items.NETHERITE_HELMET);
        ItemStack copter = GadgetRegistry.TAKE_COPTER.get().getDefaultInstance();
        ItemStack hat = GadgetRegistry.STONE_HAT.get().getDefaultInstance();
        h.assertTrue(TakeCopterData.install(helmet, copter), "Copter installs first");
        h.assertTrue(StoneHatState.install(helmet, hat), "Stone Hat installs second");
        ItemStack loaded = ItemStack.of(helmet.save(new CompoundTag()));
        ItemStack recoveredHat = StoneHatState.uninstall(loaded);
        h.assertTrue(recoveredHat.is(GadgetRegistry.STONE_HAT.get()) && TakeCopterData.isInstalled(loaded),
                "Removing Stone Hat leaves copter intact");
        ItemStack recoveredCopter = TakeCopterData.uninstall(loaded);
        h.assertTrue(recoveredCopter.is(GadgetRegistry.TAKE_COPTER.get()) && !StoneHatState.isInstalled(loaded),
                "Copter is independently recoverable");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void armorStandInstallAndRemove(GameTestHelper h) {
        var player = h.makeMockPlayer();
        player.getAbilities().mayBuild = true;
        player.setShiftKeyDown(true);
        var stand = new ArmorStand(h.getLevel(), 0, 0, 0);
        ItemStack helmet = new ItemStack(Items.IRON_HELMET);
        stand.setItemSlot(EquipmentSlot.HEAD, helmet);
        player.setItemInHand(InteractionHand.MAIN_HAND, GadgetRegistry.STONE_HAT.get().getDefaultInstance());
        var install = new PlayerInteractEvent.EntityInteractSpecific(player, InteractionHand.MAIN_HAND, stand, Vec3.ZERO);
        StoneHatInteractions.interactAt(install);
        h.assertTrue(install.isCanceled() && StoneHatState.isInstalled(helmet) && player.getMainHandItem().isEmpty(),
                "Armor stand installs exactly one hat");
        var remove = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, stand);
        StoneHatInteractions.interact(remove);
        h.assertTrue(remove.isCanceled() && !StoneHatState.isInstalled(helmet), "Empty hand removes the attachment");
        h.assertTrue(player.getInventory().countItem(GadgetRegistry.STONE_HAT.get()) == 1,
                "Recovery returns the same one hat");
        h.succeed();
    }

    @GameTest(template = "empty", batch = "stoneHatCompatibility")
    public static void armorStandDoubleInstallRemovesOneAtATime(GameTestHelper h) {
        var player = h.makeMockPlayer();
        player.getAbilities().mayBuild = true;
        player.setShiftKeyDown(true);
        var stand = new ArmorStand(h.getLevel(), 0, 0, 0);
        ItemStack helmet = new ItemStack(Items.IRON_HELMET);
        ItemStack chest = new ItemStack(Items.IRON_CHESTPLATE);
        stand.setItemSlot(EquipmentSlot.HEAD, helmet);
        stand.setItemSlot(EquipmentSlot.CHEST, chest);
        h.assertTrue(BagData.install(chest, GadgetRegistry.BAG.get().getDefaultInstance()), "Bag prepared");
        player.setItemInHand(InteractionHand.MAIN_HAND, GadgetRegistry.TAKE_COPTER.get().getDefaultInstance());
        var installCopter = new PlayerInteractEvent.EntityInteractSpecific(player, InteractionHand.MAIN_HAND, stand, Vec3.ZERO);
        TakeCopterInteractions.interactAt(installCopter);
        h.assertTrue(installCopter.isCanceled() && TakeCopterData.isInstalled(helmet), "Copter installed on stand");
        player.setItemInHand(InteractionHand.MAIN_HAND, GadgetRegistry.STONE_HAT.get().getDefaultInstance());
        var installHat = new PlayerInteractEvent.EntityInteractSpecific(player, InteractionHand.MAIN_HAND, stand, Vec3.ZERO);
        StoneHatInteractions.interactAt(installHat);
        h.assertTrue(installHat.isCanceled() && StoneHatState.isInstalled(helmet) && TakeCopterData.isInstalled(helmet),
                "Stone Hat added without replacing copter");
        var bagRemoval = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, stand);
        BagInteractions.interact(bagRemoval);
        h.assertTrue(!bagRemoval.isCanceled() && BagData.hasInstalledBag(chest), "Head attachments take removal priority over bag");
        var removeCopter = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, stand);
        TakeCopterInteractions.interact(removeCopter);
        h.assertTrue(removeCopter.isCanceled() && !TakeCopterData.isInstalled(helmet) && StoneHatState.isInstalled(helmet),
                "First empty-hand click removes only copter");
        // Inventory.add may put the recovered item into the selected hotbar slot.
        if (!player.getMainHandItem().isEmpty()) {
            player.getInventory().setItem(9, player.getMainHandItem());
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        }
        var stillProtectedBag = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, stand);
        BagInteractions.interact(stillProtectedBag);
        h.assertTrue(!stillProtectedBag.isCanceled() && BagData.hasInstalledBag(chest), "Remaining Stone Hat keeps head priority");
        var removeHat = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, stand);
        StoneHatInteractions.interact(removeHat);
        h.assertTrue(removeHat.isCanceled() && !StoneHatState.isInstalled(helmet), "Second click removes Stone Hat");
        h.assertTrue(player.getInventory().countItem(GadgetRegistry.TAKE_COPTER.get()) == 1
                && player.getInventory().countItem(GadgetRegistry.STONE_HAT.get()) == 1,
                "Both attachments were returned exactly once");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void targetRevealedAndExpiry(GameTestHelper h) {
        var player = h.makeMockPlayer();
        player.setItemSlot(EquipmentSlot.HEAD, GadgetRegistry.STONE_HAT.get().getDefaultInstance());
        Zombie zombie = EntityType.ZOMBIE.create(h.getLevel());
        h.assertTrue(StoneHatState.isIgnored(player), "Directly worn hat is active");
        zombie.setTarget(player);
        h.assertTrue(zombie.getTarget() == null, "Forge target event rejects a hidden player");
        zombie.hurt(h.getLevel().damageSources().playerAttack(player), 2);
        h.assertTrue(StoneHatState.isRevealed(player) && !StoneHatState.isIgnored(player),
                "Successful player attack reveals the wearer");
        zombie.setTarget(player);
        h.assertTrue(zombie.getTarget() == player, "Mob may target the revealed player");
        player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
        player.setItemSlot(EquipmentSlot.HEAD, GadgetRegistry.STONE_HAT.get().getDefaultInstance());
        h.assertTrue(!StoneHatState.isIgnored(player), "Removing and rewearing cannot skip exposure");
        // Mock players do not receive automatic server ticks in GameTests.
        for (int i = 0; i < 60; i++) StoneHatEvents.playerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
        StoneHatEvents.attack(new LivingHurtEvent(zombie, h.getLevel().damageSources().playerAttack(player), 2));
        for (int i = 0; i < 99; i++) StoneHatEvents.playerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
        h.assertTrue(StoneHatState.isRevealed(player), "A second attack refreshes 100 ticks");
        StoneHatEvents.playerTick(new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player));
        h.assertTrue(StoneHatState.isIgnored(player), "Hat is active after the refreshed timer");
        zombie.tickCount = 5;
        StoneHatEvents.mobTick(new LivingEvent.LivingTickEvent(zombie));
        h.assertTrue(zombie.getTarget() == null, "Existing target is cleared after exposure expires");
        StoneHatState.clear(player);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void alreadyTargetedCreeperAndEnderman(GameTestHelper h) {
        var player = h.makeMockPlayer();
        Creeper creeper = EntityType.CREEPER.create(h.getLevel());
        EnderMan enderman = EntityType.ENDERMAN.create(h.getLevel());
        creeper.setTarget(player);
        enderman.setTarget(player);
        creeper.setSwellDir(1);
        player.setItemSlot(EquipmentSlot.HEAD, GadgetRegistry.STONE_HAT.get().getDefaultInstance());
        StoneHatEvents.mobTick(new LivingEvent.LivingTickEvent(creeper));
        enderman.tickCount = 5;
        StoneHatEvents.mobTick(new LivingEvent.LivingTickEvent(enderman));
        h.assertTrue(creeper.getTarget() == null && creeper.getSwellDir() < 0,
                "Creeper drops the target and starts defusing");
        h.assertTrue(enderman.getTarget() == null, "Enderman drops the hidden target");
        StoneHatState.clear(player);
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void commonMobsCannotSelectHiddenPlayer(GameTestHelper h) {
        var player = h.makeMockPlayer();
        player.setItemSlot(EquipmentSlot.HEAD, GadgetRegistry.STONE_HAT.get().getDefaultInstance());
        EntityType<?>[] types = {
                EntityType.ZOMBIE, EntityType.SKELETON, EntityType.CREEPER, EntityType.SPIDER,
                EntityType.CAVE_SPIDER, EntityType.WITCH, EntityType.PILLAGER, EntityType.VINDICATOR,
                EntityType.VEX, EntityType.SLIME, EntityType.MAGMA_CUBE, EntityType.ZOMBIFIED_PIGLIN,
                EntityType.PIGLIN, EntityType.ENDERMAN, EntityType.BEE, EntityType.WOLF
        };
        for (EntityType<?> type : types) {
            Mob mob = (Mob) type.create(h.getLevel());
            mob.setTarget(player);
            h.assertTrue(mob.getTarget() == null, type + " selected a hidden player");
        }
        StoneHatState.clear(player);
        h.succeed();
    }
}
