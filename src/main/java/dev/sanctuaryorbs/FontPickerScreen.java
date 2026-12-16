package dev.sanctuaryorbs;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Searchable catalogue of Modern UI's registered fonts and user font files. */
public final class FontPickerScreen extends Screen {
    private final Screen parent;private final Consumer<String> selected;private final List<String> names;
    private int x,y,w,h;private UiTheme.RoundedEditBox search;private FontRows rows;
    public FontPickerScreen(Screen parent,boolean chinese,Consumer<String> selected){super(UiText.of(chinese?"ui.fonts.chinese":"ui.fonts.latin"));this.parent=parent;this.selected=selected;names=GlobalFonts.choices(chinese);}
    protected void init(){
        w=Math.min(440,width-20);h=Math.min(360,height-20);x=(width-w)/2;y=(height-h)/2;
        int extra=FontSizing.extraHeight();
        search=addRenderableWidget(new UiTheme.RoundedEditBox(font,x+14,y+33+extra,w-28,FontSizing.height(20),UiText.of("ui.fonts.search")));search.setHint(UiText.of("ui.fonts.search"));
        rows=addRenderableWidget(new FontRows(w-28,h-103-3*extra,y+61+2*extra));rows.setX(x+14);
        search.setResponder(query->rows.populate(query));rows.populate("");
        var inherit=new UiTheme.FlatButton(UiText.of("ui.fonts.inherit"),()->choose(""));inherit.setRectangle((w-32)/2,FontSizing.height(22),x+14,y+h-31-extra);addRenderableWidget(inherit);
        var cancel=new UiTheme.FlatButton(UiText.of("ui.cancel"),this::onClose);cancel.setRectangle((w-32)/2,FontSizing.height(22),x+w/2+2,y+h-31-extra);addRenderableWidget(cancel);
    }
    private void choose(String name){selected.accept(name);onClose();}
    public void onClose(){minecraft.gui.setScreen(parent);}
    public boolean isPauseScreen(){return false;}
    public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float dt){NvgUi.begin(g);try{
        NvgUi.rounded(g,0,0,width,height,0,0xe0080a0f);NvgUi.rounded(g,x,y,w,h,8,UiTheme.BG);UiTheme.border(g,x,y,w,h,UiTheme.BORDER);
        g.text(font,title,x+14,y+14,UiTheme.TEXT,false);
        for(var child:children())if(child instanceof Renderable r)r.extractRenderState(g,mx,my,dt);
    }finally{NvgUi.end();}}
    private final class FontRows extends ContainerObjectSelectionList<FontRow>{
        FontRows(int w,int h,int top){super(FontPickerScreen.this.minecraft,w,h,top,FontSizing.height(28));centerListVertically=false;}
        public int getRowWidth(){return getWidth()-8;}
        protected int scrollBarX(){return getRight()-6;}
        protected void extractScrollbar(GuiGraphicsExtractor g,int mx,int my){
            if(scrollable())NativeUi.scrollbar(g,scrollBarX(),getY(),getHeight(),scrollBarY(),scrollerHeight(),isOverScrollbar(mx,my));
        }
        protected void extractListBackground(GuiGraphicsExtractor g){}protected void extractListSeparators(GuiGraphicsExtractor g){}
        void populate(String query){clearEntries();for(String name:names)if(name.toLowerCase(java.util.Locale.ROOT).contains(query.toLowerCase(java.util.Locale.ROOT)))addEntry(new FontRow(name,query));}
    }
    private final class FontRow extends ContainerObjectSelectionList.Entry<FontRow>{
        final UiTheme.FlatButton button;
        FontRow(String name,String query){button=new UiTheme.FlatButton(Component.literal(name),()->choose(name));button.searchTerms=query;button.setTooltip(Tooltip.create(Component.literal(name)));}
        public void extractContent(GuiGraphicsExtractor g,int mx,int my,boolean hover,float dt){button.setRectangle(getContentWidth()-4,FontSizing.height(24),getContentX()+2,getContentY());button.extractRenderState(g,mx,my,dt);}
        public List<? extends GuiEventListener> children(){return List.of(button);}public List<? extends NarratableEntry> narratables(){return List.of(button);}
    }
}
