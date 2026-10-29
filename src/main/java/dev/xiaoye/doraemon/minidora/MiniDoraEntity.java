package dev.xiaoye.doraemon.minidora;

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
import net.minecraft.tags.TagKey;
import net.minecraft.world.*;
import net.minecraft.world.damagesource.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.pathfinder.BlockPathTypes;
import net.minecraft.world.phys.*;
import net.minecraftforge.common.*;
import net.minecraftforge.event.ForgeEventFactory;
import net.minecraftforge.network.NetworkHooks;
import java.util.*;

public final class MiniDoraEntity extends PathfinderMob {
    private static final EntityDataAccessor<CompoundTag> VIEW=SynchedEntityData.defineId(MiniDoraEntity.class,EntityDataSerializers.COMPOUND_TAG);
    private UUID robotId,credential;
    private boolean retired;
    public UUID selectedDrop;
    public String task="following";
    public record RadarTarget(UUID id,ItemStack item,double distance,int bearing){}
    private List<RadarTarget> radar=List.of();
    public MiniDoraEntity(EntityType<? extends MiniDoraEntity> type,Level level){
        super(type,level);setPersistenceRequired();setPathfindingMalus(BlockPathTypes.LAVA,-1);setPathfindingMalus(BlockPathTypes.DAMAGE_FIRE,-1);
        setPathfindingMalus(BlockPathTypes.DANGER_FIRE,-1);setPathfindingMalus(BlockPathTypes.WATER,-1);
    }
    public static AttributeSupplier.Builder attributes(){return Mob.createMobAttributes().add(Attributes.MAX_HEALTH,20).add(Attributes.MOVEMENT_SPEED,.3).add(Attributes.FOLLOW_RANGE,32);}
    @Override protected void defineSynchedData(){super.defineSynchedData();entityData.define(VIEW,new CompoundTag());}
    @Override protected void registerGoals(){goalSelector.addGoal(0,new FloatGoal(this));goalSelector.addGoal(1,new MiniDoraFollowGoal(this));}
    public void assign(MiniDoraData.Robot r){robotId=r.id;credential=r.credential;setUUID(r.entity);setHealth(r.health);if(r.original.hasCustomHoverName())setCustomName(r.original.getHoverName());refresh(r);}
    public UUID robotId(){return robotId;}
    public MiniDoraData.Robot record(){
        if(!(level() instanceof ServerLevel world)||robotId==null)return null;
        var r=MiniDoraData.get(world.getServer()).find(robotId);
        return r!=null&&r.phase==MiniDoraData.Phase.DEPLOYED&&r.entity.equals(getUUID())&&r.credential.equals(credential)
                &&r.dimension.equals(level().dimension().location())&&r.available()?r:null;
    }
    public CompoundTag view(){return entityData.get(VIEW);}
    public int color(){return view().contains("Color")?view().getInt("Color"):DyeColor.RED.getId();}
    public boolean shutdown(){return view().getBoolean("Shutdown");}
    public boolean lit(){return view().getBoolean("Lit");}
    public int actionAge(){return (int)Math.max(0,Math.min(Integer.MAX_VALUE,level().getGameTime()-view().getLong("ActionTick")));}
    public void animate(String action){var n=view().copy();n.putString("Action",action);n.putLong("ActionTick",level().getGameTime());entityData.set(VIEW,n);}
    public void refresh(){var r=record();if(r!=null)refresh(r);}
    private void refresh(MiniDoraData.Robot r){
        var n=view().copy();n.putInt("Color",r.color);n.putInt("Energy",r.energy);n.putBoolean("Shutdown",r.shutdown);n.putBoolean("Follow",r.follow);
        n.putBoolean("Lit",r.light&&!r.shutdown&&r.energy>0);n.putUUID("Owner",r.owner);n.putUUID("Robot",r.id);n.putString("Task",task);
        entityData.set(VIEW,n);if(getHealth()!=r.health)setHealth(r.health);
    }
    public ServerPlayer owner(){var r=record();if(r==null)return null;var owner=((ServerLevel)level()).getServer().getPlayerList().getPlayer(r.owner);
        return owner!=null?owner:level().getPlayerByUUID(r.owner) instanceof ServerPlayer local?local:null;}
    public boolean accessible(ServerPlayer player){var r=record();return r!=null&&r.owner.equals(player.getUUID())&&player.level()==level()
            &&player.distanceToSqr(this)<=36&&player.hasLineOfSight(this)&&MiniDoraItem.permission(player,player.serverLevel(),blockPosition(),CompatAccessEvent.Action.MINI_DORA);}
    public static boolean safeSpot(ServerLevel level,BlockPos at,MiniDoraEntity entity){
        if(!level.hasChunkAt(at)||!level.getWorldBorder().isWithinBounds(at)||at.getY()<=level.getMinBuildHeight()||at.getY()+1>=level.getMaxBuildHeight())return false;
        if(!level.getBlockState(at.below()).isFaceSturdy(level,at.below(),Direction.UP)||!level.getFluidState(at).isEmpty()||!level.getFluidState(at.below()).isEmpty())return false;
        for(var pos:new BlockPos[]{at,at.above()}){var block=level.getBlockState(pos);
            if(block.is(net.minecraft.tags.BlockTags.FIRE)||block.is(net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH)
                    ||block.is(net.minecraft.world.level.block.Blocks.WITHER_ROSE)||block.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW))return false;
        }
        var floor=level.getBlockState(at.below());if(floor.is(net.minecraft.world.level.block.Blocks.MAGMA_BLOCK)||floor.is(net.minecraft.world.level.block.Blocks.CAMPFIRE)||floor.is(net.minecraft.world.level.block.Blocks.SOUL_CAMPFIRE)||floor.is(net.minecraft.world.level.block.Blocks.CACTUS))return false;
        var box=new AABB(at.getX()+.2,at.getY()+.01,at.getZ()+.2,at.getX()+.8,at.getY()+.89,at.getZ()+.8);
        return level.noCollision(entity,box)&&level.getEntities(entity,box,e->e instanceof LivingEntity&&!e.isSpectator()).isEmpty();
    }
    public boolean catchUp(ServerPlayer owner){
        var r=record();if(r==null||!r.follow||r.shutdown||owner.level()!=level())return false;
        var level=(ServerLevel)level();
        for(int radius=2;radius<=4;radius++)for(int x=-radius;x<=radius;x++)for(int z=-radius;z<=radius;z++){
            if(Math.abs(x)!=radius&&Math.abs(z)!=radius)continue;
            for(int y:new int[]{0,1,-1,2,-2}){var at=owner.blockPosition().offset(x,y,z);
                if(safeSpot(level,at,this)&&MiniDoraItem.permission(owner,level,at,CompatAccessEvent.Action.MINI_DORA)){
                    getNavigation().stop();teleportTo(at.getX()+.5,at.getY(),at.getZ()+.5);r.position=at;r.safe=at;r.changed();return true;
                }
            }
        }return false;
    }
    public boolean legalDrop(ServerPlayer owner,ItemEntity item){
        if(item.isRemoved()||!item.isAlive()||item.hasPickUpDelay()||item.getItem().isEmpty()||item.getClass()!=ItemEntity.class
                ||!item.getPersistentData().isEmpty()||!MiniDoraPocket.allowed(item.getItem()))return false;
        if(MiniDoraData.get(owner.server).consumed(item.getUUID()))return false;
        var saved=item.saveWithoutId(new CompoundTag());
        if(saved.hasUUID("Owner")&&!saved.getUUID("Owner").equals(owner.getUUID()))return false;
        if(saved.hasUUID("Thrower")&&!saved.getUUID("Thrower").equals(owner.getUUID())&&item.getAge()<200)return false;
        return MiniDoraItem.permission(owner,(ServerLevel)level(),item.blockPosition(),CompatAccessEvent.Action.MINI_DORA_PICKUP)
                &&MiniDoraItem.permission(owner,(ServerLevel)level(),blockPosition(),CompatAccessEvent.Action.MINI_DORA_PICKUP);
    }
    public boolean pick(ItemEntity item,ServerPlayer owner){
        var r=record();if(r==null||r.shutdown||r.energy<MiniDoraTuning.PICKUP_COST||distanceToSqr(item)>1.25*1.25||!hasLineOfSight(item)||!legalDrop(owner,item))return false;
        ItemStack before=item.getItem().copy();
        if(ForgeEventFactory.onItemPickup(item,owner)<0||!legalDrop(owner,item)||!ItemStack.matches(before,item.getItem()))return false;
        if(!MiniDoraData.get(owner.server).pickup(r,item.getUUID(),before))return false;
        item.setItem(ItemStack.EMPTY);item.discard();animate("pickup");refresh();
        level().playSound(null,blockPosition(),SoundEvents.ITEM_PICKUP,SoundSource.NEUTRAL,.3F,1.4F);return true;
    }
    public List<RadarTarget> radar(){return radar;}
    public boolean scan(ServerPlayer owner){
        var r=record();long now=owner.server.overworld().getGameTime();
        if(!accessible(owner)||r==null||r.shutdown||r.energy<MiniDoraTuning.RADAR_COST||now<r.radarReady)return false;
        var found=level().getEntitiesOfClass(ItemEntity.class,getBoundingBox().inflate(MiniDoraTuning.RADAR_RADIUS),i->distanceToSqr(i)<=MiniDoraTuning.RADAR_RADIUS*MiniDoraTuning.RADAR_RADIUS&&legalDrop(owner,i));
        found.sort(Comparator.comparingDouble(this::distanceToSqr));List<RadarTarget> next=new ArrayList<>();
        for(var item:found.stream().limit(8).toList()){
            double yaw=Math.toDegrees(Math.atan2(-(item.getX()-owner.getX()),item.getZ()-owner.getZ()))-owner.getYRot();
            int bearing=Math.floorMod((int)Math.round(-yaw/45),8);next.add(new RadarTarget(item.getUUID(),item.getItem().copyWithCount(1),distanceTo(item),bearing));
        }
        if(!MiniDoraItem.change(owner,r,()->{r.energy-=MiniDoraTuning.RADAR_COST;r.radarReady=now+MiniDoraTuning.RADAR_COOLDOWN;}))return false;
        radar=List.copyOf(next);animate("radar");refresh();return true;
    }
    public boolean select(ServerPlayer owner,UUID id){
        var r=record();if(!accessible(owner)||r==null||r.shutdown||r.energy<1)return false;
        var target=((ServerLevel)level()).getEntity(id);
        if(!(target instanceof ItemEntity item)||distanceToSqr(item)>256||!legalDrop(owner,item)||!r.follow&&item.distanceToSqr(Vec3.atCenterOf(r.stay))>36)return false;
        selectedDrop=id;return true;
    }
    private void defend(MiniDoraData.Robot r,ServerPlayer owner){
        long now=owner.server.overworld().getGameTime();if(!r.defense||r.energy<MiniDoraTuning.CANNON_COST||now<r.cannonReady)return;
        TagKey<EntityType<?>> deny=TagKey.create(net.minecraft.core.registries.Registries.ENTITY_TYPE,ResourceLocation.parse("doraemon_gadgets:mini_dora_cannon_deny"));
        var enemies=level().getEntitiesOfClass(Mob.class,getBoundingBox().inflate(MiniDoraTuning.CANNON_RADIUS),m->m instanceof Enemy&&m.isAlive()&&distanceToSqr(m)<=MiniDoraTuning.CANNON_RADIUS*MiniDoraTuning.CANNON_RADIUS&&!m.getType().is(deny)
                &&!dev.xiaoye.doraemon.momotaro.MomotaroState.isTamed(m)
                &&!isAlliedTo(m)&&hasLineOfSight(m)&&(m.getTarget()==owner||m.getTarget()==this||m.getTarget()==null&&m.distanceToSqr(owner)<=16&&m.getSensing().hasLineOfSight(owner)));
        enemies.sort(Comparator.comparingDouble(this::distanceToSqr));
        for(var target:enemies){
            if(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE)>=1||!MiniDoraItem.permission(owner,(ServerLevel)level(),target.blockPosition(),CompatAccessEvent.Action.MINI_DORA_DEFEND))continue;
            r.energy-=MiniDoraTuning.CANNON_COST;r.cannonReady=now+MiniDoraTuning.CANNON_COOLDOWN;r.changed();MiniDoraData.get(owner.server).checkpoint();
            double x=getX()-target.getX(),z=getZ()-target.getZ();if(x*x+z*z<.001)x=1;
            target.knockback(.4,x,z);target.hurtMarked=true;animate("cannon");
            level().playSound(null,blockPosition(),SoundEvents.PLAYER_ATTACK_KNOCKBACK,SoundSource.NEUTRAL,.4F,1.8F);
            ((ServerLevel)level()).sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD,getX(),getY()+.45,getZ(),6,.15,.1,.15,.02);break;
        }
    }
    @Override public void tick(){
        if(!level().isClientSide){
            var r=record();if(r==null){
                var stored=robotId==null?null:MiniDoraData.get(((ServerLevel)level()).getServer()).find(robotId);
                if(!MiniDoraData.get(((ServerLevel)level()).getServer()).certain()||stored!=null&&(stored.pending!=null||stored.busy)){getNavigation().stop();return;}
                retire();return;
            }
            if(getY()<level().getMinBuildHeight()-16){r.phase=MiniDoraData.Phase.LOST;r.shutdown=true;r.health=1;r.changed();MiniDoraData.get(((ServerLevel)level()).getServer()).checkpoint();retire();return;}
            setNoAi(r.shutdown);if(r.shutdown)getNavigation().stop();
        }
        super.tick();if(!(level() instanceof ServerLevel world))return;
        var r=record();if(r==null)return;
        if(tickCount%MiniDoraTuning.WORK_INTERVAL==0){
            r.position=blockPosition();if(safeSpot(world,blockPosition(),this))r.safe=blockPosition();r.health=getHealth();r.changed();
            var owner=owner();
            if(!r.shutdown&&r.light&&r.energy>0)r.energy-=MiniDoraTuning.LIGHT_COST;
            if(!r.shutdown&&owner!=null&&owner.level()==level())defend(r,owner);
            refresh(r);
        }
    }
    @Override protected InteractionResult mobInteract(Player player,InteractionHand hand){
        if(level().isClientSide)return InteractionResult.SUCCESS;
        if(!(player instanceof ServerPlayer owner)||!accessible(owner)){MiniDoraItem.tell(player,"not_owner");return InteractionResult.FAIL;}
        var r=record();var held=player.getItemInHand(hand);
        if(player.isShiftKeyDown()&&held.isEmpty()){MiniDoraItem.recover(owner,r);return InteractionResult.CONSUME;}
        if(held.is(Items.IRON_INGOT)&&r.shutdown){
            MiniDoraItem.modify(owner,r,held);refresh();animate("happy");owner.inventoryMenu.broadcastChanges();return InteractionResult.CONSUME;
        }
        if(held.getItem() instanceof DyeItem||held.is(Items.REDSTONE)){MiniDoraItem.tell(owner,"item_use");return InteractionResult.CONSUME;}
        MiniDoraEvents.restoreCursor(owner);
        if(owner.getPersistentData().contains(MiniDoraData.CURSOR)&&!owner.getPersistentData().getCompound(MiniDoraData.CURSOR).isEmpty()){
            MiniDoraItem.tell(owner,"cursor_waiting");return InteractionResult.CONSUME;
        }
        UUID session=UUID.randomUUID();
        NetworkHooks.openScreen(owner,new SimpleMenuProvider((id,inv,p)->new MiniDoraMenu(id,inv,this,session),getDisplayName()),
                buffer->{buffer.writeVarInt(getId());buffer.writeUUID(getUUID());buffer.writeUUID(robotId);buffer.writeUUID(session);});
        return InteractionResult.CONSUME;
    }
    @Override public boolean hurt(DamageSource source,float amount){
        if(level().isClientSide)return false;var r=record();if(r==null||r.shutdown)return false;
        if(source.is(DamageTypes.FELL_OUT_OF_WORLD)){r.phase=MiniDoraData.Phase.LOST;r.shutdown=true;r.health=1;r.changed();MiniDoraData.get(((ServerLevel)level()).getServer()).checkpoint();retire();return false;}
        if(amount>=getHealth()){shutdownNow();return false;}
        boolean result=super.hurt(source,amount);r.health=getHealth();r.changed();MiniDoraData.get(((ServerLevel)level()).getServer()).checkpoint();return result;
    }
    private void shutdownNow(){var r=record();if(r==null)return;r.shutdown=true;r.health=1;setHealth(1);setNoAi(true);getNavigation().stop();r.changed();MiniDoraData.get(((ServerLevel)level()).getServer()).checkpoint();animate("shutdown");refresh();}
    @Override public void kill(){if(level().isClientSide)return;shutdownNow();}
    public void retire(){retired=true;if(level() instanceof ServerLevel server)server.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF,getX(),getY()+.35,getZ(),6,.15,.18,.15,0);super.remove(RemovalReason.DISCARDED);}
    @Override public void remove(RemovalReason reason){
        if(!retired&&!level().isClientSide&&reason.shouldDestroy()){var r=record();if(r!=null){r.phase=MiniDoraData.Phase.LOST;r.shutdown=true;r.changed();MiniDoraData.get(((ServerLevel)level()).getServer()).checkpoint();}}
        super.remove(reason);
    }
    @Override public boolean canChangeDimensions(){return false;}
    @Override public boolean removeWhenFarAway(double distance){return false;}
    @Override public boolean isAlliedTo(Entity other){
        if(other instanceof Player p&&view().hasUUID("Owner")&&view().getUUID("Owner").equals(p.getUUID()))return true;
        if(other instanceof MiniDoraEntity mini&&view().hasUUID("Owner")&&mini.view().hasUUID("Owner")&&view().getUUID("Owner").equals(mini.view().getUUID("Owner")))return true;
        return super.isAlliedTo(other);
    }
    @Override public void addAdditionalSaveData(CompoundTag n){super.addAdditionalSaveData(n);if(robotId!=null)n.putUUID("Robot",robotId);if(credential!=null)n.putUUID("Credential",credential);n.put("Preview",view());}
    @Override public void readAdditionalSaveData(CompoundTag n){super.readAdditionalSaveData(n);robotId=n.hasUUID("Robot")?n.getUUID("Robot"):null;credential=n.hasUUID("Credential")?n.getUUID("Credential"):null;if(n.contains("Preview",Tag.TAG_COMPOUND))entityData.set(VIEW,n.getCompound("Preview"));}
    @Override public Packet<ClientGamePacketListener> getAddEntityPacket(){return NetworkHooks.getEntitySpawningPacket(this);}
}
