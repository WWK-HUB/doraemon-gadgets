package dev.xiaoye.doraemon.network;

import dev.xiaoye.doraemon.throughring.RingConfigService;
import dev.xiaoye.doraemon.client.ring.RingScreen;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import java.util.UUID;
import java.util.function.Supplier;

public final class RingNetwork {
    private static SimpleChannel channel;
    public static void register(SimpleChannel shared) {
        channel=shared;
        shared.messageBuilder(Configure.class,5,NetworkDirection.PLAY_TO_SERVER)
                .encoder(Configure::encode).decoder(Configure::decode).consumerMainThread(Configure::handle).add();
        shared.messageBuilder(Snapshot.class,6,NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Snapshot::encode).decoder(Snapshot::decode).consumerMainThread(Snapshot::handle).add();
    }
    public static void configure(UUID token,int depth,boolean save) {channel.sendToServer(new Configure(token,depth,save));}
    public static void snapshot(ServerPlayer player,UUID token,int depth,boolean open,boolean saved) {
        channel.send(PacketDistributor.PLAYER.with(()->player),new Snapshot(token,depth,open,saved));
    }
    public record Configure(UUID session,int depth,boolean save) {
        static void encode(Configure p,FriendlyByteBuf b) {b.writeUUID(p.session);b.writeInt(p.depth);b.writeBoolean(p.save);}
        static Configure decode(FriendlyByteBuf b) {return new Configure(b.readUUID(),b.readInt(),b.readBoolean());}
        static void handle(Configure r,Supplier<NetworkEvent.Context> c) {var p=c.get().getSender();if(p!=null)RingConfigService.handle(p,r);}
    }
    public record Snapshot(UUID session,int depth,boolean open,boolean saved) {
        static void encode(Snapshot p,FriendlyByteBuf b) {b.writeUUID(p.session);b.writeInt(p.depth);b.writeBoolean(p.open);b.writeBoolean(p.saved);}
        static Snapshot decode(FriendlyByteBuf b) {return new Snapshot(b.readUUID(),b.readInt(),b.readBoolean(),b.readBoolean());}
        static void handle(Snapshot p,Supplier<NetworkEvent.Context> c) {DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->RingScreen.receive(p));}
    }
    private RingNetwork() {}
}
