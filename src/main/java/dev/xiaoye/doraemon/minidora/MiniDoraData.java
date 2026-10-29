package dev.xiaoye.doraemon.minidora;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.*;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import java.io.*;
import java.nio.channels.FileChannel;
import java.nio.file.*;
import java.util.*;

/** One server-wide authority. Entity chunks and carried items contain revocable credentials, not another inventory. */
public final class MiniDoraData extends SavedData {
    public enum Phase{ITEM,DEPLOYED,LOST,QUEUED}
    public static final String KEY="doraemon_gadgets:mini_dora", RECEIPT="doraemon_gadgets:mini_receipt", CURSOR="doraemon_gadgets:mini_cursor";
    private static final String FILE="doraemon_gadgets_minidora";
    public final Map<UUID,Robot> robots=new LinkedHashMap<>();
    private final Set<UUID> consumedDrops=new HashSet<>();
    private MinecraftServer server;
    private boolean uncertain;
    public static final class Robot {
        public final UUID id;
        public UUID owner,credential=UUID.randomUUID(),entity=UUID.randomUUID();
        public Phase phase=Phase.ITEM;
        public int color=DyeColor.RED.getId(),energy=1000,revision;
        public float health=20;
        public boolean shutdown,follow=true,pickup,light,defense=true,busy;
        public long radarReady,cannonReady;
        public ResourceLocation dimension=ResourceLocation.parse("minecraft:overworld");
        public BlockPos position=BlockPos.ZERO,stay=BlockPos.ZERO,safe=BlockPos.ZERO;
        public ItemStack original=ItemStack.EMPTY;
        public CompoundTag pending;
        public final MiniDoraPocket pocket;
        private final MiniDoraData data;
        Robot(MiniDoraData data,UUID id){this.data=data;this.id=id;pocket=new MiniDoraPocket(this::changed);}
        public void changed(){revision=(revision+1)&32767;data.setDirty();}
        public CompoundTag save(){
            var n=new CompoundTag();n.putUUID("Id",id);if(owner!=null)n.putUUID("Owner",owner);n.putUUID("Credential",credential);n.putUUID("Entity",entity);
            n.putString("Phase",phase.name());n.putInt("Color",color);n.putInt("Energy",energy);n.putFloat("Health",health);n.putBoolean("Shutdown",shutdown);
            n.putBoolean("Follow",follow);n.putBoolean("Pickup",pickup);n.putBoolean("Light",light);n.putBoolean("Defense",defense);
            n.putLong("RadarReady",radarReady);n.putLong("CannonReady",cannonReady);n.putInt("Revision",revision);n.putString("Dimension",dimension.toString());
            n.put("Position",NbtUtils.writeBlockPos(position));n.put("Stay",NbtUtils.writeBlockPos(stay));n.put("Safe",NbtUtils.writeBlockPos(safe));
            n.put("Original",original.save(new CompoundTag()));n.put("Pocket",pocket.save());return n;
        }
        void load(CompoundTag n){
            owner=n.hasUUID("Owner")?n.getUUID("Owner"):null;credential=n.hasUUID("Credential")?n.getUUID("Credential"):UUID.randomUUID();entity=n.hasUUID("Entity")?n.getUUID("Entity"):UUID.randomUUID();
            phase=Phase.valueOf(n.getString("Phase"));
            color=n.contains("Color")?Math.max(0,Math.min(15,n.getInt("Color"))):DyeColor.RED.getId();energy=n.contains("Energy")?Math.max(0,Math.min(1000,n.getInt("Energy"))):1000;
            health=Math.max(1,Math.min(20,n.getFloat("Health")));shutdown=n.getBoolean("Shutdown");follow=!n.contains("Follow")||n.getBoolean("Follow");
            pickup=n.getBoolean("Pickup");light=n.getBoolean("Light");defense=!n.contains("Defense")||n.getBoolean("Defense");
            radarReady=n.getLong("RadarReady");cannonReady=n.getLong("CannonReady");revision=n.getInt("Revision")&32767;
            var dim=ResourceLocation.tryParse(n.getString("Dimension"));dimension=dim==null?ResourceLocation.parse("minecraft:overworld"):dim;
            position=NbtUtils.readBlockPos(n.getCompound("Position"));stay=NbtUtils.readBlockPos(n.getCompound("Stay"));safe=NbtUtils.readBlockPos(n.getCompound("Safe"));
            original=ItemStack.of(n.getCompound("Original"));pocket.load(n.getList("Pocket",Tag.TAG_COMPOUND));
        }
        public ItemStack item(){
            ItemStack item=original.isEmpty()?new ItemStack(dev.xiaoye.doraemon.registry.GadgetRegistry.MINI_DORA.get()):original.copyWithCount(1);
            item.removeTagKey(KEY);item.getOrCreateTag().put(KEY,save());return item;
        }
        public boolean available(){return pending==null&&!busy&&!data.uncertain;}
    }
    public static MiniDoraData get(MinecraftServer server){
        var data=server.overworld().getDataStorage().computeIfAbsent(MiniDoraData::load,()->{
            var d=new MiniDoraData();
            if(Files.exists(server.getWorldPath(LevelResource.ROOT).resolve("data/"+FILE+".dat")))d.uncertain=true;
            return d;
        },FILE);data.server=server;return data;
    }
    public Robot find(UUID id){return robots.get(id);}
    public Robot fresh(UUID id){var r=new Robot(this,id);robots.put(id,r);setDirty();return r;}
    public long deployed(UUID owner){return robots.values().stream().filter(r->owner.equals(r.owner)&&(r.phase==Phase.DEPLOYED||r.phase==Phase.LOST||r.pending!=null)).count();}
    public List<Robot> owned(UUID owner){return robots.values().stream().filter(r->owner.equals(r.owner)).toList();}
    public boolean consumed(UUID id){return consumedDrops.contains(id);}
    public boolean certain(){return !uncertain;}
    public boolean actorReady(UUID owner){return certain()&&owned(owner).stream().noneMatch(r->r.pending!=null||r.busy);}
    public static MiniDoraData load(CompoundTag root){
        var data=new MiniDoraData();if(root.getInt("Schema")!=1){data.uncertain=true;return data;}data.uncertain=root.getBoolean("Uncertain");
        try{
            for(var raw:root.getList("Robots",Tag.TAG_COMPOUND)){var n=(CompoundTag)raw;var r=new Robot(data,n.getUUID("Id"));r.load(n);if(n.contains("Pending",Tag.TAG_COMPOUND)){r.pending=n.getCompound("Pending").copy();if(!r.pending.hasUUID("Actor")||!r.pending.hasUUID("Receipt")||!r.pending.contains("Before",Tag.TAG_COMPOUND)||!r.pending.contains("After",Tag.TAG_COMPOUND))data.uncertain=true;}if(data.robots.put(r.id,r)!=null)data.uncertain=true;}
            for(var raw:root.getList("ConsumedDrops",Tag.TAG_INT_ARRAY))data.consumedDrops.add(NbtUtils.loadUUID(raw));
        }catch(RuntimeException corrupt){data.uncertain=true;}
        return data;
    }
    @Override public CompoundTag save(CompoundTag root){
        root.putInt("Schema",1);root.putBoolean("Uncertain",uncertain);var records=new ListTag();
        for(var r:robots.values()){var n=r.save();if(r.pending!=null)n.put("Pending",r.pending.copy());records.add(n);}root.put("Robots",records);
        var receipts=new ListTag();for(var id:consumedDrops)receipts.add(NbtUtils.createUUID(id));root.put("ConsumedDrops",receipts);return root;
    }
    @Override public void save(File destination){
        if(!isDirty())return;
        var root=new CompoundTag();root.put("data",save(new CompoundTag()));root.putInt("DataVersion",SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        try{
            Path target=destination.toPath(),temporary=target.resolveSibling(target.getFileName()+".tmp");Files.createDirectories(target.toAbsolutePath().getParent());
            NbtIo.writeCompressed(root,temporary.toFile());try(var file=FileChannel.open(temporary,StandardOpenOption.WRITE)){file.force(true);}
            Files.move(temporary,target,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);setDirty(false);
        }catch(IOException failure){uncertain=true;throw new UncheckedIOException("Mini Dora ledger could not be committed; robot operations are locked",failure);}
    }
    public void checkpoint(){setDirty();save(server.getWorldPath(LevelResource.ROOT).resolve("data/"+FILE+".dat").toFile());}
    public void prepare(Robot robot,CompoundTag before,ServerPlayer actor){
        var pending=new CompoundTag();pending.put("Before",before);pending.put("After",robot.save());pending.putUUID("Receipt",UUID.randomUUID());pending.putUUID("Actor",actor.getUUID());
        robot.pending=pending;checkpoint();
    }
    /** The actor file atomically carries its inventory, cursor and transaction receipt together. */
    public void commit(Robot robot,ServerPlayer actor){
        actor.getPersistentData().putUUID(RECEIPT,robot.pending.getUUID("Receipt"));savePlayer(actor);
        robot.pending=null;checkpoint();
    }
    public void savePlayer(ServerPlayer player){
        ((dev.xiaoye.doraemon.mixin.MiniDoraPlayerStorageAccessor)player.server).doraemon$miniPlayerStorage().save(player);
        try{
            var root=NbtIo.readCompressed(player.server.getWorldPath(LevelResource.PLAYER_DATA_DIR).resolve(player.getStringUUID()+".dat").toFile());
            var expected=player.getPersistentData();var actual=root.getCompound("ForgeData");
            if(expected.hasUUID(RECEIPT)&&(!actual.hasUUID(RECEIPT)||!expected.getUUID(RECEIPT).equals(actual.getUUID(RECEIPT))))throw new IOException("Player receipt was not saved");
        }catch(IOException failure){throw new UncheckedIOException("Mini Dora player transaction remains pending",failure);}
    }
    public void resolve(ServerPlayer player){
        if(!certain()){MiniDoraItem.tell(player,"locked");return;}
        boolean changed=false;
        for(var it=robots.entrySet().iterator();it.hasNext();){var r=it.next().getValue();if(r.pending==null||!player.getUUID().equals(r.pending.getUUID("Actor")))continue;
            var pending=r.pending;boolean accepted=player.getPersistentData().hasUUID(RECEIPT)&&player.getPersistentData().getUUID(RECEIPT).equals(pending.getUUID("Receipt"));
            var chosen=pending.getCompound(accepted?"After":"Before");var prior=r.save();
            try{
                if(chosen.getBoolean("Absent")){if(accepted)throw new IllegalArgumentException("Invalid committed robot state");it.remove();}
                else{
                    if(!chosen.hasUUID("Id")||!chosen.getUUID("Id").equals(r.id)||!chosen.hasUUID("Owner")||!chosen.getUUID("Owner").equals(r.owner))throw new IllegalArgumentException("Invalid robot recovery identity");
                    r.load(chosen);r.pending=null;
                }changed=true;
            }catch(RuntimeException corrupt){r.load(prior);uncertain=true;MiniDoraItem.tell(player,"locked");return;}
        }if(changed)checkpoint();
    }
    /** Commit inventory and a consumed-drop tombstone before removing the source entity. */
    public boolean pickup(Robot robot,UUID item,ItemStack stack){
        if(!robot.available()||consumed(item)||robot.energy<MiniDoraTuning.PICKUP_COST||!robot.pocket.canInsertWhole(stack))return false;
        var before=robot.save();robot.busy=true;
        try{robot.pocket.insertWhole(stack);robot.energy-=MiniDoraTuning.PICKUP_COST;robot.changed();consumedDrops.add(item);checkpoint();return true;}
        catch(RuntimeException failure){robot.load(before);consumedDrops.remove(item);throw failure;}
        finally{robot.busy=false;}
    }
}
