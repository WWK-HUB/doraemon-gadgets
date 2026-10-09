package dev.xiaoye.doraemon.orchestra;

import dev.xiaoye.doraemon.network.OrchestraNetwork;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class OrchestraEntity extends PathfinderMob {
    public enum Mode { REPEAT_ONE, ORDER, SHUFFLE }
    public enum Buff { HASTE, SPEED, STRENGTH }
    private static final double FOLLOW_STOP_DISTANCE_SQR = 2.7 * 2.7;
    private static final double TELEPORT_DISTANCE_SQR = 40 * 40;
    private static final int STUCK_TICKS_BEFORE_TELEPORT = 100;
    private static final EntityDataAccessor<Boolean> PERFORMING = SynchedEntityData.defineId(OrchestraEntity.class, EntityDataSerializers.BOOLEAN);
    private static final EntityDataAccessor<Boolean> FOLLOWING = SynchedEntityData.defineId(OrchestraEntity.class, EntityDataSerializers.BOOLEAN);
    private UUID owner;
    private final List<TrackMetadata> tracks = new ArrayList<>();
    private int selected;
    private Mode mode = Mode.ORDER;
    private Buff buff = Buff.HASTE;
    private net.minecraft.resources.ResourceLocation customEffect;
    private boolean followPreference = true;
    private long startTick;
    private int generation;
    private boolean preparing;
    private long prepareTick;
    private int resumeAfterTransfer;
    private Vec3 lastFollowPosition;
    private int followStuckTicks;

    public OrchestraEntity(EntityType<? extends OrchestraEntity> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }
    public static AttributeSupplier.Builder attributes() {
        return Mob.createMobAttributes().add(Attributes.MAX_HEALTH, 20).add(Attributes.MOVEMENT_SPEED, .34);
    }
    @Override protected void defineSynchedData() {
        super.defineSynchedData();
        entityData.define(PERFORMING, false); entityData.define(FOLLOWING, false);
    }
    @Override protected void registerGoals() {
        if (getNavigation() instanceof GroundPathNavigation navigation) navigation.setCanOpenDoors(true);
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
    }
    public UUID owner() { return owner; }
    public void setOwner(UUID id) { owner = id; changed(); }
    public List<TrackMetadata> tracks() { return List.copyOf(tracks); }
    public int selected() { return selected; }
    public Mode mode() { return mode; }
    public Buff buff() { return buff; }
    public static List<MobEffect> effectChoices() {
        List<MobEffect> effects=new ArrayList<>(List.of(MobEffects.DIG_SPEED,MobEffects.MOVEMENT_SPEED,MobEffects.DAMAGE_BOOST));
        net.minecraftforge.registries.ForgeRegistries.MOB_EFFECTS.tags().getTag(dev.xiaoye.doraemon.compat.CompatTags.ORCHESTRA_EFFECTS)
                .stream().sorted(java.util.Comparator.comparing(effect -> net.minecraftforge.registries.ForgeRegistries.MOB_EFFECTS.getKey(effect).toString()))
                .filter(effect -> !effects.contains(effect)).limit(125).forEach(effects::add);
        return effects;
    }
    public MobEffect selectedEffect() {
        MobEffect effect=customEffect==null ? null : net.minecraftforge.registries.ForgeRegistries.MOB_EFFECTS.getValue(customEffect);
        return effect!=null && effectChoices().contains(effect) ? effect : effectChoices().get(buff.ordinal());
    }
    public int effectIndex() { return effectChoices().indexOf(selectedEffect()); }
    public boolean isPerforming() { return entityData.get(PERFORMING); }
    public boolean isFollowing() { return entityData.get(FOLLOWING); }
    public long startTick() { return startTick; }
    public int generation() { return generation; }
    private void changed() {
        if (level() instanceof ServerLevel level && owner != null && level.getEntity(getUUID()) == this)
            OrchestraLedger.get(level.getServer()).update(this);
    }
    public CompoundTag saveConfiguration() {
        CompoundTag tag = new CompoundTag(); ListTag list = new ListTag();
        tracks.forEach(track -> list.add(track.save()));
        tag.put("Tracks", list); tag.putInt("Selected", selected);
        tag.putString("Mode", mode.name()); tag.putString("Buff", buff.name());
        if(customEffect!=null) tag.putString("CustomEffect",customEffect.toString());
        tag.putBoolean("FollowPreference", followPreference); return tag;
    }
    public void loadConfiguration(CompoundTag tag) {
        tracks.clear();
        for (Tag entry : tag.getList("Tracks", Tag.TAG_COMPOUND)) {
            TrackMetadata track = TrackMetadata.load((CompoundTag) entry);
            if (track != null && tracks.size() < 100) tracks.add(track);
        }
        selected = tracks.isEmpty() ? 0 : Math.max(0, Math.min(tag.getInt("Selected"), tracks.size() - 1));
        try { mode = Mode.valueOf(tag.getString("Mode")); } catch (IllegalArgumentException e) { mode = Mode.ORDER; }
        try { buff = Buff.valueOf(tag.getString("Buff")); } catch (IllegalArgumentException e) { buff = Buff.HASTE; }
        customEffect=net.minecraft.resources.ResourceLocation.tryParse(tag.getString("CustomEffect"));
        followPreference = !tag.contains("FollowPreference") || tag.getBoolean("FollowPreference");
        changed();
    }
    @Override public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (owner != null) tag.putUUID("Owner", owner);
        tag.put("Configuration", saveConfiguration());
    }
    @Override public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        owner = tag.hasUUID("Owner") ? tag.getUUID("Owner") : null;
        loadConfiguration(tag.getCompound("Configuration"));
        // A newly loaded client must resolve its own entitled stream before effects resume.
        entityData.set(PERFORMING, false); entityData.set(FOLLOWING, false);
    }
    @Override public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level) || owner == null) return;
        OrchestraLedger ledger = OrchestraLedger.get(level.getServer());
        OrchestraLedger.Entry entry = ledger.find(getUUID());
        if (ledger.retired(getUUID()) || entry != null && !entry.dimension().equals(level.dimension().location())) {
            discard(); return;
        }
        if (entry == null || tickCount % 100 == 0) ledger.update(this);
        if (resumeAfterTransfer > 0 && --resumeAfterTransfer == 0) prepare();
        if (preparing && level.getGameTime() - prepareTick > 200) stop();
        if (!isPerforming()) return;
        if (tracks.isEmpty()) { stop(); return; }
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        if (player == null) { stop(); return; }
        if (level.getGameTime() - startTick >= tracks.get(selected).durationSeconds() * 20L) { finished(); return; }
        if (tickCount % 20 == 0) {
            applyAudienceBuff();
        }
        if (isFollowing()) follow(player);
        if (tickCount % 40 == 0) OrchestraNetwork.broadcast(this);
    }
    private void follow(ServerPlayer player) {
        if (player.level() != level()) return;
        if (airborne(player)) {
            setNoGravity(true); getNavigation().stop(); resetFollowProgress();
            Vec3 direction = new Vec3(player.getLookAngle().x, 0, player.getLookAngle().z).normalize();
            if (direction.lengthSqr() < .01) direction = new Vec3(0, 0, 1);
            Vec3 target = player.position().subtract(direction.scale(2.8)).add(0, -1.2, 0);
            Vec3 delta = target.subtract(position());
            if (delta.lengthSqr() > TELEPORT_DISTANCE_SQR && safeAirTeleport(target)) return;
            double speed = Math.min(.8, .34 + delta.length() * .025);
            setDeltaMovement(delta.lengthSqr() > .36 ? delta.normalize().scale(speed) : delta.scale(.3));
            return;
        }
        setNoGravity(false);
        double distance = distanceToSqr(player);
        if (distance < FOLLOW_STOP_DISTANCE_SQR) {
            getNavigation().stop(); resetFollowProgress(); return;
        }
        if (distance > TELEPORT_DISTANCE_SQR && teleportNear(player)) {
            resetFollowProgress(); return;
        }
        if (lastFollowPosition != null
                && position().distanceToSqr(lastFollowPosition) < .0009) followStuckTicks++;
        else followStuckTicks = 0;
        lastFollowPosition = position();
        if (distance > 64 && followStuckTicks >= STUCK_TICKS_BEFORE_TELEPORT && teleportNear(player)) {
            resetFollowProgress(); return;
        }
        double speed = distance > 144 ? 1.85 : distance > 36 ? 1.5 : 1.25;
        if (tickCount % 8 == 0) getNavigation().moveTo(player, speed);
        if ((getNavigation().isDone() || getNavigation().isStuck() || followStuckTicks > 10)
                && getSensing().hasLineOfSight(player))
            getMoveControl().setWantedPosition(player.getX(), player.getY(), player.getZ(), speed);
    }
    private void resetFollowProgress() { lastFollowPosition = null; followStuckTicks = 0; }
    private boolean airborne(ServerPlayer player) {
        if (player.getAbilities().flying) return true;
        if (player.onGround() || !level().hasChunkAt(player.blockPosition())) return false;
        return player.getY() - level().getHeightmapPos(Heightmap.Types.MOTION_BLOCKING,
                player.blockPosition()).getY() > 5;
    }
    private boolean safeAirTeleport(Vec3 spot) {
        BlockPos pos = BlockPos.containing(spot);
        if (!level().hasChunkAt(pos) || !level().getWorldBorder().isWithinBounds(pos)
                || !level().noCollision(this, getBoundingBox().move(spot.subtract(position())))) return false;
        teleportTo(spot.x, spot.y, spot.z); setDeltaMovement(Vec3.ZERO); return true;
    }
    public boolean teleportNear(ServerPlayer player) {
        if (player.level() != level()) return false;
        BlockPos base = player.blockPosition();
        for (int radius = 2; radius <= 4; radius++) for (int dx = -radius; dx <= radius; dx++)
            for (int dz = -radius; dz <= radius; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                for (int dy = 1; dy >= -2; dy--) {
                    BlockPos pos = base.offset(dx, dy, dz);
                    if (!level().hasChunkAt(pos) || !level().getBlockState(pos.below()).isSolidRender(level(), pos.below())) continue;
                    Vec3 spot = Vec3.atBottomCenterOf(pos);
                    if (level().noCollision(this, getBoundingBox().move(spot.subtract(position())))) {
                        teleportTo(spot.x, spot.y, spot.z); getNavigation().stop(); return true;
                    }
                }
            }
        if (airborne(player)) {
            Vec3 look = new Vec3(player.getLookAngle().x, 0, player.getLookAngle().z).normalize();
            if (look.lengthSqr() < .01) look = new Vec3(0, 0, 1);
            return safeAirTeleport(player.position().subtract(look.scale(2.8)).add(0, -1.2, 0));
        }
        return false;
    }
    public void addTrack(TrackMetadata track) {
        if (!track.valid() || tracks.size() >= 100 || tracks.stream().anyMatch(t -> t.id() == track.id())) return;
        tracks.add(track); changed();
    }
    public void deleteTrack(int index) {
        if (index < 0 || index >= tracks.size()) return;
        if (isPerforming() || preparing) stop();
        tracks.remove(index); selected = tracks.isEmpty() ? 0 : Math.min(selected, tracks.size() - 1); changed();
    }
    public void select(int index) {
        if (index < 0 || index >= tracks.size()) return;
        if (isPerforming() || preparing) stop(); selected = index; changed();
    }
    public void setMode(int index) { if (index >= 0 && index < Mode.values().length) { mode = Mode.values()[index]; changed(); } }
    public void setBuff(int index) {
        List<MobEffect> choices=effectChoices();
        if(index<0 || index>=choices.size()) return;
        if(index<Buff.values().length) { buff=Buff.values()[index]; customEffect=null; }
        else customEffect=net.minecraftforge.registries.ForgeRegistries.MOB_EFFECTS.getKey(choices.get(index));
        changed();
    }
    public void applyAudienceBuff() {
        if(!(level() instanceof ServerLevel level)) return;
        MobEffect effect=selectedEffect();
        for(var nearby:level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class,getBoundingBox().inflate(15),
                target -> target instanceof Player || target.getType().is(dev.xiaoye.doraemon.compat.CompatTags.ORCHESTRA_TARGETS)))
            if(nearby.distanceToSqr(this)<=225) nearby.addEffect(new MobEffectInstance(effect,35,0,true,false,true));
    }
    public void prepare() {
        if (!(level() instanceof ServerLevel level) || tracks.isEmpty()) return;
        ServerPlayer player = level.getServer().getPlayerList().getPlayer(owner);
        if (player == null || player.level() != level) { stop(); return; }
        stop(); generation++; preparing = true; prepareTick = level.getGameTime();
        OrchestraNetwork.prepare(player, this, tracks.get(selected));
    }
    public void prepared(ServerPlayer player, int sequence, boolean success) {
        if (!player.getUUID().equals(owner) || !preparing || sequence != generation) return;
        preparing = false;
        if (!success) { stop(); return; }
        startTick = ((ServerLevel) level()).getGameTime();
        entityData.set(PERFORMING, true); entityData.set(FOLLOWING, followPreference); changed();
        OrchestraNetwork.broadcast(this);
    }
    public void finished() {
        if (tracks.isEmpty()) { stop(); return; }
        if (mode == Mode.ORDER) selected = (selected + 1) % tracks.size();
        else if (mode == Mode.SHUFFLE && tracks.size() > 1) {
            int offset = 1 + random.nextInt(tracks.size() - 1);
            selected = (selected + offset) % tracks.size();
        }
        prepare(); changed();
    }
    public void next() {
        if (tracks.isEmpty()) return;
        selected = (selected + 1) % tracks.size(); prepare(); changed();
    }
    public void previous() {
        if (tracks.isEmpty()) return;
        selected = (selected + tracks.size() - 1) % tracks.size(); prepare(); changed();
    }
    public void stop() {
        preparing = false; entityData.set(PERFORMING, false); entityData.set(FOLLOWING, false);
        setNoGravity(false); setDeltaMovement(Vec3.ZERO);
        getNavigation().stop(); resetFollowProgress(); changed();
        if (level() instanceof ServerLevel) OrchestraNetwork.broadcast(this);
    }
    public void toggleFollow(ServerPlayer player) {
        if (isPerforming()) {
            followPreference = !followPreference;
            entityData.set(FOLLOWING, followPreference);
            if (!followPreference) { setNoGravity(false); setDeltaMovement(Vec3.ZERO); }
            getNavigation().stop(); resetFollowProgress(); changed();
            player.displayClientMessage(Component.translatable(followPreference
                    ? "message.doraemon_gadgets.orchestra.following"
                    : "message.doraemon_gadgets.orchestra.stationary"), true);
        } else player.displayClientMessage(
                Component.translatable("message.doraemon_gadgets.orchestra.idle"), true);
    }
    public void scheduleResumeAfterTransfer() { resumeAfterTransfer = 20; }
    public ItemStack recall() {
        if (isRemoved() || level() instanceof ServerLevel level && OrchestraLedger.get(level.getServer()).retired(getUUID()))
            return ItemStack.EMPTY;
        stop();
        ItemStack result = GadgetRegistry.ORCHESTRA.get().getDefaultInstance();
        result.getOrCreateTag().put("Orchestra", saveConfiguration());
        if (level() instanceof ServerLevel level) OrchestraLedger.get(level.getServer()).retire(getUUID());
        discard(); return result;
    }
    @Override protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer server)) return InteractionResult.SUCCESS;
        if (!player.getUUID().equals(owner)) {
            if (player.isShiftKeyDown()) OrchestraNetwork.login(server);
            return InteractionResult.CONSUME;
        }
        if (player.isShiftKeyDown()) OrchestraNetwork.open(server, this);
        else toggleFollow(server);
        return InteractionResult.CONSUME;
    }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override protected void doPush(net.minecraft.world.entity.Entity entity) {}
    @Override public boolean hurt(net.minecraft.world.damagesource.DamageSource source, float damage) { return false; }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
