package dev.xiaoye.doraemon.mixin;

import dev.xiaoye.doraemon.timecloth.TimeClothChanges;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.animal.Animal;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Feeding or another standard age change must not bypass a cloth-preserved breeding wait. */
@Mixin(AgeableMob.class)
public abstract class TimeClothAgeMixin {
    @ModifyVariable(method="setAge", at=@At("HEAD"), argsOnly=true)
    private int doraemon$restoreBreedingWait(int age) {
        if ((Object)this instanceof Animal animal && !animal.level().isClientSide && age >= 0) {
            var data = animal.getPersistentData();
            if (data.contains(TimeClothChanges.BREEDING)) {
                age = Math.max(age, data.getInt(TimeClothChanges.BREEDING));
                data.remove(TimeClothChanges.BREEDING);
            }
        }
        return age;
    }
}
