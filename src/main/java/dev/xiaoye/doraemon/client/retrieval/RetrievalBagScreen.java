package dev.xiaoye.doraemon.client.retrieval;

import dev.xiaoye.doraemon.network.RetrievalBagNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import java.util.UUID;

/** Only the local naming step remains a separate screen; management lives beside the chest. */
public final class RetrievalBagScreen extends Screen {
    private CompoundTag data;
    private final UUID session;
    private EditBox name;
    private long requestId;
    private boolean waiting;
    private int ticks;
    private RetrievalBagScreen(CompoundTag data) {
        super(Component.literal(data.getString("Pending").equals("AREA") ? "绑定区域" : "绑定储物容器"));
        this.data = data; session = data.getUUID("Session");
    }
    public static void receive(CompoundTag tag) {
        Minecraft mc = Minecraft.getInstance(); if (mc.player == null) return;
        if (tag.getBoolean("Preview")) { RetrievalAreaPreview.accept(tag); return; }
        if (tag.getBoolean("Open") && !tag.getString("Pending").isEmpty()) {
            RetrievalAreaPreview.accept(tag); mc.setScreen(new RetrievalBagScreen(tag)); return;
        }
        if (mc.screen instanceof RetrievalBagContainerScreen screen) screen.accept(tag);
        else if (mc.screen instanceof RetrievalBagScreen screen && tag.hasUUID("Session") && screen.session.equals(tag.getUUID("Session"))) {
            screen.data = tag; screen.waiting = false;
        }
    }
    @Override protected void init() {
        String value = name == null ? data.getString("DefaultName") : name.getValue();
        int w = Math.min(260, width - 20), x = (width - w) / 2, y = height / 2;
        name = new EditBox(font, x + 10, y - 18, w - 20, 20, Component.literal("名称"));
        name.setMaxLength(48); name.setValue(value); addRenderableWidget(name); setInitialFocus(name);
        addRenderableWidget(Button.builder(Component.literal("确认绑定"), b -> send("BIND")).bounds(x + 10, y + 33, (w - 30) / 2, 20).build());
        addRenderableWidget(Button.builder(Component.literal("取消"), b -> send("CANCEL")).bounds(x + 20 + (w - 30) / 2, y + 33, (w - 30) / 2, 20).build());
    }
    private void send(String action) {
        if (waiting || action.equals("BIND") && name.getValue().isBlank()) return;
        CompoundTag tag = new CompoundTag(); tag.putUUID("Session", session); tag.putString("Action", action);
        tag.putLong("RequestId", ++requestId); tag.putString("Name", name.getValue());
        waiting = true; ticks = 0; RetrievalBagNetwork.request(tag);
    }
    @Override public void tick() {
        name.tick(); if (waiting && ++ticks >= 100) waiting = false;
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == 257 || key == 335) { send("BIND"); return true; }
        return super.keyPressed(key, scan, modifiers);
    }
    @Override public void onClose() {
        CompoundTag tag = new CompoundTag(); tag.putUUID("Session", session); tag.putString("Action", "CLOSE");
        RetrievalBagNetwork.request(tag); RetrievalAreaPreview.clear(); super.onClose();
    }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g); int w = Math.min(260, width - 20), x = (width - w) / 2, y = height / 2;
        g.fill(x, y - 55, x + w, y + 65, 0xffc6c6c6); g.renderOutline(x, y - 55, w, 120, 0xff373737);
        g.drawCenteredString(font, title, width / 2, y - 43, 0xff404040);
        g.drawString(font, data.getString("Pending").equals("AREA") ? "区域尺寸：" + data.getString("AreaSize") : "为来源设置皮包内名称", x + 10, y + 10, 0xff404040, false);
        super.render(g, mx, my, partial);
    }
    @Override public boolean isPauseScreen() { return false; }
}
