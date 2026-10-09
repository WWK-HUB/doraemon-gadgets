package dev.xiaoye.doraemon.client.ring;

import dev.xiaoye.doraemon.network.RingNetwork;
import dev.xiaoye.doraemon.throughring.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.UUID;

/** Vanilla widgets; edits remain local until a server-confirmed save on this held stack. */
public final class RingScreen extends Screen {
    private final UUID session;
    private final int initialDepth;
    private EditBox input;
    private Button save,minus,plus;
    private int left,top,panelWidth;
    private boolean pending;
    public RingScreen(RingNetwork.Snapshot packet) {
        super(Component.translatable("gui.doraemon_gadgets.ring.title"));session=packet.session();initialDepth=RingSettings.clamp(packet.depth());
    }
    public static void receive(RingNetwork.Snapshot packet) {
        var mc=Minecraft.getInstance();if(mc.player==null||mc.level==null)return;
        if(packet.open())mc.setScreen(new RingScreen(packet));
        else if(mc.screen instanceof RingScreen screen&&screen.session.equals(packet.session())) {
            mc.setScreen(null);
            mc.player.displayClientMessage(Component.translatable(packet.saved()?"message.doraemon_gadgets.ring.saved":"message.doraemon_gadgets.ring.config_changed"),true);
        }
    }
    private static boolean legalInput(String value) {
        if(value.isEmpty())return true;
        return value.length()<=3&&value.chars().allMatch(c->c>='0'&&c<='9')&&Integer.parseInt(value)<=TunnelTuning.MAX_PENETRATION_DEPTH;
    }
    private int value() {return input.getValue().isEmpty()?-1:Integer.parseInt(input.getValue());}
    @Override protected void init() {
        String previous=input==null?Integer.toString(initialDepth):input.getValue();
        panelWidth=Math.min(310,width-16);left=(width-panelWidth)/2;top=(height-192)/2;
        input=new EditBox(font,width/2-40,top+53,80,20,Component.translatable("gui.doraemon_gadgets.ring.depth"));
        input.setMaxLength(3);input.setFilter(RingScreen::legalInput);input.setValue(previous);addRenderableWidget(input);
        minus=addRenderableWidget(Button.builder(Component.literal("−"),b->adjust(-1)).bounds(width/2-72,top+53,24,20).build());
        plus=addRenderableWidget(Button.builder(Component.literal("+"),b->adjust(1)).bounds(width/2+48,top+53,24,20).build());
        save=addRenderableWidget(Button.builder(Component.translatable("gui.doraemon_gadgets.ring.save"),b->{pending=true;updateButtons();RingNetwork.configure(session,value(),true);})
                .bounds(width/2-98,top+161,92,20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.cancel"),b->onClose()).bounds(width/2+6,top+161,92,20).build());
        input.setResponder(s->updateButtons());updateButtons();setInitialFocus(input);
    }
    private void adjust(int delta) {input.setValue(Integer.toString(RingSettings.clamp(Math.max(0,value())+delta)));}
    private void updateButtons() {save.active=!pending&&value()>=0;minus.active=!pending&&value()>0;plus.active=!pending&&value()<TunnelTuning.MAX_PENETRATION_DEPTH;input.setEditable(!pending);}
    @Override public void tick() {input.tick();}
    @Override public void render(GuiGraphics g,int mx,int my,float partialTick) {
        renderBackground(g);g.fill(left,top,left+panelWidth,top+192,0xff292929);g.renderOutline(left,top,panelWidth,192,0xffa0a0a0);
        g.drawCenteredString(font,title,width/2,top+12,0xffe2a2);
        g.drawCenteredString(font,Component.translatable("gui.doraemon_gadgets.ring.depth"),width/2,top+34,0xffffff);
        var current=value()==TunnelTuning.AUTO_PENETRATION_DEPTH?Component.translatable("gui.doraemon_gadgets.ring.auto"):
                Component.translatable("gui.doraemon_gadgets.ring.current",input.getValue());
        g.drawCenteredString(font,current,width/2,top+83,0xffdf93);
        g.drawWordWrap(font,Component.translatable("gui.doraemon_gadgets.ring.help",TunnelTuning.MAX_PENETRATION_DEPTH),left+14,top+105,panelWidth-28,0xcfcfcf);
        if(pending)g.drawCenteredString(font,Component.translatable("gui.doraemon_gadgets.ring.saving"),width/2,top+145,0xffffff);
        super.render(g,mx,my,partialTick);
    }
    @Override public void onClose() {RingNetwork.configure(session,0,false);super.onClose();}
    @Override public boolean isPauseScreen() {return false;}
}
