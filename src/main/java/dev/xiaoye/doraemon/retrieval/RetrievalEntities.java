package dev.xiaoye.doraemon.retrieval;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.retrieval.RetrievalBagData.EntityBinding;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import dev.xiaoye.doraemon.momotaro.MomotaroState;
import dev.xiaoye.doraemon.anywheredoor.DoorSafety;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.portal.PortalInfo;
import net.minecraftforge.common.util.ITeleporter;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.MobSpawnEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** A bag records an identity; the living mob remains in its normal world/chunk save. */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class RetrievalEntities {
    private static final Map<UUID, Pending> PENDING = new HashMap<>();
    private static final class Pending implements AutoCloseable {
        final UUID player, bag, binding;
        final ServerLevel level;
        final RetrievalChunks ticket;
        int ticks;
        boolean store;
        BlockPos target;
        ResourceLocation destinationDimension;
        Pending(ServerPlayer player, UUID bag, EntityBinding binding, ServerLevel level) {
            this.player = player.getUUID(); this.bag = bag; this.binding = binding.id; this.level = level;
            this.ticket = new RetrievalChunks(level, binding.lastPos, binding.lastPos);
        }
        public void close() { ticket.close(); }
    }
    public static boolean canBind(LivingEntity entity) {
        return entity.isAlive() && !entity.isMultipartEntity()
                && !entity.getType().is(dev.xiaoye.doraemon.compat.CompatTags.RETRIEVAL_ENTITY_DENIED)
                && !(entity instanceof Player) && !(entity instanceof ArmorStand)
                && entity.getType() != EntityType.ENDER_DRAGON && entity.getType() != EntityType.WITHER;
    }
    public static boolean bind(ServerPlayer player, UUID bagId, LivingEntity entity) {
        if (!canBind(entity) || !permitted(player, entity) || bound(player.server, entity) != null) return false;
        RetrievalBagData data = RetrievalBagData.get(player.server);
        UUID bindingId = UUID.randomUUID();
        ResourceLocation type = EntityType.getKey(entity.getType());
        EntityBinding binding = new EntityBinding(bindingId, entity.getUUID(), type,
                entity.getDisplayName().getString(), entity.level().dimension().location(), entity.blockPosition(),
                entity.getHealth(), entity.getMaxHealth());
        binding.customName = entity.hasCustomName();
        data.bag(bagId).entities.add(binding);
        entity.getPersistentData().putUUID(RetrievalBagData.ENTITY_BAG_ID, bagId);
        entity.getPersistentData().putUUID(RetrievalBagData.ENTITY_BINDING_ID, bindingId);
        data.changed(); return true;
    }
    public static boolean bindHeld(ServerPlayer player, UUID bagId, LivingEntity entity) {
        return RetrievalBagService.holds(player, bagId) && entity.level() == player.level()
                && player.distanceToSqr(entity) <= 64 && canStore(entity) && bind(player, bagId, entity);
    }
    private static boolean permitted(ServerPlayer player, LivingEntity entity) {
        UUID owner = entity instanceof OwnableEntity pet ? pet.getOwnerUUID() : null;
        UUID momotaroOwner = MomotaroState.ownerUuid(entity);
        return player.isAlive() && !player.isSpectator() && player.getAbilities().mayBuild
                && entity.level() instanceof ServerLevel level && level.mayInteract(player, entity.blockPosition())
                && dev.xiaoye.doraemon.compat.CompatRules.mayAccess(player, level, entity.blockPosition(),
                dev.xiaoye.doraemon.compat.CompatAccessEvent.Action.RETRIEVE_ENTITY)
                && (owner == null || owner.equals(player.getUUID()))
                && (momotaroOwner == null || momotaroOwner.equals(player.getUUID()));
    }
    private static EntityBinding bound(MinecraftServer server, LivingEntity entity) {
        CompoundTag tag = entity.getPersistentData();
        if (!tag.hasUUID(RetrievalBagData.ENTITY_BAG_ID) || !tag.hasUUID(RetrievalBagData.ENTITY_BINDING_ID)) return null;
        RetrievalBagData.Bag bag = RetrievalBagData.get(server).findBag(tag.getUUID(RetrievalBagData.ENTITY_BAG_ID));
        EntityBinding binding = bag == null ? null : bag.entity(tag.getUUID(RetrievalBagData.ENTITY_BINDING_ID));
        return binding != null && binding.entityId.equals(entity.getUUID()) ? binding : null;
    }
    public static void unbind(ServerPlayer player, EntityBinding binding) {
        ServerLevel level = player.server.getLevel(ResourceKey.create(Registries.DIMENSION, binding.dimension));
        if (level == null) return;
        Entity entity = level.getEntity(binding.entityId);
        if (entity != null) {
            entity.getPersistentData().remove(RetrievalBagData.ENTITY_BAG_ID);
            entity.getPersistentData().remove(RetrievalBagData.ENTITY_BINDING_ID);
        }
        // An unloaded entity may retain old tags on disk. AllowDespawn checks the SavedData
        // relationship, so removing that relationship immediately restores vanilla despawning.
    }
    public static String status(ServerPlayer player, EntityBinding binding) {
        if (binding.stored()) return "STORED";
        if (binding.status.equals("DEAD") || binding.status.equals("LOST")) return binding.status;
        ServerLevel level = player.server.getLevel(ResourceKey.create(Registries.DIMENSION, binding.dimension));
        return level != null && level.getEntity(binding.entityId) instanceof LivingEntity ? "NORMAL" : "UNLOADED";
    }
    public static void retrieve(ServerPlayer player, UUID bagId, EntityBinding binding) {
        if (binding.stored()) { RetrievalBagService.tell(player, "请在界面选择释放，再右键地面。"); return; }
        if (binding.status.equals("DEAD")) { RetrievalBagService.tell(player, "这只生物已死亡。"); return; }
        if (PENDING.containsKey(player.getUUID())) { RetrievalBagService.tell(player, "正在定位生物，请稍候。"); return; }
        ServerLevel level = player.server.getLevel(ResourceKey.create(Registries.DIMENSION, binding.dimension));
        if (level == null) { RetrievalBagService.tell(player, "原维度不可用。"); return; }
        Entity loaded = level.getEntity(binding.entityId);
        if (loaded != null) { move(player, bagId, binding, loaded); return; }
        PENDING.put(player.getUUID(), new Pending(player, bagId, binding, level));
        RetrievalBagService.tell(player, "正在加载生物所在区块……");
    }
    /** New GUI selections move the still-living original to the clicked destination. */
    public static void retrieveAt(ServerPlayer player, UUID bagId, EntityBinding binding, BlockPos clicked, Direction face) {
        if (!RetrievalBagService.holds(player, bagId) || face == null || !player.isAlive() || player.isSpectator()
                || player.getEyePosition().distanceToSqr(Vec3.atCenterOf(clicked)) > 64 || !player.serverLevel().hasChunkAt(clicked)) return;
        if (binding.stored()) { release(player, bagId, binding, clicked, face); return; }
        if (binding.status.equals("DEAD")) { RetrievalBagService.tell(player, "这只生物已死亡。"); return; }
        if (PENDING.containsKey(player.getUUID())) { RetrievalBagService.tell(player, "正在定位生物，请稍候。"); return; }
        ServerLevel source = player.server.getLevel(ResourceKey.create(Registries.DIMENSION, binding.dimension));
        if (source == null) { RetrievalBagService.tell(player, "原维度不可用。"); return; }
        BlockPos target = clicked.relative(face);
        Entity found = source.getEntity(binding.entityId);
        if (found != null) { move(player, bagId, binding, found, target); return; }
        Pending pending = new Pending(player, bagId, binding, source);
        pending.target = target.immutable(); pending.destinationDimension = player.level().dimension().location();
        PENDING.put(player.getUUID(), pending);
        RetrievalBagService.tell(player, "正在加载生物所在区块……");
    }
    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Iterator<Map.Entry<UUID, Pending>> iterator = PENDING.entrySet().iterator();
        while (iterator.hasNext()) {
            Pending pending = iterator.next().getValue(); pending.ticks++;
            MinecraftServer server = pending.level.getServer();
            ServerPlayer player = server.getPlayerList().getPlayer(pending.player);
            RetrievalBagData.Bag bag = RetrievalBagData.get(server).findBag(pending.bag);
            EntityBinding binding = bag == null ? null : bag.entity(pending.binding);
            if (player == null || binding == null || binding.stored() || !RetrievalBagService.holds(player, pending.bag)) {
                pending.close(); iterator.remove(); continue;
            }
            if (pending.target != null && (!pending.binding.equals(bag.selectedEntity)
                    || !pending.destinationDimension.equals(player.level().dimension().location())
                    || player.getEyePosition().distanceToSqr(Vec3.atCenterOf(pending.target)) > 100)) {
                pending.close(); iterator.remove(); continue;
            }
            pending.ticket.keepAlive();
            if (!pending.ticket.entitiesReady()) {
                if (pending.ticks >= 100) { RetrievalBagService.tell(player, "生物区块加载超时，请重试。"); pending.close(); iterator.remove(); }
                continue;
            }
            Entity entity = pending.level.getEntity(binding.entityId);
            if (entity == null) {
                binding.status = "LOST"; RetrievalBagData.get(server).changed();
                RetrievalBagService.tell(player, "生物已失联；只有死亡事件才会标记为已死亡。");
            } else if (pending.store && entity instanceof LivingEntity living) store(player, pending.bag, binding, living);
            else move(player, pending.bag, binding, entity, pending.target);
            pending.close(); iterator.remove();
            RetrievalBagService.refresh(player);
        }
    }
    private static Vec3 safePosition(ServerPlayer player, LivingEntity entity) {
        ServerLevel destination = player.serverLevel();
        Vec3 forward = player.getLookAngle().multiply(1, 0, 1);
        if (forward.lengthSqr() < .01) forward = new Vec3(0, 0, 1);
        forward = forward.normalize(); Vec3 side = new Vec3(-forward.z, 0, forward.x);
        for (int distance = 2; distance <= 4; distance++)
            for (int lateral : new int[]{0, -1, 1, -2, 2})
                for (int dy : new int[]{0, 1, -1, 2, -2}) {
                    Vec3 candidate = new Vec3(Math.floor(player.getX() + forward.x * distance + side.x * lateral) + .5,
                            Math.floor(player.getY()) + dy, Math.floor(player.getZ() + forward.z * distance + side.z * lateral) + .5);
                    BlockPos feet = BlockPos.containing(candidate);
                    if (destination.isOutsideBuildHeight(feet) || !destination.getWorldBorder().isWithinBounds(feet)
                            || !destination.mayInteract(player, feet) || DoorSafety.hazardous(destination.getBlockState(feet.below()))
                            || !destination.getBlockState(feet.below()).isFaceSturdy(destination, feet.below(), Direction.UP)
                            || destination.getFluidState(feet).is(net.minecraft.tags.FluidTags.LAVA)) continue;
                    AABB box = entity.getBoundingBox().move(candidate.x - entity.getX(), candidate.y - entity.getY(), candidate.z - entity.getZ());
                    boolean lava = false;
                    for (BlockPos check : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                            BlockPos.containing(box.maxX, box.maxY, box.maxZ)))
                        if (destination.getFluidState(check).is(net.minecraft.tags.FluidTags.LAVA)
                                || DoorSafety.hazardous(destination.getBlockState(check))) { lava = true; break; }
                    if (!lava && box.minY >= destination.getMinBuildHeight() && box.maxY <= destination.getMaxBuildHeight()
                            && destination.getWorldBorder().isWithinBounds(box) && destination.noCollision(entity, box) && !box.intersects(player.getBoundingBox())
                            && destination.getEntities(entity, box, e -> e instanceof LivingEntity && e.isAlive()).isEmpty()) return candidate;
                }
        return null;
    }
    private static Vec3 safePositionAt(ServerPlayer player, LivingEntity entity, BlockPos target) {
        ServerLevel level = player.serverLevel();
        for (int radius = 0; radius <= 2; radius++) for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                for (int dy : new int[]{0, 1, -1, 2, -2}) {
                    BlockPos feet = target.offset(dx, dy, dz);
                    Vec3 candidate = new Vec3(feet.getX() + .5, feet.getY(), feet.getZ() + .5);
                    AABB box = entity.getBoundingBox().move(candidate.subtract(entity.position()));
                    if (!level.hasChunksAt(BlockPos.containing(box.minX, box.minY - 1, box.minZ),
                            BlockPos.containing(box.maxX, box.maxY, box.maxZ)) || box.minY < level.getMinBuildHeight()
                            || box.maxY > level.getMaxBuildHeight() || !level.getWorldBorder().isWithinBounds(box)
                            || !level.getBlockState(feet.below()).isFaceSturdy(level, feet.below(), Direction.UP)
                            || DoorSafety.hazardous(level.getBlockState(feet.below()))
                            || !level.noCollision(entity, box) || box.intersects(player.getBoundingBox())
                            || !level.getEntities(entity, box, e -> e instanceof LivingEntity && e.isAlive()).isEmpty()) continue;
                    boolean safe = true;
                    for (BlockPos check : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                            BlockPos.containing(box.maxX, box.maxY, box.maxZ))) {
                        if (!level.mayInteract(player, check) || !level.getFluidState(check).isEmpty()
                                || DoorSafety.hazardous(level.getBlockState(check))) { safe = false; break; }
                    }
                    if (safe) return candidate;
                }
            }
        return null;
    }
    private static void move(ServerPlayer player, UUID bagId, EntityBinding binding, Entity found) {
        move(player, bagId, binding, found, null);
    }
    private static void move(ServerPlayer player, UUID bagId, EntityBinding binding, Entity found, BlockPos target) {
        if (!(found instanceof LivingEntity living) || !living.isAlive() || !permitted(player, living)
                || !binding.entityId.equals(found.getUUID())
                || !binding.id.equals(found.getPersistentData().getUUID(RetrievalBagData.ENTITY_BINDING_ID))
                || !bagId.equals(found.getPersistentData().getUUID(RetrievalBagData.ENTITY_BAG_ID))
                || !binding.type.equals(EntityType.getKey(found.getType()))) {
            RetrievalBagService.tell(player, "生物身份不匹配，无法取出。"); return;
        }
        if (found.isPassenger() || !found.getPassengers().isEmpty() || living instanceof Mob mob && mob.isLeashed()) {
            RetrievalBagService.tell(player, "请先让生物离开载具并移除乘客。"); return;
        }
        Vec3 destination = target == null ? safePosition(player, living) : safePositionAt(player, living, target);
        if (destination == null) { RetrievalBagService.tell(player, "附近没有足够空间放置该生物。"); return; }
        var attributes = living.getAttributes().save();
        float health = living.getHealth();
        Entity moved = found;
        if (found.level() != player.level()) {
            ServerLevel targetLevel = player.serverLevel();
            if (!targetLevel.areEntitiesLoaded(new ChunkPos(BlockPos.containing(destination)).toLong())
                    || targetLevel.getEntity(found.getUUID()) != null) {
                RetrievalBagService.tell(player, "目标位置区块尚未准备好，或存在同身份实体；请稍后重试。"); return;
            }
            moved = found.changeDimension(player.serverLevel(), new ITeleporter() {
                @Override public PortalInfo getPortalInfo(Entity entity, ServerLevel destWorld,
                                                           java.util.function.Function<ServerLevel, PortalInfo> vanilla) {
                    return new PortalInfo(destination, Vec3.ZERO, entity.getYRot(), entity.getXRot());
                }
                @Override public Entity placeEntity(Entity entity, ServerLevel currentWorld, ServerLevel destWorld,
                                                    float yaw, java.util.function.Function<Boolean, Entity> reposition) {
                    return reposition.apply(false);
                }
            });
            if (moved == null) { RetrievalBagService.tell(player, "跨维度移动失败。"); return; }
            if (moved instanceof LivingEntity restored) {
                restored.getAttributes().load(attributes); restored.setHealth(health); restored.refreshDimensions();
            }
        }
        moved.teleportTo(destination.x, destination.y, destination.z);
        moved.setDeltaMovement(Vec3.ZERO);
        moved.fallDistance = 0;
        moved.getPersistentData().putUUID(RetrievalBagData.ENTITY_BAG_ID, bagId);
        moved.getPersistentData().putUUID(RetrievalBagData.ENTITY_BINDING_ID, binding.id);
        binding.entityId = moved.getUUID(); binding.dimension = player.level().dimension().location();
        binding.lastPos = moved.blockPosition(); binding.status = "NORMAL";
        var bag = RetrievalBagData.get(player.server).bag(bagId);
        if (binding.id.equals(bag.selectedEntity)) bag.selectedEntity = null;
        RetrievalBagData.get(player.server).changed();
        RetrievalBagService.tell(player, "已取出「" + binding.name + "」。");
    }
    @SubscribeEvent public static void allowDespawn(MobSpawnEvent.AllowDespawn event) {
        Mob mob = event.getEntity();
        if (mob.level() instanceof ServerLevel level && bound(level.getServer(), mob) != null)
            event.setResult(net.minecraftforge.eventbus.api.Event.Result.DENY);
    }
    @SubscribeEvent public static void livingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity living = event.getEntity();
        if (!(living.level() instanceof ServerLevel level) || living.isDeadOrDying()) return;
        EntityBinding binding = bound(level.getServer(), living);
        if (binding == null || binding.stored() || binding.status.equals("DEAD")) return;
        BlockPos pos = living.blockPosition(); ResourceLocation dim = level.dimension().location();
        String name = living.getDisplayName().getString();
        if (!pos.equals(binding.lastPos) || !dim.equals(binding.dimension) || binding.health != living.getHealth()
                || binding.maxHealth != living.getMaxHealth() || !binding.renamed && !name.equals(binding.name)
                || binding.customName != living.hasCustomName()) {
            binding.lastPos = pos.immutable(); binding.dimension = dim;
            binding.health = living.getHealth(); binding.maxHealth = living.getMaxHealth();
            if (!binding.renamed) binding.name = name;
            binding.customName = living.hasCustomName();
            binding.status = "NORMAL";
            RetrievalBagData.get(level.getServer()).changed();
        }
    }
    @SubscribeEvent(priority = EventPriority.LOWEST) public static void death(LivingDeathEvent event) {
        LivingEntity living = event.getEntity();
        if (event.isCanceled() || !(living.level() instanceof ServerLevel level)) return;
        EntityBinding binding = bound(level.getServer(), living); if (binding == null || binding.stored()) return;
        binding.status = "DEAD"; binding.health = 0; RetrievalBagData.get(level.getServer()).changed();
        UUID bagId = living.getPersistentData().getUUID(RetrievalBagData.ENTITY_BAG_ID);
        for (ServerPlayer player : level.getServer().getPlayerList().getPlayers())
            if (RetrievalBagService.carries(player, bagId))
                player.sendSystemMessage(Component.literal("通过取物皮包绑定的「" + binding.name + "」已经死亡。"));
    }
    public static boolean canStore(LivingEntity entity) {
        return canBind(entity) && entity instanceof Mob && entity.getType().getCategory() != net.minecraft.world.entity.MobCategory.MISC
                && entity.getType() != EntityType.WARDEN && entity.getType() != EntityType.ELDER_GUARDIAN
                && !(entity instanceof dev.xiaoye.doraemon.orchestra.OrchestraEntity);
    }
    /** Local capture also accepts an existing binding belonging to this very bag. */
    public static boolean capture(ServerPlayer player, UUID bagId, LivingEntity entity) {
        if (!RetrievalBagService.holds(player, bagId) || entity.level() != player.level()
                || player.distanceToSqr(entity) > 64 || !canStore(entity) || !permitted(player, entity) || entity.isPassenger()
                || !entity.getPassengers().isEmpty() || ((Mob)entity).isLeashed()) return false;
        EntityBinding binding = bound(player.server, entity);
        if (binding != null && !bagId.equals(entity.getPersistentData().getUUID(RetrievalBagData.ENTITY_BAG_ID))) return false;
        CompoundTag saved = new CompoundTag();
        if (!entity.save(saved)) return false;
        if (binding == null) {
            if (!bind(player, bagId, entity)) return false;
            binding = bound(player.server, entity);
        }
        return store(player, bagId, binding, entity);
    }
    public static void storeBound(ServerPlayer player, UUID bagId, EntityBinding binding) {
        if (!RetrievalBagService.holds(player, bagId) || binding.stored() || binding.status.equals("DEAD")
                || PENDING.containsKey(player.getUUID())) return;
        ServerLevel level = player.server.getLevel(ResourceKey.create(Registries.DIMENSION, binding.dimension));
        if (level == null) return;
        Entity entity = level.getEntity(binding.entityId);
        if (entity instanceof LivingEntity living) store(player, bagId, binding, living);
        else {
            Pending pending = new Pending(player, bagId, binding, level); pending.store = true;
            PENDING.put(player.getUUID(), pending);
            RetrievalBagService.tell(player, "正在加载生物所在区块……");
        }
    }
    private static boolean store(ServerPlayer player, UUID bagId, EntityBinding binding, LivingEntity entity) {
        if (binding == null || binding.stored() || !canStore(entity) || !permitted(player, entity) || entity.isPassenger()
                || !entity.getPassengers().isEmpty() || ((Mob)entity).isLeashed()
                || !bagId.equals(entity.getPersistentData().getUUID(RetrievalBagData.ENTITY_BAG_ID))
                || !binding.id.equals(entity.getPersistentData().getUUID(RetrievalBagData.ENTITY_BINDING_ID))) return false;
        CompoundTag saved = new CompoundTag();
        if (!entity.save(saved)) return false;
        binding.storedEntity = saved;
        binding.status = "STORED"; binding.health = entity.getHealth(); binding.maxHealth = entity.getMaxHealth();
        if (!binding.renamed) binding.name = entity.getDisplayName().getString();
        binding.customName = entity.hasCustomName();
        RetrievalBagData.get(player.server).changed();
        entity.discard(); // A removal, never a death: no drops, death event or second world copy.
        return true;
    }
    public static boolean release(ServerPlayer player, UUID bagId, EntityBinding binding, BlockPos clicked, Direction face) {
        if (!binding.stored() || !RetrievalBagService.holds(player, bagId) || face == null || !player.isAlive()
                || player.isSpectator() || !player.getAbilities().mayBuild
                || player.getEyePosition().distanceToSqr(Vec3.atCenterOf(clicked)) > 64
                || !player.serverLevel().hasChunkAt(clicked)) return false;
        for (ServerLevel level : player.server.getAllLevels())
            if (level.getEntity(binding.entityId) != null) { RetrievalBagService.tell(player, "已有同身份生物，暂时无法释放。"); return false; }
        CompoundTag saved = binding.storedEntity.copy();
        saved.remove("Passengers");
        Entity restored = EntityType.loadEntityRecursive(saved, player.serverLevel(), e -> e);
        if (!(restored instanceof LivingEntity living) || !canStore(living)
                || !restored.getUUID().equals(binding.entityId) || !EntityType.getKey(restored.getType()).equals(binding.type)) return false;
        // Some taming loaders (notably Wolf.setTame) overwrite health/base attributes
        // after LivingEntity read them. Apply the captured values after those callbacks.
        if (saved.contains("Attributes", 9)) living.getAttributes().load(saved.getList("Attributes", 10));
        if (saved.contains("Health", 99)) living.setHealth(saved.getFloat("Health"));
        restored.refreshDimensions();
        BlockPos target = clicked.relative(face);
        Vec3 feet = new Vec3(target.getX() + .5D, target.getY(), target.getZ() + .5D);
        restored.moveTo(feet.x, feet.y, feet.z, restored.getYRot(), restored.getXRot());
        if (!permitted(player, living)) return false;
        AABB box = restored.getBoundingBox();
        ServerLevel level = player.serverLevel();
        boolean safe = level.hasChunksAt(BlockPos.containing(box.minX, box.minY, box.minZ), BlockPos.containing(box.maxX, box.maxY, box.maxZ))
                && box.minY >= level.getMinBuildHeight() && box.maxY <= level.getMaxBuildHeight()
                && level.getWorldBorder().isWithinBounds(box) && level.noCollision(restored, box)
                && !box.intersects(player.getBoundingBox())
                && level.getEntities(restored, box, e -> e instanceof LivingEntity && e.isAlive()).isEmpty();
        for (BlockPos check : BlockPos.betweenClosed(BlockPos.containing(box.minX, box.minY, box.minZ),
                BlockPos.containing(box.maxX, box.maxY, box.maxZ)))
            if (!level.getFluidState(check).isEmpty() || DoorSafety.hazardous(level.getBlockState(check))) safe = false;
        if (!safe || DoorSafety.hazardous(level.getBlockState(target.below()))
                || !level.getBlockState(target.below()).isFaceSturdy(level, target.below(), Direction.UP)) {
            RetrievalBagService.tell(player, "这里空间不足或没有安全地面；生物仍保存在皮包中。"); return false;
        }
        restored.setDeltaMovement(Vec3.ZERO); restored.fallDistance = 0;
        if (!level.addFreshEntity(restored)) { RetrievalBagService.tell(player, "释放失败，生物仍保存在皮包中。"); return false; }
        binding.storedEntity = null; binding.status = "NORMAL";
        binding.dimension = level.dimension().location(); binding.lastPos = restored.blockPosition();
        var bag = RetrievalBagData.get(player.server).bag(bagId);
        if (binding.id.equals(bag.selectedEntity)) bag.selectedEntity = null;
        RetrievalBagData.get(player.server).changed();
        RetrievalBagService.tell(player, "已释放「" + binding.name + "」。");
        return true;
    }
    @SubscribeEvent public static void stopped(net.minecraftforge.event.server.ServerStoppedEvent event) {
        PENDING.values().forEach(Pending::close); PENDING.clear();
    }
    private RetrievalEntities() {}
}
