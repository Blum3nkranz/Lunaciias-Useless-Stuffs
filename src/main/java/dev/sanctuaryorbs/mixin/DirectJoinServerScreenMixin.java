// SPDX-License-Identifier: GPL-3.0-only
// Adapted from MicrocontrollersDev/Better-Screens, commit 3c6f994.
// Cursor behavior originates in nea89o/Firmament; protection in MoulberrysTweaks.
// See THIRD_PARTY_NOTICES.md for attribution and adaptation details.
package dev.sanctuaryorbs.mixin;

import dev.sanctuaryorbs.ui.ScreenTweaks;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.multiplayer.*;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(DirectJoinServerScreen.class)
public abstract class DirectJoinServerScreenMixin extends Screen {
    @Shadow @Final private Screen lastScreen;
    @Shadow private EditBox ipEdit;
    @Unique private ServerData lus$data;
    @Unique private ServerSelectionList.OnlineServerEntry lus$preview;
    @Unique private long lus$inputAt;

    protected DirectJoinServerScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "init", at = @At("TAIL"))
    private void lus$init(CallbackInfo ci) {
        lus$inputAt = System.nanoTime();
    }

    @Inject(method = "updateSelectButtonStatus", at = @At("TAIL"))
    private void lus$changed(CallbackInfo ci) {
        lus$inputAt = System.nanoTime();
    }

    @Override
    public void tick() {
        super.tick();
        if (!ScreenTweaks.config().serverPreview) {
            lus$clear();
            return;
        }
        if (!(lastScreen instanceof JoinMultiplayerScreen owner)) return;
        String ip = ipEdit.getValue().strip();
        if (lus$data != null && !lus$data.ip.equals(ip)) lus$clear();
        if (!ip.isEmpty() && lus$data == null && System.nanoTime() - lus$inputAt >= 300_000_000L) {
            var saved = owner.getServers().get(ip);
            lus$data = new ServerData(saved == null ? ip : saved.name, ip, ServerData.Type.OTHER);
            lus$preview =
                    OnlineServerEntryAccessor.lus$create(
                            ((JoinMultiplayerScreenAccessor) owner).lus$list(), owner, lus$data);
        }
        owner.getPinger().tick();
    }

    @Inject(method = "extractRenderState", at = @At("TAIL"))
    private void lus$draw(GuiGraphicsExtractor g, int mx, int my, float delta, CallbackInfo ci) {
        if (!ScreenTweaks.config().serverPreview || lus$preview == null) return;
        int w = Math.min(305, width - 24);
        lus$preview.setWidth(w);
        lus$preview.setHeight(35);
        lus$preview.setX((width - w) / 2);
        lus$preview.setY(50);
        g.fill((width - w) / 2 - 4, 46, (width + w) / 2 + 4, 89, 0x99000000);
        lus$preview.extractContent(g, mx, my, false, delta);
    }

    @Inject(method = "removed", at = @At("TAIL"))
    private void lus$removed(CallbackInfo ci) {
        lus$clear();
    }

    @Unique
    private void lus$clear() {
        if (lus$preview != null) {
            lus$preview.close();
            if (lastScreen instanceof JoinMultiplayerScreen owner) owner.getPinger().removeAll();
        }
        lus$preview = null;
        lus$data = null;
    }
}
