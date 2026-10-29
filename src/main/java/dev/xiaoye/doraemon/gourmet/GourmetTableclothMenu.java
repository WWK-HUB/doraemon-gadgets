package dev.xiaoye.doraemon.gourmet;

import dev.xiaoye.doraemon.network.GourmetNetwork;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** Shared inventory is read-only here. Only a validated world click transfers a serving. */
public final class GourmetTableclothMenu extends AbstractContainerMenu {
    public static final List<String> REASONS=List.of("ready","blocked","stale","quantity","food","cooldown","full","exhausted","ordered","support");
    private final GourmetTableclothEntity table;
    private final Inventory inventory;
    private final UUID tableId,session;
    private final SimpleContainer display=new SimpleContainer(4);
    private final DataSlot remaining=DataSlot.standalone(),cooldown=DataSlot.standalone(),free=DataSlot.standalone(),revision=DataSlot.standalone(),reason=DataSlot.standalone();
    private long lastRequest;
    private int sentCatalog=-1,clientCatalog=-1,catalogEpoch;
    private ResourceLocation[] assembling=new ResourceLocation[0];
    private int received;
    private List<ResourceLocation> choices=List.of();
    public GourmetTableclothMenu(int id,Inventory inventory,FriendlyByteBuf buf) {
        this(id,inventory,find(inventory,buf.readVarInt(),buf.readUUID()),buf.readUUID());
    }
    private static GourmetTableclothEntity find(Inventory inventory,int id,UUID uuid) {
        return inventory.player.level().getEntity(id) instanceof GourmetTableclothEntity cloth&&cloth.getUUID().equals(uuid)?cloth:null;
    }
    public GourmetTableclothMenu(int id,Inventory inventory,GourmetTableclothEntity table,UUID session) {
        super(GadgetRegistry.GOURMET_TABLECLOTH_MENU.get(),id);this.inventory=inventory;this.table=table;
        tableId=table==null?new UUID(0,0):table.getUUID();this.session=session;
        for(int i=0;i<4;i++)addSlot(new Slot(display,i,174+(i%2)*22,104+(i/2)*22){
            @Override public boolean mayPlace(ItemStack stack){return false;}
            @Override public boolean mayPickup(Player player){return false;}
        });
        addDataSlot(remaining);addDataSlot(cooldown);addDataSlot(free);addDataSlot(revision);addDataSlot(reason);
    }
    public UUID session(){return session;}
    public UUID tableId(){return tableId;}
    public int remaining(){return remaining.get();}
    public int cooldown(){return cooldown.get();}
    public int freeSlots(){return free.get();}
    public int revision(){return revision.get();}
    public int catalogRevision(){return inventory.player.level().isClientSide?clientCatalog:sentCatalog;}
    public int catalogEpoch(){return catalogEpoch;}
    public String reason(){return REASONS.get(Math.max(0,Math.min(REASONS.size()-1,reason.get())));}
    public List<ResourceLocation> choices(){return choices;}
    @Override public boolean stillValid(Player player){return player.level().isClientSide||table!=null&&player==inventory.player&&table.accessible(player);}
    @Override public void broadcastChanges(){
        if(!inventory.player.level().isClientSide&&table!=null) {
            remaining.set(table.remaining());cooldown.set(table.cooldown());free.set(table.freeSlots());revision.set(table.revision());
            for(int i=0;i<4;i++)display.setItem(i,table.serving(i).copy());
            if(inventory.player instanceof ServerPlayer server) {
                var catalog=GourmetFoodCatalog.get(server.server);
                if(sentCatalog!=catalog.revision()){sentCatalog=catalog.revision();GourmetNetwork.catalog(server,this,catalog);}
            }
        }
        super.broadcastChanges();
    }
    public String request(ServerPlayer player,UUID target,UUID suppliedSession,long sequence,int seenRevision,int seenCatalog,ResourceLocation food,int count){
        if(player.containerMenu!=this||!stillValid(player)||!tableId.equals(target)||!session.equals(suppliedSession))return "blocked";
        if(sequence<=lastRequest||sequence<=0)return "stale";
        // Consume failed request numbers too: an old cooling-down packet can never succeed later.
        lastRequest=sequence;
        String result=table.order(player,food,count,seenRevision,seenCatalog);
        reason.set(Math.max(0,REASONS.indexOf(result)));GourmetTableclothEntity.tell(player,result);broadcastChanges();return result;
    }
    public void receiveCatalog(int version,int total,int offset,List<ResourceLocation> page){
        if(total<0||total>65536||offset<0||offset+page.size()>total)return;
        if(version!=clientCatalog||assembling.length!=total){clientCatalog=version;assembling=new ResourceLocation[total];received=0;choices=List.of();catalogEpoch++;}
        for(int i=0;i<page.size();i++)if(assembling[offset+i]==null){assembling[offset+i]=page.get(i);received++;}
        if(received==total){choices=List.copyOf(Arrays.asList(assembling));catalogEpoch++;}
    }
    @Override public void clicked(int slot,int button,ClickType type,Player player){}
    @Override public ItemStack quickMoveStack(Player player,int index){return ItemStack.EMPTY;}
}
