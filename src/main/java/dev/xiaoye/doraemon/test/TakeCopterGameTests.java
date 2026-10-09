package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.takecopter.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class TakeCopterGameTests {
    @GameTest(template = "empty")
    public static void preserveHelmetAndAttachmentData(GameTestHelper helper) {
        ItemStack helmet = new ItemStack(Items.LEATHER_HELMET);
        helmet.setDamageValue(13);
        helmet.setHoverName(Component.literal("保留的头盔"));
        helmet.enchant(Enchantments.ALL_DAMAGE_PROTECTION, 3);
        helmet.setRepairCost(9);
        CompoundTag display = helmet.getOrCreateTagElement("display");
        display.putInt("color", 0x123456);
        ListTag lore = new ListTag(); lore.add(StringTag.valueOf("{\"text\":\"Lore 保留\"}")); display.put("Lore", lore);
        helmet.getOrCreateTag().putString("other_mod:test", "untouched");
        CompoundTag before = helmet.save(new CompoundTag());
        ItemStack copter = GadgetRegistry.TAKE_COPTER.get().getDefaultInstance();
        copter.setHoverName(Component.literal("我的竹蜻蜓"));
        CompoundTag copterBefore = copter.save(new CompoundTag());
        helper.assertTrue(TakeCopterData.install(helmet, copter), "Installation must succeed");
        helper.assertTrue(copter.isEmpty(), "Exactly one attachment must be consumed");
        ItemStack another = GadgetRegistry.TAKE_COPTER.get().getDefaultInstance();
        helper.assertTrue(!TakeCopterData.install(helmet, another) && another.getCount() == 1, "Repeated install must not consume");
        ItemStack reloaded = ItemStack.of(helmet.save(new CompoundTag()));
        helper.assertTrue(TakeCopterData.isInstalled(reloaded), "Save/reload must retain attachment");
        ItemStack recovered = TakeCopterData.uninstall(reloaded);
        helper.assertTrue(before.equals(reloaded.save(new CompoundTag())), "All helmet NBT must survive byte-equivalent round trip");
        helper.assertTrue(copterBefore.equals(recovered.save(new CompoundTag())), "Attachment NBT must survive");
        helper.assertTrue(TakeCopterData.uninstall(reloaded).isEmpty(), "Repeated removal must return nothing");
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void rejectNonHelmets(GameTestHelper helper) {
        for (var item : new net.minecraft.world.item.Item[]{Items.DIAMOND_CHESTPLATE, Items.STONE}) {
            ItemStack target = new ItemStack(item);
            CompoundTag original = target.save(new CompoundTag());
            ItemStack copter = GadgetRegistry.TAKE_COPTER.get().getDefaultInstance();
            helper.assertTrue(!TakeCopterData.install(target, copter) && copter.getCount() == 1
                    && original.equals(target.save(new CompoundTag())), "Invalid target was mutated");
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void armorStandTransactionsConserveItems(GameTestHelper helper) {
        var player = helper.makeMockPlayer();
        player.getAbilities().mayBuild = true;
        player.setShiftKeyDown(true);
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        var stand = new ArmorStand(helper.getLevel(), pos.getX(), pos.getY(), pos.getZ());
        for (boolean creative : new boolean[]{false, true}) {
            player.getAbilities().instabuild = creative;
            for (var type : new net.minecraft.world.item.Item[]{Items.LEATHER_HELMET, Items.CHAINMAIL_HELMET,
                    Items.IRON_HELMET, Items.GOLDEN_HELMET, Items.DIAMOND_HELMET, Items.NETHERITE_HELMET, Items.TURTLE_HELMET}) {
                player.getInventory().clearContent();
                ItemStack helmet = new ItemStack(type);
                stand.setItemSlot(EquipmentSlot.HEAD, helmet);
                for (int cycle = 0; cycle < 3; cycle++) {
                    player.setItemInHand(InteractionHand.MAIN_HAND, GadgetRegistry.TAKE_COPTER.get().getDefaultInstance());
                    var install = new PlayerInteractEvent.EntityInteractSpecific(player, InteractionHand.MAIN_HAND, stand, Vec3.ZERO);
                    TakeCopterInteractions.interactAt(install);
                    helper.assertTrue(install.isCanceled() && player.getMainHandItem().isEmpty() && TakeCopterData.isInstalled(helmet), "Install must consume exactly one and suppress vanilla");
                    var remove = new PlayerInteractEvent.EntityInteract(player, InteractionHand.MAIN_HAND, stand);
                    TakeCopterInteractions.interact(remove);
                    helper.assertTrue(remove.isCanceled() && !TakeCopterData.isInstalled(helmet), "Remove must preserve helmet and suppress vanilla");
                    helper.assertTrue(player.getInventory().countItem(GadgetRegistry.TAKE_COPTER.get()) == 1, "Transaction must conserve one copter in both game modes");
                    helper.assertTrue(stand.getItemBySlot(EquipmentSlot.HEAD) == helmet, "Helmet identity must remain unchanged");
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void placedItemKeepsDataAndHasOneDrop(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        var level = helper.getLevel();
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, GadgetRegistry.TAKE_COPTER_BLOCK.get().defaultBlockState());
        TakeCopterBlockEntity entity = (TakeCopterBlockEntity) level.getBlockEntity(pos);
        ItemStack item = GadgetRegistry.TAKE_COPTER.get().getDefaultInstance();
        item.setHoverName(Component.literal("回收测试"));
        entity.store(item);
        CompoundTag saved = entity.saveWithFullMetadata();
        entity.load(saved);
        var drops = Block.getDrops(level.getBlockState(pos), level, pos, entity);
        helper.assertTrue(drops.size() == 1 && drops.get(0).getCount() == 1 && ItemStack.matches(item, drops.get(0)), "Break must return exactly the stored item");
        level.removeBlock(pos, false);
        helper.assertTrue(level.getBlockEntity(pos) == null, "Recovery must remove the stored state");
        helper.succeed();
    }
}
