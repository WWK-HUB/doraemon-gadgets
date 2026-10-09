package dev.xiaoye.doraemon.compat;

import net.minecraft.world.effect.MobEffect;

/** Register contextual API callbacks or effect-owned attribute modifiers; never erase foreign state. */
public interface EnvironmentCompatAdapter {
    void initialize(MobEffect adaptation);
    /** Adapter-owned hazards obey the startup switch; datapack hazards remain an independent extension. */
    static void protectDamageTypes(MobEffect adaptation, String... ids) {
        var protectedIds=java.util.Arrays.stream(ids).map(net.minecraft.resources.ResourceLocation::tryParse)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(
                (net.minecraftforge.event.entity.living.LivingAttackEvent event) -> {
                    if(event.getEntity().hasEffect(adaptation) && event.getSource().typeHolder().unwrapKey()
                            .map(key -> protectedIds.contains(key.location())).orElse(false)) event.setCanceled(true);
                });
    }
}
