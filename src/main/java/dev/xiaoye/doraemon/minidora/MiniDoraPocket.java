package dev.xiaoye.doraemon.minidora;

import dev.xiaoye.doraemon.bag.BagData;
import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import java.util.*;

/** Raw slots survive temporarily missing item mods. GUI placeholders never become transferable stacks. */
public final class MiniDoraPocket implements Container {
    private final CompoundTag[] raw=new CompoundTag[27];
    private final ItemStack[] live=new ItemStack[27];
    private final boolean[] unknown=new boolean[27];
    private final Runnable changed;
    public MiniDoraPocket(Runnable changed){this.changed=changed;Arrays.setAll(raw,i->new CompoundTag());}
    public static boolean allowed(ItemStack stack){
        if(stack.isEmpty())return true;
        if(stack.is(GadgetRegistry.MINI_DORA.get())||BagData.isBag(stack)||BagData.hasInstalledBag(stack)
                ||stack.is(GadgetRegistry.RETRIEVAL_BAG.get())||stack.getItem() instanceof BundleItem||!stack.getItem().canFitInsideContainerItems())return false;
        if(stack.getCapability(ForgeCapabilities.ITEM_HANDLER).isPresent())return false;
        var tag=stack.getTag();
        return tag==null||!tag.contains("BlockEntityTag")&&!tag.contains("Items")&&!tag.contains("Inventory")
                &&!tag.contains("doraemon_gadgets:gourmet_recovery");
    }
    public boolean missing(int slot){if(slot<0||slot>=27)return false;decoded(slot);return unknown[slot];}
    private ItemStack decoded(int slot){
        if(live[slot]==null){live[slot]=ItemStack.of(raw[slot]);unknown[slot]=raw[slot].getByte("Count")>0&&!raw[slot].getString("id").equals("minecraft:air")&&live[slot].isEmpty();}
        return live[slot];
    }
    @Override public int getContainerSize(){return 27;}
    @Override public boolean isEmpty(){for(int i=0;i<27;i++)if(missing(i)||!decoded(i).isEmpty())return false;return true;}
    @Override public ItemStack getItem(int slot){
        if(slot<0||slot>=27)return ItemStack.EMPTY;
        return missing(slot)?new ItemStack(Items.BARRIER).setHoverName(Component.translatable("mini_dora.missing_item",raw[slot].getString("id"))):decoded(slot);
    }
    @Override public ItemStack removeItem(int slot,int amount){
        if(slot<0||slot>=27||missing(slot)||amount<=0)return ItemStack.EMPTY;
        ItemStack result=decoded(slot).split(amount);setChanged();return result;
    }
    @Override public ItemStack removeItemNoUpdate(int slot){
        if(slot<0||slot>=27||missing(slot))return ItemStack.EMPTY;
        ItemStack result=decoded(slot);live[slot]=ItemStack.EMPTY;raw[slot]=new CompoundTag();setChanged();return result;
    }
    @Override public void setItem(int slot,ItemStack stack){
        if(slot<0||slot>=27||missing(slot)||!allowed(stack))return;
        live[slot]=stack;unknown[slot]=false;raw[slot]=stack.isEmpty()?new CompoundTag():stack.save(new CompoundTag());setChanged();
    }
    @Override public boolean canPlaceItem(int slot,ItemStack stack){return !missing(slot)&&allowed(stack);}
    @Override public void setChanged(){changed.run();}
    @Override public boolean stillValid(Player player){return true;}
    @Override public void clearContent(){for(int i=0;i<27;i++)if(!missing(i)){live[i]=ItemStack.EMPTY;raw[i]=new CompoundTag();}setChanged();}
    public ListTag save(){
        ListTag slots=new ListTag();for(int i=0;i<27;i++){if(!missing(i))raw[i]=decoded(i).isEmpty()?new CompoundTag():decoded(i).save(new CompoundTag());slots.add(raw[i].copy());}return slots;
    }
    public void load(ListTag slots){for(int i=0;i<27;i++){raw[i]=i<slots.size()?slots.getCompound(i).copy():new CompoundTag();live[i]=null;unknown[i]=false;}}
    public boolean canInsertWhole(ItemStack incoming){
        if(!allowed(incoming))return false;int left=incoming.getCount();
        for(int i=0;i<27;i++)if(!missing(i)){
            ItemStack slot=decoded(i);if(slot.isEmpty())left-=Math.min(getMaxStackSize(),incoming.getMaxStackSize());
            else if(ItemStack.isSameItemSameTags(slot,incoming))left-=Math.max(0,Math.min(getMaxStackSize(),slot.getMaxStackSize())-slot.getCount());
            if(left<=0)return true;
        }return false;
    }
    /** Whole-entity pickup makes the durable consumed-UUID receipt unambiguous after a crash. */
    public boolean insertWhole(ItemStack incoming){
        if(!canInsertWhole(incoming))return false;ItemStack rest=incoming.copy();
        for(int pass=0;pass<2;pass++)for(int i=0;i<27&&!rest.isEmpty();i++)if(!missing(i)){
            ItemStack slot=decoded(i);
            if(pass==0&&!slot.isEmpty()&&ItemStack.isSameItemSameTags(slot,rest)){
                int count=Math.min(rest.getCount(),Math.max(0,Math.min(getMaxStackSize(),slot.getMaxStackSize())-slot.getCount()));slot.grow(count);rest.shrink(count);
            }else if(pass==1&&slot.isEmpty()){int count=Math.min(rest.getCount(),Math.min(getMaxStackSize(),rest.getMaxStackSize()));live[i]=rest.split(count);}
        }setChanged();return true;
    }
}
