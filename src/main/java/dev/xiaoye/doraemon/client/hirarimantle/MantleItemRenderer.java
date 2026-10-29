package dev.xiaoye.doraemon.client.hirarimantle;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/** Small hinged cloth strips with a red face and blue reverse, in both first and third person. */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class MantleItemRenderer extends BlockEntityWithoutLevelRenderer {
    private static final ResourceLocation ICON = ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "item/hirari_mantle_icon");
    private static final ResourceLocation RED = ResourceLocation.withDefaultNamespace("textures/block/red_wool.png");
    private static final ResourceLocation BLUE = ResourceLocation.withDefaultNamespace("textures/block/blue_wool.png");
    private static MantleItemRenderer instance;
    private MantleItemRenderer() { super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels()); }
    public static MantleItemRenderer instance() { if (instance == null) instance = new MantleItemRenderer(); return instance; }
    public static boolean handTransform(PoseStack pose, net.minecraft.client.player.LocalPlayer player, net.minecraft.world.entity.HumanoidArm arm, ItemStack stack, float partialTick, float equip) {
        float age = MantleClient.age(player,arm==player.getMainArm()?net.minecraft.world.InteractionHand.MAIN_HAND:net.minecraft.world.InteractionHand.OFF_HAND,partialTick);
        float phase = age < 0 || age >= 8 ? 0 : age / 8;
        float open = (float)Math.sin(Math.PI * phase);
        int side = arm == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
        pose.translate(side*(.52-.32*open),-.32+.18*open-.35*equip,-.94);
        pose.mulPose(Axis.YP.rotationDegrees(side*(-14+62*open)));
        return true;
    }
    @SubscribeEvent public static void models(ModelEvent.RegisterAdditional event) { event.register(ICON); }
    @Override public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var mc = Minecraft.getInstance();
        if (context == ItemDisplayContext.GUI || context == ItemDisplayContext.GROUND || context == ItemDisplayContext.FIXED
                || context == ItemDisplayContext.NONE) {
            var model = mc.getModelManager().getModel(ICON);
            pose.pushPose(); pose.translate(.5, .5, .5);
            mc.getItemRenderer().render(stack, context, false, pose, buffers, light, overlay, model);
            pose.popPose(); return;
        }
        float age = MantleClient.age(stack,context,mc.getFrameTime());
        float phase = age < 0 || age >= 8 ? 0 : age / 8;
        float open = age < 0 || age >= 8 ? 0 : (float)Math.sin(Math.PI * phase);
        pose.pushPose();
        boolean third=context==ItemDisplayContext.THIRD_PERSON_LEFT_HAND||context==ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
        boolean left=context==ItemDisplayContext.FIRST_PERSON_LEFT_HAND||context==ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        pose.translate(.5,third?.5:.84,.5);
        if(third){
            if(age>=0&&age<8){
                float sweep=phase*phase*(3-2*phase),side=left?-1:1;
                var armInverse=new org.joml.Quaternionf().rotationZYX(side*(-.15F-.45F*open),side*(.8F-1.6F*sweep),-.65F-.65F*open).invert();
                // Conjugate through vanilla's hand/model half-turn: the grip follows the hand, the fabric hangs down.
                pose.mulPose(new org.joml.Quaternionf().rotationZ(-(float)Math.PI).mul(armInverse).rotateZ((float)Math.PI));
            }
            pose.mulPose(Axis.YP.rotationDegrees(180));
        }
        float anchor=third?0:.5F,direction=third?(left?1:-1):1;
        pose.mulPose(Axis.YP.rotationDegrees((left ? -1 : 1) * (-48 + 110 * phase) * open));
        pose.mulPose(Axis.ZP.rotationDegrees((left?-1:1)*(-7 + 27 * open)));
        float width=.46F+.82F*open,height=.82F;
        for (int side = 0; side < 2; side++) {
            for (int x = 0; x < 8; x++) for (int y = 0; y < 6; y++) {
                // A narrow turned-over edge keeps the blue lining visible from the red side too.
                var consumer = buffers.getBuffer(RenderType.entityCutout(side == 0 && (x < 7 || y == 0) ? RED : BLUE));
                float u = x / 8F, v = y / 6F, u1 = (x + 1) / 8F, v1 = (y + 1) / 6F;
                if ((side == 0)==(direction>0)) {
                    vertex(consumer,pose,u,v,width,height,age,open,side==0?0:-.006F,anchor,direction,light,overlay);
                    vertex(consumer,pose,u,v1,width,height,age,open,side==0?0:-.006F,anchor,direction,light,overlay);
                    vertex(consumer,pose,u1,v1,width,height,age,open,side==0?0:-.006F,anchor,direction,light,overlay);
                    vertex(consumer,pose,u1,v,width,height,age,open,side==0?0:-.006F,anchor,direction,light,overlay);
                } else {
                    vertex(consumer,pose,u1,v,width,height,age,open,side==0?0:-.006F,anchor,direction,light,overlay);
                    vertex(consumer,pose,u1,v1,width,height,age,open,side==0?0:-.006F,anchor,direction,light,overlay);
                    vertex(consumer,pose,u,v1,width,height,age,open,side==0?0:-.006F,anchor,direction,light,overlay);
                    vertex(consumer,pose,u,v,width,height,age,open,side==0?0:-.006F,anchor,direction,light,overlay);
                }
            }
        }
        pose.popPose();
    }
    private static void vertex(VertexConsumer out, PoseStack pose, float u, float v, float width, float height,
                               float age, float open, float side,float anchor,float direction, int light, int overlay) {
        float ripple=(float)Math.sin(u*Math.PI*6+v*1.7-Math.max(0,age)*.95)*(.035F+.065F*open)*(.25F+.75F*v);
        Matrix4f matrix = pose.last().pose();
        out.vertex(matrix, (u-anchor)*width*direction, -v * height + .08F * u * open, ripple + side)
                .color(255,255,255,255).uv(u, v).overlayCoords(overlay).uv2(light)
                .normal(pose.last().normal(),0,0,side == 0 ? 1 : -1).endVertex();
    }
}
