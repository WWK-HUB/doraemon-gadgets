package dev.xiaoye.doraemon.client.bag;

import dev.xiaoye.doraemon.bag.BagMenu;
import dev.xiaoye.doraemon.bag.BagTuning;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** One screen for every way a bag is opened: quick slots, storage pages, player inventory. */
public final class BagScreen extends AbstractContainerScreen<BagMenu> {
    private static final int PANEL = 0xF0141414;
    private static final int BORDER = 0xFF808080;
    private static final int SLOT_FRAME = 0xFF8B8B8B;
    private static final int SLOT_FILL = 0xFF373737;
    private static final int QUICK_FRAME = 0xFFB08A3A;
    private static final int QUICK_FILL = 0xFF4A3A18;
    private static final int QUICK_STRIP = 0x30B08A3A;
    private static final int TITLE_COLOR = 0xFFE2A2;
    private static final int TEXT_COLOR = 0xFFBFBFBF;
    private static final int PAGE_WIDTH = 64;
    private static final int PAGE_HEIGHT = 14;
    /** One line of captions fits between the last storage row (144) and the player rows (156). */
    private static final int CAPTION_Y = 145;

    private Button pageButton;

    public BagScreen(BagMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = BagMenu.IMAGE_WIDTH;
        this.imageHeight = BagMenu.IMAGE_HEIGHT;
    }

    @Override protected void init() {
        super.init();
        pageButton = addRenderableWidget(Button.builder(pageLabel(), button -> {
            if (minecraft != null && minecraft.gameMode != null) {
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, BagTuning.PAGE_BUTTON);
            }
        }).bounds(leftPos + imageWidth - 8 - PAGE_WIDTH, topPos + 3, PAGE_WIDTH, PAGE_HEIGHT).build());
    }

    private Component pageLabel() {
        return Component.translatable("gui.doraemon_gadgets.bag.page", menu.page() + 1, BagTuning.PAGE_COUNT);
    }

    @Override public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (pageButton != null) pageButton.setMessage(pageLabel());
        super.render(graphics, mouseX, mouseY, partialTick);
    }

    @Override protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int left = leftPos;
        int top = topPos;
        graphics.fill(left, top, left + imageWidth, top + imageHeight, PANEL);
        graphics.renderOutline(left, top, imageWidth, imageHeight, BORDER);
        graphics.fill(left + 6, top + BagMenu.BINDING_Y - 2, left + imageWidth - 6,
                top + BagMenu.BINDING_Y + 20, QUICK_STRIP);
        for (int i = 0; i < menu.slots.size(); i++) {
            frame(graphics, menu.slots.get(i), i < BagTuning.BINDING_COUNT);
        }
    }

    private void frame(GuiGraphics graphics, Slot slot, boolean quick) {
        int x = leftPos + slot.x;
        int y = topPos + slot.y;
        graphics.fill(x - 1, y - 1, x + 17, y + 17, quick ? QUICK_FRAME : SLOT_FRAME);
        graphics.fill(x, y, x + 16, y + 16, quick ? QUICK_FILL : SLOT_FILL);
    }

    /** Drawn after the slot contents, in coordinates relative to the panel. */
    @Override protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, Component.translatable("gui.doraemon_gadgets.bag.title_label", menu.label()),
                8, 6, TITLE_COLOR, false);
        graphics.drawString(font, Component.translatable("gui.doraemon_gadgets.bag.storage_label"),
                8, CAPTION_Y, TEXT_COLOR, false);
        Component inventory = Component.translatable("gui.doraemon_gadgets.bag.inventory_label");
        graphics.drawString(font, inventory, imageWidth - 8 - font.width(inventory), CAPTION_Y, TEXT_COLOR, false);
        for (int i = 0; i < BagTuning.BINDING_COUNT; i++) {
            Slot slot = menu.slots.get(i);
            if (!slot.hasItem()) {
                graphics.drawString(font, Integer.toString(i + 1), slot.x + 2, slot.y + 2, QUICK_FRAME, false);
            }
        }
    }
}
