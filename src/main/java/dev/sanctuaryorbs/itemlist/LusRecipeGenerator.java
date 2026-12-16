package dev.sanctuaryorbs.itemlist;

import java.util.*;
import me.shedaniel.rei.api.client.registry.display.DynamicDisplayGenerator;
import me.shedaniel.rei.api.common.entry.EntryStack;
import net.minecraft.world.item.ItemStack;

/** Adapted from SkyblockRecipeDisplayGenerator, LGPL-3.0-or-later; uses immutable LUS indexes. */
public final class LusRecipeGenerator implements DynamicDisplayGenerator<LusRecipeDisplay> {
    @Override public Optional<List<LusRecipeDisplay>> getRecipeFor(EntryStack<?> entry){return lookup(entry,false);}
    @Override public Optional<List<LusRecipeDisplay>> getUsageFor(EntryStack<?> entry){return lookup(entry,true);}
    private Optional<List<LusRecipeDisplay>> lookup(EntryStack<?> entry,boolean usages){var data=ItemListFeature.data();if(ItemListFeature.provider()!=ItemListFeature.Provider.LUS||!ItemListFeature.config.enabled||data==null||!(entry.getValue() instanceof ItemStack item))return Optional.empty();return Optional.of((usages?data.usagesByInput:data.recipesByOutput).getOrDefault(ItemIdentity.neuId(item),List.of()).stream().map(LusRecipe::of).map(LusRecipeDisplay::new).toList());}
}
