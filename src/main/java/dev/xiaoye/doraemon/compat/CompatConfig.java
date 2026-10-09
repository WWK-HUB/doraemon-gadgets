package dev.xiaoye.doraemon.compat;

import net.minecraftforge.common.ForgeConfigSpec;

/** Startup switches; content rules live in reloadable, server-synced datapack tags. */
public final class CompatConfig {
    public static final ForgeConfigSpec SPEC;
    public static final ForgeConfigSpec.BooleanValue COLD_SWEAT, TOUGH_AS_NAILS, CURIOS;
    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();
        builder.push("adapters");
        COLD_SWEAT = builder.comment("Cold Sweat temperature resistance while adapted. Restart required.").define("coldSweat", true);
        TOUGH_AS_NAILS = builder.comment("Tough As Nails environmental temperature modifier. Does not refill thirst.").define("toughAsNails", true);
        CURIOS = builder.comment("Allow take-copters and Stone Hats in Curios head/hat slots, and bags in belt/back slots. Restart required.").define("curios", true);
        builder.pop();
        SPEC = builder.build();
    }
    private CompatConfig() {}
}
