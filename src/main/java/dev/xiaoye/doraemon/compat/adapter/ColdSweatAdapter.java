package dev.xiaoye.doraemon.compat.adapter;

import com.momosoftworks.coldsweat.api.event.common.temperautre.TemperatureChangedEvent;
import com.momosoftworks.coldsweat.api.util.Temperature;
import dev.xiaoye.doraemon.compat.EnvironmentCompatAdapter;
import net.minecraft.world.effect.MobEffect;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.EventPriority;

/** Cold Sweat keeps ownership of all temperatures and modifiers. */
public final class ColdSweatAdapter implements EnvironmentCompatAdapter {
    @Override public void initialize(MobEffect adaptation) {
        EnvironmentCompatAdapter.protectDamageTypes(adaptation,"cold_sweat:cold","cold_sweat:hot","cold_sweat:cold_scaling","cold_sweat:hot_scaling");
        MinecraftForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, TemperatureChangedEvent.class, event -> {
            if (!event.getEntity().hasEffect(adaptation)) return;
            Temperature.Trait trait = event.getTrait();
            if (trait == Temperature.Trait.COLD_RESISTANCE || trait == Temperature.Trait.HEAT_RESISTANCE
                    || trait == Temperature.Trait.COLD_DAMPENING || trait == Temperature.Trait.HEAT_DAMPENING)
                event.setTemperature(1);
            // Keep existing exposure and permit recovery; prevent a greater core deviation.
            else if (trait == Temperature.Trait.CORE && Math.abs(event.getTemperature()) > Math.abs(event.getOldTemperature()))
                event.setTemperature(event.getOldTemperature());
        });
    }
}
