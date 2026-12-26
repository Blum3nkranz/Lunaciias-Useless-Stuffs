// Adapted from SkyPocket (FriedLoop/Skypocket-for-hypixel-skyblock),
// commit e58cae9993181a285aebe2c91b1e122d0eab499f, Copyright (C) 2026 bitveil,
// licensed under GNU LGPL v3 or later (licenses/SkyPocket-LGPL-3.0.txt).
package dev.sanctuaryorbs.slayer;

import net.minecraft.world.entity.Entity;

/** Carries the source entity on its EntityRenderState outside the mixin package. */
public interface WolfEntityStateDuck {
    Entity lus$sourceEntity();

    void lus$setSourceEntity(Entity entity);
}
