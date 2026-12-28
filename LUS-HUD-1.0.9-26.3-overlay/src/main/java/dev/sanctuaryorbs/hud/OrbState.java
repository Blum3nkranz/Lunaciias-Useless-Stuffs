package dev.sanctuaryorbs.hud;

public final class OrbState {
    public ActionBarParser.Resource health, mana, vitality;
    public double defense, overflow;
    public ResourceMath.Health resolvedHealth;
    private long healthAt, manaAt, vitalityAt;

    private long defenseAt = Long.MIN_VALUE;

    public double freshDefense(long now) {
        return defenseAt != Long.MIN_VALUE && now - defenseAt < 12_000 ? defense : Double.NaN;
    }

    public void update(ActionBarParser.Update update, long now) {
        if (update.health() != null) {
            health = update.health();
            healthAt = now;
        }
        if (update.mana() != null) {
            mana = update.mana();
            manaAt = now;
        }
        if (update.vitality() != null) {
            vitality = update.vitality();
            vitalityAt = now;
        }
        if (update.defense() != null) {
            defense = update.defense();
            defenseAt = now;
        }
        if (update.overflow() != null) overflow = update.overflow();
    }

    public boolean hasFreshHealth(long now) {
        return health != null && now - healthAt < 12_000;
    }

    public boolean hasFreshMana(long now) {
        return mana != null && now - manaAt < 12_000;
    }

    public boolean fresh(long now) {
        return hasFreshHealth(now) && hasFreshMana(now);
    }

    public ActionBarParser.Resource freshVitality(long now) {
        return now - vitalityAt < 12_000 ? vitality : null;
    }

    public void clear() {
        health = null;
        mana = null;
        vitality = null;
        resolvedHealth = null;
        defenseAt = Long.MIN_VALUE;
        defense = overflow = 0;
        healthAt = manaAt = vitalityAt = 0;
    }
}
