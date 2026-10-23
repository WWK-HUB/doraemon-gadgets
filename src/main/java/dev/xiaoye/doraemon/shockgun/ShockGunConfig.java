package dev.xiaoye.doraemon.shockgun;

import net.minecraftforge.common.ForgeConfigSpec;

/** 休克枪的服务端配置。 */
public final class ShockGunConfig {
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();

    public static final ForgeConfigSpec.BooleanValue ENABLE_PVP = BUILDER
            .comment("Allow the Shock Gun to stun other players.",
                    "Still respects the server PvP switch, team friendly fire and protection rules.",
                    "Default: false")
            .define("enableShockGunPvP", false);

    public static final ForgeConfigSpec SPEC = BUILDER.build();

    public static boolean pvpEnabled() {
        return ENABLE_PVP.get();
    }

    private ShockGunConfig() {
    }
}
