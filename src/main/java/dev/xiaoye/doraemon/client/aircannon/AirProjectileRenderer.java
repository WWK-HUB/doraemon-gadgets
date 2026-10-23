package dev.xiaoye.doraemon.client.aircannon;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.xiaoye.doraemon.aircannon.AirProjectile;
import dev.xiaoye.doraemon.aircannon.AirCannonTuning;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Small, translucent air-wave rings, without a solid bullet or vanilla projectile mesh. */
public final class AirProjectileRenderer extends EntityRenderer<AirProjectile> {
    public AirProjectileRenderer(EntityRendererProvider.Context context) { super(context); }
    @Override public void render(AirProjectile shot, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
        pose.pushPose();
        var velocity = shot.getDeltaMovement().normalize();
        if (velocity.lengthSqr() > 0) pose.mulPose(new Quaternionf().rotationTo(new Vector3f(0, 0, 1), velocity.toVector3f()));
        var out = buffers.getBuffer(RenderType.lightning());
        ring(pose, out, AirCannonTuning.AIR_PROJECTILE_RADIUS, .023F, 0, .55F);
        ring(pose, out, .13F, .028F, -.07F, .45F);
        ring(pose, out, .065F, .04F, .04F, .7F);
        pose.popPose();
        super.render(shot, yaw, partial, pose, buffers, light);
    }
    private static void ring(PoseStack pose, VertexConsumer out, float radius, float width, float z, float alpha) {
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12, b = (i + 1) * Math.PI / 12;
            vertex(pose, out, a, radius, z, alpha); vertex(pose, out, b, radius, z, alpha);
            vertex(pose, out, b, radius - width, z, alpha); vertex(pose, out, a, radius - width, z, alpha);
        }
    }
    private static void vertex(PoseStack pose, VertexConsumer out, double angle, float radius, float z, float alpha) {
        out.vertex(pose.last().pose(), (float) Math.cos(angle) * radius, (float) Math.sin(angle) * radius, z)
                .color(.8F, .93F, 1F, alpha).endVertex();
    }
    @Override public ResourceLocation getTextureLocation(AirProjectile shot) { return AirCannonClient.BODY; }
}
