package dev.sanctuaryorbs;

import dev.sanctuaryorbs.itemlist.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import dev.sanctuaryorbs.core.ItemListHudBridge;

/** Real REI registry/render checks in an isolated integrated world; no server commands or downloads. */
final class ItemListSmoke {
    private static Screen previous;
    private static ItemListConfig previousConfig;
    private static ItemStack product;
    private static Object upstreamListConfig;
    private static boolean upstreamWasEnabled;
    private ItemListSmoke(){}
    static void enqueue(VisualSmoke s){
        if(Boolean.getBoolean("lus.smoke.upstreamCache"))s.steps.add(new VisualSmoke.Action(){int attempts;public void run()throws Exception{
            boolean ready=(Boolean)Class.forName("de.hysky.skyblocker.skyblock.itemlist.ItemRepository").getMethod("filesImported").invoke(null);
            if(!ready){if(++attempts>180)throw new AssertionError("Timed out waiting for the upstream public catalogue");s.steps.addFirst(this);}
        }});
        s.steps.add(()->prepare(s));
        s.waitUntil(()->ItemListFeature.data()!=null&&!ItemListFeature.busy());
        for(int i=0;i<12;i++)s.steps.add(()->{});
        s.steps.add(()->{s.mc.player.containerMenu=s.mc.player.inventoryMenu;s.mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(s.mc.player));});
        s.steps.add(()->verify(s));
        s.steps.add(()->s.shot("item-list-host"));
        for(String[] sample:List.of(new String[]{"ASPECT_OF_THE_END","skyblock_crafting"},new String[]{"REFINED_DIAMOND","skyblock_forge"},new String[]{"BONE","skyblock_npc_shop"},new String[]{"SHEEP;4","skyblock_kat_upgrade"})){
            s.steps.add(()->openUpstreamRecipe(s,sample[0],sample[1]));
            s.steps.add(()->{if(Boolean.getBoolean("lus.smoke.upstreamCache"))s.shot("item-list-upstream-"+sample[1]);});
        }
        for(var category:List.of(LusRecipe.CRAFTING,LusRecipe.FORGE,LusRecipe.NPC_SHOP,LusRecipe.KAT)){
            s.steps.add(()->openRecipe(s,category));
            s.steps.add(()->{if(ItemListFeature.provider()==ItemListFeature.Provider.LUS)s.shot("item-list-"+category.getPath());});
        }
        s.steps.add(()->checkTyping(s));
        s.steps.add(()->{if(ItemListFeature.provider()==ItemListFeature.Provider.LUS){s.check(collapsedGroups()>0,"REI has native LUS collapsible entries");ItemListFeature.setCollapseVariants(false);}});
        for(int i=0;i<12;i++)s.steps.add(()->{});
        s.steps.add(()->{if(ItemListFeature.provider()==ItemListFeature.Provider.LUS){s.check(collapsedGroups()==0,"turning collapse off removes native LUS groups");ItemListFeature.setCollapseVariants(true);}});
        for(int i=0;i<12;i++)s.steps.add(()->{});
        s.steps.add(()->{if(ItemListFeature.provider()==ItemListFeature.Provider.LUS)s.check(collapsedGroups()>0,"turning collapse on restores native LUS groups");});
        s.steps.add(()->setUpstreamEnabled(false));
        for(int i=0;i<12;i++)s.steps.add(()->{});
        s.steps.add(()->verifyUpstreamDisabled(s));
        s.steps.add(()->setUpstreamEnabled(true));
        for(int i=0;i<12;i++)s.steps.add(()->{});
        s.steps.add(()->verifyUpstreamRestored(s));
        s.steps.add(()->{if(ItemListFeature.reiPresent()&&!FabricLoader.getInstance().isModLoaded("skyblocker"))ItemListFeature.setEnabled(false);});
        for(int i=0;i<12;i++)s.steps.add(()->{});
        s.steps.add(()->{if(ItemListFeature.reiPresent()&&!FabricLoader.getInstance().isModLoaded("skyblocker")){s.check(ItemListFeature.provider()==ItemListFeature.Provider.NONE,"disabled import has no provider");s.check(importedCount()==0,"disabling removes LUS entries from the actual REI registry");ItemListFeature.setEnabled(true);}});
        for(int i=0;i<12;i++)s.steps.add(()->{});
        s.steps.add(()->{if(ItemListFeature.reiPresent()&&!FabricLoader.getInstance().isModLoaded("skyblocker"))s.check(importedCount()==1,"reenabling imports exactly one copy of each item");});
        s.steps.add(()->{s.mc.gui.setScreen(previous);ItemListFeature.config=previousConfig;ItemListFeature.freezeProvider();ItemListFeature.requestReload();});
    }
    private static void prepare(VisualSmoke s)throws Exception {
        previous=s.mc.gui.screen();previousConfig=ItemListFeature.config;ItemListFeature.config=new ItemListConfig();ItemListFeature.config.enabled=true;
        s.check(s.mc.hasSingleplayerServer(),"Item List checks use an isolated integrated world");
        Path zipFile=s.out.resolve("item-list-fixture.zip");
        try(var zip=new ZipOutputStream(Files.newOutputStream(zipFile))){
            try(var source=ItemListSmoke.class.getResourceAsStream("/itemlist/neu-real-samples.zip")){
                if(source==null)throw new IllegalStateException("Missing recorded NEU samples");
                try(var real=new ZipInputStream(source)){ZipEntry entry;while((entry=real.getNextEntry())!=null){if(entry.getName().endsWith("/constants/parents.json"))continue;zip.putNextEntry(new ZipEntry(entry.getName()));real.transferTo(zip);zip.closeEntry();}}
            }
            entry(zip,"constants/parents.json","{\"TEST_PRODUCT\":[\"DIAMOND\"]}");
            entry(zip,"items/DIAMOND.json","{\"internalname\":\"DIAMOND\",\"itemid\":\"minecraft:diamond\",\"displayname\":\"§bDiamond\",\"nbttag\":\"{ExtraAttributes:{id:\\\"DIAMOND\\\"}}\",\"lore\":[]}");
            entry(zip,"items/TEST_PRODUCT.json","""
                {"internalname":"TEST_PRODUCT","itemid":"minecraft:diamond_sword","displayname":"§bLUS recipe fixture",
                "nbttag":"{ExtraAttributes:{id:TEST_PRODUCT}}","lore":["§7Fixture lore"],"recipe":{"A1":"DIAMOND:2"},
                "info":["https://hypixelskyblock.minecraft.wiki/w/Aspect_of_the_End"],
                "recipes":[{"type":"forge","inputs":["DIAMOND:16"],"duration":3600},
                {"type":"npc_shop","cost":["SKYBLOCK_COIN:100"],"result":"TEST_PRODUCT:1"},
                {"type":"katgrade","input":"DIAMOND","output":"TEST_PRODUCT","time":900,"coins":50,"items":[]}]}
                """);
        }
        var data=NeuData.readZip(zipFile);var stacks=new HashMap<String,ItemStack>();for(var item:data.items.values())stacks.put(item.id(),NeuItemBuilder.build(item,data));product=stacks.get("TEST_PRODUCT");
        s.check(product!=null&&!product.is(Items.BARRIER)&&product.getHoverName().getString().equals("LUS recipe fixture"),"actual legacy DFU converts NEU name/model into a real ItemStack");
        s.check(product.get(DataComponents.LORE).lines().getFirst().getString().equals("Fixture lore"),"catalogue conversion preserves styled lore");
        s.check(ItemIdentity.neuId(product).equals("TEST_PRODUCT")&&ItemIdentity.skyblockId(product).equals("TEST_PRODUCT"),"converted catalogue preserves NEU and raw SkyBlock identities");
        s.check(stacks.get("ASPECT_OF_THE_END").is(Items.DIAMOND_SWORD),"recorded AOTE converts to its real item model");
        s.check(stacks.get("SHEEP;4").has(DataComponents.PROFILE),"recorded Sheep preserves its player-head profile");
        s.check(!stacks.get("SHEEP;4").getHoverName().getString().contains("{")&&stacks.get("SHEEP;4").get(DataComponents.LORE).lines().stream().noneMatch(c->c.getString().contains("{")),"real petnums resolves Sheep level/stat placeholders");
        s.check(!stacks.get("GOLDEN_DRAGON;4").is(Items.BARRIER),"recorded Golden Dragon with special level data converts");
        s.check(data.overlays.size()>0&&stacks.get("ABYSMAL_LASSO").has(DataComponents.ITEM_MODEL),"actual modern overlay preserves item-model components");
        if(!ItemListFeature.reiPresent()||FabricLoader.getInstance().isModLoaded("skyblocker"))ItemListFeature.installFixture(data,stacks);
        else {
            var cached=FabricLoader.getInstance().getConfigDir().resolve("lus-item-list/repository.zip");Files.createDirectories(cached.getParent());Files.copy(zipFile,cached,StandardCopyOption.REPLACE_EXISTING);
            for(String field:List.of("data","loading","converting","pending","pendingStacks")){var f=ItemListFeature.class.getDeclaredField(field);f.setAccessible(true);f.set(null,null);}
            ItemListFeature.setEnabled(true);
        }
        s.check(ItemListFeature.chooseProvider(true,true,true)==ItemListFeature.Provider.SKYBLOCKER,"coinstalled enabled Skyblocker has exclusive provider ownership");
        s.check(ItemListFeature.chooseProvider(true,true,false)==ItemListFeature.Provider.LUS,"standalone REI uses the LUS provider");
        s.check(ItemListFeature.chooseProvider(true,false,false)==ItemListFeature.Provider.NONE,"missing REI never activates the integration");
        for(var recipe:data.recipes.stream().filter(r->r.output().id().equals("TEST_PRODUCT")).toList()){var view=LusRecipe.of(recipe);s.check(!view.getInputs().isEmpty()&&!view.getOutputs().getFirst().isEmpty(),"actual "+recipe.kind()+" resolves inputs and output");s.check(!view.getInputSlots(150,84).isEmpty()&&view.getOutputSlots(150,84).size()==1,"actual "+recipe.kind()+" has original-port slot layout");}
        ItemStack pet=new ItemStack(Items.PLAYER_HEAD);var tag=new CompoundTag();tag.putString("id","PET");tag.putString("petInfo","{\"type\":\"SHEEP\",\"tier\":\"LEGENDARY\"}");pet.set(DataComponents.CUSTOM_DATA,CustomData.of(tag));s.check(ItemIdentity.neuId(pet).equals("SHEEP;4"),"live Pet identity maps to exact catalogue rarity");
        ItemStack book=new ItemStack(Items.ENCHANTED_BOOK);var enchants=new CompoundTag();enchants.putInt("sharpness",7);var bookTag=new CompoundTag();bookTag.putString("id","ENCHANTED_BOOK");bookTag.put("enchantments",enchants);book.set(DataComponents.CUSTOM_DATA,CustomData.of(bookTag));s.check(ItemIdentity.neuId(book).equals("SHARPNESS;7"),"live enchant identity retains its level");
        enchants.putInt("sharpness",8);bookTag.put("enchantments",enchants);book.set(DataComponents.CUSTOM_DATA,CustomData.of(bookTag));s.check(ItemIdentity.neuId(book).equals("SHARPNESS;8"),"item identity cache invalidates when custom data changes");
        s.mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(s.mc.player));
    }

    private static void setUpstreamEnabled(boolean restore)throws Exception {
        if(!ItemListFeature.reiPresent()||!FabricLoader.getInstance().isModLoaded("skyblocker"))return;
        if(upstreamListConfig==null){Object config=Class.forName("de.hysky.skyblocker.config.SkyblockerConfigManager").getMethod("get").invoke(null);Object general=config.getClass().getField("general").get(config);upstreamListConfig=general.getClass().getField("itemList").get(general);upstreamWasEnabled=upstreamListConfig.getClass().getField("enableItemList").getBoolean(upstreamListConfig);}
        upstreamListConfig.getClass().getField("enableItemList").setBoolean(upstreamListConfig,restore?upstreamWasEnabled:false);ItemListFeature.requestReload();
    }
    private static void verifyUpstreamDisabled(VisualSmoke s)throws Exception {
        if(upstreamListConfig==null)return;s.check(ItemListFeature.provider()==ItemListFeature.Provider.LUS,"disabled upstream Item List transfers ownership to LUS at reload");
        openRecipe(s,LusRecipe.CRAFTING);
    }
    private static void verifyUpstreamRestored(VisualSmoke s)throws Exception {
        if(upstreamListConfig==null)return;
        s.check(ItemListFeature.provider()==(upstreamWasEnabled?ItemListFeature.Provider.SKYBLOCKER:ItemListFeature.Provider.LUS),"restoring upstream enabled state restores correct provider");
        if(upstreamWasEnabled){var registryType=Class.forName("me.shedaniel.rei.api.client.registry.category.CategoryRegistry");Object registry=registryType.getMethod("getInstance").invoke(null);var idType=Class.forName("me.shedaniel.rei.api.common.category.CategoryIdentifier");Object id=idType.getMethod("of",net.minecraft.resources.Identifier.class).invoke(null,LusRecipe.CRAFTING);s.check(((Optional<?>)registryType.getMethod("tryGet",idType).invoke(registry,id)).isEmpty(),"restoring Skyblocker removes temporary LUS categories");}
    }
    private static void verify(VisualSmoke s)throws Exception {
        product=ItemListFeature.stacks().get("TEST_PRODUCT");
        s.check(product!=null,"background loader imports the cached catalogue without an Item List page");
        var alreadyLoaded=ItemListFeature.data();ItemListFeature.load(false);s.check(!ItemListFeature.busy()&&ItemListFeature.data()==alreadyLoaded,"opening a ready cached catalogue does not parse, convert or download again");
        if(ItemListFeature.reiPresent()){
            var loading=ItemListFeature.class.getDeclaredField("loading");loading.setAccessible(true);var error=ItemListFeature.class.getDeclaredField("error");error.setAccessible(true);var status=ItemListFeature.class.getDeclaredField("status");status.setAccessible(true);Object oldError=error.get(null),oldStatus=status.get(null);
            loading.set(null,java.util.concurrent.CompletableFuture.failedFuture(new java.io.IOException("Offline refresh failure fixture")));ItemListFeature.tick();
            s.check(ItemListFeature.data()==alreadyLoaded&&ItemListFeature.stacks().get("TEST_PRODUCT")==product&&!ItemListFeature.busy(),"failed refresh retains the previous working data and ItemStacks");
            error.set(null,oldError);status.set(null,oldStatus);
        }
        s.check(s.mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>,"REI catalogue uses the normal inventory screen");
        s.check(s.mc.player.containerMenu==((net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>)s.mc.gui.screen()).getMenu(),"REI import uses the real native inventory menu");
        s.check(ItemListFeature.wiki(product).equals("https://hypixelskyblock.minecraft.wiki/w/Aspect_of_the_End"),"Wiki action uses the repository's authoritative per-item link");
        if(!ItemListFeature.reiPresent()){s.check(ItemListFeature.provider()==ItemListFeature.Provider.NONE,"missing REI retains an actionable host without resolving plugin classes");return;}
        var categories=Class.forName("me.shedaniel.rei.api.client.registry.category.CategoryRegistry");Object registry=categories.getMethod("getInstance").invoke(null);
        var identifier=Class.forName("me.shedaniel.rei.api.common.category.CategoryIdentifier");var of=identifier.getMethod("of",net.minecraft.resources.Identifier.class);var get=categories.getMethod("tryGet",identifier);
        var runtimeType=Class.forName("me.shedaniel.rei.api.client.REIRuntime");Object runtime=runtimeType.getMethod("getInstance").invoke(null);
        s.check((Boolean)runtimeType.getMethod("isOverlayVisible").invoke(runtime),"native REI overlay remains visible in the player inventory");
        Object search=runtimeType.getMethod("getSearchTextField").invoke(runtime);Object bounds=search.getClass().getMethod("getBounds").invoke(search);var rectangle=bounds.getClass();int x=rectangle.getField("x").getInt(bounds),y=rectangle.getField("y").getInt(bounds),width=rectangle.getField("width").getInt(bounds),height=rectangle.getField("height").getInt(bounds);
        var screenRegistryType=Class.forName("me.shedaniel.rei.api.client.registry.screen.ScreenRegistry");Object screenRegistry=screenRegistryType.getMethod("getInstance").invoke(null);Object screenBounds=screenRegistryType.getMethod("getScreenBounds",Screen.class).invoke(screenRegistry,s.mc.gui.screen());Object previousScreen=runtimeType.getMethod("getPreviousScreen").invoke(runtime);
        System.out.println("ITEMLIST_DIAGNOSTIC host="+s.mc.gui.screen().width+"x"+s.mc.gui.screen().height+" search="+bounds+" bounds="+screenBounds+" previous="+(previousScreen==null?null:previousScreen.getClass().getName()));
        var deciderType=Class.forName("me.shedaniel.rei.api.client.registry.screen.OverlayDecider");for(Object decider:(List<?>)screenRegistryType.getMethod("getDeciders",Screen.class).invoke(screenRegistry,s.mc.gui.screen()))System.out.println("ITEMLIST_DIAGNOSTIC decider="+decider.getClass().getName()+" priority="+deciderType.getMethod("getPriority").invoke(decider)+" decision="+deciderType.getMethod("shouldScreenBeOverlaid",Screen.class).invoke(decider,s.mc.gui.screen()));
        var renderer=screenRegistry.getClass().getDeclaredField("lastRendererProvider");renderer.setAccessible(true);System.out.println("ITEMLIST_DIAGNOSTIC renderer="+renderer.get(screenRegistry));
        s.shot("item-list-before-visible-check");
        s.check(width>0&&height>0&&x>=0&&y>=0&&x+width<=s.mc.gui.screen().width&&y+height<=s.mc.gui.screen().height,"REI search field has visible in-window bounds on the host");
        var event=new net.minecraft.client.input.MouseButtonEvent(x+width/2d,y+height/2d,new net.minecraft.client.input.MouseButtonInfo(com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT,0));
        Object eventObject=Class.forName("dev.architectury.event.events.client.ClientScreenInputEvent").getField("MOUSE_CLICKED_PRE").get(null);Object invoker=Class.forName("dev.architectury.event.Event").getMethod("invoker").invoke(eventObject);
        Class.forName("dev.architectury.event.events.client.ClientScreenInputEvent$MouseClicked").getMethod("mouseClicked",net.minecraft.client.Minecraft.class,Screen.class,net.minecraft.client.input.MouseButtonEvent.class,boolean.class).invoke(invoker,s.mc,s.mc.gui.screen(),event,false);
        s.check((Boolean)Class.forName("me.shedaniel.rei.api.client.gui.widgets.TextField").getMethod("isFocused").invoke(search),"actual host input event focuses native REI search");
        Class.forName("me.shedaniel.rei.api.client.gui.widgets.TextField").getMethod("setFocused",boolean.class).invoke(search,false);
        if(FabricLoader.getInstance().isModLoaded("skyblocker")){
            s.check(ItemListFeature.provider()==ItemListFeature.Provider.SKYBLOCKER,"runtime coinstall freezes Skyblocker as provider");
            s.check(((Optional<?>)get.invoke(registry,of.invoke(null,LusRecipe.CRAFTING))).isEmpty(),"coinstall does not register duplicate LUS categories");
            var upstreamRepository=Class.forName("de.hysky.skyblocker.skyblock.itemlist.ItemRepository");
            s.check(ItemListFeature.validWiki((String)upstreamRepository.getMethod("getWikiLink").invoke(null)),"installed Skyblocker exposes the verified official Wiki API");
            Object upstreamLink=upstreamRepository.getMethod("getWikiLink",String.class).invoke(null,"ASPECT_OF_THE_END");
            s.check(upstreamLink==null||ItemListFeature.validWiki((String)upstreamLink),"actual Skyblocker item-link invocation is compatible; unloaded repository may return no link");
        }else{
            s.check(ItemListFeature.provider()==ItemListFeature.Provider.LUS,"standalone runtime chooses LUS");
            for(var id:List.of(LusRecipe.CRAFTING,LusRecipe.FORGE,LusRecipe.NPC_SHOP,LusRecipe.KAT))s.check(((Optional<?>)get.invoke(registry,of.invoke(null,id))).isPresent(),"REI actually registers "+id);
            s.check(((Optional<?>)runtimeType.getMethod("getOverlay").invoke(runtime)).isPresent(),"native REI overlay attaches to the ordinary inventory");
        }
    }
    private static void openRecipe(VisualSmoke s,net.minecraft.resources.Identifier category)throws Exception {
        if(!ItemListFeature.reiPresent()||ItemListFeature.provider()!=ItemListFeature.Provider.LUS)return;
        openRecipeFor(s,category,product);
    }
    private static void openUpstreamRecipe(VisualSmoke s,String item,String category)throws Exception {
        if(!Boolean.getBoolean("lus.smoke.upstreamCache"))return;
        var repository=Class.forName("de.hysky.skyblocker.skyblock.itemlist.ItemRepository");
        s.check((Boolean)repository.getMethod("filesImported").invoke(null),"actual Skyblocker catalogue finished reading the copied public NEU cache");
        Object flexible=repository.getMethod("getItemStack",String.class).invoke(null,item);
        ItemStack stack=(ItemStack)flexible.getClass().getMethod("getStackOrThrow").invoke(flexible);
        s.check(!stack.isEmpty(),"upstream catalogue supplies real "+item);
        openRecipeFor(s,net.minecraft.resources.Identifier.fromNamespaceAndPath("skyblocker",category),stack);
    }
    private static void openRecipeFor(VisualSmoke s,net.minecraft.resources.Identifier category,ItemStack stack)throws Exception {
        s.mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(s.mc.player));
        var entryType=Class.forName("me.shedaniel.rei.api.common.entry.EntryStack");
        Object entry=Class.forName("me.shedaniel.rei.api.common.util.EntryStacks").getMethod("of",ItemStack.class).invoke(null,stack);
        var categoryType=Class.forName("me.shedaniel.rei.api.common.category.CategoryIdentifier");Object id=categoryType.getMethod("of",net.minecraft.resources.Identifier.class).invoke(null,category);
        var builderType=Class.forName("me.shedaniel.rei.api.client.view.ViewSearchBuilder");Object builder=builderType.getMethod("builder").invoke(null);
        builderType.getMethod("addRecipesFor",entryType).invoke(builder,entry);builderType.getMethod("filterCategory",categoryType).invoke(builder,id);
        s.check((Boolean)builderType.getMethod("open").invoke(builder),"REI opens actual "+category+" recipe widgets");
        s.check(!(s.mc.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>),"recipe action opens REI's real recipe Screen for "+category);
    }
    private static void checkTyping(VisualSmoke s)throws Exception {
        if(!ItemListFeature.reiPresent())return;
        var host=s.mc.gui.screen();var chat=new net.minecraft.client.gui.screens.ChatScreen("",false);s.mc.gui.setScreen(chat);
        ItemListFeature.setHoverProvider((screen,x,y)->product);
        try{
            var registryType=Class.forName("me.shedaniel.rei.api.client.registry.screen.ScreenRegistry");var registry=registryType.getMethod("getInstance").invoke(null);var pointType=Class.forName("me.shedaniel.math.Point");var point=pointType.getConstructor(int.class,int.class).newInstance(50,50);
            Object focused=registryType.getMethod("getFocusedStack",Screen.class,pointType).invoke(registry,chat,point);
            s.check(focused==null||(Boolean)Class.forName("me.shedaniel.rei.api.common.entry.EntryStack").getMethod("isEmpty").invoke(focused),"typing in chat does not expose a HUD stack to REI R/U handlers");
            chat.charTyped(new net.minecraft.client.input.CharacterEvent('r'));chat.charTyped(new net.minecraft.client.input.CharacterEvent('u'));
            s.check(chat.children().stream().anyMatch(c->c instanceof net.minecraft.client.gui.components.EditBox box&&box.getValue().equals("ru")),"R/U characters remain normal chat text");
        }finally{ItemListHudBridge.init();s.mc.gui.setScreen(host);}
    }
    private static long collapsedGroups()throws Exception {
        Object r=me.shedaniel.rei.api.client.registry.entry.CollapsibleEntryRegistry.getInstance();long count=0;
        for(Object e:(Collection<?>)r.getClass().getMethod("getEntries").invoke(r))if(((net.minecraft.resources.Identifier)e.getClass().getMethod("getId").invoke(e)).getNamespace().equals("sanctuary_orbs"))count++;return count;
    }
    private static long importedCount(){return me.shedaniel.rei.api.client.registry.entry.EntryRegistry.getInstance().getEntryStacks().filter(e->e.getValue() instanceof ItemStack item&&ItemIdentity.neuId(item).equals("TEST_PRODUCT")).count();}
    private static void entry(ZipOutputStream zip,String file,String json)throws Exception{zip.putNextEntry(new ZipEntry("NEU-fixture/"+file));zip.write(json.getBytes(StandardCharsets.UTF_8));zip.closeEntry();}
}

