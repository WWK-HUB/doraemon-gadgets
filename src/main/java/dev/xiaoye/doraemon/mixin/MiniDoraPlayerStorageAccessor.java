package dev.xiaoye.doraemon.mixin;

import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.PlayerDataStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Uses Minecraft's atomic player-file replacement for each robot inventory transaction. */
@Mixin(MinecraftServer.class)
public interface MiniDoraPlayerStorageAccessor {
    @Accessor("playerDataStorage") PlayerDataStorage doraemon$miniPlayerStorage();
}
