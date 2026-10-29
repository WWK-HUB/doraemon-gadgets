package dev.xiaoye.doraemon.minidora;

import dev.xiaoye.doraemon.compat.*;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.*;
import java.util.*;

public final class MiniDoraItem extends Item {
    public MiniDoraItem(){super(new Properties().stacksTo(1).fireResistant());}
    public static ItemStack colored(DyeColor color){var stack=new ItemStack(dev.xiaoye.doraemon.registry.GadgetRegistry.MINI_DORA.get());var n=stack.getOrCreateTagElement(MiniDoraData.KEY);n.putInt("Color",color.getId());n.putInt("Energy",MiniDoraTuning.CAPACITY);return stack;}
    public static CompoundTag state(ItemStack stack){return stack.hasTag()?stack.getTag().getCompound(MiniDoraData.KEY):new CompoundTag();}
    public static int color(ItemStack stack){var n=state(stack);return n.contains("Color")?Math.max(0,Math.min(15,n.getInt("Color"))):DyeColor.RED.getId();}
    public static int energy(ItemStack stack){var n=state(stack);return n.contains("Energy")?Math.max(0,Math.min(1000,n.getInt("Energy"))):1000;}
    public static UUID id(ItemStack stack){var n=state(stack);return n.hasUUID("Id")?n.getUUID("Id"):null;}
    public static void tell(Player player,String key,Object...args){player.displayClientMessage(Component.translatable("mini_dora."+key,args),true);}
    public static boolean permission(ServerPlayer player,ServerLevel level,BlockPos pos,CompatAccessEvent.Action action){
        return player.isAlive()&&!player.isSpectator()&&level.hasChunkAt(pos)&&CompatRules.mayAccess(player,level,pos,action);
    }
    public static MiniDoraData.Robot carried(ServerPlayer player,ItemStack item){
        UUID id=id(item);if(id==null)return null;var data=MiniDoraData.get(player.server);var r=data.find(id);var tag=state(item);
        return r!=null&&r.phase==MiniDoraData.Phase.ITEM&&r.owner.equals(player.getUUID())&&tag.hasUUID("Credential")
                &&tag.getUUID("Credential").equals(r.credential)&&r.available()?r:null;
    }
    private static MiniDoraData.Robot bind(ServerPlayer player,ItemStack item){
        var data=MiniDoraData.get(player.server);if(!data.actorReady(player.getUUID()))return null;
        if(id(item)!=null)return carried(player,item);
        var n=state(item);if(n.hasUUID("Owner")&&!n.getUUID("Owner").equals(player.getUUID()))return null;
        var robot=data.fresh(UUID.randomUUID());robot.owner=player.getUUID();robot.color=color(item);robot.energy=energy(item);
        robot.original=item.copyWithCount(1);robot.original.removeTagKey(MiniDoraData.KEY);
        if(n.contains("Pocket",Tag.TAG_LIST))robot.pocket.load(n.getList("Pocket",Tag.TAG_COMPOUND));return robot;
    }
    /** One robot transaction also saves the player's full native inventory and crash-recoverable cursor. */
    public static boolean transaction(ServerPlayer player,MiniDoraData.Robot robot,CompoundTag before,Runnable mutation){
        var data=MiniDoraData.get(player.server);if(!robot.available()||!data.actorReady(player.getUUID()))return false;
        ListTag inventory=player.getInventory().save(new ListTag());var persistent=player.getPersistentData().copy();
        var menu=player.containerMenu;ItemStack cursor=menu.getCarried().copy();robot.busy=true;
        Runnable rollback=()->{
            if(before.getBoolean("Absent"))data.robots.remove(robot.id);else robot.load(before);
            player.getInventory().load(inventory);menu.setCarried(cursor);
            for(String key:new String[]{MiniDoraData.RECEIPT,MiniDoraData.CURSOR,MiniDoraCrafting.GRID}){
                if(persistent.contains(key))player.getPersistentData().put(key,persistent.get(key).copy());else player.getPersistentData().remove(key);
            }
        };
        try{
            mutation.run();
            var previous=before.copy();previous.remove("Revision");var after=robot.save();after.remove("Revision");
            if(previous.equals(after)&&inventory.equals(player.getInventory().save(new ListTag()))&&ItemStack.matches(cursor,menu.getCarried()))return true;
            robot.changed();
            if(menu instanceof MiniDoraMenu)player.getPersistentData().put(MiniDoraData.CURSOR,menu.getCarried().save(new CompoundTag()));
            data.prepare(robot,before,player);data.commit(robot,player);return true;
        }catch(Rejected denied){
            if(robot.pending!=null)throw denied;
            rollback.run();return false;
        }catch(RuntimeException failure){
            if(robot.pending==null)rollback.run();throw failure;
        }finally{robot.busy=false;}
    }
    public static boolean change(ServerPlayer player,MiniDoraData.Robot robot,Runnable mutation){return transaction(player,robot,robot.save(),mutation);}
    private static final class Rejected extends RuntimeException{}
    @Override public InteractionResult useOn(UseOnContext use){
        var p=use.getPlayer();if(p==null||use.getClickedFace()!=Direction.UP||!p.isAlive()||p.isSpectator())return InteractionResult.FAIL;
        if(use.getLevel().isClientSide)return InteractionResult.SUCCESS;
        var player=(ServerPlayer)p;var level=player.serverLevel();var item=use.getItemInHand();
        if(!item.is(this)||item.getCount()!=1||player.containerMenu!=player.inventoryMenu)return InteractionResult.FAIL;
        var at=use.getClickedPos().above();
        if(!player.mayBuild()||!permission(player,level,at,CompatAccessEvent.Action.MINI_DORA)||!MiniDoraEntity.safeSpot(level,at,null)){
            tell(player,"placement_blocked");return InteractionResult.FAIL;
        }
        var data=MiniDoraData.get(player.server);
        if(!data.actorReady(player.getUUID())){tell(player,"locked");return InteractionResult.FAIL;}
        if(data.deployed(player.getUUID())>=3){tell(player,"limit");return InteractionResult.FAIL;}
        boolean fresh=id(item)==null;var robot=bind(player,item);
        if(robot==null){tell(player,"locked");return InteractionResult.FAIL;}
        CompoundTag before=fresh?new CompoundTag():robot.save();if(fresh)before.putBoolean("Absent",true);
        var entity=new MiniDoraEntity(GadgetRegistry.MINI_DORA_ENTITY.get(),level);ItemStack original=item.copy();
        boolean success=transaction(player,robot,before,()->{
            robot.phase=MiniDoraData.Phase.DEPLOYED;robot.credential=UUID.randomUUID();robot.entity=UUID.randomUUID();robot.dimension=level.dimension().location();
            robot.position=at;robot.safe=at;robot.stay=at;robot.follow=true;
            robot.original=item.copyWithCount(1);robot.original.removeTagKey(MiniDoraData.KEY);
            entity.assign(robot);entity.setPos(at.getX()+.5,at.getY(),at.getZ()+.5);entity.setYRot(player.getYRot());
            // Transfer the hand first. Join/spawn callbacks cannot observe an unconsumed summoning item.
            item.shrink(1);
            if(!level.addFreshEntity(entity)||entity.isRemoved()||!player.getItemInHand(use.getHand()).isEmpty())throw new Rejected();
        });
        if(!success){entity.retire();if(!ItemStack.matches(player.getItemInHand(use.getHand()),original))player.setItemInHand(use.getHand(),original);tell(player,"placement_blocked");return InteractionResult.FAIL;}
        entity.refresh();player.getInventory().setChanged();player.inventoryMenu.broadcastChanges();
        level.playSound(null,at,SoundEvents.AMETHYST_BLOCK_CHIME,SoundSource.NEUTRAL,.5F,1.6F);return InteractionResult.CONSUME;
    }
    public static boolean recover(ServerPlayer owner,MiniDoraData.Robot robot){
        var data=MiniDoraData.get(owner.server);
        if(robot==null||!owner.getUUID().equals(robot.owner)||!robot.available()||!data.actorReady(owner.getUUID())){tell(owner,"locked");return false;}
        if(robot.phase==MiniDoraData.Phase.ITEM){tell(owner,"already_packed");return false;}
        if(owner.containerMenu instanceof MiniDoraMenu)owner.closeContainer();
        int destination=owner.getInventory().getFreeSlot();
        var oldLevel=owner.server.getLevel(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.DIMENSION,robot.dimension));
        var old=oldLevel==null?null:oldLevel.getEntity(robot.entity);
        boolean success=change(owner,robot,()->{
            robot.credential=UUID.randomUUID();robot.phase=destination<0?MiniDoraData.Phase.QUEUED:MiniDoraData.Phase.ITEM;
            if(destination>=0)owner.getInventory().setItem(destination,robot.item());
        });
        if(success){if(old instanceof MiniDoraEntity mini)mini.retire();owner.inventoryMenu.broadcastChanges();tell(owner,destination<0?"queued":"recovered");}return success;
    }
    public static boolean modify(ServerPlayer player,MiniDoraData.Robot robot,ItemStack ingredient){
        if(robot==null||!robot.owner.equals(player.getUUID())||!robot.available())return false;
        if(ingredient.is(Items.IRON_INGOT)&&robot.shutdown)return change(player,robot,()->{robot.shutdown=false;robot.health=20;ingredient.shrink(1);});
        return false;
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player p,InteractionHand hand){
        var item=p.getItemInHand(hand);
        if(level.isClientSide)return InteractionResultHolder.success(item);
        // Color and energy are changed only by the maintenance recipes. Iron repair remains an interaction.
        if(hand==InteractionHand.MAIN_HAND&&p instanceof ServerPlayer player&&player.getOffhandItem().is(Items.IRON_INGOT)){
            var r=carried(player,item);
            if(r!=null&&r.shutdown){
                if(!permission(player,player.serverLevel(),player.blockPosition(),CompatAccessEvent.Action.MINI_DORA))return InteractionResultHolder.fail(item);
                change(player,r,()->{r.original=item.copyWithCount(1);r.original.removeTagKey(MiniDoraData.KEY);r.shutdown=false;r.health=20;player.getOffhandItem().shrink(1);r.credential=UUID.randomUUID();player.setItemInHand(hand,r.item());});
                player.inventoryMenu.broadcastChanges();return InteractionResultHolder.consume(player.getMainHandItem());
            }
        }
        tell(p,"item_use");return InteractionResultHolder.consume(item);
    }
    @Override public void initializeClient(java.util.function.Consumer<net.minecraftforge.client.extensions.common.IClientItemExtensions> consumer){consumer.accept(dev.xiaoye.doraemon.client.minidora.MiniDoraItemRenderer.extensions());}
    @Override public void appendHoverText(ItemStack stack,Level level,List<Component> lines,TooltipFlag flag){
        lines.add(Component.translatable("mini_dora.energy",energy(stack)));lines.add(Component.translatable("mini_dora.item_use"));
        var n=state(stack);if(n.hasUUID("Id"))lines.add(Component.literal(n.getUUID("Id").toString().substring(0,8)));
    }
}
