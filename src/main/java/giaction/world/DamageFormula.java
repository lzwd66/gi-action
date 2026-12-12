package giaction.world;

/** Ratios are fractions, including critical damage, resistance and defense modifiers. */
public final class DamageFormula {
    private DamageFormula() {}

    public static double resistance(double res) {
        if (res >= .75) return 1 / (1 + 4 * res);
        return res >= 0 ? 1 - res : 1 - res / 2;
    }

    public static double monsterDefense(int monsterLevel, int characterLevel, double reduction, double ignore) {
        double attack = characterLevel + 100.0;
        double denominator = (monsterLevel + 100.0) * (1 - reduction) + attack * (1 - ignore);
        return denominator > 0 ? attack / denominator : 1;
    }

    public static double playerDefense(double defense, int attackerLevel) {
        return 1 - defense / (defense + 5.0 * attackerLevel + 500);
    }

    public static double damage(double stat, double multiplier, double bonusFactor, boolean critical,
                                double critDamage, double res, double defenseFactor, double elevation,
                                double... independent) {
        double amount = stat * multiplier * Math.max(0, bonusFactor) * (critical ? 1 + critDamage : 1)
                * resistance(res) * defenseFactor * (1 + elevation);
        for (double factor : independent) amount *= factor;
        return Math.max(0, amount);
    }
}
