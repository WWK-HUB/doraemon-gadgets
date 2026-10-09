package dev.xiaoye.doraemon.client.orchestra;

import dev.xiaoye.doraemon.network.OrchestraNetwork;
import dev.xiaoye.doraemon.orchestra.OrchestraEntity;
import dev.xiaoye.doraemon.orchestra.TrackMetadata;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class OrchestraScreen extends Screen {
    private final List<TrackMetadata> tracks = new ArrayList<>();
    private UUID token, entity;
    private int selected, scroll;
    private OrchestraEntity.Mode mode = OrchestraEntity.Mode.ORDER;
    private OrchestraEntity.Buff buff = OrchestraEntity.Buff.HASTE;
    private final List<String> effectChoices=new ArrayList<>();
    private int effectIndex;
    private boolean playing, following, resolving;
    private boolean waiting;
    private long requestId, revision;
    private int waitingTicks;
    private String message = "";
    private EditBox link;
    private int left, top, panelW, panelH, listTop, listBottom, visibleRows;

    private OrchestraScreen(CompoundTag data) { super(Component.translatable("gui.doraemon_gadgets.mood_orchestra")); accept(data); }
    public static void receive(CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (data.getBoolean("LoginOnly")) { mc.setScreen(new NetEaseLoginScreen(mc.screen)); return; }
        if (data.getBoolean("Close")) {
            if (mc.screen instanceof OrchestraScreen screen && data.hasUUID("Session") && screen.token.equals(data.getUUID("Session"))) mc.setScreen(null);
            return;
        }
        if (data.getBoolean("Open")) { mc.setScreen(new OrchestraScreen(data)); return; }
        if (mc.screen instanceof OrchestraScreen screen && screen.matches(data)) { screen.accept(data); screen.rebuild(); }
        else if (mc.screen instanceof NetEaseLoginScreen login && login.parent() instanceof OrchestraScreen screen)
            { if (screen.matches(data)) screen.accept(data); }
    }
    private boolean matches(CompoundTag data) {
        return data.hasUUID("Session") && token.equals(data.getUUID("Session")) && requestId == data.getLong("RequestId");
    }
    public static void error(String message) {
        if (Minecraft.getInstance().screen instanceof OrchestraScreen screen) screen.message = message;
    }
    private void accept(CompoundTag data) {
        waiting = false;
        token = data.getUUID("Session"); entity = data.getUUID("Entity");
        selected = data.getInt("Selected"); playing = data.getBoolean("Playing"); following = data.getBoolean("Following");
        try { mode = OrchestraEntity.Mode.valueOf(data.getString("Mode")); } catch (IllegalArgumentException ignored) {}
        try { buff = OrchestraEntity.Buff.valueOf(data.getString("Buff")); } catch (IllegalArgumentException ignored) {}
        effectChoices.clear();
        for(Tag choice:data.getList("EffectChoices",Tag.TAG_STRING)) effectChoices.add(choice.getAsString());
        effectIndex=data.contains("EffectIndex") ? data.getInt("EffectIndex") : buff.ordinal();
        tracks.clear();
        for (Tag entry : data.getList("Tracks", Tag.TAG_COMPOUND)) {
            TrackMetadata track = TrackMetadata.load((CompoundTag) entry); if (track != null) tracks.add(track);
        }
    }
    @Override protected void init() {
        panelW = Math.min(440, width - 12); panelH = Math.min(315, height - 12);
        left = (width - panelW) / 2; top = (height - panelH) / 2;
        listTop = top + 101; listBottom = top + panelH - 53;
        visibleRows = Math.max(1, (listBottom - listTop) / 21);
        scroll = Math.max(0, Math.min(scroll, Math.max(0, tracks.size() - visibleRows)));
        link = new EditBox(font, left + 12, top + 29, panelW - 130, 20, Component.translatable("gui.doraemon_gadgets.netease_song_link"));
        link.setMaxLength(512); addRenderableWidget(link);
        addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.add_song"), b -> addLink()).bounds(left + panelW - 112, top + 29, 100, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.netease_login"), b -> minecraft.setScreen(new NetEaseLoginScreen(this)))
                .bounds(left + 12, top + 54, 90, 20).build());
        int modeW = (panelW - 119) / 2;
        addRenderableWidget(Button.builder(Component.literal(Component.translatable("gui.doraemon_gadgets.mode").getString() + modeName()), b -> action(OrchestraNetwork.Action.MODE,
                (mode.ordinal() + 1) % OrchestraEntity.Mode.values().length))
                .bounds(left + 107, top + 54, modeW, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Buff：" + buffName()), b -> action(OrchestraNetwork.Action.BUFF,
                (effectIndex + 1) % Math.max(3,effectChoices.size())))
                .bounds(left + 112 + modeW, top + 54, panelW - 124 - modeW, 20).build());
        int controls = left + (panelW - 292) / 2, controlY = top + panelH - 48;
        addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.previous"), b -> action(OrchestraNetwork.Action.PREVIOUS, 0))
                .bounds(controls, controlY, 44, 20).build());
        addRenderableWidget(Button.builder(Component.literal(playing ? Component.translatable("gui.doraemon_gadgets.stop").getString() : Component.translatable("gui.doraemon_gadgets.play").getString()), b ->
                action(playing ? OrchestraNetwork.Action.STOP : OrchestraNetwork.Action.START, 0))
                .bounds(controls + 48, controlY, 80, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.next"), b -> action(OrchestraNetwork.Action.NEXT, 0))
                .bounds(controls + 132, controlY, 44, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.retrieve_91"), b -> action(OrchestraNetwork.Action.RECALL, 0))
                .bounds(controls + 180, controlY, 64, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.close"), b -> onClose())
                .bounds(controls + 248, controlY, 44, 20).build());
    }
    private void rebuild() {
        String text = link == null ? "" : link.getValue();
        clearWidgets(); init(); link.setValue(text);
    }
    private void action(OrchestraNetwork.Action action, int number) {
        if (token != null && entity != null && (!waiting || action == OrchestraNetwork.Action.CLOSE)) {
            waiting = true; waitingTicks = 0;
            OrchestraNetwork.request(token, entity, action, number, null, ++requestId);
        }
    }
    private void addLink() {
        if (resolving || waiting || link.getValue().isBlank()) return;
        resolving = true; message = Component.translatable("gui.doraemon_gadgets.resolving_song").getString();
        long attempt = ++revision;
        MusicLinkResolver.resolve(link.getValue()).whenComplete((track, error) -> minecraft.execute(() -> {
            if (revision != attempt || minecraft.screen != this) return;
            resolving = false;
            if (error != null) { message = Component.translatable("gui.doraemon_gadgets.cannot_resolve_the_link_check_the_netease_song_link").getString(); return; }
            waiting = true; waitingTicks = 0;
            OrchestraNetwork.request(token, entity, OrchestraNetwork.Action.ADD, 0, track, ++requestId);
            link.setValue(""); message = Component.translatable("gui.doraemon_gadgets.song_submitted").getString() + track.name();
        }));
    }
    private String modeName() { return switch (mode) { case REPEAT_ONE -> Component.translatable("gui.doraemon_gadgets.repeat_one").getString(); case ORDER -> Component.translatable("gui.doraemon_gadgets.in_order").getString(); case SHUFFLE -> Component.translatable("gui.doraemon_gadgets.shuffle").getString(); }; }
    private String buffName() {
        if(effectIndex>=0 && effectIndex<effectChoices.size()) {
            var id=net.minecraft.resources.ResourceLocation.tryParse(effectChoices.get(effectIndex));
            var effect=id==null ? null : net.minecraftforge.registries.ForgeRegistries.MOB_EFFECTS.getValue(id);
            if(effect!=null) return Component.translatable(effect.getDescriptionId()).getString();
        }
        return switch (buff) { case HASTE -> Component.translatable("gui.doraemon_gadgets.haste").getString(); case SPEED -> Component.translatable("gui.doraemon_gadgets.speed").getString(); case STRENGTH -> Component.translatable("gui.doraemon_gadgets.strength").getString(); };
    }
    private String fit(String text, int pixels) { return font.width(text) <= pixels ? text : font.plainSubstrByWidth(text, pixels - 10) + "…"; }
    @Override public void render(GuiGraphics gui, int mouseX, int mouseY, float partial) {
        renderBackground(gui);
        gui.fill(left, top, left + panelW, top + panelH, 0xff20212b);
        gui.renderOutline(left, top, panelW, panelH, 0xffd7a8cd);
        gui.drawCenteredString(font, title, left + panelW / 2, top + 9, 0xfff5d3e8);
        String status = (NetEaseSession.get().loggedIn() ? Component.translatable("gui.doraemon_gadgets.netease_signed_in").getString() : Component.translatable("gui.doraemon_gadgets.netease_signed_out").getString()) + " · "
                + (playing ? following ? Component.translatable("gui.doraemon_gadgets.playing_while_following").getString() : Component.translatable("gui.doraemon_gadgets.playing_in_place").getString() : Component.translatable("gui.doraemon_gadgets.idle").getString()) + Component.translatable("gui.doraemon_gadgets.buff_range_15_blocks").getString();
        gui.drawString(font, fit(status, panelW - 24), left + 12, top + 82, 0xffb5d5bd, false);
        gui.fill(left + 11, listTop, left + panelW - 11, listBottom, 0xff14161d);
        gui.enableScissor(left + 12, listTop, left + panelW - 12, listBottom);
        if (tracks.isEmpty()) gui.drawString(font, Component.translatable("gui.doraemon_gadgets.no_songs_yet_paste_a_netease_song_link").getString(), left + 20, listTop + 12, 0xff888888, false);
        for (int i = scroll; i < Math.min(tracks.size(), scroll + visibleRows); i++) {
            TrackMetadata track = tracks.get(i);
            int rowY = listTop + 2 + (i - scroll) * 21;
            if (i == selected) gui.fill(left + 14, rowY, left + panelW - 14, rowY + 20, 0xff55445c);
            String row = (i == selected ? "▶ " : "   ") + fit(track.name(), Math.max(60, panelW - 272))
                    + " / " + fit(track.artist(), Math.max(45, panelW - 331));
            gui.drawString(font, row, left + 19, rowY + 6, 0xffeeeeee, false);
            int duration = track.durationSeconds();
            gui.drawString(font, "%d:%02d".formatted(duration / 60, duration % 60), left + panelW - 95, rowY + 6, 0xffbfc1c9, false);
            gui.fill(left + panelW - 55, rowY + 2, left + panelW - 13, rowY + 18, 0xff704454);
            gui.drawCenteredString(font, Component.translatable("gui.doraemon_gadgets.delete").getString(), left + panelW - 34, rowY + 6, 0xffffffff);
        }
        gui.disableScissor();
        gui.drawString(font, fit(message.isEmpty() ? Component.translatable("gui.doraemon_gadgets.tracks").getString() + tracks.size() + Component.translatable("gui.doraemon_gadgets.100_click_to_select_scroll_to_browse").getString() : message, panelW - 24),
                left + 12, top + panelH - 21, 0xffffb7a1, false);
        super.render(gui, mouseX, mouseY, partial);
    }
    @Override public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0 && mouseX >= left + 14 && mouseX < left + panelW - 14 && mouseY >= listTop + 2 && mouseY < listBottom) {
            int index = scroll + ((int) mouseY - listTop - 2) / 21;
            if (index < tracks.size()) action(mouseX >= left + panelW - 55 ? OrchestraNetwork.Action.DELETE : OrchestraNetwork.Action.SELECT, index);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
    @Override public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        scroll = Math.max(0, Math.min(Math.max(0, tracks.size() - visibleRows), scroll - (int) Math.signum(delta)));
        return true;
    }
    @Override public void tick() {
        link.tick();
        if (waiting && ++waitingTicks >= 200) {
            if (minecraft.player != null) minecraft.player.displayClientMessage(Component.translatable("message.doraemon_gadgets.request_timeout"), true);
            onClose();
        }
    }
    @Override public void removed() { revision++; resolving = false; super.removed(); }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() {
        if (token != null && entity != null) action(OrchestraNetwork.Action.CLOSE, 0);
        super.onClose();
    }
}
