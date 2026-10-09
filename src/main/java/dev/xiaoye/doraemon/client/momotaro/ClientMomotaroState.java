package dev.xiaoye.doraemon.client.momotaro;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.momotaro.MomotaroState;
import dev.xiaoye.doraemon.network.MomotaroNetwork;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 客户端持有的桃太郎驯服状态（entity id -> 主人）。
 * 只用于骑乘座位计算与右键交互的本地判定；是否允许骑乘/控制仍由服务端裁决。
 */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT)
public final class ClientMomotaroState {
    private static final Map<Integer, UUID> OWNER_BY_ID = new ConcurrentHashMap<>();

    static {
        MomotaroState.installClientLookup(OWNER_BY_ID::get);
    }

    public static void receive(MomotaroNetwork.TamedMessage message) {
        if (message.tamed()) OWNER_BY_ID.put(message.entityId(), message.owner());
        else OWNER_BY_ID.remove(message.entityId());
    }

    @SubscribeEvent
    public static void onEntityLeave(EntityLeaveLevelEvent event) {
        OWNER_BY_ID.remove(event.getEntity().getId());
    }

    @SubscribeEvent
    public static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        OWNER_BY_ID.clear();
    }

    private ClientMomotaroState() {}
}
