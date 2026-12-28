package dev.sanctuaryorbs.hud;

import static org.junit.jupiter.api.Assertions.*;

import dev.sanctuaryorbs.hud.numeric.*;

import org.junit.jupiter.api.Test;

class NumericMessageTest {
    @Test
    void itemAndActionLabelsClearBothRowsButIgnoreDistantBoxes() {
        var c = new NumericConfig();
        var item = new HudMessageLayout.Line(180, 181, 80, 9, true);
        var action = new HudMessageLayout.Line(140, 168, 160, 9, true);
        var boxes =
                NumericLayout.arrange(c, NumericLayout.demo(1500), 440, 240, s -> s.length() * 6);
        var p = HudMessageLayout.clearNumbers(item, action, 181, 168, boxes);
        assertTrue(p.itemY() + 9 < boxes.getFirst().y());
        assertEquals(13, p.itemY() - p.actionY());
        c.y = 0;
        boxes = NumericLayout.arrange(c, NumericLayout.demo(1500), 440, 240, s -> s.length() * 6);
        assertEquals(181, HudMessageLayout.clearNumbers(item, action, 181, 168, boxes).itemY());
    }
}
