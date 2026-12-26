package dev.sanctuaryorbs.ui;

public final class MotionBlurConfig {
    public boolean enabled = false;
    public int strength = 50;

    public void normalize() {
        strength = Math.clamp(strength, 0, 99);
    }

    public float factor() {
        return Math.clamp(strength, 0, 99) / 100f;
    }
}
