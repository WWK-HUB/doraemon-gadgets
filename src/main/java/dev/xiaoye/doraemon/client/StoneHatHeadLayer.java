package dev.xiaoye.doraemon.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.equipment.GadgetEquipment;
import dev.xiaoye.doraemon.equipment.HeadAttachments;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.HeadedModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;

/** 石头帽壳体跟随原版头部姿态；直接佩戴与安装在头盔上使用不同的尺寸和高度。 */
public final class StoneHatHeadLayer<T extends LivingEntity, M extends EntityModel<T> & HeadedModel> extends RenderLayer<T, M> {
    public static final ModelLayerLocation WORN_LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "stone_hat_worn"), "main");
    public static final ModelLayerLocation INSTALLED_LAYER = new ModelLayerLocation(
            ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "stone_hat_installed"), "main");
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "textures/entity/stone_hat.png");

    private final ModelPart worn;
    private final ModelPart installed;

    public StoneHatHeadLayer(RenderLayerParent<T, M> parent, ModelPart worn, ModelPart installed) {
        super(parent);
        this.worn = worn;
        this.installed = installed;
    }

    public static LayerDefinition wornLayer() {
        return createLayer(0.15F, 0.0F);
    }

    public static LayerDefinition installedLayer() {
        return createLayer(0.75F, -1.0F);
    }

    private static LayerDefinition createLayer(float horizontalOutset, float lift) {
        // 只向水平扩张，避免帽沿随盔甲的膨胀量下沉到眼睛前面。
        CubeDeformation deform = new CubeDeformation(horizontalOutset, 0.0F, horizontalOutset);
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // 头顶在 y=-8。四级石质圆顶与一像素青色帽沿形成低矮帽形，帽沿止于额头上方。
        root.addOrReplaceChild("head", CubeListBuilder.create()
                .texOffs(0, 0).addBox(-2.5F, -11.0F + lift, -2.5F, 5.0F, 1.0F, 5.0F, deform)
                .texOffs(0, 0).addBox(-3.5F, -10.0F + lift, -3.5F, 7.0F, 1.0F, 7.0F, deform)
                .texOffs(0, 16).addBox(-4.5F, -9.0F + lift, -4.5F, 9.0F, 2.0F, 9.0F, deform)
                .texOffs(0, 32).addBox(-5.0F, -7.5F + lift, -5.0F, 10.0F, 1.0F, 10.0F, deform),
                PartPose.ZERO);
        return LayerDefinition.create(mesh, 64, 48);
    }

    @Override public void render(PoseStack pose, MultiBufferSource buffers, int light, T entity,
            float limbSwing, float limbAmount, float partialTick, float age, float headYaw, float headPitch) {
        var equipped = GadgetEquipment.head(entity, HeadAttachments.Type.STONE_HAT);
        if (equipped == null || !equipped.visible() || entity.isInvisible()) return;
        boolean overHelmet = HeadAttachments.isHeadEquipment(entity.getItemBySlot(EquipmentSlot.HEAD))
                || HeadAttachments.has(equipped.stack(), HeadAttachments.Type.STONE_HAT);
        ModelPart shell = overHelmet ? this.installed : this.worn;
        // 与父级头部件逐 tick 同位姿（含蹲伏、转头、armor stand 头部高度）
        shell.copyFrom(getParentModel().getHead());
        var buffer = buffers.getBuffer(RenderType.armorCutoutNoCull(TEXTURE));
        shell.render(pose, buffer, light, OverlayTexture.NO_OVERLAY);
    }
}
