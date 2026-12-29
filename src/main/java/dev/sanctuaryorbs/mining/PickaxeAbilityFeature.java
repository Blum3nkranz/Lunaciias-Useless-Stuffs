package dev.sanctuaryorbs.mining;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.adventure.AdventureFeatures;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.GameType;

/** Client adapter feeding chat, held-tool lore, and Tablist observations into {@link PickaxeAbilityTracker}. */
public final class PickaxeAbilityFeature {
    private static final Comparator<PlayerInfo> TAB_ORDER =
            Comparator.comparingInt(PlayerInfo::getTabListOrder)
                    .reversed()
                    .thenComparing(info -> info.getGameMode() == GameType.SPECTATOR)
                    .thenComparing(info -> info.getTeam() == null ? "" : info.getTeam().getName())
                    .thenComparing(
                            info -> info.getProfile().name(), String.CASE_INSENSITIVE_ORDER);

    private static final PickaxeAbilityTracker TRACKER = new PickaxeAbilityTracker();
    private static ClientLevel lastLevel;
    private static int ticks;

    private PickaxeAbilityFeature() {}

    public static void tick() {
        var mc = Minecraft.getInstance();
        if (mc == null) return;
        if (mc.level != lastLevel) {
            lastLevel = mc.level;
            TRACKER.worldChanged();
        }
        if (OrbHudClient.config == null
                || !OrbHudClient.config.pickaxeAbility.enabled
                || mc.player == null
                || mc.level == null
                || mc.getConnection() == null) {
            return;
        }
        if (++ticks % 2 != 0) return;
        var sorted = mc.getConnection().getOnlinePlayers().stream().sorted(TAB_ORDER).toList();
        var lines = new ArrayList<String>(sorted.size());
        for (var info : sorted) {
            var display = info.getTabListDisplayName();
            if (display != null) lines.add(display.getString());
        }
        TRACKER.observeTablist(lines, System.currentTimeMillis());
    }

    public static void onChatMessage(String raw) {
        if (raw == null || raw.isEmpty()) return;
        String clean = AdventureFeatures.clean(raw);
        List<String> loreLines = List.of();
        var mc = Minecraft.getInstance();
        if (mc != null && mc.player != null) {
            ItemStack held = mc.player.getMainHandItem();
            if (!held.isEmpty()) {
                ItemLore lore = held.get(DataComponents.LORE);
                if (lore != null && !lore.lines().isEmpty()) {
                    loreLines = new ArrayList<>(lore.lines().size());
                    for (var line : lore.lines()) {
                        loreLines.add(AdventureFeatures.clean(line.getString()));
                    }
                }
            }
        }
        TRACKER.onChat(clean, loreLines, System.currentTimeMillis());
    }

    public static PickaxeAbilityTracker.DisplayState displayState(long nowMs) {
        return TRACKER.displayState(nowMs);
    }

    public static boolean isMiningSpeedBoostActive(long nowMs) {
        var active = TRACKER.active(nowMs);
        return active != null && active.abilityName().equalsIgnoreCase("Mining Speed Boost");
    }

    public static void reset(boolean disconnected) {
        lastLevel = null;
        ticks = 0;
        if (disconnected) {
            TRACKER.resetAll();
        } else {
            TRACKER.worldChanged();
        }
    }
}
