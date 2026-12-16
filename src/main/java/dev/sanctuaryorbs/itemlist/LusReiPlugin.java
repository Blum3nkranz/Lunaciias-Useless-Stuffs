package dev.sanctuaryorbs.itemlist;

import java.util.*;
import dev.architectury.event.CompoundEventResult;
import me.shedaniel.math.*;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.category.CategoryRegistry;
import me.shedaniel.rei.api.client.registry.display.DisplayRegistry;
import me.shedaniel.rei.api.client.registry.entry.*;
import me.shedaniel.rei.api.client.registry.screen.*;
import me.shedaniel.rei.api.client.registry.transfer.*;
import me.shedaniel.rei.api.common.category.CategoryIdentifier;
import me.shedaniel.rei.api.common.entry.EntryStack;
import me.shedaniel.rei.api.common.plugins.PluginManager;
import me.shedaniel.rei.api.common.registry.ReloadStage;
import me.shedaniel.rei.api.common.util.EntryStacks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;

/** Skyblocker REI plugin port, LGPL-3.0-or-later, commit 64fd061b9eee19cdd2392d3baf96ef780acc6435.
 * LUS changes: explicit provider ownership, independent data, LUS screens, no price/network services. */
public final class LusReiPlugin implements REIClientPlugin {
    @Override public double getPriority(){return 50;}
    @Override public void preStage(PluginManager<REIClientPlugin> manager,ReloadStage stage){if(stage==ReloadStage.START)ItemListFeature.freezeProvider();}
    private boolean own(){return ItemListFeature.provider()==ItemListFeature.Provider.LUS&&ItemListFeature.config.enabled;}
    @Override public void registerCategories(CategoryRegistry registry){if(!own())return;
        registry.add(new LusRecipeCategory(LusRecipe.CRAFTING,ItemListFeature.label("SkyBlock 合成","SkyBlock Crafting"),new ItemStack(Items.CRAFTING_TABLE),73));
        registry.add(new LusRecipeCategory(LusRecipe.FORGE,Component.literal("The Forge"),new ItemStack(Items.ANVIL),84));
        registry.add(new LusRecipeCategory(LusRecipe.NPC_SHOP,Component.literal("NPC Shop"),new ItemStack(Items.GOLD_NUGGET),73));
        registry.add(new LusRecipeCategory(LusRecipe.KAT,Component.literal("Kat Upgrade"),new ItemStack(Items.BONE),64));
        registry.addWorkstations(CategoryIdentifier.of(LusRecipe.CRAFTING),EntryStacks.of(Items.CRAFTING_TABLE));registry.addWorkstations(CategoryIdentifier.of(LusRecipe.FORGE),EntryStacks.of(Items.ANVIL));
    }
    @Override public void registerDisplays(DisplayRegistry registry){
        if(!own())return;
        ReiBridge.removeInactiveUpstreamGenerators(registry);
        // REI retains global generators between reloads; the generator checks current ownership.
        if(registry.getGlobalDisplayGenerators().stream().noneMatch(LusRecipeGenerator.class::isInstance))registry.registerGlobalDisplayGenerator(new LusRecipeGenerator());
    }
    @Override public void registerEntries(EntryRegistry registry){if(!own())return;
        var items=ItemListFeature.stacks();
        // Startup reloads can precede data conversion. Keep the current vanilla list until ready.
        if(items.isEmpty())return;
        // Reference Skyblocker replaces the entire list. Preserve other mods and only replace vanilla entries in SkyBlock.
        if(ItemListFeature.onSkyblock())registry.removeEntryIf(e->e.getValue() instanceof ItemStack item&&ItemIdentity.neuId(item).isEmpty());
        registry.addEntries(items.values().stream().map(EntryStacks::of).toList());
        ItemListFeature.LOG.info("REI registered {} LUS items (SkyBlock={}, collapsed={})",ItemListFeature.stacks().size(),ItemListFeature.onSkyblock(),ItemListFeature.config.collapseVariants);
    }
    @Override public void registerCollapsibleEntries(CollapsibleEntryRegistry registry){if(!own()||!ItemListFeature.config.collapseVariants||ItemListFeature.data()==null)return;
        for(var group:ItemListFeature.data().parents.entrySet()){
            var parent=ItemListFeature.stacks().get(group.getKey());if(parent==null||!group.getValue().isJsonArray())continue;
            List<EntryStack<ItemStack>> children=new ArrayList<>();children.add(EntryStacks.of(parent));for(var id:group.getValue().getAsJsonArray()){var child=ItemListFeature.stacks().get(id.getAsString());if(child!=null)children.add(EntryStacks.of(child));}
            if(children.size()>1)registry.group(LusRecipe.id("rei_group/"+group.getKey().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9/._-]","_")),parent.getHoverName(),children);
        }
    }
    @Override public void registerScreens(ScreenRegistry registry){
        registry.registerFocusedStack(new FocusedStackProvider(){@Override public double getPriority(){return 100;}
            @Override public CompoundEventResult<EntryStack<?>> provide(Screen screen,Point point){
                // Typing R/U in chat or a focused text field must remain normal text input.
                if(screen instanceof net.minecraft.client.gui.screens.ChatScreen||screen.getFocused() instanceof net.minecraft.client.gui.components.EditBox)return CompoundEventResult.pass();
                var item=ItemListFeature.hovered(screen,point.x,point.y);return item.isEmpty()?CompoundEventResult.pass():CompoundEventResult.interruptTrue(EntryStacks.of(item));}});
    }
    @Override public void registerExclusionZones(ExclusionZones zones){
        zones.register(Screen.class,s->ItemListFeature.exclusions(s).stream().map(a->new Rectangle(a.x(),a.y(),a.width(),a.height())).toList());
    }
    @Override public void registerTransferHandlers(TransferHandlerRegistry registry){if(own())registry.register(new TransferHandler(){
        @Override public ApplicabilityResult checkApplicable(Context context){return context.getDisplay() instanceof LusRecipeDisplay d&&d.getRecipe().getCategoryIdentifier().equals(LusRecipe.CRAFTING)?ApplicabilityResult.createApplicable():ApplicabilityResult.createNotApplicable();}
        @Override public Result handle(Context context){if(!(context.getDisplay() instanceof LusRecipeDisplay d))return Result.createNotApplicable();
            if(!ItemListFeature.onSkyblock()||Minecraft.getInstance().getConnection()==null)return Result.createFailed(ItemListFeature.label("请在 SkyBlock 中使用","Available in SkyBlock"));
            if(context.isActuallyCrafting()){String id=ItemIdentity.skyblockId(d.getRecipe().getOutputs().getFirst());if(id.matches("[A-Z0-9_:;-]+"))Minecraft.getInstance().getConnection().sendCommand("viewrecipe "+id);else return Result.createFailed(Component.literal("Unknown item ID"));}
            return Result.createSuccessful();}
    });}
}
