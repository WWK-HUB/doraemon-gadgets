package dev.xiaoye.doraemon.bag;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkHooks;
import java.util.Locale;
import java.util.UUID;

/**
 * Server entry points for the bag: opening the screen from a held bag or from the
 * inventory entry, and answering quick-slot requests. Clients only ever ask.
 */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID)
public final class BagService {
    private static final String PREFIX = "message.doraemon_gadgets.bag.";

    public static void tell(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(PREFIX + key, args), true);
    }

    public static String shortId(UUID id) {
        return id == null ? "" : id.toString().substring(0, 4).toUpperCase(Locale.ROOT);
    }

    /** Plain right-click with the bag in hand: this bag becomes the active bag. */
    public static void openHeld(ServerPlayer player, ItemStack held) {
        if (!BagData.isBag(held) || held.getCount() != 1) return;
        open(player, BagData.ensureId(held));
    }

    /** The inventory entry opens the primary equipped bag, including accessories. */
    public static void openWorn(ServerPlayer player) {
        BagSource source = BagLocator.worn(player);
        if (source == null) return;
        ItemStack bag = source.bag();
        UUID id = BagData.ensureId(bag);
        source.commit(bag);
        open(player, id);
    }

    public static void openCarried(ServerPlayer player) {
        if (!player.isAlive() || player.isSpectator() || player.hasDisconnected()
                || player.containerMenu != player.inventoryMenu) return;
        BagSource source = BagLocator.forOpening(player);
        if (source == null) { tell(player, "not_carried"); return; }
        ItemStack bag = source.bag();
        if (bag.getCount() != 1) return;
        UUID id = BagData.ensureId(bag);
        source.commit(bag);
        if (BagLocator.occurrences(player, id) != 1) { tell(player, "ambiguous_id"); return; }
        open(player, id);
    }

    private static void open(ServerPlayer player, UUID bagId) {
        if (bagId == null || !player.isAlive() || player.isSpectator() || player.hasDisconnected()) return;
        if (BagLocator.find(player, bagId) == null) {
            tell(player, "not_carried");
            return;
        }
        BagState.opened(player.getUUID(), bagId);
        String label = shortId(bagId);
        NetworkHooks.openScreen(player, new Provider(bagId), buffer -> {
            buffer.writeUUID(bagId);
            buffer.writeUtf(label, 16);
        });
    }

    /** A quick-slot request carries only the number; the server decides everything else. */
    public static void quickSlot(Player player, int slot) {
        BagQuickSlots.use(player, slot);
    }

    /** Keeps a bag screen in step when the bag was changed outside its own slots. */
    public static void refreshMenu(Player player, UUID bagId) {
        if (player.containerMenu instanceof BagMenu menu && menu.matches(bagId)) menu.broadcastFullState();
    }

    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        BagState.forget(event.getEntity().getUUID());
    }
    @SubscribeEvent public static void death(LivingDeathEvent event) {
        if (event.getEntity() instanceof Player player) BagState.forget(player.getUUID());
    }
    @SubscribeEvent public static void respawn(PlayerEvent.PlayerRespawnEvent event) {
        BagState.forget(event.getEntity().getUUID());
    }

    @SubscribeEvent public static void stopped(ServerStoppedEvent event) {
        BagState.clear();
    }

    private record Provider(UUID bagId) implements MenuProvider {
        @Override public AbstractContainerMenu createMenu(int windowId, Inventory inventory, Player player) {
            // A bag that vanished between the request and this call opens nothing at all.
            BagHandle handle = player instanceof ServerPlayer server ? BagHandle.open(server, bagId) : null;
            return handle == null ? null : new BagMenu(windowId, inventory, bagId, shortId(bagId), handle);
        }
        @Override public Component getDisplayName() {
            return Component.translatable("gui.doraemon_gadgets.bag.title");
        }
    }

    private BagService() {}
}
