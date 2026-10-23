package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.equipment.GadgetEquipment;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import dev.xiaoye.doraemon.equipment.HeadAttachmentRecipe;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.stonehat.StoneHatState;
import dev.xiaoye.doraemon.takecopter.TakeCopterData;
import dev.xiaoye.doraemon.takecopter.FlightConditions;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.items.IItemHandlerModifiable;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EquipmentGameTests {
    private static HeadAttachmentRecipe recipe(GameTestHelper h, boolean remove) {
        return (HeadAttachmentRecipe)h.getLevel().getRecipeManager().byKey(ResourceLocation.fromNamespaceAndPath(
                DoraemonGadgets.MOD_ID, remove ? "head_attachment_remove" : "head_attachment_install")).orElseThrow();
    }

    @GameTest(template="empty", batch="equipment")
    public static void headCraftingPreservesCapabilitiesAndAttributes(GameTestHelper h) {
        ItemStack helmet = new ItemStack(CompatTestContent.CAP_HEAD.get());
        helmet.setDamageValue(51);
        helmet.setHoverName(Component.literal("Foreign powered helmet"));
        helmet.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 3);
        helmet.getOrCreateTag().putString("foreign:ability", "powered");
        var handler = (IItemHandlerModifiable)helmet.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
        handler.setStackInSlot(0, new ItemStack(Items.DIAMOND, 7));
        CompoundTag original = helmet.save(new CompoundTag());
        var attributes = helmet.getAttributeModifiers(EquipmentSlot.HEAD);
        var grid = new TransientCraftingContainer(new CraftingMenu(1,h.makeMockPlayer().getInventory()),3,3);
        ItemStack copter = new ItemStack(GadgetRegistry.TAKE_COPTER.get());
        copter.setHoverName(Component.literal("Custom copter"));
        copter.getOrCreateTag().putString("foreign:attachment", "kept");
        CompoundTag copterData = copter.save(new CompoundTag());
        grid.setItem(0, helmet); grid.setItem(8, copter);
        var install = recipe(h,false);
        h.assertTrue(install.matches(grid,h.getLevel()),"Foreign Forge HEAD equipment must match the real recipe");
        ItemStack combined = install.assemble(grid,h.getLevel().registryAccess());
        h.assertTrue(original.equals(helmet.save(new CompoundTag())) && copterData.equals(copter.save(new CompoundTag())),
                "Recipe preview must not mutate either input");
        h.assertTrue(combined.is(helmet.getItem()) && combined.getAttributeModifiers(EquipmentSlot.HEAD).equals(attributes),
                "Original item and armor modifiers must survive");
        h.assertTrue(HeadAttachments.install(combined,new ItemStack(GadgetRegistry.STONE_HAT.get())),"Second attachment rejected");
        ItemStack loaded = ItemStack.of(combined.save(new CompoundTag()));
        var restored = loaded.getCapability(ForgeCapabilities.ITEM_HANDLER).orElseThrow(IllegalStateException::new);
        h.assertTrue(restored.getStackInSlot(0).getCount()==7,"Foreign capability state lost");
        h.assertTrue(HeadAttachments.last(loaded)==HeadAttachments.Type.STONE_HAT,"Install order lost on reload");
        HeadAttachments.remove(loaded,HeadAttachments.last(loaded));
        h.assertTrue(copterData.equals(HeadAttachments.remove(loaded,HeadAttachments.last(loaded)).save(new CompoundTag())),
                "Attachment ItemStack data lost");
        h.assertTrue(original.equals(loaded.save(new CompoundTag())),"Helmet must round-trip byte-for-byte NBT/ForgeCaps");
        h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void legacyHeadAttachmentsMigrateWithoutLosingItems(GameTestHelper h) {
        ItemStack helmet = new ItemStack(Items.NETHERITE_HELMET);
        helmet.setDamageValue(27);
        CompoundTag original = helmet.save(new CompoundTag());
        ItemStack copter = new ItemStack(GadgetRegistry.TAKE_COPTER.get());
        copter.setHoverName(Component.literal("Legacy copter"));
        helmet.getOrCreateTag().put(TakeCopterData.KEY,copter.save(new CompoundTag()));
        h.assertTrue(TakeCopterData.isInstalled(helmet),"Legacy copter not recognized");
        CompoundTag beforeRead = helmet.save(new CompoundTag());
        HeadAttachments.get(helmet,HeadAttachments.Type.TAKE_COPTER);
        h.assertTrue(beforeRead.equals(helmet.save(new CompoundTag())),"Reading must never mutate a legacy save");
        h.assertTrue(StoneHatState.install(helmet,new ItemStack(GadgetRegistry.STONE_HAT.get())),"Legacy migration rejected new hat");
        h.assertTrue(!helmet.getTag().contains(TakeCopterData.KEY) && HeadAttachments.last(helmet)==HeadAttachments.Type.STONE_HAT,
                "Migrated data duplicates old key or loses install order");
        StoneHatState.uninstall(helmet);
        h.assertTrue(copter.save(new CompoundTag()).equals(TakeCopterData.uninstall(helmet).save(new CompoundTag())),"Legacy item lost");
        h.assertTrue(original.equals(helmet.save(new CompoundTag())),"Migration changed helmet data");
        helmet.getOrCreateTag().put(StoneHatState.KEY,new ItemStack(GadgetRegistry.STONE_HAT.get()).save(new CompoundTag()));
        helmet.getOrCreateTag().put(TakeCopterData.KEY,copter.save(new CompoundTag()));
        h.assertTrue(HeadAttachments.last(helmet)==HeadAttachments.Type.TAKE_COPTER,"Legacy two-attachment fallback order changed");
        TakeCopterData.uninstall(helmet); StoneHatState.uninstall(helmet);
        h.assertTrue(original.equals(helmet.save(new CompoundTag())),"Two legacy items did not cleanly round-trip");
        h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void invalidHeadDataAndDuplicateRecipesRefuseConsumption(GameTestHelper h) {
        var grid = new TransientCraftingContainer(new CraftingMenu(1,h.makeMockPlayer().getInventory()),2,2);
        var install = recipe(h,false);
        for (ItemStack target : new ItemStack[]{new ItemStack(Items.DIAMOND_CHESTPLATE),new ItemStack(CompatTestContent.NONSTANDARD_HEAD.get())}) {
            grid.setItem(0,target);grid.setItem(1,new ItemStack(GadgetRegistry.TAKE_COPTER.get()));
            h.assertTrue(!install.matches(grid,h.getLevel()),"Non-HEAD equipment accepted");
        }
        ItemStack head = new ItemStack(Items.DIAMOND_HELMET);
        CompoundTag unsupported = new CompoundTag();unsupported.putInt("version",99);
        head.getOrCreateTag().put(HeadAttachments.KEY,unsupported);
        CompoundTag before = head.save(new CompoundTag());
        ItemStack copter = new ItemStack(GadgetRegistry.TAKE_COPTER.get());
        h.assertTrue(!TakeCopterData.install(head,copter) && copter.getCount()==1
                && before.equals(head.save(new CompoundTag())),"Unknown data overwritten or item consumed");
        head.removeTagKey(HeadAttachments.KEY);
        h.assertTrue(TakeCopterData.install(head,copter),"Valid helmet rejected");
        grid.setItem(0,head);grid.setItem(1,new ItemStack(GadgetRegistry.TAKE_COPTER.get()));
        h.assertTrue(!install.matches(grid,h.getLevel()) && install.assemble(grid,h.getLevel().registryAccess()).isEmpty(),
                "Duplicate attachment recipe must produce nothing");
        grid.setItem(1,new ItemStack(GadgetRegistry.STONE_HAT.get()));grid.setItem(2,new ItemStack(Items.STONE));
        h.assertTrue(!install.matches(grid,h.getLevel()),"Extra ingredient accepted");
        h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void craftingTableShearsReturnOneAttachmentAndKeepHelmet(GameTestHelper h) {
        var player = CompatGameTests.player(h);
        BlockPos pos = h.absolutePos(new BlockPos(1,1,1));
        h.getLevel().setBlockAndUpdate(pos,Blocks.CRAFTING_TABLE.defaultBlockState());
        var menu = new CraftingMenu(1,player.getInventory(),ContainerLevelAccess.create(h.getLevel(),pos));
        player.containerMenu=menu;
        ItemStack helmet=new ItemStack(Items.DIAMOND_HELMET);
        helmet.setDamageValue(39);helmet.setHoverName(Component.literal("Retained helmet"));
        CompoundTag original=helmet.save(new CompoundTag());
        TakeCopterData.install(helmet,new ItemStack(GadgetRegistry.TAKE_COPTER.get()));
        StoneHatState.install(helmet,new ItemStack(GadgetRegistry.STONE_HAT.get()));
        ItemStack shears=new ItemStack(Items.SHEARS);shears.setDamageValue(17);
        menu.slots.get(1).set(helmet);menu.slots.get(2).set(shears);
        h.assertTrue(menu.slots.get(0).hasItem(),"Real crafting menu must resolve removal serializer");
        // A full inventory blocks shift-clicking the result without consuming input items.
        for(int i=0;i<player.getInventory().items.size();i++)player.getInventory().items.set(i,new ItemStack(Items.STONE,64));
        h.assertTrue(menu.quickMoveStack(player,0).isEmpty() && StoneHatState.isInstalled(menu.slots.get(1).getItem()),
                "Full-inventory shift-click consumed the helmet");
        ItemStack first=menu.slots.get(0).remove(1);menu.slots.get(0).onTake(player,first);
        h.assertTrue(first.is(Items.DIAMOND_HELMET) && TakeCopterData.isInstalled(first) && !StoneHatState.isInstalled(first),
                "Last-installed hat must be removed while copter stays");
        h.assertTrue(menu.slots.get(1).getItem().is(GadgetRegistry.STONE_HAT.get()) && menu.slots.get(1).getItem().getCount()==1,
                "Hat must remain in the emptied helmet input slot even with a full inventory");
        h.assertTrue(menu.slots.get(2).getItem().is(Items.SHEARS) && menu.slots.get(2).getItem().getDamageValue()==17,
                "Shears must return without wear");
        menu.slots.get(1).set(first);
        ItemStack second=menu.slots.get(0).remove(1);menu.slots.get(0).onTake(player,second);
        h.assertTrue(original.equals(second.save(new CompoundTag())) && menu.slots.get(1).getItem().is(GadgetRegistry.TAKE_COPTER.get()),
                "Second removal must return original helmet and one copter");
        player.containerMenu=player.inventoryMenu;
        h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void craftingInstallConsumesOneAndBrokenShearsLoseNoAttachment(GameTestHelper h) {
        var player=CompatGameTests.player(h);
        BlockPos pos=h.absolutePos(new BlockPos(1,1,1));
        h.getLevel().setBlockAndUpdate(pos,Blocks.CRAFTING_TABLE.defaultBlockState());
        var menu=new CraftingMenu(1,player.getInventory(),ContainerLevelAccess.create(h.getLevel(),pos));
        player.containerMenu=menu;
        ItemStack helmet=new ItemStack(Items.IRON_HELMET);CompoundTag original=helmet.save(new CompoundTag());
        menu.slots.get(1).set(helmet);menu.slots.get(2).set(new ItemStack(GadgetRegistry.TAKE_COPTER.get(),2));
        ItemStack installed=menu.slots.get(0).remove(1);menu.slots.get(0).onTake(player,installed);
        h.assertTrue(TakeCopterData.isInstalled(installed) && menu.slots.get(1).getItem().isEmpty()
                && menu.slots.get(2).getItem().is(GadgetRegistry.TAKE_COPTER.get()) && menu.slots.get(2).getItem().getCount()==1,
                "Crafting installation must consume precisely one helmet and one copter");
        ItemStack shears=new ItemStack(Items.SHEARS);shears.setDamageValue(shears.getMaxDamage()-1);
        int originalToolDamage = shears.getDamageValue();
        menu.slots.get(1).set(installed);menu.slots.get(2).set(shears);
        ItemStack restored=menu.slots.get(0).remove(1);menu.slots.get(0).onTake(player,restored);
        h.assertTrue(original.equals(restored.save(new CompoundTag())) && menu.slots.get(1).getItem().is(GadgetRegistry.TAKE_COPTER.get())
                && menu.slots.get(2).getItem().getDamageValue()==originalToolDamage,"Removal must preserve even nearly broken shears");
        player.containerMenu=player.inventoryMenu;h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void wornHeadSourcesUpdateAfterRemovalAndReload(GameTestHelper h) {
        var player=CompatGameTests.player(h);
        ItemStack helmet=new ItemStack(CompatTestContent.HEAD.get());
        TakeCopterData.install(helmet,new ItemStack(GadgetRegistry.TAKE_COPTER.get()));
        StoneHatState.install(helmet,new ItemStack(GadgetRegistry.STONE_HAT.get()));
        player.setItemSlot(EquipmentSlot.HEAD,ItemStack.of(helmet.save(new CompoundTag())));
        h.assertTrue(FlightConditions.canThrust(player) && StoneHatState.isIgnored(player),"Reloaded attachments did not enable existing effects");
        h.assertTrue(GadgetEquipment.head(player,HeadAttachments.Type.TAKE_COPTER).source()==GadgetEquipment.Source.ATTACHMENT,
                "Unified source is incorrect");
        TakeCopterData.uninstall(player.getItemBySlot(EquipmentSlot.HEAD));
        h.assertTrue(!FlightConditions.canThrust(player) && StoneHatState.isActive(player),"Removing one attachment did not update independently");
        player.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);
        h.assertTrue(!StoneHatState.isActive(player) && GadgetEquipment.head(player,HeadAttachments.Type.STONE_HAT)==null,
                "Removed helmet remained active");
        StoneHatState.clear(player);h.succeed();
    }

    @GameTest(template="empty", batch="equipment")
    public static void installedThirdPartyHelmetsRoundTrip(GameTestHelper h) {
        if(!net.minecraftforge.fml.ModList.get().isLoaded("toughasnails")){h.succeed();return;}
        for(String id:new String[]{"toughasnails:wool_helmet","toughasnails:leaf_helmet"}) {
            var item=net.minecraftforge.registries.ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(id));
            h.assertTrue(item!=null && item!=Items.AIR,"Installed mod did not register "+id);
            ItemStack head=new ItemStack(item);head.setDamageValue(13);head.setHoverName(Component.literal("Third-party helmet"));
            head.enchant(Enchantments.ALL_DAMAGE_PROTECTION,2);head.getOrCreateTag().putString("foreign:custom","preserved");
            CompoundTag before=head.save(new CompoundTag());
            var attributes=head.getAttributeModifiers(EquipmentSlot.HEAD);
            var grid=new TransientCraftingContainer(new CraftingMenu(1,h.makeMockPlayer().getInventory()),2,2);
            for(var type:new HeadAttachments.Type[]{HeadAttachments.Type.TAKE_COPTER,HeadAttachments.Type.STONE_HAT}) {
                grid.setItem(0,head);grid.setItem(1,new ItemStack(type.item()));
                h.assertTrue(recipe(h,false).matches(grid,h.getLevel()),id+" rejected "+type.id+" recipe");
                head=recipe(h,false).assemble(grid,h.getLevel().registryAccess());
            }
            head=ItemStack.of(head.save(new CompoundTag()));
            h.assertTrue(attributes.equals(head.getAttributeModifiers(EquipmentSlot.HEAD)),id+" lost armor modifiers");
            for(var type:new HeadAttachments.Type[]{HeadAttachments.Type.STONE_HAT,HeadAttachments.Type.TAKE_COPTER}) {
                grid.setItem(0,head);grid.setItem(1,new ItemStack(Items.SHEARS));
                h.assertTrue(recipe(h,true).matches(grid,h.getLevel()),id+" rejected removal recipe");
                h.assertTrue(recipe(h,true).getRemainingItems(grid).get(0).is(type.item()),id+" returned wrong attachment");
                head=recipe(h,true).assemble(grid,h.getLevel().registryAccess());
            }
            h.assertTrue(before.equals(head.save(new CompoundTag())),id+" lost item data");
        }
        h.succeed();
    }
    private EquipmentGameTests() {}
}
