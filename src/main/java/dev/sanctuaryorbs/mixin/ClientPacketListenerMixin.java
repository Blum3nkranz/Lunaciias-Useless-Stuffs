package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.adventure.HoppityEggs;
// #if CHEAT
import dev.sanctuaryorbs.dungeon.AutoCloseChest;
import dev.sanctuaryorbs.fishing.AutoFishing;
import dev.sanctuaryorbs.mining.GlaciteVeinFeature;
import dev.sanctuaryorbs.mining.HollowsScanner;
// #endif
import dev.sanctuaryorbs.damage.DamageNumberTracker;
import dev.sanctuaryorbs.hud.InventoryHudRenderer;
import dev.sanctuaryorbs.slayer.BlazeDaggerHelper;
import dev.sanctuaryorbs.slayer.WolfSlayerHelper;
import dev.sanctuaryorbs.storage.ContainerFeatures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSectionBlocksUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundSetEquipmentPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Default-priority packet hooks on {@link ClientPacketListener}: actionbar observation, container
 * updates, Wolf Slayer / Hoppity tracking, and (cheat edition) auto-close chest, auto-fishing, and
 * Crystal Hollows / Glacite vein tracking.
 */
@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    // --- Actionbar observation ---

    @Inject(method = "setActionBarText", at = @At("HEAD"))
    private void lus$observeActionBarText(
            ClientboundSetActionBarTextPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        OrbHudClient.observeActionBar(packet.text());
    }

    @Inject(method = "handleSystemChat", at = @At("HEAD"))
    private void lus$observeSystemOverlay(ClientboundSystemChatPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        if (packet.overlay()) {
            OrbHudClient.observeActionBar(packet.content());
        }
    }

    @Inject(method = "setSubtitleText", at = @At("HEAD"))
    private void lus$observeSubtitle(
            ClientboundSetSubtitleTextPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        BlazeDaggerHelper.onSubtitle(packet.text());
    }

    // --- Container & equipment updates ---

    @Inject(method = "handleContainerSetSlot", at = @At("RETURN"))
    private void lus$slot(ClientboundContainerSetSlotPacket p, CallbackInfo ci) {
        if (p.getContainerId() == 0) {
            InventoryHudRenderer.snapshotPlayerArmor();
            BlazeDaggerHelper.onInventoryUpdated();
        }
        ContainerFeatures.updated(p.getContainerId(), false);
    }

    @Inject(method = "handleContainerContent", at = @At("RETURN"))
    private void lus$content(ClientboundContainerSetContentPacket p, CallbackInfo ci) {
        if (p.containerId() == 0) {
            InventoryHudRenderer.snapshotPlayerArmor();
            BlazeDaggerHelper.onInventoryUpdated();
        }
        ContainerFeatures.updated(p.containerId());
    }

    @Inject(method = "handleSetEquipment", at = @At("HEAD"))
    private void lus$beforeEquipment(ClientboundSetEquipmentPacket packet, CallbackInfo ci) {
        var mc = Minecraft.getInstance();
        if (!mc.isSameThread() || mc.player == null) return;
        if (packet.getEntity() == mc.player.getId()) {
            InventoryHudRenderer.snapshotPlayerArmor();
        }
    }

    // --- Wolf Slayer teleport tracking & Hoppity Eggs crit particles ---

    @Inject(method = "handleParticleEvent", at = @At("TAIL"), require = 0)
    private void lus$captureWolfParticle(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
        if (HoppityEggs.isActive() && packet.particle().getType() == ParticleTypes.CRIT) {
            HoppityEggs.onCritParticle(packet.x(), packet.y(), packet.z(), packet.count());
        }
    }

    @Inject(method = "handleTeleportEntity", at = @At("HEAD"), require = 0)
    private void lus$captureWolfTeleport(ClientboundTeleportEntityPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        Vec3 pos = packet.change().position();
        if (WolfSlayerHelper.isActive()) {
            WolfSlayerHelper.onEntityPositionPacket(packet.id(), pos.x, pos.y, pos.z);
        }
    }

    @Inject(method = "handleEntityPositionSync", at = @At("HEAD"), require = 0)
    private void lus$captureWolfPosSync(
            ClientboundEntityPositionSyncPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        Vec3 pos = packet.position().endPosition();
        if (WolfSlayerHelper.isActive()) {
            WolfSlayerHelper.onEntityPositionPacket(packet.id(), pos.x, pos.y, pos.z);
        }
    }

    @Inject(method = "handleMoveEntity", at = @At("TAIL"), require = 0)
    private void lus$trackWolfMove(ClientboundMoveEntityPacket packet, CallbackInfo ci) {
        if (!packet.hasPosition() || !WolfSlayerHelper.isActive()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        Entity entity = packet.getEntity(mc.level);
        if (entity instanceof Wolf wolf) {
            WolfSlayerHelper.onEntityMovePacket(wolf, wolf.getPositionCodec().getBase());
        }
    }

    // --- Better Damage Number ArmorStand tracking ---

    @Inject(method = "handleSetEntityData", at = @At("TAIL"), require = 0)
    private void lus$observeDamageStandData(
            ClientboundSetEntityDataPacket packet, CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) return;
        Entity entity = mc.level.getEntity(packet.id());
        if (entity instanceof ArmorStand stand) {
            DamageNumberTracker.onArmorStandMetadata(stand);
        }
    }

    @Inject(method = "handleRemoveEntities", at = @At("TAIL"), require = 0)
    private void lus$cleanupRemovedDamageEntities(
            ClientboundRemoveEntitiesPacket packet, CallbackInfo ci) {
        DamageNumberTracker.onEntitiesRemoved(packet.entityIds());
    }

    // #if CHEAT
    // --- Auto close chest ---

    @Inject(method = "handleOpenScreen", at = @At("HEAD"), cancellable = true)
    private void lus$autoCloseChest(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        if (AutoCloseChest.tryClose(packet)) ci.cancel();
    }

    @Inject(method = "handleContainerContent", at = @At("HEAD"))
    private void lus$alertChestContent(
            ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        AutoCloseChest.onContainerContent(packet);
    }

    @Inject(method = "handleContainerSetSlot", at = @At("HEAD"))
    private void lus$alertChestSlot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        AutoCloseChest.onContainerSlot(packet);
    }

    // --- Auto fishing ---

    @Inject(method = "handleMovePlayer", at = @At("RETURN"))
    private void lus$serverPosition(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        AutoFishing.serverPosition();
    }

    @Inject(method = "handleMoveEntity", at = @At("RETURN"))
    private void lus$hookMove(ClientboundMoveEntityPacket packet, CallbackInfo ci) {
        AutoFishing.moved(packet);
    }

    @Inject(method = "setTitleText", at = @At("RETURN"))
    private void lus$fishTitle(ClientboundSetTitleTextPacket packet, CallbackInfo ci) {
        AutoFishing.title(packet.text());
    }

    @Inject(method = "setSubtitleText", at = @At("RETURN"))
    private void lus$fishSubtitle(ClientboundSetSubtitleTextPacket packet, CallbackInfo ci) {
        AutoFishing.title(packet.text());
    }

    // --- Crystal Hollows / Glacite veins ---

    @Inject(method = "handleBlockUpdate", at = @At("RETURN"))
    private void lus$blockChanged(ClientboundBlockUpdatePacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        var p = packet.getPos();
        HollowsScanner.changed(p.getX() >> 4, p.getZ() >> 4);
        GlaciteVeinFeature.onBlockChanged(p);
    }

    @Inject(method = "handleChunkBlocksUpdate", at = @At("RETURN"))
    private void lus$sectionChanged(ClientboundSectionBlocksUpdatePacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        packet.runUpdates((p, state) -> {
            HollowsScanner.changed(p.getX() >> 4, p.getZ() >> 4);
            GlaciteVeinFeature.onBlockChanged(p);
        });
    }
    // #endif
}
