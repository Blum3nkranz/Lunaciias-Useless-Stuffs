package dev.sanctuaryorbs;

import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;

/** Only server-observed reward identities are offered; no invented enchantment tiers or market rankings. */
public final class RareRewardScreen extends Screen {
    private final Screen parent;
    private EditBox search;
    private final List<UiTheme.FlatButton> entries=new ArrayList<>();
    private double scroll;
    public RareRewardScreen(Screen parent){super(UiText.of("experiments.rare_list"));this.parent=parent;}
    @Override protected void init(){
        UiTheme.apply();search=new UiTheme.RoundedEditBox(font,Math.max(4,width/2-150),28,300,22,UiText.of("search.title"));addRenderableWidget(search);search.setResponder(s->{scroll=0;rebuild();});
        var done=new UiTheme.FlatButton(UiText.of("hud.editor.done"),this::onClose);done.setRectangle(80,22,width/2-40,height-28);addRenderableWidget(done);rebuild();
    }
    private void rebuild(){for(var button:entries)removeWidget(button);entries.clear();
        var c=OrbHudClient.config.experiments;var catalog=new TreeMap<>(c.rareCatalog);catalog.putAll(AutoExperiments.rareRewards());String query=search.getValue().toLowerCase(Locale.ROOT);
        for(var entry:catalog.entrySet())if((entry.getValue()+" "+entry.getKey()).toLowerCase(Locale.ROOT).contains(query)){
            var button=new UiTheme.FlatButton(Component.literal(displayName(entry.getValue())),()->{if(!c.rareRewards.remove(entry.getKey()))c.rareRewards.add(entry.getKey());OrbHudClient.config.save();rebuild();});button.selected=c.rareRewards.contains(entry.getKey());entries.add(button);addRenderableWidget(button);
        }layout();
    }
    static String displayName(String name){return name.replaceAll("(?i)^\\d+\\s*[x×]\\s+|\\s+[x×]\\s*\\d+$","").strip();}
    private void layout(){int h=FontSizing.height(26),available=Math.max(1,height-98);scroll=Math.clamp(scroll,0,Math.max(0,entries.size()*h-available));for(int i=0;i<entries.size();i++){var b=entries.get(i);int y=58+i*h-(int)scroll;b.setRectangle(Math.min(400,width-16),h-3,Math.max(8,width/2-200),y);b.visible=y>=56&&y+h<=height-36;}}
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){scroll-=vertical*30;layout();return true;}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float delta){UiTheme.apply();g.fill(0,0,width,height,UiTheme.BG);g.centeredText(font,getTitle(),width/2,10,UiTheme.TEXT);if(entries.isEmpty())g.centeredText(font,UiText.of("experiments.rare_empty"),width/2,65,UiTheme.MUTED);super.extractRenderState(g,x,y,delta);}
    @Override public void onClose(){OrbHudClient.config.save();minecraft.gui.setScreen(parent);}
}
