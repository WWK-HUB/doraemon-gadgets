package dev.xiaoye.doraemon.throughring;

import net.minecraft.nbt.Tag;
import net.minecraft.world.item.ItemStack;

/** Minecraft 1.20.1 ItemStack NBT; absent legacy values mean the original 16-block limit. */
public final class RingSettings {
    public static final String DEPTH_KEY="doraemon_gadgets:penetration_depth";
    public static int clamp(int depth) {return Math.max(TunnelTuning.AUTO_PENETRATION_DEPTH,Math.min(TunnelTuning.MAX_PENETRATION_DEPTH,depth));}
    public static int depth(ItemStack stack) {
        var tag=stack.getTag();
        return tag!=null&&tag.contains(DEPTH_KEY,Tag.TAG_INT)?clamp(tag.getInt(DEPTH_KEY)):TunnelTuning.DEFAULT_PENETRATION_DEPTH;
    }
    public static int searchLimit(ItemStack stack) {
        int value=depth(stack);return value==TunnelTuning.AUTO_PENETRATION_DEPTH?TunnelTuning.MAX_PENETRATION_DEPTH:value;
    }
    public static void setDepth(ItemStack stack,int depth) {stack.getOrCreateTag().putInt(DEPTH_KEY,clamp(depth));}
    private RingSettings() {}
}
