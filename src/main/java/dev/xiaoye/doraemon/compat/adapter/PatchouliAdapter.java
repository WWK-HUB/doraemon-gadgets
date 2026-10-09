package dev.xiaoye.doraemon.compat.adapter;

import dev.xiaoye.doraemon.encyclopedia.EncyclopediaItem;
import net.minecraft.server.level.ServerPlayer;
import vazkii.patchouli.api.PatchouliAPI;

/** Reached only after the optional dependency is present. */
public final class PatchouliAdapter {
    public static void open(ServerPlayer player) { PatchouliAPI.get().openBookGUI(player, EncyclopediaItem.BOOK); }
    public PatchouliAdapter() {}
}
