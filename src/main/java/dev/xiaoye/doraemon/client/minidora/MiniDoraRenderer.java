package dev.xiaoye.doraemon.client.minidora;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xiaoye.doraemon.minidora.MiniDoraEntity;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.*;
import net.minecraft.resources.ResourceLocation;

public final class MiniDoraRenderer extends MobRenderer<MiniDoraEntity,MiniDoraModel> {
    public MiniDoraRenderer(EntityRendererProvider.Context context){super(context,new MiniDoraModel(context.bakeLayer(MiniDoraModel.LAYER)),.25F);}
    @Override public ResourceLocation getTextureLocation(MiniDoraEntity entity){return MiniDoraModel.TEXTURE;}
    @Override public void render(MiniDoraEntity entity,float yaw,float partial,PoseStack pose,MultiBufferSource buffers,int light){
        // Reuse native walk/head animation state and keep each material separately colored.
        pose.pushPose();pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180-net.minecraft.util.Mth.rotLerp(partial,entity.yBodyRotO,entity.yBodyRot)));
        float grow=Math.min(1,(entity.tickCount+partial)/8F);pose.scale(-.65F*grow,-.65F*grow,.65F*grow);pose.translate(0,-1.5,0);
        float walk=entity.walkAnimation.position(partial),amount=entity.walkAnimation.speed(partial);
        model.setupAnim(entity,walk,amount,entity.tickCount+partial,net.minecraft.util.Mth.rotLerp(partial,entity.yHeadRotO,entity.yHeadRot)-entity.yBodyRot,entity.getXRot());
        model.render(pose,buffers,light,net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY);pose.popPose();
        // Name tags are deliberately lightweight; UUID and owner are shown in the control screen.
        if(entity.hasCustomName())renderNameTag(entity,entity.getDisplayName(),pose,buffers,light);
    }
}
