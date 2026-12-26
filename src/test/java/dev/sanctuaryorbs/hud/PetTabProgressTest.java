package dev.sanctuaryorbs.hud;

import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PetTabProgressTest {
    private final PetProgress sheep = PetProgress.calculate("SHEEP", "LEGENDARY", 0);

    @Test
    void readsOnlyCompleteMatchingPetWidget() {
        var pet =
                PetTabProgress.parse(
                        List.of(
                                "Skills:",
                                "250/660 XP (37.8%)",
                                "Pet:",
                                "§6[Lvl 1] Sheep ✦",
                                "§a250/660 XP (37.8%)",
                                "Skills:"),
                        "Sheep",
                        sheep);
        assertTrue(pet.known());
        assertEquals(250, pet.totalXp());
        assertEquals(250, pet.levelXp());
        assertFalse(
                PetTabProgress.parse(List.of("[Lvl 1] Sheep", "250/660 XP (37.8%)"), "Sheep", sheep)
                        .known());
        assertFalse(
                PetTabProgress.parse(
                                List.of("Pet:", "[Lvl 1] Sheep", "Skills:", "250/660 XP (37.8%)"),
                                "Sheep",
                                sheep)
                        .known());
        assertFalse(
                PetTabProgress.parse(
                                List.of("Pet:", "[Lvl 1] Rabbit", "250/660 XP (37.8%)"),
                                "Sheep",
                                sheep)
                        .known());
        assertTrue(
                PetTabProgress.parse(
                                List.of("Pet", "[Lvl 1] Sheep", "250/660 XP (37.8%)"),
                                "Sheep",
                                sheep)
                        .known());
        assertTrue(
                PetTabProgress.parse(
                                List.of("Pet: [Lvl 1] Sheep", "250/660 XP (37.8%)"), "Sheep", sheep)
                        .known());
    }

    @Test
    void convertsLevelLocalXpToTotalUsingTheActualCurve() {
        var pet =
                PetTabProgress.parse(
                        List.of(
                                "Pet:",
                                "[Lvl 2] Sheep",
                                "All Skills Exp Boost",
                                "20.5/730 XP (2.8%)"),
                        "Sheep",
                        sheep);
        assertEquals(2, pet.level());
        assertEquals(680.5, pet.totalXp());
        assertEquals(20.5, pet.levelXp());
        var advanced = PetProgress.fromLevel("SHEEP", "LEGENDARY", 99, 800_000);
        var abbreviated =
                PetTabProgress.parse(
                        List.of("Pet:", "[Lvl 99] Sheep", "800,000/1.8M XP (42.4%)"),
                        "Sheep",
                        sheep);
        assertEquals(advanced, abbreviated);
    }

    @Test
    void mixedAndAmbiguousPacketsDoNotProduceInventedProgress() {
        for (var lines :
                List.of(
                        List.of("Pet:", "[Lvl 2] Sheep", "660/660 XP (100%)"),
                        List.of("Pet:", "[Lvl 2] Sheep", "800/730 XP (100%)"),
                        List.of("Pet:", "[Lvl 2] Sheep", "20/730 XP (2%)", "21/730 XP (2%)"),
                        List.of("Pet:", "[Lvl 2] Sheep", "[Lvl 2] Rabbit", "20/730 XP (2%)"),
                        List.of("Pet:", "[Lvl 2] Sheep", "Loading...")))
            assertFalse(PetTabProgress.parse(lines, "Sheep", sheep).known(), lines.toString());
        assertFalse(
                PetTabProgress.parse(
                                List.of(
                                        "Pet:",
                                        "[Lvl 2] Sheep",
                                        "20/730 XP (2%)",
                                        "Pet:",
                                        "[Lvl 2] Sheep",
                                        "20/730 XP (2%)"),
                                "Sheep",
                                sheep)
                        .known());
    }

    @Test
    void goldenEggAliasAndUnknownCacheAreExplicit() {
        var egg = PetProgress.calculate("GOLDEN_DRAGON", "LEGENDARY", 0);
        assertTrue(
                PetTabProgress.parse(
                                List.of("Pet:", "[Lvl 1] Golden Dragon Egg", "10/660 XP (1.5%)"),
                                "Golden Dragon",
                                egg)
                        .known());
        assertFalse(
                PetTabProgress.parse(
                                List.of("Pet:", "[Lvl 1] Sheep", "10/660 XP (1.5%)"),
                                "Sheep",
                                PetProgress.unknown())
                        .known());
        assertFalse(PetProgress.fromLevel("SHEEP", "LEGENDARY", 0, 0).known());
    }

    @Test
    void confirmedMaximumUpdatesOldMenuLevelWithoutInventingOverflow() {
        var old = PetProgress.fromLevel("SHEEP", "LEGENDARY", 99, 1);
        var max =
                PetTabProgress.parse(
                        List.of("Pet:", "[Lvl 100] Sheep", "+10,000 XP"), "Sheep", old);
        assertTrue(max.maxed());
        assertEquals(25_353_230, max.totalXp());
        assertTrue(PetTabProgress.parse(List.of("Pet:", "[Lvl 100] Sheep"), "Sheep", old).maxed());
        var oldDragon = PetProgress.fromLevel("GOLDEN_DRAGON", "LEGENDARY", 199, 100);
        var dragon =
                PetTabProgress.parse(
                        List.of("Pet:", "[Lvl 200] Golden Dragon"), "Golden Dragon", oldDragon);
        assertTrue(dragon.maxed());
        assertEquals(214_023_230, dragon.totalXp());
        var knownOverflow = PetProgress.calculate("SHEEP", "LEGENDARY", 30_000_000);
        assertEquals(
                knownOverflow,
                PetTabProgress.parse(
                        List.of("Pet:", "[Lvl 100] Sheep", "+100 XP"), "Sheep", knownOverflow));
        assertFalse(
                PetTabProgress.parse(List.of("Pet:", "[Lvl 100] Rabbit"), "Sheep", old).known());
        assertFalse(PetTabProgress.parse(List.of("Pet:", "[Lvl 101] Sheep"), "Sheep", old).known());
        assertFalse(
                PetTabProgress.parse(
                                List.of("Pet:", "[Lvl 100] Sheep", "Pet:", "[Lvl 100] Sheep"),
                                "Sheep",
                                old)
                        .known());
    }

    @Test
    void reliableTabLevelIsIndependentFromUnknownXpCurves() {
        for (String type : new String[] {"EAGLE", "MONTEZUMA"}) {
            var lines = List.of("Pet:", "[Lvl 100] Pet 200", "+123 XP");
            assertTrue(PetTabProgress.level(lines, "Pet 200", type).maxed());
            assertFalse(PetTabProgress.parse(lines, "Pet 200", PetProgress.unknown()).known());
            assertFalse(
                    PetTabProgress.level(List.of("Pet:", "[Lvl 99] Pet 200"), "Pet 200", type)
                            .maxed());
            assertFalse(
                    PetTabProgress.level(List.of("Skills:", "[Lvl 100] Pet 200"), "Pet 200", type)
                            .known());
            assertFalse(
                    PetTabProgress.level(List.of("Pet:", "[Lvl 100] Other"), "Pet 200", type)
                            .known());
            assertFalse(PetTabProgress.level(List.of("Pet:", "Pet 100"), "Pet 100", type).known());
            assertFalse(
                    PetTabProgress.level(List.of("Pet:", "[Lvl 101] Pet 200"), "Pet 200", type)
                            .known());
            assertFalse(
                    PetTabProgress.level(
                                    List.of("Pet:", "[Lvl 100] Pet 200", "[Lvl 100] Other"),
                                    "Pet 200",
                                    type)
                            .known());
            assertFalse(
                    PetTabProgress.level(
                                    List.of(
                                            "Pet:",
                                            "[Lvl 100] Pet 200",
                                            "Pet:",
                                            "[Lvl 100] Pet 200"),
                                    "Pet 200",
                                    type)
                            .known());
        }
        assertTrue(
                PetTabProgress.level(
                                List.of("Pet: [Lvl 200] Jade Dragon"), "Jade Dragon", "JADE_DRAGON")
                        .maxed());
        assertFalse(
                PetTabProgress.level(
                                List.of("Pet:", "[Lvl 100] Jade Dragon"),
                                "Jade Dragon",
                                "JADE_DRAGON")
                        .maxed());
        assertFalse(PetTabProgress.level(List.of("Pet:", "[Lvl 100] Eagle"), "Eagle", "").known());
    }
}
