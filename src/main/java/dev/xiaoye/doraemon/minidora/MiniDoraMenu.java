package dev.xiaoye.doraemon.minidora;

import dev.xiaoye.doraemon.network.MiniDoraNetwork;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import java.util.*;

public final class MiniDoraMenu extends AbstractContainerMenu {
    private final MiniDoraEntity entity;
    private final Inventory inventory;
    private UUID robotId;
    private final UUID session;
    private final DataSlot energy=DataSlot.standalone(),color=DataSlot.standalone(),flags=DataSlot.standalone(),health=DataSlot.standalone(),count=DataSlot.standalone();
    private long sequence;
    private boolean applyingClick,closed;
    private List<MiniDoraEntity.RadarTarget> radar=List.of();
    public MiniDoraMenu(int id,Inventory inventory,FriendlyByteBuf buf){
        this(id,inventory,find(inventory,buf.readVarInt(),buf.readUUID()),buf.readUUID(),buf.readUUID());
    }
    private static MiniDoraEntity find(Inventory inv,int id,UUID uuid){return inv.player.level().getEntity(id) instanceof MiniDoraEntity mini&&mini.getUUID().equals(uuid)?mini:null;}
    public MiniDoraMenu(int id,Inventory inventory,MiniDoraEntity entity,UUID session){this(id,inventory,entity,entity.robotId(),session);}
    private MiniDoraMenu(int id,Inventory inventory,MiniDoraEntity entity,UUID robot,UUID session){
        super(GadgetRegistry.MINI_DORA_MENU.get(),id);this.inventory=inventory;this.entity=entity;robotId=robot;this.session=session;
        var record=entity==null?null:entity.record();Container pocket=record==null?new SimpleContainer(27):record.pocket;
        for(int slot=0;slot<27;slot++)addSlot(new Slot(pocket,slot,8+slot%9*18,88+slot/9*18){
            @Override public boolean mayPlace(ItemStack stack){return pocket.canPlaceItem(getContainerSlot(),stack)&&MiniDoraPocket.allowed(stack);}
            @Override public boolean mayPickup(Player p){return !(pocket instanceof MiniDoraPocket raw)||!raw.missing(getContainerSlot());}
        });
        for(int row=0;row<3;row++)for(int col=0;col<9;col++)addSlot(new Slot(inventory,col+row*9+9,8+col*18,154+row*18));
        for(int col=0;col<9;col++)addSlot(new Slot(inventory,col,8+col*18,212));
        addDataSlot(energy);addDataSlot(color);addDataSlot(flags);addDataSlot(health);addDataSlot(count);
    }
    public UUID robotId(){return robotId;}
    public UUID session(){return session;}
    public MiniDoraEntity entity(){return entity;}
    public int energy(){return energy.get();}
    public int color(){return color.get();}
    public int flags(){return flags.get();}
    public int health(){return health.get();}
    public int deployed(){return count.get();}
    public List<MiniDoraEntity.RadarTarget> radar(){return radar;}
    public void radar(List<MiniDoraEntity.RadarTarget> targets){radar=List.copyOf(targets);}
    @Override public boolean stillValid(Player player){return !closed&&(player.level().isClientSide||player==inventory.player&&entity!=null&&player instanceof ServerPlayer server&&entity.accessible(server));}
    @Override public void broadcastChanges(){
        if(!inventory.player.level().isClientSide&&entity!=null){var r=entity.record();if(r!=null){
            energy.set(r.energy);color.set(r.color);flags.set((r.follow?1:0)|(r.pickup?2:0)|(r.light?4:0)|(r.defense?8:0)|(r.shutdown?16:0));
            health.set(Math.round(r.health*10));count.set((int)MiniDoraData.get(((ServerPlayer)inventory.player).server).deployed(r.owner));
        }}super.broadcastChanges();
    }
    public boolean request(ServerPlayer player,UUID robot,UUID suppliedSession,long seq,int action,UUID target){
        if(player.containerMenu!=this||!robotId.equals(robot)||!session.equals(suppliedSession)||seq<=sequence||seq<=0||!stillValid(player))return false;
        sequence=seq;var r=entity.record();if(r==null)return false;
        boolean result;
        if(action==4){result=entity.scan(player);if(result){radar=entity.radar();MiniDoraNetwork.radar(player,this,radar);}}
        else if(action==6)result=entity.select(player,target);
        else if(action>=0&&action<=5){result=MiniDoraItem.change(player,r,()->{
            switch(action){
                case 0->{r.follow=true;entity.getNavigation().stop();entity.selectedDrop=null;}
                case 1->{r.follow=false;r.stay=entity.blockPosition();entity.getNavigation().stop();entity.selectedDrop=null;}
                case 2->r.pickup=!r.pickup;
                case 3->r.light=!r.light;
                case 5->r.defense=!r.defense;
            }
        });}else return false;
        if(!result)MiniDoraItem.tell(player,"work_blocked");entity.refresh();broadcastChanges();return result;
    }
    @Override public void clicked(int slot,int button,ClickType type,Player player){
        if(!stillValid(player)||type==ClickType.CLONE||type==ClickType.THROW||slot<0)return;
        if(player instanceof ServerPlayer server){var record=entity.record();if(record!=null)MiniDoraItem.change(server,record,()->{
            applyingClick=true;try{super.clicked(slot,button,type,player);}finally{applyingClick=false;}
        });}
        else super.clicked(slot,button,type,player);
    }
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(!applyingClick&&!stillValid(player))return ItemStack.EMPTY;
        if(index<0||index>=slots.size())return ItemStack.EMPTY;var source=slots.get(index);if(!source.hasItem()||!source.mayPickup(player))return ItemStack.EMPTY;
        var stack=source.getItem();var copy=stack.copy();
        if(index<27){if(!moveItemStackTo(stack,27,63,true))return ItemStack.EMPTY;}
        else if(!MiniDoraPocket.allowed(stack)||!moveItemStackTo(stack,0,27,false))return ItemStack.EMPTY;
        if(stack.isEmpty())source.setByPlayer(ItemStack.EMPTY);else source.setChanged();source.onTake(player,stack);return copy;
    }
    @Override public void removed(Player player){
        if(closed)return;closed=true;
        if(player instanceof ServerPlayer server){
            // Keep a full-inventory cursor in the player's atomic save, rather than a separate dropped entity.
            MiniDoraEvents.stow(server,getCarried().copy());setCarried(ItemStack.EMPTY);
        }else super.removed(player);
    }
}
