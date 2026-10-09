package dev.xiaoye.doraemon.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.registries.ForgeRegistries;

public final class CompatRules {
    /** Empty allow tags permit ordinary content; deny tags always win. */
    public static boolean entityAllowed(EntityType<?> type, TagKey<EntityType<?>> allow, TagKey<EntityType<?>> deny) {
        return !type.is(deny) && (ForgeRegistries.ENTITY_TYPES.tags().getTag(allow).isEmpty() || type.is(allow));
    }
    public static boolean blockAllowed(BlockState state, TagKey<Block> allow, TagKey<Block> deny) {
        return !state.is(deny) && (ForgeRegistries.BLOCKS.tags().getTag(allow).isEmpty() || state.is(allow));
    }
    public static boolean mayAccess(ServerPlayer player, ServerLevel level, BlockPos pos, CompatAccessEvent.Action action) {
        return player.isAlive() && !player.isSpectator() && level.mayInteract(player, pos)
                && !MinecraftForge.EVENT_BUS.post(new CompatAccessEvent(player, level, pos, action));
    }
    private CompatRules() {}
}
