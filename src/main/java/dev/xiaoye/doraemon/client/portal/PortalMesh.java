package dev.xiaoye.doraemon.client.portal;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;
import java.util.*;

/** Bounded meshes of actual synchronized blocks; no terrain generation or gameplay simulation on the client. */
final class PortalMesh implements AutoCloseable {
    final ChunkPos chunk;
    final int baseY;
    long vertexBytes;
    private final Map<RenderType,VertexBuffer> buffers=new LinkedHashMap<>();
    PortalMesh(ClientLevel level, ChunkPos chunk, int baseY) {
        this.chunk=chunk;this.baseY=baseY;
        var dispatcher=Minecraft.getInstance().getBlockRenderer();
        var random=RandomSource.create(0);
        var builders=new LinkedHashMap<RenderType,BufferBuilder>();
        var pose=new PoseStack();
        ModelBlockRenderer.enableCaching();
        try {
            var pos=new BlockPos.MutableBlockPos();
            for(int y=Math.max(level.getMinBuildHeight(),baseY);y<Math.min(level.getMaxBuildHeight(),baseY+64);y++)
                for(int z=0;z<16;z++) for(int x=0;x<16;x++) {
                    pos.set(chunk.getMinBlockX()+x,y,chunk.getMinBlockZ()+z);
                    var state=level.getBlockState(pos);
                    if(state.isAir())continue;
                    pose.pushPose();pose.translate(x,y-baseY,z);
                    if(state.getRenderShape()==RenderShape.MODEL) {
                        var model=dispatcher.getBlockModel(state);
                        random.setSeed(state.getSeed(pos));
                        for(var layer:model.getRenderTypes(state,random,ModelData.EMPTY)) {
                            var builder=builders.computeIfAbsent(layer,PortalMesh::builder);
                            dispatcher.renderBatched(state,pos,level,pose,builder,true,random,ModelData.EMPTY,layer);
                        }
                    }
                    // Liquid vertices use section-local coordinates, unlike baked block models.
                    if(!state.getFluidState().isEmpty()) {
                        var layer=ItemBlockRenderTypes.getRenderLayer(state.getFluidState());
                        dispatcher.renderLiquid(pos,level,new TranslatingVertexConsumer(builders.computeIfAbsent(layer,PortalMesh::builder),
                                0,(y&~15)-baseY,0),state,state.getFluidState());
                    }
                    pose.popPose();
                }
            for(var entry:builders.entrySet()) {
                var rendered=entry.getValue().endOrDiscardIfEmpty();
                if(rendered==null)continue;
                vertexBytes+=rendered.vertexBuffer().remaining();
                var buffer=new VertexBuffer(VertexBuffer.Usage.STATIC);
                buffers.put(entry.getKey(),buffer);
                buffer.bind();buffer.upload(rendered);
            }
        } catch(RuntimeException|Error failure) {close();throw failure;
        } finally { VertexBuffer.unbind();ModelBlockRenderer.clearCache(); }
    }
    private static BufferBuilder builder(RenderType layer) {
        var builder=new BufferBuilder(65536);builder.begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.BLOCK);return builder;
    }
    void draw(RenderType layer,Matrix4f view,Matrix4f projection) {
        var buffer=buffers.get(layer);if(buffer==null)return;
        layer.setupRenderState();
        try {
        // Fancy transparency normally redirects to the main world's targets. Keep the remote FBO bound.
        PortalRenderer.bindRemoteTarget();
        RenderSystem.enableDepthTest();RenderSystem.depthMask(true);
        buffer.bind();buffer.drawWithShader(view,projection,RenderSystem.getShader());
        } finally {VertexBuffer.unbind();layer.clearRenderState();}
    }
    @Override public void close() {buffers.values().forEach(VertexBuffer::close);buffers.clear();}
}
