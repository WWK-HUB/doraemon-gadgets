package dev.xiaoye.doraemon.client.retrieval;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.retrieval.RetrievalBagItem;
import dev.xiaoye.doraemon.retrieval.RetrievalAreas;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.UUID;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT)
public final class RetrievalAreaPreview {
    private static BlockPos first, second;
    private static UUID bag;
    private static String dimension;
    public static void accept(CompoundTag tag) {
        if (!tag.contains("First")) { clear(); return; }
        first = BlockPos.of(tag.getLong("First")); second = tag.contains("Second") ? BlockPos.of(tag.getLong("Second")) : null;
        bag = tag.getUUID("Bag"); dimension = tag.getString("Dimension");
    }
    public static void clear() { first = second = null; bag = null; dimension = null; }
    @SubscribeEvent public static void logout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) { clear(); }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) { clear(); return; }
        if (first == null || !mc.level.dimension().location().toString().equals(dimension)
                || !bag.equals(RetrievalBagItem.id(mc.player.getMainHandItem())) && !bag.equals(RetrievalBagItem.id(mc.player.getOffhandItem()))) return;
        BlockPos target = second != null ? second : mc.hitResult instanceof BlockHitResult hit ? hit.getBlockPos() : first;
        boolean valid = RetrievalAreas.validSize(first, target);
        BlockPos min = RetrievalAreas.min(first, target), max = RetrievalAreas.max(first, target);
        var pose = event.getPoseStack(); var camera = event.getCamera().getPosition();
        pose.pushPose(); pose.translate(-camera.x, -camera.y, -camera.z);
        var buffers = mc.renderBuffers().bufferSource();
        LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), new AABB(min, max.offset(1, 1, 1)).inflate(.003),
                valid ? .2f : 1f, valid ? 1f : .2f, .4f, 1f);
        buffers.endBatch(RenderType.lines()); pose.popPose();
    }
    private RetrievalAreaPreview() {}
}
