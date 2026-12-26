package dev.sanctuaryorbs;

import java.util.*;
import java.util.concurrent.*;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import dev.sanctuaryorbs.chat.ChatDateScreen;
import dev.sanctuaryorbs.chat.ChatHistory;
import dev.sanctuaryorbs.chat.ChatHistoryScreen;
import dev.sanctuaryorbs.chat.ChatHistoryStore;
import dev.sanctuaryorbs.ui.LusScreen;
import dev.sanctuaryorbs.ui.UiLanguage;

/** All chat sent here is local to the isolated integrated-server fixture. */
final class ChatHistorySmoke {
    static void enqueue(VisualSmoke s){
        String probe="LUS_HISTORY_"+UUID.randomUUID();
        var calendarParent=new net.minecraft.client.gui.screens.Screen[1];
        var saved=new boolean[1];var result=new java.util.concurrent.atomic.AtomicReference<CompletableFuture<List<ChatHistoryStore.Message>>>();
        var flush=new java.util.concurrent.atomic.AtomicReference<CompletableFuture<Void>>();
        s.waitUntil(ChatHistory::ready);
        s.steps.add(()->{
            saved[0]=ChatHistory.paused();ChatHistory.paused(false);
            var chat=s.mc.gui.hud.getChat();chat.addClientSystemMessage(Component.literal(probe+" 中文 local §a绿色 §l粗体 §r默认").withColor(0xff64e9));
            chat.addServerSystemMessage(Component.literal(probe+" server repeat"));chat.addServerSystemMessage(Component.literal(probe+" server repeat"));
            chat.rescaleChat();chat.rescaleChat();
            chat.setVisibleMessageFilter(m->!m.content().getString().contains(probe+" filtered"));
            chat.addClientSystemMessage(Component.literal(probe+" filtered"));chat.setVisibleMessageFilter(m->true);
            s.mc.gui.hud.setOverlayMessage(Component.literal(probe+" actionbar"),false);
            ChatHistory.paused(true);chat.addClientSystemMessage(Component.literal(probe+" paused"));ChatHistory.paused(false);
            flush.set(ChatHistory.flush());
        });
        s.waitUntil(()->flush.get().isDone());
        s.steps.add(()->{flush.get().join();result.set(ChatHistory.query(new ChatHistoryStore.Filter(probe,null,null,"","","",false),0));});
        s.waitUntil(()->result.get().isDone());
        s.steps.add(()->{
            var messages=result.get().join();s.check(messages.size()==3,"native chat archives final accepted messages once, excluding paused, filtered and actionbar");
            s.check(messages.stream().filter(m->m.text().contains("server repeat")).count()==2,"native duplicate text remains two genuine messages");
            var local=messages.stream().filter(m->m.source().equals("SYSTEM_CLIENT")).findFirst().orElseThrow();
            s.check(ChatHistory.component(local).getSiblings().getFirst().getStyle().getColor().getValue()==0xff64e9,"archive retains native local message text color");
            s.check(!ChatHistory.component(local).getString().contains("§")&&ChatHistory.component(local).getString().contains("绿色"),"history converts retained Minecraft formatting codes to styled text");
            s.check(!local.account().isBlank()&&local.server().startsWith("Singleplayer:"),"history stores fixture account and singleplayer source");
            OrbHudClient.config.language=UiLanguage.ZH_CN;s.mc.gui.setScreen(new ChatHistoryScreen(new LusScreen()));
            ((EditBox)VisualSmoke.field(s.mc.gui.screen(),"content")).setValue(probe);
        });
        for(int i=0;i<8;i++)s.steps.add(()->{});
        s.steps.add(()->{s.check(((List<?>)VisualSmoke.field(s.mc.gui.screen(),"messages")).size()==3,"history UI displays async native chat search results");var rows=(net.minecraft.client.gui.components.AbstractSelectionList<?>)VisualSmoke.field(s.mc.gui.screen(),"rows");
            for(Object row:rows.children()){
                var lines=(List<net.minecraft.util.FormattedCharSequence>)VisualSmoke.field(row,"lines");var plain=new StringBuilder();for(var line:lines)line.accept((index,style,cp)->{plain.appendCodePoint(cp);return true;});
                s.check(plain.toString().matches("\\[\\d{2}:\\d{2}:\\d{2}\\].*"),"history message starts with inline clock timestamp");
                s.check(!plain.toString().contains("SYSTEM_CLIENT")&&!plain.toString().contains("SYSTEM_SERVER"),"server/source metadata is absent from the message row");
            }s.shot("chat-history-zh");});
        s.steps.add(()->{
            var parent=s.mc.gui.screen();calendarParent[0]=parent;
            click(parent,"起始：不限");s.check(s.mc.gui.screen() instanceof ChatDateScreen,"history date filter opens a calendar");
            var month=ChatDateScreen.class.getDeclaredField("month");month.setAccessible(true);month.set(s.mc.gui.screen(),java.time.YearMonth.of(2024,2));s.mc.gui.screen().resize(s.mc.gui.screen().width,s.mc.gui.screen().height);
            s.check(s.mc.gui.screen().children().stream().anyMatch(w->w instanceof net.minecraft.client.gui.components.AbstractWidget b&&b.getMessage().getString().equals("29")),"calendar exposes the real leap day");
        });
        s.steps.add(()->s.shot("chat-history-calendar"));
        s.steps.add(()->{
            var parent=calendarParent[0];click(s.mc.gui.screen(),"29");
            s.check(s.mc.gui.screen()==parent&&VisualSmoke.field(parent,"fromDate").equals(java.time.LocalDate.of(2024,2,29)),"selecting day updates date and returns to the same history screen");
            s.check(((EditBox)VisualSmoke.field(parent,"content")).getValue().equals(probe),"calendar preserves the query text");
            click(parent,"起始：2024-02-29");click(s.mc.gui.screen(),"不限日期");s.check(VisualSmoke.field(parent,"fromDate")==null,"calendar can clear the date filter");
        });
        s.steps.add(()->{OrbHudClient.config.language=UiLanguage.EN_US;s.mc.gui.setScreen(new ChatHistoryScreen(new LusScreen()));((EditBox)VisualSmoke.field(s.mc.gui.screen(),"content")).setValue(probe);});
        for(int i=0;i<5;i++)s.steps.add(()->{});
        s.steps.add(()->{s.shot("chat-history-en");ChatHistory.paused(saved[0]);s.mc.gui.setScreen(null);});
    }
    private static void click(net.minecraft.client.gui.screens.Screen screen,String label){
        var b=screen.children().stream().filter(net.minecraft.client.gui.components.AbstractWidget.class::isInstance).map(net.minecraft.client.gui.components.AbstractWidget.class::cast).filter(w->w.getMessage().getString().equals(label)).findFirst().orElseThrow();
        var event=new net.minecraft.client.input.MouseButtonEvent(b.getX()+b.getWidth()/2d,b.getY()+b.getHeight()/2d,new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0));screen.mouseClicked(event,false);screen.mouseReleased(event);
    }
}
