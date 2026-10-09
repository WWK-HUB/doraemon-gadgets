package dev.xiaoye.doraemon.test.compat;

import dev.xiaoye.doraemon.adaptationlight.EnvironmentalAdaptation;
import dev.xiaoye.doraemon.test.CompatGameTests;
import net.minecraft.gametest.framework.GameTestHelper;
import toughasnails.api.temperature.TemperatureHelper;
import toughasnails.api.temperature.TemperatureLevel;

public final class ToughAsNailsCompatTest {
    public static void verify(GameTestHelper h) {
        var p=CompatGameTests.player(h);
        // A native API modifier supplies an unambiguous hot environment for this player.
        TemperatureHelper.registerPositionalTemperatureModifier((level,pos,temperature) -> level==p.level() && pos.equals(p.blockPosition()) ? TemperatureLevel.HOT : temperature);
        var data=TemperatureHelper.getTemperatureData(p);
        toughasnails.temperature.TemperatureHandler.onPlayerTick(p);
        h.assertTrue(data.getTargetLevel()==TemperatureLevel.HOT,"Hot fixture did not reach native API");
        EnvironmentalAdaptation.apply(p);
        var damageKey=net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DAMAGE_TYPE,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("toughasnails","hyperthermia"));
        var damage=new net.minecraft.world.damagesource.DamageSource(h.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.DAMAGE_TYPE).getHolderOrThrow(damageKey));
        h.assertTrue(net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingAttackEvent(p,damage,2)),"Hyperthermia damage not protected");
        toughasnails.temperature.TemperatureHandler.onPlayerTick(p);
        h.assertTrue(data.getTargetLevel()==TemperatureLevel.NEUTRAL,"Adapted target temperature was not neutral");
        p.removeEffect(EnvironmentalAdaptation.effect());
        h.assertTrue(!net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingAttackEvent(p,damage,2)),"Hyperthermia damage did not resume");
        toughasnails.temperature.TemperatureHandler.onPlayerTick(p);
        h.assertTrue(data.getTargetLevel()==TemperatureLevel.HOT,"Native heat did not resume");
    }
    private ToughAsNailsCompatTest() {}
}
