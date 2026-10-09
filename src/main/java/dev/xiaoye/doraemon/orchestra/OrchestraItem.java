package dev.xiaoye.doraemon.orchestra;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.Vec3;

public final class OrchestraItem extends Item {
    public OrchestraItem() { super(new Properties().stacksTo(1)); }

    @Override public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level)) return InteractionResult.SUCCESS;
        if (context.getPlayer() == null) return InteractionResult.PASS;
        BlockPos pos = context.getClickedPos().relative(context.getClickedFace());
        Vec3 spot = Vec3.atBottomCenterOf(pos);
        OrchestraEntity entity = GadgetRegistry.ORCHESTRA_ENTITY.get().create(level);
        if (entity == null) return InteractionResult.FAIL;
        entity.setPos(spot);
        entity.setYRot(context.getPlayer().getYRot());
        entity.setOwner(context.getPlayer().getUUID());
        if (context.getItemInHand().hasTag()) entity.loadConfiguration(context.getItemInHand().getTag().getCompound("Orchestra"));
        if (!level.noCollision(entity)) return InteractionResult.FAIL;
        OrchestraLedger.get(level.getServer()).register(entity);
        if (!level.addFreshEntity(entity)) {
            OrchestraLedger.get(level.getServer()).retire(entity.getUUID());
            return InteractionResult.FAIL;
        }
        if (!context.getPlayer().getAbilities().instabuild) context.getItemInHand().shrink(1);
        return InteractionResult.CONSUME;
    }
}
