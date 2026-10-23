package dev.xiaoye.doraemon.network;

import dev.xiaoye.doraemon.client.portal.PortalClient;
import dev.xiaoye.doraemon.portal.*;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.*;
import net.minecraftforge.network.simple.SimpleChannel;
import java.io.*;
import java.util.UUID;
import java.util.zip.*;

/** Dedicated, dimension-tagged scene traffic never enters the active world's vanilla packet handler. */
public final class PortalNetwork {
    public static final int MAX_RAW=2*1024*1024, MAX_COMPRESSED=256*1024;
    private static SimpleChannel channel;
    public static void register(SimpleChannel shared) {
        channel=shared;
        shared.messageBuilder(Query.class,27,NetworkDirection.PLAY_TO_SERVER).encoder(Query::write).decoder(Query::read)
                .consumerMainThread((p,c)-> {var player=c.get().getSender();if(player!=null)PortalViewService.query(player,p);}).add();
        shared.messageBuilder(Start.class,28,NetworkDirection.PLAY_TO_CLIENT).encoder(Start::write).decoder(Start::read)
                .consumerMainThread((p,c)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->PortalClient.start(p))).add();
        shared.messageBuilder(Chunk.class,29,NetworkDirection.PLAY_TO_CLIENT).encoder(Chunk::write).decoder(Chunk::read)
                .consumerMainThread((p,c)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->PortalClient.chunk(p))).add();
        shared.messageBuilder(Actors.class,30,NetworkDirection.PLAY_TO_CLIENT).encoder(Actors::write).decoder(Actors::read)
                .consumerMainThread((p,c)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->PortalClient.actors(p))).add();
        shared.messageBuilder(End.class,31,NetworkDirection.PLAY_TO_CLIENT).encoder((p,b)->b.writeUUID(p.session)).decoder(b->new End(b.readUUID()))
                .consumerMainThread((p,c)->DistExecutor.unsafeRunWhenOn(Dist.CLIENT,()->()->PortalClient.end(p.session))).add();
    }
    public static void query(Query query) {channel.sendToServer(query);}
    public static void send(ServerPlayer p,Object packet) {channel.send(PacketDistributor.PLAYER.with(()->p),packet);}
    public record Query(UUID session,boolean ring,int endpoint,BlockPos door,boolean close) {
        static void write(Query p,FriendlyByteBuf b) {b.writeUUID(p.session);b.writeBoolean(p.ring);b.writeVarInt(p.endpoint);b.writeBlockPos(p.door);b.writeBoolean(p.close);}
        static Query read(FriendlyByteBuf b) {return new Query(b.readUUID(),b.readBoolean(),b.readVarInt(),b.readBlockPos(),b.readBoolean());}
    }
    public record Start(UUID session,PortalConnection connection,ResourceLocation dimensionType,long dayTime) {
        static void write(Start p,FriendlyByteBuf b) {b.writeUUID(p.session);p.connection.write(b);b.writeResourceLocation(p.dimensionType);b.writeLong(p.dayTime);}
        static Start read(FriendlyByteBuf b) {return new Start(b.readUUID(),PortalConnection.read(b),b.readResourceLocation(),b.readLong());}
    }
    public record Chunk(UUID session,byte[] compressed) {
        static void write(Chunk p,FriendlyByteBuf b) {b.writeUUID(p.session);b.writeByteArray(p.compressed);}
        static Chunk read(FriendlyByteBuf b) {return new Chunk(b.readUUID(),b.readByteArray(MAX_COMPRESSED));}
        public ClientboundLevelChunkWithLightPacket unpack() {
            var b=new FriendlyByteBuf(Unpooled.wrappedBuffer(inflate(compressed)));
            try {return new ClientboundLevelChunkWithLightPacket(b);} finally {b.release();}
        }
    }
    public record Actors(UUID session,long dayTime,byte[] data) {
        static void write(Actors p,FriendlyByteBuf b) {b.writeUUID(p.session);b.writeLong(p.dayTime);b.writeByteArray(p.data);}
        static Actors read(FriendlyByteBuf b) {return new Actors(b.readUUID(),b.readLong(),b.readByteArray(MAX_COMPRESSED));}
    }
    public record End(UUID session) {}
    public static byte[] compress(byte[] raw) {
        try {
            var out=new ByteArrayOutputStream();
            try(var zip=new DeflaterOutputStream(out)){zip.write(raw);}
            return out.toByteArray();
        } catch(IOException e) {throw new UncheckedIOException(e);}
    }
    public static byte[] inflate(byte[] compressed) {
        try(var zip=new InflaterInputStream(new ByteArrayInputStream(compressed))) {
            byte[] result=zip.readNBytes(MAX_RAW+1);
            if(result.length>MAX_RAW)throw new IOException("Portal scene exceeds decompression budget");
            return result;
        } catch(IOException e) {throw new UncheckedIOException(e);}
    }
    private PortalNetwork() {}
}
