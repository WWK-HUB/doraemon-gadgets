package dev.xiaoye.doraemon.compat;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.Cancelable;
import net.minecraftforge.eventbus.api.Event;

/** Permission extension for remote actions, whose target level may differ from the player's level.
 * Cancel to deny. This event never grants a permission rejected by Minecraft or a native API.
 */
@Cancelable
public final class CompatAccessEvent extends Event {
    public enum Action { STORAGE, RETRIEVE_ENTITY, TAME, TUNNEL, PAINT, TELEPORT }
    private final ServerPlayer player;
    private final ServerLevel level;
    private final BlockPos pos;
    private final Action action;
    public CompatAccessEvent(ServerPlayer player, ServerLevel level, BlockPos pos, Action action) {
        this.player = player; this.level = level; this.pos = pos.immutable(); this.action = action;
    }
    public ServerPlayer getPlayer() { return player; }
    public ServerLevel getLevel() { return level; }
    public BlockPos getPos() { return pos; }
    public Action getAction() { return action; }
}
