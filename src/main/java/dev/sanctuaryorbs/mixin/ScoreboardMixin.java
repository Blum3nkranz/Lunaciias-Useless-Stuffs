package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.hud.ScoreboardDisplay;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.scores.Objective;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Hud.class)
public abstract class ScoreboardMixin {
    @Inject(method = "displayScoreboardSidebar", at = @At("HEAD"), cancellable = true)
    private void lus$sidebar(GuiGraphicsExtractor graphics, Objective objective, CallbackInfo ci) {
        if (ScoreboardDisplay.render(graphics, objective)) ci.cancel();
    }
}
