package dev.xiaoye.doraemon.client.aircannon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.aircannon.AirCannonTuning;
import dev.xiaoye.doraemon.network.GadgetNetwork;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.*;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.extensions.common.IClientItemExtensions;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.Map;
import java.util.WeakHashMap;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT)
public final class AirCannonClient {
    public static final ResourceLocation BODY = ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "item/air_cannon_body");
    private static final Map<LivingEntity, Long> SHOTS = new WeakHashMap<>();
    private static final HumanoidModel.ArmPose AIM = HumanoidModel.ArmPose.create("DORAEMON_AIR_CANNON", false, (model, entity, arm) -> {
        ModelPart part = arm == HumanoidArm.RIGHT ? model.rightArm : model.leftArm;
        part.xRot = -Mth.HALF_PI + model.head.xRot - recoil(entity, Minecraft.getInstance().getFrameTime()) * .1F;
        part.yRot = model.head.yRot;
        part.zRot = 0;
    });

    public static IClientItemExtensions extensions() {
        return new IClientItemExtensions() {
            private BlockEntityWithoutLevelRenderer renderer;
            @Override public HumanoidModel.ArmPose getArmPose(LivingEntity entity, InteractionHand hand, ItemStack stack) {
                return hand == InteractionHand.MAIN_HAND ? AIM : null;
            }
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new ItemRenderer();
                return renderer;
            }
        };
    }

    public static void receive(GadgetNetwork.AirCannonShot packet) {
        var mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().equals(packet.dimension())) return;
        if (mc.level.getEntity(packet.entityId()) instanceof LivingEntity entity) SHOTS.put(entity, mc.level.getGameTime());
        Vec3 normal = packet.direction().normalize();
        Vec3 u = normal.cross(Math.abs(normal.y) < .9 ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0)).normalize();
        Vec3 v = normal.cross(u);
        for (int i = 0; i < 16; i++) {
            double angle = 2 * Math.PI * i / 16;
            Vec3 radial = u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
            Vec3 point = packet.muzzle().add(radial.scale(.16));
            Vec3 motion = radial.scale(.045).add(normal.scale(.06));
            mc.level.addParticle(ParticleTypes.CLOUD, point.x, point.y, point.z, motion.x, motion.y, motion.z);
        }
    }

    private static float recoil(LivingEntity entity, float partial) {
        if (!entity.getMainHandItem().is(GadgetRegistry.AIR_CANNON.get())) return 0;
        Long shot = SHOTS.get(entity);
        if (shot == null) return 0;
        float age = entity.level().getGameTime() - shot + partial;
        if (age < 0 || age >= AirCannonTuning.RECOIL_TICKS) return 0;
        return age < 1 ? age : 1 - (age - 1) / (AirCannonTuning.RECOIL_TICKS - 1);
    }

    /** Uses the actual current stack, not ItemInHandRenderer's delayed equip-animation copy. */
    @SubscribeEvent public static void firstPerson(RenderHandEvent event) {
        var mc = Minecraft.getInstance();
        var player = mc.player;
        if (player == null || event.getHand() != InteractionHand.MAIN_HAND) return;
        boolean holding = player.getMainHandItem().is(GadgetRegistry.AIR_CANNON.get());
        if (!holding) {
            if (event.getItemStack().is(GadgetRegistry.AIR_CANNON.get())) event.setCanceled(true);
            return;
        }
        event.setCanceled(true);
        if (player.isInvisible() || player.isSpectator()) return;
        if (!(mc.getEntityRenderDispatcher().getRenderer(player) instanceof PlayerRenderer renderer)) return;
        var model = renderer.getModel();
        boolean right = player.getMainArm() == HumanoidArm.RIGHT;
        ModelPart arm = right ? model.rightArm : model.leftArm;
        ModelPart sleeve = right ? model.rightSleeve : model.leftSleeve;
        var oldArm = arm.storePose(); var oldSleeve = sleeve.storePose();
        boolean armVisible = arm.visible, sleeveVisible = sleeve.visible;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        try {
            // Share the entity scale transform so a large wearer gets a matching cannon hand.
            dev.xiaoye.doraemon.client.scale.ClientScale.applyHandScale(pose, dev.xiaoye.doraemon.client.scale.ClientScale.scaleOf(player, event.getPartialTick()),
                    right ? .32 : -.32, -.25, -.12);
            float kick = recoil(player, event.getPartialTick());
            pose.translate(right ? .32 : -.32, -.25, -.12 + kick * .09);
            pose.mulPose(Axis.YP.rotationDegrees(right ? 7 : -7));
            pose.mulPose(Axis.XP.rotationDegrees(-90 - kick * 3));
            arm.setPos(0, 0, 0); arm.setRotation(0, 0, 0); arm.visible = true;
            sleeve.copyFrom(arm);
            sleeve.visible = player.isModelPartShown(right ? PlayerModelPart.RIGHT_SLEEVE : PlayerModelPart.LEFT_SLEEVE);
            var skin = event.getMultiBufferSource().getBuffer(RenderType.entityTranslucent(player.getSkinTextureLocation()));
            arm.render(pose, skin, event.getPackedLight(), OverlayTexture.NO_OVERLAY);
            sleeve.render(pose, skin, event.getPackedLight(), OverlayTexture.NO_OVERLAY);
            pose.translate(right ? -.0625 : .0625, 0, 0);
            renderBody(pose, event.getMultiBufferSource(), event.getPackedLight(), OverlayTexture.NO_OVERLAY);
        } finally {
            arm.loadPose(oldArm); sleeve.loadPose(oldSleeve); arm.visible = armVisible; sleeve.visible = sleeveVisible;
            pose.popPose();
        }
    }

    private static void renderBody(PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose();
        pose.translate(-.5, 0, -.5);
        var mc = Minecraft.getInstance();
        mc.getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()),
                null, mc.getModelManager().getModel(BODY), 1, 1, 1, light, overlay);
        pose.popPose();
    }

    /** Attached to the posed arm itself, so walking/flying never separates the barrel from the hand. */
    public static final class WornLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        public WornLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) { super(parent); }
        @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player,
                float limbSwing, float limbAmount, float partial, float age, float headYaw, float pitch) {
            if (!player.getMainHandItem().is(GadgetRegistry.AIR_CANNON.get()) || player.isInvisible()) return;
            boolean right = player.getMainArm() == HumanoidArm.RIGHT;
            pose.pushPose();
            (right ? getParentModel().rightArm : getParentModel().leftArm).translateAndRotate(pose);
            double center = player.getModelName().equals("slim") ? .03125 : .0625;
            pose.translate(right ? -center : center, -recoil(player, partial) * .05, 0);
            renderBody(pose, buffers, light, OverlayTexture.NO_OVERLAY);
            pose.popPose();
        }
    }

    private static final class ItemRenderer extends BlockEntityWithoutLevelRenderer {
        ItemRenderer() { super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels()); }
        @Override public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
            // Main-hand views have dedicated arm renderers; do not draw a second vanilla held item.
            if (context == ItemDisplayContext.FIRST_PERSON_RIGHT_HAND || context == ItemDisplayContext.FIRST_PERSON_LEFT_HAND
                    || context == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND || context == ItemDisplayContext.THIRD_PERSON_LEFT_HAND) return;
            pose.pushPose();
            pose.translate(.5, -.23, .5);
            renderBody(pose, buffers, light, overlay);
            pose.popPose();
        }
    }
    private AirCannonClient() {}
}
