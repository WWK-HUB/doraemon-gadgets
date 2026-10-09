package dev.xiaoye.doraemon.test;

import com.mojang.authlib.GameProfile;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintData;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintRules;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Final survival recipes, checked against independent nine-slot expectations. */
@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RecipeGameTests {
    private record Expected(String name, Item result, int count, Item... cells) {
        ResourceLocation id() {
            return ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, name);
        }
    }

    private static List<Expected> expected() {
        Item core = GadgetRegistry.FUTURE_TECHNOLOGY_CORE.get();
        Item empty = Items.AIR;
        return List.of(
                new Expected("future_technology_core", core, 1,
                        Items.IRON_INGOT, Items.REDSTONE, Items.IRON_INGOT,
                        Items.GOLD_INGOT, Items.ENDER_PEARL, Items.GOLD_INGOT,
                        Items.IRON_INGOT, Items.REDSTONE, Items.IRON_INGOT),
                new Expected("take_copter", GadgetRegistry.TAKE_COPTER.get(), 1,
                        Items.FEATHER, Items.COPPER_INGOT, Items.FEATHER,
                        empty, core, empty,
                        empty, Items.BAMBOO, empty),
                new Expected("air_cannon", GadgetRegistry.AIR_CANNON.get(), 1,
                        Items.IRON_INGOT, Items.COPPER_INGOT, Items.IRON_INGOT,
                        empty, Items.DISPENSER, empty,
                        empty, Items.REDSTONE, empty),
                new Expected("anywhere_door", GadgetRegistry.ANYWHERE_DOOR.get(), 1,
                        Items.IRON_INGOT, Items.AMETHYST_SHARD, Items.IRON_INGOT,
                        Items.IRON_INGOT, core, Items.IRON_INGOT,
                        Items.ENDER_PEARL, Items.OAK_DOOR, Items.AMETHYST_SHARD),
                new Expected("through_ring", GadgetRegistry.THROUGH_RING.get(), 1,
                        empty, Items.IRON_INGOT, empty,
                        Items.AMETHYST_SHARD, core, Items.AMETHYST_SHARD,
                        empty, Items.IRON_INGOT, empty),
                new Expected("bag", GadgetRegistry.BAG.get(), 1,
                        Items.LEATHER, Items.ENDER_PEARL, Items.LEATHER,
                        Items.STRING, core, Items.STRING,
                        Items.LEATHER, Items.CHEST, Items.LEATHER),
                new Expected("retrieval_bag", GadgetRegistry.RETRIEVAL_BAG.get(), 1,
                        Items.LEATHER, Items.ENDER_PEARL, Items.LEATHER,
                        Items.STRING, core, Items.STRING,
                        Items.HOPPER, Items.COMPASS, Items.HOPPER),
                new Expected("enlarging_light", GadgetRegistry.ENLARGING_LIGHT.get(), 1,
                        Items.GLASS_PANE, Items.AMETHYST_SHARD, Items.GLASS_PANE,
                        Items.COPPER_INGOT, core, Items.COPPER_INGOT,
                        Items.REDSTONE, Items.BONE_MEAL, Items.REDSTONE),
                new Expected("shrinking_light", GadgetRegistry.SHRINKING_LIGHT.get(), 1,
                        Items.GLASS_PANE, Items.AMETHYST_SHARD, Items.GLASS_PANE,
                        Items.COPPER_INGOT, core, Items.COPPER_INGOT,
                        Items.REDSTONE, Items.FERMENTED_SPIDER_EYE, Items.REDSTONE),
                new Expected("adaptation_light", GadgetRegistry.ADAPTATION_LIGHT.get(), 1,
                        Items.GLASS_PANE, Items.AMETHYST_SHARD, Items.GLASS_PANE,
                        Items.COPPER_INGOT, core, Items.COPPER_INGOT,
                        Items.PRISMARINE_SHARD, Items.MAGMA_CREAM, Items.GLOWSTONE_DUST),
                new Expected("momotaro_dumpling", GadgetRegistry.MOMOTARO_DUMPLING.get(), 8,
                        Items.WHEAT, Items.GOLD_NUGGET, Items.WHEAT,
                        Items.GOLDEN_CARROT, Items.HONEYCOMB, Items.GOLDEN_CARROT,
                        Items.WHEAT, Items.GOLD_NUGGET, Items.WHEAT),
                new Expected("stone_hat", GadgetRegistry.STONE_HAT.get(), 1,
                        Items.SMOOTH_STONE, Items.GRAY_DYE, Items.SMOOTH_STONE,
                        Items.STONE, Items.LEATHER_HELMET, Items.STONE,
                        empty, Items.AMETHYST_SHARD, empty),
                new Expected("orchestra", GadgetRegistry.ORCHESTRA.get(), 1,
                        Items.NOTE_BLOCK, Items.REDSTONE, Items.NOTE_BLOCK,
                        Items.COPPER_INGOT, core, Items.COPPER_INGOT,
                        Items.LEAD, Items.JUKEBOX, Items.REDSTONE),
                new Expected("gravity_paint", GadgetRegistry.GRAVITY_PAINT.get(), 1,
                        Items.MAGENTA_DYE, Items.ENDER_PEARL, Items.MAGENTA_DYE,
                        Items.SLIME_BALL, core, Items.SLIME_BALL,
                        Items.IRON_INGOT, Items.AMETHYST_SHARD, Items.IRON_INGOT));
    }

    @GameTest(template = "empty")
    public static void allFourteenRecipesMatchEverySlotAndOutput(GameTestHelper h) {
        var manager = h.getLevel().getRecipeManager();
        for (Expected spec : expected()) {
            var recipe = manager.byKey(spec.id()).orElseThrow();
            h.assertTrue(recipe instanceof ShapedRecipe, spec.name() + " must be shaped");
            ShapedRecipe shaped = (ShapedRecipe) recipe;
            h.assertTrue(shaped.getWidth() == 3 && shaped.getHeight() == 3, spec.name() + " must use 3x3");
            h.assertTrue(!shaped.canCraftInDimensions(2, 2), spec.name() + " must require a crafting table");
            h.assertTrue(shaped.getIngredients().size() == 9, spec.name() + " must define nine slots");
            var grid = new TransientCraftingContainer(new CraftingMenu(1, h.makeMockPlayer().getInventory()), 3, 3);
            for (int slot = 0; slot < 9; slot++) {
                Item wanted = spec.cells()[slot];
                var ingredient = shaped.getIngredients().get(slot);
                if (wanted == Items.AIR) {
                    h.assertTrue(ingredient.isEmpty(), spec.name() + " slot " + slot + " must be empty");
                } else {
                    ItemStack[] accepted = ingredient.getItems();
                    h.assertTrue(accepted.length == 1 && accepted[0].is(wanted), spec.name() + " slot " + slot + " has wrong material");
                }
                grid.setItem(slot, new ItemStack(wanted));
            }
            var matches = manager.getRecipesFor(RecipeType.CRAFTING, grid, h.getLevel());
            h.assertTrue(matches.size() == 1 && matches.get(0).getId().equals(spec.id()), spec.name() + " has missing/conflicting match");
            ItemStack result = shaped.assemble(grid, h.getLevel().registryAccess());
            h.assertTrue(result.is(spec.result()) && result.getCount() == spec.count(), spec.name() + " has wrong output");
            if (spec.name().equals("gravity_paint")) {
                h.assertTrue(result.getMaxDamage() == 384 && result.getDamageValue() == 0, "Crafted paint must have 384 full durability");
            }
            for (int slot = 0; slot < 9; slot++) {
                ItemStack previous = grid.getItem(slot);
                grid.setItem(slot, new ItemStack(Items.DIRT));
                h.assertTrue(!shaped.matches(grid, h.getLevel()), spec.name() + " accepted wrong slot " + slot);
                grid.setItem(slot, previous);
            }
            // Standard shaped recipes also accept a horizontal mirror.
            for (int row = 0; row < 3; row++) for (int col = 0; col < 3; col++) {
                grid.setItem(row * 3 + col, new ItemStack(spec.cells()[row * 3 + 2 - col]));
            }
            h.assertTrue(shaped.matches(grid, h.getLevel()), spec.name() + " must retain vanilla mirrored matching");
            long outputs = manager.getAllRecipesFor(RecipeType.CRAFTING).stream()
                    .filter(r -> r.getResultItem(h.getLevel().registryAccess()).is(spec.result())).count();
            h.assertTrue(outputs == 1, spec.name() + " has an obsolete/duplicate recipe");
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void craftingTableConsumesEachIngredientOnce(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(1, 1, 1));
        h.getLevel().setBlockAndUpdate(pos, Blocks.CRAFTING_TABLE.defaultBlockState());
        ServerPlayer player = player(h, pos);
        for (Expected spec : expected()) {
            CraftingMenu menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(h.getLevel(), pos));
            player.containerMenu = menu;
            for (int slot = 0; slot < 9; slot++) {
                menu.slots.get(slot + 1).set(new ItemStack(spec.cells()[slot], 2));
            }
            var resultSlot = menu.slots.get(0);
            ItemStack preview = resultSlot.getItem().copy();
            h.assertTrue(preview.is(spec.result()) && preview.getCount() == spec.count(), spec.name() + " table preview is wrong");
            ItemStack taken = resultSlot.remove(spec.count());
            resultSlot.onTake(player, taken);
            h.assertTrue(taken.is(spec.result()) && taken.getCount() == spec.count(), spec.name() + " table output is wrong");
            for (int slot = 0; slot < 9; slot++) {
                ItemStack remaining = menu.slots.get(slot + 1).getItem();
                h.assertTrue(spec.cells()[slot] == Items.AIR ? remaining.isEmpty()
                                : remaining.is(spec.cells()[slot]) && remaining.getCount() == 1,
                        spec.name() + " consumed wrong quantity in slot " + slot);
            }
            player.containerMenu = player.inventoryMenu;
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void ingredientsUnlockAllRecipesInTheRecipeBook(GameTestHelper h) {
        for (Expected spec : expected()) {
            ServerPlayer player = player(h, h.absolutePos(new BlockPos(1, 1, 1)));
            var advancement = h.getLevel().getServer().getAdvancements().getAdvancement(
                    ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "recipes/misc/" + spec.name()));
            h.assertTrue(advancement != null, spec.name() + " unlock advancement did not load");
            var recipe = h.getLevel().getRecipeManager().byKey(spec.id()).orElseThrow();
            h.assertTrue(!player.getRecipeBook().contains(recipe), "New player must not already know " + spec.name());
            ItemStack ingredient = new ItemStack(spec.cells()[4]);
            player.getInventory().setItem(0, ingredient);
            CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), ingredient);
            h.assertTrue(player.getRecipeBook().contains(recipe), "Obtaining an ingredient must unlock " + spec.name());
            player.getAdvancements().stopListening();
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void paintChargesOnlyNewFacesAndClearingIsFree(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(2, 2, 2));
        h.getLevel().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        ServerPlayer player = player(h, pos);
        ItemStack stack = new ItemStack(GadgetRegistry.GRAVITY_PAINT.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        GravityPaintData data = GravityPaintData.get(h.getLevel());
        data.clearBlock(pos);
        try {
            int damage = 0;
            for (Direction face : Direction.values()) {
                h.assertTrue(usePaint(player, pos, face) == InteractionResult.SUCCESS, "Painting must succeed");
                h.assertTrue(GravityPaintRules.isPainted(h.getLevel(), pos, face), "Painted face must persist");
                h.assertTrue(stack.getDamageValue() == ++damage, "Each new face must cost one durability");
                usePaint(player, pos, face);
                h.assertTrue(stack.getDamageValue() == damage, "Repainting must be free");
            }
            player.setShiftKeyDown(true);
            for (Direction face : Direction.values()) {
                h.assertTrue(usePaint(player, pos, face) == InteractionResult.SUCCESS, "Clearing must succeed");
                h.assertTrue(!GravityPaintRules.isPainted(h.getLevel(), pos, face), "Cleared face must be removed");
                h.assertTrue(usePaint(player, pos, face) == InteractionResult.PASS, "Clearing clean face must do nothing");
                h.assertTrue(stack.getDamageValue() == damage, "Clearing and no-op must be free");
            }
            player.setShiftKeyDown(false);
            h.getLevel().setBlockAndUpdate(pos, Blocks.OAK_SLAB.defaultBlockState());
            h.assertTrue(usePaint(player, pos, Direction.UP) == InteractionResult.FAIL && stack.getDamageValue() == damage,
                    "Unsupported block must fail without using durability");
            h.getLevel().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
            player.getAbilities().mayBuild = false;
            h.assertTrue(usePaint(player, pos, Direction.UP) == InteractionResult.FAIL && stack.getDamageValue() == damage,
                    "Denied editing must fail without using durability");
            player.getAbilities().mayBuild = true;
            player.setGameMode(GameType.CREATIVE);
            usePaint(player, pos, Direction.UP);
            h.assertTrue(stack.getDamageValue() == damage, "Creative painting must retain its durability exemption");
        } finally {
            data.clearBlock(pos);
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void paintBreaksOnThe384thSuccessfulFace(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(2, 2, 2));
        h.getLevel().setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        ServerPlayer player = player(h, pos);
        ItemStack stack = new ItemStack(GadgetRegistry.GRAVITY_PAINT.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        GravityPaintData data = GravityPaintData.get(h.getLevel());
        data.clearBlock(pos);
        try {
            for (int count = 1; count <= 384; count++) {
                h.assertTrue(usePaint(player, pos, Direction.UP) == InteractionResult.SUCCESS, "Brush stroke " + count + " failed");
                h.assertTrue(GravityPaintRules.isPainted(h.getLevel(), pos, Direction.UP), "Final stroke must still apply paint");
                if (count < 384) {
                    h.assertTrue(!stack.isEmpty() && stack.getDamageValue() == count, "Paint broke before 384 strokes");
                    player.setShiftKeyDown(true);
                    usePaint(player, pos, Direction.UP);
                    player.setShiftKeyDown(false);
                }
            }
            h.assertTrue(stack.isEmpty(), "Paint must break after exactly 384 new faces");
        } finally {
            data.clearBlock(pos);
        }
        h.succeed();
    }

    private static InteractionResult usePaint(ServerPlayer player, BlockPos pos, Direction face) {
        BlockHitResult hit = new BlockHitResult(Vec3.atCenterOf(pos).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5)), face, pos, false);
        return GadgetRegistry.GRAVITY_PAINT.get().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    private static ServerPlayer player(GameTestHelper h, BlockPos pos) {
        ServerPlayer player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "recipe-test")) {
            @Override public void displayClientMessage(Component message, boolean actionBar) {}
        };
        player.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), new Connection(PacketFlow.SERVERBOUND) {
            @Override public void send(Packet<?> packet) {}
        }, player);
        player.setGameMode(GameType.SURVIVAL);
        player.setPos(pos.getX() + .5, pos.getY() + 1, pos.getZ() + .5);
        return player;
    }
}
