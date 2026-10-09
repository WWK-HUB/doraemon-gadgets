package dev.xiaoye.doraemon.client.ring;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.xiaoye.doraemon.throughring.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.resources.ResourceLocation;

public final class RingRenderer extends EntityRenderer<RingEndpoint> {
    public static final ResourceLocation MODEL=ResourceLocation.fromNamespaceAndPath("doraemon_gadgets","block/through_ring_whole");
    public RingRenderer(EntityRendererProvider.Context context) {super(context);shadowRadius=0;}
    @Override public void render(RingEndpoint ring,float yaw,float partialTick,PoseStack pose,MultiBufferSource buffers,int light) {
        pose.pushPose();var normal=ring.end().normal();
        var n=ring.end().n();pose.translate(n.x*TunnelTuning.SURFACE_OFFSET,n.y*TunnelTuning.SURFACE_OFFSET,n.z*TunnelTuning.SURFACE_OFFSET);
        switch(normal) {
            case NORTH -> pose.mulPose(Axis.YP.rotationDegrees(180));
            case EAST -> pose.mulPose(Axis.YP.rotationDegrees(90));
            case WEST -> pose.mulPose(Axis.YP.rotationDegrees(-90));
            case UP -> pose.mulPose(Axis.XP.rotationDegrees(-90));
            case DOWN -> pose.mulPose(Axis.XP.rotationDegrees(90));
            default -> {}
        }
        pose.translate(-.5,-.5,-.5);
        var mc=Minecraft.getInstance();
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(),buffers.getBuffer(RenderType.cutout()),null,
                mc.getModelManager().getModel(MODEL),1,1,1,light,OverlayTexture.NO_OVERLAY);
        pose.popPose();super.render(ring,yaw,partialTick,pose,buffers,light);
    }
    @Override public ResourceLocation getTextureLocation(RingEndpoint ring) {return TextureAtlas.LOCATION_BLOCKS;}
}
