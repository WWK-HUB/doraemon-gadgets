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
    public static boolean handTransform(PoseStack pose, net.minecraft.world.entity.HumanoidArm arm, ItemStack stack, float partialTick, float equip) {
        float age = MantleClient.age(stack, partialTick);
        float phase = age < 0 || age >= 8 ? 0 : age / 8;
        float open = (float)Math.sin(Math.PI * phase);
        int side = arm == net.minecraft.world.entity.HumanoidArm.RIGHT ? 1 : -1;
        pose.translate(side * (.48 - .18 * open), -.34 + .20 * open - .35 * equip, -.78);
        pose.mulPose(Axis.YP.rotationDegrees(side * (-12 + 25 * open)));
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
        float age = MantleClient.age(stack, mc.getFrameTime());
        float phase = age < 0 || age >= 8 ? 0 : age / 8;
        float open = age < 0 || age >= 8 ? 0 : (float)Math.sin(Math.PI * phase);
        pose.pushPose();
        pose.translate(.5, .82, .5);
        boolean left = context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        pose.mulPose(Axis.YP.rotationDegrees((left ? -1 : 1) * (-25 + 100 * phase) * open));
        pose.mulPose(Axis.ZP.rotationDegrees(12 + 16 * open));
        float width = .32F + .76F * open, height = .78F;
        for (int side = 0; side < 2; side++) {
            for (int x = 0; x < 8; x++) for (int y = 0; y < 6; y++) {
                // A narrow turned-over edge keeps the blue lining visible from the red side too.
                var consumer = buffers.getBuffer(RenderType.entityCutout(side == 0 && (x < 7 || y == 0) ? RED : BLUE));
                float u = x / 8F, v = y / 6F, u1 = (x + 1) / 8F, v1 = (y + 1) / 6F;
                if (side == 0) {
                    vertex(consumer,pose,u,v,width,height,age,open,0,light,overlay);
                    vertex(consumer,pose,u,v1,width,height,age,open,0,light,overlay);
                    vertex(consumer,pose,u1,v1,width,height,age,open,0,light,overlay);
                    vertex(consumer,pose,u1,v,width,height,age,open,0,light,overlay);
                } else {
                    vertex(consumer,pose,u1,v,width,height,age,open,.004F,light,overlay);
                    vertex(consumer,pose,u1,v1,width,height,age,open,.004F,light,overlay);
                    vertex(consumer,pose,u,v1,width,height,age,open,.004F,light,overlay);
                    vertex(consumer,pose,u,v,width,height,age,open,.004F,light,overlay);
                }
            }
        }
        pose.popPose();
    }
    private static void vertex(VertexConsumer out, PoseStack pose, float u, float v, float width, float height,
                               float age, float open, float side, int light, int overlay) {
        float ripple = (float)Math.sin(u * Math.PI * 4 + v * 1.5 - Math.max(0, age) * .85) * (.045F + .055F * open) * v;
        Matrix4f matrix = pose.last().pose();
        out.vertex(matrix, (u - .5F) * width, -v * height + .08F * u * open, ripple + side)
                .color(255,255,255,255).uv(u, v).overlayCoords(overlay).uv2(light)
                .normal(pose.last().normal(),0,0,side == 0 ? -1 : 1).endVertex();
    }
}
