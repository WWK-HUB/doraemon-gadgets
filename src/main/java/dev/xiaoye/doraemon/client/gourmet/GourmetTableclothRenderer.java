package dev.xiaoye.doraemon.client.gourmet;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.xiaoye.doraemon.gourmet.GourmetTableclothEntity;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;

/** A thin, softly edged cloth, not a table block. Real registered item models sit at four plate positions. */
public final class GourmetTableclothRenderer extends EntityRenderer<GourmetTableclothEntity> {
    private static final ResourceLocation CLOTH=ResourceLocation.parse("doraemon_gadgets:textures/entity/gourmet_tablecloth.png");
    private final net.minecraft.client.renderer.entity.ItemRenderer items;
    public GourmetTableclothRenderer(EntityRendererProvider.Context context){super(context);items=context.getItemRenderer();shadowRadius=0;}
    @Override public ResourceLocation getTextureLocation(GourmetTableclothEntity table){return CLOTH;}
    @Override public void render(GourmetTableclothEntity table,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        pose.pushPose();pose.mulPose(Axis.YP.rotationDegrees(-table.getYRot()));
        float age=table.level().getGameTime()-table.placedAt()+partial;
        float spread=1-(float)Math.pow(1-Math.min(1,Math.max(0,age)/10F),3);
        pose.scale(Math.max(.08F,spread),1,Math.max(.08F,spread));
        VertexConsumer v=buffers.getBuffer(RenderType.entityCutoutNoCull(CLOTH));
        for(int z=0;z<8;z++)for(int x=0;x<8;x++){
            float x0=-1+x/4F,x1=x0+.25F,z0=-1+z/4F,z1=z0+.25F;
            vertex(v,pose,x0,z0,x/8F,z/8F,light);vertex(v,pose,x0,z1,x/8F,(z+1)/8F,light);
            vertex(v,pose,x1,z1,(x+1)/8F,(z+1)/8F,light);vertex(v,pose,x1,z0,(x+1)/8F,z/8F,light);
        }
        for(int slot=0;slot<4;slot++){
            var serving=table.serving(slot);if(serving.isEmpty())continue;
            pose.pushPose();pose.translate((slot%2==0?-.5:.5),.12,(slot/2==0?-.5:.5));
            pose.mulPose(Axis.XP.rotationDegrees(-90));pose.scale(.62F,.62F,.62F);
            items.renderStatic(serving,ItemDisplayContext.FIXED,light,OverlayTexture.NO_OVERLAY,pose,buffers,table.level(),table.getId()*4+slot);
            pose.popPose();
        }
        pose.popPose();super.render(table,yaw,partial,pose,buffers,light);
    }
    private static void vertex(VertexConsumer v,PoseStack pose,float x,float z,float u,float w,int light){
        float edge=Math.max(Math.abs(x),Math.abs(z));float y=.018F+Math.max(0,edge-.7F)*.013F;
        v.vertex(pose.last().pose(),x,y,z).color(255,255,255,255).uv(u,w).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(light)
                .normal(pose.last().normal(),0,1,0).endVertex();
    }
}
