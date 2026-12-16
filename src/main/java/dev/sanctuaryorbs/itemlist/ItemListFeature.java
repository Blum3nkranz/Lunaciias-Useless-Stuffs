package dev.sanctuaryorbs.itemlist;

import java.io.*;
import java.lang.reflect.*;
import java.net.*;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import org.slf4j.*;

/** Optional REI boundary. Loading this class with no REI installed never resolves any REI types. */
public final class ItemListFeature {
    public static final Logger LOG=LoggerFactory.getLogger("lus-itemlist");
    public enum Provider { LUS, SKYBLOCKER, NONE }
    public record Area(int x,int y,int width,int height){}
    @FunctionalInterface public interface HoverProvider {ItemStack hovered(Screen screen,double x,double y);}
    private static HoverProvider hover=(s,x,y)->ItemStack.EMPTY;
    private static Function<Screen,List<Area>> exclusions=s->List.of();
    private static BooleanSupplier skyblock=()->false;
    public static volatile ItemListConfig config=new ItemListConfig();
    private static volatile Provider provider=Provider.NONE;
    private static volatile NeuData data;
    private static volatile Map<String,ItemStack> stacks=Map.of();
    private static volatile String status="",error="";
    private static CompletableFuture<NeuData> loading;
    private record Converted(Object registry,NeuData source,Map<String,ItemStack> items,long millis){}
    private static CompletableFuture<Converted> converting;
    private static NeuData pending;
    private static volatile int conversionProgress;
    private static boolean initialized,attempted,reiFailure,lastSkyblock;
    private static Object registryOwner;
    private static int ticks;
    private static Method reiTick,reiReload;
    private static Method upstreamWiki;
    private static boolean upstreamWikiResolved;
    private static Path cache(){return FabricLoader.getInstance().getConfigDir().resolve("lus-item-list/repository.zip");}
    public static void init(BooleanSupplier onSkyblock){if(initialized)return;initialized=true;skyblock=onSkyblock;config=ItemListConfig.load();
        // Item List is a REI data provider, not a page that must be opened to enable loading.
        if(reiPresent())try{var bridge=Class.forName("dev.sanctuaryorbs.itemlist.ReiBridge");reiTick=bridge.getMethod("tick");reiReload=bridge.getMethod("requestReload");}catch(ReflectiveOperationException|LinkageError e){diagnostic(e);}
        freezeProvider();if(provider==Provider.LUS)load(false);}
    public static void setHoverProvider(HoverProvider value){hover=Objects.requireNonNull(value);}
    public static void setExclusionProvider(Function<Screen,List<Area>> value){exclusions=Objects.requireNonNull(value);}
    public static ItemStack hovered(Screen screen,double x,double y){return hover.hovered(screen,x,y);}
    public static List<Area> exclusions(Screen screen){return exclusions.apply(screen);}
    public static boolean reiPresent(){return FabricLoader.getInstance().isModLoaded("roughlyenoughitems");}
    public static boolean onSkyblock(){return skyblock.getAsBoolean();}
    public static Provider provider(){return provider;}
    public static NeuData data(){return data;}
    public static Map<String,ItemStack> stacks(){return stacks;}
    public static String error(){return error;}
    public static String status(){return status;}
    public static boolean busy(){return loading!=null||converting!=null||pending!=null;}
    public static int converted(){return converting==null?stacks.size():conversionProgress;}
    public static int total(){return pending==null?(data==null?0:data.items.size()):pending.items.size();}
    /** Called at reload boundaries. Never let registerEntries and registerDisplays choose different owners. */
    public static synchronized void freezeProvider(){provider=chooseProvider(config.enabled,reiPresent(),skyblockerEnabled());}
    public static Provider chooseProvider(boolean enabled,boolean rei,boolean upstream){return !enabled||!rei?Provider.NONE:upstream?Provider.SKYBLOCKER:Provider.LUS;}
    private static boolean skyblockerEnabled(){
        if(!FabricLoader.getInstance().isModLoaded("skyblocker"))return false;
        try{Object c=Class.forName("de.hysky.skyblocker.config.SkyblockerConfigManager").getMethod("get").invoke(null);Object general=c.getClass().getField("general").get(c);Object list=general.getClass().getField("itemList").get(general);return list.getClass().getField("enableItemList").getBoolean(list);}
        catch(ReflectiveOperationException|LinkageError e){LOG.warn("Unknown Skyblocker Item List API; deferring to installed Skyblocker to avoid duplicates",e);return true;}
    }
    public static void setEnabled(boolean enabled){config.enabled=enabled;config.save();freezeProvider();if(enabled&&data==null&&!busy())attempted=false;requestReload();}
    public static void setCollapseVariants(boolean enabled){config.collapseVariants=enabled;config.save();requestReload();}
    public static net.minecraft.network.chat.Component label(String zh,String en){var mc=Minecraft.getInstance();return net.minecraft.network.chat.Component.literal(dev.sanctuaryorbs.OrbHudClient.config!=null&&dev.sanctuaryorbs.OrbHudClient.config.language.resolve(mc.options.languageCode).equals("zh_cn")?zh:en);}
    public static void tick(){
        if(!initialized)return;invoke(reiTick);var mc=Minecraft.getInstance();
        if(++ticks%20==0&&config.enabled&&provider==Provider.NONE){freezeProvider();requestReload();}
        if(!config.enabled||!reiPresent())return;
        boolean inSkyblock=onSkyblock();
        if(inSkyblock!=lastSkyblock){lastSkyblock=inSkyblock;if(data!=null)requestReload();}
        if(provider==Provider.LUS&&!attempted)load(false);
        if(loading!=null&&loading.isDone()) {
            try{pending=loading.join();status="converting";error="";LOG.info("Item List loaded {} source items",pending.items.size());}
            catch(CompletionException e){error=e.getCause()==null?e.toString():e.getCause().getMessage();status="failed";LOG.warn("Item List data load failed; retaining previous catalogue",e.getCause());}finally{loading=null;}
        }
        if(mc.level==null)return;
        if(converting!=null&&converting.isDone()){
            try{
                var result=converting.join();
                // A server switch must not publish components decoded against the previous world.
                if(result.registry()==mc.level.registryAccess()){
                    registryOwner=result.registry();data=result.source();stacks=result.items();pending=null;status="ready";
                    LOG.info("Item List ready: {} items converted in {} ms; requesting REI reload",stacks.size(),result.millis());requestReload();
                }
            }catch(CompletionException e){status="failed";error=String.valueOf(e.getCause());pending=null;LOG.warn("Item List conversion failed; retaining previous catalogue",e.getCause());}
            finally{converting=null;}
        }
        if(converting==null){
            if(pending==null&&data!=null&&registryOwner!=mc.level.registryAccess())pending=data;
            if(pending!=null){
                var source=pending;var registry=mc.level.registryAccess();
                var ops=registry.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
                conversionProgress=0;status="converting";
                // No world, screen or Minecraft access on the worker: only immutable source data,
                // frozen registry lookup and newly allocated ItemStacks. Publish once on the client.
                converting=CompletableFuture.supplyAsync(()->{
                    long start=System.nanoTime();var items=new LinkedHashMap<String,ItemStack>();
                    for(var item:source.items.values()){items.put(item.id(),NeuItemBuilder.build(item,source,ops));conversionProgress++;}
                    return new Converted(registry,source,Collections.unmodifiableMap(items),(System.nanoTime()-start)/1_000_000);
                });
            }
        }
    }
    public static void refresh(){if(provider==Provider.SKYBLOCKER){status="skyblocker";return;}load(true);}
    public static synchronized void load(boolean refresh){
        if(busy()||provider!=Provider.LUS||!reiPresent()||!refresh&&data!=null)return;attempted=true;status="loading";error="";
        loading=CompletableFuture.supplyAsync(()->{try{
            Path path=cache();if(!refresh&&Files.isRegularFile(path))return NeuData.readZip(path);
            // Reuse a complete local public repository without loading Skyblocker's code or fetching Git.
            Path local=FabricLoader.getInstance().getConfigDir().resolve("skyblocker/item-repo");
            if(!refresh&&Files.isDirectory(local.resolve("items"))){try{return NeuData.readDirectory(local);}catch(IOException e){LOG.warn("Local NEU data unavailable; trying repository download",e);}}
            Files.createDirectories(path.getParent());Path temporary=Files.createTempFile(path.getParent(),"download-",".zip");
            try{
                var client=HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();
                var request=HttpRequest.newBuilder(URI.create("https://codeload.github.com/NotEnoughUpdates/NotEnoughUpdates-REPO/zip/refs/heads/master")).timeout(Duration.ofMinutes(3)).header("User-Agent","LUS-ItemList/0.9.12").build();
                var response=client.send(request,HttpResponse.BodyHandlers.ofInputStream());
                try(var input=response.body();var output=Files.newOutputStream(temporary)){if(response.statusCode()!=200)throw new IOException("Repository HTTP "+response.statusCode());byte[] buffer=new byte[65536];long total=0;int read;while((read=input.read(buffer))>=0){total+=read;if(total>512L*1024*1024)throw new IOException("Repository download exceeds 512 MiB");output.write(buffer,0,read);}}
                var parsed=NeuData.readZip(temporary);try{Files.move(temporary,path,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){Files.move(temporary,path,StandardCopyOption.REPLACE_EXISTING);}return parsed;
            }finally{Files.deleteIfExists(temporary);}
        }catch(Exception e){throw new CompletionException(e);}});
    }
    public static void requestReload(){invoke(reiReload);}
    private static void invoke(Method method){if(method==null||reiFailure)return;try{method.invoke(null);}catch(ReflectiveOperationException|LinkageError e){diagnostic(e);}}
    private static void diagnostic(Throwable e){if(!reiFailure){reiFailure=true;LOG.warn("Optional REI bridge unavailable",e);}error="REI bridge unavailable";}
    public static String wiki(ItemStack item){String id=ItemIdentity.neuId(item);if(data!=null){var entry=data.items.get(id);if(entry!=null&&entry.json().has("info"))for(var v:entry.json().getAsJsonArray("info")){String link=v.getAsString();if(validWiki(link))return link;}}
        if(provider==Provider.SKYBLOCKER)try{
            if(!upstreamWikiResolved){upstreamWikiResolved=true;upstreamWiki=Class.forName("de.hysky.skyblocker.skyblock.itemlist.ItemRepository").getMethod("getWikiLink",String.class);}
            if(upstreamWiki!=null){Object result=upstreamWiki.invoke(null,id);if(result instanceof String s&&validWiki(s))return s;}
        }catch(ReflectiveOperationException|LinkageError e){LOG.debug("Skyblocker Wiki link not available",e);}return "";}
    public static boolean validWiki(String url){try{var uri=URI.create(url);return uri.getScheme().equals("https")&&uri.getHost().equals("hypixelskyblock.minecraft.wiki");}catch(RuntimeException e){return false;}}
    public static void installFixture(NeuData fixture,Map<String,ItemStack> items){data=fixture;stacks=Map.copyOf(items);attempted=true;config.enabled=true;freezeProvider();registryOwner=Minecraft.getInstance().level==null?null:Minecraft.getInstance().level.registryAccess();requestReload();}
}
