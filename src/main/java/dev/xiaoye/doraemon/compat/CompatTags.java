package dev.xiaoye.doraemon.compat;

import dev.xiaoye.doraemon.DoraemonGadgets;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.effect.MobEffect;

public final class CompatTags {
    public static final TagKey<EntityType<?>> BIND_ALLOWED = entity("momotaro_bind_allowed");
    public static final TagKey<EntityType<?>> BIND_DENIED = entity("momotaro_bind_denied");
    public static final TagKey<EntityType<?>> RIDE_ALLOWED = entity("momotaro_ride_allowed");
    public static final TagKey<EntityType<?>> RIDE_DENIED = entity("momotaro_ride_denied");
    public static final TagKey<EntityType<?>> NATIVE_RIDING = entity("momotaro_native_riding");
    public static final TagKey<EntityType<?>> RETRIEVAL_ENTITY_DENIED = entity("retrieval_entity_denied");
    public static final TagKey<EntityType<?>> SCALE_DENIED = entity("scale_denied");
    public static final TagKey<Block> STORAGE_ALLOWED = block("retrieval_storage_allowed");
    public static final TagKey<Block> STORAGE_DENIED = block("retrieval_storage_denied");
    public static final TagKey<Block> RETRIEVAL_DENIED = block("retrieval_block_denied");
    public static final TagKey<Block> IMPENETRABLE = block("impenetrable");
    public static final TagKey<Block> PAINT_ALLOWED = block("gravity_paint_allowed");
    public static final TagKey<Block> PAINT_DENIED = block("gravity_paint_denied");
    public static final TagKey<Block> UNSAFE_DESTINATION = block("unsafe_destination");
    public static final TagKey<DamageType> ENVIRONMENT_DAMAGE = TagKey.create(Registries.DAMAGE_TYPE, id("environmental_damage"));
    public static final TagKey<EntityType<?>> ORCHESTRA_TARGETS = entity("orchestra_buff_targets");
    public static final TagKey<MobEffect> ORCHESTRA_EFFECTS = TagKey.create(Registries.MOB_EFFECT, id("orchestra_extra_effects"));

    private static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(DoraemonGadgets.MOD_ID, path); }
    private static TagKey<EntityType<?>> entity(String path) { return TagKey.create(Registries.ENTITY_TYPE, id(path)); }
    private static TagKey<Block> block(String path) { return TagKey.create(Registries.BLOCK, id(path)); }
    private CompatTags() {}
}
