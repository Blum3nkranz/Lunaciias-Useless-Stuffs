package dev.sanctuaryorbs.itemlist;

import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.navigation.ScreenPosition;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;

/** Port of Skyblocker Crafting/Forge/NpcShop/KatUpgrade recipes (64fd061..., LGPL-3.0-or-later).
 * Original slot coordinates and ingredient/coin/time behavior, with independent NEU JSON model. */
public final class LusRecipe {
    public record RecipeSlot(int x,int y,ItemStack stack,boolean showBackground){public RecipeSlot(int x,int y,ItemStack stack){this(x,y,stack,true);}}
    public static final Identifier CRAFTING=id("skyblock_crafting"),FORGE=id("skyblock_forge"),NPC_SHOP=id("skyblock_npc_shop"),KAT=id("skyblock_kat_upgrade");
    private final NeuData.Recipe recipe;
    private final List<ItemStack> inputs;
    private final ItemStack output,representative;
    private static Map<NeuData.Recipe,LusRecipe> cache=new IdentityHashMap<>();
    private static Object cacheSource;
    public static synchronized LusRecipe of(NeuData.Recipe recipe){if(cacheSource!=ItemListFeature.stacks()){cacheSource=ItemListFeature.stacks();cache=new IdentityHashMap<>();}return cache.computeIfAbsent(recipe,LusRecipe::new);}
    private LusRecipe(NeuData.Recipe data){recipe=data;inputs=data.inputs().stream().map(LusRecipe::stack).toList();output=stack(data.output());representative=ItemListFeature.stacks().getOrDefault(data.representative(),ItemStack.EMPTY);}
    public static Identifier id(String path){return Identifier.fromNamespaceAndPath("sanctuary_orbs",path);}
    public static ItemStack stack(NeuData.Ingredient ingredient){
        if(ingredient.id().isEmpty())return ItemStack.EMPTY;
        if(ingredient.id().equals("SKYBLOCK_COIN")){var coins=new ItemStack(Items.GOLD_NUGGET);coins.set(DataComponents.CUSTOM_NAME,Component.literal("SkyBlock Coins").withColor(0xffaa00));var number=new java.text.DecimalFormat("#,##0.##",java.text.DecimalFormatSymbols.getInstance(Locale.ROOT));coins.set(DataComponents.LORE,new ItemLore(List.of(Component.literal(number.format(ingredient.amount())+" coins"))));return coins;}
        var original=ItemListFeature.stacks().get(ingredient.id());return original==null?NeuItemBuilder.error(ingredient.id()):original.copyWithCount((int)Math.clamp(ingredient.amount(),1,Integer.MAX_VALUE));
    }
    public List<ItemStack> getInputs(){return inputs;}
    public List<ItemStack> getOutputs(){return List.of(output);}
    public Component getExtraText(){return recipe.kind()==NeuData.Kind.CRAFTING?NeuItemBuilder.legacy(recipe.text()):Component.empty();}
    public Identifier getCategoryIdentifier(){return switch(recipe.kind()){case CRAFTING->CRAFTING;case FORGE->FORGE;case NPC_SHOP->NPC_SHOP;case KAT->KAT;};}
    public String outputId(){return recipe.output().id();}
    public List<RecipeSlot> getInputSlots(int width,int height){
        if(recipe.kind()==NeuData.Kind.CRAFTING){var slots=new ArrayList<RecipeSlot>();int startX=width/2-58,startY=height/2-(recipe.text().isEmpty()?27:32);for(int i=0;i<inputs.size();i++)slots.add(new RecipeSlot(startX+1+i%3*18,startY+1+i/3*18,inputs.get(i)));return slots;}
        if(recipe.kind()==NeuData.Kind.FORGE){var slots=new ArrayList<RecipeSlot>();int size=inputs.size();if(size==0)return slots;int rows=(int)Math.sqrt(size),columns=rows;float p=(size-rows*rows)/(float)((rows+1)*(rows+1)-rows*rows);if(p>.005f){columns++;if(p>.6f)rows++;}
            int startX=(int)(width/4f-columns/2f*18),startY=(int)(height/2f-rows/2f*18);for(int i=0;i<size;i++)slots.add(new RecipeSlot(startX+i%columns*18,startY+i/columns*18,inputs.get(i)));return slots;}
        return CenteredRecipe.arrangeInputs(width,height,recipe.kind()==NeuData.Kind.NPC_SHOP?representative:null,inputs);
    }
    public List<RecipeSlot> getOutputSlots(int width,int height){return switch(recipe.kind()){
        case CRAFTING->List.of(new RecipeSlot(width/2-58+95,height/2-(recipe.text().isEmpty()?26:31)+19,output));
        case FORGE->List.of(new RecipeSlot(Math.max(3*width/4,width/2+30),height/2-9,output));
        case NPC_SHOP,KAT->CenteredRecipe.arrangeOutputs(width,height,recipe.kind()==NeuData.Kind.KAT,inputs.size(),output);
    };}
    public ScreenPosition getArrowLocation(int width,int height){return switch(recipe.kind()){
        case CRAFTING->new ScreenPosition(width/2+2,height/2-(recipe.text().isEmpty()?26:31)+18);
        case FORGE->new ScreenPosition(width/2,height/2-9);
        case NPC_SHOP,KAT->CenteredRecipe.getArrowLocation(width,height,recipe.kind()==NeuData.Kind.KAT,inputs.size());
    };}
    public void extractRenderState(GuiGraphicsExtractor graphics,int width,int height,double mouseX,double mouseY){if(recipe.seconds()>0){var p=getArrowLocation(width,height);graphics.centeredText(Minecraft.getInstance().font,duration(recipe.seconds()),p.x()+12,p.y()-10,0xffffffff);}}
    static String duration(int seconds){int d=seconds/86400,h=seconds/3600%24,m=seconds/60%60,s=seconds%60;return (d>0?d+"d ":"")+(h>0?h+"h ":"")+(m>0?m+"m ":"")+(s>0?s+"s":"");}
}
