package dev.sanctuaryorbs.itemlist;

import com.google.gson.JsonParser;
import java.util.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/** Adapted from Skyblocker ItemUtils.getNeuId, 64fd061b9eee19cdd2392d3baf96ef780acc6435, LGPL-3.0-or-later. */
public final class ItemIdentity {
    private record Cached(CustomData custom,Component name,Object repository,String id){}
    private static final Map<ItemStack,Cached> cache=new WeakHashMap<>();
    private ItemIdentity(){}
    public static String skyblockId(ItemStack item){return tag(item).getStringOr("id","");}
    private static CompoundTag tag(ItemStack item){return item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();}
    public static synchronized String neuId(ItemStack item){
        if(item.isEmpty())return "";
        var custom=item.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY);var name=item.get(DataComponents.CUSTOM_NAME);var repository=ItemListFeature.data();var known=cache.get(item);
        if(known!=null&&known.custom==custom&&known.name==name&&known.repository==repository)return known.id;
        String id=resolve(item,custom.copyTag());cache.put(item,new Cached(custom,name,repository,id));return id;
    }
    private static String resolve(ItemStack item,CompoundTag data){
        String explicit=data.getStringOr("lus_neu_id","");if(!explicit.isEmpty())return explicit;
        String id=data.getStringOr("id","");
        return switch(id){
            case "ENCHANTED_BOOK" -> numbered(data.getCompoundOrEmpty("enchantments"),"");
            case "RUNE","UNIQUE_RUNE" -> numbered(data.getCompoundOrEmpty("runes"),"_RUNE");
            case "PET" -> {try{var pet=JsonParser.parseString(data.getStringOr("petInfo","")).getAsJsonObject();int tier=List.of("COMMON","UNCOMMON","RARE","EPIC","LEGENDARY","MYTHIC").indexOf(NeuData.text(pet,"tier",""));yield tier<0?"":NeuData.text(pet,"type","")+";"+tier;}catch(RuntimeException e){yield "";}}
            case "POTION" -> "POTION_"+data.getStringOr("potion","").toUpperCase(Locale.ROOT)+";"+data.getIntOr("potion_level",0);
            case "ATTRIBUTE_SHARD" -> {var repository=ItemListFeature.data();yield repository==null?id:repository.shardIdsByName.getOrDefault(NeuData.shardName(item.getHoverName().getString()),id);}
            case "PARTY_HAT_CRAB","BALLOON_HAT_2024","BALLOON_HAT_2025","CAKE_HAT_2026" -> id+"_"+data.getStringOr("party_hat_color","").toUpperCase(Locale.ROOT);
            case "PARTY_HAT_CRAB_ANIMATED" -> "PARTY_HAT_CRAB_"+data.getStringOr("party_hat_color","").toUpperCase(Locale.ROOT)+"_ANIMATED";
            case "PARTY_HAT_SLOTH" -> id+"_"+data.getStringOr("party_hat_emoji","").toUpperCase(Locale.ROOT);
            case "FACTION_RABBIT" -> id+"_"+data.getStringOr("faction_rabbit_id","").toUpperCase(Locale.ROOT);
            default -> id.replace(':','-');
        };
    }
    private static String numbered(CompoundTag tag,String suffix){String key=tag.keySet().stream().sorted().findFirst().orElse("");return key.isEmpty()?"":key.toUpperCase(Locale.ROOT)+suffix+";"+tag.getIntOr(key,0);}
}
