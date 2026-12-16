package dev.sanctuaryorbs;

import java.util.function.BooleanSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** The only network output path; local coordinates go straight to ChatComponent. */
public final class DiscoveryChat {
    static final DiscoveryMessages messages=new DiscoveryMessages();
    private static Object world;private static long generation=-1;
    public static void begin(Minecraft mc){
        if(world!=mc.level||generation!=AdventureLocation.generation()){
            messages.clear();world=mc.level;generation=AdventureLocation.generation();
        }
    }
    public static void found(DiscoveryMessages.Key key,java.util.function.Supplier<DiscoveryConfig> settings,String name,int x,int y,int z,BooleanSupplier valid){
        var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null)return;
        messages.observe(key,settings,DiscoveryMessages.text(name,x,y,z),valid,
            text->mc.gui.hud.getChat().addClientSystemMessage(Component.literal("[LUS] "+text)));
    }
    public static void foundGroup(DiscoveryMessages.Key key,java.util.function.Supplier<DiscoveryConfig> settings,String name,int x,int y,int z,double distance,BooleanSupplier valid){
        var mc=Minecraft.getInstance();if(mc.level==null||mc.player==null)return;
        messages.observeGroup(key,settings,name,x,y,z,distance,valid,
            text->mc.gui.hud.getChat().addClientSystemMessage(Component.literal("[LUS] "+text)),
            (label,count)->label+" · "+UiText.of("discovery.found_count",count).getString(),System.nanoTime());
    }
    public static void tick(Minecraft mc){
        if(mc.level!=world||generation!=AdventureLocation.generation()){begin(mc);return;}
        if(mc.player!=null&&mc.getConnection()!=null)messages.tick(System.nanoTime(),text->mc.getConnection().sendCommand(text));
    }
    public static void reset(){messages.clear();world=null;generation=-1;}
}
