package dev.sanctuaryorbs;

import java.util.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/** Observed server reward identities plus manually added custom whitelist entries. */
public final class RareRewardScreen extends Screen {
    private record Row(UiTheme.FlatButton toggle,UiTheme.FlatButton remove){}
    private final Screen parent;
    private EditBox search;
    private UiTheme.FlatButton addButton;
    private final List<Row> rows=new ArrayList<>();
    private double scroll;
    public RareRewardScreen(Screen parent){super(UiText.of("experiments.rare_list"));this.parent=parent;}
    @Override protected void init(){
        UiTheme.apply();
        int addW=76,boxW=Math.min(280,Math.max(120,width-addW-22)),startX=Math.max(8,width/2-(boxW+6+addW)/2);
        search=new UiTheme.RoundedEditBox(font,startX,28,boxW,22,UiText.of("experiments.rare_input"));
        search.setMaxLength(120);
        search.setHint(UiText.of("experiments.rare_input"));
        addRenderableWidget(search);
        search.setResponder(s->{scroll=0;rebuild();});
        addButton=new UiTheme.FlatButton(UiText.of("experiments.rare_add"),this::addCustom);
        addButton.setRectangle(addW,22,startX+boxW+6,28);
        addRenderableWidget(addButton);
        var done=new UiTheme.FlatButton(UiText.of("hud.editor.done"),this::onClose);done.setRectangle(80,22,width/2-40,height-28);addRenderableWidget(done);rebuild();
    }
    void addCustom(){
        String raw=search.getValue().strip();
        String norm=SuperpairsHandler.normalizeRareKey(raw);
        if(norm.isEmpty())return;
        String key=SuperpairsHandler.CUSTOM_PREFIX+norm;
        var c=OrbHudClient.config.experiments;
        c.rareCatalog.put(key,raw);
        if(!c.rareRewards.contains(key))c.rareRewards.add(key);
        OrbHudClient.config.save();
        search.setValue("");
        scroll=0;
        rebuild();
    }
    private void rebuild(){
        for(var row:rows){removeWidget(row.toggle);if(row.remove!=null)removeWidget(row.remove);}
        rows.clear();
        if(addButton!=null)addButton.active=!SuperpairsHandler.normalizeRareKey(search.getValue()).isEmpty();
        var c=OrbHudClient.config.experiments;var catalog=new TreeMap<>(c.rareCatalog);catalog.putAll(AutoExperiments.rareRewards());
        for(String key:c.rareRewards)if(key.startsWith(SuperpairsHandler.CUSTOM_PREFIX))catalog.putIfAbsent(key,key.substring(SuperpairsHandler.CUSTOM_PREFIX.length()));
        String query=search.getValue().toLowerCase(Locale.ROOT);
        for(var entry:catalog.entrySet())if((entry.getValue()+" "+entry.getKey()).toLowerCase(Locale.ROOT).contains(query)){
            String key=entry.getKey();
            var toggle=new UiTheme.FlatButton(Component.literal(displayName(entry.getValue())),()->{if(!c.rareRewards.remove(key))c.rareRewards.add(key);OrbHudClient.config.save();rebuild();});
            toggle.selected=c.rareRewards.contains(key);
            addRenderableWidget(toggle);
            UiTheme.FlatButton remove=null;
            if(key.startsWith(SuperpairsHandler.CUSTOM_PREFIX)){
                remove=new UiTheme.FlatButton(Component.literal("×"),()->{c.rareRewards.remove(key);c.rareCatalog.remove(key);OrbHudClient.config.save();rebuild();});
                addRenderableWidget(remove);
            }
            rows.add(new Row(toggle,remove));
        }
        layout();
    }
    static String displayName(String name){return name.replaceAll("(?i)^\\d+\\s*[x×]\\s+|\\s+[x×]\\s*\\d+$","").strip();}
    private void layout(){
        int h=FontSizing.height(26),available=Math.max(1,height-98);
        scroll=Math.clamp(scroll,0,Math.max(0,rows.size()*h-available));
        int rowW=Math.min(400,width-16),rowX=Math.max(8,width/2-rowW/2),delW=24;
        for(int i=0;i<rows.size();i++){
            var row=rows.get(i);int y=58+i*h-(int)scroll;boolean visible=y>=56&&y+h<=height-36;
            if(row.remove!=null){row.toggle.setRectangle(rowW-delW-4,h-3,rowX,y);row.remove.setRectangle(delW,h-3,rowX+rowW-delW,y);row.remove.visible=visible;}
            else row.toggle.setRectangle(rowW,h-3,rowX,y);
            row.toggle.visible=visible;
        }
    }
    @Override public boolean keyPressed(KeyEvent event){
        if(search!=null&&search.isFocused()&&(event.key()==InputConstants.KEY_RETURN||event.key()==InputConstants.KEY_NUMPADENTER)&&addButton!=null&&addButton.active){addCustom();return true;}
        return super.keyPressed(event);
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){scroll-=vertical*30;layout();return true;}
    @Override public void extractRenderState(GuiGraphicsExtractor g,int x,int y,float delta){UiTheme.apply();g.fill(0,0,width,height,UiTheme.BG);g.centeredText(font,getTitle(),width/2,10,UiTheme.TEXT);if(rows.isEmpty())g.centeredText(font,UiText.of("experiments.rare_empty"),width/2,65,UiTheme.MUTED);super.extractRenderState(g,x,y,delta);}
    @Override public void onClose(){OrbHudClient.config.save();minecraft.gui.setScreen(parent);}
}
