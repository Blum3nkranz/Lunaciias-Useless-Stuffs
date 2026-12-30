// Adapted from SkyPocket (FriedLoop/Skypocket-for-hypixel-skyblock),
// commit e58cae9993181a285aebe2c91b1e122d0eab499f, Copyright (C) 2026 bitveil,
// licensed under GNU LGPL v3 or later (licenses/SkyPocket-LGPL-3.0.txt).
package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.slayer.WolfEntityStateDuck;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(EntityRenderState.class)
public abstract class EntityRenderStateMixin implements WolfEntityStateDuck {
    @Unique private Entity lus$source;

    @Override
    public Entity lus$sourceEntity() {
        return lus$source;
    }

    @Override
    public void lus$setSourceEntity(Entity entity) {
        this.lus$source = entity;
    }
}
