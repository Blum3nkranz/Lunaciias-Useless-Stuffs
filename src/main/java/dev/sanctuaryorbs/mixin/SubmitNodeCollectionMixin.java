// Adapted as a behavioral/design reference from Nametag Tweaks (MicrocontrollersDev),
// https://codeberg.org/MicrocontrollersDev/NametagTweaks, LGPL-3.0-only.
package dev.sanctuaryorbs.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.ui.NametagTweaksConfig;
import net.minecraft.client.renderer.SubmitNodeCollection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(SubmitNodeCollection.class)
public abstract class SubmitNodeCollectionMixin {
    private static NametagTweaksConfig lus$nametagConfig() {
        if (OrbHudClient.config == null) return null;
        var cfg = OrbHudClient.config.nametagTweaks;
        return cfg != null && cfg.enabled ? cfg : null;
    }

    @ModifyVariable(method = "submitNameTag", at = @At("HEAD"), argsOnly = true, ordinal = 0)
    private int lus$applyNametagOffset(int yOffset) {
        var cfg = lus$nametagConfig();
        return cfg != null ? cfg.applyYOffset(yOffset) : yOffset;
    }

    @WrapOperation(
            method = "submitNameTag",
            at =
                    @At(
                            value = "INVOKE",
                            target = "Lcom/mojang/blaze3d/vertex/PoseStack;scale(FFF)V"))
    private void lus$applyNametagScale(
            PoseStack poseStack, float x, float y, float z, Operation<Void> original) {
        var cfg = lus$nametagConfig();
        if (cfg != null) {
            float s = cfg.resolvedScale();
            original.call(poseStack, x * s, y * s, z * s);
            return;
        }
        original.call(poseStack, x, y, z);
    }

    @WrapOperation(
            method = "submitNameTag",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/ARGB;color(FI)I", ordinal = 0))
    private int lus$applyNametagBackground(float alpha, int color, Operation<Integer> original) {
        var cfg = lus$nametagConfig();
        if (cfg != null) {
            return cfg.resolvedBackgroundArgb();
        }
        return original.call(alpha, color);
    }

    @ModifyArg(
            method = "nameTag",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/client/renderer/feature/TextFeatureRenderer$Content$Text;<init>(FFLnet/minecraft/util/FormattedCharSequence;ZIII)V"),
            index = 3)
    private static boolean lus$applyNametagShadow(boolean dropShadow) {
        var cfg = lus$nametagConfig();
        return cfg != null && cfg.textShadow ? true : dropShadow;
    }
}
