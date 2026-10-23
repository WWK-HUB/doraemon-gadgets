package dev.xiaoye.doraemon.client.encyclopedia;

import com.mojang.logging.LogUtils;
import dev.xiaoye.doraemon.encyclopedia.EncyclopediaContent;
import dev.xiaoye.doraemon.encyclopedia.EncyclopediaContent.Entry;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.PageButton;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.ArrayList;
import java.util.List;

/** A flat, naturally paginated view over the same entries and live recipes as the legacy reader. */
public final class BookStyleEncyclopediaScreen extends Screen {
    private static final ResourceLocation PAPER = ResourceLocation.parse("minecraft:textures/gui/book.png");
    private static final int TEXT_WIDTH = 114, BODY_HEIGHT = 112;
    private record Page(List<FormattedCharSequence> lines, ResourceLocation recipe) {}
    private record Row(Entry entry, List<FormattedCharSequence> name, int y, int height) {}
    private EncyclopediaContent.Book book;
    private Entry entry;
    private List<Page> pages = List.of();
    private List<List<Row>> indexPages = List.of(List.of());
    private int page, indexPage, left, top;
    private PageButton previous, next;
    private ItemStack hovered = ItemStack.EMPTY;

    public BookStyleEncyclopediaScreen() { super(Component.translatable("item.doraemon_gadgets.future_technology_encyclopedia")); }

    @Override protected void init() {
        left = (width - 192) / 2; top = Math.max(0, (height - 192) / 2);
        if (book == null) try { book = EncyclopediaContent.load(minecraft.getResourceManager()); }
        catch (Exception failure) { LogUtils.getLogger().error("Cannot load encyclopedia", failure); }
        buildIndex(); paginate();
        previous = addRenderableWidget(new PageButton(left + 43, top + 156, false, b -> turn(-1), true));
        next = addRenderableWidget(new PageButton(left + 116, top + 156, true, b -> turn(1), true));
        var home = addRenderableWidget(new PaperButton(left + 70, top + 154, 43,
                Component.translatable("gui.doraemon_gadgets.book.index"), () -> { entry = null; page = indexPage; paginate(); updateButtons(); }));
        home.setTooltip(Tooltip.create(Component.translatable("gui.doraemon_gadgets.book.index")));
        var legacy = addRenderableWidget(new PaperButton(left + 12, top + 9, 18, Component.literal(""),
                () -> minecraft.setScreen(new EncyclopediaScreen(this))));
        legacy.setTooltip(Tooltip.create(Component.translatable("gui.doraemon_gadgets.book.legacy")));
        updateButtons();
    }

    private void buildIndex() {
        if (book == null) return;
        var all = new ArrayList<List<Row>>();
        var rows = new ArrayList<Row>();
        int y = 0;
        for (Entry selected : book.index()) {
            var name = font.split(Component.translatable(selected.name()), TEXT_WIDTH - 16);
            int height = Math.max(14, name.size() * lineHeight() + 3);
            if (y + height > BODY_HEIGHT && !rows.isEmpty()) { all.add(List.copyOf(rows)); rows.clear(); y = 0; }
            rows.add(new Row(selected, name, y, height)); y += height;
        }
        if (!rows.isEmpty() || all.isEmpty()) all.add(List.copyOf(rows));
        indexPages = List.copyOf(all);
    }

    private void paginate() {
        if (book == null || entry == null) { pages = List.of(); page = Math.max(0, Math.min(page, count() - 1)); return; }
        Component prose;
        if (!entry.readerText().isEmpty()) prose = formatted(entry.readerText());
        else {
            // Resource-pack entries without the new optional field still appear automatically.
            var text = Component.empty();
            for (var data : entry.pages()) if (data.has("text")) text.append(formatted(EncyclopediaContent.string(data, "text"))).append("\n\n");
            prose = text;
        }
        var lines = font.split(prose, TEXT_WIDTH);
        int capacity = Math.max(1, BODY_HEIGHT / lineHeight());
        var built = new ArrayList<Page>();
        for (int from = 0; from < lines.size(); from += capacity)
            built.add(new Page(List.copyOf(lines.subList(from, Math.min(lines.size(), from + capacity))), null));
        if (built.isEmpty()) built.add(new Page(List.of(), null));
        for (var data : entry.pages()) if (data.has("recipe")) {
            ResourceLocation recipe = ResourceLocation.parse(EncyclopediaContent.string(data, "recipe"));
            Page last = built.get(built.size() - 1);
            if (last.recipe() == null && last.lines().size() * lineHeight() + 62 <= BODY_HEIGHT)
                built.set(built.size() - 1, new Page(last.lines(), recipe));
            else built.add(new Page(List.of(), recipe));
        }
        pages = List.copyOf(built); page = Math.max(0, Math.min(page, pages.size() - 1));
    }
    private int lineHeight() { return font.lineHeight + 1; }
    private int count() { return entry == null ? indexPages.size() : pages.size(); }
    private void updateButtons() { previous.visible = page > 0; next.visible = page + 1 < count(); }
    private void turn(int direction) {
        page = Math.max(0, Math.min(count() - 1, page + direction));
        if (entry == null) indexPage = page;
        updateButtons();
    }
    public void navigate(String target) {
        if (book == null) return;
        try {
            Entry found = book.entries().get(EncyclopediaContent.targetId(target));
            if (found != null) { entry = found; page = 0; paginate(); updateButtons(); }
        } catch (IllegalArgumentException invalid) { /* Ignore unavailable resource-pack links. */ }
    }
    private Component formatted(String key) {
        return EncyclopediaContent.format(Component.translatable(key).getString(), name -> {
            for (var binding : minecraft.options.keyMappings)
                if (binding.getName().equals("key." + name)) return binding.getTranslatedKeyMessage().getString();
            return Component.translatable("key." + name).getString();
        });
    }

    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g); hovered = ItemStack.EMPTY;
        g.blit(PAPER, left, top, 0, 0, 192, 192, 256, 256);
        g.renderItem(new ItemStack(GadgetRegistry.FUTURE_TECHNOLOGY_ENCYCLOPEDIA.get()), left + 13, top + 10);
        var heading = font.split(entry == null ? title : Component.translatable(entry.name()), TEXT_WIDTH);
        for (int i = 0; i < Math.min(2, heading.size()); i++) g.drawString(font, heading.get(i), left + 36, top + 12 + i * lineHeight(), 0x383128, false);
        if (book == null) g.drawWordWrap(font, Component.translatable("gui.doraemon_gadgets.encyclopedia.error"), left + 36, top + 36, TEXT_WIDTH, 0x96352A);
        else if (entry == null) {
            for (Row row : indexPages.get(page)) {
                int y = top + 36 + row.y();
                item(g, item(row.entry().icon()), left + 36, y, mx, my, .75F);
                boolean over = mx >= left + 36 && mx < left + 150 && my >= y && my < y + row.height();
                for (var line : row.name()) { g.drawString(font, line, left + 52, y + 2, over ? 0x9C5427 : 0x383128, false); y += lineHeight(); }
            }
        } else {
            Page reading = pages.get(page);
            int y = top + 36;
            for (var line : reading.lines()) { g.drawString(font, line, left + 36, y, 0x383128, false); y += lineHeight(); }
            if (reading.recipe() != null) renderRecipe(g, reading.recipe(), y + 5, mx, my);
        }
        String number = (page + 1) + " / " + count();
        g.drawString(font, number, left + 36 + (TEXT_WIDTH - font.width(number)) / 2, top + 175, 0x625548, false);
        super.render(g, mx, my, partial);
        if (!hovered.isEmpty()) g.renderTooltip(font, hovered, mx, my);
    }
    private void renderRecipe(GuiGraphics g, ResourceLocation id, int y, int mx, int my) {
        if (minecraft.level == null) return;
        var recipe = minecraft.level.getRecipeManager().byKey(id).orElse(null);
        if (recipe == null) { g.drawWordWrap(font, Component.translatable("gui.doraemon_gadgets.encyclopedia.recipe_missing"), left + 36, y, TEXT_WIDTH, 0x96352A); return; }
        int w = recipe instanceof ShapedRecipe shaped ? shaped.getWidth() : 3;
        var ingredients = recipe.getIngredients();
        for (int slot = 0; slot < 9; slot++) {
            int x = left + 36 + slot % 3 * 18, sy = y + slot / 3 * 18;
            g.fill(x - 1, sy - 1, x + 17, sy + 17, 0xFFB7AA91);
            g.fill(x, sy, x + 16, sy + 16, 0xFFD9CFB7);
            int i = slot / 3 * w + slot % 3;
            if (slot % 3 >= w || i >= ingredients.size()) continue;
            var options = ingredients.get(i).getItems();
            if (options.length > 0) item(g, options[(int)(net.minecraft.Util.getMillis() / 1000 % options.length)], x, sy, mx, my, 1);
        }
        g.drawString(font, ">", left + 98, y + 22, 0x625548, false);
        item(g, recipe.getResultItem(minecraft.level.registryAccess()), left + 124, y + 18, mx, my, 1);
    }
    private static ItemStack item(String id) {
        var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.parse(id));
        return item == null ? ItemStack.EMPTY : new ItemStack(item);
    }
    private void item(GuiGraphics g, ItemStack stack, int x, int y, int mx, int my, float scale) {
        g.pose().pushPose(); g.pose().translate(x, y, 0); g.pose().scale(scale, scale, 1);
        g.renderItem(stack, 0, 0); g.renderItemDecorations(font, stack, 0, 0); g.pose().popPose();
        if (mx >= x && mx < x + 16 * scale && my >= y && my < y + 16 * scale) hovered = stack;
    }
    @Override public boolean mouseClicked(double x, double y, int button) {
        if (button == 0 && book != null && entry == null && x >= left + 36 && x < left + 150 && y >= top + 36 && y < top + 148) {
            for (Row row : indexPages.get(page)) if (y >= top + 36 + row.y() && y < top + 36 + row.y() + row.height()) {
                navigate(row.entry().id().toString()); return true;
            }
        }
        return super.mouseClicked(x, y, button);
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_RIGHT || key == org.lwjgl.glfw.GLFW.GLFW_KEY_PAGE_DOWN) { turn(1); return true; }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_LEFT || key == org.lwjgl.glfw.GLFW.GLFW_KEY_PAGE_UP) { turn(-1); return true; }
        if (key == org.lwjgl.glfw.GLFW.GLFW_KEY_BACKSPACE) { entry = null; page = indexPage; paginate(); updateButtons(); return true; }
        return super.keyPressed(key, scan, modifiers);
    }
    private final class PaperButton extends AbstractButton {
        private final Runnable action;
        PaperButton(int x, int y, int w, Component label, Runnable action) { super(x, y, w, 18, label); this.action = action; }
        @Override public void onPress() { action.run(); }
        @Override protected void renderWidget(GuiGraphics g, int x, int y, float partial) {
            g.drawString(font, getMessage(), getX() + (width - font.width(getMessage())) / 2, getY() + 5,
                    isHoveredOrFocused() ? 0xFF9C5427 : 0xFF625548, false);
        }
        @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
    }
}
