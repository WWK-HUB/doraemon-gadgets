package dev.xiaoye.doraemon.mixin;

import net.minecraft.world.entity.monster.Creeper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** 读取/重置苦力怕的引信计时，休克时用它安全中止引爆。 */
@Mixin(Creeper.class)
public interface ShockCreeperAccessor {
    @Accessor("swell")
    int doraemon$swell();

    @Accessor("swell")
    void doraemon$setSwell(int swell);
}
