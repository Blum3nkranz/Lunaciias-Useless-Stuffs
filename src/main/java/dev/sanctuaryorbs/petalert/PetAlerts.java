package dev.sanctuaryorbs.petalert;

import dev.sanctuaryorbs.OrbHudClient;
import dev.sanctuaryorbs.ui.UiText;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

import java.util.List;

public final class PetAlerts {
    private static final PetMaxTracker tracker = new PetMaxTracker();
    private static PetAlertConfig previous;
    private static Object world;
    private static String context = "";

    private PetAlerts() {}

    public static boolean enabled() {
        var c = OrbHudClient.config.inventoryHud.petAlert;
        return c.enabled;
    }

    public static boolean needsBaseline() {
        return enabled() && previous != OrbHudClient.config.inventoryHud.petAlert;
    }

    public static void reset() {
        previous = null;
        context = "";
        world = null;
        tracker.reset();
    }

    /** EquipmentPetCache has already checked the live SkyBlock connection and profile. */
    private static boolean active(String selected) {
        var mc = Minecraft.getInstance();
        var c = OrbHudClient.config.inventoryHud.petAlert;
        if (!c.enabled || mc.level == null || mc.player == null) {
            reset();
            return false;
        }
        if (previous != c || world != mc.level || !selected.equals(context)) {
            tracker.reset();
            previous = c;
            world = mc.level;
            context = selected;
        }
        return true;
    }

    public static void message(String selected, String text) {
        if (active(selected)) show(tracker.message(text, now()));
    }

    public static void tab(String selected, List<String> lines, String uuid) {
        if (active(selected)) show(tracker.tab(lines, uuid, now()));
    }

    private static long now() {
        return System.nanoTime() / 1_000_000L;
    }

    static boolean available(String id) {
        var key = Identifier.tryParse(id);
        if (key == null) return false;
        var event = Minecraft.getInstance().getSoundManager().getSoundEvent(key);
        return event != null && event.getWeight() > 0;
    }

    static void play(PetAlertConfig c) {
        if (c.volume <= 0) return;
        var sound =
                available(c.soundId)
                        ? SoundEvent.createVariableRangeEvent(Identifier.parse(c.soundId))
                        : SoundEvents.PLAYER_LEVELUP;
        Minecraft.getInstance()
                .getSoundManager()
                .play(SimpleSoundInstance.forUI(sound, c.pitch / 100f, c.volume / 100f));
    }

    static void show(PetMaxTracker.Notice pet) {
        if (pet == null) return;
        var mc = Minecraft.getInstance();
        var c = OrbHudClient.config.inventoryHud.petAlert;
        mc.gui.hud.setTimes(5, 50, 10);
        mc.gui.hud.setTitle(
                UiText.of("petalert.title")
                        .copy()
                        .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        mc.gui.hud.setSubtitle(
                Component.literal(pet.name())
                        .withStyle(ChatFormatting.AQUA)
                        .append(
                                Component.literal("  ✦  Lv. " + pet.level())
                                        .withStyle(ChatFormatting.YELLOW)));
        if (c.sound) play(c);
    }
}
