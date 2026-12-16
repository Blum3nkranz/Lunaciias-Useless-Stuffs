package dev.sanctuaryorbs.itemlist;

import com.google.gson.*;
import java.nio.file.*;
import net.fabricmc.loader.api.FabricLoader;

/** Shared Cheat/Legit visual feature settings; independent of the player's Pet/Equipment cache. */
public final class ItemListConfig {
    public boolean enabled=false;
    public boolean collapseVariants=true;
    private static final Gson JSON=new GsonBuilder().setPrettyPrinting().create();
    private static Path path(){return FabricLoader.getInstance().getConfigDir().resolve("lus-item-list.json");}
    static ItemListConfig load(){try{if(Files.isRegularFile(path())){var c=JSON.fromJson(Files.readString(path()),ItemListConfig.class);if(c!=null)return c;}}catch(Exception e){ItemListFeature.LOG.warn("Item List config could not be read",e);}return new ItemListConfig();}
    public void save(){try{Files.writeString(path(),JSON.toJson(this));}catch(Exception e){ItemListFeature.LOG.warn("Item List config could not be saved",e);}}
}
