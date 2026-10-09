package dev.xiaoye.doraemon.client.scale;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import dev.xiaoye.doraemon.scale.ScaleAttributes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityEvent;
import net.minecraftforge.event.entity.EntityLeaveLevelEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Client side wiring of the entity scale system: size, rendering and first-person hands. */
@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, value = Dist.CLIENT)
public final class ClientScaleEvents {
    /** Mirrors the server's box for every scaled entity by using the number synced by the server. */
    @SubscribeEvent public static void size(EntityEvent.Size event) {
        if (!(event.getEntity() instanceof LivingEntity entity) || !entity.level().isClientSide()) return;
        float scale = ClientScale.scaleOf(entity.getId(), 0.0F);
        if (scale == 1.0F) return;
        event.setNewSize(EntityDimensions.scalable(event.getNewSize().width * scale, event.getNewSize().height * scale));
        event.setNewEyeHeight(event.getNewEyeHeight() * scale);
    }

    /**
     * One scale on the whole renderer frame, before the renderer sets anything up: model, armor,
     * held items and the mod's attached models (take-copter, bag, air cannon) all grow together and
     * the entity grows from its feet. Vanilla pops this frame afterwards, including the shadow.
     */
    @SubscribeEvent public static void render(RenderLivingEvent.Pre<?, ?> event) {
        float scale = ClientScale.scaleOf(event.getEntity(), event.getPartialTick());
        if (scale != 1.0F) event.getPoseStack().scale(scale, scale, scale);
    }

    @SubscribeEvent public static void hand(RenderHandEvent event) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null || event.getHand() != InteractionHand.MAIN_HAND) return;
        // The air cannon draws its own first-person arm and applies the same transform itself.
        if (player.getMainHandItem().is(GadgetRegistry.AIR_CANNON.get())) return;
        ClientScale.firstPerson(event, player);
    }

    /**
     * The local player's jump is predicted here, so it must use the synced final multiplier and the
     * same formula as the server. Without this the client would jump with vanilla velocity.
     */
    @SubscribeEvent public static void jump(LivingEvent.LivingJumpEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.level().isClientSide()) return;
        ScaleAttributes.adjustJump(entity, ClientScale.targetScale(entity));
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END) ClientScale.tick(Minecraft.getInstance());
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        ClientScale.clear();
    }

    @SubscribeEvent public static void leave(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide()) ClientScale.forget(event.getEntity().getId());
    }

    private ClientScaleEvents() {}
}
