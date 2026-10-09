package dev.xiaoye.doraemon.client.door;

import dev.xiaoye.doraemon.anywheredoor.Waypoint;
import dev.xiaoye.doraemon.network.DoorNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

/** Client-only view. Sorting never mutates the server's waypoint records. */
public final class DoorScreen extends Screen {
    private enum Mode { LIST, EDIT, DELETE }
    private static final String[] SORTS = {"gui.doraemon_gadgets.distance_ascending", "gui.doraemon_gadgets.newest_first", "gui.doraemon_gadgets.oldest_first", "gui.doraemon_gadgets.name_a_to_z", "gui.doraemon_gadgets.name_z_to_a"};
    private final Map<ResourceLocation, Integer> sorts = new HashMap<>();
    private final Set<ResourceLocation> folded = new HashSet<>();
    private final List<Waypoint> waypoints = new ArrayList<>();
    private record Row(ResourceLocation dimension, Waypoint waypoint, int offset, int height) {}
    private final List<Row> rows = new ArrayList<>();
    private UUID session;
    private ResourceLocation dimension;
    private BlockPos doorPos;
    private String binding = "", status = "", connection = "", message = "";
    private boolean connected, pending;
    private long requestId;
    private int pendingTicks;
    private Mode mode = Mode.LIST;
    private Waypoint selected;
    private int x, y, panelWidth, panelHeight, top, bottom, scroll, contentHeight;
    private EditBox name, note;
    private Button save;

    public DoorScreen(CompoundTag data) { super(Component.translatable("gui.doraemon_gadgets.anywhere_door")); accept(data); }
    public static void receive(CompoundTag data) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (data.getBoolean("Close")) {
            if (mc.screen instanceof DoorScreen screen && data.hasUUID("Session") && screen.session.equals(data.getUUID("Session"))) mc.setScreen(null);
            return;
        }
        if (data.getBoolean("Open")) mc.setScreen(new DoorScreen(data));
        else if (mc.screen instanceof DoorScreen screen) {
            if (!data.hasUUID("ReplyTo") || !screen.session.equals(data.getUUID("ReplyTo"))
                    || screen.requestId != data.getLong("RequestId")) return;
            if (data.getBoolean("Rejected")) { screen.timeout(); return; }
            screen.accept(data); screen.pending = false;
            if (screen.message.isEmpty()) screen.mode = Mode.LIST;
            screen.rebuildWidgets();
        }
    }
    private void accept(CompoundTag data) {
        session = data.getUUID("Session"); doorPos = BlockPos.of(data.getLong("Pos"));
        dimension = ResourceLocation.tryParse(data.getString("Dimension"));
        binding = data.getString("Binding"); status = data.getString("Status");
        connection = data.getString("Connection"); message = data.getString("Message"); connected = data.getBoolean("Connected");
        waypoints.clear();
        for (Tag t : data.getList("Waypoints", Tag.TAG_COMPOUND)) { Waypoint w = Waypoint.load((CompoundTag)t); if (w != null) waypoints.add(w); }
    }
    @Override protected void init() {
        String oldName = name == null ? null : name.getValue(), oldNote = note == null ? null : note.getValue();
        panelWidth = Math.min(560, width - 12); panelHeight = Math.min(440, height - 12);
        x = (width - panelWidth) / 2; y = (height - panelHeight) / 2; top = y + 102; bottom = y + panelHeight - 38;
        if (mode == Mode.LIST) {
            addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.add_current_location"), b -> edit(null)).bounds(x + 10, y + 76, Math.min(190, panelWidth - 20), 20).build());
            addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.close"), b -> onClose()).bounds(x + panelWidth - 62, y + panelHeight - 27, 52, 20).build());
            rebuildRows();
        } else if (mode == Mode.EDIT) {
            name = new EditBox(font, x + 16, y + 70, panelWidth - 32, 20, Component.translatable("gui.doraemon_gadgets.waypoint_name"));
            name.setMaxLength(64); name.setValue(oldName != null ? oldName : selected == null ? Component.translatable("gui.doraemon_gadgets.new_waypoint").getString() : selected.name()); addRenderableWidget(name);
            note = new EditBox(font, x + 16, y + 116, panelWidth - 32, 20, Component.translatable("gui.doraemon_gadgets.waypoint_note"));
            note.setMaxLength(256); note.setValue(oldNote != null ? oldNote : selected == null ? "" : selected.note()); addRenderableWidget(note);
            save = addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.save"), b -> submit(selected == null ? DoorNetwork.Action.CREATE : DoorNetwork.Action.EDIT,
                    selected == null ? null : selected.id(), name.getValue(), note.getValue())).bounds(x + panelWidth - 122, y + panelHeight - 27, 52, 20).build());
            save.active = !pending && !name.getValue().isBlank(); setInitialFocus(name);
            addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.cancel"), b -> back()).bounds(x + panelWidth - 62, y + panelHeight - 27, 52, 20).build());
        } else {
            addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.confirm_deletion"), b -> submit(DoorNetwork.Action.DELETE, selected.id(), "", ""))
                    .bounds(x + panelWidth - 148, y + panelHeight - 27, 78, 20).build());
            addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.cancel"), b -> back()).bounds(x + panelWidth - 62, y + panelHeight - 27, 52, 20).build());
        }
    }
    private void edit(Waypoint w) { selected = w; mode = Mode.EDIT; name = null; note = null; message = ""; rebuildWidgets(); }
    private void back() { mode = Mode.LIST; name = null; note = null; message = ""; rebuildWidgets(); }
    private void submit(DoorNetwork.Action action, UUID id, String title, String memo) {
        if (pending) return; pending = true; pendingTicks = 0;
        DoorNetwork.request(session, action, id, title, memo, ++requestId);
    }
    private void rebuildRows() {
        rows.clear(); int offset = 0;
        Set<ResourceLocation> dims = new TreeSet<>(Comparator.comparingInt((ResourceLocation d) -> d.equals(dimension) ? 0 : 1).thenComparing(ResourceLocation::toString));
        dims.add(dimension); waypoints.forEach(w -> dims.add(w.dimension()));
        for (ResourceLocation dim : dims) {
            rows.add(new Row(dim, null, offset, 28)); offset += 28;
            if (folded.contains(dim)) continue;
            int sorting = sorts.getOrDefault(dim, 0);
            if (sorting == 0 && !dim.equals(dimension)) sorting = 1;
            Comparator<Waypoint> order = switch (sorting) {
                case 0 -> Comparator.comparingDouble(this::distance);
                case 2 -> Comparator.comparingLong(Waypoint::createdAt);
                case 3 -> Comparator.comparing(Waypoint::name, String.CASE_INSENSITIVE_ORDER);
                case 4 -> Comparator.comparing(Waypoint::name, String.CASE_INSENSITIVE_ORDER).reversed();
                default -> Comparator.comparingLong(Waypoint::createdAt).reversed();
            };
            for (Waypoint w : waypoints.stream().filter(w -> w.dimension().equals(dim)).sorted(order.thenComparing(w -> w.id().toString())).toList()) {
                rows.add(new Row(dim, w, offset, 40)); offset += 40;
            }
        }
        contentHeight = offset; scroll = Math.max(0, Math.min(scroll, Math.max(0, contentHeight - (bottom - top))));
    }
    private double distance(Waypoint w) { return minecraft.player == null ? 0 : Math.sqrt(minecraft.player.distanceToSqr(w.pos().getX()+.5,w.pos().getY(),w.pos().getZ()+.5)); }
    private static String dimensionName(ResourceLocation d) {
        return switch (d.toString()) { case "minecraft:overworld" -> Component.translatable("gui.doraemon_gadgets.overworld").getString(); case "minecraft:the_nether" -> Component.translatable("gui.doraemon_gadgets.the_nether").getString(); case "minecraft:the_end" -> Component.translatable("gui.doraemon_gadgets.the_end").getString(); default -> d.toString(); };
    }
    private String fit(String s, int max) { return font.width(s) <= max ? s : font.plainSubstrByWidth(s, Math.max(1, max - font.width("…"))) + "…"; }
    private void text(GuiGraphics g, String s, int px, int py, int color) { g.drawString(font, s, px, py, color, false); }
    private void smallButton(GuiGraphics g, String label, int px, int py, int w, int mx, int my) {
        boolean hover = mx >= px && mx < px + w && my >= py && my < py + 20;
        g.fill(px, py, px+w, py+20, hover ? 0xff8a5a75 : 0xff55515b);
        g.renderOutline(px, py, w, 20, 0xffaaa3ae); g.drawCenteredString(font, label, px+w/2, py+6, 0xffffff);
    }
    @Override public void render(GuiGraphics g, int mx, int my, float partial) {
        renderBackground(g); g.fill(x, y, x+panelWidth, y+panelHeight, 0xff24212a); g.renderOutline(x,y,panelWidth,panelHeight,0xffd787ad);
        g.drawCenteredString(font, mode == Mode.LIST ? title : Component.literal(mode == Mode.EDIT ? Component.translatable("gui.doraemon_gadgets.edit_waypoint").getString() : Component.translatable("gui.doraemon_gadgets.delete_waypoint_24").getString()), x+panelWidth/2,y+10,0xfff1c8);
        if (mode == Mode.LIST) {
            text(g, fit(Component.translatable("gui.doraemon_gadgets.dimension").getString()+dimensionName(dimension),panelWidth-20),x+10,y+28,0xdddddd);
            text(g, fit(Component.translatable("gui.doraemon_gadgets.bound_to").getString()+binding,panelWidth-20),x+10,y+43,0xffffff);
            text(g, fit(connected ? connection : status.isEmpty() ? Component.translatable("gui.doraemon_gadgets.click_to_bind_gray_entries_allow_edits_scroll_to_browse").getString() : status,panelWidth-20),x+10,y+59,connected ? 0xffd77d : 0xc9a3bb);
            g.fill(x+8,top,x+panelWidth-8,bottom,0xff16141b);
            g.enableScissor(x+8,top,x+panelWidth-8,bottom);
            for (Row row : rows) {
                int ry = top + row.offset - scroll;
                if (ry + row.height <= top || ry >= bottom) continue;
                if (row.waypoint == null) {
                    g.fill(x+9,ry,x+panelWidth-9,ry+26,0xff423343);
                    String heading=(folded.contains(row.dimension) ? "▶ " : "▼ ")+dimensionName(row.dimension);
                    text(g,fit(heading,panelWidth-138),x+14,ry+8,0xffd5e8);
                    int sort=sorts.getOrDefault(row.dimension,0);
                    String sortName = sort==0 && !row.dimension.equals(dimension) ? Component.translatable("gui.doraemon_gadgets.newest_other_dimension").getString() : Component.translatable(SORTS[sort]).getString();
                    smallButton(g,sortName,x+panelWidth-124,ry+3,108,mx,my);
                } else {
                    Waypoint w=row.waypoint; boolean same=row.dimension.equals(dimension); boolean hover=mx>=x+10&&mx<x+panelWidth-114&&my>=ry&&my<ry+40;
                    if (hover) g.fill(x+10,ry,x+panelWidth-10,ry+39,0xff39303d);
                    text(g,fit(w.name(),panelWidth-138),x+15,ry+5,!connected?0xffffff:0x888888);
                    String coords=w.pos().getX()+", "+w.pos().getY()+", "+w.pos().getZ()+(same ? String.format(Locale.ROOT,"  · %.0fm",distance(w)) : "  · "+dimensionName(w.dimension()));
                    text(g,fit(coords,panelWidth-138),x+15,ry+23,0xa4a0aa);
                    smallButton(g,Component.translatable("gui.doraemon_gadgets.edit").getString(),x+panelWidth-112,ry+10,44,mx,my); smallButton(g,Component.translatable("gui.doraemon_gadgets.delete").getString(),x+panelWidth-62,ry+10,44,mx,my);
                }
            }
            g.disableScissor();
            if(contentHeight>bottom-top) {
                int track=bottom-top, thumb=Math.max(10,track*track/contentHeight);
                int sy=top+(track-thumb)*scroll/Math.max(1,contentHeight-track);
                g.fill(x+panelWidth-7,sy,x+panelWidth-4,sy+thumb,0xffd787ad);
            }
        } else if(mode==Mode.EDIT) {
            text(g,Component.translatable("gui.doraemon_gadgets.name_required_up_to_64_characters").getString(),x+16,y+54,0xdddddd);
            text(g,Component.translatable("gui.doraemon_gadgets.note_optional_up_to_256_characters").getString(),x+16,y+100,0xdddddd);
            text(g,fit(selected==null?Component.translatable("gui.doraemon_gadgets.location_current_door").getString()+doorPos.toShortString():Component.translatable("gui.doraemon_gadgets.position_dimension_and_creation_time_remain_unchanged").getString(),panelWidth-32),x+16,y+147,0xbdb4c4);
        } else {
            g.drawWordWrap(font,Component.literal(Component.translatable("gui.doraemon_gadgets.delete_waypoint").getString()+selected.name()+Component.translatable("gui.doraemon_gadgets.21").getString()),x+16,y+55,panelWidth-32,0xffffff);
            g.drawWordWrap(font,Component.translatable("gui.doraemon_gadgets.unused_bindings_expire_existing_paired_doors_remain_unt"),x+16,y+105,panelWidth-32,0xc5b4c4);
        }
        text(g,fit(pending?Component.translatable("gui.doraemon_gadgets.waiting_for_server").getString():message,Math.max(10,panelWidth-170)),x+12,y+panelHeight-21,0xffb0a0);
        super.render(g,mx,my,partial);
        if(mode==Mode.LIST && my>=top && my<bottom && mx>=x+10 && mx<x+panelWidth-114) {
            for(Row r:rows) if(r.waypoint!=null&&my>=top+r.offset-scroll&&my<top+r.offset-scroll+r.height) {
                Waypoint w=r.waypoint; List<net.minecraft.util.FormattedCharSequence> lines=new ArrayList<>();
                lines.addAll(font.split(Component.literal(w.name()+"\n"+dimensionName(w.dimension())+" · "+w.pos().toShortString()),Math.min(280,panelWidth-20)));
                if(!w.note().isEmpty()) lines.addAll(font.split(Component.literal(Component.translatable("gui.doraemon_gadgets.note").getString()+w.note()),Math.min(280,panelWidth-20)));
                lines.addAll(font.split(Component.literal(Component.translatable("gui.doraemon_gadgets.created").getString()+DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm").format(Instant.ofEpochMilli(w.createdAt()).atZone(ZoneId.systemDefault()))),280));
                if(connected) lines.addAll(font.split(Component.translatable("gui.doraemon_gadgets.retrieve_the_connected_door_before_rebinding"),280));
                g.renderTooltip(font,lines,mx,my); break;
            }
        }
    }
    @Override public boolean mouseClicked(double mx,double my,int button) {
        if(pending) return true;
        if(mode==Mode.LIST && button==0 && mx>=x+10 && mx<x+panelWidth-10 && my>=top && my<bottom) {
            for(Row r:rows) if(my>=top+r.offset-scroll&&my<top+r.offset-scroll+r.height) {
                int ry=top+r.offset-scroll;
                if(r.waypoint==null) {
                    if(mx>=x+panelWidth-124) sorts.put(r.dimension,(sorts.getOrDefault(r.dimension,0)+1)%SORTS.length);
                    else if(!folded.remove(r.dimension)) folded.add(r.dimension);
                    rebuildRows(); return true;
                }
                if(my>=ry+10&&my<ry+30&&mx>=x+panelWidth-62) { selected=r.waypoint; mode=Mode.DELETE; rebuildWidgets(); }
                else if(my>=ry+10&&my<ry+30&&mx>=x+panelWidth-112) edit(r.waypoint);
                else if(mx<x+panelWidth-114 && !connected) submit(DoorNetwork.Action.BIND,r.waypoint.id(),"","");
                return true;
            }
        }
        return super.mouseClicked(mx,my,button);
    }
    @Override public boolean mouseScrolled(double mx,double my,double amount) {
        if(mode==Mode.LIST) { scroll=Math.max(0,Math.min(Math.max(0,contentHeight-(bottom-top)),scroll-(int)(amount*28))); return true; }
        return super.mouseScrolled(mx,my,amount);
    }
    @Override public void tick() {
        if (pending && ++pendingTicks >= 200) { timeout(); return; }
        if(mode==Mode.EDIT) { name.tick(); note.tick(); save.active=!pending&&!name.getValue().isBlank(); }
        if(minecraft.player==null||!minecraft.player.isAlive()||!minecraft.player.level().dimension().location().equals(dimension)) onClose();
    }
    private void timeout() {
        if (minecraft.player != null) minecraft.player.displayClientMessage(Component.translatable("message.doraemon_gadgets.request_timeout"), true);
        onClose();
    }
    @Override public boolean keyPressed(int key,int scan,int modifiers) {
        if(key==GLFW.GLFW_KEY_ESCAPE&&mode!=Mode.LIST&&!pending) { back();return true; }
        return super.keyPressed(key,scan,modifiers);
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { if(session!=null) DoorNetwork.request(session,DoorNetwork.Action.CLOSE,null,"",""); super.onClose(); }
}
