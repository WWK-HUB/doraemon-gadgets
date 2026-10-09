package dev.xiaoye.doraemon.compat.adapter;

import dev.xiaoye.doraemon.compat.EnvironmentCompatAdapter;
import net.minecraft.world.effect.MobEffect;
import toughasnails.api.temperature.TemperatureHelper;
import toughasnails.api.temperature.TemperatureLevel;

public final class ToughAsNailsAdapter implements EnvironmentCompatAdapter {
    @Override public void initialize(MobEffect adaptation) {
        EnvironmentCompatAdapter.protectDamageTypes(adaptation,"toughasnails:hyperthermia");
        TemperatureHelper.registerPlayerTemperatureModifier((player, temperature) ->
                player.hasEffect(adaptation) ? TemperatureLevel.NEUTRAL : temperature);
    }
}
