package dev.xiaoye.doraemon;

import dev.xiaoye.doraemon.network.GadgetNetwork;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod(DoraemonGadgets.MOD_ID)
public final class DoraemonGadgets {
    public static final String MOD_ID = "doraemon_gadgets";

    public DoraemonGadgets(FMLJavaModLoadingContext context) {
        context.registerConfig(net.minecraftforge.fml.config.ModConfig.Type.COMMON,
                dev.xiaoye.doraemon.compat.CompatConfig.SPEC, "doraemon_gadgets-compat.toml");
        context.registerConfig(net.minecraftforge.fml.config.ModConfig.Type.COMMON,
                dev.xiaoye.doraemon.shockgun.ShockGunConfig.SPEC, "doraemon_gadgets-shock_gun.toml");
        context.getModEventBus().addListener(dev.xiaoye.doraemon.compat.CompatManager::setup);
        GadgetRegistry.register(context.getModEventBus());
        dev.xiaoye.doraemon.test.CompatTestContent.register(context.getModEventBus());
        GadgetNetwork.register();
    }
}
