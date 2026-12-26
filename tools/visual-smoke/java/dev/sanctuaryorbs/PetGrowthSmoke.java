package dev.sanctuaryorbs;

import com.mojang.authlib.GameProfile;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.ResolvableProfile;
import dev.sanctuaryorbs.core.OrbConfig;
import dev.sanctuaryorbs.core.RarityBackgroundBridge;
import dev.sanctuaryorbs.hud.EquipmentPetCache;
import dev.sanctuaryorbs.hud.EquipmentPetData;
import dev.sanctuaryorbs.hud.HudComponent;
import dev.sanctuaryorbs.hud.HudLayout;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.hud.PetGrowthHud;
import dev.sanctuaryorbs.storage.StorageOverlay;
import dev.sanctuaryorbs.ui.UiLanguage;
import dev.sanctuaryorbs.ui.UiText;

/** Isolated native rendering/input checks. Swaps only an in-memory fixture cache and restores it. */
final class PetGrowthSmoke {
    private static final String EXTRA="LUS Pet Growth third-party tooltip fixture";
    private static boolean registered;
    private PetGrowthSmoke(){}

    static void enqueue(VisualSmoke smoke){
        smoke.steps.add(()->run(smoke));
        var capture=new ScreenshotFixture(smoke);
        smoke.steps.add(capture::begin);
        smoke.steps.add(()->{});
        smoke.steps.add(()->{});
        smoke.steps.add(()->{smoke.shot("pet-growth-hud");capture.hover();});
        smoke.steps.add(()->{});
        smoke.steps.add(()->smoke.shot("pet-growth-tooltip"));
        smoke.steps.add(capture::restore);
    }

    static void run(VisualSmoke s)throws Exception {
        s.check(s.mc.hasSingleplayerServer(),"Pet Growth fixture stays on the isolated integrated server");
        var dataField=field(EquipmentPetCache.class,"DATA");
        Object previousData=dataField.get(null);
        var xpField=field(EquipmentPetCache.class,"petXp");Object previousXp=xpField.get(null);
        var previousConfig=OrbHudClient.config;boolean previousPreview=OrbHudClient.preview;
        var previousMenu=s.mc.player.containerMenu;var previousScreen=s.mc.gui.screen();var previousMode=s.mc.gameMode;
        var serverDataField=field(net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl.class,"serverData");
        Object previousServerData=serverDataField.get(s.mc.getConnection());
        var mouse=s.mc.mouseHandler;var mouseX=field(mouse.getClass(),"xpos");var mouseY=field(mouse.getClass(),"ypos");
        double savedX=mouseX.getDouble(mouse),savedY=mouseY.getDouble(mouse);
        var fixture=new EquipmentPetData<ItemStack>(ItemStack::matches);
        fixture.activate("LUS_PET_GROWTH_FIXTURE","pet-growth","normal",1);
        try {
            dataField.set(null,fixture);
            OrbHudClient.config=new OrbConfig();OrbHudClient.preview=true;
            var c=OrbHudClient.config;c.language=UiLanguage.EN_US;c.inventoryHud.enabled=c.inventoryHud.equipment=c.inventoryHud.replaceHotbar=true;
            s.mc.player.containerMenu=s.mc.player.inventoryMenu;
            s.mc.gui.setScreen(new ChatScreen("",false));
            int width=s.mc.gui.screen().width,height=s.mc.gui.screen().height;
            List<ItemStack> equipment=new ArrayList<>();
            for(int i=0;i<54;i++)equipment.add(new ItemStack(Items.STAINED_GLASS_PANE.black()));
            Item[] items={Items.DIAMOND,Items.LEATHER,Items.GOLD_INGOT,Items.IRON_INGOT};
            for(int i=0;i<4;i++)equipment.set(new int[]{10,19,28,37}[i],new ItemStack(items[i]));
            EquipmentPetCache.observeMenu("Stats & Equipment",equipment);
            EquipmentPetCache.observeMenu("Pets",List.of(pet(1_000,true)));
            var p=PetGrowthHud.state();
            s.check(p.known()&&p.totalXp()==1_000&&p.maxLevel()==100,"real cached petInfo supplies exact XP and the legendary Sheep cap");
            s.check(p.levelXp()>=0&&p.levelXp()<p.levelRequiredXp()&&p.totalFraction()>0,"native cached Pet has separate level and lifetime progress");
            var armor=new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};

            c.inventoryHud.petProgress=false;
            var layout=HudLayout.resolve(c,width,height);var gear=layout.bounds(HudComponent.EQUIPMENT);
            s.check(layout.petProgressBounds()==null,"Pet Growth disabled has no attached frame");
            s.check(hover(gear,4,width,height).item()==EquipmentPetCache.pet(),"disabled Growth retains Pet in the fifth equipment slot");
            for(int i=0;i<4;i++)s.check(hover(gear,i+5,width,height).item()==EquipmentPetCache.equipment(i),"disabled Growth retains Equipment slot "+i);

            c.inventoryHud.petProgress=true;
            layout=HudLayout.resolve(c,width,height);gear=layout.bounds(HudComponent.EQUIPMENT);
            s.check(hover(gear,8,width,height).item()==EquipmentPetCache.pet(),"enabled Growth moves the actual cached Pet into slot nine");
            for(int i=0;i<4;i++) {
                s.check(hover(gear,i+4,width,height).item()==EquipmentPetCache.equipment(i),"Growth maps Equipment into slot "+(i+5));
                s.check(hover(gear,i,width,height).item()==s.mc.player.getItemBySlot(armor[i]),"Growth leaves armor slot "+i+" unchanged");
            }
            checkAttachment(s,layout,"default");
            c.inventoryHud.petLevel=true;
            var visible=render(s);c.inventoryHud.petLevel=false;var hidden=render(s);
            String level=Integer.toString(p.level());
            s.check(occurrences(visible,level)==occurrences(hidden,level)+1,"Pet level checkbox controls exactly one actual equipment-icon label");
            c.inventoryHud.petLevel=true;

            var frame=layout.petProgressBounds();
            var left=tooltip(s,s.mc.gui.screen(),frame.x()+frame.width()*.25,frame.y()+frame.height()*.5);
            var right=tooltip(s,s.mc.gui.screen(),frame.x()+frame.width()*.75,frame.y()+frame.height()*.5);
            s.check(has(left,"pet.hud.current")&&!has(left,"pet.hud.total"),"real ChatScreen left track shows current-level XP tooltip");
            s.check(has(right,"pet.hud.total")&&has(right,"pet.hud.remaining")&&right.stream().anyMatch(t->t.contains("1,000")),"real ChatScreen right track shows cached exact total and remaining XP");
            s.check(has(left,"pet.hud.cached")&&has(right,"pet.hud.cached"),"both progress tooltips identify the cached observation source");
            s.check(left.stream().noneMatch(t->t.contains("\n"))&&right.stream().noneMatch(t->t.contains("\n")),"XP tooltip expands explicit lines instead of drawing newline glyphs in one long row");
            var observeXp=EquipmentPetCache.class.getDeclaredMethod("observePetProgress",List.class,net.minecraft.client.Minecraft.class);observeXp.setAccessible(true);
            var cachedPet=EquipmentPetCache.pet();var originalTag=cachedPet.get(DataComponents.CUSTOM_DATA);
            observeXp.invoke(null,List.of("Pet:","[Lvl 3] Growth Sheep","42/800 XP (5.25%)"),s.mc);
            s.check(PetGrowthHud.fromTab()&&PetGrowthHud.state().level()==3&&PetGrowthHud.state().totalXp()==1432,"complete matching Pet widget updates native display without guessing skill XP");
            s.check(has(tooltip(s,s.mc.gui.screen(),frame.x()+frame.width()*.75,frame.y()+10),"pet.hud.tab"),"live Tab tooltip identifies displayed precision");
            s.check(EquipmentPetCache.pet()==cachedPet&&EquipmentPetCache.pet().get(DataComponents.CUSTOM_DATA)==originalTag,"Tab display update preserves the original persistent Pet NBT");
            observeXp.invoke(null,List.of("Skills:","[Lvl 3] Growth Sheep","42/800 XP (5.25%)"),s.mc);
            s.check(!PetGrowthHud.fromTab()&&PetGrowthHud.state().totalXp()==1000,"unrelated skill rows never supply Pet XP");
            long started=System.nanoTime();boolean reused=true;
            for(int i=0;i<200;i++){render(s);reused&=PetGrowthHud.state()==p;}
            System.out.println("LUS_PET_GROWTH_EXTRACT_MEAN_MS "+((System.nanoTime()-started)/200_000_000d));
            s.check(reused,"200 unchanged native HUD extractions reuse the same parsed Pet XP object");
            if(!registered){registered=true;net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack,context,flags,lines)->{
                if(stack.is(Items.PLAYER_HEAD)&&stack.getHoverName().getString().contains("Growth Sheep"))lines.add(Component.literal(EXTRA));
            });}
            var iconTooltip=tooltip(s,s.mc.gui.screen(),slotX(gear,8)+5,gear.y()+8*gear.width()/182);
            s.check(join(iconTooltip).contains(EXTRA),"ninth-slot Pet ChatScreen tooltip retains third-party Fabric additions");
            s.check(EquipmentPetCache.pet().get(DataComponents.PROFILE)!=null&&EquipmentPetCache.pet().get(DataComponents.LORE).lines().size()==2,"reordered Pet preserves its original head profile and lore");
            rarityCoordinates(s,gear);

            for(double scale:new double[]{.5,1.5,2}) {
                c.inventoryHud.inventoryScale=scale;
                layout=HudLayout.resolve(c,width,height);checkAttachment(s,layout,"scale "+scale);
                gear=layout.bounds(HudComponent.EQUIPMENT);
                s.check(hover(gear,8,width,height).item()==EquipmentPetCache.pet(),"scaled Pet hitbox remains aligned at "+scale);
                frame=layout.petProgressBounds();
                s.check(has(tooltip(s,s.mc.gui.screen(),frame.x()+frame.width()*.75,frame.y()+frame.height()*.5),"pet.hud.total"),"scaled attached total-XP tooltip stays aligned at "+scale);
            }
            c.inventoryHud.inventoryScale=1;
            c.hudPositions.place(HudComponent.INVENTORY,new HudLayout.Rect(17,25,182,62),width,height);
            layout=HudLayout.resolve(c,width,height);checkAttachment(s,layout,"moved inventory");
            s.check(close(layout.petProgressBounds().x(),layout.bounds(HudComponent.INVENTORY).right()),"manual Inventory move carries only the attached Pet frame horizontally");
            for(int[] size:new int[][]{{320,240},{854,480},{160,120}}){
                var resized=HudLayout.resolve(c,size[0],size[1]);
                s.check(resized.petProgressBounds().right()<=size[0]+.01,"GUI resize keeps the Pet frame on screen at "+size[0]+"x"+size[1]);
            }
            c.hudPositions.reset(HudComponent.INVENTORY);
            c.inventoryHud.enabled=false;
            layout=HudLayout.resolve(c,width,height);
            s.check(close(layout.petProgressBounds().x(),layout.bounds(HudComponent.EQUIPMENT).right()),"equipment-only layout attaches the Pet frame to its remaining row");
            c.inventoryHud.equipment=false;
            s.check(HudLayout.resolve(c,width,height).petProgressBounds()==null,"no inventory or equipment rows means no orphan progress frame");
            c.inventoryHud.enabled=c.inventoryHud.equipment=true;

            EquipmentPetCache.observeMenu("Pets",List.of(pet(1_000_000_000,true)));
            s.check(PetGrowthHud.state().maxed(),"server-observed Pet XP confirms its level cap");
            var hiddenFrame=InventoryHudRenderer.layout(c,width,height);
            s.check(hiddenFrame.petProgressBounds()==null&&hiddenFrame.hitBounds(HudComponent.INVENTORY).equals(hiddenFrame.bounds(HudComponent.INVENTORY)),"maxed Pet removes the whole frame and reserved hit width");
            s.check(!PetGrowthHud.tooltip(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),(int)frame.x()+3,(int)frame.y()+10),"maxed Pet's old frame has no tooltip target");
            c.inventoryHud.petLevel=true;var maxWithLabel=render(s);c.inventoryHud.petLevel=false;var maxWithoutLabel=render(s);c.inventoryHud.petLevel=true;
            s.check(occurrences(maxWithLabel,"100")==occurrences(maxWithoutLabel,"100"),"maxed Pet suppresses the icon level even when its option is enabled");
            s.check(hover(hiddenFrame.bounds(HudComponent.EQUIPMENT),8,width,height).item()==EquipmentPetCache.pet(),"maxed Pet stays in slot nine while its XP frame disappears");
            EquipmentPetCache.observeMenu("Pets",List.of(pet(0,false)));
            s.check(!PetGrowthHud.state().known()&&!PetGrowthHud.noPet(),"missing petInfo XP stays unknown rather than fabricating zero XP");
            frame=InventoryHudRenderer.layout(c,width,height).petProgressBounds();
            s.check(frame!=null,"unknown Pet level is not incorrectly hidden as maxed");
            s.check(has(tooltip(s,s.mc.gui.screen(),frame.x()+3,frame.y()+10),"pet.hud.unknown"),"unknown Pet XP displays its observation guidance");
            fixture.noPet();
            s.check(PetGrowthHud.noPet()&&!PetGrowthHud.state().known(),"confirmed no-Pet state differs from missing XP");
            s.check(has(tooltip(s,s.mc.gui.screen(),frame.x()+3,frame.y()+10),"pet.hud.none"),"confirmed empty Pet tooltip is explicit");
            for(String type:List.of("EAGLE","MONTEZUMA")) {
                EquipmentPetCache.observeMenu("Pets",List.of(levelOnlyPet(type,100)));
                s.check(!PetGrowthHud.state().known()&&PetGrowthHud.maxed(),type+" real item level proves its cap without inventing an XP curve");
                s.check(InventoryHudRenderer.layout(c,width,height).petProgressBounds()==null,type+" level-only maximum hides the complete frame");
                EquipmentPetCache.observeMenu("Pets",List.of(levelOnlyPet(type,99)));
                var retained=EquipmentPetCache.pet();
                s.check(!PetGrowthHud.maxed()&&InventoryHudRenderer.layout(c,width,height).petProgressBounds()!=null,type+" below-cap item level retains its unknown-XP frame");
                observeXp.invoke(null,List.of("Pet:","[Lvl 100] Growth "+type),s.mc);
                s.check(PetGrowthHud.maxed()&&!PetGrowthHud.state().known()&&InventoryHudRenderer.layout(c,width,height).petProgressBounds()==null,type+" matching confirmed Tab cap hides frame while XP remains unknown");
                observeXp.invoke(null,List.of("Skills:","[Lvl 100] Growth "+type),s.mc);
                s.check(!PetGrowthHud.maxed(),type+" unrelated level text cannot confirm its cap");
                s.check(EquipmentPetCache.pet()==retained,type+" level-only observation leaves persistent Pet item untouched");
            }
            EquipmentPetCache.observeMenu("Pets",List.of(pet(1_000,true)));

            var beforeInventory=InventoryHudRenderer.layout(c,width,height);var positions=new com.google.gson.Gson().toJson(c.hudPositions);
            var cachedBeforeInventory=EquipmentPetCache.pet();var oldLocalMode=s.mc.gameMode.getPlayerMode();
            try {
                for(int screenKind=0;screenKind<3;screenKind++) {
                    boolean creative=screenKind==1;
                    s.mc.gameMode.setLocalMode(creative?net.minecraft.world.level.GameType.CREATIVE:net.minecraft.world.level.GameType.SURVIVAL);
                    s.mc.player.containerMenu=s.mc.player.inventoryMenu;
                    s.mc.gui.setScreen(creative?new CreativeModeInventoryScreen(s.mc.player,s.mc.level.enabledFeatures(),false):new InventoryScreen(s.mc.player));
                    if(screenKind==2){var ordinary=ChestMenu.threeRows(158,s.mc.player.getInventory());s.mc.player.containerMenu=ordinary;s.mc.gui.setScreen(new ContainerScreen(ordinary,s.mc.player.getInventory(),Component.literal("Chest")));}
                    var eLayout=InventoryHudRenderer.layout(c,width,height);
                    s.check(!eLayout.enabled(HudComponent.INVENTORY)&&!eLayout.enabled(HudComponent.EQUIPMENT)&&eLayout.petProgressBounds()==null,"native "+(creative?"creative":"survival")+" inventory hides item rows and Pet frame");
                    s.check(hover(beforeInventory.bounds(HudComponent.EQUIPMENT),8,width,height)==null,"hidden equipment has no HUD hover target in native inventory");
                    var inv=beforeInventory.bounds(HudComponent.INVENTORY);
                    s.check(InventoryHudRenderer.hovered(width,height,inv.x()+8,inv.y()+8)==null,"hidden inventory has no HUD hover target in native inventory");
                    s.check(!PetGrowthHud.tooltip(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),(int)frame.x()+3,(int)frame.y()+10),"native inventory cannot hover the hidden XP frame");
                    for(var component:new HudComponent[]{HudComponent.HEALTH,HudComponent.MANA,HudComponent.HOTBAR})
                        s.check(eLayout.enabled(component)==beforeInventory.enabled(component)&&eLayout.bounds(component).equals(beforeInventory.bounds(component)),"native inventory retains "+component+" layout");
                    double hotbarTop=c.inventoryHud.replaceHotbar?eLayout.bounds(HudComponent.HOTBAR).y():height-22;
                    s.check(Math.abs(eLayout.bounds(HudComponent.EXPERIENCE).y()-Math.max(0,hotbarTop-13))<.01,"opening native inventory moves XP directly above the hotbar");
                    boolean replace=c.inventoryHud.replaceHotbar;c.inventoryHud.replaceHotbar=false;
                    var emptyState=new GuiRenderState();InventoryHudRenderer.render(new GuiGraphicsExtractor(s.mc,emptyState,0,0),false);
                    int[] itemCount={0};emptyState.forEachItem(item->itemCount[0]++);
                    s.check(itemCount[0]==0,"native inventory extracts no hidden Inventory HUD or equipment models");
                    c.inventoryHud.replaceHotbar=replace;
                }
            } finally {s.mc.gameMode.setLocalMode(oldLocalMode);s.mc.player.containerMenu=s.mc.player.inventoryMenu;s.mc.gui.setScreen(new ChatScreen("",false));}
            var afterInventory=InventoryHudRenderer.layout(c,width,height);
            s.check(afterInventory.bounds(HudComponent.INVENTORY).equals(beforeInventory.bounds(HudComponent.INVENTORY))&&afterInventory.petProgressBounds().equals(beforeInventory.petProgressBounds()),"closing native inventory restores exact rows and attached Pet frame");
            s.check(c.inventoryHud.enabled&&c.inventoryHud.equipment&&c.inventoryHud.petProgress&&positions.equals(new com.google.gson.Gson().toJson(c.hudPositions)),"temporary inventory hiding preserves toggles and saved positions");
            s.check(EquipmentPetCache.pet()==cachedBeforeInventory,"opening and closing native inventories never clears the Pet cache");

            c.storage.enabled=true;c.storage.hudInteraction=true;
            // This section requires the same local SkyBlock context as ContainerSmoke, including
            // libraryOnly runs which do not execute ContainerSmoke first. Never contact a server.
            serverDataField.set(s.mc.getConnection(),new net.minecraft.client.multiplayer.ServerData("Pet Growth fixture","localhost",net.minecraft.client.multiplayer.ServerData.Type.OTHER));
            var menu=ChestMenu.sixRows(141,s.mc.player.getInventory());s.mc.player.containerMenu=menu;
            s.mc.gui.setScreen(new ContainerScreen(menu,s.mc.player.getInventory(),Component.literal("Ender Chest (1/9)")));
            var screen=(AbstractContainerScreen<?>)s.mc.gui.screen();
            screen.extractRenderState(new GuiGraphicsExtractor(s.mc,new GuiRenderState(),0,0),0,0,0);
            layout=HudLayout.resolve(c,screen.width,screen.height);gear=layout.bounds(HudComponent.EQUIPMENT);frame=layout.petProgressBounds();
            var spy=new ContainerSmoke.InputSpy(s);s.mc.gameMode=spy;menu.setCarried(new ItemStack(Items.EMERALD,7));
            for(var target:List.of(new double[]{slotX(gear,8)+5,gear.y()+8},new double[]{frame.x()+3,frame.y()+10})) {
                double x=target[0],y=target[1];
                s.check(StorageOverlay.equipmentAt(x,y)&&StorageOverlay.hovered(screen,x,y)==null,"Pet icon and XP frame have no Storage container-slot target");
                var press=new MouseButtonEvent(x,y,new MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0));
                s.check(screen.mouseClicked(press,false)&&screen.mouseDragged(press,4,3)&&screen.mouseReleased(press),"Pet icon and XP frame consume pickup and drag input");
                mouseX.setDouble(mouse,x*s.mc.getWindow().getScreenWidth()/screen.width);mouseY.setDouble(mouse,y*s.mc.getWindow().getScreenHeight()/screen.height);
                s.check(screen.keyPressed(new KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_1,0,0)),"Pet icon and XP frame consume hotbar-swap key");
            }
            s.check(spy.clicks==0&&menu.getCarried().is(Items.EMERALD)&&menu.getCarried().getCount()==7,"read-only Pet Growth blocks click-through without changing cursor stack");
            menu.setCarried(ItemStack.EMPTY);
            s.check(has(tooltip(s,screen,frame.x()+frame.width()*.75,frame.y()+10),"pet.hud.total"),"Storage renders the attached XP tooltip through its owned screen");
        } finally {
            serverDataField.set(s.mc.getConnection(),previousServerData);
            s.mc.gameMode=previousMode;s.mc.player.containerMenu=previousMenu;
            dataField.set(null,previousData);xpField.set(null,previousXp);OrbHudClient.config=previousConfig;OrbHudClient.preview=previousPreview;
            mouseX.setDouble(mouse,savedX);mouseY.setDouble(mouse,savedY);
            s.mc.gui.setScreen(previousScreen);
        }
    }

    /** Kept for multiple rendered frames so screenshots capture the actual client HUD, not extract-only state. */
    private static final class ScreenshotFixture {
        final VisualSmoke s;
        Object previousData;OrbConfig previousConfig;boolean previousPreview;
        Screen previousScreen;net.minecraft.world.inventory.AbstractContainerMenu previousMenu;
        Field dataField,nextSaveField,mouseX,mouseY;
        long previousNextSave;double previousX,previousY;
        final ItemStack[] inventory=new ItemStack[36],armor=new ItemStack[4];
        final EquipmentSlot[] armorSlots={EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET};
        ScreenshotFixture(VisualSmoke s){this.s=s;}
        void begin()throws Exception {
            dataField=field(EquipmentPetCache.class,"DATA");previousData=dataField.get(null);
            nextSaveField=field(EquipmentPetCache.class,"nextSave");previousNextSave=nextSaveField.getLong(null);
            // The production tick still runs during real screenshots. Keep the temporary data in memory only.
            nextSaveField.setLong(null,Long.MAX_VALUE);
            previousConfig=OrbHudClient.config;previousPreview=OrbHudClient.preview;previousScreen=s.mc.gui.screen();previousMenu=s.mc.player.containerMenu;
            mouseX=field(s.mc.mouseHandler.getClass(),"xpos");mouseY=field(s.mc.mouseHandler.getClass(),"ypos");
            previousX=mouseX.getDouble(s.mc.mouseHandler);previousY=mouseY.getDouble(s.mc.mouseHandler);
            var fixture=new EquipmentPetData<ItemStack>(ItemStack::matches);
            fixture.activate((String)VisualSmoke.staticField(EquipmentPetCache.class,"account"),(String)VisualSmoke.staticField(EquipmentPetCache.class,"profile"),
                (String)VisualSmoke.staticField(EquipmentPetCache.class,"realm"),(long)VisualSmoke.staticField(EquipmentPetCache.class,"epoch"));
            dataField.set(null,fixture);
            OrbHudClient.config=new OrbConfig();OrbHudClient.preview=true;
            var c=OrbHudClient.config;c.language=UiLanguage.EN_US;c.animate=false;
            c.inventoryHud.enabled=c.inventoryHud.equipment=c.inventoryHud.replaceHotbar=c.inventoryHud.petProgress=c.inventoryHud.petLevel=true;
            Item[] gear={Items.GOLD_NUGGET,Items.ELYTRA,Items.LEATHER,Items.LEAD};
            for(int i=0;i<4;i++)fixture.equipment(i,new ItemStack(gear[i]));
            EquipmentPetCache.observeMenu("Pets",List.of(pet(10_000_000,true)));
            Item[] entries={Items.DIAMOND_SWORD,Items.BOW,Items.DIAMOND_PICKAXE,Items.ENCHANTED_BOOK,Items.ENDER_PEARL,Items.GOLDEN_APPLE,Items.DIAMOND,Items.CHEST,Items.NETHER_STAR};
            for(int i=0;i<36;i++){inventory[i]=s.mc.player.getInventory().getItem(i).copy();s.mc.player.getInventory().setItem(i,new ItemStack(entries[i%entries.length],i>8&&i%3==0?16:1));}
            Item[] armorItems={Items.DIAMOND_HELMET,Items.DIAMOND_CHESTPLATE,Items.DIAMOND_LEGGINGS,Items.DIAMOND_BOOTS};
            for(int i=0;i<4;i++){armor[i]=s.mc.player.getItemBySlot(armorSlots[i]).copy();s.mc.player.setItemSlot(armorSlots[i],new ItemStack(armorItems[i]));}
            s.mc.player.containerMenu=s.mc.player.inventoryMenu;s.mc.gui.setScreen(new ChatScreen("",false));
            mouseX.setDouble(s.mc.mouseHandler,4);mouseY.setDouble(s.mc.mouseHandler,4);
        }
        void hover()throws Exception {
            var screen=s.mc.gui.screen();var frame=HudLayout.resolve(OrbHudClient.config,screen.width,screen.height).petProgressBounds();
            mouseX.setDouble(s.mc.mouseHandler,(frame.x()+frame.width()*.75)*s.mc.getWindow().getScreenWidth()/screen.width);
            mouseY.setDouble(s.mc.mouseHandler,(frame.y()+frame.height()*.5)*s.mc.getWindow().getScreenHeight()/screen.height);
            s.check(PetGrowthHud.state().known()&&PetGrowthHud.state().totalXp()==10_000_000,"multi-frame screenshot retains its passive synthetic Pet observation");
        }
        void restore()throws Exception {
            dataField.set(null,previousData);nextSaveField.setLong(null,previousNextSave);
            for(int i=0;i<36;i++)s.mc.player.getInventory().setItem(i,inventory[i]);
            for(int i=0;i<4;i++)s.mc.player.setItemSlot(armorSlots[i],armor[i]);
            OrbHudClient.config=previousConfig;OrbHudClient.preview=previousPreview;s.mc.player.containerMenu=previousMenu;
            s.mc.gui.setScreen(previousScreen);mouseX.setDouble(s.mc.mouseHandler,previousX);mouseY.setDouble(s.mc.mouseHandler,previousY);
        }
    }

    private static void checkAttachment(VisualSmoke s,HudLayout layout,String label){
        var inv=layout.bounds(HudComponent.INVENTORY);var gear=layout.bounds(HudComponent.EQUIPMENT);var hot=layout.bounds(HudComponent.HOTBAR);var frame=layout.petProgressBounds();
        s.check(frame!=null&&close(frame.x(),inv.right())&&close(frame.width(),12*inv.width()/182),label+" Pet frame touches Inventory right edge and scales with it");
        s.check(close(frame.y(),Math.min(gear.y(),Math.min(inv.y(),hot.y())))&&close(frame.bottom(),Math.max(gear.bottom(),Math.max(inv.bottom(),hot.bottom()))),label+" Pet frame spans equipment, inventory and replacement hotbar");
    }
    private static void rarityCoordinates(VisualSmoke s,HudLayout.Rect gear)throws Exception {
        var first=field(RarityBackgroundBridge.class,"devonian");var second=field(RarityBackgroundBridge.class,"noamm");var initialized=field(RarityBackgroundBridge.class,"initialized");
        Object oldFirst=first.get(null),oldSecond=second.get(null);boolean oldInitialized=initialized.getBoolean(null);
        var positions=new ArrayList<int[]>();
        try {
            first.set(null,new RarityBackgroundBridge.Provider("Pet Growth fixture"){
                boolean enabled(boolean hotbar){return true;}
                void render(GuiGraphicsExtractor g,ItemStack item,int x,int y){if(item==EquipmentPetCache.pet())positions.add(new int[]{x,y});}
            });second.set(null,null);initialized.setBoolean(null,true);
            render(s);
            s.check(positions.size()==1&&positions.getFirst()[0]==Math.round(slotX(gear,8))&&positions.getFirst()[1]==Math.round(gear.y()+3*gear.width()/182),"ninth-slot Pet rarity bridge receives final absolute screen coordinates exactly once");
        }finally{first.set(null,oldFirst);second.set(null,oldSecond);initialized.setBoolean(null,oldInitialized);}
    }
    private static InventoryHudRenderer.Hover hover(HudLayout.Rect gear,int column,int width,int height){
        double scale=gear.width()/182;return InventoryHudRenderer.hovered(width,height,slotX(gear,column)+5*scale,gear.y()+8*scale);
    }
    private static double slotX(HudLayout.Rect gear,int column){return gear.x()+(3+column*20)*gear.width()/182;}
    private static List<String> render(VisualSmoke s){var state=new GuiRenderState();InventoryHudRenderer.render(new GuiGraphicsExtractor(s.mc,state,0,0),false);return TooltipFixSmoke.text(state);}
    private static List<String> tooltip(VisualSmoke s,Screen screen,double x,double y){
        var state=new GuiRenderState();screen.extractRenderStateWithTooltipAndSubtitles(new GuiGraphicsExtractor(s.mc,state,(int)x,(int)y),(int)x,(int)y,0);return TooltipFixSmoke.text(state);
    }
    private static String join(List<String> lines){return String.join(" ",lines).replaceAll("\\s+"," ");}
    private static boolean has(List<String> lines,String key){return join(lines).contains(UiText.of(key).getString().replaceAll("\\s+"," "));}
    private static long occurrences(List<String> lines,String text){return lines.stream().filter(text::equals).count();}
    private static boolean close(double left,double right){return Math.abs(left-right)<.01;}
    private static Field field(Class<?> type,String name)throws Exception{var field=type.getDeclaredField(name);field.setAccessible(true);return field;}
    private static ItemStack pet(double xp,boolean includeXp){
        var pet=new ItemStack(Items.PLAYER_HEAD);pet.set(DataComponents.CUSTOM_NAME,Component.literal("[Lvl 1] Growth Sheep"));
        var tag=new CompoundTag();tag.putString("id","PET");
        tag.putString("petInfo","{\"type\":\"SHEEP\",\"tier\":\"LEGENDARY\",\"uuid\":\"lus-pet-growth\""+(includeXp?",\"exp\":"+xp:"")+"}");
        pet.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));
        pet.set(DataComponents.LORE,new ItemLore(List.of(Component.literal("LEGENDARY").withStyle(style->style.withColor(0xffaa00).withItalic(false)),Component.literal("Click to despawn!"))));
        pet.set(DataComponents.PROFILE,ResolvableProfile.createResolved(new GameProfile(UUID.fromString("00000000-0000-0000-0000-000000000142"),"GrowthFixture")));
        return pet;
    }
    private static ItemStack levelOnlyPet(String type,int level){
        var item=pet(0,false);item.set(DataComponents.CUSTOM_NAME,Component.literal("[Lvl "+level+"] Growth "+type));
        var tag=item.get(DataComponents.CUSTOM_DATA).copyTag();
        tag.putString("petInfo","{\"type\":\""+type+"\",\"tier\":\"LEGENDARY\",\"uuid\":\"growth-"+type+"\"}");
        item.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));return item;
    }
}
