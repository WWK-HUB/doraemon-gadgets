package dev.xiaoye.doraemon.client.timecloth;

import dev.xiaoye.doraemon.timecloth.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class TimeClothScreen extends AbstractContainerScreen<TimeClothMenu> {
    private Button use;
    private int ticks, animateUntil, lastDamage = -1;
    public TimeClothScreen(TimeClothMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title); imageWidth = 176; imageHeight = 206; inventoryLabelY = 112;
    }
    @Override protected void init() {
        super.init();
        use = addRenderableWidget(Button.builder(Component.translatable("time_cloth.gui.use"), button -> {
            if (minecraft.gameMode != null) minecraft.gameMode.handleInventoryButtonClick(menu.containerId, menu.revision());
        }).bounds(leftPos + 107, topPos + 82, 60, 20).build());
    }
    @Override public void containerTick() {
        super.containerTick(); ticks++;
        int damage = menu.target().isEmpty() ? -1 : menu.target().getDamageValue();
        if (lastDamage >= 0 && damage >= 0 && lastDamage != damage) animateUntil = ticks + 18;
        lastDamage = damage;
        use.active = menu.preview().ready() && menu.canAfford();
    }
    @Override protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF373737);
        g.fill(leftPos + 2, topPos + 2, leftPos + imageWidth - 2, topPos + imageHeight - 2, 0xFFC6C6C6);
        g.fill(leftPos + 3, topPos + 3, leftPos + imageWidth - 3, topPos + 4, 0xFFFFFFFF);
        for (var slot : menu.slots) {
            int x = leftPos + slot.x, y = topPos + slot.y;
            g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF373737); g.fill(x, y, x + 16, y + 16, 0xFF8B8B8B);
            g.fill(x, y + 16, x + 17, y + 17, 0xFFFFFFFF);
        }
        ItemStack display = new ItemStack(GadgetRegistry.TIME_CLOTH.get()); TimeClothItem.setForward(display, menu.forward());
        float wave = animateUntil > ticks ? (float) Math.sin((18 - animateUntil + ticks + partial) * Math.PI / 18) : 0;
        float scale = 2 + wave * .35F;
        g.pose().pushPose(); g.pose().translate(leftPos + 120, topPos + 50, 0); g.pose().scale(scale, scale, 1);
        g.renderItem(display, -8, -8); g.pose().popPose();
        if (animateUntil > ticks) {
            g.pose().pushPose(); g.pose().translate(leftPos + 120, topPos + 50, 100);
            g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees((menu.forward() ? 1 : -1) * (ticks + partial) * 22));
            g.fill(-1,-10,1,1,0xFFECD36B); g.fill(-1,-1,7,1,0xFFECD36B); g.pose().popPose();
        }
        var preview = menu.preview();
        Component status = Component.translatable("time_cloth.reason." + preview.reason().name().toLowerCase(java.util.Locale.ROOT));
        if (preview.ready() && !menu.canAfford()) status = Component.translatable("time_cloth.reason.durability");
        g.drawWordWrap(font, status, leftPos + 8, topPos + 85, 95, preview.ready() ? 0x30602D : 0x803C32);
    }
    @Override protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        super.renderLabels(g, mouseX, mouseY);
        g.drawString(font, TimeClothItem.mode(menu.forward()), 8, 21, menu.forward() ? 0x254B91 : 0x9A283D, false);
        var plan = menu.preview();
        if (!menu.target().isEmpty()) {
            g.drawString(font, Component.translatable("time_cloth.gui.damage", menu.target().getDamageValue(), plan.damage()), 8, 34, 0x404040, false);
            if (plan.ready()) g.drawString(font, Component.translatable("time_cloth.gui.cost", menu.useCost()), 8, 71, 0x404040, false);
        }
    }
    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        renderBackground(g); super.render(g, x, y, partial); renderTooltip(g, x, y);
    }
}
