package dev.xiaoye.doraemon.gravitypaint;

import dev.xiaoye.doraemon.network.GravityPaintNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.joml.Vector3f;
import java.util.List;

/**
 * 重力油漆：一次只处理一个方块面，每刷一个面消耗 1 点耐久。
 * 油漆数据存在世界存档里，物品本身不保存任何位置信息。
 */
public final class GravityPaintItem extends Item {
    /** 油漆粒子：品红。 */
    private static final ParticleOptions PAINT_PARTICLE = new DustParticleOptions(new Vector3f(1.0F, 0.0F, 1.0F), 1.0F);
    /** 清除粒子：浅灰。 */
    private static final ParticleOptions CLEAR_PARTICLE = new DustParticleOptions(new Vector3f(0.85F, 0.85F, 0.9F), 1.0F);

    public GravityPaintItem() {
        super(new Properties().stacksTo(1).durability(GravityPaintTuning.MAX_DURABILITY));
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        Direction face = context.getClickedFace();
        BlockPos pos = context.getClickedPos();
        if (!(context.getPlayer() instanceof ServerPlayer player)) {
            // 客户端只给即时反馈，真正的改动由服务端裁决。
            boolean known = GravityPaintRules.isPainted(context.getLevel(), pos, face);
            if (context.getPlayer() != null && context.getPlayer().isShiftKeyDown() && !known) return InteractionResult.PASS;
            return InteractionResult.SUCCESS;
        }
        ServerLevel level = player.serverLevel();
        boolean painted = GravityPaintRules.isPainted(level, pos, face);
        if (player.isShiftKeyDown()) {
            // Shift + 右键已刷表面：清除这一面（不影响同一方块的其他面）。
            if (!painted) return InteractionResult.PASS;
            if (!mayEdit(player, pos)) return InteractionResult.FAIL;
            GravityPaintData data = GravityPaintData.get(level);
            data.setFace(pos, face, false);
            GravityPaintNetwork.paintUpdate(level, pos, data.mask(pos));
            feedback(level, pos, face, SoundEvents.HONEY_BLOCK_BREAK, CLEAR_PARTICLE);
            return InteractionResult.SUCCESS;
        }
        if (painted) return InteractionResult.SUCCESS;
        if (!mayEdit(player, pos) || !GravityPaintRules.canPaint(level, pos, face)) {
            player.displayClientMessage(Component.translatable("message.doraemon_gadgets.gravity_paint.unsupported"), true);
            return InteractionResult.FAIL;
        }
        GravityPaintData data = GravityPaintData.get(level);
        if (!data.matchesBlock(pos, level.getBlockState(pos))) data.clearBlock(pos);
        data.setFace(pos, face, true, level.getBlockState(pos));
        GravityPaintNetwork.paintUpdate(level, pos, data.mask(pos));
        feedback(level, pos, face, SoundEvents.HONEYCOMB_WAX_ON, PAINT_PARTICLE);
        ItemStack stack = context.getItemInHand();
        // 创造模式由 hurtAndBreak 自动豁免，与其他耐久道具一致。
        dev.xiaoye.doraemon.equipment.GadgetDurability.use(stack, player, 1, broken -> broken.broadcastBreakEvent(context.getHand()));
        return InteractionResult.SUCCESS;
    }

    private static boolean mayEdit(ServerPlayer player, BlockPos pos) {
        return player.mayBuild() && dev.xiaoye.doraemon.compat.CompatRules.mayAccess(player,player.serverLevel(),pos,
                dev.xiaoye.doraemon.compat.CompatAccessEvent.Action.PAINT);
    }

    /** 刷漆 / 清除的轻量反馈：一次贴合表面的音效与少量油漆粒子。 */
    private static void feedback(ServerLevel level, BlockPos pos, Direction face, SoundEvent sound, ParticleOptions particle) {
        level.playSound(null, pos, sound, SoundSource.BLOCKS, 0.7F, 1.0F);
        var normal = face.getNormal();
        level.sendParticles(particle,
                pos.getX() + 0.5D + normal.getX() * 0.55D,
                pos.getY() + 0.5D + normal.getY() * 0.55D,
                pos.getZ() + 0.5D + normal.getZ() * 0.55D,
                10,
                Math.abs(normal.getX()) > 0 ? 0.25D : 0.5D,
                Math.abs(normal.getY()) > 0 ? 0.25D : 0.5D,
                Math.abs(normal.getZ()) > 0 ? 0.25D : 0.5D,
                0.0D);
    }

    @Override public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.doraemon_gadgets.gravity_paint"));
        lines.add(Component.translatable("tooltip.doraemon_gadgets.gravity_paint.paint"));
        lines.add(Component.translatable("tooltip.doraemon_gadgets.gravity_paint.clear"));
    }
}
