package dev.sanctuaryorbs;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.ColoredRectangleRenderState;
import net.minecraft.client.renderer.state.gui.GuiElementRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemLore;
import dev.sanctuaryorbs.core.RarityBackgroundBridge;

/** Optional-mod tests run only inside the muted isolated client; all provider state is restored. */
public final class RarityBridgeSmoke {
    private RarityBridgeSmoke(){}
    public static void run(BiConsumer<Boolean,String> check) throws Exception {
        boolean hasDev=FabricLoader.getInstance().isModLoaded("devonian");
        boolean hasNoamm=FabricLoader.getInstance().isModLoaded("noammaddons");
        var undo=new ArrayList<Restore>();
        var item=new ItemStack(Items.DIAMOND_SWORD);
        item.set(DataComponents.CUSTOM_NAME,Component.literal("LUS rarity fixture").withStyle(ChatFormatting.GOLD));
        // Hypixel rarity lore disables italic explicitly; vanilla ItemLore otherwise adds §o.
        // Noamm requires the actual §6§lLEGENDARY sequence and rejects §6§l§oLEGENDARY.
        item.set(DataComponents.LORE,new ItemLore(List.of(Component.literal("LEGENDARY SWORD")
            .withStyle(ChatFormatting.GOLD,ChatFormatting.BOLD).withStyle(style->style.withItalic(false)))));
        try {
            Flag devEnabled=null,noammEnabled=null;Setting devHotbar=null,noammHotbar=null,devMode=null,noammMode=null;
            if(hasDev) {
                Class<?> type=Class.forName("com.github.synnerz.devonian.features.misc.inventory.ItemRarityBackground");
                Object feature=type.getField("INSTANCE").get(null);
                // isEnabled() reads this field. Do not register unrelated event listeners or save config.
                devEnabled=flag(feature,"isRegistered",undo);devEnabled.set(false);
                devMode=setting(readStatic(type,"SETTING_RENDER_MODE"),undo);devMode.set(1);
                setting(readStatic(type,"SETTING_RENDER_OPACITY"),undo).set(.85d);
                devHotbar=setting(readStatic(type,"SETTING_RENDER_HOTBAR"),undo);devHotbar.set(true);
            }
            if(hasNoamm) {
                Class<?> type=null;
                for(String name:new String[]{"com.github.noamm9.features.impl.general.ItemRarityFeature","com.github.noamm9.features.impl.general.FEAT_ItemRarity"}) {
                    try {type=Class.forName(name);break;}catch(ClassNotFoundException ignored){}
                }
                if(type==null)throw new ClassNotFoundException("com.github.noamm9.features.impl.general.ItemRarityFeature");
                Object feature=type.getField("INSTANCE").get(null);
                noammEnabled=flag(feature,"enabled",undo);noammEnabled.set(false);
                Field world=Class.forName("com.github.noamm9.utils.location.LocationUtils").getField("inSkyblock");
                Object previous=world.get(null);undo.add(()->world.set(null,previous));world.set(null,true);
                Class<?> items=Class.forName("com.github.noamm9.utils.items.ItemUtils");
                Object rarity=items.getMethod("getRarity",ItemStack.class).invoke(items.getField("INSTANCE").get(null),item);
                check.accept(((Enum<?>)rarity).name().equals("LEGENDARY"),"Noamm identifies explicit non-italic server-style rarity lore");
                Method find=type.getMethod("getSettingByName",String.class);
                noammMode=setting(find.invoke(feature,"Rarity Style"),undo);noammMode.set(0);
                setting(find.invoke(feature,"Rarity Opacity"),undo).set(25f);
                setting(find.invoke(feature,"Color Style"),undo).set(0);
                noammHotbar=setting(find.invoke(feature,"Draw on Hotbar"),undo);noammHotbar.set(true);
                @SuppressWarnings("unchecked") var slots=(Map<Object,Object>)readStatic(Class.forName("com.github.noamm9.utils.render.Render2D"),"slotHighlights");
                var snapshot=Map.copyOf(slots);undo.add(()->{slots.clear();slots.putAll(snapshot);});slots.clear();
            }
            check.accept(capture(item,30,30,false,1).isEmpty(),"rarity bridge with providers disabled has no background geometry");
            List<Integer> devColors=List.of();
            if(hasDev) {
                devEnabled.set(true);
                var result=capture(item,55,30,false,1);
                check.accept(visible(result),"Devonian installed rarity style emits visible native background geometry");
                check.accept(healthy("devonian"),"Devonian cached private renderer bridge resolves without failure");
                devColors=colors(result);
                for(int style=0;style<4;style++) {
                    devMode.set(style);int x=30+30*style;
                    check.accept(scaledGeometry(capture(item,x,180,false,1.5f),x,180),
                        "Devonian rarity style "+style+" retains absolute position and 150 percent scale");
                }
                devMode.set(1);
                devHotbar.set(false);
                check.accept(capture(item,80,30,true,1).isEmpty(),"Devonian hotbar rarity setting disables only replacement hotbar backgrounds");
                check.accept(visible(capture(item,105,30,false,1)),"Devonian inventory rarity remains when hotbar setting is off");
                devHotbar.set(true);
                check.accept(visible(capture(item,130,30,true,1)),"Devonian hotbar rarity setting resumes without recreating bridge");
                devEnabled.set(false);
            }
            List<Integer> noammColors=List.of();
            if(hasNoamm) {
                noammEnabled.set(true);
                var result=capture(item,30,70,false,1);
                check.accept(visible(result),"Noamm installed rarity style emits visible native background geometry");
                check.accept(healthy("noamm"),"Noamm cached public renderer bridge resolves without failure");
                noammColors=colors(result);
                for(int style=0;style<4;style++) {
                    noammMode.set(style);int x=180+30*style;
                    check.accept(scaledGeometry(capture(item,x,180,false,1.5f),x,180),
                        "Noamm rarity style "+style+" retains absolute position and 150 percent scale");
                }
                noammMode.set(0);
                noammHotbar.set(false);
                check.accept(capture(item,55,70,true,1).isEmpty(),"Noamm hotbar rarity setting disables only replacement hotbar backgrounds");
                check.accept(visible(capture(item,80,70,false,1)),"Noamm inventory rarity remains when hotbar setting is off");
                noammHotbar.set(true);
                check.accept(visible(capture(item,105,70,true,1)),"Noamm hotbar rarity setting resumes without recreating bridge");
                var state=new GuiRenderState();var g=new GuiGraphicsExtractor(Minecraft.getInstance(),state,0,0);
                draw(g,item,100,130,1,false);draw(g,item,160,130,1.5f,false);
                var geometry=elements(state);
                check.accept(geometry.size()==2&&geometry.get(0).bounds().left()==100&&geometry.get(1).bounds().left()==160,
                    "Noamm accepts distinct absolute coordinates for independently positioned panels");
                check.accept(geometry.get(0).bounds().width()==16&&geometry.get(1).bounds().width()==24,
                    "Noamm rarity geometry follows native 100 and 150 percent slot scaling");
            }
            if(hasDev&&hasNoamm) {
                check.accept(!devColors.equals(noammColors),"rarity fixture providers use distinguishable opacity settings");
                devEnabled.set(true);
                check.accept(colors(capture(item,200,70,false,1)).equals(devColors),"both installed providers render Devonian once without overlapping Noamm color");
                devEnabled.set(false);
                check.accept(colors(capture(item,225,70,false,1)).equals(noammColors),"disabling Devonian immediately falls back to enabled Noamm");
            }
            if(!hasDev&&!hasNoamm)check.accept(readStatic(RarityBackgroundBridge.class,"devonian")==null&&readStatic(RarityBackgroundBridge.class,"noamm")==null,
                "inventory renderer has no hard dependency on optional rarity mods");
            System.out.println("LUS_RARITY_BRIDGE_SMOKE devonian="+hasDev+" noamm="+hasNoamm);
        } finally {
            for(int i=undo.size()-1;i>=0;i--)undo.get(i).run();
        }
    }
    private static List<GuiElementRenderState> capture(ItemStack item,int x,int y,boolean hotbar,float scale) {
        var state=new GuiRenderState();var g=new GuiGraphicsExtractor(Minecraft.getInstance(),state,0,0);
        draw(g,item,x,y,scale,hotbar);return elements(state);
    }
    private static void draw(GuiGraphicsExtractor g,ItemStack item,int x,int y,float scale,boolean hotbar) {
        g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(scale,scale);g.pose().translate(-x,-y);
        RarityBackgroundBridge.draw(g,item,x,y,hotbar);g.pose().popMatrix();
    }
    private static List<GuiElementRenderState> elements(GuiRenderState state) {
        var result=new ArrayList<GuiElementRenderState>();state.forEachElement(result::add,GuiRenderState.TraverseRange.ALL);return result;
    }
    private static boolean visible(List<GuiElementRenderState> elements) {
        return !elements.isEmpty()&&elements.stream().allMatch(e->e.bounds()!=null&&e.bounds().width()>0&&e.bounds().height()>0)
            &&elements.stream().anyMatch(e->e instanceof ColoredRectangleRenderState r&&(r.col1()>>>24)>0);
    }
    private static boolean scaledGeometry(List<GuiElementRenderState> elements,int x,int y) {
        // Circle modes emit textured quads/blits, while the other modes emit colored rectangles.
        if(elements.isEmpty()||elements.stream().anyMatch(e->e.bounds()==null))return false;
        int left=Integer.MAX_VALUE,top=Integer.MAX_VALUE,right=Integer.MIN_VALUE,bottom=Integer.MIN_VALUE;
        for(var element:elements) {
            var b=element.bounds();if(b.width()<=0||b.height()<=0)return false;
            left=Math.min(left,b.left());top=Math.min(top,b.top());right=Math.max(right,b.right());bottom=Math.max(bottom,b.bottom());
        }
        return Math.abs(left-x)<=1&&Math.abs(top-y)<=1&&Math.abs(right-left-24)<=1&&Math.abs(bottom-top-24)<=1;
    }
    private static List<Integer> colors(List<GuiElementRenderState> elements) {
        return elements.stream().filter(e->e instanceof ColoredRectangleRenderState).map(e->((ColoredRectangleRenderState)e).col1()).toList();
    }
    private static boolean healthy(String name) throws Exception {
        Object provider=readStatic(RarityBackgroundBridge.class,name);return provider!=null&&!field(provider,"failed").getBoolean(provider);
    }
    private static Object readStatic(Class<?> type,String name) throws Exception {var f=type.getDeclaredField(name);f.setAccessible(true);return f.get(null);}
    private static Field field(Object target,String name) throws NoSuchFieldException {
        for(Class<?> type=target.getClass();type!=null;type=type.getSuperclass())try {var f=type.getDeclaredField(name);f.setAccessible(true);return f;}catch(NoSuchFieldException ignored){}
        throw new NoSuchFieldException(name);
    }
    private static Flag flag(Object target,String name,List<Restore> undo) throws Exception {
        var f=field(target,name);boolean old=f.getBoolean(target);undo.add(()->f.setBoolean(target,old));return value->f.setBoolean(target,value);
    }
    private static Setting setting(Object target,List<Restore> undo) throws Exception {
        // Noamm's public setter invokes change listeners; a fixture must not save or trigger them.
        Field value=field(target,"value");Object old=value.get(target);
        undo.add(()->value.set(target,old));return next->value.set(target,next);
    }
    @FunctionalInterface private interface Flag {void set(boolean value) throws Exception;}
    @FunctionalInterface private interface Setting {void set(Object value) throws Exception;}
    @FunctionalInterface private interface Restore {void run() throws Exception;}
}
