package dev.xiaoye.doraemon.client;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.client.bag.BagModels;
import dev.xiaoye.doraemon.client.bag.BagScreen;
import dev.xiaoye.doraemon.client.bag.BagWornLayer;
import dev.xiaoye.doraemon.client.orchestra.OrchestraModel;
import dev.xiaoye.doraemon.client.orchestra.OrchestraRenderer;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.entity.ArmorStandRenderer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.world.entity.EntityType;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

@Mod.EventBusSubscriber(modid = DoraemonGadgets.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientRegistration {
    @SubscribeEvent public static void keys(net.minecraftforge.client.event.RegisterKeyMappingsEvent event) {
        event.register(BagClient.OPEN_BAG);
    }
    @SubscribeEvent public static void models(ModelEvent.RegisterAdditional event) {
        event.register(dev.xiaoye.doraemon.client.aircannon.AirCannonClient.BODY);
        event.register(dev.xiaoye.doraemon.client.ring.RingRenderer.MODEL);
        event.register(TakeCopterModels.BASE);
        event.register(TakeCopterModels.ROTOR);
        event.register(BagModels.POUCH);
    }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(GadgetRegistry.MINI_DORA_ENTITY.get(), dev.xiaoye.doraemon.client.minidora.MiniDoraRenderer::new);
        event.registerEntityRenderer(GadgetRegistry.GOURMET_TABLECLOTH_ENTITY.get(), dev.xiaoye.doraemon.client.gourmet.GourmetTableclothRenderer::new);
        event.registerEntityRenderer(GadgetRegistry.AIR_PROJECTILE.get(), dev.xiaoye.doraemon.client.aircannon.AirProjectileRenderer::new);
        event.registerEntityRenderer(GadgetRegistry.RING_ENDPOINT.get(), dev.xiaoye.doraemon.client.ring.RingRenderer::new);
        event.registerEntityRenderer(GadgetRegistry.ORCHESTRA_ENTITY.get(), OrchestraRenderer::new);
        event.registerEntityRenderer(GadgetRegistry.MOMOTARO_PROJECTILE.get(), net.minecraft.client.renderer.entity.ThrownItemRenderer::new);
        event.registerBlockEntityRenderer(GadgetRegistry.TAKE_COPTER_ENTITY.get(), TakeCopterBlockRenderer::new);
    }
    @SubscribeEvent public static void layerDefinitions(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(dev.xiaoye.doraemon.client.minidora.MiniDoraModel.LAYER, dev.xiaoye.doraemon.client.minidora.MiniDoraModel::layer);
        event.registerLayerDefinition(OrchestraModel.LAYER, OrchestraModel::layer);
        event.registerLayerDefinition(StoneHatHeadLayer.WORN_LAYER, StoneHatHeadLayer::wornLayer);
        event.registerLayerDefinition(StoneHatHeadLayer.INSTALLED_LAYER, StoneHatHeadLayer::installedLayer);
    }
    @SubscribeEvent public static void layers(EntityRenderersEvent.AddLayers event) {
        ModelPart stoneHatWorn = event.getContext().bakeLayer(StoneHatHeadLayer.WORN_LAYER);
        ModelPart stoneHatInstalled = event.getContext().bakeLayer(StoneHatHeadLayer.INSTALLED_LAYER);
        for (String skin : event.getSkins()) {
            if (event.getPlayerSkin(skin) instanceof PlayerRenderer renderer) {
                renderer.addLayer(new dev.xiaoye.doraemon.client.aircannon.AirCannonClient.WornLayer(renderer));
                renderer.addLayer(new TakeCopterHeadLayer<>(renderer));
                renderer.addLayer(new StoneHatHeadLayer<>(renderer, stoneHatWorn, stoneHatInstalled));
                renderer.addLayer(new BagWornLayer<>(renderer));
            }
        }
        if (event.getEntityRenderer(EntityType.ARMOR_STAND) instanceof ArmorStandRenderer renderer) {
            renderer.addLayer(new TakeCopterHeadLayer<>(renderer));
            renderer.addLayer(new StoneHatHeadLayer<>(renderer, stoneHatWorn, stoneHatInstalled));
            renderer.addLayer(new BagWornLayer<>(renderer));
        }
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> MenuScreens.register(GadgetRegistry.MINI_DORA_MENU.get(), dev.xiaoye.doraemon.client.minidora.MiniDoraScreen::new));
        event.enqueueWork(() -> MenuScreens.register(GadgetRegistry.GOURMET_TABLECLOTH_MENU.get(), dev.xiaoye.doraemon.client.gourmet.GourmetTableclothScreen::new));
        event.enqueueWork(dev.xiaoye.doraemon.client.timecloth.TimeClothClient::setup);
        event.enqueueWork(() -> MenuScreens.register(GadgetRegistry.BAG_MENU.get(), BagScreen::new));
        event.enqueueWork(() -> MenuScreens.register(GadgetRegistry.RETRIEVAL_BAG_MENU.get(),
                dev.xiaoye.doraemon.client.retrieval.RetrievalBagContainerScreen::new));
    }
    private ClientRegistration() {}
}
