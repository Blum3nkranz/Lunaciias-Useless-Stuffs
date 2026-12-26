package dev.sanctuaryorbs.hud;

/**
 * Text settings stay separate from the resource artwork cache. Sizes are relative to the original
 * HUD.
 */
public final class HudTextSettings {
    public static final double MIN_SCALE = .5, MAX_SCALE = 2;
    public boolean showDefense = true, showReduction = true;
    public double defense = 1,
            reduction = 1,
            life = 1,
            lifeMax = 1,
            shield = 1,
            mana = 1,
            manaMax = 1,
            overflow = 1,
            vitality = 1,
            vitalityMax = 1,
            level = 1;

    public void normalize() {
        defense = clamp(defense);
        reduction = clamp(reduction);
        life = clamp(life);
        lifeMax = clamp(lifeMax);
        shield = clamp(shield);
        mana = clamp(mana);
        manaMax = clamp(manaMax);
        overflow = clamp(overflow);
        vitality = clamp(vitality);
        vitalityMax = clamp(vitalityMax);
        level = clamp(level);
    }

    private static double clamp(double value) {
        return Double.isFinite(value) ? Math.clamp(value, MIN_SCALE, MAX_SCALE) : 1;
    }
}
