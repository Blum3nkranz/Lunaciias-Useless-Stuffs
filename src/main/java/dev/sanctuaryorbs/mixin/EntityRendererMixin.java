// Adapted from SkyPocket (FriedLoop/Skypocket-for-hypixel-skyblock),
// commit e58cae9993181a285aebe2c91b1e122d0eab499f, Copyright (C) 2026 bitveil,
// licensed under GNU LGPL v3 or later (licenses/SkyPocket-LGPL-3.0.txt).
package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.damage.DamageNumberTracker;
import dev.sanctuaryorbs.slayer.WolfSlayerHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderer.class)
public abstract class EntityRendererMixin {
    @Inject(method = "getNameTag", at = @At("HEAD"), cancellable = true, require = 0)
    private void lus$hideWolfSummonNameTag(Entity entity, CallbackInfoReturnable<Component> cir) {
        if (Minecraft.getInstance().level == null) return;
        if (WolfSlayerHelper.shouldHideLabel(entity)) {
            cir.setReturnValue(Component.empty());
            return;
        }
        Component dmg = DamageNumberTracker.resolveNameTag(entity);
        if (dmg != null) {
            cir.setReturnValue(dmg);
        }
    }

    @Inject(
            method =
                    "extractNameTags(Lnet/minecraft/world/entity/Entity;"
                            + "Lnet/minecraft/client/renderer/entity/state/EntityRenderState;FDD)V",
            at = @At("RETURN"),
            require = 0)
    private void lus$dropBlankWolfSummonNameTag(
            Entity entity,
            EntityRenderState state,
            float partialTick,
            double distanceToCameraSq,
            double range,
            CallbackInfo ci) {
        Component nameTag = state.nameTag;
        if (nameTag != null
                && nameTag.getString().isEmpty()
                && (WolfSlayerHelper.shouldHideLabel(entity)
                        || DamageNumberTracker.shouldSuppressNameTag(entity))) {
            state.nameTag = null;
        }
    }
}
