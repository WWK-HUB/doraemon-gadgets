package dev.xiaoye.doraemon.sound;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import java.util.ArrayList;
import java.util.List;

/** The two light effects share real server-tick deadlines, never executor task ages. */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class DelayedSounds {
    private record Pending(ServerLevel level, long deadline, double x, double y, double z,
                           SoundEvent sound, float volume, float pitch) {}
    private static final List<Pending> PENDING = new ArrayList<>();

    public static void schedule(ServerLevel level, int delay, double x, double y, double z,
                                SoundEvent sound, float volume, float pitch) {
        PENDING.add(new Pending(level, level.getGameTime() + delay, x, y, z, sound, volume, pitch));
    }

    @SubscribeEvent public static void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        PENDING.removeIf(p -> {
            if (p.level.getGameTime() < p.deadline) return false;
            p.level.playSound(null, p.x, p.y, p.z, p.sound, SoundSource.PLAYERS, p.volume, p.pitch);
            return true;
        });
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { PENDING.clear(); }
    private DelayedSounds() {}
}
