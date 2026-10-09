package dev.xiaoye.doraemon.orchestra;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class OrchestraEvents {
    @SubscribeEvent public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer owner)) return;
        moveFollowing(owner);
    }
    @SubscribeEvent public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer owner && owner.tickCount % 20 == 0)
            moveFollowing(owner);
    }
    private static void moveFollowing(ServerPlayer owner) {
        ServerLevel destination = owner.serverLevel();
        OrchestraLedger ledger = OrchestraLedger.get(owner.server);
        ledger.owned(owner.getUUID()).forEach((id, entry) -> {
            if (!entry.playing() || !entry.following() || entry.dimension().equals(destination.dimension().location())) return;
            ServerLevel source = owner.server.getLevel(ResourceKey.create(Registries.DIMENSION, entry.dimension()));
            OrchestraEntity replacement = GadgetRegistry.ORCHESTRA_ENTITY.get().create(destination);
            if (replacement == null) return;
            replacement.setUUID(id); replacement.setOwner(owner.getUUID());
            replacement.loadConfiguration(entry.configuration());
            replacement.setPos(owner.getX(), owner.getY(), owner.getZ());
            if (!replacement.teleportNear(owner)) return;
            ledger.move(id, entry, destination.dimension().location());
            if (destination.addFreshEntity(replacement)) {
                if (source != null && source.getEntity(id) instanceof OrchestraEntity old) old.discard();
                replacement.scheduleResumeAfterTransfer();
            } else ledger.move(id, entry, entry.dimension());
        });
    }
    @Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class Attributes {
        @SubscribeEvent public static void attributes(EntityAttributeCreationEvent event) {
            event.put(GadgetRegistry.ORCHESTRA_ENTITY.get(), OrchestraEntity.attributes().build());
        }
    }
    private OrchestraEvents() {}
}
