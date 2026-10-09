package dev.xiaoye.doraemon.client.retrieval;

import dev.xiaoye.doraemon.network.RetrievalBagNetwork;
import dev.xiaoye.doraemon.retrieval.RetrievalBagMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** A chest catalogue and an independently operable binding editor in one container screen. */
public final class RetrievalBagContainerScreen extends AbstractContainerScreen<RetrievalBagMenu> {
    private static final ResourceLocation CHEST = ResourceLocation.fromNamespaceAndPath("minecraft", "textures/gui/container/generic_54.png");
    private CompoundTag data = new CompoundTag();
    private UUID session, selected;
    private long requestId;
    private int tab, listOffset, searchDelay, realWidth, realHeight;
    private float scale = 1;
    private boolean editor, confirmUnbind;
    private EditBox search, name;
    private Button cancelMode;
    public RetrievalBagContainerScreen(RetrievalBagMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title); imageHeight = 246; inventoryLabelY = 152;
    }
    public void accept(CompoundTag snapshot) {
        if (!snapshot.hasUUID("Bag") || !snapshot.getUUID("Bag").equals(menu.bagId()) || snapshot.getInt("Menu") != menu.containerId) return;
        session = snapshot.getUUID("Session"); requestId = Math.max(requestId, snapshot.getLong("RequestId"));
        data = snapshot;
        ListTag rows = data.getList("Entries", 10);
        for (int i = 0; i < 54; i++) menu.getSlot(i).set(i < rows.size() ? ItemStack.of(rows.getCompound(i).getCompound("Item")) : ItemStack.EMPTY);
        if (selected != null && selectedRow() == null) { selected = null; confirmUnbind = false; }
        if (cancelMode != null) cancelMode.active = hasMode();
    }
    private boolean hasMode() { return data.hasUUID("SelectedArea") || data.hasUUID("SelectedEntity"); }
    private CompoundTag packet(String action) {
        CompoundTag tag = new CompoundTag(); if (session != null) tag.putUUID("Session", session);
        tag.putString("Action", action); tag.putLong("RequestId", ++requestId); tag.putInt("Menu", menu.containerId); return tag;
    }
    private void send(CompoundTag tag) { if (session != null) RetrievalBagNetwork.request(tag); }
    private void filter(UUID id) {
        CompoundTag tag = packet("FILTER"); if (id != null) tag.putUUID("Id", id);
        String query = search == null ? "" : search.getValue(); tag.putString("Query", query);
        // Match translated registry names on the client, including on an English dedicated server.
        ListTag matches = new ListTag(); String needle = query.strip().toLowerCase(Locale.ROOT);
        if (!needle.isEmpty()) {
            net.minecraftforge.registries.ForgeRegistries.ITEMS.forEach(item -> {
                if (item.getDescription().getString().toLowerCase(Locale.ROOT).contains(needle))
                    matches.add(net.minecraft.nbt.StringTag.valueOf(net.minecraftforge.registries.ForgeRegistries.ITEMS.getKey(item).toString()));
            });
            net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.forEach(type -> {
                if (type.getDescription().getString().toLowerCase(Locale.ROOT).contains(needle))
                    matches.add(net.minecraft.nbt.StringTag.valueOf(net.minecraftforge.registries.ForgeRegistries.ENTITY_TYPES.getKey(type).toString()));
            });
        }
        tag.put("Matches", matches); send(tag);
    }
    private void scroll(int direction) {
        if (minecraft != null && minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, direction < 0 ? 0 : 1);
    }
    @Override protected void init() {
        realWidth = width; realHeight = height;
        int requiredWidth = editor ? 380 : 190;
        scale = Math.min(1f, Math.min(realWidth / (float)requiredWidth, realHeight / 260f));
        width = (int)(realWidth / scale); height = (int)(realHeight / scale);
        super.init();
        leftPos = (width - (editor ? 374 : imageWidth)) / 2; topPos = (height - imageHeight) / 2;
        String query = search == null ? data.getString("Query") : search.getValue();
        search = new EditBox(font, leftPos + 8, topPos + 23, 160, 16, Component.literal("搜索物品"));
        search.setMaxLength(48); search.setHint(Component.literal("搜索物品或生物…")); search.setValue(query);
        search.setResponder(s -> searchDelay = 6); addRenderableWidget(search);
        addRenderableWidget(Button.builder(Component.literal(editor ? "收起" : "编辑"), b -> {
            editor = !editor; reinit();
        }).bounds(leftPos + 138, topPos + 3, 30, 16).build());
        addRenderableWidget(Button.builder(Component.literal("‹"), b -> scroll(-1)).bounds(leftPos + 112, topPos + 150, 16, 12).build());
        addRenderableWidget(Button.builder(Component.literal("›"), b -> scroll(1)).bounds(leftPos + 130, topPos + 150, 16, 12).build());
        addRenderableWidget(Button.builder(Component.literal("↻"), b -> send(packet("REFRESH"))).bounds(leftPos + 150, topPos + 150, 18, 12).build());
        cancelMode = addRenderableWidget(Button.builder(Component.literal("取消选择"), b -> send(packet("CANCEL_MODE")))
                .bounds(leftPos + 87, topPos + 3, 48, 16).build());
        cancelMode.active = hasMode();
        if (!editor) return;
        int x = leftPos + 182;
        for (int i = 0; i < 3; i++) {
            final int kind = i;
            addRenderableWidget(Button.builder(Component.literal(new String[]{"容器", "生物", "区域"}[i]), b -> {
                tab = kind; listOffset = 0; selected = null; name = null; confirmUnbind = false; reinit();
            }).bounds(x + 6 + i * 60, topPos + 6, 57, 17).build());
        }
        String alias = name == null ? selectedRow() == null ? "" : selectedRow().getString("Name") : name.getValue();
        name = new EditBox(font, x + 7, topPos + 176, 176, 18, Component.literal("皮包内名称"));
        name.setMaxLength(48); name.setValue(alias); addRenderableWidget(name);
        addRenderableWidget(Button.builder(Component.literal("保存名称"), b -> {
            if (selected == null || name.getValue().isBlank()) return;
            CompoundTag tag = packet("RENAME"); tag.putUUID("Id", selected); tag.putString("Name", name.getValue()); send(tag);
        }).bounds(x + 7, topPos + 198, 85, 18).build());
        addRenderableWidget(Button.builder(Component.literal(confirmUnbind ? "确认解绑?" : "解绑"), b -> {
            if (selected == null) return;
            if (!confirmUnbind) { confirmUnbind = true; reinit(); return; }
            CompoundTag tag = packet("UNBIND"); tag.putUUID("Id", selected); send(tag); confirmUnbind = false; selected = null; name = null; reinit();
        }).bounds(x + 98, topPos + 198, 85, 18).build());
        addRenderableWidget(Button.builder(Component.literal("只显示此来源"), b -> { if (selected != null) filter(selected); })
                .bounds(x + 7, topPos + 220, 104, 18).build());
        addRenderableWidget(Button.builder(Component.literal("全部来源"), b -> filter(null)).bounds(x + 116, topPos + 220, 67, 18).build());
    }
    private void reinit() { init(minecraft, realWidth, realHeight); }
    private List<CompoundTag> bindings() {
        String kind = new String[]{"CONTAINER", "ENTITY", "AREA"}[tab]; List<CompoundTag> result = new ArrayList<>();
        for (var raw : data.getList("Bindings", 10)) {
            CompoundTag row = (CompoundTag)raw; if (row.getString("Kind").equals(kind)) result.add(row);
        }
        return result;
    }
    private CompoundTag selectedRow() {
        if (selected == null) return null;
        for (var raw : data.getList("Bindings", 10)) { CompoundTag row = (CompoundTag)raw; if (selected.equals(row.getUUID("Id"))) return row; }
        return null;
    }
    private CompoundTag entry(int slot) { return data.getList("Entries", 10).getCompound(slot); }
    private String fit(String text, int width) { return font.plainSubstrByWidth(text, width); }
    private static String state(String value) {
        return switch (value) {
            case "NORMAL" -> "正常"; case "STORED" -> "旧版收存，可放出"; case "DEAD" -> "已死亡";
            case "LOST" -> "无法定位"; case "UNLOADED" -> "暂未加载，刷新访问"; case "LOADING" -> "正在加载";
            case "DENIED" -> "无访问权限"; case "INVALID" -> "目标已失效"; case "DUPLICATE" -> "重复来源，已去重";
            default -> "维度不可用";
        };
    }
    @Override public void containerTick() {
        super.containerTick(); if (search != null) search.tick(); if (name != null && editor) name.tick();
        if (searchDelay > 0 && --searchDelay == 0) filter(data.hasUUID("Filter") ? data.getUUID("Filter") : null);
    }
    @Override protected void slotClicked(Slot slot, int slotId, int button, ClickType type) {
        if (slotId >= 0 && slotId < 54) {
            if (type == ClickType.PICKUP || type == ClickType.QUICK_MOVE && button == 0) {
                CompoundTag tag = packet("RESOURCE_CLICK"); tag.putInt("Slot", slotId); tag.putInt("Button", button);
                tag.putBoolean("Shift", type == ClickType.QUICK_MOVE); tag.putInt("Revision", data.getInt("Revision")); send(tag);
            }
            return;
        }
        super.slotClicked(slot, slotId, button, type);
    }
    @Override protected void renderBg(GuiGraphics g, float partial, int mx, int my) {
        g.fill(leftPos, topPos, leftPos + 176, topPos + 25, 0xffc6c6c6); g.renderOutline(leftPos, topPos, 176, 25, 0xff373737);
        g.blit(CHEST, leftPos, topPos + 24, 0, 0, 176, 125);
        g.blit(CHEST, leftPos, topPos + 149, 0, 126, 176, 96);
        if (editor) {
            int x = leftPos + 182;
            g.fill(x, topPos, x + 192, topPos + 246, 0xffc6c6c6); g.renderOutline(x, topPos, 192, 246, 0xff373737);
            g.fill(x + 6, topPos + 28, x + 186, topPos + 104, 0xff8b8b8b);
            List<CompoundTag> rows = bindings(); listOffset = Math.max(0, Math.min(listOffset, Math.max(0, rows.size() - 4)));
            for (int i = 0; i < 4 && listOffset + i < rows.size(); i++) {
                CompoundTag row = rows.get(listOffset + i); int y = topPos + 29 + i * 18;
                if (row.getUUID("Id").equals(selected)) g.fill(x + 7, y, x + 185, y + 18, 0xff4f6074);
                g.drawString(font, fit(row.getString("Name"), 166), x + 12, y + 5, 0xffffffff, false);
            }
            CompoundTag info = selectedRow();
            if (info == null) g.drawString(font, "选择绑定以查看和编辑", x + 8, topPos + 112, 0xff404040, false);
            else {
                g.drawString(font, fit(info.getString("Name"), 174), x + 8, topPos + 110, 0xff202020, false);
                String type = info.getString("Kind").equals("ENTITY") ? info.getString("Type") : info.getString("Kind").equals("AREA") ? "区域 " + info.getString("Size") : info.getString("Block");
                g.drawString(font, fit(type, 174), x + 8, topPos + 123, 0xff404040, false);
                g.drawString(font, fit(info.getString("Dimension"), 174), x + 8, topPos + 136, 0xff404040, false);
                g.drawString(font, "位置 " + BlockPos.of(info.getLong("Position")).toShortString(), x + 8, topPos + 149, 0xff404040, false);
                g.drawString(font, state(info.getString("Status")), x + 8, topPos + 162, info.getString("Status").equals("DEAD") ? 0xffaa2222 : 0xff404040, false);
            }
        }
    }
    @Override protected void renderLabels(GuiGraphics g, int mx, int my) {
        g.drawString(font, "取物皮包", 8, 7, 0xff404040, false);
        g.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xff404040, false);
        String origin = "全部来源";
        if (data.hasUUID("Filter")) for (var raw : data.getList("Bindings", 10)) {
            CompoundTag row = (CompoundTag)raw; if (data.getUUID("Filter").equals(row.getUUID("Id"))) origin = row.getString("Name");
        }
        String position = data.getInt("Rows") > 1 ? " " + (data.getInt("Row") + 1) + "/" + data.getInt("Rows") : "";
        g.drawString(font, fit(origin + position, 97), 8, 130, 0xff404040, false);
        for (int i = 0; i < 54; i++) {
            CompoundTag row = entry(i); if (row.isEmpty()) continue;
            Slot slot = menu.getSlot(i);
            if (row.getString("Kind").equals("FLUID") && (row.getString("Fluid").equals("minecraft:water")
                    || row.getString("Fluid").equals("minecraft:lava"))) {
                boolean water = row.getString("Fluid").equals("minecraft:water");
                var sprite = minecraft.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS).apply(ResourceLocation.fromNamespaceAndPath("minecraft", water ? "block/water_still" : "block/lava_still"));
                if (water) g.setColor(.25f, .45f, 1f, 1f);
                g.blit(slot.x, slot.y, 0, 16, 16, sprite); g.setColor(1, 1, 1, 1);
            }
            String count = Long.toString(row.getLong("Count"));
            if (row.getString("Kind").equals("FLUID")) count += "格";
            if (row.getString("Kind").equals("ENTITY")) {
                if (row.getCompound("EntityInfo").getString("Status").equals("DEAD")) g.drawString(font, "×", slot.x + 6, slot.y + 4, 0xffff4444, true);
                continue;
            }
            float size = Math.min(1, 19f / Math.max(1, font.width(count)));
            g.pose().pushPose(); g.pose().translate(slot.x + 17 - font.width(count) * size, slot.y + 10, 220);
            g.pose().scale(size, size, 1); g.drawString(font, count, 0, 0, 0xffffffff, true); g.pose().popPose();
        }
    }
    @Override protected void renderTooltip(GuiGraphics g, int mx, int my) {
        if (hoveredSlot == null || hoveredSlot.index >= 54) { super.renderTooltip(g, mx, my); return; }
        CompoundTag row = entry(hoveredSlot.index); if (row.isEmpty()) return;
        List<Component> lines = new ArrayList<>(); String kind = row.getString("Kind");
        if (kind.equals("ITEM")) lines.addAll(getTooltipFromItem(minecraft, ItemStack.of(row.getCompound("Item"))));
        else if (kind.equals("FLUID")) { lines.add(dev.xiaoye.doraemon.retrieval.RetrievalAreas.fluidName(row.getString("Fluid"))); lines.add(Component.literal("点击选择，皮包右键方块放置")); }
        else {
            CompoundTag info = row.getCompound("EntityInfo"); lines.add(Component.literal(info.getString("Name")));
            lines.add(Component.literal("类型：" + info.getString("Type")));
            lines.add(Component.literal("状态：" + state(info.getString("Status"))));
            lines.add(Component.literal("维度：" + info.getString("Dimension")));
            lines.add(Component.literal("位置：" + BlockPos.of(info.getLong("Position")).toShortString()));
            lines.add(Component.literal("生命：" + Math.round(info.getFloat("Health")) + "/" + Math.round(info.getFloat("MaxHealth"))));
            lines.add(Component.literal("点击选择，皮包右键地面放出"));
        }
        lines.add(Component.literal("真实总量：" + row.getLong("Count") + (kind.equals("FLUID") ? "格" : "")));
        for (var raw : row.getList("Sources", 10)) { CompoundTag source = (CompoundTag)raw; lines.add(Component.literal(source.getString("Name") + " ×" + source.getLong("Count"))); }
        g.renderTooltip(font, lines, Optional.empty(), mx, my);
    }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g); g.pose().pushPose(); g.pose().scale(scale, scale, 1);
        int x = (int)(mx / scale), y = (int)(my / scale); super.render(g, x, y, partial); renderTooltip(g, x, y); g.pose().popPose();
    }
    @Override public boolean mouseClicked(double mx, double my, int button) {
        double x = mx / scale, y = my / scale;
        if (editor && x >= leftPos + 188 && x < leftPos + 368 && y >= topPos + 29 && y < topPos + 101) {
            int i = listOffset + (int)(y - topPos - 29) / 18; List<CompoundTag> rows = bindings();
            if (i < rows.size()) { selected = rows.get(i).getUUID("Id"); confirmUnbind = false; name.setValue(rows.get(i).getString("Name")); reinit(); }
            return true;
        }
        // Clicking the side panel must never be interpreted as dropping the cursor outside the chest.
        if (editor && x >= leftPos + 180 && x < leftPos + 374 && y >= topPos && y <= topPos + imageHeight) {
            for (var child : children()) if (child.mouseClicked(x, y, button)) { setFocused(child); return true; }
            return true;
        }
        return super.mouseClicked(x, y, button);
    }
    @Override public boolean mouseReleased(double mx, double my, int button) {
        double x = mx / scale, y = my / scale;
        if (editor && x >= leftPos + 180 && x < leftPos + 374 && y >= topPos && y <= topPos + imageHeight) {
            clearDraggingState();
            for (var child : children()) child.mouseReleased(x, y, button);
            return true;
        }
        return super.mouseReleased(x, y, button);
    }
    @Override public boolean mouseDragged(double x, double y, int button, double dx, double dy) { return super.mouseDragged(x / scale, y / scale, button, dx / scale, dy / scale); }
    @Override public void mouseMoved(double x, double y) { super.mouseMoved(x / scale, y / scale); }
    @Override public boolean mouseScrolled(double mx, double my, double amount) {
        double x = mx / scale, y = my / scale;
        if (editor && x >= leftPos + 182 && x < leftPos + 374 && y >= topPos + 28 && y < topPos + 104) {
            listOffset = Math.max(0, Math.min(listOffset + (amount > 0 ? -1 : 1), Math.max(0, bindings().size() - 4))); return true;
        }
        if (x >= leftPos && x < leftPos + 176 && y >= topPos + 42 && y < topPos + 150) { scroll(amount > 0 ? -1 : 1); return true; }
        return super.mouseScrolled(x, y, amount);
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (key != 256 && getFocused() instanceof EditBox box && box.isFocused()) return box.keyPressed(key, scan, modifiers);
        return super.keyPressed(key, scan, modifiers);
    }
}
