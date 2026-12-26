package dev.sanctuaryorbs.dungeon;

import java.util.ArrayList;
import java.util.List;

/** Configuration for Dungeon Secret Auto Close Chest (Cheat edition only). */
public final class CloseChestConfig {
    public boolean enabled = false;
    public boolean dungeonOnly = true;
    public boolean skipBoss = true;
    public boolean rareAlert = true;
    public long rareValueThreshold = 500_000L;
    public List<String> rareKeywords =
            new ArrayList<>(
                    List.of(
                            "Treasure Talisman",
                            "Auto Recombobulator",
                            "Ice Spray",
                            "Shadow Warp",
                            "Implosion",
                            "Wither Shield",
                            "Necron's Handle",
                            "Giant's Sword",
                            "Dark Claymore",
                            "Master Star"));

    public void normalize() {
        rareValueThreshold = Math.clamp(rareValueThreshold, 0L, 1_000_000_000L);
        if (rareKeywords == null) {
            rareKeywords = new ArrayList<>();
        } else {
            rareKeywords.removeIf(s -> s == null || s.isBlank());
        }
    }
}
