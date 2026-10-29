package dev.xiaoye.doraemon.minidora;

import dev.xiaoye.doraemon.mixin.MiniDoraCraftingContainerAccessor;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import java.util.*;

/** Journal only native crafting interactions involving a robot; other menus retain their normal behavior. */
public final class MiniDoraCrafting {
    public static final String GRID="doraemon_gadgets:mini_crafting",RETURNS="doraemon_gadgets:mini_crafting_returns";
    private static final Map<AbstractContainerMenu,Boolean> TRACKED=new WeakHashMap<>();
    private static final ThreadLocal<ServerPlayer> CLICK=new ThreadLocal<>();
    public static boolean inClick(ServerPlayer player){return CLICK.get()==player;}
    public static CraftingContainer grid(AbstractContainerMenu menu){
        return (menu instanceof CraftingMenu||menu instanceof InventoryMenu)&&menu.slots.size()>1&&menu.slots.get(1).container instanceof CraftingContainer c?c:null;
    }
    public static Player owner(CraftingContainer grid){
        if(!(grid instanceof MiniDoraCraftingContainerAccessor accessor))return null;
        for(var slot:accessor.doraemon$miniCraftMenu().slots)if(slot.container instanceof Inventory inv)return inv.player;
        return null;
    }
    public static boolean tracking(AbstractContainerMenu menu){var grid=grid(menu);return TRACKED.containsKey(menu)||grid!=null&&grid.getItems().stream().anyMatch(MiniDoraCrafting::mini);}
    private static boolean mini(ItemStack stack){return stack.is(GadgetRegistry.MINI_DORA.get());}
    public static boolean handles(AbstractContainerMenu menu,int slot,int button,ClickType type,ServerPlayer player){
        var grid=grid(menu);if(grid==null||inClick(player))return false;
        return tracking(menu)||grid.getItems().stream().anyMatch(MiniDoraCrafting::mini)||mini(menu.getCarried())
                ||slot>=0&&slot<menu.slots.size()&&mini(menu.slots.get(slot).getItem())
                ||type==ClickType.SWAP&&button>=0&&button<9&&mini(player.getInventory().getItem(button));
    }
    private static ListTag contents(CraftingContainer grid){var n=new ListTag();for(var stack:grid.getItems())n.add(stack.save(new CompoundTag()));return n;}
    private static void restore(CraftingContainer grid,ListTag n){for(int i=0;i<grid.getContainerSize();i++)grid.setItem(i,ItemStack.of(n.getCompound(i)));}
    public static void mirror(ServerPlayer player){
        var menu=player.containerMenu;var grid=grid(menu);if(grid==null||!tracking(menu))return;TRACKED.put(menu,true);
        player.getPersistentData().put(GRID,contents(grid));player.getPersistentData().put(MiniDoraData.CURSOR,menu.getCarried().save(new CompoundTag()));
    }
    public static void click(AbstractContainerMenu menu,int slot,int button,ClickType type,ServerPlayer player){
        // Native outside/Q drops would require a second world-file transaction. Return items through slots/close instead.
        if(type==ClickType.THROW||type==ClickType.CLONE||slot<0)return;
        var data=MiniDoraData.get(player.server);if(!data.actorReady(player.getUUID())){MiniDoraItem.tell(player,"locked");return;}
        if(!TRACKED.containsKey(menu)){
            MiniDoraEvents.restoreCursor(player);restoreQueued(player);
            if(player.getPersistentData().contains(RETURNS)||player.getPersistentData().contains(MiniDoraData.CURSOR)){MiniDoraItem.tell(player,"cursor_waiting");return;}
            TRACKED.put(menu,true);
        }
        var grid=grid(menu);var beforeGrid=contents(grid);var beforeInventory=player.getInventory().save(new ListTag());var beforeCursor=menu.getCarried().copy();var beforePersistent=player.getPersistentData().copy();
        MiniDoraData.Robot robot=null;
        var candidates=new ArrayList<>(grid.getItems());candidates.add(menu.getCarried());if(slot>=0&&slot<menu.slots.size())candidates.add(menu.slots.get(slot).getItem());
        if(type==ClickType.SWAP&&button>=0&&button<9)candidates.add(player.getInventory().getItem(button));
        for(var stack:candidates)if(mini(stack)){var r=MiniDoraItem.carried(player,stack);if(r!=null){robot=r;break;}}
        Runnable action=()->{CLICK.set(player);try{menu.clicked(slot,button,type,player);}finally{CLICK.remove();}mirror(player);};
        try{
            boolean success;
            if(robot!=null)success=MiniDoraItem.transaction(player,robot,robot.save(),action);
            else{action.run();player.getPersistentData().putUUID(MiniDoraData.RECEIPT,UUID.randomUUID());data.savePlayer(player);success=true;}
            if(!success)restore(grid,beforeGrid);
        }catch(RuntimeException failure){
            if(robot==null||robot.pending==null){
                player.getInventory().load(beforeInventory);menu.setCarried(beforeCursor);restore(grid,beforeGrid);
                for(var key:List.of(GRID,MiniDoraData.CURSOR,MiniDoraData.RECEIPT)){
                    if(beforePersistent.contains(key))player.getPersistentData().put(key,beforePersistent.get(key).copy());else player.getPersistentData().remove(key);
                }
            }throw failure;
        }
    }
    public static void finish(ServerPlayer player,MiniDoraMaintenanceRecipe.Change change){
        if(change==null||change.robot()==null||!inClick(player))return;
        var r=change.robot();var n=MiniDoraItem.state(change.result());
        r.color=n.getInt("Color");r.energy=n.getInt("Energy");r.credential=n.getUUID("Credential");
        r.original=change.result().copyWithCount(1);r.original.removeTagKey(MiniDoraData.KEY);r.changed();
    }
    public static void close(AbstractContainerMenu menu,ServerPlayer player){
        if(!tracking(menu))return;var grid=grid(menu);TRACKED.remove(menu);var waiting=player.getPersistentData().getList(RETURNS,Tag.TAG_COMPOUND).copy();
        var items=new ArrayList<>(grid.getItems().stream().map(ItemStack::copy).toList());items.add(menu.getCarried().copy());
        for(int i=0;i<grid.getContainerSize();i++)grid.setItem(i,ItemStack.EMPTY);menu.setCarried(ItemStack.EMPTY);
        for(var stack:items)if(!stack.isEmpty()){
            if(player.isAlive()&&MiniDoraEvents.fits(player,stack))player.getInventory().add(stack);
            if(!stack.isEmpty())waiting.add(stack.save(new CompoundTag()));
        }
        player.getPersistentData().remove(MiniDoraData.CURSOR);
        player.getPersistentData().remove(GRID);
        if(waiting.isEmpty())player.getPersistentData().remove(RETURNS);else player.getPersistentData().put(RETURNS,waiting);
        player.getPersistentData().putUUID(MiniDoraData.RECEIPT,UUID.randomUUID());MiniDoraData.get(player.server).savePlayer(player);
    }
    public static void restoreQueued(ServerPlayer player){
        if(tracking(player.containerMenu))return;
        var persistent=player.getPersistentData();var before=persistent.getList(RETURNS,Tag.TAG_COMPOUND).copy();boolean changed=false;
        if(persistent.contains(GRID,Tag.TAG_LIST)){for(var raw:persistent.getList(GRID,Tag.TAG_COMPOUND))before.add(raw.copy());persistent.remove(GRID);changed=true;}
        if(before.isEmpty()&&!changed)return;var waiting=new ListTag();
        for(var raw:before){var item=ItemStack.of((CompoundTag)raw);
            if(item.isEmpty()){if(((CompoundTag)raw).getByte("Count")>0)waiting.add(raw.copy());else changed=true;}
            else if(MiniDoraEvents.fits(player,item)){player.getInventory().add(item);changed=true;}else waiting.add(raw.copy());
        }
        if(changed){if(waiting.isEmpty())persistent.remove(RETURNS);else persistent.put(RETURNS,waiting);
            persistent.putUUID(MiniDoraData.RECEIPT,UUID.randomUUID());MiniDoraData.get(player.server).savePlayer(player);player.inventoryMenu.broadcastChanges();}
    }
    private MiniDoraCrafting(){}
}
