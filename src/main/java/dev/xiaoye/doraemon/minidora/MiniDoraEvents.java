package dev.xiaoye.doraemon.minidora;

import dev.xiaoye.doraemon.DoraemonGadgets;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.*;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid=DoraemonGadgets.MOD_ID)
public final class MiniDoraEvents {
    public static boolean fits(ServerPlayer player,ItemStack item){
        int left=item.getCount();for(var slot:player.getInventory().items){
            if(slot.isEmpty())left-=Math.min(item.getMaxStackSize(),64);
            else if(ItemStack.isSameItemSameTags(slot,item))left-=Math.max(0,Math.min(64,slot.getMaxStackSize())-slot.getCount());
            if(left<=0)return true;
        }return false;
    }
    public static void stow(ServerPlayer player,ItemStack cursor){
        if(!cursor.isEmpty()&&player.isAlive()&&fits(player,cursor))player.getInventory().add(cursor);
        if(cursor.isEmpty())player.getPersistentData().remove(MiniDoraData.CURSOR);else player.getPersistentData().put(MiniDoraData.CURSOR,cursor.save(new CompoundTag()));
        MiniDoraData.get(player.server).savePlayer(player);
    }
    @SubscribeEvent public static void login(PlayerEvent.PlayerLoggedInEvent event){if(event.getEntity() instanceof ServerPlayer player){MiniDoraData.get(player.server).resolve(player);MiniDoraCrafting.restoreQueued(player);restoreCursor(player);}}
    public static void restoreCursor(ServerPlayer player){
        var n=player.getPersistentData();if(!n.contains(MiniDoraData.CURSOR,Tag.TAG_COMPOUND)||player.containerMenu instanceof MiniDoraMenu||MiniDoraCrafting.tracking(player.containerMenu))return;
        var item=ItemStack.of(n.getCompound(MiniDoraData.CURSOR));
        if(item.isEmpty()){if(n.getCompound(MiniDoraData.CURSOR).isEmpty()||n.getCompound(MiniDoraData.CURSOR).getByte("Count")<=0||n.getCompound(MiniDoraData.CURSOR).getString("id").equals("minecraft:air"))n.remove(MiniDoraData.CURSOR);return;}
        if(fits(player,item)){stow(player,item);player.inventoryMenu.broadcastChanges();}else MiniDoraItem.tell(player,"cursor_waiting");
    }
    @SubscribeEvent public static void tick(TickEvent.PlayerTickEvent event){if(event.phase==TickEvent.Phase.END&&event.player instanceof ServerPlayer player&&player.tickCount%40==0){MiniDoraCrafting.restoreQueued(player);restoreCursor(player);}}
    @SubscribeEvent public static void checkpoint(TickEvent.ServerTickEvent event){if(event.phase==TickEvent.Phase.END&&event.getServer().overworld()!=null&&event.getServer().overworld().getGameTime()%20==0){var data=MiniDoraData.get(event.getServer());if(data.isDirty())data.checkpoint();}}
    @SubscribeEvent public static void clone(PlayerEvent.Clone event){for(String key:new String[]{MiniDoraData.RECEIPT,MiniDoraData.CURSOR,MiniDoraCrafting.GRID,MiniDoraCrafting.RETURNS})if(event.getOriginal().getPersistentData().contains(key))event.getEntity().getPersistentData().put(key,event.getOriginal().getPersistentData().get(key).copy());}
    @SubscribeEvent public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event){if(event.getEntity() instanceof ServerPlayer owner){
        var away=MiniDoraData.get(owner.server).owned(owner.getUUID()).stream().filter(r->r.phase==MiniDoraData.Phase.DEPLOYED&&r.follow&&!r.dimension.equals(owner.level().dimension().location())).count();
        if(away>0)MiniDoraItem.tell(owner,"dimension_stay",away);
    }}
    @SubscribeEvent(priority=net.minecraftforge.eventbus.api.EventPriority.HIGHEST) public static void join(EntityJoinLevelEvent event){
        if(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level&&level.getServer().overworld()!=null
                &&event.getEntity() instanceof ItemEntity item&&MiniDoraData.get(level.getServer()).consumed(item.getUUID()))event.setCanceled(true);
    }
    @SubscribeEvent public static void commands(RegisterCommandsEvent event){
        var root=net.minecraft.commands.Commands.literal("mini_dora");
        root.then(net.minecraft.commands.Commands.literal("list").executes(c->{var p=c.getSource().getPlayerOrException();var data=MiniDoraData.get(p.server);
            for(var r:data.owned(p.getUUID()))c.getSource().sendSuccess(()->Component.literal(r.id+"  "+r.phase+"  "+r.dimension+"  "+r.energy+"/1000"),false);return 1;
        }));
        root.then(net.minecraft.commands.Commands.literal("recall").then(net.minecraft.commands.Commands.argument("robot",net.minecraft.commands.arguments.UuidArgument.uuid())
                .executes(c->{var p=c.getSource().getPlayerOrException();var id=net.minecraft.commands.arguments.UuidArgument.getUuid(c,"robot");return MiniDoraItem.recover(p,MiniDoraData.get(p.server).find(id))?1:0;})));
        event.getDispatcher().register(root);
    }
    @Mod.EventBusSubscriber(modid=DoraemonGadgets.MOD_ID,bus=Mod.EventBusSubscriber.Bus.MOD)
    public static final class Attributes{@SubscribeEvent public static void attributes(EntityAttributeCreationEvent event){event.put(GadgetRegistry.MINI_DORA_ENTITY.get(),MiniDoraEntity.attributes().build());}}
    private MiniDoraEvents(){}
}
