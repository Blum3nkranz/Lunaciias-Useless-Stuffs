package dev.sanctuaryorbs.chat;

import java.util.*;
import net.minecraft.network.chat.Style;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChatHistoryFormattingTest {
    @Test
    void preservesNativeStyleAndDecodesMinecraftColoursAndFormatting() {
        var text =
                ChatHistoryFormatting.parse("native §a绿§l粗§r普通", Style.EMPTY.withColor(0x123456));
        assertEquals("native 绿粗普通", text.getString());
        var runs = new ArrayList<Style>();
        text.visit(
                (style, value) -> {
                    if (!value.isEmpty()) runs.add(style);
                    return Optional.empty();
                },
                Style.EMPTY);
        assertEquals(0x123456, runs.get(0).getColor().getValue());
        assertEquals(0x55ff55, runs.get(1).getColor().getValue());
        assertTrue(runs.get(2).isBold());
        assertFalse(runs.get(3).isBold());
        assertNull(runs.get(3).getColor());
    }

    @Test
    void rgbAndInvalidCodesAreHandledWithoutLosingText() {
        var c = ChatHistoryFormatting.parse("§x§1§2§3§4§5§6RGB§#abcdefHEX§z?", Style.EMPTY);
        assertEquals("RGBHEX§z?", c.getString());
        assertEquals(0x123456, c.getSiblings().get(0).getStyle().getColor().getValue());
        assertEquals(0xabcdef, c.getSiblings().get(1).getStyle().getColor().getValue());
    }
}
