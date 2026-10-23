package dev.xiaoye.doraemon.throughring;

import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.*;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.network.chat.Component;
import java.util.List;

public final class ThroughRingItem extends Item {
    public ThroughRingItem() {super(new Properties().durability(dev.xiaoye.doraemon.equipment.GadgetDurability.RING_DURABILITY));}
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand) {
        if(!player.isShiftKeyDown())return InteractionResultHolder.pass(player.getItemInHand(hand));
        if(player instanceof ServerPlayer p)RingConfigService.open(p,hand);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),level.isClientSide);
    }
    @Override public InteractionResult useOn(UseOnContext c) {
        if(c.getPlayer()!=null&&c.getPlayer().isShiftKeyDown()) {
            if(c.getPlayer() instanceof ServerPlayer p)RingConfigService.open(p,c.getHand());
            return InteractionResult.sidedSuccess(c.getLevel().isClientSide);
        }
        if(c.getLevel().isClientSide)return InteractionResult.SUCCESS;
        if(!(c.getPlayer() instanceof ServerPlayer p))return InteractionResult.FAIL;
        Direction face=c.getClickedFace();
        if(face==Direction.DOWN) {TunnelService.tell(p,"placement");return InteractionResult.FAIL;}
        if(!p.mayBuild()||!c.getLevel().mayInteract(p,c.getClickedPos()))return InteractionResult.FAIL;
        Vec3 center=Vec3.atCenterOf(c.getClickedPos()).add(Vec3.atLowerCornerOf(face.getNormal()).scale(.5));
        var entry=new TunnelEnd(center,face);
        var result=TunnelService.place(p,entry,c.getItemInHand());
        if(result!=null) {c.getItemInHand().shrink(1);return InteractionResult.CONSUME;}
        return InteractionResult.FAIL;
    }
    @Override public void appendHoverText(ItemStack stack,Level level,List<Component> tooltip,TooltipFlag flag) {
        int depth=RingSettings.depth(stack);
        tooltip.add(Component.translatable(depth==TunnelTuning.AUTO_PENETRATION_DEPTH?"tooltip.doraemon_gadgets.ring.auto":"tooltip.doraemon_gadgets.ring.depth",depth));
        tooltip.add(Component.translatable("tooltip.doraemon_gadgets.ring.configure"));
        tooltip.add(Component.translatable("tooltip.doraemon_gadgets.ring_durability"));
    }
}
