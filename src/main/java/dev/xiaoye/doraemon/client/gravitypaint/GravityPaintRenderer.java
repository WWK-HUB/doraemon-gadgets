package dev.xiaoye.doraemon.client.gravitypaint;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.xiaoye.doraemon.gravitypaint.GravityDirectionUtil;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintCache;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintData;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintRules;
import dev.xiaoye.doraemon.gravitypaint.GravityPaintTuning;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import java.util.Map;

/**
 * 品红色表面覆盖：每个被刷过的方块面贴一层很薄的半透明品红面，
 * 只出现在真正刷过的那一面，原方块纹理仍然透得出来。
 *
 * <p>渲染在世界的不透明/半透明方块之后，按区块做视锥与距离剔除，
 * 只遍历客户端已同步的油漆数据。</p>
 */
public final class GravityPaintRenderer {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath("doraemon_gadgets", "textures/block/gravity_paint_overlay.png");
    private static final RenderType OVERLAY = RenderType.entityTranslucent(TEXTURE);
    /** 覆盖层的整体不透明度（纹理自身的 alpha 决定花纹浓淡）。 */
    private static final int ALPHA = 190;
    private record Face(BlockPos pos, Direction direction, Vec3 normal, double[] vertices) {}
    private record ChunkGeometry(long revision, java.util.List<Face> faces) {}
    private static final Map<Long, ChunkGeometry> GEOMETRY = new java.util.HashMap<>();
    private static net.minecraft.client.multiplayer.ClientLevel lastLevel;

    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level != lastLevel) { GEOMETRY.clear(); lastLevel = minecraft.level; }
        GEOMETRY.keySet().retainAll(GravityPaintCache.chunks().keySet());
        if (minecraft.level == null || GravityPaintCache.chunks().isEmpty()) return;
        Vec3 camera = event.getCamera().getPosition();
        double range = Math.max(GravityPaintTuning.OVERLAY_MIN_RANGE, minecraft.options.getEffectiveRenderDistance() * 16.0D);
        double rangeSqr = range * range;
        PoseStack pose = event.getPoseStack();
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        Frustum frustum = event.getFrustum();
        MultiBufferSource.BufferSource buffers = minecraft.renderBuffers().bufferSource();
        VertexConsumer consumer = null;
        for (Map.Entry<Long, Map<Long, Integer>> chunk : GravityPaintCache.chunks().entrySet()) {
            if (!visible(frustum, camera, chunk.getKey(), rangeSqr)) continue;
            long revision = GravityPaintCache.revision(chunk.getKey());
            ChunkGeometry cached = GEOMETRY.get(chunk.getKey());
            if (cached == null || cached.revision != revision) {
                java.util.List<Face> faces = new java.util.ArrayList<>();
                for (Map.Entry<Long, Integer> entry : chunk.getValue().entrySet()) {
                BlockPos pos = BlockPos.of(entry.getKey());
                // 顺带校验方块还在：方块没了或者被换成非完整方块时覆盖层自动消失。
                int mask = GravityPaintRules.maskAt(minecraft.level, pos);
                if (mask == 0) continue;
                for (Direction face : GravityDirectionUtil.ORDER) {
                    if ((mask & GravityPaintData.bit(face)) == 0) continue;
                    faces.add(face(pos, face));
                }
                }
                cached = new ChunkGeometry(revision, java.util.List.copyOf(faces)); GEOMETRY.put(chunk.getKey(), cached);
            }
            for (Face face : cached.faces) {
                if (consumer == null) consumer = buffers.getBuffer(OVERLAY);
                int light = LevelRenderer.getLightColor(minecraft.level, face.pos.relative(face.direction));
                double[] v = face.vertices;
                for (int i = 0; i < 4; i++)
                    vertex(consumer, pose.last(), v[i * 3], v[i * 3 + 1], v[i * 3 + 2],
                            i == 1 || i == 2 ? 1 : 0, i < 2 ? 1 : 0, face.normal, light);
            }
        }
        if (consumer != null) buffers.endBatch(OVERLAY);
        pose.popPose();
    }

    private static boolean visible(Frustum frustum, Vec3 camera, long chunkKey, double rangeSqr) {
        int x = ChunkPos.getX(chunkKey) << 4;
        int z = ChunkPos.getZ(chunkKey) << 4;
        AABB box = new AABB(x, camera.y - 32.0D, z, x + 16.0D, camera.y + 32.0D, z + 16.0D);
        if (box.distanceToSqr(camera) > rangeSqr) return false;
        var level = Minecraft.getInstance().level;
        return frustum.isVisible(new AABB(x, level.getMinBuildHeight(), z, x + 16.0D, level.getMaxBuildHeight(), z + 16.0D));
    }

    /** 画一个面上的覆盖层：整面贴图，沿法向量外移一点点避免 Z-Fighting。 */
    private static Face face(BlockPos pos, Direction face) {
        Vec3 normal = Vec3.atLowerCornerOf(face.getNormal());
        double offset = 0.5D + GravityPaintTuning.OVERLAY_OFFSET;
        double cx = pos.getX() + 0.5D + normal.x * offset;
        double cy = pos.getY() + 0.5D + normal.y * offset;
        double cz = pos.getZ() + 0.5D + normal.z * offset;
        Vec3 u = switch (face.getAxis()) {
            case X -> new Vec3(0.0D, 0.0D, 1.0D);
            case Y -> new Vec3(1.0D, 0.0D, 0.0D);
            case Z -> new Vec3(1.0D, 0.0D, 0.0D);
        };
        Vec3 v = switch (face.getAxis()) {
            case X -> new Vec3(0.0D, 1.0D, 0.0D);
            case Y -> new Vec3(0.0D, 0.0D, 1.0D);
            case Z -> new Vec3(0.0D, 1.0D, 0.0D);
        };
        // 正反面要分别调整顶点绕序，否则开启背面剔除时三个方向的油漆会消失。
        if (u.cross(v).dot(normal) < 0.0D) u = u.reverse();
        double ux = u.x * 0.5D, uy = u.y * 0.5D, uz = u.z * 0.5D;
        double vx = v.x * 0.5D, vy = v.y * 0.5D, vz = v.z * 0.5D;
        return new Face(pos, face, normal, new double[]{cx - ux - vx, cy - uy - vy, cz - uz - vz,
                cx + ux - vx, cy + uy - vy, cz + uz - vz, cx + ux + vx, cy + uy + vy, cz + uz + vz,
                cx - ux + vx, cy - uy + vy, cz - uz + vz});
    }

    private static void vertex(VertexConsumer consumer, PoseStack.Pose pose, double x, double y, double z,
                               float u, float v, Vec3 normal, int light) {
        consumer.vertex(pose.pose(), (float) x, (float) y, (float) z)
                .color(255, 255, 255, ALPHA)
                .uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY)
                .uv2(light)
                .normal(pose.normal(), (float) normal.x, (float) normal.y, (float) normal.z)
                .endVertex();
    }

    private GravityPaintRenderer() {}
}
