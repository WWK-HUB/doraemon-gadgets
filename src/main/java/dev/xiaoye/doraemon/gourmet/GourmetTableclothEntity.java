package dev.xiaoye.doraemon.gourmet;

import dev.xiaoye.doraemon.compat.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.phys.*;
import net.minecraftforge.network.NetworkHooks;
import java.util.*;

/** One saved entity owns the original cloth and all four raw food stacks. Rendered servings own nothing. */
public final class GourmetTableclothEntity extends Entity {
    private static final EntityDataAccessor<CompoundTag> DISPLAY = SynchedEntityData.defineId(GourmetTableclothEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final String READY = "doraemon_gadgets:gourmet_ready_at";
    private ItemStack cloth = ItemStack.EMPTY;
    // Preserve raw NBT even when a food mod is temporarily missing; never silently replace it with air.
    private final CompoundTag[] foods = {new CompoundTag(),new CompoundTag(),new CompoundTag(),new CompoundTag()};
    private BlockPos anchor = BlockPos.ZERO;
    private long readyAt, placedAt;
    private int revision;
    private boolean active, terminal, returning;
    public GourmetTableclothEntity(EntityType<? extends GourmetTableclothEntity> type, Level level) {
        super(type,level); noPhysics = true;
    }
    @Override protected void defineSynchedData() { entityData.define(DISPLAY,new CompoundTag()); }
    private long clock() { return level() instanceof ServerLevel server ? server.getServer().overworld().getGameTime() : level().getGameTime(); }
    public BlockPos anchor() { return level().isClientSide ? NbtUtils.readBlockPos(entityData.get(DISPLAY).getCompound("Anchor")) : anchor; }
    public int remaining() { return level().isClientSide ? entityData.get(DISPLAY).getInt("Remaining") : GourmetTableclothItem.remaining(cloth); }
    public int revision() { return revision; }
    public int cooldown() { return (int)Math.max(0,Math.min(40,readyAt-clock())); }
    public long placedAt() { return level().isClientSide ? entityData.get(DISPLAY).getLong("PlacedAt") : placedAt; }
    public boolean occupied(int slot) {
        if (slot<0 || slot>=4) return false;
        return level().isClientSide ? entityData.get(DISPLAY).getList("Foods",Tag.TAG_COMPOUND).getCompound(slot).getBoolean("Occupied") : !foods[slot].isEmpty();
    }
    public int freeSlots() { int free=0; for(int i=0;i<4;i++)if(!occupied(i))free++;return free; }
    public ItemStack serving(int slot) {
        if (slot<0 || slot>=4) return ItemStack.EMPTY;
        if (level().isClientSide) return ItemStack.of(entityData.get(DISPLAY).getList("Foods",Tag.TAG_COMPOUND).getCompound(slot).getCompound("Item"));
        ItemStack actual=ItemStack.of(foods[slot]);
        return actual.isEmpty()&&!foods[slot].isEmpty() ? new ItemStack(Items.BARRIER).setHoverName(Component.translatable("gourmet.missing_food",foods[slot].getString("id"))) : actual;
    }
    public ItemStack original() { return cloth.copy(); }
    public static void tell(Player player,String reason) { player.displayClientMessage(Component.translatable("gourmet.reason."+reason),true); }
    private static AABB footprint(BlockPos a) { return new AABB(a.getX(),a.getY()+.001,a.getZ(),a.getX()+2,a.getY()+.38,a.getZ()+2); }
    private static boolean loaded(Level level,BlockPos a) {
        for(int x=0;x<2;x++)for(int z=0;z<2;z++)if(!level.hasChunkAt(a.offset(x,0,z)))return false;
        return true;
    }
    public static boolean supported(Level level,BlockPos a) {
        if(!loaded(level,a))return false;
        for(int x=0;x<2;x++)for(int z=0;z<2;z++) {
            BlockPos floor=a.offset(x,-1,z);
            if(!level.getBlockState(floor).isFaceSturdy(level,floor,Direction.UP))return false;
        }
        return true;
    }
    private static boolean clear(Level level,BlockPos a,Player placing) {
        AABB box=footprint(a);
        if(!loaded(level,a)||!level.getWorldBorder().isWithinBounds(box)||a.getY()<level.getMinBuildHeight()+1||a.getY()+1>=level.getMaxBuildHeight())return false;
        for(var shape:level.getBlockCollisions(null,box))if(!shape.isEmpty())return false;
        return level.getEntities(placing,box,e->!e.isRemoved()&&!e.isSpectator()&&(e instanceof LivingEntity||e instanceof GourmetTableclothEntity||e.isPickable())).isEmpty();
    }
    private static boolean permission(ServerPlayer player,ServerLevel level,BlockPos a) {
        if(!player.mayBuild()||!player.isAlive()||player.isSpectator()||!loaded(level,a))return false;
        for(int x=0;x<2;x++)for(int z=0;z<2;z++) {
            BlockPos pos=a.offset(x,0,z);
            if(!CompatRules.mayAccess(player,level,pos,CompatAccessEvent.Action.TABLECLOTH)
                    ||!CompatRules.mayAccess(player,level,pos.below(),CompatAccessEvent.Action.TABLECLOTH))return false;
        }
        return true;
    }
    public boolean accessible(Player player) {
        return active&&!terminal&&!isRemoved()&&player.level()==level()&&player.isAlive()&&!player.isSpectator()
                &&player.distanceToSqr(this)<=36&&player.hasLineOfSight(this)
                &&player instanceof ServerPlayer server&&level() instanceof ServerLevel world&&permission(server,world,anchor);
    }
    public static InteractionResult place(UseOnContext use) {
        Player player=use.getPlayer(); ItemStack held=use.getItemInHand();
        if(player==null||!player.isAlive()||player.isSpectator()||use.getClickedFace()!=Direction.UP)return InteractionResult.FAIL;
        if(use.getLevel().isClientSide)return InteractionResult.SUCCESS;
        if(!(player instanceof ServerPlayer server))return InteractionResult.FAIL;
        ServerLevel level=server.serverLevel();BlockPos at=use.getClickedPos().above();
        if(!permission(server,level,at)) {tell(player,"blocked");return InteractionResult.FAIL;}
        if(!supported(level,at)||!clear(level,at,player)) {tell(player,"space");return InteractionResult.FAIL;}
        ItemStack before=held.copy();
        ItemStack copy=held.copyWithCount(1);
        GourmetTableclothEntity entity=new GourmetTableclothEntity(GadgetRegistry.GOURMET_TABLECLOTH_ENTITY.get(),level);
        entity.anchor=at.immutable();entity.cloth=copy;entity.placedAt=entity.clock();
        entity.setYRot(player.getDirection().toYRot());entity.setPos(at.getX()+1,at.getY()+.01,at.getZ()+1);
        entity.readyAt=copy.hasTag()?Math.max(0,copy.getTag().getLong(READY)):0;
        if(copy.hasTag()&&copy.getTag().contains(GourmetTableclothItem.RECOVERY,Tag.TAG_COMPOUND)) {
            var saved=copy.getTag().getCompound(GourmetTableclothItem.RECOVERY);
            entity.readFoods(saved);entity.readyAt=Math.max(entity.readyAt,saved.getLong("ReadyAt"));copy.removeTagKey(GourmetTableclothItem.RECOVERY);
        }
        if(!level.addFreshEntity(entity)||entity.isRemoved())return InteractionResult.FAIL;
        if(player.getItemInHand(use.getHand())!=held||!ItemStack.matches(before,held)) {
            entity.terminal=true;entity.discard();return InteractionResult.FAIL;
        }
        // Consume even a creative copy: the world must own one original, not share it with the hand.
        held.shrink(1);entity.active=true;entity.changed();player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();
        level.playSound(null,entity.blockPosition(),SoundEvents.WOOL_PLACE,SoundSource.BLOCKS,.7F,1);
        return InteractionResult.CONSUME;
    }
    public String order(ServerPlayer player,ResourceLocation id,int count,int expectedRevision,int expectedCatalog) {
        if(!accessible(player))return "blocked";
        if(count<1||count>4)return "quantity";
        if(revision!=expectedRevision||GourmetFoodCatalog.get(player.server).revision()!=expectedCatalog)return "stale";
        if(!GourmetFoodCatalog.permits(player.server,id))return "food";
        if(cooldown()>0)return "cooldown";
        if(!supported(level(),anchor))return "support";
        if(freeSlots()<count)return "full";
        if(remaining()<count*4)return "exhausted";
        // Prepare every slot before committing anything; rejected orders cannot partially spend or fill slots.
        ItemStack food=GourmetFoodCatalog.create(player.server,id);
        if(food.isEmpty())return "food";
        CompoundTag saved=food.copyWithCount(1).save(new CompoundTag());
        GourmetTableclothItem.spend(cloth,count*4);
        for(int slot=0,left=count;slot<4&&left>0;slot++)if(foods[slot].isEmpty()){foods[slot]=saved.copy();left--;}
        readyAt=clock()+40;changed();
        ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.HAPPY_VILLAGER,getX(),getY()+.2,getZ(),8,.7,.1,.7,0);
        level().playSound(null,blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.BLOCKS,.45F,1.2F);
        return "ordered";
    }
    public String take(ServerPlayer player,int slot) {
        if(!accessible(player)||slot<0||slot>=4)return "blocked";
        if(foods[slot].isEmpty())return "empty";
        ItemStack food=ItemStack.of(foods[slot]);
        if(food.isEmpty()||food.getCount()!=1)return "missing";
        // One serving, no drops. Preflight an exact destination, including stack-specific limits/caps.
        int destination=-1;
        for(int i=0;i<player.getInventory().items.size();i++) {
            ItemStack existing=player.getInventory().items.get(i);
            if(existing.isEmpty()||ItemStack.isSameItemSameTags(existing,food)&&existing.getCount()<Math.min(existing.getMaxStackSize(),player.getInventory().getMaxStackSize())) {destination=i;break;}
        }
        if(destination<0)return "inventory";
        ItemStack target=player.getInventory().items.get(destination);
        foods[slot]=new CompoundTag();
        if(target.isEmpty())player.getInventory().items.set(destination,food.copyWithCount(1));else target.grow(1);
        player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();changed();
        level().playSound(null,blockPosition(),SoundEvents.ITEM_PICKUP,SoundSource.PLAYERS,.3F,1.2F);return "taken";
    }
    public String recover(ServerPlayer player) {
        if(!accessible(player))return "blocked";
        if(freeSlots()!=4)return "occupied";
        ItemStack returned=packed(false);
        int slot=player.getInventory().getFreeSlot();
        if(slot<0)return "inventory";
        terminal=true;active=false;cloth=ItemStack.EMPTY;
        player.getInventory().setItem(slot,returned);player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();discard();
        level().playSound(null,blockPosition(),SoundEvents.WOOL_BREAK,SoundSource.BLOCKS,.5F,1);return "recovered";
    }
    /** A plate's hit region surrounds the actual model, leaving fabric between plates to open the menu. */
    public int plateAt(Vec3 hit) {
        double x=hit.x-getX(),z=hit.z-getZ();
        double angle=Math.toRadians(-getYRot()),rx=x*Math.cos(angle)-z*Math.sin(angle),rz=x*Math.sin(angle)+z*Math.cos(angle);
        if(Math.abs(Math.abs(rx)-.5)>.32||Math.abs(Math.abs(rz)-.5)>.32)return -1;
        return (rx>=0?1:0)+(rz>=0?2:0);
    }
    private InteractionResult use(Player player,InteractionHand hand) {
        if(level().isClientSide)return InteractionResult.SUCCESS;
        if(!(player instanceof ServerPlayer server)||!accessible(player))return InteractionResult.FAIL;
        String reason;
        if(player.isShiftKeyDown()&&player.getItemInHand(hand).isEmpty())reason=recover(server);
        else {
            // Ignore the client's supplied hit vector; derive the selected serving from the server's ray.
            Vec3 eye=player.getEyePosition(),view=player.getLookAngle(),end=eye.add(view.scale(6));
            var hit=getBoundingBox().clip(eye,end);
            if(hit.isEmpty())return InteractionResult.FAIL;
            // The pick box includes the food height. Its front/top face is not the visible food surface.
            // Intersect the server's view ray with the serving plane so nearby players do not select empty fabric.
            double distance=Math.abs(view.y)<.000001?-1:(getY()+.12-eye.y)/view.y;
            Vec3 surface=eye.add(view.scale(distance));
            boolean onCloth=distance>=0&&distance<=6&&Math.abs(surface.x-getX())<=1&&Math.abs(surface.z-getZ())<=1;
            if(onCloth&&level().clip(new ClipContext(eye,surface,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,player)).getType()!=HitResult.Type.MISS)
                return InteractionResult.FAIL;
            int plate=onCloth?plateAt(surface):-1;
            if(plate>=0&&occupied(plate))reason=take(server,plate);
            else {
                UUID session=UUID.randomUUID();
                NetworkHooks.openScreen(server,new SimpleMenuProvider((id,inventory,owner)->new GourmetTableclothMenu(id,inventory,this,session),
                        Component.translatable("item.doraemon_gadgets.gourmet_tablecloth")),buffer->{buffer.writeVarInt(getId());buffer.writeUUID(getUUID());buffer.writeUUID(session);});
                return InteractionResult.CONSUME;
            }
        }
        tell(player,reason);return InteractionResult.CONSUME;
    }
    @Override public InteractionResult interact(Player player,InteractionHand hand) { return use(player,hand); }
    @Override public InteractionResult interactAt(Player player,Vec3 ignored,InteractionHand hand) { return use(player,hand); }
    private void changed() {
        revision=(revision+1)&32767;CompoundTag display=new CompoundTag();
        display.putInt("Remaining",remaining());display.put("Anchor",NbtUtils.writeBlockPos(anchor));display.putLong("PlacedAt",placedAt);
        ListTag slots=new ListTag();for(int i=0;i<4;i++){CompoundTag slot=new CompoundTag();slot.putBoolean("Occupied",occupied(i));slot.put("Item",serving(i).save(new CompoundTag()));slots.add(slot);}
        display.put("Foods",slots);entityData.set(DISPLAY,display);
    }
    private void writeFoods(CompoundTag tag) { ListTag slots=new ListTag();for(var food:foods)slots.add(food.copy());tag.put("Foods",slots); }
    private void readFoods(CompoundTag tag) {
        var slots=tag.getList("Foods",Tag.TAG_COMPOUND);
        for(int i=0;i<4;i++)foods[i]=i<slots.size()?slots.getCompound(i).copy():new CompoundTag();
    }
    private ItemStack packed(boolean includeFood) {
        ItemStack item=cloth.copyWithCount(1);item.getOrCreateTag().putLong(READY,readyAt);
        if(includeFood&&freeSlots()!=4) {CompoundTag save=new CompoundTag();writeFoods(save);save.putLong("ReadyAt",readyAt);item.getOrCreateTag().put(GourmetTableclothItem.RECOVERY,save);}
        return item;
    }
    @Override protected void addAdditionalSaveData(CompoundTag tag) {
        tag.put("Cloth",cloth.save(new CompoundTag()));tag.put("Anchor",NbtUtils.writeBlockPos(anchor));tag.putLong("ReadyAt",readyAt);
        tag.putLong("PlacedAt",placedAt);tag.putInt("Revision",revision);tag.putBoolean("Terminal",terminal);writeFoods(tag);
    }
    @Override protected void readAdditionalSaveData(CompoundTag tag) {
        cloth=ItemStack.of(tag.getCompound("Cloth"));anchor=NbtUtils.readBlockPos(tag.getCompound("Anchor"));
        readyAt=tag.getLong("ReadyAt");placedAt=tag.getLong("PlacedAt");revision=tag.getInt("Revision")&32767;
        terminal=tag.getBoolean("Terminal");active=!terminal&&cloth.is(GadgetRegistry.GOURMET_TABLECLOTH.get());readFoods(tag);changed();
    }
    @Override public void tick() {
        super.tick();setDeltaMovement(Vec3.ZERO);
        if(!level().isClientSide) {
            if(terminal){super.remove(RemovalReason.DISCARDED);return;}
            if(active)setPos(anchor.getX()+1,anchor.getY()+.01,anchor.getZ()+1);
        }
    }
    @Override public void remove(RemovalReason reason) {
        if(returning)return;
        if(!level().isClientSide&&active&&!terminal&&reason.shouldDestroy()) {
            // Forced removal returns ONE sealed original, including unknown-mod food NBT. No loose inventory copy.
            ItemStack item=packed(true);ItemEntity dropped=new ItemEntity(level(),getX(),getY()+.2,getZ(),item);
            dropped.setInvulnerable(true);dropped.setExtendedLifetime();
            terminal=true;active=false;returning=true;
            boolean added;
            try { added=level().addFreshEntity(dropped); }
            catch(RuntimeException|Error failure) {terminal=false;active=true;throw failure;}
            finally { returning=false; }
            if(!added) {terminal=false;active=true;return;}
            cloth=ItemStack.EMPTY;Arrays.setAll(foods,i->new CompoundTag());
        }
        super.remove(reason);
    }
    @Override public boolean hurt(DamageSource source,float amount) { return false; }
    @Override public boolean fireImmune() { return true; }
    @Override public boolean canChangeDimensions() { return false; }
    @Override public boolean isPickable() { return !isRemoved(); }
    @Override public boolean isPushable() { return false; }
    @Override public boolean canBeCollidedWith() { return false; }
    @Override public ItemStack getPickResult() { return new ItemStack(GadgetRegistry.GOURMET_TABLECLOTH.get()); }
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket() { return NetworkHooks.getEntitySpawningPacket(this); }
}
