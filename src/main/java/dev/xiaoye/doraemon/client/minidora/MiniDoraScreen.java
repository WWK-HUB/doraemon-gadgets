package dev.xiaoye.doraemon.client.minidora;

import dev.xiaoye.doraemon.minidora.*;
import dev.xiaoye.doraemon.network.MiniDoraNetwork;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import java.util.*;

public final class MiniDoraScreen extends AbstractContainerScreen<MiniDoraMenu> {
    private long sequence;
    private int radarPage;
    private final List<Button> controls=new ArrayList<>(),targets=new ArrayList<>();
    public MiniDoraScreen(MiniDoraMenu menu,Inventory inventory,Component title){super(menu,inventory,title);imageWidth=320;imageHeight=238;}
    public static void radar(MiniDoraNetwork.Radar packet){var p=Minecraft.getInstance().player;if(p!=null&&p.containerMenu instanceof MiniDoraMenu menu&&menu.containerId==packet.menu()&&menu.session().equals(packet.session()))menu.radar(packet.targets());}
    private void action(int action,UUID target){MiniDoraNetwork.action(menu,++sequence,action,target);}
    @Override protected void init(){
        super.init();controls.clear();targets.clear();
        for(int i=0;i<6;i++){final int action=i;String key=new String[]{"follow","stay","pickup","light","radar","defense"}[i];
            controls.add(addRenderableWidget(Button.builder(Component.translatable("mini_dora.control."+key),b->action(action,null)).bounds(leftPos+186+i%2*62,topPos+88+i/2*22,60,20).build()));}
        for(int row=0;row<3;row++){final int index=row;targets.add(addRenderableWidget(Button.builder(Component.empty(),b->{int at=radarPage*3+index;if(at<menu.radar().size())action(6,menu.radar().get(at).id());}).bounds(leftPos+207,topPos+158+row*24,103,22).build()));}
        updateButtons();
    }
    private void updateButtons(){
        if(controls.size()!=6)return;
        controls.get(0).active=(menu.flags()&1)==0;controls.get(1).active=(menu.flags()&1)!=0;
        for(int i:new int[]{2,3,5}){String key=i==2?"pickup":i==3?"light":"defense";int mask=i==2?2:i==3?4:8;
            controls.get(i).setMessage(Component.translatable("mini_dora.control."+key).withStyle((menu.flags()&mask)!=0?ChatFormatting.DARK_GREEN:ChatFormatting.DARK_GRAY));}
        controls.get(4).active=menu.energy()>=10&&(menu.flags()&16)==0;
        radarPage=Math.min(radarPage,Math.max(0,(menu.radar().size()-1)/3));
        for(int row=0;row<3;row++){int at=radarPage*3+row;var b=targets.get(row);b.visible=at<menu.radar().size();
            if(b.visible){var t=menu.radar().get(at);b.setMessage(Component.literal(font.plainSubstrByWidth(t.item().getHoverName().getString(),93)));}}
    }
    @Override protected void containerTick(){super.containerTick();updateButtons();}
    @Override public boolean mouseScrolled(double x,double y,double delta){if(x>=leftPos+184&&y>=topPos+150){radarPage=Math.max(0,Math.min(Math.max(0,(menu.radar().size()-1)/3),radarPage+(delta<0?1:-1)));updateButtons();return true;}return super.mouseScrolled(x,y,delta);}
    @Override protected void renderBg(GuiGraphics g,float partial,int mouseX,int mouseY){
        g.fill(leftPos,topPos,leftPos+imageWidth,topPos+imageHeight,0xFF353B47);g.fill(leftPos+2,topPos+2,leftPos+imageWidth-2,topPos+imageHeight-2,0xFFEAE4D6);
        g.fill(leftPos+180,topPos+4,leftPos+182,topPos+234,0xFF82ADCE);
        for(var slot:menu.slots){int x=leftPos+slot.x,y=topPos+slot.y;g.fill(x-1,y-1,x+17,y+17,0xFF83776B);g.fill(x,y,x+16,y+16,0xFFCBBFAB);}
        g.drawString(font,Component.translatable("mini_dora.energy",menu.energy()),leftPos+8,topPos+25,0x353B47,false);
        g.drawString(font,Component.translatable("mini_dora.health",menu.health()/10F),leftPos+8,topPos+38,0x353B47,false);
        g.drawString(font,Component.translatable("mini_dora.owner",minecraft.player.getName()),leftPos+8,topPos+51,0x353B47,false);
        var color=net.minecraft.world.item.DyeColor.byId(menu.color());g.drawString(font,Component.translatable("mini_dora.color",Component.translatable("color.minecraft."+color.getName())),leftPos+8,topPos+64,0x353B47,false);
        String state=(menu.flags()&16)!=0?"shutdown":menu.entity()==null?"following":menu.entity().view().getString("Task");
        g.drawString(font,Component.translatable("mini_dora.task."+state),leftPos+8,topPos+77,0x353B47,false);
        g.drawString(font,Component.translatable("mini_dora.deployed",menu.deployed()),leftPos+187,topPos+8,0x353B47,false);
        if(menu.entity()!=null)InventoryScreen.renderEntityInInventoryFollowsMouse(g,leftPos+246,topPos+83,32,0,0,menu.entity());
        g.drawString(font,Component.translatable("mini_dora.radar_targets"),leftPos+186,topPos+151,0x353B47,false);
        for(int row=0;row<3;row++){int at=radarPage*3+row;if(at>=menu.radar().size())break;var t=menu.radar().get(at);
            g.renderItem(t.item(),leftPos+187,topPos+159+row*24);
            if(mouseX>=leftPos+186&&mouseX<leftPos+312&&mouseY>=topPos+158+row*24&&mouseY<topPos+180+row*24)
                g.renderComponentTooltip(font,List.of(t.item().getHoverName(),Component.translatable("mini_dora.radar_distance",String.format(Locale.ROOT,"%.1f",t.distance()),Component.translatable("mini_dora.bearing."+Math.floorMod(t.bearing(),8)))),mouseX,mouseY);
        }
    }
    @Override protected void renderLabels(GuiGraphics g,int x,int y){g.drawString(font,Component.literal(font.plainSubstrByWidth(title.getString(),96)+" #"+menu.robotId().toString().substring(0,8)),8,8,0x353B47,false);}
    @Override public void render(GuiGraphics g,int x,int y,float partial){renderBackground(g);super.render(g,x,y,partial);renderTooltip(g,x,y);}
}
