package dev.xiaoye.doraemon.test;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.encyclopedia.EncyclopediaItem;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.PlayerAdvancements;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.UUID;

@GameTestHolder(DoraemonGadgets.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EncyclopediaGameTests {
    @GameTest(template = "empty")
    public static void frameworkBookResolvesTheRegisteredCustomItem(GameTestHelper h) {
        JsonObject definition = resource("data/doraemon_gadgets/patchouli_books/future_technology_encyclopedia/book.json");
        h.assertTrue(definition.get("dont_generate_book").getAsBoolean()
                        && definition.get("custom_book_item").getAsString().equals(EncyclopediaItem.BOOK.toString()),
                "Framework must be configured to use our registered custom item");
        ItemStack book = new ItemStack(GadgetRegistry.FUTURE_TECHNOLOGY_ENCYCLOPEDIA.get());
        ServerPlayer player = player(h);
        player.setItemInHand(InteractionHand.MAIN_HAND, book);
        h.assertTrue(book.getItem().use(h.getLevel(), player, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "Right-click must send the framework's open-book request");
        h.assertTrue(player.getMainHandItem() == book && book.getCount() == 1, "Reading must not consume or replace the item");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void everyExistingGadgetHasALocalizedChapterAndLiveRecipe(GameTestHelper h) {
        String assets = "assets/doraemon_gadgets/";
        String entries = assets + "patchouli_books/future_technology_encyclopedia/en_us/entries/";
        JsonObject zh = resource(assets + "lang/zh_cn.json");
        JsonObject en = resource(assets + "lang/en_us.json");
        HashSet<String> categories = new HashSet<>();
        int count = 0;
        for (var registered : ForgeRegistries.ITEMS.getEntries()) {
            ResourceLocation id = registered.getKey().location();
            if (!id.getNamespace().equals(DoraemonGadgets.MOD_ID) || id.equals(EncyclopediaItem.BOOK)) continue;
            JsonObject entry = resource(entries + id.getPath() + ".json");
            String icon = entry.get("icon").getAsString();
            h.assertTrue(icon.equals(id.toString()), "Chapter icon must resolve " + id);
            String title = entry.get("name").getAsString();
            h.assertTrue(zh.has(title) && en.has(title), "Chapter must have both translated names: " + id);
            categories.add(entry.get("category").getAsString());
            int recipes = 0;
            for (var raw : entry.getAsJsonArray("pages")) {
                JsonObject page = raw.getAsJsonObject();
                for (String field : new String[]{"text", "title"}) if (page.has(field)) {
                    String key = page.get(field).getAsString();
                    h.assertTrue(zh.has(key) && en.has(key), "Missing localized page key " + key);
                }
                if (!page.get("type").getAsString().equals("patchouli:crafting")) continue;
                ResourceLocation recipeId = ResourceLocation.parse(page.get("recipe").getAsString());
                h.assertTrue(recipeId.equals(id), "Chapter must reference the agreed recipe " + id);
                var recipe = h.getLevel().getRecipeManager().byKey(recipeId).orElseThrow();
                ItemStack result = recipe.getResultItem(h.getLevel().registryAccess());
                h.assertTrue(result.is(registered.getValue()), "Live recipe result differs from chapter " + id);
                h.assertTrue(result.getCount() == (id.getPath().equals("momotaro_dumpling") ? 8 : 1), "Wrong live output count: " + id);
                if (id.getPath().equals("gravity_paint")) h.assertTrue(result.getMaxDamage() == 384, "Paint must remain 384 durability");
                recipes++;
            }
            h.assertTrue(recipes == 1, "Each gadget chapter needs exactly one recipe reference: " + id);
            count++;
        }
        h.assertTrue(count == 14 && categories.size() == 6, "All fourteen items in all six categories must be documented");
        resource(entries + "guide.json");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void encyclopediaRecipeUsesOnlyBookPaperAndRedstone(GameTestHelper h) {
        var grid = new TransientCraftingContainer(new CraftingMenu(1, h.makeMockPlayer().getInventory()), 3, 3);
        grid.setItem(1, new ItemStack(Items.PAPER));
        grid.setItem(3, new ItemStack(Items.REDSTONE));
        grid.setItem(4, new ItemStack(Items.BOOK));
        grid.setItem(5, new ItemStack(Items.REDSTONE));
        grid.setItem(7, new ItemStack(Items.PAPER));
        var recipes = h.getLevel().getRecipeManager().getRecipesFor(RecipeType.CRAFTING, grid, h.getLevel());
        h.assertTrue(recipes.size() == 1 && recipes.get(0).getId().equals(EncyclopediaItem.BOOK), "Encyclopedia recipe must match without conflicts");
        ItemStack result = recipes.get(0).assemble(grid, h.getLevel().registryAccess());
        h.assertTrue(result.is(GadgetRegistry.FUTURE_TECHNOLOGY_ENCYCLOPEDIA.get()) && result.getCount() == 1, "Crafting yields one real encyclopedia");
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void firstJoinGrantPersistsAndCannotRepeat(GameTestHelper h) {
        ServerPlayer player = player(h);
        var server = h.getLevel().getServer();
        var advancement = server.getAdvancements().getAdvancement(ResourceLocation.fromNamespaceAndPath(
                DoraemonGadgets.MOD_ID, "encyclopedia_received"));
        h.assertTrue(advancement != null, "Receipt advancement must load");
        CriteriaTriggers.TICK.trigger(player);
        h.assertTrue(books(player) == 1, "First login grants exactly one encyclopedia");
        CriteriaTriggers.TICK.trigger(player);
        h.assertTrue(books(player) == 1, "Subsequent ticks must not grant another book");
        player.getAdvancements().save();
        var saved = server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR).resolve(player.getUUID() + ".json");
        PlayerAdvancements reloaded = new PlayerAdvancements(server.getFixerUpper(), server.getPlayerList(),
                server.getAdvancements(), saved, player);
        try {
            h.assertTrue(reloaded.getOrStartProgress(advancement).isDone(), "Claim must survive loading saved player advancement data");
            h.assertTrue(!reloaded.award(advancement, "joined_world") && books(player) == 1, "Reloaded receipt cannot duplicate its reward");
        } finally {
            reloaded.stopListening();
            player.getAdvancements().stopListening();
        }
        h.succeed();
    }

    @GameTest(template = "empty")
    public static void fullInventoryReceivesOneDroppedBook(GameTestHelper h) {
        ServerPlayer player = player(h);
        for (int slot = 0; slot < player.getInventory().items.size(); slot++) player.getInventory().items.set(slot, new ItemStack(Items.COBBLESTONE, 64));
        CriteriaTriggers.TICK.trigger(player);
        var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(player.blockPosition()).inflate(3),
                e -> e.getItem().is(GadgetRegistry.FUTURE_TECHNOLOGY_ENCYCLOPEDIA.get()));
        h.assertTrue(books(player) == 0 && drops.stream().mapToInt(e -> e.getItem().getCount()).sum() == 1,
                "Full inventory must drop exactly one book rather than lose it");
        CriteriaTriggers.TICK.trigger(player);
        var after = h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(player.blockPosition()).inflate(3),
                e -> e.getItem().is(GadgetRegistry.FUTURE_TECHNOLOGY_ENCYCLOPEDIA.get()));
        h.assertTrue(after.size() == drops.size(), "Full inventory must not cause repeated delivery");
        drops.forEach(ItemEntity::discard);
        player.getAdvancements().stopListening();
        h.succeed();
    }

    private static JsonObject resource(String path) {
        try (var stream = EncyclopediaGameTests.class.getClassLoader().getResourceAsStream(path)) {
            if (stream == null) throw new IllegalStateException("Missing resource " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Cannot read " + path, e);
        }
    }

    private static int books(ServerPlayer player) {
        return player.getInventory().items.stream().filter(s -> s.is(GadgetRegistry.FUTURE_TECHNOLOGY_ENCYCLOPEDIA.get()))
                .mapToInt(ItemStack::getCount).sum();
    }

    private static ServerPlayer player(GameTestHelper h) {
        ServerPlayer player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "encyclopedia-test"));
        player.connection = new ServerGamePacketListenerImpl(h.getLevel().getServer(), new Connection(PacketFlow.SERVERBOUND) {
            @Override public void send(Packet<?> packet) {}
        }, player);
        BlockPos pos = h.absolutePos(new BlockPos(1, 2, 1));
        player.setPos(pos.getX() + .5, pos.getY(), pos.getZ() + .5);
        return player;
    }
}
