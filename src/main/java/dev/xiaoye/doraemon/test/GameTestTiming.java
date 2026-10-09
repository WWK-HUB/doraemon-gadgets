package dev.xiaoye.doraemon.test;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.concurrent.locks.LockSupport;

/** Give asynchronous chunk/entity IO the same tick budget as a normal server. */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class GameTestTiming {
    private static final long TICK_NANOS = 50_000_000L;
    private static long previousTick;

    @SubscribeEvent
    public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.START || !(event.getServer() instanceof GameTestServer)) return;

        // GameTestServer.waitUntilNextTick only drains tasks; it does not wait.
        // Without pacing, tick-based timeouts can expire before background IO finishes.
        long remaining;
        while (previousTick != 0 && (remaining = TICK_NANOS - (System.nanoTime() - previousTick)) > 0
                && !Thread.currentThread().isInterrupted()) {
            LockSupport.parkNanos(remaining);
        }
        previousTick = System.nanoTime();
    }

    private GameTestTiming() {}
}
