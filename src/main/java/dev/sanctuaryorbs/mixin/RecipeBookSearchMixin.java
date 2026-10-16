package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.InventorySearch;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractRecipeBookScreen;
import net.minecraft.client.input.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.*;

/** Recipe-book screens bypass AbstractContainerScreen.extractRenderState and consume input first. */
@Mixin(AbstractRecipeBookScreen.class)
public abstract class RecipeBookSearchMixin {
    @Inject(method="extractRenderState",at=@At("TAIL"))
    private void lus$search(GuiGraphicsExtractor g,int x,int y,float delta,CallbackInfo ci){InventorySearch.render(g,x,y,delta);}
    @Inject(method="keyPressed",at=@At("HEAD"),cancellable=true)
    private void lus$key(KeyEvent e,CallbackInfoReturnable<Boolean> cir){if(InventorySearch.key(e))cir.setReturnValue(true);}
    @Inject(method="charTyped",at=@At("HEAD"),cancellable=true)
    private void lus$char(CharacterEvent e,CallbackInfoReturnable<Boolean> cir){if(InventorySearch.character(e))cir.setReturnValue(true);}
    @Inject(method="mouseClicked",at=@At("HEAD"),cancellable=true)
    private void lus$click(MouseButtonEvent e,boolean twice,CallbackInfoReturnable<Boolean> cir){if(InventorySearch.click(e,twice))cir.setReturnValue(true);}
}
