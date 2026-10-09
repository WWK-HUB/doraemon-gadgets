package dev.xiaoye.doraemon.compat;

import net.minecraft.world.entity.LivingEntity;

public interface EquipmentCompatAdapter {
    void initialize();
    boolean hasTakeCopter(LivingEntity entity);
}
