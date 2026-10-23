package dev.xiaoye.doraemon.client.encyclopedia;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import dev.xiaoye.doraemon.encyclopedia.EncyclopediaContent;
import dev.xiaoye.doraemon.encyclopedia.EncyclopediaContent.Entry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;

/** A small native reader over the existing JSON: categories, search, anchors, recipes and related pages. */
public final class EncyclopediaScreen extends Screen {
    private final Screen parent;
    private record View(ResourceLocation entry, ResourceLocation category, int page, int listOffset, int scroll, String query, boolean savedOnly) {}
    private record Hit(int x, int y, int width, int height, String target, ItemStack item) {}
    private final ArrayDeque<View> history = new ArrayDeque<>();
    private final List<Hit> hits = new ArrayList<>();
    private final Map<ResourceLocation, int[]> imageSizes = new HashMap<>();
    private final Map<ResourceLocation, Integer> bookmarks = new HashMap<>();
    private boolean savedOnly;
    private boolean preferencesLoaded;
    private EncyclopediaContent.Book book;
    private ResourceLocation entry;
    private ResourceLocation category;
    private int page;
    private int listOffset;
    private int scroll;
    private int contentHeight;
    private int left, top, panelWidth, panelHeight, sidebar, contentX, contentY, contentWidth, contentBottom;
    private EditBox search;
    private String query = "";
    private List<FormattedCharSequence> textLines = List.of();
    private ItemStack hovered = ItemStack.EMPTY;

    public EncyclopediaScreen() { this(null); }
    public EncyclopediaScreen(Screen parent) {
        super(Component.translatable("item.doraemon_gadgets.future_technology_encyclopedia")); this.parent = parent;
    }
    public static void open() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.level != null) minecraft.setScreen(new BookStyleEncyclopediaScreen());
    }

    @Override protected void init() {
        panelWidth = Math.min(620, width - 12);
        panelHeight = Math.min(360, height - 12);
        left = (width - panelWidth) / 2;
        top = (height - panelHeight) / 2;
        sidebar = panelWidth >= 450 ? 156 : 106;
        contentX = left + sidebar + 20;
        contentY = top + 54;
        contentWidth = panelWidth - sidebar - 34;
        contentBottom = top + panelHeight - 36;
        if (book == null) {
            try { book = EncyclopediaContent.load(minecraft.getResourceManager()); }
            catch (Exception failure) { LogUtils.getLogger().error("Cannot load encyclopedia", failure); }
        }
        if (!preferencesLoaded && book != null) { loadPreferences(); preferencesLoaded = true; }
        rebuild();
    }

    private java.nio.file.Path preferences() {
        return minecraft.gameDirectory.toPath().resolve("config/doraemon_gadgets-reader.json");
    }
    private void loadPreferences() {
        if (!Files.isRegularFile(preferences())) return;
        try (var reader = Files.newBufferedReader(preferences(), StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            if (json.has("bookmarks")) for (var mark : json.getAsJsonObject("bookmarks").entrySet()) {
                ResourceLocation id = ResourceLocation.parse(mark.getKey());
                if (book.entries().containsKey(id)) bookmarks.put(id, Math.max(0, Math.min(mark.getValue().getAsInt(), book.entries().get(id).pages().size() - 1)));
            }
            if (json.has("entry")) {
                ResourceLocation id = ResourceLocation.parse(json.get("entry").getAsString());
                if (book.entries().containsKey(id)) {
                    entry = id; category = book.entries().get(id).category();
                    page = Math.max(0, Math.min(json.get("page").getAsInt(), book.entries().get(id).pages().size() - 1));
                }
            }
        } catch (Exception failure) { LogUtils.getLogger().warn("Cannot read encyclopedia preferences", failure); }
    }
    private void savePreferences() {
        JsonObject json = new JsonObject();
        JsonObject marks = new JsonObject();
        bookmarks.forEach((id, value) -> marks.addProperty(id.toString(), value));
        json.add("bookmarks", marks);
        if (entry != null) { json.addProperty("entry", entry.toString()); json.addProperty("page", page); }
        try {
            Files.createDirectories(preferences().getParent());
            Files.writeString(preferences(), new com.google.gson.GsonBuilder().setPrettyPrinting().create().toJson(json), StandardCharsets.UTF_8);
        } catch (Exception failure) { LogUtils.getLogger().warn("Cannot save encyclopedia preferences", failure); }
    }
    @Override public void onClose() {
        if (book != null) savePreferences();
        if (parent != null) minecraft.setScreen(parent); else super.onClose();
    }

    private View view() { return new View(entry, category, page, listOffset, scroll, query, savedOnly); }
    private void remember() { history.push(view()); }
    private void back() {
        if (history.isEmpty()) { home(); return; }
        View view = history.pop();
        entry = view.entry; category = view.category; page = view.page; listOffset = view.listOffset; scroll = view.scroll;
        query = view.query; savedOnly = view.savedOnly;
        rebuild();
    }
    private void home() {
        remember(); entry = null; category = null; page = 0; scroll = 0; listOffset = 0; query = ""; savedOnly = false; rebuild();
    }
    public void navigate(String target) {
        if (book == null || target.startsWith("https://")) return;
        ResourceLocation id;
        try { id = EncyclopediaContent.targetId(target); } catch (RuntimeException invalid) { return; }
        Entry found = book.entries().get(id);
        if (found == null && book.categories().stream().noneMatch(c -> c.id().equals(id))) return;
        remember(); scroll = 0; page = 0; listOffset = 0;
        if (found != null) {
            entry = id; category = found.category();
            String[] parts = target.split("#", 2);
            if (parts.length == 2) for (int i = 0; i < found.pages().size(); i++)
                if (parts[1].equals(EncyclopediaContent.string(found.pages().get(i), "anchor"))) page = i;
        } else { entry = null; category = id; }
        rebuild();
    }

    private Button button(int x, int y, int w, String label, Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(font.plainSubstrByWidth(label, w - 8)), b -> action.run())
                .bounds(x, y, w, 20).build());
    }
    private static String translated(String key) { return Component.translatable(key).getString(); }
    private Component formatted(String key) {
        return EncyclopediaContent.format(translated(key), name -> {
            for (var binding : minecraft.options.keyMappings)
                if (binding.getName().equals("key." + name)) return binding.getTranslatedKeyMessage().getString();
            return translated("key." + name);
        });
    }
    private List<Entry> entries() {
        if (book == null) return List.of();
        String term = query.strip().toLowerCase(Locale.ROOT);
        return book.entries().values().stream()
                .filter(e -> !savedOnly || bookmarks.containsKey(e.id()))
                .filter(e -> term.isEmpty() ? savedOnly || e.category().equals(category) : translated(e.name()).toLowerCase(Locale.ROOT).contains(term)
                        || e.id().getPath().contains(term) || e.pages().stream().anyMatch(p ->
                        translated(EncyclopediaContent.string(p, "text")).toLowerCase(Locale.ROOT).contains(term)))
                .sorted(Comparator.comparingInt(Entry::order).thenComparing(e -> e.id().toString())).toList();
    }

    private void rebuild() {
        clearWidgets();
        button(left + 8, top + 8, 44, translated("gui.doraemon_gadgets.encyclopedia.home"), this::home);
        button(left + 54, top + 8, 28, "<", this::back).setTooltip(Tooltip.create(Component.translatable("gui.back")));
        button(left + panelWidth - 26, top + 8, 20, "X", this::onClose);
        Button bookmark = button(left + panelWidth - 50, top + 8, 20, bookmarks.getOrDefault(entry, -1) == page ? "+" : "*", () -> {
            if (entry == null) return;
            if (bookmarks.getOrDefault(entry, -1) == page) bookmarks.remove(entry); else bookmarks.put(entry, page);
            savePreferences(); rebuild();
        });
        bookmark.active = entry != null;
        bookmark.setTooltip(Tooltip.create(Component.translatable("gui.doraemon_gadgets.encyclopedia.bookmark")));
        search = addRenderableWidget(new EditBox(font, left + 10, top + 34, sidebar - 10, 18,
                Component.translatable("gui.doraemon_gadgets.encyclopedia.search")));
        search.setMaxLength(80);
        search.setValue(query);
        search.setHint(Component.translatable("gui.doraemon_gadgets.encyclopedia.search"));
        search.setResponder(value -> { query = value; listOffset = 0; entry = null; scroll = 0; rebuildList(); });
        rebuildList();
    }

    private void rebuildList() {
        // Keep search focus and cursor while refreshing its result buttons.
        for (var child : new ArrayList<>(children())) if (child instanceof Button button && button.getY() >= top + 58) removeWidget(button);
        int rows = Math.max(1, (panelHeight - 100) / 22);
        if (book == null) return;
        if (category == null && query.isBlank() && !savedOnly) {
            for (int i = 0; i < Math.min(rows, book.categories().size() - listOffset); i++) {
                var selected = book.categories().get(i + listOffset);
                button(left + 10, top + 58 + i * 22, sidebar - 10, translated(selected.name()), () -> navigate(selected.id().toString()));
            }
        } else {
            List<Entry> entries = entries();
            for (int i = 0; i < Math.min(rows, entries.size() - listOffset); i++) {
                Entry selected = entries.get(i + listOffset);
                button(left + 10, top + 58 + i * 22, sidebar - 10, translated(selected.name()), () -> {
                    String target = selected.id().toString();
                    if (savedOnly) target += "#" + EncyclopediaContent.string(selected.pages().get(bookmarks.get(selected.id())), "anchor");
                    navigate(target);
                });
            }
        }
        int total = category == null && query.isBlank() && !savedOnly ? book.categories().size() : entries().size();
        button(left + 36, top + panelHeight - 28, sidebar - 62, translated("gui.doraemon_gadgets.encyclopedia.saved"), () -> {
            savedOnly = !savedOnly; listOffset = 0; query = ""; rebuild();
        });
        Button previous = button(left + 10, top + panelHeight - 28, 24, "<", () -> { listOffset = Math.max(0, listOffset - rows); rebuildList(); });
        previous.active = listOffset > 0;
        Button next = button(left + sidebar - 24, top + panelHeight - 28, 24, ">", () -> { listOffset += rows; rebuildList(); });
        next.active = listOffset + rows < total;
        if (entry != null) {
            Button prevPage = button(contentX, top + panelHeight - 28, 24, "<", () -> { page--; scroll = 0; rebuildList(); });
            prevPage.active = page > 0;
            Button nextPage = button(left + panelWidth - 34, top + panelHeight - 28, 24, ">", () -> { page++; scroll = 0; rebuildList(); });
            nextPage.active = page + 1 < book.entries().get(entry).pages().size();
        }
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        renderBackground(graphics);
        graphics.fill(left, top, left + panelWidth, top + panelHeight, 0xFF185D89);
        graphics.fill(left + 5, top + 30, left + panelWidth - 5, top + panelHeight - 5, 0xFFF5F9FC);
        graphics.fill(left + sidebar + 7, top + 30, left + sidebar + 9, top + panelHeight - 5, 0xFFABC2CF);
        graphics.drawString(font, font.plainSubstrByWidth(title.getString(), panelWidth - 144), left + 90, top + 14, 0xFFF7DA66, false);
        hits.clear(); hovered = ItemStack.EMPTY;
        if (book == null) graphics.drawWordWrap(font, Component.translatable("gui.doraemon_gadgets.encyclopedia.error"), contentX, contentY, contentWidth, 0x96352A);
        else renderPage(graphics, mouseX, mouseY);
        super.render(graphics, mouseX, mouseY, partialTick);
        if (!hovered.isEmpty()) graphics.renderTooltip(font, hovered, mouseX, mouseY);
    }

    private void renderPage(GuiGraphics graphics, int mouseX, int mouseY) {
        JsonObject data = entry == null ? null : book.entries().get(entry).pages().get(page);
        String titleKey = entry == null ? category == null ? "encyclopedia.doraemon_gadgets.subtitle"
                : book.categories().stream().filter(c -> c.id().equals(category)).findFirst().orElseThrow().name()
                : data.has("title") ? EncyclopediaContent.string(data, "title") : book.entries().get(entry).name();
        graphics.drawString(font, Component.literal(font.plainSubstrByWidth(translated(titleKey), contentWidth)), contentX, top + 36, 0x14558A, false);
        String key = data == null ? category == null ? "encyclopedia.doraemon_gadgets.landing"
                : book.categories().stream().filter(c -> c.id().equals(category)).findFirst().orElseThrow().description()
                : EncyclopediaContent.string(data, "text");
        textLines = key.isEmpty() ? List.of() : font.split(formatted(key), contentWidth);
        graphics.enableScissor(contentX, contentY, contentX + contentWidth, contentBottom);
        int y = contentY - scroll;
        for (var line : textLines) { graphics.drawString(font, line, contentX, y, 0x23344A, false); y += 11; }
        y += 8;
        if (data != null) {
            if (data.has("item")) {
                ItemStack item = item(EncyclopediaContent.string(data, "item"));
                renderItem(graphics, item, contentX, y, mouseX, mouseY);
                graphics.drawString(font, font.plainSubstrByWidth(item.getHoverName().getString(), contentWidth - 22), contentX + 22, y + 4, 0x14558A, false); y += 26;
            }
            if (data.has("recipe")) y = renderRecipe(graphics, data, y, mouseX, mouseY);
            if (data.has("entries")) for (var target : data.getAsJsonArray("entries")) {
                Entry related = book.entries().get(EncyclopediaContent.targetId(target.getAsString()));
                if (related == null) continue;
                renderItem(graphics, item(related.icon()), contentX, y, mouseX, mouseY);
                graphics.drawString(font, font.plainSubstrByWidth(translated(related.name()), contentWidth - 24), contentX + 22, y + 4, 0x176CB0, false);
                hits.add(new Hit(contentX, y, contentWidth, 20, target.getAsString(), ItemStack.EMPTY)); y += 24;
            }
            if (data.has("images")) for (var image : data.getAsJsonArray("images")) {
                ResourceLocation texture = ResourceLocation.parse(image.getAsString());
                int[] dimensions = imageSizes.computeIfAbsent(texture, id -> {
                    try (var stream = minecraft.getResourceManager().getResourceOrThrow(id).open(); var png = NativeImage.read(stream)) {
                        return new int[]{png.getWidth(), png.getHeight()};
                    } catch (Exception failure) { return new int[]{16, 16}; }
                });
                int w = Math.min(contentWidth, dimensions[0]);
                int h = Math.max(1, w * dimensions[1] / dimensions[0]);
                graphics.blit(texture, contentX, y, w, h, 0, 0, dimensions[0], dimensions[1], dimensions[0], dimensions[1]); y += h + 8;
            }
        }
        graphics.disableScissor();
        contentHeight = y + scroll - contentY;
        scroll = Math.min(scroll, Math.max(0, contentHeight - (contentBottom - contentY)));
        if (entry != null) {
            String label = (page + 1) + " / " + book.entries().get(entry).pages().size();
            graphics.drawString(font, label, contentX + (contentWidth - font.width(label)) / 2, top + panelHeight - 23, 0x23344A, false);
        }
    }

    private int renderRecipe(GuiGraphics graphics, JsonObject data, int y, int mouseX, int mouseY) {
        if (minecraft.level == null) return y;
        var recipe = minecraft.level.getRecipeManager().byKey(ResourceLocation.parse(EncyclopediaContent.string(data, "recipe"))).orElse(null);
        if (recipe == null) { graphics.drawString(font, Component.translatable("gui.doraemon_gadgets.encyclopedia.recipe_missing"), contentX, y, 0x96352A, false); return y + 20; }
        int recipeWidth = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
        var ingredients = recipe.getIngredients();
        for (int index = 0; index < 9; index++) {
            int x = contentX + (index % 3) * 18;
            int sy = y + (index / 3) * 18;
            graphics.fill(x - 1, sy - 1, x + 17, sy + 17, 0xFFCCD8DE);
            int i = (index / 3) * recipeWidth + index % 3;
            if (index % 3 >= recipeWidth || i >= ingredients.size()) continue;
            ItemStack[] options = ingredients.get(i).getItems();
            if (options.length > 0) renderItem(graphics, options[(int) (net.minecraft.Util.getMillis() / 1000 % options.length)], x, sy, mouseX, mouseY);
        }
        graphics.drawString(font, ">", contentX + 61, y + 22, 0x14558A, false);
        ItemStack result = recipe.getResultItem(minecraft.level.registryAccess());
        renderItem(graphics, result, contentX + 80, y + 18, mouseX, mouseY);
        return y + 64;
    }

    private static ItemStack item(String id) {
        try { var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(id)); return item == null ? ItemStack.EMPTY : new ItemStack(item); }
        catch (RuntimeException invalid) { return ItemStack.EMPTY; }
    }
    private void renderItem(GuiGraphics graphics, ItemStack item, int x, int y, int mouseX, int mouseY) {
        if (item.isEmpty()) return;
        graphics.renderItem(item, x, y); graphics.renderItemDecorations(font, item, x, y);
        var id = ForgeRegistries.ITEMS.getKey(item.getItem());
        hits.add(new Hit(x, y, 16, 16, id != null && book.entries().containsKey(id) ? id.toString() : "", item));
        if (mouseY >= contentY && mouseY < contentBottom && mouseX >= x && mouseX < x + 16 && mouseY >= y && mouseY < y + 16) hovered = item;
    }
    @Override public boolean mouseScrolled(double x, double y, double amount) {
        if (x >= contentX && y >= contentY && y < contentBottom) {
            scroll = Math.max(0, Math.min(Math.max(0, contentHeight - (contentBottom - contentY)), scroll - (int) amount * 22)); return true;
        }
        return super.mouseScrolled(x, y, amount);
    }
    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && x >= contentX && x < contentX + contentWidth && y >= contentY && y < contentBottom) {
            for (Hit hit : hits) if (!hit.target.isEmpty() && x >= hit.x && x < hit.x + hit.width && y >= hit.y && y < hit.y + hit.height) {
                navigate(hit.target); return true;
            }
            int row = (int) (y - contentY + scroll) / 11;
            if (row >= 0 && row < textLines.size()) {
                Style style = font.getSplitter().componentStyleAtWidth(textLines.get(row), (int) x - contentX);
                if (style != null && style.getClickEvent() != null && style.getClickEvent().getAction() == ClickEvent.Action.CHANGE_PAGE) {
                    navigate(style.getClickEvent().getValue()); return true;
                }
            }
        }
        return super.mouseClicked(x, y, button);
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE && !search.isFocused()) {
            if (hasShiftDown()) home(); else back();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
}
