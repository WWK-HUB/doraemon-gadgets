package dev.xiaoye.doraemon.throughring;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.network.NetworkHooks;
import java.util.UUID;
import dev.xiaoye.doraemon.registry.GadgetRegistry;

/** A synchronized visual/selection proxy. No inventory, no independent drops and no solid disk. */
public final class RingEndpoint extends Entity {
    private static final EntityDataAccessor<CompoundTag> DATA=SynchedEntityData.defineId(RingEndpoint.class,EntityDataSerializers.COMPOUND_TAG);
    public RingEndpoint(EntityType<? extends RingEndpoint> type,Level level) {super(type,level);noPhysics=true;}
    @Override protected void defineSynchedData() {entityData.define(DATA,new CompoundTag());}
    public UUID tunnelId() {var t=entityData.get(DATA);return t.hasUUID("Tunnel")?t.getUUID("Tunnel"):null;}
    public boolean second() {return entityData.get(DATA).getBoolean("Second");}
    public TunnelEnd end() {return TunnelEnd.load(entityData.get(DATA).getCompound("End"));}
    public void configure(TunnelData.Tunnel tunnel,boolean second) {
        var t=new CompoundTag();t.putUUID("Tunnel",tunnel.id());t.putBoolean("Second",second);t.put("End",tunnel.end(second).save());
        setUUID(tunnel.entityId(second));entityData.set(DATA,t);var c=tunnel.end(second).center();setPos(c.x,c.y,c.z);setBoundingBox(end().bounds().move(end().n().scale(TunnelTuning.SURFACE_OFFSET)));
    }
    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> key) {super.onSyncedDataUpdated(key);if(DATA.equals(key)&&tunnelId()!=null)setBoundingBox(end().bounds().move(end().n().scale(TunnelTuning.SURFACE_OFFSET)));}
    @Override protected void readAdditionalSaveData(CompoundTag tag) {entityData.set(DATA,tag.getCompound("Ring"));}
    @Override protected void addAdditionalSaveData(CompoundTag tag) {tag.put("Ring",entityData.get(DATA).copy());}
    @Override public void tick() {
        super.tick();
        if(tunnelId()==null)return;
        setBoundingBox(end().bounds().move(end().n().scale(TunnelTuning.SURFACE_OFFSET)));
        if(level() instanceof ServerLevel l) {
            var t=TunnelData.get(l).find(tunnelId());
            if(t==null||!getUUID().equals(t.entityId(second()))) {discard();return;}
            // If an exposed endpoint is buried, keep the ledger recoverable via the other end.
            // If both are buried, refund once at a nearby free position instead of leaving ghost geometry.
            if(tickCount%40==0)TunnelService.reconcile(l,t);
        }
    }
    @Override public boolean isPickable() {return !isRemoved();}
    @Override public boolean canBeCollidedWith() {return false;}
    @Override public boolean isPushable() {return false;}
    @Override public boolean hurt(DamageSource source,float amount) {
        if(level() instanceof ServerLevel l&&source.getEntity() instanceof Player p&&p.mayBuild()&&!p.isSpectator()
                &&l.mayInteract(p,blockPosition())&&p.distanceToSqr(this)<36)TunnelService.dismantle(l,tunnelId(),end(),p);
        return true;
    }
    @Override public void kill() {if(level() instanceof ServerLevel l)TunnelService.dismantle(l,tunnelId(),end(),null);else super.kill();}
    @Override public ItemStack getPickResult() {return GadgetRegistry.THROUGH_RING.get().getDefaultInstance();}
    @Override public AABB getBoundingBoxForCulling() {return end().bounds().inflate(.25);}
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() {return NetworkHooks.getEntitySpawningPacket(this);}
}
