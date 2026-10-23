package dev.xiaoye.doraemon.momotaro;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import java.util.List;

/**
 * 桃太郎饭团：耐久型道具（16 次，不可叠加）。
 * 右键生物喂食驯服；右键空中投掷（命中生物同样驯服）；
 * 已驯服的生物主人可空手右键骑乘、空手 Shift+右键切换跟随/停留。
 */
public final class MomotaroDumplingItem extends Item {
    public MomotaroDumplingItem() { super(new Item.Properties().stacksTo(1).durability(MomotaroTuning.MAX_USES)); }

    @Override
    public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
        // 只在主手处理；副手保持 PASS 让物品组自然运行
        if (hand != InteractionHand.MAIN_HAND) return InteractionResult.PASS;
        if (!MomotaroRules.canBeAffected(target)) return InteractionResult.PASS;
        // 客户端返回 SUCCESS：停止客户端侧其他右键逻辑，等待服务端裁决
        if (!(player.level() instanceof ServerLevel level)) return InteractionResult.SUCCESS;

        MomotaroInteractions.TameResult result = MomotaroInteractions.apply(level, player, target);
        // 直接喂食自己的宠物只是打招呼，不消耗；喂下别人的宠物或新驯服才算一次使用
        if (result == MomotaroInteractions.TameResult.NEW_TAME
                || result == MomotaroInteractions.TameResult.OTHER_OWNER) {
            dev.xiaoye.doraemon.equipment.GadgetDurability.use(stack, player, 1, p -> p.broadcastBreakEvent(hand));
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.SNOWBALL_THROW, SoundSource.NEUTRAL, 0.5F,
                0.5F / (player.getRandom().nextFloat() * 0.4F + 0.8F));
        if (level instanceof ServerLevel server) {
            MomotaroDumplingProjectile ball = new MomotaroDumplingProjectile(level, player);
            ball.setItem(stack.copy());   // 与原版雪球一致：客户端用真实物品贴图渲染
            ball.shootFromRotation(player, player.getXRot(), player.getYRot(), 0.0F,
                    MomotaroTuning.THROW_VELOCITY, 1.0F);
            server.addFreshEntity(ball);
            // 投掷固定消耗 1 点耐久；创造模式由 hurtAndBreak 自动豁免
            dev.xiaoye.doraemon.equipment.GadgetDurability.use(stack, player, 1, p -> p.broadcastBreakEvent(hand));
        }
        return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.doraemon_gadgets.momotaro_dumpling"));
        lines.add(Component.translatable("tooltip.doraemon_gadgets.momotaro_dumpling.use"));
        lines.add(Component.translatable("tooltip.doraemon_gadgets.momotaro_dumpling.ride"));
    }
}
