package dev.xiaoye.doraemon.client.orchestra;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.network.OrchestraNetwork;
import dev.xiaoye.doraemon.orchestra.OrchestraEntity;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT)
public final class OrchestraClient {
    private record Playing(int sequence, OrchestraSound sound, boolean owner, long startedTick) {}
    private static final Map<UUID, Playing> SOUNDS = new HashMap<>();
    private static final Map<UUID, Opening> OPENING = new HashMap<>();
    private static long generation;
    private static final class Opening {
        final long generation = OrchestraClient.generation;
        final net.minecraft.client.multiplayer.ClientLevel level = Minecraft.getInstance().level;
        private boolean cancelled;
        private AutoCloseable resource;
        synchronized boolean attach(AutoCloseable next) {
            if (cancelled) { close(next); return false; }
            resource = next; return true;
        }
        synchronized void cancel() { cancelled = true; close(resource); resource = null; }
    }
    private static final Map<UUID, Integer> REQUESTED = new HashMap<>();
    private static final Map<UUID, Long> LAST_STATE = new HashMap<>();
    private static final Map<UUID, Long> RETRY_AT = new HashMap<>();
    private record PendingAck(int sequence, long deadline) {}
    private static final Map<UUID, PendingAck> PENDING_ACK = new HashMap<>();
    public static void config(CompoundTag data) { OrchestraScreen.receive(data); }

    public static void prepare(OrchestraNetwork.Prepare message) {
        PENDING_ACK.remove(message.entity()); RETRY_AT.remove(message.entity());
        stop(message.entity());
        REQUESTED.put(message.entity(), message.sequence());
        open(message.entity(), message.entityId(), message.sequence(), message.songId(), 0, true);
    }
    public static void state(OrchestraNetwork.State message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !mc.level.dimension().location().equals(message.dimension())) return;
        LAST_STATE.put(message.entity(), mc.level.getGameTime());
        if (!message.playing()) {
            REQUESTED.remove(message.entity()); RETRY_AT.remove(message.entity());
            PENDING_ACK.remove(message.entity()); stop(message.entity()); return;
        }
        Playing current = SOUNDS.get(message.entity());
        if (current != null && current.sequence() == message.sequence()) return;
        if (Integer.valueOf(message.sequence()).equals(REQUESTED.get(message.entity()))) {
            if (mc.level.getGameTime() < RETRY_AT.getOrDefault(message.entity(), Long.MAX_VALUE)) return;
            REQUESTED.remove(message.entity()); RETRY_AT.remove(message.entity());
        }
        long elapsed = Math.max(0, mc.level.getGameTime() - message.startTick());
        REQUESTED.put(message.entity(), message.sequence());
        open(message.entity(), message.entityId(), message.sequence(), message.songId(), elapsed / 20.0, false);
    }
    private static void open(UUID uuid, int entityId, int sequence, long songId, double elapsed, boolean owner) {
        Opening opening = new Opening();
        Opening old = OPENING.put(uuid, opening); if (old != null) old.cancel();
        MusicLinkResolver.playableUrl(songId).thenCompose(uri -> download(uri, elapsed, opening))
                .whenComplete((stream, error) -> Minecraft.getInstance().execute(() -> {
                    if (OPENING.get(uuid) != opening || generation != opening.generation
                            || Minecraft.getInstance().level != opening.level
                            || !Integer.valueOf(sequence).equals(REQUESTED.get(uuid))) { opening.cancel(); close(stream); return; }
                    OPENING.remove(uuid);
                    if (error != null || stream == null) {
                        opening.cancel();
                        if (mcLevelTime() >= 0) RETRY_AT.put(uuid, mcLevelTime() + 600);
                        if (owner) OrchestraNetwork.ready(uuid, sequence, false, false);
                        Throwable cause = error;
                        boolean invalidAudio = false;
                        for (Throwable next = error; next != null; next = next.getCause())
                            if (next instanceof Mp3AudioStream.InvalidAudioException) invalidAudio = true;
                        while (cause != null && cause.getCause() != null) cause = cause.getCause();
                        String key = invalidAudio ? "message.doraemon_gadgets.audio_format" : cause instanceof java.io.IOException || cause instanceof java.net.http.HttpTimeoutException
                                ? "message.doraemon_gadgets.audio_network" : "message.doraemon_gadgets.audio_unavailable";
                        OrchestraScreen.error(Component.translatable(key).getString());
                        if (Minecraft.getInstance().player != null && !owner)
                            Minecraft.getInstance().player.displayClientMessage(Component.translatable(key), true);
                        return;
                    }
                    Minecraft mc = Minecraft.getInstance();
                    if (mc.level == null || !(mc.level.getEntity(entityId) instanceof OrchestraEntity entity)
                            || !entity.getUUID().equals(uuid)) {
                        close(stream); REQUESTED.remove(uuid);
                        if (owner) OrchestraNetwork.ready(uuid, sequence, false, false);
                        return;
                    }
                    stop(uuid);
                    OrchestraSound sound = new OrchestraSound(entity, stream);
                    SOUNDS.put(uuid, new Playing(sequence, sound, owner, mc.level.getGameTime()));
                    mc.getSoundManager().play(sound);
                    if (owner) PENDING_ACK.put(uuid, new PendingAck(sequence, mc.level.getGameTime() + 40));
                }));
    }
    private static CompletableFuture<Mp3AudioStream> download(URI uri, double elapsed, Opening opening) {
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20))
                .header("User-Agent", "Mozilla/5.0").GET().build();
        return NetEaseSession.get().publicHttp().sendAsync(request, HttpResponse.BodyHandlers.ofInputStream())
                .thenApplyAsync(response -> {
                    if (response.statusCode() < 200 || response.statusCode() >= 300) {
                        close(response.body()); throw new IllegalStateException("音频 HTTP " + response.statusCode());
                    }
                    TimedAudioInput input = new TimedAudioInput(response.body());
                    try {
                        if (!opening.attach(input)) throw new java.util.concurrent.CancellationException();
                        Mp3AudioStream stream = new Mp3AudioStream(input);
                        if (!opening.attach(stream)) throw new java.util.concurrent.CancellationException();
                        if (elapsed > 0) stream.skipSeconds(elapsed);
                        input.initialized();
                        return stream;
                    } catch (Exception e) {
                        close(input);
                        if (input.timedOut()) throw new java.util.concurrent.CompletionException(new java.net.http.HttpTimeoutException("Audio body timed out"));
                        throw new RuntimeException(e);
                    }
                });
    }
    private static void close(AutoCloseable closeable) {
        if (closeable != null) try { closeable.close(); } catch (Exception ignored) {}
    }
    private static long mcLevelTime() {
        return Minecraft.getInstance().level == null ? -1 : Minecraft.getInstance().level.getGameTime();
    }
    public static void sessionChanged() {
        SOUNDS.forEach((id, playing) -> {
            if (playing.owner()) OrchestraNetwork.ready(id, playing.sequence(), false, false);
        });
        clear();
    }
    private static void stop(UUID uuid) {
        Opening opening = OPENING.remove(uuid); if (opening != null) opening.cancel();
        Playing playing = SOUNDS.remove(uuid);
        if (playing != null) {
            playing.sound().finish();
            Minecraft.getInstance().getSoundManager().stop(playing.sound());
        }
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) { clear(); return; }
        PENDING_ACK.entrySet().removeIf(entry -> {
            Playing playing = SOUNDS.get(entry.getKey());
            if (playing != null && playing.sequence() == entry.getValue().sequence()
                    && mc.getSoundManager().isActive(playing.sound())) {
                OrchestraNetwork.ready(entry.getKey(), playing.sequence(), true, false); return true;
            }
            if (mc.level.getGameTime() >= entry.getValue().deadline()) {
                OrchestraNetwork.ready(entry.getKey(), entry.getValue().sequence(), false, false);
                stop(entry.getKey()); return true;
            }
            return false;
        });
        SOUNDS.entrySet().removeIf(entry -> {
            Playing playing = entry.getValue(); OrchestraSound sound = playing.sound();
            boolean lostAudio = !PENDING_ACK.containsKey(entry.getKey())
                    && mc.level.getGameTime() - playing.startedTick() > 10
                    && !mc.getSoundManager().isActive(sound);
            if (sound.isStopped() || lostAudio || mc.level.getEntity(sound.entityId) == null
                    || mc.level.getGameTime() - LAST_STATE.getOrDefault(entry.getKey(), mc.level.getGameTime()) > 100) {
                if (lostAudio && playing.owner()) OrchestraNetwork.ready(entry.getKey(), playing.sequence(), false, sound.stream.ended());
                REQUESTED.remove(entry.getKey()); LAST_STATE.remove(entry.getKey());
                sound.finish(); mc.getSoundManager().stop(sound); return true;
            }
            return false;
        });
    }
    @SubscribeEvent public static void disconnect(ClientPlayerNetworkEvent.LoggingOut event) { clear(); }
    private static void clear() {
        generation++;
        OPENING.values().forEach(Opening::cancel); OPENING.clear();
        for (UUID id : SOUNDS.keySet().toArray(UUID[]::new)) stop(id);
        REQUESTED.clear(); LAST_STATE.clear();
        RETRY_AT.clear();
        PENDING_ACK.clear();
    }
    private static final class OrchestraSound extends AbstractTickableSoundInstance {
        private final int entityId;
        private final UUID uuid;
        private final Mp3AudioStream stream;
        OrchestraSound(OrchestraEntity entity, Mp3AudioStream stream) {
            super(SoundEvents.MUSIC_DISC_13, SoundSource.RECORDS, RandomSource.create());
            this.uuid = entity.getUUID(); this.entityId = entity.getId(); this.stream = stream;
            volume = 1; pitch = 1; looping = false;
            relative = false;
            attenuation = Attenuation.LINEAR;
            x = entity.getX(); y = entity.getY(); z = entity.getZ();
        }
        @Override public net.minecraft.client.sounds.WeighedSoundEvents resolve(net.minecraft.client.sounds.SoundManager manager) {
            var events = super.resolve(manager);
            // Keep the instance gain at 1; extend the native linear rolloff to 48 blocks.
            sound = new Sound(sound.getLocation().toString(), sound.getVolume(), sound.getPitch(),
                    sound.getWeight(), Sound.Type.FILE, true, sound.shouldPreload(), 48);
            return events;
        }
        // A silent, distant stream must keep its timeline and become audible again on approach.
        @Override public boolean canStartSilent() { return true; }
        @Override public void tick() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || !(mc.level.getEntity(entityId) instanceof OrchestraEntity entity)
                    || !entity.getUUID().equals(uuid)) { stop(); return; }
            x = entity.getX(); y = entity.getY(); z = entity.getZ();
        }
        @Override public CompletableFuture<AudioStream> getStream(SoundBufferLibrary library, Sound sound, boolean looping) {
            return CompletableFuture.completedFuture(stream);
        }
        void finish() { stop(); close(stream); }
    }
    private OrchestraClient() {}
}
