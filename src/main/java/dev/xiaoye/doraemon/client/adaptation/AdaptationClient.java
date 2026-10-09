package dev.xiaoye.doraemon.client.adaptation;

import dev.xiaoye.doraemon.network.AdaptationNetwork;
import net.minecraft.client.Minecraft;

/** 适应灯客户端入口：只接收「谁照了谁」，其余全是本地画出来的。 */
public final class AdaptationClient {
    public static void receive(AdaptationNetwork.ScanMessage packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().equals(packet.dimension())) return;
        AdaptationEffects.scan(mc, packet.userId(), packet.targetId());
    }

    public static void tick(Minecraft mc) {
        if (mc.level == null) return;
        AdaptationEffects.tick(mc);
    }

    public static void clear() {
        AdaptationEffects.clear();
    }

    public static void forget(int entityId) {
        AdaptationEffects.forget(entityId);
    }

    private AdaptationClient() {}
}
