package dev.xiaoye.doraemon.anywheredoor;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.network.DoorNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.*;

/** Short-lived authorization sessions, separate from persistent door/waypoint data. */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class DoorConfigService {
    private record Session(UUID token, ResourceLocation dimension, BlockPos pos, UUID doorId) {}
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    public static void tell(ServerPlayer p, String message) { p.displayClientMessage(Component.literal(message), true); }
    public static boolean near(ServerPlayer p, AnywhereDoorBlockEntity door) {
        return p.isAlive() && !p.isSpectator() && door.getLevel() == p.level() && !door.isRemoved()
                && p.distanceToSqr(door.getBlockPos().getX() + .5, door.getBlockPos().getY() + 1, door.getBlockPos().getZ() + .5) <= 64
                && AnywhereDoorBlock.complete(p.level(), door.getBlockPos()) && p.level().mayInteract(p, door.getBlockPos());
    }
    public static void open(ServerPlayer p, AnywhereDoorBlockEntity door) {
        if (!near(p, door)) return;
        if (!p.getUUID().equals(door.owner)) {
            tell(p, door.pairId != null && door.peerPos != null ? "当前连接 ⇄ " + door.peerPos.toShortString() + "；回收后重新配置"
                    : "只有放置者可以配置这扇任意门；私人路径点不会共享。"); return;
        }
        publish(p, door, true, "");
    }
    private static void publish(ServerPlayer p, AnywhereDoorBlockEntity door, boolean open, String message) {
        publish(p, door, open, message, null, 0);
    }
    private static void publish(ServerPlayer p, AnywhereDoorBlockEntity door, boolean open, String message, UUID replyTo, long requestId) {
        Session s = new Session(UUID.randomUUID(), p.level().dimension().location(), door.getBlockPos(), door.doorId);
        SESSIONS.put(p.getUUID(), s);
        CompoundTag tag = new CompoundTag(); tag.putUUID("Session", s.token); tag.putBoolean("Open", open);
        if (replyTo != null) tag.putUUID("ReplyTo", replyTo);
        tag.putLong("RequestId", requestId);
        tag.putLong("Pos", s.pos.asLong()); tag.putString("Dimension", s.dimension.toString()); tag.putString("Message", message);
        tag.putBoolean("Connected", door.pairId != null);
        if (door.peerPos != null) tag.putString("Connection", "已连接 ⇄ " + door.peerPos.toShortString() + "；回收后重新配置");
        WaypointData data = WaypointData.get(p.server);
        Waypoint bound = data.find(p.getUUID(), door.binding);
        tag.putString("Binding", door.binding == null ? "未绑定" : bound == null ? "目标不可用（路径点已不存在或不属于你）" : bound.name());
        tag.putString("Status", bound != null && p.server.getLevel(net.minecraft.resources.ResourceKey.create(
                net.minecraft.core.registries.Registries.DIMENSION, bound.dimension())) == null ? "目标维度不可用" : "");
        if (door.binding != null) tag.putUUID("BindingId", door.binding);
        ListTag list = new ListTag(); data.list(p.getUUID()).forEach(w -> list.add(w.save())); tag.put("Waypoints", list);
        DoorNetwork.send(p, tag);
    }
    public static void handle(ServerPlayer p, DoorNetwork.Request r) {
        Session s = SESSIONS.get(p.getUUID());
        if (s == null || !s.token.equals(r.session())) {
            CompoundTag rejected = new CompoundTag(); rejected.putUUID("ReplyTo", r.session());
            rejected.putLong("RequestId", r.requestId()); rejected.putBoolean("Rejected", true);
            DoorNetwork.send(p, rejected); return;
        }
        if (r.action() == DoorNetwork.Action.CLOSE) { SESSIONS.remove(p.getUUID()); return; }
        AnywhereDoorBlockEntity door = resolve(p, s);
        if (door == null) { close(p); return; }
        WaypointData data = WaypointData.get(p.server);
        String message = "";
        switch (r.action()) {
            case CREATE -> {
                if (data.create(p.getUUID(), r.name(), r.note(), p.level().dimension().location(), door.getBlockPos(),
                        door.getBlockState().getValue(AnywhereDoorBlock.FACING)) == null) message = "名称不能为空；每位玩家最多保存 512 个路径点。";
            }
            case EDIT -> { if (!data.edit(p.getUUID(), r.waypoint(), r.name(), r.note())) message = "保存失败：名称为空或路径点已不存在。"; }
            case DELETE -> { if (!data.delete(p.getUUID(), r.waypoint())) message = "路径点已不存在。"; }
            case BIND -> {
                Waypoint w = data.find(p.getUUID(), r.waypoint());
                if (door.pairId != null) message = "已连接的任意门必须先回收后再配置。";
                else if (w == null) message = "路径点已不存在，请重新选择。";
                else if (p.server.getLevel(net.minecraft.resources.ResourceKey.create(
                        net.minecraft.core.registries.Registries.DIMENSION, w.dimension())) == null) message = "目标维度未加载或对应模组已移除。";
                else { door.binding = w.id(); door.setChanged(); tell(p, "已绑定：" + w.name()); close(p); DoorTravelService.prepare(p,door); return; }
            }
            default -> { }
        }
        publish(p, door, false, message, r.session(), r.requestId());
    }
    private static AnywhereDoorBlockEntity resolve(ServerPlayer p, Session s) {
        if (!s.dimension.equals(p.level().dimension().location()) || !p.level().hasChunkAt(s.pos)) return null;
        AnywhereDoorBlockEntity door = AnywhereDoorBlock.at(p.level(), s.pos);
        return door != null && door.doorId.equals(s.doorId) && p.getUUID().equals(door.owner) && near(p, door) ? door : null;
    }
    private static void close(ServerPlayer p) {
        Session session = SESSIONS.remove(p.getUUID());
        if (session == null) return;
        CompoundTag tag = new CompoundTag(); tag.putUUID("Session", session.token); tag.putBoolean("Close", true); DoorNetwork.send(p, tag);
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent e) {
        if (e.phase == TickEvent.Phase.END && e.player instanceof ServerPlayer p && p.tickCount % 20 == 0) {
            Session s = SESSIONS.get(p.getUUID()); if (s != null && resolve(p, s) == null) close(p);
        }
    }
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent e) { SESSIONS.remove(e.getEntity().getUUID()); }
    @SubscribeEvent public static void stopped(ServerStoppedEvent e) { SESSIONS.clear(); }
    private DoorConfigService() {}
}
