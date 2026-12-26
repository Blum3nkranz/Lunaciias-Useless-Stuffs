package dev.sanctuaryorbs;

import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.state.gui.BlitRenderState;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudEditorScreen;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.hud.HudSelection;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.hud.OrbRenderer;
import dev.sanctuaryorbs.ui.ClickGuiConfig;
import dev.sanctuaryorbs.ui.LusScreen;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiText;

/** Native editor/input and extraction fixtures. Runs exclusively after the isolated local world exists. */
public final class HudMoveSmoke {
    private final VisualSmoke smoke;
    private LusScreen parent;
    private List<String> windowsBefore=List.of();
    private double searchScroll;
    private CompletableFuture<Void> reload;
    private HudMoveSmoke(VisualSmoke smoke){this.smoke=smoke;}
    public static void enqueue(VisualSmoke smoke){new HudMoveSmoke(smoke).enqueue();}
    private void enqueue(){
        smoke.steps.add(()->{
            smoke.check(smoke.mc.hasSingleplayerServer()&&smoke.mc.player!=null,"HUD fixtures run only in isolated local world");
            OrbHudClient.config=new OrbConfig();var c=OrbHudClient.config;c.animate=false;c.language=UiLanguage.EN_US;
            c.inventoryHud.enabled=c.inventoryHud.equipment=c.inventoryHud.replaceHotbar=true;
            smoke.mc.options.guiScale().set(2);smoke.mc.resizeGui();populateInventory();
            smoke.check(smoke.mc.options.getSoundSourceVolume(net.minecraft.sounds.SoundSource.MASTER)==0,"HUD isolated client master volume is muted");
            EquipmentPetSmoke.run(smoke::check);RarityBridgeSmoke.run(smoke::check);
            smoke.mc.gui.setScreen(new HudEditorScreen(null));arrange();
        });
        smoke.steps.add(()->{var s=extract(true);smoke.check(s.items==45,"inventory hotbar armor and retained equipment/pet extract forty-five models without offhand slot");smoke.shot("hud-seven-components-before-move");});
        for(var style:ClickGuiConfig.Style.values())for(var language:List.of(UiLanguage.ZH_CN,UiLanguage.EN_US)){
            smoke.steps.add(()->{OrbHudClient.config.clickGui.style=style;OrbHudClient.config.language=language;smoke.mc.gui.setScreen(new LusScreen("hud",null,false,"hud.inventory.enabled"));});
            smoke.steps.add(()->{
                Object rows=VisualSmoke.field(smoke.mc.gui.screen(),"rows");
                if(style==ClickGuiConfig.Style.DROPDOWN)rows=VisualSmoke.field(((List<?>)VisualSmoke.field(smoke.mc.gui.screen(),"windows")).getFirst(),"list");
                var keys=new HashSet<String>();
                for(Object row:((net.minecraft.client.gui.components.AbstractSelectionList<?>)rows).children())keys.add((String)VisualSmoke.field(row,"key"));
                smoke.check(keys.containsAll(List.of("hud.opacity","hud.inventory.enabled","hud.inventory.equipment","hud.inventory.color","hud.inventory.opacity","hud.inventory.overall_opacity","hud.inventory.size","hud.hotbar.enabled","hud.hotbar.color","hud.hotbar.opacity","hud.hotbar.size")),"new HUD controls present in "+style+" "+language);
                smoke.check(!keys.contains("hud.gap"),"removed gap control absent in "+style+" "+language);
                smoke.shot("hud-settings-"+style+"-"+language);
            });
        }
        for(var style:ClickGuiConfig.Style.values()){
            smoke.steps.add(()->{OrbHudClient.config.clickGui.style=style;parent=new LusScreen("hud",null,false,"");smoke.mc.gui.setScreen(parent);});
            smoke.steps.add(()->{
                var search=(EditBox)VisualSmoke.field(parent,"search");search.setValue("HUD");
                var list=(net.minecraft.client.gui.components.AbstractSelectionList<?>)VisualSmoke.field(parent,"rows");
                list.setScrollAmount(90);searchScroll=list.scrollAmount();
                windowsBefore=windowState(parent);
                var button=(AbstractWidget)VisualSmoke.field(parent,"hudEditorButton");
                smoke.check(button.visible&&button.getRight()<search.getX(),"position button lies left of search "+style);
                click(button);smoke.check(smoke.mc.gui.screen() instanceof HudEditorScreen,"position button opens native HUD editor "+style);
            });
            smoke.steps.add(()->{
                smoke.mc.gui.screen().keyPressed(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_ESCAPE,0,0));
                smoke.check(smoke.mc.gui.screen()==parent,"editor returns exact parent screen "+style);
                smoke.check(((EditBox)VisualSmoke.field(parent,"search")).getValue().equals("HUD"),"search survives HUD editor "+style);
                smoke.check(near(((net.minecraft.client.gui.components.AbstractSelectionList<?>)VisualSmoke.field(parent,"rows")).scrollAmount(),searchScroll),"search scroll survives HUD editor "+style);
                smoke.check(windowState(parent).equals(windowsBefore),"floating window positions survive HUD editor "+style);
                ((EditBox)VisualSmoke.field(parent,"search")).setValue("");click((AbstractWidget)VisualSmoke.field(parent,"hudEditorButton"));
            });
        }
        smoke.steps.add(()->{
            arrange();var l=layout();click(l.bounds(HudComponent.HEALTH),false);click(l.bounds(HudComponent.MANA),true);
            smoke.check(selected().equals(Set.of(HudComponent.HEALTH,HudComponent.MANA)),"Ctrl left click adds second component");
            click(l.bounds(HudComponent.MANA),true);smoke.check(selected().equals(Set.of(HudComponent.HEALTH)),"Ctrl left click deselects component");
            click(l.bounds(HudComponent.MANA),true);
            var h=l.bounds(HudComponent.HEALTH);var m=l.bounds(HudComponent.MANA);
            drag(h.x()+h.width()/2,h.y()+h.height()/2,h.x()+h.width()/2+8,h.y()+h.height()/2-10,false);
            var moved=layout();smoke.check(near(moved.bounds(HudComponent.HEALTH).x(),h.x()+8)&&near(moved.bounds(HudComponent.MANA).x(),m.x()+8),"native group drag moves both selected x coordinates");
            smoke.check(near(moved.bounds(HudComponent.HEALTH).y(),h.y()-10)&&near(moved.bounds(HudComponent.MANA).y(),m.y()-10),"native group drag preserves relative y coordinates");
            smoke.mc.gui.screen().keyPressed(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_RIGHT,0,0));smoke.mc.gui.screen().keyPressed(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_UP,0,com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT));
            smoke.check(near(layout().bounds(HudComponent.HEALTH).x(),h.x()+9)&&near(layout().bounds(HudComponent.HEALTH).y(),h.y()-20),"arrow and Shift arrow nudge by one and ten pixels");
        });
        for(int direction=0;direction<4;direction++){
            final int d=direction;
            smoke.steps.add(()->{
                var r=layout().bounds(HudComponent.HEALTH);boolean reverseX=(d&1)!=0,reverseY=(d&2)!=0;
                double x1=reverseX?r.right()+2:r.x()-2,x2=reverseX?r.x()-2:r.right()+2;
                double y1=reverseY?r.bottom()+2:r.y()-2,y2=reverseY?r.y()-2:r.bottom()+2;
                drag(x1,y1,x2,y2,false);
                smoke.check(selected().equals(Set.of(HudComponent.HEALTH)),"native marquee selects Health in direction "+d);
            });
        }
        smoke.steps.add(()->{
            var l=layout();click(l.bounds(HudComponent.MANA),false);var r=l.bounds(HudComponent.HEALTH);
            drag(r.x()-2,r.y()-2,r.right()+2,r.bottom()+2,true);
            smoke.check(selected().equals(Set.of(HudComponent.HEALTH,HudComponent.MANA)),"Ctrl marquee adds to prior selection");
            click(l.bounds(HudComponent.EXPERIENCE),false);var xp=l.bounds(HudComponent.EXPERIENCE);
            drag(xp.x()+xp.width()/2,xp.y()+xp.height()/2,xp.x()+xp.width()/2+12,xp.y()+xp.height()/2-24,false);
            smoke.check(near(layout().bounds(HudComponent.EXPERIENCE).y(),xp.y()-24),"experience bar moves independently through native input");
            smoke.shot("hud-seven-components-after-group-move");
        });
        smoke.steps.add(()->{
            click(layout().bounds(HudComponent.HEALTH),false);clickEditorButton("hud.editor.reset");
            smoke.check(OrbHudClient.config.hudPositions.automatic(HudComponent.HEALTH)&&!OrbHudClient.config.hudPositions.automatic(HudComponent.MANA),"reset selected leaves other moved components intact");
            clickEditorButton("hud.editor.reset_all");
            smoke.check(OrbHudClient.config.hudPositions.positions.isEmpty(),"reset all restores automatic component layout");
            OrbHudClient.config.inventoryHud.replaceHotbar=false;
            var r=layout().bounds(HudComponent.HOTBAR);drag(r.x()+r.width()/2,r.y()+r.height()/2,r.x()+r.width()/2+15,r.y()+r.height()/2-15,false);
            smoke.check(!selected().contains(HudComponent.HOTBAR)&&OrbHudClient.config.hudPositions.automatic(HudComponent.HOTBAR),"native resource-pack hotbar cannot be selected or moved");
            OrbHudClient.config.inventoryHud.replaceHotbar=true;arrange();
        });
        smoke.steps.add(()->{
            var c=OrbHudClient.config;c.orbOpacity=1;var normal=extract(false);
            c.orbOpacity=0;var hidden=extract(false);
            smoke.check(normal.blits.size()==3&&hidden.blits.size()==1,"zero opacity removes two orb artwork crops while XP remains");
            smoke.check(normal.text.equals(hidden.text)&&normal.text.contains("5,647"),"zero orb opacity preserves exact native glyph text");
            c.orbOpacity=.5;var half=extract(false);
            smoke.check(half.blits.stream().filter(b->(b.color()>>>24)==128).count()==2,"half opacity reaches both sphere draw submissions");
            c.orbOpacity=1;smoke.mc.gui.setScreen(new Preview());
        });
        for(double scale:new double[]{.5,1,2}){
            smoke.steps.add(()->{
                var c=OrbHudClient.config;c.inventoryHud.inventoryScale=c.inventoryHud.hotbarScale=scale;c.hudPositions.resetAll();
                var l=layout();var drawn=extract(true);
                smoke.check(near(l.bounds(HudComponent.INVENTORY).width(),182*scale),"inventory scale changes actual component width "+scale);
                smoke.check(near(l.bounds(HudComponent.HOTBAR).width(),182*scale),"replacement hotbar scale changes width "+scale);
                smoke.check(drawn.items>=40,"scaled extraction retains item models "+scale);
            });
            smoke.steps.add(()->smoke.shot("hud-inventory-scale-"+scale));
        }
        for(int guiScale:new int[]{3,2}){
            smoke.steps.add(()->{
                var c=OrbHudClient.config;c.inventoryHud.inventoryScale=c.inventoryHud.hotbarScale=1;
                smoke.mc.options.guiScale().set(guiScale);smoke.mc.resizeGui();var l=layout();
                for(var component:HudComponent.values()){var r=l.hitBounds(component);smoke.check(r.x()>=-.01&&r.y()>=-.01&&r.right()<=width()+.01&&r.bottom()<=height()+.01,"component stays in viewport at GUI "+guiScale+" "+component);}
                smoke.check(extract(true).items>=40,"item extraction survives GUI scale "+guiScale);
            });
            smoke.steps.add(()->smoke.shot("hud-gui-scale-"+guiScale));
        }
        smoke.steps.add(()->{OrbHudClient.config.hudPositions.resetAll();reload=smoke.mc.reloadResourcePacks();});
        smoke.waitUntil(()->reload.isDone()&&smoke.mc.gui.overlay()==null);
        smoke.steps.add(()->{
            smoke.check(extract(true).items>=40,"inventory item extraction survives resource reload");
            smoke.check(extract(false).blits.size()==3,"all independently cropped HUD art survives resource reload");
            benchmark();smoke.mc.gui.setScreen(new HudEditorScreen(parent));
        });
        smoke.steps.add(()->{smoke.shot("hud-final-editor");smoke.mc.gui.setScreen(null);});
        HudPolishSmoke.enqueue(smoke);
    }
    private void populateInventory(){
        var p=smoke.mc.player;var choices=List.of(Items.DIAMOND,Items.EMERALD,Items.GOLD_INGOT,Items.IRON_PICKAXE,Items.ENDER_PEARL,Items.GOLDEN_APPLE,Items.BOW,Items.COOKED_BEEF,Items.AMETHYST_SHARD);
        for(int i=0;i<36;i++){var stack=new ItemStack(choices.get(i%choices.size()),i%4+1);if(stack.isDamageableItem())stack.setDamageValue(stack.getMaxDamage()/2);p.getInventory().setItem(i,stack);}
        p.getCooldowns().addCooldown(new ItemStack(Items.ENDER_PEARL),1500);
        p.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.DIAMOND_HELMET));p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.DIAMOND_CHESTPLATE));
        p.setItemSlot(EquipmentSlot.LEGS,new ItemStack(Items.DIAMOND_LEGGINGS));p.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.DIAMOND_BOOTS));
        p.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.TOTEM_OF_UNDYING));
    }
    private int width(){return smoke.mc.getWindow().getGuiScaledWidth();}
    private int height(){return smoke.mc.getWindow().getGuiScaledHeight();}
    private HudLayout layout(){return HudLayout.resolve(OrbHudClient.config,width(),height());}
    private void arrange(){
        var c=OrbHudClient.config;c.hudPositions.resetAll();var l=layout();
        place(HudComponent.HEALTH,12,height()/2d,l);place(HudComponent.MANA,width()-96,height()/2d,l);
        place(HudComponent.NOTIFICATIONS,width()-232,60,l);
    }
    private void place(HudComponent component,double x,double y,HudLayout l){var r=l.bounds(component);OrbHudClient.config.hudPositions.place(component,new HudLayout.Rect(x,y,r.width(),r.height()),width(),height());}
    private static boolean near(double a,double b){return Math.abs(a-b)<.01;}
    private Set<HudComponent> selected()throws Exception{return ((HudSelection)VisualSmoke.field(smoke.mc.gui.screen(),"selection")).selected();}
    private static MouseButtonEvent event(double x,double y,boolean ctrl){return new MouseButtonEvent(x,y,new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,ctrl?com.mojang.blaze3d.platform.InputConstants.MOD_CONTROL:0));}
    private void click(AbstractWidget widget){var e=event(widget.getX()+widget.getWidth()/2d,widget.getY()+widget.getHeight()/2d,false);smoke.mc.gui.screen().mouseClicked(e,false);smoke.mc.gui.screen().mouseReleased(e);}
    private void click(HudLayout.Rect r,boolean ctrl){var e=event(r.x()+r.width()/2,r.y()+r.height()/2,ctrl);smoke.mc.gui.screen().mouseClicked(e,false);smoke.mc.gui.screen().mouseReleased(e);}
    private void drag(double x1,double y1,double x2,double y2,boolean ctrl){Screen screen=smoke.mc.gui.screen();screen.mouseClicked(event(x1,y1,ctrl),false);screen.mouseDragged(event(x2,y2,ctrl),x2-x1,y2-y1);screen.mouseReleased(event(x2,y2,ctrl));}
    private void clickEditorButton(String key){var label=UiText.of(key).getString();var widget=smoke.mc.gui.screen().children().stream().filter(c->c instanceof AbstractWidget b&&b.getMessage().getString().equals(label)).map(c->(AbstractWidget)c).findFirst().orElseThrow();click(widget);}
    private static List<String> windowState(LusScreen screen)throws Exception{
        var result=new ArrayList<String>();for(Object w:(List<?>)VisualSmoke.field(screen,"windows"))result.add(VisualSmoke.field(w,"section")+":"+VisualSmoke.field(w,"x")+":"+VisualSmoke.field(w,"y")+":"+VisualSmoke.field(w,"w")+":"+VisualSmoke.field(w,"h"));return result;
    }
    private record Extraction(int items,List<String> text,List<BlitRenderState> blits){}
    private Extraction extract(boolean inventory){
        var state=new GuiRenderState();var g=new GuiGraphicsExtractor(smoke.mc,state,0,0);
        OrbRenderer.render(g,true);if(inventory)InventoryHudRenderer.render(g,true);
        int[] items={0};state.forEachItem(item->items[0]++);var text=new ArrayList<String>();
        state.forEachText(t->{var s=new StringBuilder();VisualSmoke.visitText(t.text,(i,style,cp)->{s.appendCodePoint(cp);return true;});text.add(s.toString());});
        var blits=new ArrayList<BlitRenderState>();state.forEachElement(e->{if(e instanceof BlitRenderState b)blits.add(b);},GuiRenderState.TraverseRange.ALL);
        return new Extraction(items[0],text,blits);
    }
    private void benchmark()throws Exception{
        var report=new StringBuilder("CPU GUI extraction only; no GPU submission, GPU timing, or FPS claim. Units: microseconds.\n");
        for(boolean inventory:new boolean[]{false,true}){
            for(int i=0;i<30;i++)extract(inventory);
            long[] nanos=new long[120];
            for(int i=0;i<nanos.length;i++){long start=System.nanoTime();extract(inventory);nanos[i]=System.nanoTime()-start;}
            Arrays.sort(nanos);String line=String.format(Locale.ROOT,"%s p50=%.3f p95=%.3f p99=%.3f",inventory?"orbs_inventory_equipment_hotbar":"orbs_only",nanos[59]/1000d,nanos[113]/1000d,nanos[118]/1000d);
            report.append(line).append('\n');System.out.println("HUD_EXTRACT_TIMING "+line);
        }
        Files.writeString(smoke.out.resolve("hud-extraction-timing.txt"),report);
        smoke.check(true,"warm extraction timing recorded without GPU FPS claims");
    }
    private static final class Preview extends Screen{
        Preview(){super(Component.literal("Inventory HUD preview fixture"));}
        @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){OrbRenderer.render(g,true);InventoryHudRenderer.render(g,true);NotificationHud.renderEditor(g);}
    }
}
