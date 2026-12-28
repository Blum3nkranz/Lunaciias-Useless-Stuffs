package dev.sanctuaryorbs.hotkeys;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.mojang.blaze3d.platform.InputConstants;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;
import java.util.Locale;

/**
 * Local-only, separate from shareable HUD presets. Each physical press resolves at most one action.
 */
public record CommandBindings(boolean enabled, List<Binding> rows) {
    static final Gson GSON = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
    static final int LIMIT = 128;
    static final String ALL = "*", LOCAL = "singleplayer";
    static final CommandBindings EMPTY = new CommandBindings(true, List.of());

    public CommandBindings {
        rows = List.copyOf(rows);
    }

    public record Chord(boolean mouse, int code, int mods) {
        static Chord of(boolean mouse, int code, int flags) {
            int mods = 0;
            if ((flags & InputConstants.MOD_CONTROL) != 0) mods |= 1;
            if ((flags & InputConstants.MOD_SHIFT) != 0) mods |= 2;
            if ((flags & InputConstants.MOD_ALT) != 0) mods |= 4;
            if ((flags & InputConstants.MOD_SUPER) != 0) mods |= 8;
            return new Chord(mouse, code, mods);
        }

        boolean valid() {
            if (mods < 0 || mods > 15) return false;
            if (mouse) return code == InputConstants.MOUSE_BUTTON_MIDDLE || code >= 4 && code <= 8;
            // SDL scancodes 224..231 are left/right Ctrl, Shift, Alt and Super.
            return code >= 4
                    && code < 512
                    && (code < 224 || code > 231)
                    && code != InputConstants.KEY_ESCAPE
                    && code != InputConstants.KEY_F3;
        }
    }

    public record Binding(Chord key, String command, String scope, boolean enabled) {
        boolean applies(String current) {
            return ALL.equals(scope) || current.equals(scope);
        }
    }

    static String scope(String address) {
        return address == null ? LOCAL : "server:" + address.strip().toLowerCase(Locale.ROOT);
    }

    static String body(String text) {
        if (text == null
                || text.codePoints()
                        .anyMatch(
                                c ->
                                        Character.isISOControl(c)
                                                || c == 0xa7
                                                || c == 0x2028
                                                || c == 0x2029)) return "";
        String s = text.strip();
        if (s.startsWith("/")) s = s.substring(1).stripLeading();
        return s.length() > 255 || s.isBlank() || s.chars().allMatch(c -> c == '/') ? "" : s;
    }

    static String issue(List<Binding> rows, int i) {
        var b = rows.get(i);
        if (b.key == null || !b.key.valid()) return "needKey";
        if (body(b.command).isEmpty()) return "needCommand";
        if (b.scope == null
                || !(ALL.equals(b.scope)
                        || LOCAL.equals(b.scope)
                        || b.scope.startsWith("server:") && b.scope.length() > 7))
            return "badScope";
        if (b.enabled)
            for (int j = 0; j < i; j++) {
                var other = rows.get(j);
                if (other.enabled
                        && b.key.equals(other.key)
                        && (b.applies(other.scope) || other.applies(b.scope))) return "duplicate";
            }
        return null;
    }

    boolean valid() {
        if (rows.size() > LIMIT) return false;
        for (int i = 0; i < rows.size(); i++) if (issue(rows, i) != null) return false;
        return true;
    }

    String match(Chord key, String current) {
        if (!enabled || !key.valid()) return "";
        for (var b : rows)
            if (b.enabled && key.equals(b.key) && b.applies(current)) return body(b.command);
        return "";
    }

    static CommandBindings load(Path file) throws IOException {
        if (Files.notExists(file)) return EMPTY;
        if (Files.size(file) > 1024 * 1024) throw new IOException("Oversized hotkey file");
        try {
            var data = GSON.fromJson(Files.readString(file), CommandBindings.class);
            if (data == null || !data.valid()) throw new IOException("Invalid hotkey file");
            return data;
        } catch (RuntimeException ex) {
            throw new IOException("Malformed hotkey file", ex);
        }
    }

    void save(Path file) throws IOException {
        if (!valid()) throw new IOException("Invalid hotkeys");
        Files.createDirectories(file.getParent());
        var tmp = Files.createTempFile(file.getParent(), "hotkeys-", ".tmp");
        try {
            Files.writeString(tmp, GSON.toJson(this));
            try {
                Files.move(
                        tmp,
                        file,
                        StandardCopyOption.ATOMIC_MOVE,
                        StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
