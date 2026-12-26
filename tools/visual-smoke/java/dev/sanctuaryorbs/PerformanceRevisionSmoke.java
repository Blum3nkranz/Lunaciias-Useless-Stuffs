package dev.sanctuaryorbs;

import java.util.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import dev.sanctuaryorbs.core.LocalWrites;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.esp.CustomEsp;
import dev.sanctuaryorbs.esp.EspConfig;
import dev.sanctuaryorbs.hud.EquipmentPetCache;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.hud.NotificationHud;
import dev.sanctuaryorbs.storage.InventorySearch;
import dev.sanctuaryorbs.ui.FontSizing;
import dev.sanctuaryorbs.ui.MotionBlur;
import dev.sanctuaryorbs.ui.NvgUi;
import dev.sanctuaryorbs.ui.UiTheme;

/** Native cache invalidation/retention checks; no remote server or normal-client cache access. */
final class PerformanceRevisionSmoke {
    static GuiGraphicsExtractor graphics(VisualSmoke s){return new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0);}
    static void enqueue(VisualSmoke s){
        s.steps.add(()->{
            s.check(s.mc.hasSingleplayerServer(),"performance regression runs offline");
            s.mc.gui.setScreen(null);OrbHudClient.config=new OrbConfig();var c=OrbHudClient.config;c.inventorySearch.enabled=true;
            InventorySearch.reset();InventorySearch.setQuery("wanted");
            var item=new ItemStack(Items.DIAMOND);item.set(DataComponents.CUSTOM_NAME,Component.literal("wanted"));
            s.check(InventorySearch.matches(item),"search initially matches native custom name");
            long builds=InventorySearch.matchBuilds;
            for(int i=0;i<500;i++){InventorySearch.itemsChanged();item.setCount(1+i%32);InventorySearch.matches(item);}
            s.check(builds==InventorySearch.matchBuilds,"500 unchanged searchable items and count updates reuse search match");
            item.set(DataComponents.CUSTOM_NAME,Component.literal("other"));s.check(!InventorySearch.matches(item),"in-place custom name update invalidates search match");
            var lore=Component.literal("wanted lore");item.set(DataComponents.LORE,new ItemLore(List.of(lore)));
            s.check(InventorySearch.matches(item),"new lore invalidates only its item match");
            InventorySearch.setQuery("added");s.check(!InventorySearch.matches(item),"query change invalidates cached match");
            lore.append(" added");s.check(InventorySearch.matches(item),"mutable lore component update is observed without a server packet");
            c.inventorySearch.lore=false;s.check(!InventorySearch.matches(item),"lore toggle updates search cache immediately");
            var layout=HudLayout.resolve(c,900,500);long layouts=HudLayout.builds,start=System.nanoTime();
            for(int i=0;i<100_000;i++)HudLayout.resolve(c,900,500);
            System.out.println("LUS_LAYOUT_CACHE_100K_MS "+(System.nanoTime()-start)/1e6);
            s.check(layout==HudLayout.resolve(c,900,500)&&layouts==HudLayout.builds,"100000 HUD layout lookups allocate no new layouts");
        });
        s.steps.add(()->{
            for(int i=0;i<2;i++)vector(s,0);
            long shapes=NvgUi.shapeBuilds,reuses=NvgUi.listReuses;
            for(int i=0;i<200;i++)vector(s,0);
            s.check(NvgUi.shapeBuilds==shapes&&NvgUi.listReuses==reuses+200,"200 static UI frames reuse vector shapes matrices and command lists");
            vector(s,4);s.check(NvgUi.shapeBuilds==shapes+1,"moving one vector shape rebuilds only that shape");
            var button=new UiTheme.FlatButton(Component.literal("Long translated label for search"),()->{});button.setRectangle(90,22,10,10);button.searchTerms="label";
            button.extractRenderState(graphics(s),0,0,0);var label=VisualSmoke.field(button,"fitted");
            for(int i=0;i<200;i++)button.extractRenderState(graphics(s),0,0,0);
            s.check(label==VisualSmoke.field(button,"fitted"),"static ClickGUI button retains fitted label and search spans");
            button.setWidth(220);button.extractRenderState(graphics(s),0,0,0);s.check(label!=VisualSmoke.field(button,"fitted"),"resizing invalidates cached button truncation");
            label=VisualSmoke.field(button,"fitted");FontSizing.invalidate();button.extractRenderState(graphics(s),0,0,0);
            s.check(label!=VisualSmoke.field(button,"fitted"),"font resource revision invalidates static labels");
        });
        s.steps.add(()->{
            var c=OrbHudClient.config;c.esp.enabled=true;var rule=new EspConfig.Rule();rule.nameContains="cache boss";rule.maxDistance=40;c.esp.rules.add(rule);
            var p=s.mc.player.position();var mob=new Zombie(s.mc.level);mob.setPos(p.x+3,p.y,p.z);mob.setId(-29901);s.mc.level.addEntity(mob);
            var stand=new ArmorStand(s.mc.level,p.x+3,p.y+1.8,p.z);stand.setId(-29902);stand.setInvisible(true);stand.setCustomName(Component.literal("§dCache Boss"));s.mc.level.addEntity(stand);
            try{
                CustomEsp.reset();scan(s);s.check(CustomEsp.targets().stream().anyMatch(t->t.entity()==mob),"ESP resolves invisible label to nearby living mob");
                long queries=CustomEsp.labelQueries,names=CustomEsp.nameBuilds;
                for(int i=0;i<100;i++)scan(s);
                s.check(queries==CustomEsp.labelQueries&&names==CustomEsp.nameBuilds,"stationary ESP reuses normalized names and label associations");
                stand.setCustomName(Component.literal("Different"));scan(s);s.check(CustomEsp.targets().isEmpty(),"ESP notices changed label without moving either entity");
                stand.setCustomName(Component.literal("Cache Boss"));
                var nearer=new Zombie(s.mc.level);nearer.setPos(p.x+3,p.y+.2,p.z);nearer.setId(-29903);s.mc.level.addEntity(nearer);
                scan(s);s.check(CustomEsp.targets().stream().anyMatch(t->t.entity()==nearer),"new nearer entity invalidates cached label ownership");
                nearer.setPos(p.x+100,p.y,p.z);scan(s);s.check(CustomEsp.targets().stream().anyMatch(t->t.entity()==mob),"moving linked entity recomputes nearest label owner");
                mob.setPos(p.x+100,p.y,p.z);stand.setPos(p.x+100,p.y+1.8,p.z);scan(s);s.check(CustomEsp.targets().isEmpty(),"bounded ESP removes targets outside configured distance");
            }finally{for(int id:new int[]{-29901,-29902,-29903})s.mc.level.removeEntity(id,Entity.RemovalReason.DISCARDED);c.esp.enabled=false;CustomEsp.reset();}
        });
        s.steps.add(()->{
            var method=EquipmentPetCache.class.getDeclaredMethod("observeTab",net.minecraft.client.Minecraft.class);method.setAccessible(true);method.invoke(null,s.mc);
            long parses=EquipmentPetCache.tabParses;for(int i=0;i<100;i++)method.invoke(null,s.mc);
            s.check(EquipmentPetCache.tabParses==parses,"unchanged Tab does not sort or parse again");
            var player=s.mc.getConnection().getOnlinePlayers().iterator().next();var old=player.getTabListDisplayName();
            player.setTabListDisplayName(Component.literal("cache fixture"));method.invoke(null,s.mc);
            s.check(EquipmentPetCache.tabParses==parses+1,"changed Tab text triggers observation immediately");
            player.setTabListDisplayName(old);
            // Verify actual tick path, including a real mutable menu slot and retained equipment.
            var c=OrbHudClient.config;c.inventoryHud.equipment=true;
            var menu=net.minecraft.world.inventory.ChestMenu.sixRows(97,s.mc.player.getInventory());
            for(int i=0;i<54;i++)menu.getSlot(i).set(new ItemStack(Items.STAINED_GLASS_PANE.black()));
            for(int slot:new int[]{10,19,28,37})menu.getSlot(slot).set(new ItemStack(Items.EMERALD));
            s.mc.player.containerMenu=menu;s.mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Stats & Equipment")));
            for(int i=0;i<5;i++)EquipmentPetCache.tick();long menus=EquipmentPetCache.menuParses;
            s.check(EquipmentPetCache.equipment(0).is(Items.EMERALD),"native tick observes equipment menu");
            for(int i=0;i<100;i++)EquipmentPetCache.tick();
            s.check(menus==EquipmentPetCache.menuParses,"unchanged menu avoids equipment and pet reparsing");
            menu.getSlot(10).set(new ItemStack(Items.DIAMOND));for(int i=0;i<5;i++)EquipmentPetCache.tick();
            s.check(EquipmentPetCache.equipment(0).is(Items.DIAMOND)&&EquipmentPetCache.menuParses==menus+1,"changed equipment slot updates retained cache");
            s.mc.gui.setScreen(null);s.mc.player.containerMenu=s.mc.player.inventoryMenu;
            EquipmentPetCache.flush();LocalWrites.await();EquipmentPetCache.disconnected();
            s.check(EquipmentPetCache.equipment(0).is(Items.DIAMOND),"async save and disconnect do not clear retained equipment");
            EquipmentPetCache.joined();
        });
        s.steps.add(()->{
            var c=OrbHudClient.config;c.motionBlur.enabled=true;c.motionBlur.strength=50;MotionBlur.reset();MotionBlur.render(true);
            var history=VisualSmoke.staticField(MotionBlur.class,"history");var scratch=VisualSmoke.staticField(MotionBlur.class,"scratch");
            s.mc.gui.setScreen(new net.minecraft.client.gui.screens.ChatScreen("",false));
            for(int i=0;i<100;i++)MotionBlur.render(true);
            s.check(history==VisualSmoke.staticField(MotionBlur.class,"history")&&scratch==VisualSmoke.staticField(MotionBlur.class,"scratch"),"100 menu frames retain both blur targets");
            s.check(!(boolean)VisualSmoke.staticField(MotionBlur.class,"seeded"),"paused blur cannot blend old scene into resumed frame");
            s.mc.gui.setScreen(null);MotionBlur.render(true);
            s.check(history==VisualSmoke.staticField(MotionBlur.class,"history")&&(boolean)VisualSmoke.staticField(MotionBlur.class,"seeded"),"closing GUI reseeds the same GPU target");
            c.motionBlur.enabled=false;MotionBlur.render(true);s.check(VisualSmoke.staticField(MotionBlur.class,"history")==null,"disabled blur still releases GPU resources");
            InventorySearch.reset();NotificationHud.clear();LocalWrites.await();
        });
    }
    private static void scan(VisualSmoke s){for(int i=0;i<5;i++)CustomEsp.tick();}
    private static void vector(VisualSmoke s,int x){
        var g=graphics(s);NvgUi.begin(g);
        try{NvgUi.rounded(g,x+10,10,80,24,5,0xff20232b);NvgUi.border(g,10,40,80,24,0xffee55ff);}finally{NvgUi.end();}
    }
}
