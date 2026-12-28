package dev.sanctuaryorbs.petalert;

public final class PetAlertConfig {
    public static final String DEFAULT = "minecraft:entity.player.levelup";
    public static final String CUSTOM = "lus_pet:full";
    public boolean enabled, sound = true;
    public String soundId = DEFAULT;
    public int volume = 80, pitch = 100;

    public void normalize() {
        volume = Math.clamp(volume, 0, 100);
        pitch = Math.clamp(pitch, 50, 200);
        if (soundId == null || soundId.isBlank() || soundId.length() > 160) soundId = DEFAULT;
        soundId = soundId.strip();
    }

    public PetAlertConfig copy() {
        var copy = new PetAlertConfig();
        copy.enabled = enabled;
        copy.sound = sound;
        copy.soundId = soundId;
        copy.volume = volume;
        copy.pitch = pitch;
        return copy;
    }
}
