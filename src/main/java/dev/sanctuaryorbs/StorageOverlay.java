package dev.sanctuaryorbs;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** Local visited-page cache and screen geometry. Actual inventory gestures remain vanilla container input. */
public final class StorageOverlay {
    private record Page(List<ItemStack> items,int rows){}
    private static final Map<String,Map<Integer,Page>> contexts=new HashMap<>();
    private static Map<Integer,Page> pages=new HashMap<>();
    private static final Map<Integer,HudLayout.Rect> slots=new LinkedHashMap<>(),tiles=new LinkedHashMap<>();
    private static String profile="",profileName="",account="",context="",realm="normal";
    private static Object connection;
    private static long session,flushAt,requestAt;
    private static double scroll;
    private static int pendingPage=-1;
    private static boolean dirty,drawing;
    private static StoragePage current;
    private static int currentId=-1;
    private static int profileTicks;
    private static HudLayout.Rect panel;
    private static Object receivedMenu;
    private static final org.slf4j.Logger LOG=org.slf4j.LoggerFactory.getLogger("lus-storage");
    public static boolean drawing(){return drawing;}
    public static boolean active(){
        return owns(Minecraft.getInstance().screen);
    }
    public static boolean owns(net.minecraft.client.gui.screens.Screen candidate){
        var mc=Minecraft.getInstance();return OrbHudClient.config!=null&&OrbHudClient.config.storage.enabled&&mc.player!=null&&OrbHudClient.onSkyblock()
            &&candidate instanceof AbstractContainerScreen<?> screen&&screen.getMenu() instanceof ChestMenu menu
            &&(AdventureFeatures.clean(screen.getTitle().getString()).equals("Storage")||StoragePage.parse(screen.getTitle().getString(),menu.getRowCount())!=null);
    }
    public static void reset(){flush();connection=null;profile=profileName="";context="";current=null;receivedMenu=null;currentId=-1;pendingPage=-1;slots.clear();tiles.clear();dirty=false;session++;}
    public static void received(Object menu){receivedMenu=menu;}
    public static void worldChanged(){
        flush();profile=profileName=context="";receivedMenu=null;current=null;pendingPage=-1;slots.clear();tiles.clear();dirty=false;session++;profileTicks=19;
    }
    public static void message(String text){
        if(OrbHudClient.config==null||!OrbHudClient.config.storage.enabled)return;
        selectContext();
        String id=EquipmentPetData.profileId(text),name=EquipmentPetData.profileName(text);
        if(!name.isBlank()){
            boolean same=profileName.isBlank()||profileName.equals(name);profileName=name;
            if(same&&profile.startsWith("id:"))return;
        }
        String next=!id.isBlank()?"id:"+id:!name.isBlank()?"name:"+name:"";
        if(!next.isEmpty()&&!next.equals(profile)){flush();profile=next;context="";current=null;slots.clear();}
    }
    private static void selectContext(){
        var mc=Minecraft.getInstance();if(mc.level==null||mc.getConnection()==null)return;
        String who=mc.getUser().getProfileId().toString();
        if(connection!=mc.getConnection()||!who.equals(account)){flush();connection=mc.getConnection();account=who;profile=profileName="";context="";session++;}
        if(AdventureLocation.skyblock()&&!AdventureLocation.mode().isBlank())realm=EquipmentPetData.realm(AdventureLocation.mode());
        String key=account+"/"+(profile.isBlank()?"session:"+session:profile)+"/"+realm;
        if(key.equals(context))return;flush();context=key;pages=contexts.computeIfAbsent(key,k->load());dirty=false;slots.clear();
    }
    public static void tick(){
        if(!OrbHudClient.config.storage.enabled)return;selectContext();
        var mc=Minecraft.getInstance();
        if(++profileTicks%20==0&&mc.getConnection()!=null&&OrbHudClient.onSkyblock())for(var info:mc.getConnection().getOnlinePlayers()){
            var display=info.getTabListDisplayName();if(display==null)continue;
            String name=EquipmentPetData.profileName(display.getString());
            // A name is authoritative for a profile change, but must not downgrade its confirmed UUID.
            if(!name.isBlank()){String before=profile;message(display.getString());if(!before.equals(profile)){selectContext();updated();}break;}
        }
        if(dirty&&System.nanoTime()/1_000_000>=flushAt)flush();if(pendingPage>=0&&System.nanoTime()/1_000_000-requestAt>2000)pendingPage=-1;
    }
    public static void screenClosed(){flush();pendingPage=-1;slots.clear();}
    public static void updated(){
        if(!active())return;selectContext();var screen=(AbstractContainerScreen<?>)Minecraft.getInstance().screen;var menu=(ChestMenu)screen.getMenu();
        current=StoragePage.parse(screen.getTitle().getString(),menu.getRowCount());currentId=menu.containerId;
        if(current==null||receivedMenu!=menu)return;
        if(pendingPage==current.index())pendingPage=-1;var content=new ArrayList<ItemStack>();for(int i=9;i<menu.getRowCount()*9;i++)content.add(menu.getSlot(i).getItem().copy());
        var old=pages.get(current.index());boolean changed=old==null||old.items.size()!=content.size();
        if(!changed)for(int i=0;i<content.size();i++)if(!ItemStack.matches(old.items.get(i),content.get(i))){changed=true;break;}
        if(changed){pages.put(current.index(),new Page(List.copyOf(content),current.rows()));dirty=true;flushAt=System.nanoTime()/1_000_000+500;}
    }
    private static Path path(){return FabricLoader.getInstance().getConfigDir().resolve("lus-storage").resolve(UUID.nameUUIDFromBytes(context.getBytes(StandardCharsets.UTF_8))+".json");}
    private static Map<Integer,Page> load(){
        var result=new HashMap<Integer,Page>();var mc=Minecraft.getInstance();if(profile.isBlank()||mc.level==null)return result;
        try{var file=path();if(!Files.exists(file))return result;var json=JsonParser.parseString(Files.readString(file)).getAsJsonObject();
            var ops=mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            for(var entry:json.entrySet()){int index=Integer.parseInt(entry.getKey());if(index<0||index>=27)continue;var array=entry.getValue().getAsJsonArray();if(array.size()<9||array.size()>45||array.size()%9!=0)continue;var stacks=new ArrayList<ItemStack>();for(var item:array)stacks.add(ItemStack.OPTIONAL_CODEC.parse(ops,item).getOrThrow());result.put(index,new Page(List.copyOf(stacks),stacks.size()/9));}
        }catch(Exception e){LOG.warn("Cannot read local storage snapshot",e);}return result;
    }
    private static void flush(){
        var mc=Minecraft.getInstance();if(!dirty||profile.isBlank()||context.isBlank()||mc.level==null)return;
        try{var json=new JsonObject();var ops=mc.level.registryAccess().createSerializationContext(JsonOps.INSTANCE);
            for(var entry:pages.entrySet()){var array=new JsonArray();for(var item:entry.getValue().items)array.add(ItemStack.OPTIONAL_CODEC.encodeStart(ops,item).getOrThrow());json.add(entry.getKey().toString(),array);}
            var file=path();Files.createDirectories(file.getParent());var temp=file.resolveSibling(file.getFileName()+".tmp");Files.writeString(temp,json.toString());Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);dirty=false;
        }catch(Exception e){dirty=false;LOG.warn("Cannot save local storage snapshot",e);}
    }
    private static void geometry(AbstractContainerScreen<?> screen){
        var mc=Minecraft.getInstance();int width=screen.width,height=screen.height;slots.clear();tiles.clear();
        var menu=(ChestMenu)screen.getMenu();current=StoragePage.parse(screen.getTitle().getString(),menu.getRowCount());currentId=menu.containerId;
        int columns=Math.max(1,Math.min(3,(width-16)/188));double tileW=Math.min(184,(width-16d)/columns-4),tileH=124,areaH=Math.max(60,height-132);
        double areaW=columns*(tileW+4)-4,x=(width-areaW)/2;panel=new HudLayout.Rect(x,22,areaW,areaH);
        scroll=Math.clamp(scroll,0,Math.max(0,Math.ceil(27d/columns)*tileH-areaH));
        for(int index=0;index<27;index++){
            var tile=new HudLayout.Rect(x+(index%columns)*(tileW+4),22+(index/columns)*tileH-scroll,tileW,tileH-4);tiles.put(index,tile);
            if(current!=null&&current.index()==index){double scale=(tileW-4)/182;
                for(int i=0;i<current.rows()*9;i++){var r=new HudLayout.Rect(tile.x()+4+(i%9)*20*scale,tile.y()+20+(i/9)*20*scale,16*scale,16*scale);
                    if(r.y()>=panel.y()&&r.bottom()<=panel.bottom())slots.put(i+9,r);}
            }
        }
        var layout=HudLayout.resolve(OrbHudClient.config,width,height);var c=OrbHudClient.config;
        boolean hud=OrbHudClient.active()&&c.storage.hudInteraction;
        boolean inventory=hud&&layout.enabled(HudComponent.INVENTORY)&&c.inventoryHud.inventoryOverallOpacity>0;
        boolean hotbar=hud&&layout.enabled(HudComponent.HOTBAR);
        var inv=inventory?layout.bounds(HudComponent.INVENTORY):new HudLayout.Rect((width-182)/2d,height-96,182,62);
        var hot=hotbar?layout.bounds(HudComponent.HOTBAR):new HudLayout.Rect((width-182)/2d,height-32,182,22);
        for(var slot:menu.slots)if(slot.container==mc.player.getInventory()){
            int index=slot.getContainerSlot();if(index<0||index>35)continue;var r=index<9?hot:inv;int n=index<9?index:index-9;double scale=r.width()/182;
            slots.put(slot.index,new HudLayout.Rect(r.x()+(3+n%9*20)*scale,r.y()+(3+n/9*20)*scale,16*scale,16*scale));
        }
    }
    public static boolean equipmentAt(double x,double y){
        var mc=Minecraft.getInstance();if(!active()||!OrbHudClient.active()||!OrbHudClient.config.storage.hudInteraction||OrbHudClient.config.inventoryHud.inventoryOverallOpacity<=0)return false;var l=HudLayout.resolve(OrbHudClient.config,mc.getWindow().getGuiScaledWidth(),mc.getWindow().getGuiScaledHeight());
        return l.enabled(HudComponent.EQUIPMENT)&&l.bounds(HudComponent.EQUIPMENT).contains(x,y);
    }
    public static Slot hovered(AbstractContainerScreen<?> screen,double x,double y){
        if(equipmentAt(x,y)||InventorySearch.hit(x,y))return null;geometry(screen);
        // Player HUD is drawn above page previews and therefore owns overlapping input too.
        Slot result=null;for(var entry:slots.entrySet())if(entry.getValue().contains(x,y))result=screen.getMenu().getSlot(entry.getKey());return result;
    }
    public static boolean outside(AbstractContainerScreen<?> screen,double x,double y){geometry(screen);if(equipmentAt(x,y)||InventorySearch.hit(x,y))return false;if(panel.contains(x,y))return false;for(var r:slots.values())if(r.contains(x,y))return false;return true;}
    public static boolean click(AbstractContainerScreen<?> screen,MouseButtonEvent event){
        if(!active())return false;if(equipmentAt(event.x(),event.y()))return true;geometry(screen);
        if(hovered(screen,event.x(),event.y())!=null)return false;
        if(!panel.contains(event.x(),event.y()))return false;
        for(var entry:tiles.entrySet())if(entry.getValue().contains(event.x(),event.y())){
            if(event.button()!=0||!screen.getMenu().getCarried().isEmpty()||pendingPage>=0)return true;
            if(current!=null&&current.index()==entry.getKey())return true;
            pendingPage=entry.getKey();requestAt=System.nanoTime()/1_000_000;Minecraft.getInstance().getConnection().sendCommand(StoragePage.command(pendingPage));return true;
        }return true;
    }
    public static boolean scroll(double x,double y,double amount){if(!active())return false;geometry((AbstractContainerScreen<?>)Minecraft.getInstance().screen);if(!panel.contains(x,y))return false;scroll-=amount*28;return true;}
    public static boolean slotInteractive(int slot){return active()&&slots.containsKey(slot);}
    public static void render(AbstractContainerScreen<?> screen,GuiGraphicsExtractor g,int mx,int my,float delta){
        geometry(screen);UiTheme.apply();var mc=Minecraft.getInstance();drawing=true;
        try{
            g.fill(0,0,screen.width,screen.height,0xb0101218);g.text(mc.font,UiText.of("storage.title"),(int)panel.x(),7,UiTheme.TEXT,false);
            g.enableScissor((int)panel.x()-2,(int)panel.y(),(int)panel.right()+2,(int)panel.bottom());
            for(var entry:tiles.entrySet()){
                int index=entry.getKey();var tile=entry.getValue();if(!tile.intersects(panel))continue;
                boolean selected=current!=null&&current.index()==index;
                NativeUi.rounded(g,(int)tile.x(),(int)tile.y(),(int)tile.width(),(int)tile.height(),5,UiTheme.CARD,false);
                NativeUi.rounded(g,(int)tile.x(),(int)tile.y(),(int)tile.width(),(int)tile.height(),5,selected?UiTheme.ACCENT:UiTheme.BORDER,true);
                g.text(mc.font,StoragePage.label(index)+(pendingPage==index?" …":""),(int)tile.x()+5,(int)tile.y()+5,selected?UiTheme.ACCENT:UiTheme.TEXT,false);
                var page=pages.get(index);
                if(selected){for(int i=0;i<current.rows()*9;i++)draw(g,screen.getMenu().getSlot(i+9).getItem(),tile,i);}
                else if(page!=null){for(int i=0;i<page.items.size();i++)draw(g,page.items.get(i),tile,i);}
                else g.text(mc.font,UiText.of("storage.unknown"),(int)tile.x()+5,(int)tile.y()+24,UiTheme.MUTED,false);
            }
            g.disableScissor();
            // Hide the game's HUD extraction while this overlay draws its single interactive copy.
            if(OrbHudClient.active()&&OrbHudClient.config.storage.hudInteraction)InventoryHudRenderer.render(g,false);
            var hud=HudLayout.resolve(OrbHudClient.config,screen.width,screen.height);
            for(var slot:screen.getMenu().slots)if(slot.container==mc.player.getInventory()&&slots.containsKey(slot.index)){
                boolean inHud=OrbHudClient.active()&&OrbHudClient.config.storage.hudInteraction&&(slot.getContainerSlot()<9?hud.enabled(HudComponent.HOTBAR):hud.enabled(HudComponent.INVENTORY)&&OrbHudClient.config.inventoryHud.inventoryOverallOpacity>0);
                if(inHud)continue;
                var r=slots.get(slot.index);NativeUi.rounded(g,(int)r.x()-1,(int)r.y()-1,(int)r.width()+2,(int)r.height()+2,2,UiTheme.CARD,false);
                InventoryHudRenderer.screenItem(g,slot.getItem(),r.x(),r.y(),(float)(r.width()/16),slot.getContainerSlot()<9);
            }
            var hover=hovered(screen,mx,my);if(hover!=null){var r=slots.get(hover.index);g.fill((int)r.x(),(int)r.y(),(int)r.right(),(int)r.bottom(),0x33ffffff);if(!hover.getItem().isEmpty())g.setTooltipForNextFrame(mc.font,hover.getItem(),mx,my);}
            InventorySearch.render(g,mx,my,delta);screen.extractCarriedItem(g,mx,my);
        }finally{drawing=false;}
    }
    private static void draw(GuiGraphicsExtractor g,ItemStack item,HudLayout.Rect tile,int index){float scale=(float)((tile.width()-4)/182);double x=tile.x()+4+index%9*20*scale,y=tile.y()+20+index/9*20*scale;NativeUi.rounded(g,(int)x-1,(int)y-1,(int)(18*scale),(int)(18*scale),2,UiTheme.BG,false);InventoryHudRenderer.screenItem(g,item,x,y,scale,false);}
}
