// Adapted from SkyPocket (FriedLoop/Skypocket-for-hypixel-skyblock),
// commit e58cae9993181a285aebe2c91b1e122d0eab499f, Copyright (C) 2026 bitveil,
// licensed under GNU LGPL v3 or later (licenses/SkyPocket-LGPL-3.0.txt).
package dev.sanctuaryorbs.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.sanctuaryorbs.WolfEntityStateDuck;
import dev.sanctuaryorbs.WolfSlayerHelper;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(EntityRenderDispatcher.class)
public abstract class WolfSummonRenderMixin {
    @Inject(method = "extractEntity", at = @At("RETURN"), require = 0)
    private <E extends Entity> void lus$rememberEntity(E entity, float partialTick,
                                                       CallbackInfoReturnable<EntityRenderState> cir) {
        EntityRenderState state = cir.getReturnValue();
        if (state instanceof WolfEntityStateDuck duck) {
            duck.lus$setSourceEntity(entity);
        }
        if (state != null && WolfSlayerHelper.shouldRevealBoss(entity)) {
            state.isInvisible = false;
            if (state instanceof LivingEntityRenderState living) {
                living.isInvisibleToPlayer = false;
            }
        }
    }

    @Inject(method = "submit", at = @At("HEAD"), cancellable = true, require = 0)
    private <S extends EntityRenderState> void lus$hideWolfSummon(S state, CameraRenderState camera,
                                                                  double x, double y, double z,
                                                                  PoseStack poseStack,
                                                                  SubmitNodeCollector collector,
                                                                  CallbackInfo ci) {
        if (!(state instanceof WolfEntityStateDuck duck)) return;
        Entity entity = duck.lus$sourceEntity();
        if (entity != null && WolfSlayerHelper.shouldHide(entity)) {
            ci.cancel();
        }
    }
}
