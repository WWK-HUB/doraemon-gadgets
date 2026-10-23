package dev.xiaoye.doraemon.client.portal;

import com.mojang.blaze3d.pipeline.*;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.portal.*;
import net.minecraft.client.*;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.lwjgl.opengl.GL11;
import java.util.*;

/** One non-recursive, live offscreen view, composited through depth-tested aperture geometry. */
@Mod.EventBusSubscriber(modid=DoraemonGadgets.MOD_ID,value=Dist.CLIENT)
public final class PortalRenderer {
    static RenderTarget target;
    private static ShaderInstance aperture;
    private static boolean rendering;
    static long renderedFrames;
    static long lastRenderNanos;
    private static MultiBufferSource.BufferSource ENTITY_BUFFERS=MultiBufferSource.immediate(new BufferBuilder(262144));
    private static final class ViewCamera extends Camera {
        void moveTo(Vec3 eye,Matrix4f view) {
            setPosition(eye);rotation().set(new Matrix4f(view).invert().getUnnormalizedRotation(new Quaternionf()));
        }
    }
    @Mod.EventBusSubscriber(modid=DoraemonGadgets.MOD_ID,value=Dist.CLIENT,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Shaders {
        @SubscribeEvent public static void register(RegisterShadersEvent event) throws java.io.IOException {
            PortalClient.reload();close();
            event.registerShader(new ShaderInstance(event.getResourceProvider(),ResourceLocation.parse("doraemon_gadgets:portal_aperture"),
                    DefaultVertexFormat.POSITION),shader->aperture=shader);
        }
    }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        // Forge 47's AFTER_LEVEL event carries the projection stack, not the world's view stack.
        if(event.getStage()!=RenderLevelStageEvent.Stage.AFTER_WEATHER||rendering||aperture==null)return;
        var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null)return;
        var eye=event.getCamera().getPosition();
        var visible=PortalClient.candidates.stream().filter(c->c.surface().distance(eye)>.015&&event.getFrustum().isVisible(c.surface().bounds()))
                .sorted(Comparator.comparingDouble(c->c.surface().center().distanceToSqr(eye)/(c.surface().width()*c.surface().height()))).toList();
        if(visible.isEmpty()) {if(PortalClient.selected!=null)PortalClient.reset(true);return;}
        PortalClient.select(visible.get(0));
        var scene=PortalClient.scene;
        if(scene==null) {loading(visible,event);return;}
        if(System.nanoTime()-scene.lastPacket>3_000_000_000L) {PortalClient.reset(true);return;}
        var link=scene.start.connection();
        // Switching sides changes the transform, so wait for a newly authorized stream.
        if(link.source().facing()!=visible.get(0).surface().facing()) {PortalClient.reset(true);return;}
        rendering=true;
        long started=System.nanoTime();
        var savedProjection=new Matrix4f(RenderSystem.getProjectionMatrix());
        var sorting=RenderSystem.getVertexSorting();
        float fogStart=RenderSystem.getShaderFogStart(),fogEnd=RenderSystem.getShaderFogEnd();
        float[] fog=RenderSystem.getShaderFogColor().clone(),color=RenderSystem.getShaderColor().clone();
        var oldShader=RenderSystem.getShader();var oldFogShape=RenderSystem.getShaderFogShape();
        int oldTexture=RenderSystem.getShaderTexture(0);
        var mv=RenderSystem.getModelViewStack();mv.pushPose();
        boolean cull=GL11.glIsEnabled(GL11.GL_CULL_FACE),blend=GL11.glIsEnabled(GL11.GL_BLEND),depth=GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        boolean depthMask=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        try {
            scene.rebuild();if(scene.meshes.isEmpty())return;
            int width=Math.min(960,mc.getMainRenderTarget().width);
            int height=Math.max(1,(int)Math.round(width*(double)mc.getMainRenderTarget().height/mc.getMainRenderTarget().width));
            if(target==null||target.width!=width||target.height!=height) {
                close();target=new TextureTarget(width,height,true,Minecraft.ON_OSX);
            }
            Vec3 remoteEye=link.point(eye);
            var view=new Matrix4f(event.getPoseStack().last().pose()).mul(link.rotation().invert());
            var projection=PortalProjection.clipped(event.getProjectionMatrix(),view,remoteEye,link.target().center(),link.target().normal());
            drawScene(scene,view,projection,remoteEye,event.getPartialTick());
            mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.setProjectionMatrix(savedProjection,sorting);
            mv.setIdentity();RenderSystem.applyModelViewMatrix();
            RenderSystem.setShader(()->aperture);
            RenderSystem.setShaderTexture(0,target.getColorTextureId());
            aperture.safeGetUniform("Ready").set(1F);
            aperture.safeGetUniform("ScreenSize").set((float)mc.getMainRenderTarget().width,(float)mc.getMainRenderTarget().height);
            RenderSystem.setShaderColor(1,1,1,1);RenderSystem.enableDepthTest();RenderSystem.depthMask(true);
            RenderSystem.disableBlend();RenderSystem.disableCull();
            var pose=event.getPoseStack();pose.pushPose();pose.translate(-eye.x,-eye.y,-eye.z);
            try {drawAperture(link.source(),pose.last().pose());}finally {pose.popPose();}
            renderedFrames++;
            if(visible.size()>1)loading(visible.subList(1,visible.size()),event);
        } catch(IllegalArgumentException exception) {
            // At grazing angles the exit plane can leave the frustum for a frame; retain traditional travel.
            if(!"Exit plane outside the view frustum".equals(exception.getMessage()))PortalClient.fail(exception);
        } catch(RuntimeException exception) {PortalClient.fail(exception);}
        finally {
            mc.getMainRenderTarget().bindWrite(true);
            RenderSystem.setProjectionMatrix(savedProjection,sorting);mv.popPose();RenderSystem.applyModelViewMatrix();
            RenderSystem.setShaderFogStart(fogStart);RenderSystem.setShaderFogEnd(fogEnd);RenderSystem.setShaderFogShape(oldFogShape);
            RenderSystem.setShaderFogColor(fog[0],fog[1],fog[2],fog[3]);RenderSystem.setShaderColor(color[0],color[1],color[2],color[3]);
            RenderSystem.setShader(()->oldShader);mc.gameRenderer.lightTexture().turnOnLightLayer();
            RenderSystem.setShaderTexture(0,oldTexture);
            if(cull)RenderSystem.enableCull();else RenderSystem.disableCull();
            if(blend)RenderSystem.enableBlend();else RenderSystem.disableBlend();
            if(depth)RenderSystem.enableDepthTest();else RenderSystem.disableDepthTest();RenderSystem.depthMask(depthMask);
            mc.getEntityRenderDispatcher().prepare(mc.level,event.getCamera(),mc.crosshairPickEntity);
            mc.getEntityRenderDispatcher().setRenderShadow(true);
            mc.getBlockEntityRenderDispatcher().prepare(mc.level,event.getCamera(),mc.hitResult);
            rendering=false;
            lastRenderNanos=System.nanoTime()-started;
        }
    }
    private static void loading(List<PortalClient.Candidate> visible,RenderLevelStageEvent event) {
        var mc=Minecraft.getInstance();var eye=event.getCamera().getPosition();
        var old=RenderSystem.getShader();boolean cull=GL11.glIsEnabled(GL11.GL_CULL_FACE),blend=GL11.glIsEnabled(GL11.GL_BLEND);
        boolean mask=GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        var mv=RenderSystem.getModelViewStack();mv.pushPose();mv.setIdentity();RenderSystem.applyModelViewMatrix();
        try {
            RenderSystem.setShader(()->aperture);RenderSystem.disableCull();RenderSystem.disableBlend();RenderSystem.depthMask(true);
            aperture.safeGetUniform("Ready").set(0F);aperture.safeGetUniform("Time").set((System.nanoTime()%100_000_000_000L)/1_000_000_000F);
            aperture.safeGetUniform("ScreenSize").set((float)mc.getMainRenderTarget().width,(float)mc.getMainRenderTarget().height);
            var pose=new PoseStack();pose.mulPoseMatrix(event.getPoseStack().last().pose());pose.translate(-eye.x,-eye.y,-eye.z);
            for(var candidate:visible)drawAperture(candidate.surface(),pose.last().pose());
        }finally {
            RenderSystem.setShader(()->old);RenderSystem.depthMask(mask);
            mv.popPose();RenderSystem.applyModelViewMatrix();
            if(cull)RenderSystem.enableCull();if(blend)RenderSystem.enableBlend();
        }
    }
    private static void drawScene(PortalScene scene,Matrix4f rotation,Matrix4f projection,Vec3 eye,float partial) {
        var mc=Minecraft.getInstance();var color=scene.level.getSkyColor(eye,partial);
        if(!scene.level.dimensionType().hasSkyLight()) {
            int rgb=scene.level.getBiome(net.minecraft.core.BlockPos.containing(scene.start.connection().target().center())).value().getFogColor();
            color=Vec3.fromRGB24(rgb).scale(.4);
        }
        // Weather rendering leaves depth writes disabled; glClear(GL_DEPTH_BUFFER_BIT) respects that mask.
        RenderSystem.depthMask(true);
        target.setClearColor((float)color.x,(float)color.y,(float)color.z,1);target.clear(Minecraft.ON_OSX);target.bindWrite(true);
        RenderSystem.setShaderFogColor((float)color.x,(float)color.y,(float)color.z);
        RenderSystem.setShaderFogStart(18);RenderSystem.setShaderFogEnd(30);RenderSystem.setShaderColor(1,1,1,1);
        // Chunk-local meshes contain a translation in ModelViewMat. Cylindrical vanilla fog separates axes
        // before that translation and would fog even nearby ground; spherical distance remains correct.
        RenderSystem.setShaderFogShape(com.mojang.blaze3d.shaders.FogShape.SPHERE);
        RenderSystem.setProjectionMatrix(projection,VertexSorting.DISTANCE_TO_ORIGIN);
        RenderSystem.getModelViewStack().setIdentity();RenderSystem.applyModelViewMatrix();
        RenderSystem.enableDepthTest();RenderSystem.depthMask(true);
        var frustum=new Frustum(rotation,projection);frustum.prepare(eye.x,eye.y,eye.z);
        var meshes=scene.meshes.values().stream().sorted(Comparator.comparingDouble((PortalMesh mesh)->
                -Vec3.atCenterOf(mesh.chunk.getMiddleBlockPosition(scene.baseY+32)).distanceToSqr(eye))).toList();
        for(var layer:RenderType.chunkBufferLayers())for(var mesh:meshes) {
            if(!frustum.isVisible(new net.minecraft.world.phys.AABB(mesh.chunk.getMinBlockX(),scene.baseY,mesh.chunk.getMinBlockZ(),
                    mesh.chunk.getMaxBlockX()+1,scene.baseY+64,mesh.chunk.getMaxBlockZ()+1)))continue;
            var view=new Matrix4f(rotation).translate((float)(mesh.chunk.getMinBlockX()-eye.x),(float)(mesh.baseY-eye.y),(float)(mesh.chunk.getMinBlockZ()-eye.z));
            mesh.draw(layer,view,projection);
        }
        var camera=new ViewCamera();camera.setup(scene.level,mc.player,false,false,partial);camera.moveTo(eye,rotation);
        var dispatcher=mc.getEntityRenderDispatcher();dispatcher.prepare(scene.level,camera,null);dispatcher.setRenderShadow(false);
        var pose=new PoseStack();pose.mulPoseMatrix(rotation);
        for(var entity:scene.actors.values()) {
            if(!frustum.isVisible(entity.getBoundingBox()))continue;
            Vec3 p=entity.getPosition(partial).subtract(eye);
            dispatcher.render(entity,p.x,p.y,p.z,entity.getYRot(),partial,pose,ENTITY_BUFFERS,
                    LevelRenderer.getLightColor(scene.level,entity.blockPosition()));
        }
        ENTITY_BUFFERS.endBatch();
        // Standard block-entity update tags only; containers' private inventories are never requested.
        var beDispatcher=mc.getBlockEntityRenderDispatcher();beDispatcher.prepare(scene.level,camera,null);
        int count=0;
        for(var mesh:meshes) {
            var chunk=scene.level.getChunkSource().getChunk(mesh.chunk.x,mesh.chunk.z,net.minecraft.world.level.chunk.ChunkStatus.FULL,false);
            if(chunk==null)continue;
            for(var be:chunk.getBlockEntities().values()) {
                if(++count>64)break;
                if(be.getBlockPos().distToCenterSqr(eye)>30*30||!frustum.isVisible(new net.minecraft.world.phys.AABB(be.getBlockPos())))continue;
                pose.pushPose();pose.translate(be.getBlockPos().getX()-eye.x,be.getBlockPos().getY()-eye.y,be.getBlockPos().getZ()-eye.z);
                beDispatcher.render(be,partial,pose,ENTITY_BUFFERS);pose.popPose();
            }
        }
        ENTITY_BUFFERS.endBatch();
    }
    static void bindRemoteTarget() {
        target.bindWrite(true);
        if(PortalClient.scene!=null)RenderSystem.setShaderTexture(2,PortalClient.scene.lightmap.getId());
        var shader=RenderSystem.getShader();if(shader!=null)shader.safeGetUniform("ChunkOffset").set(0F,0F,0F);
    }
    private static void drawAperture(PortalSurface surface,Matrix4f pose) {
        var builder=Tesselator.getInstance().getBuilder();builder.begin(VertexFormat.Mode.TRIANGLES,DefaultVertexFormat.POSITION);
        int segments=surface.round()?48:4;
        var offset=surface.normal().scale(.008);
        for(int i=0;i<segments;i++) {
            Vec3 a,b;
            if(surface.round()) {
                a=surface.point(Math.cos(i*Math.PI*2/segments)*surface.width()/2,Math.sin(i*Math.PI*2/segments)*surface.height()/2);
                b=surface.point(Math.cos((i+1)*Math.PI*2/segments)*surface.width()/2,Math.sin((i+1)*Math.PI*2/segments)*surface.height()/2);
            } else {
                double[] x={-1,1,1,-1},y={-1,-1,1,1};
                a=surface.point(x[i]*surface.width()/2,y[i]*surface.height()/2);
                b=surface.point(x[(i+1)%4]*surface.width()/2,y[(i+1)%4]*surface.height()/2);
            }
            vertex(builder,pose,surface.center().add(offset));vertex(builder,pose,a.add(offset));vertex(builder,pose,b.add(offset));
        }
        BufferUploader.drawWithShader(builder.end());
    }
    private static void vertex(BufferBuilder builder,Matrix4f pose,Vec3 v) {builder.vertex(pose,(float)v.x,(float)v.y,(float)v.z).endVertex();}
    public static void close() {if(target!=null){target.destroyBuffers();target=null;}}
    static void discardEntityBuffers() {
        // A failing entity renderer can leave an unfinished batch. Do not reuse it after fallback/reload.
        ENTITY_BUFFERS=MultiBufferSource.immediate(new BufferBuilder(262144));
    }
    private PortalRenderer() {}
}
