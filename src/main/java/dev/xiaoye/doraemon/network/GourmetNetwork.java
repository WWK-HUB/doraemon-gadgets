package dev.xiaoye.doraemon.network;

import dev.xiaoye.doraemon.gourmet.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.*;

/** The authenticated request contains no ItemStack, properties or client-supplied NBT. */
public final class GourmetNetwork {
    private static SimpleChannel channel;
    public record Order(int menu,UUID table,UUID session,long sequence,int revision,int catalog,ResourceLocation food,int count){
        void write(FriendlyByteBuf b){b.writeVarInt(menu);b.writeUUID(table);b.writeUUID(session);b.writeLong(sequence);b.writeVarInt(revision);b.writeVarInt(catalog);b.writeResourceLocation(food);b.writeVarInt(count);}
        static Order read(FriendlyByteBuf b){return new Order(b.readVarInt(),b.readUUID(),b.readUUID(),b.readLong(),b.readVarInt(),b.readVarInt(),b.readResourceLocation(),b.readVarInt());}
    }
    public record CatalogPage(int menu,UUID session,int revision,int total,int offset,List<ResourceLocation> foods){
        void write(FriendlyByteBuf b){b.writeVarInt(menu);b.writeUUID(session);b.writeVarInt(revision);b.writeVarInt(total);b.writeVarInt(offset);b.writeVarInt(foods.size());for(var id:foods)b.writeResourceLocation(id);}
        static CatalogPage read(FriendlyByteBuf b){
            int menu=b.readVarInt();UUID session=b.readUUID();int revision=b.readVarInt(),total=b.readVarInt(),offset=b.readVarInt(),size=b.readVarInt();
            if(size<0||size>256||total<0||total>65536||offset<0||offset+size>total)throw new IllegalArgumentException("Invalid gourmet catalogue page");
            List<ResourceLocation> ids=new ArrayList<>();for(int i=0;i<size;i++)ids.add(b.readResourceLocation());return new CatalogPage(menu,session,revision,total,offset,List.copyOf(ids));
        }
    }
    public static void register(SimpleChannel shared){
        channel=shared;
        shared.messageBuilder(Order.class,35,NetworkDirection.PLAY_TO_SERVER).encoder(Order::write).decoder(Order::read).consumerMainThread((p,c)->{
            ServerPlayer player=c.get().getSender();
            if(player!=null&&player.containerMenu instanceof GourmetTableclothMenu menu&&menu.containerId==p.menu)
                menu.request(player,p.table,p.session,p.sequence,p.revision,p.catalog,p.food,p.count);
        }).add();
        shared.messageBuilder(CatalogPage.class,36,NetworkDirection.PLAY_TO_CLIENT).encoder(CatalogPage::write).decoder(CatalogPage::read)
                .consumerMainThread((p,c)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->dev.xiaoye.doraemon.client.gourmet.GourmetTableclothScreen.catalog(p))).add();
    }
    public static void order(GourmetTableclothMenu menu,long sequence,ResourceLocation food,int count){
        channel.sendToServer(new Order(menu.containerId,menu.tableId(),menu.session(),sequence,menu.revision(),menu.catalogRevision(),food,count));
    }
    public static void catalog(ServerPlayer player,GourmetTableclothMenu menu,GourmetFoodCatalog.Catalog catalog){
        int total=Math.min(65536,catalog.items().size());
        if(total==0)channel.send(PacketDistributor.PLAYER.with(()->player),new CatalogPage(menu.containerId,menu.session(),catalog.revision(),0,0,List.of()));
        for(int at=0;at<total;at+=256)channel.send(PacketDistributor.PLAYER.with(()->player),new CatalogPage(menu.containerId,menu.session(),catalog.revision(),total,at,catalog.items().subList(at,Math.min(total,at+256))));
    }
    private GourmetNetwork(){}
}
