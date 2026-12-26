package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.adventure.HoppityEggs;
import dev.sanctuaryorbs.slayer.WolfSlayerCapture;
import dev.sanctuaryorbs.slayer.WolfSlayerHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundEntityPositionSyncPacket;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.network.protocol.game.ClientboundMoveEntityPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundTeleportEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Opt-in diagnostic capture hooks for Wolf Slayer teleport analysis. Zero cost when inactive. */
@Mixin(ClientPacketListener.class)
public abstract class WolfCapturePacketMixin {
    @Inject(method = "handleParticleEvent", at = @At("TAIL"), require = 0)
    private void lus$captureWolfParticle(ClientboundLevelParticlesPacket packet, CallbackInfo ci) {
        if (HoppityEggs.isActive() && packet.particle().getType() == ParticleTypes.CRIT) {
            HoppityEggs.onCritParticle(packet.x(), packet.y(), packet.z(), packet.count());
        }
        if (!WolfSlayerCapture.active()) return;
        String type =
                String.valueOf(BuiltInRegistries.PARTICLE_TYPE.getKey(packet.particle().getType()));
        float speed =
                Math.max(
                        Math.abs(packet.xMaxSpeed()),
                        Math.max(Math.abs(packet.yMaxSpeed()), Math.abs(packet.zMaxSpeed())));
        WolfSlayerCapture.onParticle(
                type,
                packet.x(),
                packet.y(),
                packet.z(),
                packet.count(),
                packet.xDist(),
                packet.yDist(),
                packet.zDist(),
                speed,
                packet.particle());
    }

    @Inject(method = "handleSoundEvent", at = @At("TAIL"), require = 0)
    private void lus$captureWolfSound(ClientboundSoundPacket packet, CallbackInfo ci) {
        if (!WolfSlayerCapture.active()) return;
        WolfSlayerCapture.onSound(packet);
    }

    @Inject(method = "handleAddEntity", at = @At("TAIL"), require = 0)
    private void lus$captureWolfSpawn(ClientboundAddEntityPacket packet, CallbackInfo ci) {
        if (!WolfSlayerCapture.active()) return;
        WolfSlayerCapture.onAddEntity(packet);
    }

    @Inject(method = "handleTeleportEntity", at = @At("HEAD"), require = 0)
    private void lus$captureWolfTeleport(ClientboundTeleportEntityPacket packet, CallbackInfo ci) {
        if (!Minecraft.getInstance().isSameThread()) return;
        Vec3 pos = packet.change().position();
        if (WolfSlayerHelper.isActive()) {
            WolfSlayerHelper.onEntityPositionPacket(packet.id(), pos.x, pos.y, pos.z);
        }
        if (WolfSlayerCapture.active()) {
            WolfSlayerCapture.onEntityTeleport(packet.id(), pos.x, pos.y, pos.z, "teleport");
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
        if (WolfSlayerCapture.active()) {
            WolfSlayerCapture.onEntityTeleport(packet.id(), pos.x, pos.y, pos.z, "pos_sync");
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

    @Inject(method = "setTitleText", at = @At("TAIL"), require = 0)
    private void lus$captureWolfTitle(ClientboundSetTitleTextPacket packet, CallbackInfo ci) {
        if (!WolfSlayerCapture.active()) return;
        WolfSlayerCapture.onTitle("title", packet.text());
    }

    @Inject(method = "setSubtitleText", at = @At("TAIL"), require = 0)
    private void lus$captureWolfSubtitle(ClientboundSetSubtitleTextPacket packet, CallbackInfo ci) {
        if (!WolfSlayerCapture.active()) return;
        WolfSlayerCapture.onTitle("subtitle", packet.text());
    }
}
