package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.bag.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.throughring.RingSettings;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import java.util.List;
import java.util.UUID;

/** Bag data, quick-slot conservation and armour-stand installation. */
@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BagGameTests {
    @GameTest(template = "empty")
    public static void carriedOpenUsesTheRealMenuAndRejectsMissingOrDuplicateBags(GameTestHelper h) {
        var player = new net.minecraft.server.level.ServerPlayer(h.getLevel().getServer(), h.getLevel(),
                new com.mojang.authlib.GameProfile(UUID.randomUUID(), "bag-opening-test"));
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
                    @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
                    @Override public boolean isConnected() { return true; }
                };
        var transport = new io.netty.channel.embedded.EmbeddedChannel(connection);
        player.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, player);
        try {
        for (int location : new int[]{18, 1, 0, 40, 38}) {
            player.getInventory().clearContent();
            ItemStack bag = newBag(); UUID id = BagData.idOrNull(bag);
            NonNullList<ItemStack> storage = emptyStorage(); storage.set(0, new ItemStack(Items.DIAMOND, 7)); BagData.writeStorage(bag, storage);
            player.getInventory().setItem(location, bag);
            BagService.openCarried(player);
            h.assertTrue(player.containerMenu instanceof BagMenu menu && menu.matches(id), "The real bag menu did not open from slot " + location);
            var opened = player.containerMenu;
            BagService.openCarried(player);
            h.assertTrue(player.containerMenu == opened && storedCount(bag, Items.DIAMOND) == 7, "Repeated open must not replace the menu or its contents");
            player.closeContainer();
        }
        player.getInventory().clearContent(); BagService.openCarried(player);
        h.assertTrue(player.containerMenu == player.inventoryMenu, "Missing bag cannot open a menu");
        ItemStack original = newBag(); player.getInventory().items.set(18, original); player.getInventory().items.set(19, original.copy());
        BagService.openCarried(player);
        h.assertTrue(player.containerMenu == player.inventoryMenu, "An ambiguous duplicate ID cannot read the wrong bag");
        BagState.forget(player.getUUID());
        h.succeed();
        } finally { transport.finishAndReleaseAll(); }
    }
    @GameTest(template = "empty")
    public static void openingPriorityIsStableAndSeparateFromQuickSlotMemory(GameTestHelper h) {
        Player player = h.makeMockPlayer();
        ItemStack backpack = newBag(), hotbar = newBag(), offhand = newBag(), main = newBag(), worn = newBag();
        player.getInventory().items.set(18, backpack);
        h.assertTrue(BagLocator.forOpening(player).bag() == backpack, "Backpack bag is reachable");
        player.getInventory().items.set(1, hotbar);
        h.assertTrue(BagLocator.forOpening(player).bag() == hotbar, "Hotbar outranks backpack");
        player.setItemInHand(InteractionHand.OFF_HAND, offhand);
        h.assertTrue(BagLocator.forOpening(player).bag() == offhand, "Held offhand outranks hotbar");
        player.setItemInHand(InteractionHand.MAIN_HAND, main);
        h.assertTrue(BagLocator.forOpening(player).bag() == main, "Main hand has stable priority over offhand");
        player.setItemSlot(EquipmentSlot.CHEST, worn);
        BagState.opened(player.getUUID(), BagData.idOrNull(backpack));
        h.assertTrue(BagLocator.forOpening(player).bag() == worn, "Opening uses worn bag, not the remembered quick-slot bag");
        h.assertTrue(BagLocator.select(player).equals(BagData.idOrNull(backpack)), "Existing quick-slot selection must remain unchanged");
        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.getInventory().items.set(2, hotbar.copy());
        h.assertTrue(BagLocator.occurrences(player, BagData.idOrNull(hotbar)) == 2, "Duplicate bag identities must be detectable");
        BagState.forget(player.getUUID());
        h.succeed();
    }
    private static final Item RING = GadgetRegistry.THROUGH_RING.get();
    private static final Item BAG = GadgetRegistry.BAG.get();
    private static final int SIZE = BagTuning.STORAGE_SIZE;

    @GameTest(template = "empty")
    public static void installKeepsBagIdentityAndChestplateData(GameTestHelper helper) {
        ItemStack bag = newBag();
        UUID id = BagData.idOrNull(bag);
        NonNullList<ItemStack> contents = emptyStorage();
        contents.set(0, ring(50));
        contents.set(SIZE - 1, new ItemStack(Items.DIAMOND, 64));
        BagData.writeStorage(bag, contents);
        NonNullList<ItemStack> bindings = emptyBindings();
        bindings.set(0, ring(50));
        BagData.writeBindings(bag, bindings);

        ItemStack chestplate = new ItemStack(Items.DIAMOND_CHESTPLATE);
        chestplate.setDamageValue(17);
        chestplate.setHoverName(Component.literal("保留的胸甲"));
        chestplate.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 4);
        chestplate.setRepairCost(5);
        CompoundTag display = chestplate.getOrCreateTagElement("display");
        display.putInt("color", 0x223344);
        ListTag lore = new ListTag();
        lore.add(StringTag.valueOf("{\"text\":\"Lore 保留\"}"));
        display.put("Lore", lore);
        chestplate.getOrCreateTag().putString("other_mod:test", "untouched");
        CompoundTag before = chestplate.copy().save(new CompoundTag());

        helper.assertTrue(BagData.install(chestplate, bag), "Installation must succeed");
        helper.assertTrue(bag.isEmpty(), "Exactly one bag must be consumed");
        helper.assertTrue(BagData.hasInstalledBag(chestplate), "The chestplate must carry a bag");
        helper.assertTrue(id.equals(BagData.installedId(chestplate)), "The bag id must be unchanged");
        ItemStack stored = BagData.installedBag(chestplate);
        helper.assertTrue(id.equals(BagData.idOrNull(stored)), "The stored bag must keep its id");
        helper.assertTrue(findStored(stored, ring(50)) >= 0, "Contents must survive installation");
        NonNullList<ItemStack> storedBindings = emptyBindings();
        BagData.readBindings(stored, storedBindings);
        helper.assertTrue(BagRules.matches(ring(50), storedBindings.get(0)), "The binding must survive installation");

        // The chestplate's own NBT lives under "tag"; only the two bag keys may be added there.
        CompoundTag after = chestplate.copy().save(new CompoundTag());
        CompoundTag afterItem = after.getCompound("tag");
        afterItem.remove(BagData.INSTALLED_KEY);
        afterItem.remove(BagData.INSTALLED_ID_KEY);
        helper.assertTrue(before.equals(after), "Every other chestplate tag must be preserved:" + diff(before, after));

        ItemStack another = newBag();
        helper.assertTrue(!BagData.install(chestplate, another) && !another.isEmpty(), "Repeated install must not consume");

        ItemStack recovered = BagData.uninstall(chestplate);
        helper.assertTrue(before.equals(chestplate.save(new CompoundTag())), "The chestplate must be restored byte for byte");
        helper.assertTrue(id.equals(BagData.idOrNull(recovered)), "The recovered bag must be the same bag");
        helper.assertTrue(findStored(recovered, ring(50)) >= 0, "Contents must survive removal");
        helper.assertTrue(BagData.uninstall(chestplate).isEmpty(), "Repeated removal must return nothing");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void installRefusesItemsThatAreNotChestplates(GameTestHelper helper) {
        for (Item item : List.of(Items.IRON_HELMET, Items.IRON_LEGGINGS, Items.IRON_BOOTS, Items.STONE, Items.SHIELD)) {
            ItemStack target = new ItemStack(item);
            CompoundTag original = target.save(new CompoundTag());
            ItemStack bag = newBag();
            helper.assertTrue(!BagData.install(target, bag) && !bag.isEmpty()
                    && original.equals(target.save(new CompoundTag())), "Invalid install target was mutated: " + item);
        }
        helper.assertTrue(!BagData.install(new ItemStack(Items.DIAMOND_CHESTPLATE), ItemStack.EMPTY),
                "An empty bag must not install");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void storageAndBindingsSurviveSaveAndReload(GameTestHelper helper) {
        ItemStack bag = newBag();
        ItemStack configured = ring(37);
        NonNullList<ItemStack> contents = emptyStorage();
        contents.set(0, configured);
        contents.set(5, new ItemStack(Items.DIAMOND, 12));
        contents.set(SIZE - 1, new ItemStack(Items.DIRT, 64));
        BagData.writeStorage(bag, contents);
        NonNullList<ItemStack> bindings = emptyBindings();
        bindings.set(8, configured);
        BagData.writeBindings(bag, bindings);
        bag.setHoverName(Component.literal("我的百宝袋"));

        ItemStack reloaded = ItemStack.of(bag.save(new CompoundTag()));
        NonNullList<ItemStack> after = emptyStorage();
        BagData.readStorage(reloaded, after);
        for (int i = 0; i < SIZE; i++) {
            helper.assertTrue(ItemStack.matches(contents.get(i), after.get(i)), "Storage slot " + i + " must round trip");
        }
        NonNullList<ItemStack> afterBindings = emptyBindings();
        BagData.readBindings(reloaded, afterBindings);
        for (int i = 0; i < BagTuning.BINDING_COUNT; i++) {
            helper.assertTrue(ItemStack.matches(bindings.get(i), afterBindings.get(i)), "Binding " + i + " must round trip");
        }
        helper.assertTrue(BagData.idOrNull(reloaded) != null, "The id must survive");
        helper.assertTrue(Component.literal("我的百宝袋").equals(reloaded.getHoverName()), "The custom name must survive");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void bindingMatchesTheExactStack(GameTestHelper helper) {
        helper.assertTrue(BagRules.matches(ring(50), ring(50)), "The same configuration must match");
        helper.assertTrue(!BagRules.matches(ring(50), ring(10)), "A different ring depth must not match");
        helper.assertTrue(BagRules.matches(new ItemStack(Items.STONE), new ItemStack(Items.STONE)),
                "Plain items match by item");
        helper.assertTrue(!BagRules.matches(new ItemStack(Items.STONE), new ItemStack(Items.DIRT)), "Different items never match");
        helper.assertTrue(!BagRules.matches(ItemStack.EMPTY, new ItemStack(Items.STONE)), "An empty binding never matches");
        ItemStack named = new ItemStack(Items.STONE);
        named.setHoverName(Component.literal("甲"));
        helper.assertTrue(!BagRules.matches(named, new ItemStack(Items.STONE)), "Named and plain stacks are different stacks");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void nestingIsRefused(GameTestHelper helper) {
        helper.assertTrue(!BagRules.canStore(newBag()), "A bag cannot be stored in a bag");
        ItemStack chestplate = new ItemStack(Items.DIAMOND_CHESTPLATE);
        helper.assertTrue(BagData.install(chestplate, newBag()), "Setup install must succeed");
        helper.assertTrue(!BagRules.canStore(chestplate), "A chestplate carrying a bag cannot be stored");
        NonNullList<ItemStack> contents = emptyStorage();
        ItemStack nested = newBag();
        helper.assertTrue(!BagContents.canInsert(contents, nested) && !nested.isEmpty(), "The storage must refuse a nested bag");
        helper.assertTrue(BagContents.isEmpty(contents), "A refused insert must not change the storage");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void insertIsAllOrNothing(GameTestHelper helper) {
        NonNullList<ItemStack> contents = emptyStorage();
        contents.set(0, new ItemStack(Items.DIRT, 60));
        for (int i = 1; i < SIZE; i++) contents.set(i, new ItemStack(Items.STONE, 64));
        List<ItemStack> before = snapshot(contents);
        ItemStack tooMuch = new ItemStack(Items.DIRT, 64);
        helper.assertTrue(!BagContents.canInsert(contents, tooMuch), "Only 4 dirt fit into the partial stack");
        helper.assertTrue(!BagContents.insert(contents, tooMuch) && tooMuch.getCount() == 64, "A refused insert must not move anything");
        helper.assertTrue(unchanged(before, contents), "A refused insert must not change any slot");

        contents.set(1, ItemStack.EMPTY);
        helper.assertTrue(BagContents.canInsert(contents, tooMuch), "An empty slot makes room");
        helper.assertTrue(BagContents.insert(contents, tooMuch) && tooMuch.isEmpty(), "The insert must take the whole stack");
        helper.assertTrue(contents.get(0).getCount() == 64 && contents.get(1).getCount() == 60, "Merging must fill the partial stack first");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void quickSlotTakesOutAndPutsBackRealStacks(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ItemStack bag = bagInBackpack(player, 0, ring(50));
        BagState.forget(player.getUUID());
        BagState.opened(player.getUUID(), BagData.idOrNull(bag));

        BagQuickSlots.use(player, 1);
        helper.assertTrue(player.getMainHandItem().is(RING), "The bound item must reach the main hand");
        helper.assertTrue(RingSettings.depth(player.getMainHandItem()) == 50, "Custom data must survive the move");
        helper.assertTrue(storedCount(bag, RING) == 0, "The bag must lose the real stack");
        helper.assertTrue(carried(player, RING) == 1, "Exactly one ring must exist in the hand");
        helper.assertTrue(bindingIs(bag, 0, ring(50)), "The binding must stay after taking the item out");

        BagQuickSlots.use(player, 1);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "The main hand must be empty again");
        helper.assertTrue(storedCount(bag, RING) == 1, "The same stack must be back in the bag");
        helper.assertTrue(carried(player, RING) == 0, "No second ring may be left in the inventory");
        helper.assertTrue(bindingIs(bag, 0, ring(50)), "The binding must stay after putting the item back");

        BagQuickSlots.use(player, 1);
        helper.assertTrue(carried(player, RING) == 1 && storedCount(bag, RING) == 0, "The cycle must keep working");
        BagQuickSlots.use(player, 1);
        helper.assertTrue(carried(player, RING) == 0 && storedCount(bag, RING) == 1, "Repeated cycles must conserve exactly one ring");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void quickSlotSwapsAnotherHeldItemSafely(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ItemStack bag = bagInBackpack(player, 0, ring(50));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        BagState.forget(player.getUUID());
        BagState.opened(player.getUUID(), BagData.idOrNull(bag));

        BagQuickSlots.use(player, 1);
        helper.assertTrue(player.getMainHandItem().is(RING), "The bound item must replace the held pickaxe");
        helper.assertTrue(storedCount(bag, Items.DIAMOND_PICKAXE) == 1, "The pickaxe must be stored in the same bag");
        helper.assertTrue(carried(player, Items.DIAMOND_PICKAXE) == 0, "The pickaxe must not stay in the inventory");

        BagQuickSlots.use(player, 1);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "Putting the ring back must leave an empty hand");
        helper.assertTrue(storedCount(bag, RING) == 1 && storedCount(bag, Items.DIAMOND_PICKAXE) == 1,
                "The pickaxe must not come back on its own");
        helper.assertTrue(carried(player, RING) == 0 && carried(player, Items.DIAMOND_PICKAXE) == 0,
                "Nothing may be duplicated into the inventory");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void quickSlotRefusesWithoutSpaceAndKeepsTheItem(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ItemStack bag = newBag();
        NonNullList<ItemStack> contents = emptyStorage();
        for (int i = 0; i < SIZE; i++) contents.set(i, new ItemStack(Items.STONE, 64));
        BagData.writeStorage(bag, contents);
        NonNullList<ItemStack> bindings = emptyBindings();
        bindings.set(0, ring(50));
        BagData.writeBindings(bag, bindings);
        player.getInventory().clearContent();
        player.getInventory().setItem(20, bag);
        BagState.forget(player.getUUID());
        BagState.opened(player.getUUID(), BagData.idOrNull(bag));
        player.setItemInHand(InteractionHand.MAIN_HAND, ring(50));
        int stones = storedCount(bag, Items.STONE);

        BagQuickSlots.use(player, 1);
        helper.assertTrue(player.getMainHandItem().is(RING) && RingSettings.depth(player.getMainHandItem()) == 50,
                "A full bag must refuse the item and leave it in the hand");
        helper.assertTrue(storedCount(bag, RING) == 0, "Nothing may be forced into a full bag");
        helper.assertTrue(storedCount(bag, Items.STONE) == stones, "A refused move must not touch other slots");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void quickSlotWithoutTheBoundItemNeverCreatesOne(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ItemStack bag = newBag();
        NonNullList<ItemStack> contents = emptyStorage();
        contents.set(2, new ItemStack(Items.STONE, 3));
        BagData.writeStorage(bag, contents);
        NonNullList<ItemStack> bindings = emptyBindings();
        bindings.set(4, ring(50));
        BagData.writeBindings(bag, bindings);
        player.getInventory().clearContent();
        player.getInventory().setItem(12, bag);
        BagState.forget(player.getUUID());
        BagState.opened(player.getUUID(), BagData.idOrNull(bag));

        BagQuickSlots.use(player, 5);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "Nothing may appear in the hand");
        helper.assertTrue(carried(player, RING) == 0, "The bound item must not be created");
        helper.assertTrue(bindingIs(bag, 4, ring(50)), "The binding must be kept");
        helper.assertTrue(storedCount(bag, Items.STONE) == 3, "The bag must be untouched");

        BagQuickSlots.use(player, 1);
        helper.assertTrue(player.getMainHandItem().isEmpty() && carried(player, RING) == 0,
                "An unbound quick slot must do nothing");
        BagQuickSlots.use(player, 0);
        BagQuickSlots.use(player, 10);
        helper.assertTrue(player.getMainHandItem().isEmpty(), "Out of range quick slots must do nothing");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void activeBagFollowsPriorityOrder(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        player.getInventory().clearContent();
        BagState.forget(player.getUUID());
        helper.assertTrue(BagLocator.select(player) == null, "No carried bag means no quick slot target");

        ItemStack hotbar = newBag();
        ItemStack backpack = newBag();
        player.getInventory().setItem(30, backpack);
        player.getInventory().setItem(2, hotbar);
        helper.assertTrue(BagData.idOrNull(hotbar).equals(BagLocator.select(player)), "The hotbar outranks the backpack");

        ItemStack worn = newBag();
        player.setItemSlot(EquipmentSlot.CHEST, worn);
        helper.assertTrue(BagData.idOrNull(worn).equals(BagLocator.select(player)), "The worn bag outranks the hotbar");

        BagState.opened(player.getUUID(), BagData.idOrNull(backpack));
        helper.assertTrue(BagData.idOrNull(backpack).equals(BagLocator.select(player)), "The last opened bag wins while carried");

        player.getInventory().setItem(30, ItemStack.EMPTY);
        helper.assertTrue(BagData.idOrNull(worn).equals(BagLocator.select(player)), "A bag that left the player is dropped");

        ItemStack chestplate = new ItemStack(Items.DIAMOND_CHESTPLATE);
        helper.assertTrue(BagData.install(chestplate, newBag()), "Setup install must succeed");
        player.setItemSlot(EquipmentSlot.CHEST, chestplate);
        helper.assertTrue(BagData.installedId(chestplate).equals(BagLocator.select(player)), "An installed bag is selectable while worn");

        player.setItemSlot(EquipmentSlot.CHEST, ItemStack.EMPTY);
        player.getInventory().setItem(2, ItemStack.EMPTY);
        player.getInventory().setItem(31, chestplate);
        helper.assertTrue(BagLocator.select(player) == null, "A stored chestplate does not expose its bag");
        helper.assertTrue(BagLocator.find(player, BagData.installedId(chestplate)) == null,
                "A stored chestplate's bag is unreachable");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void onlyCarriedBagsAreReachable(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ItemStack bag = bagInBackpack(player, 0, ring(50));
        UUID id = BagData.idOrNull(bag);
        BagState.forget(player.getUUID());
        BagState.opened(player.getUUID(), id);
        helper.assertTrue(BagLocator.find(player, id) != null, "A carried bag is reachable");
        helper.assertTrue(BagLocator.find(player, UUID.randomUUID()) == null, "An unknown id is not reachable");
        helper.assertTrue(BagHandle.open(player, UUID.randomUUID()) == null, "An unknown id cannot open a bag");

        player.getInventory().clearContent();
        helper.assertTrue(BagLocator.find(player, id) == null, "A bag that left the player is unreachable");
        helper.assertTrue(BagHandle.open(player, id) == null, "A bag that left the player cannot be opened");
        BagQuickSlots.use(player, 1);
        helper.assertTrue(player.getMainHandItem().isEmpty() && carried(player, RING) == 0,
                "A shortcut without a carried bag must do nothing");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void wornBagPowersTheQuickSlots(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        player.getInventory().clearContent();
        ItemStack bag = newBag();
        NonNullList<ItemStack> contents = emptyStorage();
        contents.set(0, ring(50));
        BagData.writeStorage(bag, contents);
        NonNullList<ItemStack> bindings = emptyBindings();
        bindings.set(0, ring(50));
        BagData.writeBindings(bag, bindings);
        player.setItemSlot(EquipmentSlot.CHEST, bag);
        BagState.forget(player.getUUID());

        BagQuickSlots.use(player, 1);
        helper.assertTrue(player.getMainHandItem().is(RING), "A worn bag powers the quick slots");
        helper.assertTrue(storedCount(bag, RING) == 0, "The worn bag must lose the stack");
        BagQuickSlots.use(player, 1);
        helper.assertTrue(storedCount(bag, RING) == 1 && carried(player, RING) == 0, "The worn bag must take its item back");

        ItemStack chestplate = new ItemStack(Items.DIAMOND_CHESTPLATE);
        helper.assertTrue(BagData.install(chestplate, bag), "Setup install must succeed");
        player.setItemSlot(EquipmentSlot.CHEST, chestplate);
        BagQuickSlots.use(player, 1);
        helper.assertTrue(player.getMainHandItem().is(RING), "A worn chestplate's bag powers the quick slots");
        helper.assertTrue(storedCount(BagData.installedBag(chestplate), RING) == 0, "The installed bag must lose the stack");
        BagQuickSlots.use(player, 1);
        helper.assertTrue(storedCount(BagData.installedBag(chestplate), RING) == 1, "The installed bag must take its item back");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void armorStandTransactionsConserveTheBag(GameTestHelper helper) {
        var player = helper.makeMockPlayer();
        player.getAbilities().mayBuild = true;
        player.setShiftKeyDown(true);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        var stand = new ArmorStand(helper.getLevel(), pos.getX(), pos.getY(), pos.getZ());
        for (boolean creative : new boolean[]{false, true}) {
            player.getAbilities().instabuild = creative;
            for (Item type : List.of(Items.LEATHER_CHESTPLATE, Items.CHAINMAIL_CHESTPLATE, Items.IRON_CHESTPLATE,
                    Items.GOLDEN_CHESTPLATE, Items.DIAMOND_CHESTPLATE, Items.NETHERITE_CHESTPLATE)) {
                player.getInventory().clearContent();
                ItemStack chestplate = new ItemStack(type);
                ItemStack bag = bagWithRing(50);
                UUID id = BagData.idOrNull(bag);
                stand.setItemSlot(EquipmentSlot.CHEST, chestplate);
                for (int cycle = 0; cycle < 3; cycle++) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, bag);
                    var install = new PlayerInteractEvent.EntityInteractSpecific(player, InteractionHand.MAIN_HAND, stand, Vec3.ZERO);
                    BagInteractions.interactAt(install);
                    helper.assertTrue(install.isCanceled() && player.getMainHandItem().isEmpty() && BagData.hasInstalledBag(chestplate),
                            "Install must consume exactly one bag and suppress vanilla");
                    helper.assertTrue(id.equals(BagData.installedId(chestplate)), "The installed bag must keep its id");

                    player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    var remove = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, stand);
                    BagInteractions.interact(remove);
                    helper.assertTrue(remove.isCanceled() && !BagData.hasInstalledBag(chestplate),
                            "Remove must clear the attachment and suppress vanilla");
                    helper.assertTrue(carried(player, BAG) == 1, "The transaction must conserve one bag in both game modes");
                    // The refund lands in the emptied selected slot, so it is the held stack again.
                    bag = player.getMainHandItem();
                    helper.assertTrue(bag.is(BAG) && id.equals(BagData.idOrNull(bag)), "The recovered bag must be the same bag");
                    helper.assertTrue(findStored(bag, ring(50)) >= 0, "The recovered bag must keep its contents");
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void armorStandRefusesNonChestplateSlots(GameTestHelper helper) {
        var player = helper.makeMockPlayer();
        player.getAbilities().mayBuild = true;
        player.setShiftKeyDown(true);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        var stand = new ArmorStand(helper.getLevel(), pos.getX(), pos.getY(), pos.getZ());
        player.getInventory().clearContent();
        player.setItemInHand(InteractionHand.MAIN_HAND, bagWithRing(50));
        var install = new PlayerInteractEvent.EntityInteractSpecific(player, InteractionHand.MAIN_HAND, stand, Vec3.ZERO);
        BagInteractions.interactAt(install);
        helper.assertTrue(install.isCanceled(), "An empty chest slot still consumes the gesture");
        helper.assertTrue(!BagData.hasInstalledBag(stand.getItemBySlot(EquipmentSlot.CHEST)), "Nothing may be installed on an empty slot");
        helper.assertTrue(carried(player, BAG) == 1, "A refused install must not consume the bag");

        stand.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.CARVED_PUMPKIN));
        var pumpkin = new PlayerInteractEvent.EntityInteractSpecific(player, InteractionHand.MAIN_HAND, stand, Vec3.ZERO);
        BagInteractions.interactAt(pumpkin);
        helper.assertTrue(carried(player, BAG) == 1, "A non-chestplate target must not consume the bag");
        helper.succeed();
    }

    private static ItemStack newBag() {
        ItemStack bag = new ItemStack(BAG);
        BagData.ensureId(bag);
        return bag;
    }

    private static ItemStack ring(int depth) {
        ItemStack stack = new ItemStack(RING);
        RingSettings.setDepth(stack, depth);
        return stack;
    }

    /** A bag in the backpack with one bound ring and the same ring stored inside it. */
    private static ItemStack bagInBackpack(Player player, int boundSlot, ItemStack template) {
        ItemStack bag = newBag();
        NonNullList<ItemStack> contents = emptyStorage();
        contents.set(0, template.copy());
        BagData.writeStorage(bag, contents);
        NonNullList<ItemStack> bindings = emptyBindings();
        bindings.set(boundSlot, template.copy());
        BagData.writeBindings(bag, bindings);
        player.getInventory().clearContent();
        player.getInventory().setItem(20, bag);
        return bag;
    }

    private static ItemStack bagWithRing(int depth) {
        ItemStack bag = newBag();
        NonNullList<ItemStack> contents = emptyStorage();
        contents.set(0, ring(depth));
        BagData.writeStorage(bag, contents);
        return bag;
    }

    private static NonNullList<ItemStack> emptyStorage() {
        return NonNullList.withSize(SIZE, ItemStack.EMPTY);
    }

    private static NonNullList<ItemStack> emptyBindings() {
        return NonNullList.withSize(BagTuning.BINDING_COUNT, ItemStack.EMPTY);
    }

    private static List<ItemStack> snapshot(NonNullList<ItemStack> contents) {
        return contents.stream().map(ItemStack::copy).toList();
    }

    private static boolean unchanged(List<ItemStack> before, NonNullList<ItemStack> after) {
        for (int i = 0; i < before.size(); i++) {
            if (!ItemStack.matches(before.get(i), after.get(i))) return false;
        }
        return true;
    }

    private static int storedCount(ItemStack bag, Item item) {
        NonNullList<ItemStack> contents = emptyStorage();
        BagData.readStorage(bag, contents);
        int total = 0;
        for (ItemStack stack : contents) {
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    private static int findStored(ItemStack bag, ItemStack template) {
        NonNullList<ItemStack> contents = emptyStorage();
        BagData.readStorage(bag, contents);
        return BagContents.findMatch(contents, template);
    }

    private static boolean bindingIs(ItemStack bag, int index, ItemStack template) {
        NonNullList<ItemStack> bindings = emptyBindings();
        BagData.readBindings(bag, bindings);
        return BagRules.matches(template, bindings.get(index));
    }

    private static int carried(Player player, Item item) {
        int total = 0;
        for (ItemStack stack : player.getInventory().items) {
            if (stack.is(item)) total += stack.getCount();
        }
        for (ItemStack stack : player.getInventory().offhand) {
            if (stack.is(item)) total += stack.getCount();
        }
        return total;
    }

    /** Readable key-level difference, so a failure names the tag that changed. */
    private static String diff(CompoundTag expected, CompoundTag actual) {
        java.util.TreeSet<String> keys = new java.util.TreeSet<>();
        keys.addAll(expected.getAllKeys());
        keys.addAll(actual.getAllKeys());
        StringBuilder text = new StringBuilder();
        for (String key : keys) {
            net.minecraft.nbt.Tag left = expected.get(key);
            net.minecraft.nbt.Tag right = actual.get(key);
            boolean same = left == null ? right == null : left.equals(right);
            if (!same) text.append(" [").append(key).append(": ").append(left).append(" -> ").append(right).append(']');
        }
        return text.length() == 0 ? " (no key differs)" : text.toString();
    }

    private BagGameTests() {}
}
