package dev.sanctuaryorbs;

import java.util.IdentityHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

/** Shared container/HUD search. Query parsing and item text extraction are cached, never per glyph. */
public final class InventorySearch {
    private static String query="",calculation="";
    private static InventoryQuery compiled=InventoryQuery.compile("",true);
    private static boolean caseMode=true,loreMode=true;
    private static EditBox field;
    private static Object owner;
    private record Match(ItemStack snapshot,boolean matched){}
    private static final IdentityHashMap<ItemStack,Match> cache=new IdentityHashMap<>();
    public static void reset(){field=null;owner=null;cache.clear();}
    public static String query(){return query;}
    public static void setQuery(String value){query=value;recompile();}
    private static void recompile(){var c=OrbHudClient.config.inventorySearch;caseMode=c.ignoreCase;loreMode=c.lore;compiled=InventoryQuery.compile(query,caseMode);calculation=InventoryQuery.calculate(query);cache.clear();}
    public static boolean matches(ItemStack item){
        if(OrbHudClient.config==null||!OrbHudClient.config.inventorySearch.enabled||query.isBlank()||item.isEmpty())return false;
        var c=OrbHudClient.config.inventorySearch;if(caseMode!=c.ignoreCase||loreMode!=c.lore)recompile();
        var entry=cache.get(item);if(entry!=null&&ItemStack.matches(entry.snapshot,item))return entry.matched;
        String text=item.getHoverName().getString();if(c.lore)for(var line:item.getOrDefault(DataComponents.LORE,ItemLore.EMPTY).lines())text+='\n'+line.getString();
        boolean found=compiled.matches(AdventureFeatures.clean(text));if(cache.size()>2048)cache.clear();cache.put(item,new Match(item.copy(),found));return found;
    }
    public static void highlight(GuiGraphicsExtractor g,ItemStack item,int x,int y){if(matches(item)){
        int color=OrbHudClient.config.inventorySearch.color|0xff000000;g.fill(x,y,x+16,y+16,(color&0xffffff)|0x28000000);
        g.fill(x,y,x+16,y+1,color);g.fill(x,y+15,x+16,y+16,color);g.fill(x,y,x+1,y+16,color);g.fill(x+15,y,x+16,y+16,color);
    }}
    public static boolean active(){return OrbHudClient.config!=null&&OrbHudClient.config.inventorySearch.enabled&&Minecraft.getInstance().screen instanceof AbstractContainerScreen<?>;}
    private static EditBox field(){
        var mc=Minecraft.getInstance();if(field==null||owner!=mc.screen){owner=mc.screen;field=new UiTheme.RoundedEditBox(mc.font,200,22,UiText.of("search.title"));field.setMaxLength(512);field.setValue(query);field.setResponder(InventorySearch::setQuery);}
        var r=HudLayout.resolve(OrbHudClient.config,mc.getWindow().getGuiScaledWidth(),mc.getWindow().getGuiScaledHeight()).bounds(HudComponent.SEARCH);
        field.setRectangle((int)r.width(),(int)r.height(),(int)r.x(),(int)r.y());return field;
    }
    public static boolean focused(){return active()&&field().isFocused();}
    public static boolean hit(double x,double y){return active()&&field().isMouseOver(x,y);}
    public static boolean click(MouseButtonEvent event,boolean twice){if(!active())return false;var box=field();boolean hit=box.isMouseOver(event.x(),event.y());box.setFocused(hit);return hit&&box.mouseClicked(event,twice);}
    public static boolean key(KeyEvent event){if(!active())return false;var box=field();if(event.hasControlDown()&&event.key()==70){box.setFocused(!box.isFocused());return true;}if(!box.isFocused())return false;if(event.key()==256){box.setFocused(false);return true;}box.keyPressed(event);return true;}
    public static boolean character(CharacterEvent event){return focused()&&field().charTyped(event);}
    public static void render(GuiGraphicsExtractor g,int mx,int my,float delta){if(!active())return;UiTheme.apply();var box=field();box.extractRenderState(g,mx,my,delta);
        String label=!calculation.isEmpty()?"= "+calculation:compiled.error.isEmpty()?"":UiText.of(compiled.error).getString();
        if(!label.isEmpty()){var font=Minecraft.getInstance().font;label=font.plainSubstrByWidth(label,box.getWidth());g.text(font,label,box.getX(),Math.max(2,box.getY()-FontSizing.height(12)),UiTheme.ACCENT,true);}
    }
    public static void renderEditor(GuiGraphicsExtractor g){if(!OrbHudClient.config.inventorySearch.enabled)return;UiTheme.apply();var r=HudLayout.resolve(OrbHudClient.config,g.guiWidth(),g.guiHeight()).bounds(HudComponent.SEARCH);NativeUi.rounded(g,(int)r.x(),(int)r.y(),(int)r.width(),(int)r.height(),5,UiTheme.CARD,false);g.text(Minecraft.getInstance().font,UiText.of("search.title"),(int)r.x()+6,(int)r.y()+6,UiTheme.TEXT,false);}
}
