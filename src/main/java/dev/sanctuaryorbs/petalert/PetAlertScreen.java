package dev.sanctuaryorbs.petalert;

import com.mojang.blaze3d.Blaze3D;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.ui.NativeUi;
import dev.sanctuaryorbs.ui.UiText;
import dev.sanctuaryorbs.ui.UiTheme;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

import java.util.concurrent.CompletableFuture;

public final class PetAlertScreen extends Screen {
    private static final String[] IDS = {
        PetAlertConfig.DEFAULT,
        "minecraft:block.note_block.pling",
        "minecraft:entity.experience_orb.pickup",
        "minecraft:block.amethyst_block.chime",
        PetAlertConfig.CUSTOM
    };
    private final Screen parent;
    private final PetAlertConfig draft = OrbHudClient.config.inventoryHud.petAlert.copy();
    private int x, y, w, step, bh;
    private UiTheme.RoundedEditBox id;
    private UiTheme.FlatButton master, sound;
    private String status = "";
    private boolean soundAvailable;

    public PetAlertScreen(Screen parent) {
        super(UiText.of("hud.inventory.pet_sound"));
        this.parent = parent;
    }

    private static String tr(String key, Object... args) {
        return UiText.of("petalert." + key, args).getString();
    }

    private int top(int n) {
        return y + n * step;
    }

    private UiTheme.FlatButton button(String key, int left, int row, int width, Runnable action) {
        var label = Component.literal(tr(key));
        var b = new UiTheme.FlatButton(label, action);
        b.setRectangle(width, bh, left, top(row));
        if (font.width(label) > width - 8) b.setTooltip(Tooltip.create(label));
        return addRenderableWidget(b);
    }

    @Override
    protected void init() {
        UiTheme.apply();
        w = Math.min(458, width - 32);
        x = (width - w) / 2;
        step = Math.clamp((height - 20) / 11, 17, 26);
        y = (height - 11 * step) / 2;
        bh = step - 3;
        master =
                button(
                        "enabled",
                        x,
                        1,
                        w / 2 - 2,
                        () -> master.selected = draft.enabled = !draft.enabled);
        master.selected = draft.enabled;
        sound =
                button(
                        "sound",
                        x + w / 2 + 2,
                        1,
                        w / 2 - 2,
                        () -> sound.selected = draft.sound = !draft.sound);
        sound.selected = draft.sound;
        int width = w / IDS.length;
        for (int i = 0; i < IDS.length; i++) {
            int index = i;
            button("preset" + i, x + width * i, 3, width - 3, () -> id.setValue(IDS[index]))
                    .setTooltip(Tooltip.create(Component.literal(IDS[i])));
        }
        id = new UiTheme.RoundedEditBox(font, x, top(4), w, bh, UiText.of("petalert.id"));
        id.setMaxLength(160);
        id.setValue(draft.soundId);
        soundAvailable = PetAlerts.available(draft.soundId);
        id.setResponder(
                v -> {
                    draft.soundId = v.strip();
                    soundAvailable = PetAlerts.available(draft.soundId);
                    status = "";
                });
        addRenderableWidget(id);
        for (int i = 0; i < 2; i++) {
            boolean volume = i == 0;
            int left = x + i * (w / 2);
            button("less", left + w / 2 - 50, 5, 22, () -> adjust(volume, -5));
            button("more", left + w / 2 - 26, 5, 22, () -> adjust(volume, 5));
        }
        button(
                "listen",
                x,
                6,
                w / 2 - 2,
                () -> {
                    if (!valid()) return;
                    soundAvailable = PetAlerts.available(draft.soundId);
                    PetAlerts.play(draft);
                    status = draft.volume == 0 ? "muted" : soundAvailable ? "listening" : "fallback";
                });
        button(
                "folder",
                x + w / 2 + 2,
                6,
                w / 2 - 2,
                () -> {
                    var path = minecraft.getResourcePackDirectory();
                    CompletableFuture.runAsync(() -> Blaze3D.openPath(path));
                });
        int third = w / 3;
        button("cancel", x, 10, third - 2, this::onClose);
        button("save", x + third, 10, third - 2, () -> save(false)).selected = true;
        button("demo", x + third * 2, 10, w - third * 2, () -> save(true)).active =
                minecraft.player != null;
    }

    private void adjust(boolean volume, int delta) {
        if (volume) draft.volume = Math.clamp(draft.volume + delta, 0, 100);
        else draft.pitch = Math.clamp(draft.pitch + delta, 50, 200);
        status = "";
    }

    private boolean valid() {
        var key = Identifier.tryParse(draft.soundId);
        if (key == null || key.getPath().isBlank()) {
            status = "invalid";
            return false;
        }
        return true;
    }

    private void save(boolean demo) {
        if (!valid()) return;
        var config = OrbHudClient.config;
        config.inventoryHud.petAlert = draft.copy();
        config.save();
        PetAlerts.reset();
        if (demo) {
            minecraft.gui.setScreen(null);
            PetAlerts.show(new PetMaxTracker.Notice("Golden Dragon", 200));
        } else onClose();
    }

    private void line(GuiGraphicsExtractor g, String s, int row, int color) {
        g.text(font, font.plainSubstrByWidth(s, w), x, top(row) + (bh - 8) / 2, color, false);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float dt) {
        g.fill(0, 0, width, height, 0xb3080a0f);
        NativeUi.panel(g, x - 10, y - 8, w + 20, 11 * step + 12, false);
        line(g, getTitle().getString(), 0, UiTheme.TEXT);
        line(g, tr("id"), 2, UiTheme.ACCENT);
        line(g, tr("volume", draft.volume), 5, UiTheme.TEXT);
        g.text(
                font,
                tr("pitch", draft.pitch),
                x + w / 2,
                top(5) + (bh - 8) / 2,
                UiTheme.TEXT,
                false);
        String msg = status;
        if (msg.isEmpty() && !soundAvailable) msg = "missing";
        line(
                g,
                tr(msg.isEmpty() ? "hint" : msg),
                7,
                msg.isEmpty() || msg.equals("listening") ? UiTheme.ACCENT : 0xffffca76);
        line(g, tr("pack"), 8, UiTheme.MUTED);
        line(g, tr("sample"), 9, UiTheme.MUTED);
        super.extractRenderState(g, mx, my, dt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
