package dev.xiaoye.doraemon.retrieval;

import dev.xiaoye.doraemon.retrieval.RetrievalBagData.*;
import dev.xiaoye.doraemon.network.RetrievalBagNetwork;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** The held bag, GUI session and active menu are checked before every request. */
public final class RetrievalBagService {
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    private static final Map<UUID, FirstCorner> CORNERS = new HashMap<>();
    private static final class Session {
        final UUID token = UUID.randomUUID(), bag;
        final InteractionHand hand;
        String pending = "";
        BlockPos first, second, anchor;
        ResourceLocation dimension;
        long lastRequest, windowTick;
        int requestsInWindow;
        Session(UUID bag, InteractionHand hand) { this.bag = bag; this.hand = hand; }
    }
    private record FirstCorner(UUID bag, ResourceLocation dimension, BlockPos pos) {}
    public static UUID heldId(ServerPlayer player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        return stack.is(GadgetRegistry.RETRIEVAL_BAG.get()) ? RetrievalBagItem.ensureId(stack) : null;
    }
    public static boolean holds(ServerPlayer player, UUID bag) {
        return bag != null && (bag.equals(heldId(player, InteractionHand.MAIN_HAND)) || bag.equals(heldId(player, InteractionHand.OFF_HAND)));
    }
    public static boolean carries(ServerPlayer player, UUID bag) {
        if (bag == null) return false;
        for (ItemStack stack : player.getInventory().items) if (stack.is(GadgetRegistry.RETRIEVAL_BAG.get()) && bag.equals(RetrievalBagItem.id(stack))) return true;
        return player.getOffhandItem().is(GadgetRegistry.RETRIEVAL_BAG.get()) && bag.equals(RetrievalBagItem.id(player.getOffhandItem()));
    }
    public static void tell(ServerPlayer player, String message) { player.displayClientMessage(Component.literal(message), true); }
    private static String clean(String text) {
        StringBuilder result = new StringBuilder();
        text.codePoints().filter(c -> !Character.isISOControl(c) && c != 167).limit(48).forEach(result::appendCodePoint);
        return result.toString().strip();
    }
    public static void open(ServerPlayer player, InteractionHand hand) {
        UUID bagId = heldId(player, hand); if (bagId == null || !player.isAlive() || player.isSpectator()) return;
        player.closeContainer();
        Session session = new Session(bagId, hand); SESSIONS.put(player.getUUID(), session);
        openItems(player, session);
    }
    private static void openItems(ServerPlayer player, Session session) {
        net.minecraftforge.network.NetworkHooks.openScreen(player, new net.minecraft.world.SimpleMenuProvider(
                (id, inventory, owner) -> new RetrievalBagMenu(id, inventory, session.bag), Component.literal("取物皮包")),
                buf -> buf.writeUUID(session.bag));
        SESSIONS.put(player.getUUID(), session); snapshot(player, session, false);
    }
    public static void menuClosed(UUID player, UUID bag) {
        Session session = SESSIONS.get(player);
        if (session != null && session.bag.equals(bag) && session.pending.isEmpty()) SESSIONS.remove(player);
    }
    public static void showManagement(ServerPlayer player) { refresh(player); }
    public static void targetBlock(ServerPlayer player, InteractionHand hand, BlockPos pos, Direction face) {
        UUID bagId = heldId(player, hand);
        if (bagId == null || face == null || !player.isAlive() || player.isSpectator()
                || player.getEyePosition().distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) > 64
                || !player.serverLevel().hasChunkAt(pos) || !player.getAbilities().mayBuild) return;
        if (!player.isShiftKeyDown()) {
            Bag bag = RetrievalBagData.get(player.server).bag(bagId);
            if (bag.selectedEntity != null) {
                EntityBinding animal = bag.entity(bag.selectedEntity);
                if (animal != null) RetrievalEntities.retrieveAt(player, bagId, animal, pos, face);
                else { bag.selectedEntity = null; RetrievalBagData.get(player.server).changed(); }
                return;
            }
            if (bag.selectedArea != null && !bag.selectedFluid.isEmpty()) {
                AreaBinding area = bag.area(bag.selectedArea);
                if (area == null) { clearFluid(bag); RetrievalBagData.get(player.server).changed(); return; }
                boolean moved = RetrievalAreas.moveFluid(player, area, bag.selectedFluid, pos, face);
                bag.selectedCount = RetrievalAreas.countFluid(player, area, bag.selectedFluid);
                if (moved) tell(player, "已移动一格液体源；剩余 " + bag.selectedCount + " 格。");
                else tell(player, bag.selectedCount == 0 ? "来源已耗尽，放置模式已结束。" : "无法在这里放置液体，来源保持不变。");
                if (bag.selectedCount == 0) clearFluid(bag);
                RetrievalBagData.get(player.server).changed(); return;
            }
            open(player, hand); return;
        }
        if (RetrievalContainers.isContainer(player.serverLevel(), pos)) {
            CORNERS.remove(player.getUUID()); preview(player);
            Session session = new Session(bagId, hand); session.pending = "CONTAINER";
            session.first = pos.immutable(); session.dimension = player.level().dimension().location();
            SESSIONS.put(player.getUUID(), session); snapshot(player, session, true); return;
        }
        FirstCorner previous = CORNERS.put(player.getUUID(), new FirstCorner(bagId, player.level().dimension().location(), pos.immutable()));
        if (previous == null || !previous.bag.equals(bagId) || !previous.dimension.equals(player.level().dimension().location())) {
            tell(player, "已设置区域角点 A；Shift + 右键设置角点 B（最大 8×8×8）。"); preview(player); return;
        }
        if (!RetrievalAreas.validSize(previous.pos, pos)) {
            tell(player, "区域超过 8×8×8；本次位置已作为新的角点 A。"); preview(player); return;
        }
        CORNERS.remove(player.getUUID());
        Session session = new Session(bagId, hand); session.pending = "AREA";
        session.first = RetrievalAreas.min(previous.pos, pos); session.second = RetrievalAreas.max(previous.pos, pos);
        session.anchor = pos.immutable();
        session.dimension = player.level().dimension().location();
        SESSIONS.put(player.getUUID(), session); snapshot(player, session, true);
    }
    public static void targetEntity(ServerPlayer player, InteractionHand hand, LivingEntity entity) {
        UUID bagId = heldId(player, hand); if (bagId == null) return;
        CORNERS.remove(player.getUUID()); preview(player);
        if (RetrievalEntities.bindHeld(player, bagId, entity)) tell(player, "已绑定「" + entity.getDisplayName().getString() + "」，生物继续留在世界中。");
        else tell(player, "无法绑定：目标不支持、距离过远，或已被绑定。");
    }
    public static void selectResource(ServerPlayer player, UUID bagId, RetrievalResources.Entry entry) {
        if (!holds(player, bagId)) return;
        Bag bag = RetrievalBagData.get(player.server).bag(bagId);
        if (entry.kind.equals("ENTITY")) {
            EntityBinding binding = bag.entity(entry.entity);
            if (binding == null || binding.status.equals("DEAD")) { tell(player, "这只生物已死亡，无法放出。"); return; }
            clearFluid(bag); bag.selectedEntity = binding.id;
            tell(player, "已选择「" + binding.name + "」；用皮包右键目标地面放出。");
        } else if (entry.kind.equals("FLUID")) {
            UUID id = entry.firstSource(); AreaBinding area = bag.area(id);
            int count = area == null ? 0 : RetrievalAreas.countFluid(player, area, entry.fluid);
            if (count <= 0) { tell(player, "来源已没有可用液体源。"); return; }
            bag.selectedEntity = null; bag.selectedArea = id; bag.selectedFluid = entry.fluid; bag.selectedCount = count;
            tell(player, "已选择液体来源「" + area.name + "」；用皮包右键方块连续放置，右键空气可取消或切换。");
        } else return;
        RetrievalBagData.get(player.server).changed(); player.closeContainer();
    }
    public static void request(ServerPlayer player, CompoundTag request) {
        Session session = SESSIONS.get(player.getUUID());
        if (session == null || !request.hasUUID("Session") || !session.token.equals(request.getUUID("Session"))
                || !session.bag.equals(heldId(player, session.hand)) || !player.isAlive() || player.isSpectator()) return;
        String action = request.getString("Action");
        if (action.equals("CLOSE")) { if (!session.pending.isEmpty()) { SESSIONS.remove(player.getUUID()); CORNERS.remove(player.getUUID()); preview(player); } return; }
        RetrievalBagMenu menu = player.containerMenu instanceof RetrievalBagMenu m && m.bagId().equals(session.bag) ? m : null;
        if (session.pending.isEmpty() && (menu == null || request.getInt("Menu") != menu.containerId)) return;
        long requestId = request.getLong("RequestId");
        if (requestId <= session.lastRequest) return;
        long now = player.serverLevel().getGameTime();
        if (now - session.windowTick >= 20 || now < session.windowTick) { session.windowTick = now; session.requestsInWindow = 0; }
        if (++session.requestsInWindow > 32) return;
        session.lastRequest = requestId;
        RetrievalBagData data = RetrievalBagData.get(player.server); Bag bag = data.bag(session.bag);
        UUID id = request.hasUUID("Id") ? request.getUUID("Id") : null;
        switch (action) {
            case "RESOURCE_CLICK" -> { if (menu != null) menu.clickResource(request.getInt("Revision"), request.getInt("Slot"), request.getInt("Button"), request.getBoolean("Shift")); return; }
            case "FILTER" -> {
                if (menu != null && (id == null || bag.container(id) != null || bag.entity(id) != null || bag.area(id) != null))
                    {
                        Set<String> matches = new HashSet<>();
                        ListTag list = request.getList("Matches", 8);
                        for (int i = 0; i < Math.min(4096, list.size()); i++) {
                            String key = list.getString(i);
                            if (key.length() <= 256 && ResourceLocation.tryParse(key) != null) matches.add(key);
                        }
                        menu.filter(id, clean(request.getString("Query")), matches);
                    }
                return;
            }
            case "REFRESH" -> { if (menu != null) menu.refresh(true); }
            case "BIND" -> {
                String name = clean(request.getString("Name"));
                if (name.isEmpty()) { tell(player, "名称不能为空。"); break; }
                if (!Objects.equals(session.dimension, player.level().dimension().location())) break;
                if (session.pending.equals("CONTAINER")) {
                    if (!RetrievalContainers.bind(player, session.bag, session.first, name)) { tell(player, "容器已变化、距离过远，或已绑定。"); break; }
                } else if (session.pending.equals("AREA")) {
                    if (!RetrievalAreas.validSize(session.first, session.second)
                            || player.getEyePosition().distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(session.anchor)) > 64) break;
                    boolean duplicate = bag.areas.stream().anyMatch(a -> a.dimension.equals(session.dimension)
                            && a.min.equals(session.first) && a.max.equals(session.second));
                    if (duplicate) { tell(player, "这个区域已经绑定。"); break; }
                    bag.areas.add(new AreaBinding(UUID.randomUUID(), name, session.dimension, session.first, session.second)); data.changed();
                } else break;
                session.pending = ""; CORNERS.remove(player.getUUID()); preview(player); openItems(player, session); return;
            }
            case "CANCEL" -> { session.pending = ""; CORNERS.remove(player.getUUID()); preview(player); openItems(player, session); return; }
            case "RENAME" -> {
                String name = clean(request.getString("Name")); if (name.isEmpty() || id == null) break;
                ContainerBinding container = bag.container(id); AreaBinding area = bag.area(id); EntityBinding entity = bag.entity(id);
                if (container != null) container.name = name;
                else if (area != null) area.name = name;
                else if (entity != null) { entity.name = name; entity.renamed = true; }
                data.changed(); if (menu != null) menu.refresh(true);
            }
            case "UNBIND" -> {
                if (id == null) break;
                ContainerBinding container = bag.container(id); EntityBinding entity = bag.entity(id); AreaBinding area = bag.area(id);
                if (container != null) bag.containers.remove(container);
                if (entity != null) {
                    if (entity.stored()) { tell(player, "旧版收存的生物请先放出，再解绑。"); break; }
                    bag.entities.remove(entity); RetrievalEntities.unbind(player, entity);
                    if (id.equals(bag.selectedEntity)) bag.selectedEntity = null;
                }
                if (area != null) { bag.areas.remove(area); if (id.equals(bag.selectedArea)) clearFluid(bag); }
                data.changed(); if (menu != null) menu.filter(null, "");
            }
            case "CANCEL_MODE" -> { bag.selectedEntity = null; clearFluid(bag); data.changed(); }
            default -> { return; }
        }
        snapshot(player, session, false);
    }
    public static void refresh(ServerPlayer player) {
        Session session = SESSIONS.get(player.getUUID());
        if (session != null && session.bag.equals(heldId(player, session.hand))) snapshot(player, session, false);
    }
    private static void snapshot(ServerPlayer player, Session session, boolean open) {
        Bag bag = RetrievalBagData.get(player.server).bag(session.bag);
        CompoundTag tag = new CompoundTag(); tag.putUUID("Session", session.token); tag.putBoolean("Open", open);
        tag.putLong("RequestId", session.lastRequest); tag.putString("Pending", session.pending);
        if (!session.pending.isEmpty()) {
            tag.putString("DefaultName", (session.pending.equals("AREA") ? "区域 " : "容器 ") + session.first.toShortString());
            if (session.pending.equals("AREA")) {
                tag.putString("AreaSize", size(session.first, session.second));
                tag.putLong("First", session.first.asLong()); tag.putLong("Second", session.second.asLong());
                tag.putString("Dimension", session.dimension.toString()); tag.putUUID("Bag", session.bag);
            }
        }
        RetrievalBagMenu menu = player.containerMenu instanceof RetrievalBagMenu m && m.bagId().equals(session.bag) ? m : null;
        ListTag bindings = new ListTag();
        for (ContainerBinding binding : bag.containers) {
            CompoundTag row = binding.save(); row.putString("Kind", "CONTAINER"); row.putLong("Position", binding.first.asLong());
            row.putString("Status", menu == null ? "UNLOADED" : menu.status(binding.id)); bindings.add(row);
        }
        for (EntityBinding binding : bag.entities) {
            CompoundTag row = binding.summary(); row.putString("Kind", "ENTITY"); row.putString("Status", RetrievalEntities.status(player, binding)); bindings.add(row);
        }
        for (AreaBinding binding : bag.areas) {
            CompoundTag row = binding.save(); row.putString("Kind", "AREA"); row.putLong("Position", binding.min.asLong());
            row.putString("Size", size(binding.min, binding.max)); row.putString("Status", menu == null ? "UNLOADED" : menu.status(binding.id)); bindings.add(row);
        }
        tag.put("Bindings", bindings);
        if (bag.selectedArea != null) tag.putUUID("SelectedArea", bag.selectedArea);
        if (bag.selectedEntity != null) tag.putUUID("SelectedEntity", bag.selectedEntity);
        tag.putString("SelectedFluid", bag.selectedFluid); tag.putInt("SelectedCount", bag.selectedCount);
        if (menu != null) menu.appendSnapshot(tag);
        RetrievalBagNetwork.snapshot(player, tag);
    }
    private static String size(BlockPos min, BlockPos max) { return (max.getX() - min.getX() + 1) + "×" + (max.getY() - min.getY() + 1) + "×" + (max.getZ() - min.getZ() + 1); }
    private static void preview(ServerPlayer player) {
        CompoundTag tag = new CompoundTag(); tag.putBoolean("Preview", true);
        FirstCorner corner = CORNERS.get(player.getUUID());
        if (corner != null) { tag.putLong("First", corner.pos.asLong()); tag.putString("Dimension", corner.dimension.toString()); tag.putUUID("Bag", corner.bag); }
        RetrievalBagNetwork.snapshot(player, tag);
    }
    public static void logout(UUID player) { SESSIONS.remove(player); CORNERS.remove(player); }
    public static void stop() { SESSIONS.clear(); CORNERS.clear(); }
    public static void hint(ServerPlayer player) {
        UUID id = heldId(player, InteractionHand.MAIN_HAND); if (id == null) id = heldId(player, InteractionHand.OFF_HAND);
        if (id == null) return;
        Bag bag = RetrievalBagData.get(player.server).findBag(id); if (bag == null) return;
        if (bag.selectedEntity != null) {
            EntityBinding entity = bag.entity(bag.selectedEntity);
            if (entity != null) tell(player, "取物皮包：待放出「" + entity.name + "」；右键地面放出，右键空气取消或切换。");
        } else if (bag.selectedArea != null && !bag.selectedFluid.isEmpty()) tell(player, "取物皮包："
                + RetrievalAreas.fluidName(bag.selectedFluid).getString() + " ×" + bag.selectedCount + "格；右键方块放置，右键空气取消或切换。");
    }
    private static void clearFluid(Bag bag) { bag.selectedArea = null; bag.selectedFluid = ""; bag.selectedCount = 0; }
    private RetrievalBagService() {}
}
