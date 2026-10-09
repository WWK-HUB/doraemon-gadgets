package dev.xiaoye.doraemon.test.compat;

import com.momosoftworks.coldsweat.api.event.common.temperautre.TemperatureChangedEvent;
import com.momosoftworks.coldsweat.api.util.Temperature;
import dev.xiaoye.doraemon.adaptationlight.EnvironmentalAdaptation;
import dev.xiaoye.doraemon.test.CompatGameTests;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.common.MinecraftForge;

public final class ColdSweatCompatTest {
    public static void verify(GameTestHelper h) {
        var p=CompatGameTests.player(h);
        Temperature.set(p,Temperature.Trait.CORE,20);
        var ordinary=new TemperatureChangedEvent(p,Temperature.Trait.CORE,20,30);
        MinecraftForge.EVENT_BUS.post(ordinary);
        h.assertTrue(ordinary.getTemperature()==30,"Unadapted temperature changed");
        EnvironmentalAdaptation.apply(p);
        var damageKey=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("cold_sweat","hot"));
        var damage=new net.minecraft.world.damagesource.DamageSource(h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolderOrThrow(damageKey));
        h.assertTrue(MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingAttackEvent(p,damage,2)),"Cold Sweat heat damage not protected");
        Temperature.set(p,Temperature.Trait.CORE,30);
        h.assertTrue(Temperature.get(p,Temperature.Trait.CORE)==20,"Native core data was not protected");
        var protectedCore=new TemperatureChangedEvent(p,Temperature.Trait.CORE,20,30);
        MinecraftForge.EVENT_BUS.post(protectedCore);
        h.assertTrue(protectedCore.getTemperature()==20,"Core exposure not suppressed");
        var recovery=new TemperatureChangedEvent(p,Temperature.Trait.CORE,20,10);
        MinecraftForge.EVENT_BUS.post(recovery);
        h.assertTrue(recovery.getTemperature()==10,"Temperature recovery blocked");
        var resistance=new TemperatureChangedEvent(p,Temperature.Trait.HEAT_RESISTANCE,0,0);
        MinecraftForge.EVENT_BUS.post(resistance);
        h.assertTrue(resistance.getTemperature()==1,"Heat resistance not provided");
        p.removeEffect(EnvironmentalAdaptation.effect());
        h.assertTrue(!MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingAttackEvent(p,damage,2)),"Heat damage did not resume");
        Temperature.set(p,Temperature.Trait.CORE,30);
        h.assertTrue(Temperature.get(p,Temperature.Trait.CORE)==30,"Native core update did not resume");
        var expired=new TemperatureChangedEvent(p,Temperature.Trait.CORE,-20,-30);
        MinecraftForge.EVENT_BUS.post(expired);
        h.assertTrue(expired.getTemperature()==-30,"Temperature did not resume after expiry");
    }
    private ColdSweatCompatTest() {}
}
