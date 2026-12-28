package dev.sanctuaryorbs.hotkeys;

import com.mojang.blaze3d.platform.InputConstants;

import dev.sanctuaryorbs.hotkeys.CommandBindings.Chord;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;

import java.io.IOException;
import java.nio.file.Path;

public final class CommandHotkeys {
    private CommandHotkeys() {}

    private static CommandBindings current = CommandBindings.EMPTY;
    private static boolean unreadable;

    static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("lus-command-hotkeys.json");
    }

    public static void load() {
        try {
            current = CommandBindings.load(path());
            unreadable = false;
        } catch (IOException ex) {
            current = CommandBindings.EMPTY;
            unreadable = true;
        }
    }

    static CommandBindings current() {
        return current;
    }

    static boolean unreadable() {
        return unreadable;
    }

    static void save(CommandBindings next) throws IOException {
        if (unreadable) throw new IOException("Fix malformed hotkey config before saving");
        next.save(path());
        current = next;
    }

    static String scope(Minecraft mc) {
        var server = mc.getCurrentServer();
        return CommandBindings.scope(server == null ? null : server.ip);
    }

    public static boolean key(KeyEvent e, int action) {
        if (action == InputConstants.RELEASE) return false;
        return handle(Chord.of(false, e.key(), e.modifiers()), action);
    }

    public static boolean mouse(MouseButtonEvent e, int action) {
        return action == InputConstants.PRESS
                && handle(Chord.of(true, e.button(), e.modifiers()), action);
    }

    private static boolean handle(Chord key, int action) {
        if (!current.enabled() || current.rows().isEmpty() || !key.valid()) return false;
        var mc = Minecraft.getInstance();
        if (mc.player == null
                || !mc.player.isAlive()
                || mc.level == null
                || !mc.isWindowActive()
                || mc.gui.screen() != null
                || mc.gui.overlay() != null
                || mc.isPaused()
                || mc.getConnection() == null
                || !mc.getConnection().getConnection().isConnected()
                || !mc.hasSingleplayerServer() && mc.getCurrentServer() == null) return false;
        String cmd = current.match(key, scope(mc));
        if (cmd.isEmpty()) return false;
        // Eat repeats of a matched key without re-sending. Releases always reach vanilla.
        if (action == InputConstants.PRESS) mc.getConnection().sendCommand(cmd);
        return true;
    }
}
