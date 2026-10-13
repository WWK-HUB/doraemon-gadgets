package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.bag.BagData;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import java.util.List;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DoraemonOutfitGameTests {
    private static List<ArmorItem> pieces() {
        return List.of(GadgetRegistry.DORAEMON_HOOD.get(), GadgetRegistry.DORAEMON_CHESTPLATE.get(),
                GadgetRegistry.DORAEMON_LEGGINGS.get(), GadgetRegistry.DORAEMON_BOOTS.get());
    }
    @GameTest(template = "empty")
    public static void allFourPiecesHaveExactVanillaIronMechanics(GameTestHelper h) {
        Item[] iron = {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS};
        int[] defense = {2, 6, 5, 2}; int[] durability = {165, 240, 225, 195};
        for (int i = 0; i < 4; i++) {
            ArmorItem piece = pieces().get(i); ItemStack stack = new ItemStack(piece);
            h.assertTrue(piece.getMaterial() == ArmorMaterials.IRON && piece.getDefense() == defense[i]
                            && stack.getMaxDamage() == durability[i] && piece.getToughness() == 0
                            && piece.getEnchantmentValue() == iron[i].getEnchantmentValue(), "Iron properties differ for piece " + i);
            h.assertTrue(piece.getDefaultAttributeModifiers(piece.getEquipmentSlot()).equals(iron[i].getDefaultAttributeModifiers(piece.getEquipmentSlot())),
                    "Armor must have only the original iron attributes");
            h.assertTrue(piece.isValidRepairItem(stack, new ItemStack(Items.IRON_INGOT)) && !piece.isValidRepairItem(stack, new ItemStack(Items.BLUE_WOOL)),
                    "Repair must use iron ingots");
        }
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void allFourSurvivalRecipesMatchIndependentSlotsWithoutConflicts(GameTestHelper h) {
        Item A = Items.AIR, B = Items.BLUE_WOOL, W = Items.WHITE_WOOL, I = Items.IRON_INGOT;
        Item[][] cells = {{B,I,B,W,A,W,A,A,A}, {B,A,B,I,Items.RED_DYE,I,W,Items.GOLD_NUGGET,W},
                {B,I,B,B,A,B,B,A,B}, {W,A,W,I,A,I,A,A,A}};
        for (int n = 0; n < 4; n++) {
            var grid = new TransientCraftingContainer(new CraftingMenu(1, h.makeMockPlayer().getInventory()), 3, 3);
            for (int slot = 0; slot < 9; slot++) grid.setItem(slot, new ItemStack(cells[n][slot]));
            var matches = h.getLevel().getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid, h.getLevel());
            h.assertTrue(matches.size() == 1, "Outfit recipe conflicts: " + n);
            ItemStack output = matches.get(0).assemble(grid, h.getLevel().registryAccess());
            h.assertTrue(output.is(pieces().get(n)) && output.getCount() == 1, "Recipe returns the wrong armor piece");
            h.assertTrue(matches.get(0).getIngredients().stream().flatMap(i -> java.util.Arrays.stream(i.getItems()))
                    .noneMatch(s -> s.is(GadgetRegistry.FUTURE_TECHNOLOGY_CORE.get())), "Costume cannot require an expensive core");
        }
        h.succeed();
    }
    @GameTest(template = "empty")
    public static void outfitRetainsExistingHeadAndChestAttachments(GameTestHelper h) {
        ItemStack hood = new ItemStack(GadgetRegistry.DORAEMON_HOOD.get()); hood.setDamageValue(7);
        h.assertTrue(HeadAttachments.install(hood, new ItemStack(GadgetRegistry.TAKE_COPTER.get()))
                && HeadAttachments.install(hood, new ItemStack(GadgetRegistry.STONE_HAT.get())), "Both head attachments must fit the new hood");
        ItemStack chest = new ItemStack(GadgetRegistry.DORAEMON_CHESTPLATE.get());
        ItemStack bag = new ItemStack(GadgetRegistry.BAG.get()); var id = BagData.ensureId(bag);
        h.assertTrue(BagData.install(chest, bag) && id.equals(BagData.installedId(chest)), "New chestplate must preserve the installed bag ID");
        h.assertTrue(hood.getDamageValue() == 7 && hood.getMaxDamage() == 165, "Attaching gadgets cannot change armor mechanics");
        h.succeed();
    }
}
