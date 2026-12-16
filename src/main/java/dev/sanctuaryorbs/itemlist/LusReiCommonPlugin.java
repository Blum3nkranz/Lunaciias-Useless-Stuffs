package dev.sanctuaryorbs.itemlist;

import me.shedaniel.rei.api.common.plugins.*;
import me.shedaniel.rei.api.common.registry.ReloadStage;
import me.shedaniel.rei.api.common.entry.comparison.*;

/** Skyblocker REI comparator adaptation, LGPL-3.0-or-later; hashes exact NEU identities. */
public final class LusReiCommonPlugin implements REICommonPlugin {
    @Override public void preStage(PluginManager<REICommonPlugin> manager,ReloadStage stage){if(stage==ReloadStage.START)ItemListFeature.freezeProvider();}
    @Override public void registerItemComparators(ItemComparatorRegistry registry){if(ItemListFeature.provider()!=ItemListFeature.Provider.LUS)return;
        registry.registerGlobal((context,item)->{String id=ItemListFeature.provider()==ItemListFeature.Provider.LUS?ItemIdentity.neuId(item):"";return id.isEmpty()?EntryComparator.noop().hash(context,item):hash(id);});
    }
    static long hash(String id){long h=0xcbf29ce484222325L;for(int i=0;i<id.length();i++){h^=id.charAt(i);h*=0x100000001b3L;}return h;}
}
