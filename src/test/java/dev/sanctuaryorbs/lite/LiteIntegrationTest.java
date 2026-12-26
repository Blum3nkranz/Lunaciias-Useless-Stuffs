package dev.sanctuaryorbs.lite;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

class LiteIntegrationTest {
    @TempDir Path root;

    @Test
    void localFileAcceptsNestedNamesWithSpacesAndAddsExtension() throws IOException {
        var file =
                Files.createFile(
                        Files.createDirectories(root.resolve("房子")).resolve("Test 1.litematic"));
        assertEquals(file, LiteProjection.localFile(root, "房子/Test 1"));
        assertEquals(file, LiteProjection.localFile(root, "房子\\Test 1.litematic"));
    }

    @Test
    void rejectsParentAndAbsolutePaths() throws IOException {
        var file = Files.createFile(root.resolve("test.litematic"));
        for (String s :
                List.of(file.toString(), "C:\\test", "../test", "folder/../test", "//invalid/test"))
            assertThrows(IOException.class, () -> LiteProjection.localFile(root, s));
    }

    @Test
    void clientCommandIsScopedUnderBpAndContainsOnlyPreviewControls() {
        var root = LiteProjection.commands().build();
        assertEquals("bp", root.getName());
        assertEquals(
                List.of(
                        "aim", "all", "at", "demo", "here", "layer", "load", "move", "rotate",
                        "stop", "toggle"),
                root.getChildren().stream().map(n -> n.getName()).sorted().toList());
    }
}
