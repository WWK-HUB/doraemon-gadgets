package dev.xiaoye.doraemon.anywheredoor;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import java.util.List;

public final class AnywhereDoorItem extends BlockItem {
    public AnywhereDoorItem(Block block) { super(block, new Properties().stacksTo(1)); }
    // BlockEntityTag is deliberately ignored: items may carry only a waypoint ID.
    @Override protected boolean updateCustomBlockEntityTag(net.minecraft.core.BlockPos pos, Level level,
            net.minecraft.world.entity.player.Player player, ItemStack stack, net.minecraft.world.level.block.state.BlockState state) { return false; }
    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.literal("对地放置；Shift + 右键配置；连接后走入或右键传送"));
        if (stack.hasTag() && stack.getTag().hasUUID(AnywhereDoorBlockEntity.BINDING))
            lines.add(Component.literal("已保存路径点绑定；放置后查看可用状态"));
    }
}
