package dev.xiaoye.doraemon.network;

import dev.xiaoye.doraemon.minidora.*;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.*;

public final class MiniDoraNetwork {
    private static SimpleChannel channel;
    public record Action(int menu,UUID robot,UUID session,long sequence,int action,UUID target){
        void write(FriendlyByteBuf b){b.writeVarInt(menu);b.writeUUID(robot);b.writeUUID(session);b.writeLong(sequence);b.writeVarInt(action);b.writeUUID(target);}
        static Action read(FriendlyByteBuf b){return new Action(b.readVarInt(),b.readUUID(),b.readUUID(),b.readLong(),b.readVarInt(),b.readUUID());}
    }
    public record Radar(int menu,UUID session,List<MiniDoraEntity.RadarTarget> targets){
        void write(FriendlyByteBuf b){b.writeVarInt(menu);b.writeUUID(session);b.writeVarInt(targets.size());for(var t:targets){b.writeUUID(t.id());b.writeItem(t.item());b.writeDouble(t.distance());b.writeVarInt(t.bearing());}}
        static Radar read(FriendlyByteBuf b){int menu=b.readVarInt();UUID session=b.readUUID();int count=b.readVarInt();if(count<0||count>8)throw new IllegalArgumentException("Invalid Mini Dora radar size");
            List<MiniDoraEntity.RadarTarget> targets=new ArrayList<>();for(int i=0;i<count;i++)targets.add(new MiniDoraEntity.RadarTarget(b.readUUID(),b.readItem(),b.readDouble(),b.readVarInt()));return new Radar(menu,session,List.copyOf(targets));}
    }
    public static void register(SimpleChannel shared){channel=shared;
        shared.messageBuilder(Action.class,37,NetworkDirection.PLAY_TO_SERVER).encoder(Action::write).decoder(Action::read).consumerMainThread((a,c)->{
            var p=c.get().getSender();if(p!=null&&p.containerMenu instanceof MiniDoraMenu m&&m.containerId==a.menu)m.request(p,a.robot,a.session,a.sequence,a.action,a.target);
        }).add();
        shared.messageBuilder(Radar.class,38,NetworkDirection.PLAY_TO_CLIENT).encoder(Radar::write).decoder(Radar::read).consumerMainThread((a,c)->
                DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->dev.xiaoye.doraemon.client.minidora.MiniDoraScreen.radar(a))).add();
    }
    public static void action(MiniDoraMenu menu,long sequence,int action,UUID target){channel.sendToServer(new Action(menu.containerId,menu.robotId(),menu.session(),sequence,action,target==null?new UUID(0,0):target));}
    public static void radar(ServerPlayer player,MiniDoraMenu menu,List<MiniDoraEntity.RadarTarget> targets){channel.send(PacketDistributor.PLAYER.with(()->player),new Radar(menu.containerId,menu.session(),targets));}
    private MiniDoraNetwork(){}
}
