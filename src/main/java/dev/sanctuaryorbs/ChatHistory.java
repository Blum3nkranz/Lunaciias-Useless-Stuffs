package dev.sanctuaryorbs;

import com.google.gson.*;
import java.nio.file.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.network.chat.*;
import org.slf4j.LoggerFactory;

/** Owns local history IO. It never sends messages or invokes archived click events. */
public final class ChatHistory {
    private static final org.slf4j.Logger LOG=LoggerFactory.getLogger("lus-chat-history");
    private static final String SESSION=UUID.randomUUID().toString();
    private static final ScheduledExecutorService WRITES=Executors.newSingleThreadScheduledExecutor(r->daemon(r,"LUS chat writes"));
    private static final ExecutorService READS=Executors.newSingleThreadExecutor(r->daemon(r,"LUS chat queries"));
    private static final ExecutorService IMPORTS=Executors.newSingleThreadExecutor(r->daemon(r,"LUS chat import"));
    private static final ConcurrentLinkedQueue<ChatHistoryStore.Message> PENDING=new ConcurrentLinkedQueue<>();
    private static volatile boolean started,ready,paused,stopping;
    private static volatile String status="",failure="";
    private static ChatHistoryStore writer;private static volatile ChatHistoryStore reader;
    private static final java.util.concurrent.atomic.AtomicLong queryGeneration=new java.util.concurrent.atomic.AtomicLong();
    private static Object connectionIdentity,worldIdentity;private static long contextSerial;private static String contextSession=SESSION+"/0";
    private static Path root,database;
    private ChatHistory(){}
    private static Thread daemon(Runnable r,String name){var t=new Thread(r,name);t.setDaemon(true);return t;}
    public static void init(){
        root=FabricLoader.getInstance().getGameDir();database=root.resolve("lus/chat-history.sqlite");
        LOG.info("{}{}",ChatLogImporter.START,SESSION);started=true;
        WRITES.execute(()->{try{writer=new ChatHistoryStore(database);paused=writer.paused();writer.ownSession(SESSION);writer.pauseAt(SESSION,0,paused);
            if(paused)PENDING.clear();ready=true;importLogs();
        }catch(Exception ex){failed(ex);}});
        WRITES.scheduleWithFixedDelay(ChatHistory::drain,250,250,TimeUnit.MILLISECONDS);
    }
    private static void importLogs(){IMPORTS.execute(()->{try(var store=new ChatHistoryStore(database)){
        var failures=new ArrayList<String>();ChatLogImporter.scan(root.resolve("logs"),store,()->stopping,name->{status=name;if(name.startsWith("! ")){failures.add(name);LOG.warn("Chat log import skipped {}",name);}},SESSION);status=String.join("; ",failures);
    }catch(Exception ex){failed(ex);}});}
    public static void capture(GuiMessage message){
        if(!started||paused||stopping)return;
        var mc=Minecraft.getInstance();var now=ZonedDateTime.now();
        if(connectionIdentity!=mc.getConnection()||worldIdentity!=mc.level){connectionIdentity=mc.getConnection();worldIdentity=mc.level;contextSession=SESSION+"/"+(++contextSerial);}
        String server=mc.getSingleplayerServer()!=null?"Singleplayer: "+mc.getSingleplayerServer().getWorldData().getLevelName():mc.getCurrentServer()==null?"":mc.getCurrentServer().ip;
        PENDING.add(new ChatHistoryStore.Message(0,now.toInstant().toEpochMilli(),now.getOffset().getTotalSeconds(),contextSession,mc.getUser().getName()+" / "+mc.getUser().getProfileId(),server,message.source().name(),message.content().getString(),styleSnapshot(message.content()),false,false));
    }
    private static String styleSnapshot(Component text){
        var runs=new JsonArray();text.visit((style,value)->{var part=new JsonObject();part.addProperty("text",value);if(style.getColor()!=null)part.addProperty("color",style.getColor().getValue());part.addProperty("bold",style.isBold());part.addProperty("italic",style.isItalic());part.addProperty("underlined",style.isUnderlined());part.addProperty("strikethrough",style.isStrikethrough());runs.add(part);return Optional.empty();},Style.EMPTY);return runs.toString();
    }
    public static Component component(ChatHistoryStore.Message message){
        if(message.styles().isBlank())return ChatHistoryFormatting.parse(message.text(),Style.EMPTY);
        try{var output=Component.empty();for(var element:JsonParser.parseString(message.styles()).getAsJsonArray()){var p=element.getAsJsonObject();var style=Style.EMPTY.withBold(p.get("bold").getAsBoolean()).withItalic(p.get("italic").getAsBoolean()).withUnderlined(p.get("underlined").getAsBoolean()).withStrikethrough(p.get("strikethrough").getAsBoolean());if(p.has("color"))style=style.withColor(p.get("color").getAsInt());ChatHistoryFormatting.parse(p.get("text").getAsString(),style).getSiblings().forEach(output::append);}return output;}catch(Exception ex){return ChatHistoryFormatting.parse(message.text(),Style.EMPTY);}
    }
    private static void drain(){
        if(writer==null||PENDING.isEmpty())return;
        var batch=new ArrayList<ChatHistoryStore.Message>();for(int i=0;i<256;i++){var value=PENDING.poll();if(value==null)break;batch.add(value);}
        try{writer.begin();for(var value:batch)writer.add(value,null);writer.commit();}
        catch(Exception ex){try{writer.rollback();}catch(Exception ignored){}for(var value:batch)PENDING.add(value);failed(ex);}
    }
    public static boolean paused(){return paused;}
    public static void paused(boolean value){paused=value;long at=System.currentTimeMillis();WRITES.execute(()->{try{if(writer!=null){writer.paused(value);writer.pauseAt(SESSION,at,value);}}catch(Exception ex){failed(ex);}});}
    public static boolean ready(){return ready;}
    public static String status(){return failure.isEmpty()?status:failure;}
    private static ChatHistoryStore reader() throws Exception {if(reader==null)reader=new ChatHistoryStore(database);return reader;}
    public static CompletableFuture<List<ChatHistoryStore.Message>> query(ChatHistoryStore.Filter filter,int page){long token=queryGeneration.incrementAndGet();var current=reader;if(current!=null)current.cancelQuery();return read(store->{if(token!=queryGeneration.get())throw new CancellationException();return store.query(filter,page,100);});}
    public static void cancelSearch(){queryGeneration.incrementAndGet();var current=reader;if(current!=null)current.cancelQuery();}
    public static CompletableFuture<List<ChatHistoryStore.Message>> context(ChatHistoryStore.Message anchor,int radius){cancelSearch();long token=queryGeneration.get();return read(store->{if(token!=queryGeneration.get())throw new CancellationException();return store.context(anchor,radius);});}
    private interface Query<T>{T run(ChatHistoryStore store)throws Exception;}
    private static <T> CompletableFuture<T> read(Query<T> query){return CompletableFuture.supplyAsync(()->{try{return query.run(reader());}catch(Exception ex){throw new CompletionException(ex);}},READS);}
    public static CompletableFuture<Void> favorite(Collection<Long> ids,boolean value){return CompletableFuture.runAsync(()->{try{writer.favorite(ids,value);}catch(Exception ex){throw new CompletionException(ex);}},WRITES);}
    /** Lifecycle/tests only; normal UI reads remain asynchronous. */
    public static CompletableFuture<Void> flush(){return CompletableFuture.runAsync(()->{while(writer!=null&&!PENDING.isEmpty()){int before=PENDING.size();drain();if(PENDING.size()>=before)break;}if(!PENDING.isEmpty())throw new CompletionException(new IllegalStateException("Chat history still has unsaved records"));},WRITES);}
    public static String copied(List<ChatHistoryStore.Message> messages){var text=new StringBuilder();for(var m:messages){if(!text.isEmpty())text.append('\n');text.append(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").format(Instant.ofEpochMilli(m.time()).atOffset(ZoneOffset.ofTotalSeconds(m.offset())))).append(" | ").append(m.server().isBlank()?"Unknown":m.server()).append(" | ").append(m.text());}return text.toString();}
    public static CompletableFuture<Path> export(ChatHistoryStore.Filter filter,List<ChatHistoryStore.Message> selected){return CompletableFuture.supplyAsync(()->{try(var store=new ChatHistoryStore(database)){
        Path directory=root.resolve("lus/chat-exports");Files.createDirectories(directory);Path file=directory.resolve("chat-"+DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS").format(LocalDateTime.now())+".txt");
        store.begin(); // Keep paged exports on one read snapshot while new chat continues to arrive.
        try(var out=Files.newBufferedWriter(file)){if(!selected.isEmpty())out.write(copied(selected));else for(int page=0;!stopping;page++){var batch=store.query(filter,page,100);if(batch.isEmpty())break;out.write(copied(batch));out.newLine();}}store.commit();return file;
    }catch(Exception ex){throw new CompletionException(ex);}},IMPORTS);}
    private static void failed(Exception ex){failure=ex.getClass().getSimpleName()+": "+Objects.toString(ex.getMessage(),"");LOG.error("Chat history operation failed",ex);}
    public static void shutdown(){
        stopping=true;IMPORTS.shutdownNow();cancelSearch();
        try{WRITES.submit(()->{while(writer!=null&&!PENDING.isEmpty()){int before=PENDING.size();drain();if(PENDING.size()>=before)break;}try{if(writer!=null)writer.close();}catch(Exception ex){failed(ex);}}).get(8,TimeUnit.SECONDS);
            if(PENDING.isEmpty())LOG.info("{}{}",ChatLogImporter.END,SESSION);
        }catch(Exception ex){failed(ex);}WRITES.shutdownNow();
        READS.execute(()->{try{if(reader!=null)reader.close();}catch(Exception ex){failed(ex);}});READS.shutdown();
    }
}
