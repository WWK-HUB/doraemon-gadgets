package dev.xiaoye.doraemon.client.orchestra;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class NetEaseLoginScreen extends Screen {
    private final Screen parent;
    private String status = Component.translatable("gui.doraemon_gadgets.generate_a_qr_code_then_scan_it_in_the_netease_app").getString();
    private NetEaseSession.Qr qr;
    private BitMatrix image;
    private boolean pending;
    private int ticks;
    private long revision;
    NetEaseLoginScreen(Screen parent) { super(Component.translatable("gui.doraemon_gadgets.netease_account_login")); this.parent = parent; }
    Screen parent() { return parent; }
    @Override protected void init() {
        int x = width / 2 - 110, y = (height - 220) / 2 + 168;
        addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.generate_refresh_qr"), b -> generate()).bounds(x + 10, y, 128, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.back"), b -> onClose()).bounds(x + 144, y, 66, 20).build());
        if (NetEaseSession.get().loggedIn()) addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.sign_out"), b -> {
            NetEaseSession.get().logout(); OrchestraClient.sessionChanged();
            revision++; pending = false;
            qr = null; image = null; status = Component.translatable("gui.doraemon_gadgets.signed_out").getString(); rebuildWidgets();
        }).bounds(x + 10, y + 25, 200, 20).build());
    }
    private void generate() {
        if (pending) return;
        pending = true; status = Component.translatable("gui.doraemon_gadgets.connecting_to_netease").getString(); qr = null; image = null;
        long attempt = ++revision;
        NetEaseSession.get().newQr().whenComplete((result, error) -> minecraft.execute(() -> {
            if (attempt != revision || minecraft.screen != this) return;
            pending = false;
            if (error != null) { status = Component.translatable("gui.doraemon_gadgets.cannot_get_qr_code_check_the_network_and_retry").getString(); return; }
            try {
                qr = result;
                image = new MultiFormatWriter().encode(result.url(), BarcodeFormat.QR_CODE, 49, 49);
                ticks = 0; status = Component.translatable("gui.doraemon_gadgets.scan_with_the_netease_app_and_confirm_on_your_phone").getString();
            } catch (Exception ignored) { status = Component.translatable("gui.doraemon_gadgets.cannot_generate_qr_code").getString(); }
        }));
    }
    @Override public void tick() {
        if (qr == null || pending || ++ticks % 40 != 0) return;
        pending = true;
        String key = qr.key();
        long attempt = revision;
        NetEaseSession.get().poll(key).whenComplete((code, error) -> minecraft.execute(() -> {
            if (attempt != revision || minecraft.screen != this) return;
            pending = false;
            if (qr == null || !qr.key().equals(key)) return;
            if (error != null) { status = Component.translatable("gui.doraemon_gadgets.cannot_check_login_status_try_again").getString(); return; }
            status = switch (code) {
                case 800 -> Component.translatable("gui.doraemon_gadgets.qr_code_expired_refresh_it").getString();
                case 802 -> Component.translatable("gui.doraemon_gadgets.scanned_confirm_on_your_phone").getString();
                case 803 -> Component.translatable("gui.doraemon_gadgets.signed_in_for_this_game_session").getString();
                default -> Component.translatable("gui.doraemon_gadgets.waiting_for_scan").getString();
            };
            if (code == 800 || code == 803) {
                qr = null; image = null;
                if (code == 803) OrchestraClient.sessionChanged();
                rebuildWidgets();
            }
        }));
    }
    @Override public void render(GuiGraphics gui, int mouseX, int mouseY, float partial) {
        renderBackground(gui);
        int x = width / 2 - 110, y = (height - 220) / 2;
        gui.fill(x, y, x + 220, y + 220, 0xff20212b); gui.renderOutline(x, y, 220, 220, 0xffd7a8cd);
        gui.drawCenteredString(font, title, width / 2, y + 12, 0xffffffff);
        if (image != null) {
            int px = width / 2 - 49, py = y + 32;
            gui.fill(px - 3, py - 3, px + 101, py + 101, 0xffffffff);
            for (int row = 0; row < 49; row++) for (int col = 0; col < 49; col++)
                if (image.get(col, row)) gui.fill(px + col * 2, py + row * 2, px + col * 2 + 2, py + row * 2 + 2, 0xff111111);
        }
        gui.drawCenteredString(font, font.plainSubstrByWidth(status, 208), width / 2, y + 140, 0xffe0d4d7);
        super.render(gui, mouseX, mouseY, partial);
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
    @Override public void removed() {
        revision++; pending = false;
        NetEaseSession.get().cancelQr();
        super.removed();
    }
    @Override public boolean isPauseScreen() { return false; }
}
