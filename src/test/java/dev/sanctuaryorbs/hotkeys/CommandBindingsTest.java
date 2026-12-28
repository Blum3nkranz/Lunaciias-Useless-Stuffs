package dev.sanctuaryorbs.hotkeys;

import static dev.sanctuaryorbs.hotkeys.CommandBindings.*;

import static org.junit.jupiter.api.Assertions.*;

import com.mojang.blaze3d.platform.InputConstants;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

class CommandBindingsTest {
    private final Chord k = Chord.of(false, InputConstants.KEY_K, 0);
    private final String hub = scope("Server.Example:25565");
    private final Binding row = new Binding(k, " /warp hub ", hub, true);

    @Test
    void oneCommand() {
        assertEquals("warp hub", body(row.command()));
        assertEquals("warp hub", body("warp hub"));
        assertEquals("/wand", body("//wand"));
        assertEquals("msg friend Hi  there", body(" /msg friend Hi  there "));
        for (String bad :
                new String[] {
                    null,
                    "",
                    "  ",
                    "//",
                    "/\nhelp",
                    "a\rb",
                    "a\0b",
                    "a\u2028b",
                    "a§b",
                    "a".repeat(256)
                }) assertEquals("", body(bad));
        assertEquals(255, body("/" + "a".repeat(255)).length());
    }

    @Test
    void modifierSidesAndLocks() {
        assertEquals(
                Chord.of(false, 14, 64 | 1),
                Chord.of(false, 14, 128 | 2 | InputConstants.MOD_CAPS_LOCK));
        assertEquals(k, Chord.of(false, k.code(), InputConstants.MOD_NUM_LOCK));
        for (int f :
                new int[] {
                    InputConstants.MOD_CONTROL,
                    InputConstants.MOD_SHIFT,
                    InputConstants.MOD_ALT,
                    InputConstants.MOD_SUPER
                }) assertNotEquals(k, Chord.of(false, k.code(), f));
    }

    @Test
    void invalidAndMouse() {
        for (int i : new int[] {0, InputConstants.KEY_ESCAPE, InputConstants.KEY_F3, 224, 231, 512})
            assertFalse(Chord.of(false, i, 0).valid());
        for (int i : new int[] {0, 1, 3, 9}) assertFalse(Chord.of(true, i, 0).valid());
        for (int i : new int[] {2, 4, 5, 8}) assertTrue(Chord.of(true, i, 0).valid());
        assertNotEquals(Chord.of(true, 4, 0), Chord.of(false, 4, 0));
    }

    @Test
    void scoping() {
        var cfg = new CommandBindings(true, List.of(row, new Binding(k, "/help", LOCAL, true)));
        assertTrue(cfg.valid());
        assertEquals("warp hub", cfg.match(k, scope("server.example:25565")));
        assertEquals("", cfg.match(k, scope("server.example:25566")));
        assertEquals("help", cfg.match(k, scope(null)));
        assertEquals("", cfg.match(new Chord(false, k.code(), 2), hub));
    }

    @Test
    void globalAndDisabled() {
        var off = new Binding(k, "/off", ALL, false);
        var all = new Binding(k, "/help", ALL, true);
        var cfg = new CommandBindings(true, List.of(off, all));
        assertTrue(cfg.valid());
        assertEquals("help", cfg.match(k, LOCAL));
        assertEquals("help", cfg.match(k, hub));
        assertEquals("", new CommandBindings(false, List.of(row)).match(k, hub));
        assertEquals("", new CommandBindings(true, List.of(off)).match(k, hub));
    }

    @Test
    void duplicates() {
        var all = new Binding(k, "/help", ALL, true);
        for (var a : List.of(List.of(row, all), List.of(all, row), List.of(row, row)))
            assertEquals("duplicate", issue(a, 1));
        assertFalse(
                new CommandBindings(
                                true, Collections.nCopies(129, new Binding(k, "/help", ALL, false)))
                        .valid());
    }

    @Test
    void storage(@TempDir Path tmp) throws IOException {
        var f = tmp.resolve("keys.json");
        assertEquals(EMPTY, load(f));
        var data =
                new CommandBindings(
                        true,
                        List.of(
                                row,
                                new Binding(Chord.of(true, 4, 64), "msg 玩家 你好", LOCAL, false)));
        data.save(f);
        assertEquals(data, load(f));
        assertThrows(IOException.class, () -> new CommandBindings(true, List.of(row, row)).save(f));
        assertEquals(data, load(f));
        EMPTY.save(f);
        assertEquals(EMPTY, load(f));
    }

    @Test
    void refusesBrokenFiles(@TempDir Path tmp) throws IOException {
        var f = tmp.resolve("bad.json");
        for (String bad :
                List.of(
                        "",
                        "{",
                        "null",
                        "{}",
                        "{\"rows\":[null]}",
                        "{\"rows\":[{}]}",
                        "x".repeat(1048577))) {
            Files.writeString(f, bad);
            assertThrows(IOException.class, () -> load(f));
            assertEquals(bad, Files.readString(f));
        }
    }
}
