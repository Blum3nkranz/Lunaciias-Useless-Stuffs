package dev.sanctuaryorbs;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSelectionList;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.ui.ClickGuiConfig;
import dev.sanctuaryorbs.ui.FontSizing;
import dev.sanctuaryorbs.ui.LusScreen;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiMotion;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;

/** Native navigation checks; opens only local feature pages in the isolated client. */
final class DirectFeatureSmoke {
    private DirectFeatureSmoke(){}
    static void enqueue(VisualSmoke smoke){smoke.steps.add(()->run(smoke));}

    private record WindowState(Object identity,String section,int x,int y,int width,int height,double scroll){}
    private record ParentState(String search,double scroll,double sidebarScroll,List<WindowState> windows){}

    static void run(VisualSmoke s)throws Exception {
        s.check(s.mc.hasSingleplayerServer(),"direct feature navigation stays in the isolated local client");
        ItemListHudSmoke.run(s);
        var oldInput=s.mc.getLastInputType();
        try{
            var button=new UiTheme.FlatButton(net.minecraft.network.chat.Component.literal("Refresh"),()->{});button.setRectangle(100,20,30,30);button.setFocused(true);
            s.mc.setLastInputType(net.minecraft.client.InputType.MOUSE);button.extractRenderState(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),0,0,0);
            s.check((float)get(button,"hoverAmount")==0,"mouse-focused action button is not highlighted after pointer leaves");
            s.mc.setLastInputType(net.minecraft.client.InputType.KEYBOARD_TAB);set(button,"frameAt",0L);button.extractRenderState(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),0,0,0);
            s.check((float)get(button,"hoverAmount")==1,"keyboard-focused action button retains accessible focus indication");
        }finally{s.mc.setLastInputType(oldInput);}

        var previousConfig=OrbHudClient.config;var previousScreen=s.mc.gui.screen();
        try {
            OrbHudClient.config=new OrbConfig();
            for(var style:ClickGuiConfig.Style.values())for(var language:List.of(UiLanguage.EN_US,UiLanguage.ZH_CN)) {
                OrbHudClient.config.clickGui.style=style;OrbHudClient.config.language=language;
                {
                    var parent=new LusScreen();s.mc.gui.setScreen(parent);settle(parent);
                    search(parent).setValue("Item list");render(s,parent);click(s,parent,searchButton(parent,"itemlist"));
                    s.check(s.mc.gui.screen() instanceof LusScreen,"Item list search opens ordinary ClickGUI settings, not a dedicated catalogue");parent=(LusScreen)s.mc.gui.screen();
                    if(style==ClickGuiConfig.Style.SIDEBAR)s.check(get(parent,"section").equals("itemlist"),"sidebar selects Item list import settings");
                    else s.check(windowStates(parent).stream().anyMatch(w->w.section().equals("itemlist")),"dropdown opens Item list import settings");
                }
                for(String feature:List.of("chathistory")) {
                    var parent=new LusScreen();s.mc.gui.setScreen(parent);settle(parent);
                    String label=style+" "+language+" "+feature;
                    // Exercise the actual category/sidebar click, not openDirectFeature by reflection.
                    if(style==ClickGuiConfig.Style.SIDEBAR)revealSidebar(s,parent,feature);
                    var before=snapshot(parent);
                    if(style==ClickGuiConfig.Style.SIDEBAR)click(s,parent,sidebarButton(parent,feature));
                    else clickCategory(s,parent,feature,com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
                    checkPage(s,parent,feature,label+" direct");
                    s.mc.gui.screen().onClose();checkReturn(s,parent,before,label+" direct");

                    if(style==ClickGuiConfig.Style.DROPDOWN)seedWindow(parent);
                    // Keep the search active while opening, then verify exact text/scroll restoration.
                    String query=feature.equals("chathistory")?"Chat History":"Item list";
                    search(parent).setValue(query);render(s,parent);
                    before=snapshot(parent);
                    click(s,parent,searchButton(parent,feature));
                    checkPage(s,parent,feature,label+" search");
                    s.mc.gui.screen().onClose();checkReturn(s,parent,before,label+" search");
                    search(parent).setValue("");render(s,parent);
                    s.check(windowStates(parent).equals(before.windows()),label+" leaving search restores existing floating settings");
                }
            }
        } finally {
            s.mc.gui.setScreen(null);OrbHudClient.config=previousConfig;s.mc.gui.setScreen(previousScreen);
        }
    }

    private static void checkPage(VisualSmoke s,LusScreen parent,String feature,String label)throws Exception {
        var page=s.mc.gui.screen();
        String expected=feature.equals("chathistory")?"dev.sanctuaryorbs.chat.ChatHistoryScreen":"ChatHistoryScreen";
        s.check(page!=null&&page.getClass().getName().equals(expected),label+" opens its dedicated page immediately");
        s.check(page!=parent&&!(page instanceof LusScreen),label+" does not open an empty settings page");
        s.check(windowStates(parent).stream().noneMatch(w->w.section().equals("chathistory")||w.section().equals("itemlist")),label+" never creates an empty floating window");
        var state=render(s,page);
        s.check(!TooltipFixSmoke.text(state).isEmpty(),label+" extracts actual native page text");
        if(feature.equals("itemlist")&&!FabricLoader.getInstance().isModLoaded("roughlyenoughitems")) {
            String text=String.join(" ",TooltipFixSmoke.text(state));
            s.check(text.toLowerCase(java.util.Locale.ROOT).contains("rei"),label+" remains usable without REI and displays its dependency guidance");
        }
    }
    private static void checkReturn(VisualSmoke s,LusScreen parent,ParentState before,String label)throws Exception {
        s.check(s.mc.gui.screen()==parent,label+" returns to the same parent screen instance");
        render(s,parent);var after=snapshot(parent);
        s.check(after.search().equals(before.search())&&close(after.scroll(),before.scroll()),label+" restores search text and result scroll");
        s.check(close(after.sidebarScroll(),before.sidebarScroll()),label+" restores sidebar scroll");
        s.check(after.windows().equals(before.windows()),label+" preserves floating window identity, geometry and scroll");
    }
    private static ParentState snapshot(LusScreen parent)throws Exception {
        return new ParentState(search(parent).getValue(),rows(parent).scrollAmount(),(double)get(parent,"sidebarScroll"),windowStates(parent));
    }
    private static List<WindowState> windowStates(LusScreen parent)throws Exception {
        var result=new ArrayList<WindowState>();
        for(Object window:(List<?>)get(parent,"windows")) {
            var rows=(AbstractSelectionList<?>)get(window,"list");
            result.add(new WindowState(window,(String)get(window,"section"),(int)get(window,"x"),(int)get(window,"y"),
                (int)get(window,"w"),(int)get(window,"h"),rows.scrollAmount()));
        }
        return List.copyOf(result);
    }
    private static void seedWindow(LusScreen parent)throws Exception {
        var open=LusScreen.class.getDeclaredMethod("openWindow",String.class);open.setAccessible(true);open.invoke(parent,"clickgui");
        var windows=(List<?>)get(parent,"windows");var window=windows.getFirst();
        // Non-default geometry and a scrolled settings list make restoration checks meaningful.
        set(window,"x",8);set(window,"y",8);set(window,"w",Math.min(260,parent.width-16));set(window,"h",Math.min(220,parent.height-56));
        var position=LusScreen.class.getDeclaredMethod("positionWindow",window.getClass());position.setAccessible(true);position.invoke(parent,window);
        ((AbstractSelectionList<?>)get(window,"list")).setScrollAmount(55);
    }
    private static void revealSidebar(VisualSmoke s,LusScreen parent,String feature)throws Exception {
        int x=(int)get(parent,"left")+20,y=(int)get(parent,"top")+70;
        for(int i=0;i<40;i++) {
            render(s,parent);var button=sidebarButton(parent,feature);
            if(button.active&&button.visible)return;
            parent.mouseScrolled(x,y,0,-1);
        }
        throw new AssertionError("Cannot scroll to native sidebar feature "+feature);
    }
    private static AbstractWidget sidebarButton(LusScreen parent,String feature){
        String label=UiText.of(LusScreen.sectionKey(feature)).getString();
        return parent.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast)
            .filter(widget->widget.getMessage().getString().equals(label)).findFirst().orElseThrow();
    }
    private static AbstractWidget searchButton(LusScreen parent,String feature)throws Exception {
        String label=UiText.of(LusScreen.sectionKey(feature)).getString();
        for(Object row:rows(parent).children())for(Object widget:(List<?>)get(row,"widgets"))
            if(widget instanceof AbstractWidget candidate&&candidate.getMessage().getString().equals(label))return candidate;
        throw new AssertionError("No actual search-result button for "+feature);
    }
    private static void clickCategory(VisualSmoke s,LusScreen parent,String feature,int button)throws Exception {
        for(Object category:(List<?>)get(parent,"categories")) {
            var features=(List<?>)get(category,"features");int index=features.indexOf(feature);if(index<0)continue;
            int x=(int)get(category,"x"),y=(int)get(category,"y");
            click(s,parent,x+12,y+24+(index+.5)*FontSizing.height(23),button);return;
        }
        throw new AssertionError("No actual dropdown category entry for "+feature);
    }
    private static void click(VisualSmoke s,LusScreen parent,AbstractWidget widget){
        s.check(widget.visible&&widget.active,"native direct-feature target is visible and interactive");
        click(s,parent,widget.getX()+widget.getWidth()/2d,widget.getY()+widget.getHeight()/2d,com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT);
    }
    private static void click(VisualSmoke s,LusScreen parent,double x,double y,int button){
        var event=new MouseButtonEvent(x,y,new MouseButtonInfo(button,0));
        s.check(parent.mouseClicked(event,false),"native direct-feature input is consumed");parent.mouseReleased(event);
    }
    private static GuiRenderState render(VisualSmoke s,Screen screen){
        var state=new GuiRenderState();screen.extractRenderState(new GuiGraphicsExtractor(s.mc,state,0,0),0,0,0);return state;
    }
    private static EditBox search(LusScreen parent)throws Exception{return (EditBox)get(parent,"search");}
    private static AbstractSelectionList<?> rows(LusScreen parent)throws Exception{return (AbstractSelectionList<?>)get(parent,"rows");}
    private static void settle(LusScreen parent)throws Exception{set(parent,"motion",new UiMotion(System.nanoTime()-UiMotion.OPEN-1));}
    private static boolean close(double a,double b){return Math.abs(a-b)<.01;}
    private static Object get(Object target,String name)throws Exception{return field(target.getClass(),name).get(target);}
    private static void set(Object target,String name,Object value)throws Exception{field(target.getClass(),name).set(target,value);}
    private static Field field(Class<?> type,String name)throws Exception{var field=type.getDeclaredField(name);field.setAccessible(true);return field;}
}
