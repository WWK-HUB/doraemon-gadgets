package dev.xiaoye.doraemon.shockgun;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;

/** 休克枪的实体类型标签。 */
public final class ShockTags {
    /** 完全免疫休克控制的实体（Boss、特殊 AI 等）。显式免疫优先。 */
    public static final TagKey<EntityType<?>> IMMUNE = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "shock_gun_immune"));
    /** 非 Mob / Player 的特殊 LivingEntity 需显式允许；不能覆盖免疫标签。 */
    public static final TagKey<EntityType<?>> ALLOWED = TagKey.create(Registries.ENTITY_TYPE,
            ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, "shock_gun_allowed"));

    public static boolean isImmune(EntityType<?> type) {
        return inTag(type, IMMUNE);
    }

    public static boolean isAllowed(EntityType<?> type) {
        return inTag(type, ALLOWED);
    }

    private static boolean inTag(EntityType<?> type, TagKey<EntityType<?>> tag) {
        if (type == null) {
            return false;
        }
        return BuiltInRegistries.ENTITY_TYPE.getResourceKey(type)
                .flatMap(key -> BuiltInRegistries.ENTITY_TYPE.getHolder(key))
                .map(holder -> holder.is(tag))
                .orElse(false);
    }

    private ShockTags() {
    }
}
