package dev.xiaoye.doraemon.minidora;

import dev.xiaoye.doraemon.registry.GadgetRegistry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.item.*;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.Level;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** A normal two-ingredient shapeless recipe whose output copies the complete original stack. */
public final class MiniDoraMaintenanceRecipe extends ShapelessRecipe {
    public record Change(MiniDoraData.Robot robot,ItemStack result) {}
    public MiniDoraMaintenanceRecipe(ShapelessRecipe base){super(base.getId(),base.getGroup(),base.category(),base.getResultItem(RegistryAccess.EMPTY),base.getIngredients());}
    public Change change(CraftingContainer grid,Level level){
        ItemStack source=ItemStack.EMPTY,material=ItemStack.EMPTY;int occupied=0;
        for(var stack:grid.getItems())if(!stack.isEmpty()){
            occupied++;
            if(stack.is(GadgetRegistry.MINI_DORA.get())){if(!source.isEmpty()||stack.getCount()!=1)return null;source=stack;}
            else material=stack;
        }
        if(occupied!=2||source.isEmpty()||(!(material.getItem() instanceof DyeItem)&&!material.is(Items.REDSTONE)))return null;
        int color=MiniDoraItem.color(source),energy=MiniDoraItem.energy(source);
        if(material.getItem() instanceof DyeItem dye){if(color==dye.getDyeColor().getId())return null;color=dye.getDyeColor().getId();}
        else{if(energy>=MiniDoraTuning.CAPACITY)return null;energy=Math.min(MiniDoraTuning.CAPACITY,energy+MiniDoraTuning.CHARGE);}
        var actor=MiniDoraCrafting.owner(grid);var state=MiniDoraItem.state(source);var id=MiniDoraItem.id(source);MiniDoraData.Robot robot=null;
        if(state.hasUUID("Owner")&&(actor==null||!state.getUUID("Owner").equals(actor.getUUID())))return null;
        if(id!=null&&!level.isClientSide){
            if(!(actor instanceof ServerPlayer player))return null;
            var data=MiniDoraData.get(player.server);robot=data.find(id);
            if(robot==null||!data.certain()||robot.pending!=null||robot.phase!=MiniDoraData.Phase.ITEM||!robot.owner.equals(player.getUUID())
                    ||!state.hasUUID("Credential")||!robot.credential.equals(state.getUUID("Credential"))
                    ||robot.busy&&!MiniDoraCrafting.inClick(player))return null;
            // A packed stack must represent this ledger state before any maintenance is accepted.
            if(robot.color!=MiniDoraItem.color(source)||robot.energy!=MiniDoraItem.energy(source))return null;
        }
        var output=source.copyWithCount(1);var next=output.getOrCreateTagElement(MiniDoraData.KEY);next.putInt("Color",color);next.putInt("Energy",energy);
        if(state.hasUUID("Credential"))next.putUUID("Credential",UUID.nameUUIDFromBytes((state.getUUID("Credential")+":"+color+":"+energy).getBytes(StandardCharsets.UTF_8)));
        return new Change(robot,output);
    }
    @Override public boolean matches(CraftingContainer grid,Level level){return super.matches(grid,level)&&change(grid,level)!=null;}
    @Override public ItemStack assemble(CraftingContainer grid,RegistryAccess access){
        var player=MiniDoraCrafting.owner(grid);if(player==null)return ItemStack.EMPTY;
        var change=change(grid,player.level());return change==null?ItemStack.EMPTY:change.result();
    }
    @Override public RecipeSerializer<?> getSerializer(){return GadgetRegistry.MINI_DORA_MAINTENANCE.get();}
    public static final class Serializer implements RecipeSerializer<MiniDoraMaintenanceRecipe>{
        private final ShapelessRecipe.Serializer base=new ShapelessRecipe.Serializer();
        @Override public MiniDoraMaintenanceRecipe fromJson(ResourceLocation id,com.google.gson.JsonObject json){return new MiniDoraMaintenanceRecipe(base.fromJson(id,json));}
        @Override public MiniDoraMaintenanceRecipe fromNetwork(ResourceLocation id,FriendlyByteBuf buf){return new MiniDoraMaintenanceRecipe(base.fromNetwork(id,buf));}
        @Override public void toNetwork(FriendlyByteBuf buf,MiniDoraMaintenanceRecipe recipe){base.toNetwork(buf,recipe);}
    }
}
