package dev.sanctuaryorbs.core;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CoreUtilsTest {
    @TempDir Path dir;

    @Test
    void atomicFilesWritesNestedCreatesAndOverwritesWithoutLeavingTemp() throws Exception {
        Path file = dir.resolve("nested/dir/state.json");
        AtomicFiles.writeString(file, "{\"v\":1}");
        assertEquals("{\"v\":1}", Files.readString(file, StandardCharsets.UTF_8));
        assertFalse(Files.exists(file.resolveSibling("state.json.tmp")));

        AtomicFiles.writeString(file, "{\"v\":2,\"label\":\"中文\"}");
        assertEquals("{\"v\":2,\"label\":\"中文\"}", Files.readString(file, StandardCharsets.UTF_8));
        assertFalse(Files.exists(file.resolveSibling("state.json.tmp")));
    }

    @Test
    void jsonUtilEnforcesStrictStringsAndSafePrimitiveHelpers() {
        var obj =
                JsonParser.parseString(
                                """
                                {
                                  "str": "hello",
                                  "num": 123,
                                  "neg": -4.5,
                                  "flag": true,
                                  "nil": null,
                                  "numStr": "42.5",
                                  "badNum": "abc",
                                  "arr": ["a", 99, null, true, "b"]
                                }
                                """)
                        .getAsJsonObject();

        // Rule: string() must never silently turn JSON numbers/booleans/null into strings.
        assertEquals("hello", JsonUtil.string(obj, "str", "fb"));
        assertEquals("fb", JsonUtil.string(obj, "num", "fb"));
        assertEquals("fb", JsonUtil.string(obj, "flag", "fb"));
        assertEquals("fb", JsonUtil.string(obj, "nil", "fb"));
        assertEquals("fb", JsonUtil.string(obj, "missing", "fb"));

        assertEquals("123", JsonUtil.stringAny(obj, "num", "fb"));
        assertEquals("fb", JsonUtil.stringAny(obj, "nil", "fb"));

        assertTrue(JsonUtil.bool(obj, "flag", false));
        assertFalse(JsonUtil.bool(obj, "num", false));
        assertFalse(JsonUtil.bool(obj, "str", false));

        assertEquals(123.0, JsonUtil.number(obj, "num", -1));
        assertEquals(-4.5, JsonUtil.number(obj, "neg", 99));
        assertEquals(99.0, JsonUtil.nonNegativeNumber(obj, "neg", 99));
        assertEquals(42.5, JsonUtil.number(obj, "numStr", -1));
        assertEquals(-1.0, JsonUtil.number(obj, "badNum", -1));

        assertEquals(123, JsonUtil.intValue(obj, "num", -1));
        assertEquals(-1, JsonUtil.intValue(obj, "badNum", -1));

        assertEquals(List.of("a", "b"), JsonUtil.stringList(obj, "arr"));
        assertEquals(List.of(), JsonUtil.stringList(obj, "missing"));
        assertEquals(List.of(), JsonUtil.stringList(null, "arr"));
    }

    @Test
    void modHttpProvidesSingletonsAndHeadlessSafeUserAgent() {
        assertNotNull(ModHttp.client());
        assertSame(ModHttp.client(), ModHttp.client());
        assertNotNull(ModHttp.noRedirectClient());
        assertSame(ModHttp.noRedirectClient(), ModHttp.noRedirectClient());
        assertNotSame(ModHttp.client(), ModHttp.noRedirectClient());
        String ua = ModHttp.userAgent("LUS-Test");
        assertTrue(ua.startsWith("LUS-Test/"));
        assertTrue(ua.length() > "LUS-Test/".length());
    }
}
