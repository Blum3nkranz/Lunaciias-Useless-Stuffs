package dev.sanctuaryorbs;

import dev.sanctuaryorbs.itemlist.*;
import me.shedaniel.rei.api.client.registry.entry.EntryRegistry;
import me.shedaniel.rei.api.common.plugins.PluginManager;
import net.minecraft.world.item.ItemStack;

/** Starts from the persisted enabled/uncollapsed configuration, never installFixture or setEnabled. */
final class ItemListStartupSmoke {
    static void enqueue(VisualSmoke s){
        s.steps.add(()->{
            var server=net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl.class.getDeclaredField("serverData");server.setAccessible(true);
            server.set(s.mc.getConnection(),new net.minecraft.client.multiplayer.ServerData("REI startup fixture","localhost",net.minecraft.client.multiplayer.ServerData.Type.OTHER));
            s.check(ItemListFeature.onSkyblock(),"startup covers the SkyBlock entry replacement path");
        });
        waitFor(s,()->ItemListFeature.data()!=null&&!ItemListFeature.busy(),"startup catalogue conversion");
        s.steps.add(()->{s.check(ItemListFeature.config.enabled&&!ItemListFeature.config.collapseVariants,"startup uses persisted enabled/uncollapsed settings without toggles");s.check(ItemListFeature.provider()==ItemListFeature.Provider.LUS,"startup registers the LUS data provider");});
        waitForEntries(s);
        s.steps.add(()->{s.mc.player.containerMenu=s.mc.player.inventoryMenu;s.mc.gui.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(s.mc.player));});
        s.steps.add(()->me.shedaniel.rei.api.client.REIRuntime.getInstance().getSearchTextField().setText("Aspect of the End"));
        waitForSearch(s);
        s.steps.add(()->{verify(s);s.shot("item-list-startup-uncollapsed");});
        s.steps.add(()->{ItemListFeature.setCollapseVariants(true);});
        s.steps.add(()->{ItemListFeature.setCollapseVariants(false);ItemListFeature.requestReload();});
        waitForEntries(s);
        waitForSearch(s);
        s.steps.add(()->{verify(s);s.check(!ItemListFeature.config.collapseVariants,"latest collapse request survives in-flight reload");});
        s.steps.add(()->s.reload=s.mc.reloadResourcePacks());
        s.waitUntil(()->s.reload.isDone()&&s.mc.gui.overlay()==null);
        waitForEntries(s);
        waitForSearch(s);
        s.steps.add(()->{verify(s);verifyPendingRegistration(s);});
        PetGrowthSmoke.enqueue(s);
        s.steps.add(()->ItemListHudSmoke.run(s));
    }
    private static boolean target(Object value){return value instanceof ItemStack item&&ItemIdentity.neuId(item).equals("ASPECT_OF_THE_END");}
    private static void waitFor(VisualSmoke s,java.util.function.BooleanSupplier ready,String phase){
        s.steps.add(new VisualSmoke.Action(){int attempts;public void run(){
            if(!ready.getAsBoolean()){
                if(++attempts>120)throw new AssertionError(phase+": "+ItemListFeature.status()+" / "+ItemListFeature.converted()+" / "+ItemListFeature.error());
                s.steps.addFirst(this);
            }
        }});
    }
    private static void waitForSearch(VisualSmoke s){
        waitFor(s,()->me.shedaniel.rei.api.client.REIRuntime.getInstance().getOverlay().map(o->o.getEntryList().getEntries().anyMatch(e->target(e.getValue()))).orElse(false),"visible REI search result");
        s.steps.add(()->s.check(true,"actual REI search result shows AOTE without opening LUS settings"));
    }
    private static void verifyPendingRegistration(VisualSmoke s)throws Exception{
        var stacks=ItemListFeature.class.getDeclaredField("stacks");stacks.setAccessible(true);var saved=stacks.get(null);
        try{
            stacks.set(null,java.util.Map.of());
            var registry=(EntryRegistry)java.lang.reflect.Proxy.newProxyInstance(EntryRegistry.class.getClassLoader(),new Class<?>[]{EntryRegistry.class},(p,m,args)->{throw new AssertionError("An empty startup catalogue must not mutate REI: "+m.getName());});
            new LusReiPlugin().registerEntries(registry);
            s.check(true,"SkyBlock startup retains existing REI entries while catalogue is unavailable");
        }finally{stacks.set(null,saved);}
    }
    private static void waitForEntries(VisualSmoke s){
        s.steps.add(new VisualSmoke.Action(){int attempts;public void run()throws Exception{
            int tasks=((Number)Class.forName("me.shedaniel.rei.impl.common.plugins.ReloadManagerImpl").getMethod("countRunningReloadTasks").invoke(null)).intValue();
            if(tasks>0||PluginManager.areAnyReloading()||EntryRegistry.getInstance().getPreFilteredList().stream().noneMatch(e->target(e.getValue()))){
                if(++attempts>120)throw new AssertionError("Startup REI filtered list never received cached NEU entries: "+ItemListFeature.status()+" / "+ItemListFeature.error());
                s.steps.addFirst(this);
            }
        }});
    }
    private static void verify(VisualSmoke s){
        s.check(EntryRegistry.getInstance().getEntryStacks().filter(e->target(e.getValue())).count()==1,"real REI registry contains exactly one imported AOTE");
        s.check(EntryRegistry.getInstance().getPreFilteredList().stream().anyMatch(e->target(e.getValue())),"actual REI filtered overlay list includes AOTE without collapse workaround");
    }
}
