package dev.xiaoye.doraemon.compat;

import net.minecraft.world.entity.LivingEntity;
import dev.xiaoye.doraemon.equipment.GadgetEquipment;
import java.util.List;

public interface EquipmentCompatAdapter {
    void initialize();
    List<GadgetEquipment.Equipped> equipped(LivingEntity entity);
}
