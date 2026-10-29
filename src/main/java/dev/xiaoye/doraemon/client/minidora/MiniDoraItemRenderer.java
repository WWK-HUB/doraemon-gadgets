package dev.xiaoye.doraemon.client.minidora;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.xiaoye.doraemon.minidora.MiniDoraItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.*;
import net.minecraft.world.item.*;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;

public final class MiniDoraItemRenderer extends BlockEntityWithoutLevelRenderer {
    private MiniDoraModel model;
    public MiniDoraItemRenderer(){super(Minecraft.getInstance().getBlockEntityRenderDispatcher(),Minecraft.getInstance().getEntityModels());}
    public static IClientItemExtensions extensions(){return new IClientItemExtensions(){private final MiniDoraItemRenderer renderer=new MiniDoraItemRenderer();@Override public BlockEntityWithoutLevelRenderer getCustomRenderer(){return renderer;}};}
    @Override public void renderByItem(ItemStack stack,ItemDisplayContext context,PoseStack pose,MultiBufferSource buffers,int light,int overlay){
        if(model==null)model=new MiniDoraModel(MiniDoraModel.layer().bakeRoot());
        pose.pushPose();
        // Centre the sculpture and turn its -Z face towards the item camera.
        pose.translate(.5,.5,.5);
        pose.scale(1,-1,-1);
        if(context==ItemDisplayContext.GUI)pose.mulPose(Axis.YP.rotationDegrees(-12));
        pose.translate(0,-13.0/16.0,0);
        model.pose(MiniDoraItem.color(stack),MiniDoraItem.state(stack).getBoolean("Shutdown"),false,0,0,0,0,0,"",100);
        model.render(pose,buffers,light,overlay);pose.popPose();
    }
}
