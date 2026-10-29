package dev.xiaoye.doraemon.client.gourmet;

import dev.xiaoye.doraemon.gourmet.GourmetTableclothMenu;
import dev.xiaoye.doraemon.network.GourmetNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.*;
import net.minecraftforge.registries.ForgeRegistries;
import java.util.*;

/** Real registry icons and current-language search; only visible rows are drawn. */
public final class GourmetTableclothScreen extends AbstractContainerScreen<GourmetTableclothMenu> {
    private record Food(ResourceLocation id,ItemStack icon,String name,String search){}
    private static final int COLUMNS=7,ROWS=6,PAGE=COLUMNS*ROWS;
    private List<Food> all=List.of(),filtered=List.of();
    private Food selected;
    private EditBox search;
    private Button order,previous,next;
    private int page,lastEpoch=-1,quantity=1;
    private long sequence;
    private String language="";
    public GourmetTableclothScreen(GourmetTableclothMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title);imageWidth=286;imageHeight=216;
    }
    public static void catalog(GourmetNetwork.CatalogPage packet){
        var player=Minecraft.getInstance().player;
        if(player!=null&&player.containerMenu instanceof GourmetTableclothMenu menu&&menu.containerId==packet.menu()&&menu.session().equals(packet.session()))
            menu.receiveCatalog(packet.revision(),packet.total(),packet.offset(),packet.foods());
    }
    @Override protected void init(){
        String old=search==null?"":search.getValue();super.init();
        search=new EditBox(font,leftPos+8,topPos+24,146,18,Component.translatable("gourmet.search"));
        search.setMaxLength(96);search.setHint(Component.translatable("gourmet.search"));search.setValue(old);
        search.setResponder(value->{page=0;filter();});addRenderableWidget(search);
        previous=addRenderableWidget(Button.builder(Component.literal("<"),b->{page--;buttons();}).bounds(leftPos+8,topPos+176,32,20).build());
        next=addRenderableWidget(Button.builder(Component.literal(">"),b->{page++;buttons();}).bounds(leftPos+122,topPos+176,32,20).build());
        for(int i=1;i<=4;i++){final int count=i;addRenderableWidget(Button.builder(Component.literal(Integer.toString(i)),b->{quantity=count;buttons();})
                .bounds(leftPos+172+(i-1)*26,topPos+83,22,18).build());}
        order=addRenderableWidget(Button.builder(Component.translatable("gourmet.order"),b->{
            if(selected!=null)GourmetNetwork.order(menu,++sequence,selected.id,quantity);
        }).bounds(leftPos+172,topPos+178,100,20).build());
        rebuild();buttons();
    }
    private void rebuild(){
        ResourceLocation keep=selected==null?null:selected.id;List<Food> foods=new ArrayList<>();
        for(var id:menu.choices()){
            Item item=ForgeRegistries.ITEMS.getValue(id);
            if(item==null||item==Items.AIR)continue;
            ItemStack stack=new ItemStack(item);String name=stack.getHoverName().getString();
            foods.add(new Food(id,stack,name,(name+" "+id).toLowerCase(Locale.ROOT)));
        }
        foods.sort(Comparator.comparing(Food::name,String.CASE_INSENSITIVE_ORDER));all=List.copyOf(foods);
        selected=all.stream().filter(f->f.id.equals(keep)).findFirst().orElse(null);
        lastEpoch=menu.catalogEpoch();language=minecraft.getLanguageManager().getSelected();filter();
    }
    private void filter(){
        String value=search==null?"":search.getValue().strip().toLowerCase(Locale.ROOT);
        filtered=value.isEmpty()?all:all.stream().filter(f->f.search.contains(value)).toList();
        page=Math.max(0,Math.min(page,Math.max(0,(filtered.size()-1)/PAGE)));buttons();
    }
    private void buttons(){
        if(previous==null||next==null||order==null)return;
        previous.active=page>0;next.active=(page+1)*PAGE<filtered.size();
        order.active=selected!=null&&menu.catalogRevision()>=0&&menu.remaining()>=quantity*4&&menu.freeSlots()>=quantity&&menu.cooldown()==0;
    }
    @Override protected void containerTick(){
        super.containerTick();
        if(lastEpoch!=menu.catalogEpoch()||!language.equals(minecraft.getLanguageManager().getSelected()))rebuild();buttons();
    }
    private Food hovered(double mx,double my){
        int x=(int)mx-leftPos-8,y=(int)my-topPos-48;
        if(x<0||y<0||x>=COLUMNS*21||y>=ROWS*21)return null;
        int index=page*PAGE+(y/21)*COLUMNS+x/21;
        return index<filtered.size()?filtered.get(index):null;
    }
    @Override public boolean mouseClicked(double x,double y,int button){
        Food food=hovered(x,y);
        if(button==0&&food!=null){selected=food;buttons();return true;}
        return super.mouseClicked(x,y,button);
    }
    @Override public boolean mouseScrolled(double x,double y,double delta){
        if(x>=leftPos+8&&x<leftPos+156&&y>=topPos+48&&y<topPos+174){
            page=Math.max(0,Math.min(Math.max(0,(filtered.size()-1)/PAGE),page+(delta<0?1:-1)));buttons();return true;
        }
        return super.mouseScrolled(x,y,delta);
    }
    @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY){
        g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xFF343342);
        g.fill(leftPos+2,topPos+2,leftPos+imageWidth-2,topPos+imageHeight-2,0xFFDAD5C8);
        g.fill(leftPos+3,topPos+3,leftPos+imageWidth-3,topPos+5,0xFFBA4665);
        g.fill(leftPos+3,topPos+imageHeight-5,leftPos+imageWidth-3,topPos+imageHeight-3,0xFFEACB80);
        for(int i=0;i<PAGE;i++){
            int x=leftPos+8+(i%COLUMNS)*21,y=topPos+48+(i/COLUMNS)*21,index=page*PAGE+i;
            Food food=index<filtered.size()?filtered.get(index):null;
            g.fill(x,y,x+19,y+19,food!=null&&selected!=null&&food.id.equals(selected.id)?0xFF4585AA:0xFF9B9389);
            g.fill(x+1,y+1,x+18,y+18,0xFFF1EBDD);
            if(food!=null)g.renderItem(food.icon,x+1,y+1);
        }
        for(var slot:menu.slots){int x=leftPos+slot.x,y=topPos+slot.y;g.fill(x-1,y-1,x+17,y+17,0xFF6C625C);g.fill(x,y,x+16,y+16,0xFFC2B6A4);}
        if(selected!=null){
            g.pose().pushPose();g.pose().translate(leftPos+202,topPos+25,0);g.pose().scale(2,2,1);g.renderItem(selected.icon,0,0);g.pose().popPose();
            g.drawWordWrap(font,Component.literal(selected.name),leftPos+172,topPos+61,101,0x403B39);
        }else g.drawWordWrap(font,Component.translatable("gourmet.choose"),leftPos+172,topPos+28,100,0x57504A);
        g.drawString(font,Component.translatable("gourmet.quantity",quantity),leftPos+172,topPos+11,0x403B39,false);
        g.drawString(font,Component.translatable("gourmet.remaining",menu.remaining(),256),leftPos+172,topPos+149,0x403B39,false);
        g.drawString(font,Component.translatable("gourmet.space",menu.freeSlots()),leftPos+222,topPos+109,0x403B39,false);
        g.drawString(font,Component.translatable("gourmet.cooldown",String.format(Locale.ROOT,"%.1f",menu.cooldown()/20F)),leftPos+172,topPos+163,0x403B39,false);
        g.drawCenteredString(font,Component.literal((page+1)+" / "+Math.max(1,(filtered.size()+PAGE-1)/PAGE)),leftPos+80,topPos+182,0x403B39);
        String reason=menu.remaining()<quantity*4?"exhausted":menu.freeSlots()<quantity?"full":menu.reason();
        g.drawString(font,font.plainSubstrByWidth(Component.translatable("gourmet.reason."+reason).getString(),imageWidth-16),leftPos+8,topPos+202,0x60524A,false);
        if(filtered.isEmpty())g.drawCenteredString(font,Component.translatable(menu.catalogRevision()<0?"gourmet.loading":"gourmet.no_results"),leftPos+80,topPos+106,0x60524A);
    }
    @Override protected void renderLabels(GuiGraphics g,int mouseX,int mouseY){g.drawString(font,title,8,10,0x403B39,false);}
    @Override public void render(GuiGraphics g,int x,int y,float partial){
        renderBackground(g);super.render(g,x,y,partial);renderTooltip(g,x,y);
        Food hover=hovered(x,y);if(hover!=null)g.renderTooltip(font,hover.icon,x,y);
    }
}
