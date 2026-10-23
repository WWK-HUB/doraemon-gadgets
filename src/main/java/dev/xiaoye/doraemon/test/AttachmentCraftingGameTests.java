package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.bag.*;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.stonehat.StoneHatInteractions;
import dev.xiaoye.doraemon.takecopter.TakeCopterInteractions;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandlerModifiable;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AttachmentCraftingGameTests {
    private static CraftingRecipe recipe(GameTestHelper h, String name) {
        return (CraftingRecipe)h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, name)).orElseThrow();
    }
    private static TransientCraftingContainer grid(GameTestHelper h, int width) {
        return new TransientCraftingContainer(new CraftingMenu(1, h.makeMockPlayer().getInventory()), width, width);
    }
    private static CompoundTag saved(ItemStack stack) { return stack.save(new CompoundTag()); }
    private static ItemStack copter() {
        var stack = new ItemStack(GadgetRegistry.TAKE_COPTER.get()); stack.setDamageValue(417);
        stack.setHoverName(Component.literal("Worn original copter")); stack.getOrCreateTag().putInt("foreign:setting", 29); return stack;
    }
    private static ItemStack hat() {
        var stack = new ItemStack(GadgetRegistry.STONE_HAT.get()); stack.setDamageValue(61);
        stack.enchant(Enchantments.UNBREAKING, 2); return stack;
    }
    private static ItemStack bag() {
        var bag = new ItemStack(GadgetRegistry.BAG.get()); BagData.ensureId(bag);
        bag.setHoverName(Component.literal("Original filled bag")); bag.getOrCreateTag().putString("foreign:setting", "kept");
        var storage = NonNullList.withSize(BagTuning.STORAGE_SIZE, ItemStack.EMPTY);
        storage.set(0, copter()); storage.set(107, new ItemStack(Items.DIAMOND, 37)); BagData.writeStorage(bag, storage);
        var bindings = NonNullList.withSize(BagTuning.BINDING_COUNT, ItemStack.EMPTY);
        bindings.set(0, copter()); BagData.writeBindings(bag, bindings); return bag;
    }
    private static CraftingMenu table(GameTestHelper h, ServerPlayer p) {
        BlockPos pos = h.absolutePos(new BlockPos(1, 1, 1)); h.getLevel().setBlockAndUpdate(pos, Blocks.CRAFTING_TABLE.defaultBlockState());
        var menu = new CraftingMenu(1, p.getInventory(), ContainerLevelAccess.create(h.getLevel(), pos)); p.containerMenu = menu; return menu;
    }
    private static ItemStack take(CraftingMenu menu, ServerPlayer p) {
        ItemStack result = menu.getSlot(0).remove(1); menu.getSlot(0).onTake(p, result); return result;
    }

    @GameTest(template="empty", batch="equipment")
    public static void bothAttachmentsInstallTogetherInEitherGridAndPlacementOrder(GameTestHelper h) {
        for (int width : new int[]{2, 3}) for (boolean reverse : new boolean[]{false, true}) {
            var grid = grid(h, width); ItemStack helmet = new ItemStack(Items.DIAMOND_HELMET); helmet.setDamageValue(43);
            helmet.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 3); var original = saved(helmet);
            ItemStack a = copter(), b = hat(); var sa = saved(a); var sb = saved(b);
            grid.setItem(width * width - 1, helmet); grid.setItem(0, reverse ? b : a); grid.setItem(1, reverse ? a : b);
            var matches = h.getLevel().getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid, h.getLevel());
            h.assertTrue(matches.size() == 1, "Simultaneous install must have one unambiguous recipe");
            ItemStack combined = ItemStack.EMPTY;
            for (int i = 0; i < 20; i++) combined = matches.get(0).assemble(grid, h.getLevel().registryAccess());
            h.assertTrue(sa.equals(saved(a)) && sb.equals(saved(b)) && original.equals(saved(helmet)), "Preview consumed or rewrote inputs");
            h.assertTrue(HeadAttachments.has(combined, HeadAttachments.Type.TAKE_COPTER) && HeadAttachments.has(combined, HeadAttachments.Type.STONE_HAT), "A simultaneous attachment was lost");
            h.assertTrue(HeadAttachments.last(combined) == (reverse ? HeadAttachments.Type.TAKE_COPTER : HeadAttachments.Type.STONE_HAT), "Grid install order must be deterministic");
            h.assertTrue(sa.equals(saved(HeadAttachments.remove(combined, HeadAttachments.Type.TAKE_COPTER)))
                    && sb.equals(saved(HeadAttachments.remove(combined, HeadAttachments.Type.STONE_HAT))) && original.equals(saved(combined)), "Dual install reset durability, enchantments or host data");
        }
        h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void stagedInstallationAndToollessReverseRemovalPreserveBothWornItems(GameTestHelper h) {
        for (boolean reverse : new boolean[]{false, true}) {
            var grid = grid(h, 2); ItemStack head = new ItemStack(Items.IRON_HELMET); var original = saved(head);
            ItemStack first = reverse ? hat() : copter(), second = reverse ? copter() : hat();
            for (ItemStack addon : new ItemStack[]{first, second}) {
                grid.clearContent(); grid.setItem(2, head); grid.setItem(1, addon);
                head = recipe(h, "head_attachment_install").assemble(grid, h.getLevel().registryAccess());
            }
            for (ItemStack expected : new ItemStack[]{second, first}) {
                grid.clearContent(); grid.setItem(3, head); var remove = recipe(h, "head_attachment_remove");
                h.assertTrue(remove.matches(grid, h.getLevel()), "Helmet-only removal must match in 2x2");
                h.assertTrue(saved(expected).equals(saved(remove.getRemainingItems(grid).get(3))), "Removal must return the actual worn attachment in reverse order");
                head = remove.assemble(grid, h.getLevel().registryAccess());
            }
            h.assertTrue(original.equals(saved(head)), "Two removals did not restore the original helmet");
            grid.setItem(3, head); h.assertTrue(!recipe(h, "head_attachment_remove").matches(grid, h.getLevel()), "Bare helmet must not keep crafting attachments");
        }
        h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void duplicateAndMixedInvalidHeadInputsRefuseTheWholeRecipe(GameTestHelper h) {
        var grid = grid(h, 3); var head = new ItemStack(Items.IRON_HELMET); HeadAttachments.install(head, copter());
        var before = saved(head); grid.setItem(0, head); grid.setItem(1, copter()); grid.setItem(2, hat());
        var install = recipe(h, "head_attachment_install");
        h.assertTrue(!install.matches(grid, h.getLevel()) && install.assemble(grid, h.getLevel().registryAccess()).isEmpty()
                && before.equals(saved(head)), "Duplicate plus valid attachment must not partially install");
        grid.setItem(0, new ItemStack(Items.IRON_HELMET)); grid.setItem(2, copter());
        h.assertTrue(!install.matches(grid, h.getLevel()), "Two copters in separate slots must be refused");
        grid.setItem(0, hat()); grid.setItem(2, ItemStack.EMPTY);
        h.assertTrue(!install.matches(grid, h.getLevel()), "Gadgets cannot act as base helmets"); h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void bagCraftingPreservesOriginalIdentityStorageCapabilitiesAndHost(GameTestHelper h) {
        for (int width : new int[]{2, 3}) {
            ItemStack chest = new ItemStack(CompatTestContent.CAP_CHEST.get()); chest.setDamageValue(81);
            chest.setHoverName(Component.literal("Foreign chest")); chest.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 3);
            chest.getOrCreateTag().putString("foreign:ability", "active");
            var cap = (IItemHandlerModifiable)chest.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
            cap.setStackInSlot(1, new ItemStack(Items.EMERALD, 7));
            ItemStack bag = bag(); var original = saved(chest); var bagBefore = saved(bag);
            var grid = grid(h, width); grid.setItem(width * width - 1, chest); grid.setItem(0, bag);
            var install = recipe(h, "bag_attachment_install"); h.assertTrue(install.matches(grid, h.getLevel()), "Foreign chest slot not supported");
            ItemStack combined = install.assemble(grid, h.getLevel().registryAccess());
            h.assertTrue(original.equals(saved(chest)) && bagBefore.equals(saved(bag)), "Bag preview mutated originals");
            combined = ItemStack.of(saved(combined)); grid.clearContent(); grid.setItem(1, combined);
            h.assertTrue(bagBefore.equals(saved(recipe(h, "bag_attachment_remove").getRemainingItems(grid).get(1))), "Returned bag lost identity or contents");
            h.assertTrue(original.equals(saved(recipe(h, "bag_attachment_remove").assemble(grid, h.getLevel().registryAccess()))), "Foreign chest lost NBT or ForgeCaps");
        }
        h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void duplicateAndCorruptBagPayloadsAreNotConsumedOrOverwritten(GameTestHelper h) {
        var grid = grid(h, 2); var chest = new ItemStack(Items.IRON_CHESTPLATE); BagData.install(chest, bag());
        grid.setItem(0, chest); grid.setItem(1, bag()); var before = saved(chest);
        h.assertTrue(!recipe(h, "bag_attachment_install").matches(grid, h.getLevel()) && before.equals(saved(chest)), "Duplicate bag install matched");
        for (boolean wrongType : new boolean[]{false, true}) {
            chest = new ItemStack(Items.IRON_CHESTPLATE);
            if (wrongType) chest.getOrCreateTag().put(BagData.INSTALLED_KEY, saved(copter()));
            else chest.getOrCreateTag().putString(BagData.INSTALLED_KEY, "unknown-format");
            before = saved(chest); grid.setItem(0, chest);
            h.assertTrue(!BagData.install(chest, bag()) && BagData.uninstall(chest).isEmpty() && before.equals(saved(chest))
                    && !recipe(h, "bag_attachment_install").matches(grid, h.getLevel()), "Unknown bag payload changed");
        }
        h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void actualShiftCraftingConsumesEachAttachmentOnlyOnce(GameTestHelper h) {
        var p = CompatGameTests.player(h); var menu = table(h, p);
        menu.getSlot(1).set(new ItemStack(Items.IRON_HELMET)); menu.getSlot(2).set(copter()); menu.getSlot(9).set(hat());
        h.assertTrue(!menu.quickMoveStack(p, 0).isEmpty(), "Shift crafting a dual helmet failed");
        h.assertTrue(p.getInventory().countItem(Items.IRON_HELMET) == 1 && menu.getSlot(1).getItem().isEmpty()
                && menu.getSlot(2).getItem().isEmpty() && menu.getSlot(9).getItem().isEmpty() && !menu.getSlot(0).hasItem(), "Shift craft duplicated or retained inputs");
        h.assertTrue(menu.quickMoveStack(p, 0).isEmpty(), "Repeated Shift click created another helmet");
        p.containerMenu = p.inventoryMenu; h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void fullInventoryBlocksShiftRemovalButCursorTakeKeepsBagInGrid(GameTestHelper h) {
        var p = CompatGameTests.player(h); var menu = table(h, p); ItemStack bag = bag(); var originalBag = saved(bag);
        var chest = new ItemStack(Items.IRON_CHESTPLATE); chest.setDamageValue(57); var originalChest = saved(chest); BagData.install(chest, bag);
        for (int i = 0; i < p.getInventory().items.size(); i++) p.getInventory().setItem(i, new ItemStack(Items.STONE, 64));
        menu.getSlot(4).set(chest); var input = saved(chest);
        h.assertTrue(menu.quickMoveStack(p, 0).isEmpty() && input.equals(saved(menu.getSlot(4).getItem())), "Blocked Shift click changed the input");
        ItemStack result = take(menu, p);
        h.assertTrue(originalChest.equals(saved(result)) && originalBag.equals(saved(menu.getSlot(4).getItem())) && !menu.getSlot(0).hasItem(), "Cursor take lost or cloned a filled bag");
        menu.removed(p);
        var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3), e -> e.getItem().is(GadgetRegistry.BAG.get()));
        h.assertTrue(drops.size() == 1 && originalBag.equals(saved(drops.get(0).getItem())), "Closing a full inventory must preserve one original bag as a vanilla drop");
        drops.forEach(ItemEntity::discard); p.containerMenu = p.inventoryMenu; h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void inventoryTwoByTwoMenuRemovalWorksWithUnwornShears(GameTestHelper h) {
        var p = CompatGameTests.player(h); var menu = p.inventoryMenu;
        var helmet = new ItemStack(Items.DIAMOND_HELMET); var original = saved(helmet); HeadAttachments.install(helmet, copter());
        var shears = new ItemStack(Items.SHEARS); shears.setDamageValue(shears.getMaxDamage() - 1); var originalTool = saved(shears);
        menu.getSlot(1).set(helmet); menu.getSlot(4).set(shears);
        h.assertTrue(!menu.quickMoveStack(p, 0).isEmpty(), "2x2 native inventory Shift removal failed");
        h.assertTrue(saved(copter()).equals(saved(menu.getSlot(1).getItem())) && originalTool.equals(saved(menu.getSlot(4).getItem())), "2x2 removal lost attachment or damaged shears");
        var restored = p.getInventory().items.stream().filter(s -> s.is(Items.DIAMOND_HELMET)).findFirst().orElseThrow();
        h.assertTrue(original.equals(saved(restored)), "2x2 result changed helmet data"); h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void installedBagQuickSlotsRemainIsolatedFromAnotherCarriedBag(GameTestHelper h) {
        var p = CompatGameTests.player(h); var grid = grid(h, 2); var first = bag(); var second = bag(); var secondBefore = saved(second);
        grid.setItem(0, new ItemStack(Items.IRON_CHESTPLATE)); grid.setItem(3, first);
        var combined = recipe(h, "bag_attachment_install").assemble(grid, h.getLevel().registryAccess());
        p.setItemSlot(EquipmentSlot.CHEST, combined); p.getInventory().setItem(20, second);
        BagQuickSlots.use(p, 1); h.assertTrue(saved(copter()).equals(saved(p.getMainHandItem())), "Crafted chest bag cannot supply existing shortcuts");
        BagQuickSlots.use(p, 1); h.assertTrue(p.getMainHandItem().isEmpty() && secondBefore.equals(saved(second)), "Bag sources mixed or shortcut did not return");
        h.assertTrue(saved(first).equals(saved(BagData.uninstall(combined))), "Shortcut round trip changed the original installed bag");
        BagState.forget(p.getUUID()); h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void craftingAndArmorStandEntrypointsShareOriginalHeadAndBagData(GameTestHelper h) {
        var p = CompatGameTests.player(h); p.setShiftKeyDown(true);
        var stand = new ArmorStand(h.getLevel(), p.getX(), p.getY(), p.getZ());
        var grid = grid(h, 2); grid.setItem(0, new ItemStack(Items.IRON_HELMET)); grid.setItem(1, copter());
        var head = recipe(h, "head_attachment_install").assemble(grid, h.getLevel().registryAccess()); stand.setItemSlot(EquipmentSlot.HEAD, head);
        p.setItemInHand(InteractionHand.MAIN_HAND, hat());
        StoneHatInteractions.interactAt(new PlayerInteractEvent.EntityInteractSpecific(p, InteractionHand.MAIN_HAND, stand, Vec3.ZERO));
        grid.clearContent(); grid.setItem(0, head);
        h.assertTrue(saved(hat()).equals(saved(recipe(h, "head_attachment_remove").getRemainingItems(grid).get(0))), "Crafting did not recognize the armor stand's last-installed hat");
        head = recipe(h, "head_attachment_remove").assemble(grid, h.getLevel().registryAccess()); stand.setItemSlot(EquipmentSlot.HEAD, head);
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        TakeCopterInteractions.interact(new PlayerInteractEvent.EntityInteract(p, InteractionHand.MAIN_HAND, stand));
        h.assertTrue(!HeadAttachments.has(head, HeadAttachments.Type.TAKE_COPTER) && p.getInventory().items.stream().anyMatch(s -> saved(copter()).equals(saved(s))), "Armor stand did not recover the crafted original copter");
        ItemStack originalBag = bag(); var expected = saved(originalBag); stand.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        p.setItemInHand(InteractionHand.MAIN_HAND, originalBag);
        BagInteractions.interactAt(new PlayerInteractEvent.EntityInteractSpecific(p, InteractionHand.MAIN_HAND, stand, Vec3.ZERO));
        grid.clearContent(); grid.setItem(0, stand.getItemBySlot(EquipmentSlot.CHEST));
        h.assertTrue(expected.equals(saved(recipe(h, "bag_attachment_remove").getRemainingItems(grid).get(0))), "Craft removal did not return the stand-installed original bag");
        var restored = recipe(h, "bag_attachment_remove").assemble(grid, h.getLevel().registryAccess());
        grid.setItem(0, restored); grid.setItem(1, ItemStack.of(expected));
        stand.setItemSlot(EquipmentSlot.CHEST, recipe(h, "bag_attachment_install").assemble(grid, h.getLevel().registryAccess()));
        p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        BagInteractions.interact(new PlayerInteractEvent.EntityInteract(p, InteractionHand.MAIN_HAND, stand));
        h.assertTrue(!BagData.hasInstalledBag(stand.getItemBySlot(EquipmentSlot.CHEST)) && p.getInventory().items.stream().anyMatch(s -> expected.equals(saved(s))), "Armor stand could not remove the craft-installed original bag");
        h.succeed();
    }
    @GameTest(template="empty", batch="equipment")
    public static void sequentialPlayersCannotBothRecoverTheSameStandBag(GameTestHelper h) {
        var p = CompatGameTests.player(h); var q = CompatGameTests.player(h); p.setShiftKeyDown(true); q.setShiftKeyDown(true);
        var stand = new ArmorStand(h.getLevel(), p.getX(), p.getY(), p.getZ());
        var chest = new ItemStack(Items.IRON_CHESTPLATE); var bag = bag(); var before = saved(bag); BagData.install(chest, bag);
        stand.setItemSlot(EquipmentSlot.CHEST, chest);
        BagInteractions.interact(new PlayerInteractEvent.EntityInteract(p, InteractionHand.MAIN_HAND, stand));
        BagInteractions.interact(new PlayerInteractEvent.EntityInteract(q, InteractionHand.MAIN_HAND, stand));
        long copies = java.util.stream.Stream.concat(p.getInventory().items.stream(), q.getInventory().items.stream())
                .filter(s -> before.equals(saved(s))).count();
        h.assertTrue(copies == 1 && !BagData.hasInstalledBag(chest), "Two serialized player requests recovered the same bag twice"); h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void droppedAndRecoveredEquipmentKeepsBothAttachmentsAndFilledBag(GameTestHelper h) {
        var p = CompatGameTests.player(h);
        var head = new ItemStack(Items.DIAMOND_HELMET); HeadAttachments.install(head, copter()); HeadAttachments.install(head, hat());
        var chest = new ItemStack(Items.IRON_CHESTPLATE); BagData.install(chest, bag());
        head.setHoverName(Component.literal("Attachment drop test head")); chest.setHoverName(Component.literal("Attachment drop test chest"));
        var headBefore = saved(head); var chestBefore = saved(chest);
        p.setItemSlot(EquipmentSlot.HEAD, head); p.setItemSlot(EquipmentSlot.CHEST, chest); p.getInventory().dropAll();
        var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, p.getBoundingBox().inflate(3),
                e -> headBefore.equals(saved(e.getItem())) || chestBefore.equals(saved(e.getItem())));
        h.assertTrue(drops.size() == 2 && p.getItemBySlot(EquipmentSlot.HEAD).isEmpty() && p.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), "Equipment drops did not conserve original stacks");
        for (var drop : drops) { ItemStack recovered = ItemStack.of(saved(drop.getItem())); h.assertTrue(p.getInventory().add(recovered), "Recovering dropped equipment failed"); drop.discard(); }
        h.assertTrue(p.getInventory().items.stream().anyMatch(s -> headBefore.equals(saved(s)))
                && p.getInventory().items.stream().anyMatch(s -> chestBefore.equals(saved(s))), "Drop/save/load/recovery changed equipped attachment data"); h.succeed();
    }
    private AttachmentCraftingGameTests() {}
}
