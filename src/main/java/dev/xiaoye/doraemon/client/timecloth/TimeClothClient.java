package dev.xiaoye.doraemon.client.timecloth;

import com.mojang.blaze3d.vertex.*;
import com.mojang.math.Axis;
import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.network.TimeClothNetwork;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.timecloth.TimeClothItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.*;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import java.util.*;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT)
public final class TimeClothClient {
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "textures/item/time_cloth.png");
    private record Cover(Vec3 center, float size, boolean forward, long start) {}
    private static final List<Cover> covers = new ArrayList<>();
    private static Object lastLevel;
    public static void setup() {
        MenuScreens.register(GadgetRegistry.TIME_CLOTH_MENU.get(), TimeClothScreen::new);
        ItemProperties.register(GadgetRegistry.TIME_CLOTH.get(), ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "time_forward"),
                (stack, level, entity, seed) -> TimeClothItem.forward(stack) ? 1 : 0);
    }
    public static void receive(TimeClothNetwork.Animation packet) {
        var level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(packet.dimension())) return;
        if (level != lastLevel) { covers.clear(); lastLevel = level; }
        if (covers.size() >= 64) covers.remove(0);
        covers.add(new Cover(packet.center(), packet.size(), packet.forward(), level.getGameTime()));
        var color = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(packet.forward() ? .25F : .9F, .35F, packet.forward() ? 1 : .4F), .7F);
        for (int i = 0; i < 8; i++) {
            double angle = i * Math.PI / 4;
            level.addParticle(color, packet.center().x + Math.cos(angle) * packet.size() * .4,
                    packet.center().y, packet.center().z + Math.sin(angle) * packet.size() * .4, 0, .025, 0);
        }
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { covers.clear(); lastLevel = null; }
    @SubscribeEvent public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        Minecraft mc = Minecraft.getInstance(); var level = mc.level;
        if (level == null || level != lastLevel) { covers.clear(); lastLevel = level; return; }
        covers.removeIf(cover -> level.getGameTime() - cover.start >= 28);
        if (covers.isEmpty()) return;
        var buffers = mc.renderBuffers().bufferSource(); var type = RenderType.entityTranslucent(TEXTURE);
        var pose = event.getPoseStack(); var camera = event.getCamera().getPosition();
        for (var cover : covers) {
            float age = level.getGameTime() - cover.start + event.getPartialTick();
            float progress = Math.min(1, age / 6), close = Math.min(1, (28 - age) / 7);
            float half = cover.size * .5F * Math.max(.05F, progress * close);
            pose.pushPose(); pose.translate(cover.center.x - camera.x, cover.center.y - camera.y + .15 * close, cover.center.z - camera.z);
            pose.mulPose(Axis.YP.rotationDegrees(-event.getCamera().getYRot()));
            pose.mulPose(Axis.XP.rotationDegrees(30));
            pose.mulPose(Axis.YP.rotationDegrees((cover.forward ? 1 : -1) * age * 2));
            var v = buffers.getBuffer(type); Matrix4f m = pose.last().pose();
            float u = cover.forward ? .5F : 0;
            vertex(v,m,-half,0,-half,u,0,close); vertex(v,m,-half,0,half,u,1,close);
            vertex(v,m,half,0,half,u+.5F,1,close); vertex(v,m,half,0,-half,u+.5F,0,close);
            // Clock hands rotate in opposite directions for the two time modes.
            pose.translate(0, .015, 0); pose.mulPose(Axis.YP.rotationDegrees((cover.forward ? 1 : -1) * age * 22));
            var lines = buffers.getBuffer(RenderType.lightning()); m = pose.last().pose();
            hand(lines,m,half*.32F,half*.025F); pose.mulPose(Axis.YP.rotationDegrees(100));
            hand(lines,pose.last().pose(),half*.2F,half*.025F);
            pose.popPose();
        }
        buffers.endBatch(type); buffers.endBatch(RenderType.lightning());
    }
    private static void vertex(VertexConsumer v, Matrix4f m, float x,float y,float z,float u,float w,float alpha) {
        v.vertex(m,x,y,z).color(1,1,1,alpha).uv(u,w).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(15728880).normal(0,1,0).endVertex();
    }
    private static void hand(VertexConsumer v, Matrix4f m, float length,float width) {
        for (float[] p : new float[][]{{-width,0,0},{-width,0,length},{width,0,length},{width,0,0}})
            v.vertex(m,p[0],p[1],p[2]).color(1F,.86F,.35F,.9F).endVertex();
    }
    private TimeClothClient() {}
}
